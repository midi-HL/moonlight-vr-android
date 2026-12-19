package com.limelight.vr

import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLUtils
import android.os.SystemClock
import android.util.Log
import android.view.Surface
import com.google.cardboard.sdk.CardboardView
import com.google.cardboard.sdk.HeadTransform
import com.google.cardboard.sdk.Viewport
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig

/**
 * Renders a curved page, or a flat stream from SurfaceTexture with telemetry to the right.
 * The separate control surface shares the scene transform and sits below the content.
 *
 * Both eyes sample the SAME quads from slightly different viewpoints — ordinary
 * stereo of a virtual screen, not SBS 3D video. Head pose only changes the view
 * matrix; it never selects or clicks anything.
 */
class VrTheaterRenderer(
    private val capture: VrWindowCapture,
    private val isVideoHost: Boolean,
    private val sourceAspect: () -> Float = VrVideoSurfaceRegistry::videoAspect,
    private val consumeAutomaticRecenter: () -> Boolean = { VrSession.consumeAutomaticRecenter() },
) : CardboardView.Renderer {
    companion object {
        private const val TAG = "VrTheaterRenderer"
        private const val QUICK_PANEL_DISTANCE = 1.55f
        private const val QUICK_PANEL_SCALE = 0.78f
        private const val VERTEX_SHADER = """
            attribute vec4 aPosition;
            attribute vec2 aTexCoord;
            uniform mat4 uMVP;
            varying vec2 vTexCoord;
            void main() {
                vTexCoord = aTexCoord;
                gl_Position = uMVP * aPosition;
            }
        """
        private const val PANEL_FRAGMENT_SHADER = """
            precision mediump float;
            uniform sampler2D uTexture;
            uniform float uBrightness;
            uniform float uAlpha;
            varying vec2 vTexCoord;
            void main() {
                vec4 c = texture2D(uTexture, vTexCoord);
                gl_FragColor = vec4(c.rgb * uBrightness, c.a * uAlpha);
            }
        """
        private const val VIDEO_FRAGMENT_SHADER = """#extension GL_OES_EGL_image_external : require
            precision mediump float;
            uniform samplerExternalOES uTexture;
            uniform mat4 uSTMatrix;
            uniform float uBrightness;
            varying vec2 vTexCoord;
            void main() {
                vec2 uv = (uSTMatrix * vec4(vTexCoord.x, vTexCoord.y, 0.0, 1.0)).xy;
                gl_FragColor = vec4(texture2D(uTexture, uv).rgb * uBrightness, 1.0);
            }
        """

        // SteamVR-style environment: a head-tracked procedural scene (gradient
        // sky, horizon glow, grid floor, stars) ray-cast per fragment behind
        // the panel, so every screen floats inside a place instead of black.
        private const val ENV_VERTEX_SHADER = """
            attribute vec2 aNdc;
            varying vec2 vNdc;
            void main() {
                vNdc = aNdc;
                gl_Position = vec4(aNdc, 0.999, 1.0);
            }
        """
        internal const val ENV_FRAGMENT_SHADER = """
            precision highp float;
            varying vec2 vNdc;
            uniform vec4 uProj;      // proj[0], proj[5], proj[8], proj[9]
            uniform mat3 uHeadInv;   // view -> world rotation (no translation)
            uniform float uStyle;    // 0 dusk, 1 deep space, 2 minimal grid
            float hash(vec3 p) {
                p = fract(p * 0.3183099 + vec3(0.1, 0.2, 0.3));
                p *= 17.0;
                return fract(p.x * p.y * p.z * (p.x + p.y + p.z));
            }
            void main() {
                vec3 viewDir = normalize(vec3(
                    (vNdc.x + uProj.z) / uProj.x,
                    (vNdc.y + uProj.w) / uProj.y,
                    -1.0));
                vec3 dir = normalize(uHeadInv * viewDir);
                float h = dir.y;
                vec3 col;
                if (uStyle < 0.5) {
                    // Dusk: deep indigo zenith -> teal -> warm horizon band.
                    col = mix(vec3(0.015, 0.02, 0.06), vec3(0.05, 0.10, 0.22),
                              smoothstep(-0.1, 0.65, h));
                    col = mix(col, vec3(0.85, 0.42, 0.22),
                              pow(max(0.0, 1.0 - abs(h + 0.02) * 4.5), 3.0) * 0.55);
                    col = mix(col, vec3(0.02, 0.03, 0.07), 1.0 - smoothstep(-0.45, -0.02, h));
                } else if (uStyle < 1.5) {
                    col = mix(vec3(0.008, 0.01, 0.03), vec3(0.03, 0.02, 0.08),
                              smoothstep(-0.6, 0.8, h));
                } else {
                    col = vec3(0.012, 0.014, 0.02) + vec3(0.02) * smoothstep(-0.2, 0.8, h);
                }
                // Stars (dusk faint, deep space bright, minimal none).
                float starAmt = uStyle < 0.5 ? 0.35 : (uStyle < 1.5 ? 1.0 : 0.0);
                if (starAmt > 0.0 && h > -0.05) {
                    vec3 cell = floor(dir * 90.0);
                    float s = hash(cell);
                    float star = smoothstep(0.997, 1.0, s) * starAmt;
                    col += vec3(0.9, 0.95, 1.0) * star * smoothstep(-0.05, 0.25, h);
                }
                // Grid floor 1.6 m below eye level, fading with distance.
                if (dir.y < -0.001) {
                    float t = -1.6 / dir.y;
                    vec2 g = dir.xz * t;
                    vec2 grid = abs(fract(g) - 0.5);
                    float line = smoothstep(0.48, 0.5, max(grid.x, grid.y));
                    float fade = exp(-t * 0.055);
                    vec3 gridCol = uStyle < 0.5 ? vec3(0.10, 0.45, 0.55)
                                 : uStyle < 1.5 ? vec3(0.25, 0.20, 0.55)
                                 : vec3(0.16, 0.18, 0.22);
                    col = mix(col, gridCol, line * fade * 0.8);
                    col += gridCol * fade * 0.06;
                }
                gl_FragColor = vec4(col, 1.0);
            }
        """
    }

    private class Handles(
        val program: Int,
        val position: Int,
        val texCoord: Int,
        val mvp: Int,
        val brightness: Int,
        val alpha: Int,
        val texture: Int,
        val stMatrix: Int,
    )

    private var panel: Handles? = null
    private var video: Handles? = null
    private var envProgram = 0
    private var envNdc = -1
    private var envProj = -1
    private var envHeadInv = -1
    private var envStyle = -1
    private val envQuad = direct(floatArrayOf(-1f, -1f, 3f, -1f, -1f, 3f))
    private val headInv3 = FloatArray(9)
    private var panelTextureId = 0
    private var quickPanelTextureId = 0
    private var videoTextureId = 0
    private var nextVideoTextureRetryMs = 0L
    private var videoSurfaceTexture: SurfaceTexture? = null
    private var videoSurface: Surface? = null
    private val stMatrix = FloatArray(16).also { VrMatrix4.identityInto(it) }

    private var positionBuffer: FloatBuffer? = null
    private var texCoordBuffer: FloatBuffer? = null
    private var videoPositionBuffer: FloatBuffer? = null
    private var videoTexCoordBuffer: FloatBuffer? = null
    private var vertexCount = 0
    private var videoVertexCount = 0
    private var textureWidth = 0
    private var textureHeight = 0
    private var videoAspect = 0f
    private var quickPanelTextureWidth = 0
    private var quickPanelTextureHeight = 0
    private var hasQuickPanelFrame = false
    private var uploadedPanelGeneration = -1L
    private var hasVideoFrame = false

    private var quickPanelPositions: FloatBuffer? = null
    private var quickPanelTexCoords: FloatBuffer? = null

    private var lastScale = -1f
    private var lastDistance = -1f
    private var lastCurvature = -1f
    private var lastVerticalFlip: Boolean? = null
    private var lastTracking = false
    private var meshDirty = true
    private var frameSettings = VrSession.settings
    private var frameTool: VrTool? = null
    private var frameDockVisible = false
    private var frameDialogVisible = false
    private var frameConnecting = false
    private var toolPositions: FloatBuffer? = null
    private val toolLift = VrMatrix4.identity()
    private val uprightVideo = VrMatrix4.identity()
    private var videoHalfHeight = 0f
    private val liftedHead = VrMatrix4.identity()
    private var toolLayout: VrToolGeometry.Layout? = null
    private var framePanelOpen = false
    private var framePanelGeneration = 0L

    private val headQuaternion = FloatArray(4)
    private val nextHeadQuaternion = FloatArray(4)
    private val centerQuaternion = FloatArray(4).also { it[3] = 1f }
    private var worldCenter: VrWorldCenter? = null
    private var waitingSince = -1L
    private var waitingForPose = false

    internal fun shareCenter(center: VrWorldCenter) {
        worldCenter = center
    }
    private val relativeQuaternionScratch = FloatArray(4)
    private var hasHeadPose = false
    private var recenterPending = false
    private val poseStartup = VrPoseStartupGate()
    private var trackerHasGravity: (FloatArray, Int) -> Boolean = { _, _ -> true }
    private var displayBasis: () -> Int = { 0 }
    private val headRotation = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val identity = FloatArray(16).also { VrMatrix4.identityInto(it) }
    private var loggedFirstFrame = false
    private var loggedBitmapUploadError = false

    private val alignmentLine = direct(floatArrayOf(-.003f, -1f, 0f, .003f, -1f, 0f, -.003f, 0f, 0f, .003f, 0f, 0f))
    private val unitUv = direct(floatArrayOf(0f, 0f, 1f, 0f, 0f, 1f, 1f, 1f))

    override fun onSurfaceCreated(config: EGLConfig) {
        // EGL can recreate the context without calling onRendererShutdown. Keep only CPU state.
        releaseVideoSurface()
        videoTextureId = 0
        hasVideoFrame = false
        textureWidth = 0
        textureHeight = 0
        quickPanelTextureWidth = 0
        quickPanelTextureHeight = 0
        hasQuickPanelFrame = false
        uploadedPanelGeneration = -1L
        vertexCount = 0
        videoVertexCount = 0
        meshDirty = true
        whiteTex = 0
        loggedFirstFrame = false
        loggedBitmapUploadError = false
        capture.releasePending()
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glDisable(GLES20.GL_DITHER)
        panel = runCatching { createHandles(PANEL_FRAGMENT_SHADER) }
            .onFailure { Log.e(TAG, "panel shader link failed", it) }.getOrNull()
        video = runCatching { createHandles(VIDEO_FRAGMENT_SHADER) }
            .onFailure { Log.e(TAG, "video shader link failed", it) }.getOrNull()
        envProgram = runCatching { VrGlProgram.createProgram(ENV_VERTEX_SHADER, ENV_FRAGMENT_SHADER) }
            .onFailure { Log.e(TAG, "environment shader link failed", it) }.getOrDefault(0)
        if (envProgram != 0) {
            envNdc = GLES20.glGetAttribLocation(envProgram, "aNdc")
            envProj = GLES20.glGetUniformLocation(envProgram, "uProj")
            envHeadInv = GLES20.glGetUniformLocation(envProgram, "uHeadInv")
            envStyle = GLES20.glGetUniformLocation(envProgram, "uStyle")
        }
        panelTextureId = genTexture(GLES20.GL_TEXTURE_2D)
        quickPanelTextureId = genTexture(GLES20.GL_TEXTURE_2D)
        if (isVideoHost) setupVideoTexture()
    }

    private fun createHandles(fragment: String): Handles {
        val program = VrGlProgram.createProgram(VERTEX_SHADER, fragment)
        return Handles(
            program,
            GLES20.glGetAttribLocation(program, "aPosition"),
            GLES20.glGetAttribLocation(program, "aTexCoord"),
            GLES20.glGetUniformLocation(program, "uMVP"),
            GLES20.glGetUniformLocation(program, "uBrightness"),
            GLES20.glGetUniformLocation(program, "uAlpha"),
            GLES20.glGetUniformLocation(program, "uTexture"),
            GLES20.glGetUniformLocation(program, "uSTMatrix"),
        )
    }

    private fun genTexture(target: Int): Int {
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        // Zero is the default binding, never a texture we own or can hand to MediaCodec.
        if (ids[0] == 0) {
            takeGlErrors()
            return 0
        }
        GLES20.glBindTexture(target, ids[0])
        GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        return ids[0]
    }

    private fun setupVideoTexture() {
        if (video == null) return
        videoTextureId = genTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES)
        if (videoTextureId == 0) {
            nextVideoTextureRetryMs = SystemClock.uptimeMillis() + 500L
            return
        }
        val texture = SurfaceTexture(videoTextureId)
        val output = Surface(texture)
        videoSurfaceTexture = texture
        videoSurface = output
        VrVideoSurfaceRegistry.install(videoTextureId, texture, output, this)
    }

    override fun onSurfaceChanged(width: Int, height: Int) = Unit

    /** Install before setRenderer; standalone synthetic-pose fixtures have no sensor dependency. */
    internal fun configureTrackerReadiness(hasGravity: (FloatArray, Int) -> Boolean, rotation: () -> Int) {
        trackerHasGravity = hasGravity
        displayBasis = rotation
    }

    override fun onNewFrame(headTransform: HeadTransform) = beginFrame(headTransform)

    internal fun beginFrame(headTransform: HeadTransform?) {
        // Both eyes and final composition must use one settings snapshot.
        frameSettings = VrSession.settings
        val panelSnapshot = VrSession.panelSnapshot
        if (frameTool != panelSnapshot.tool || framePanelOpen != panelSnapshot.open) {
            toolLayout = null
            toolPositions = null
            meshDirty = true
        }
        frameTool = panelSnapshot.tool
        framePanelOpen = panelSnapshot.open
        val connecting = capture.hasConnectingScene
        val dialogVisible = capture.hasStreamDialog && !panelSnapshot.open
        val dockVisible = dialogVisible || (capture.hasDock && !panelSnapshot.open && !connecting)
        if (dockVisible != frameDockVisible || dialogVisible != frameDialogVisible) meshDirty = true
        frameDockVisible = dockVisible
        frameDialogVisible = dialogVisible
        if (connecting != frameConnecting) meshDirty = true
        frameConnecting = connecting
        framePanelGeneration = panelSnapshot.generation
        if (headTransform != null) readPose(headTransform)
        uploadFrame()
    }

    private fun readPose(headTransform: HeadTransform) {
        headTransform.getQuaternion(nextHeadQuaternion, 0)
        val x = nextHeadQuaternion[0]
        val y = nextHeadQuaternion[1]
        val z = nextHeadQuaternion[2]
        val w = nextHeadQuaternion[3]
        val normSquared = x * x + y * y + z * z + w * w
        val basis = displayBasis()
        val now = SystemClock.uptimeMillis()
        val basisReadyNow = poseStartup.update(nextHeadQuaternion, now,
            trackerHasGravity(headTransform.headView, basis), basis)
        if (poseStartup.ready) waitingSince = -1L else if (waitingSince < 0L) waitingSince = now
        // Do not flash an identity view while the new window waits for gravity. Keep a
        // bounded fallback for devices without a working accelerometer.
        waitingForPose = worldCenter != null && waitingSince >= 0L && now - waitingSince < 1500L
        if (!poseStartup.ready) hasHeadPose = false
        if (normSquared.isFinite() && normSquared > 1e-8f) {
            nextHeadQuaternion.copyInto(headQuaternion)
            hasHeadPose = poseStartup.ready
            val shared = worldCenter
            if (shared != null) {
                if (hasHeadPose) shared.frame(this, headQuaternion, centerQuaternion, consumeAutomaticRecenter)
                return
            }
            val automaticRecenterReady = hasHeadPose && basisReadyNow && consumeAutomaticRecenter()
            if (hasHeadPose && (recenterPending || automaticRecenterReady)) recenter()
        }
    }

    private fun uploadFrame() {
        // One capture per FRAME, not per eye. Both onDrawEye calls use the same
        // uploaded GL texture, so consuming on each eye would drop half the UI.
        capture.consume()?.let { bitmap ->
            try {
                if (panelTextureId == 0) panelTextureId = genTexture(GLES20.GL_TEXTURE_2D)
                if (panelTextureId != 0) uploadWindow(bitmap)
            } finally {
                capture.returnScene(bitmap)
            }
        }
        // A panel bitmap can arrive after this frame snapshotted a closed menu.
        // Keep the upload for the next frame. Visibility is gated in onDrawEye.
        capture.consumePanel()?.let { frame ->
            try {
                if (quickPanelTextureId == 0) quickPanelTextureId = genTexture(GLES20.GL_TEXTURE_2D)
                if (quickPanelTextureId != 0) uploadQuickPanel(frame) else capture.retryPanel(frame.generation)
            } finally {
                capture.returnPanel(frame.bitmap)
            }
        }
        if (isVideoHost && video != null && videoTextureId == 0 &&
            SystemClock.uptimeMillis() >= nextVideoTextureRetryMs && !VrVideoSurfaceRegistry.isActive) {
            setupVideoTexture()
        }
        if (isVideoHost && VrVideoSurfaceRegistry.consumeFrameAvailable(this)) {
            val texture = videoSurfaceTexture ?: return
            try {
                texture.updateTexImage()
                texture.getTransformMatrix(stMatrix)
                hasVideoFrame = true
            } catch (t: RuntimeException) {
                Log.w(TAG, "updateTexImage failed", t)
                hasVideoFrame = false
            }
        }
        if (hasVideoFrame) {
            val aspect = sourceAspect().takeIf { it.isFinite() && it > 0f } ?: 0f
            if (aspect != videoAspect) {
                videoAspect = aspect
                meshDirty = true
            }
        }
    }

    /** Recentre is marshalled onto the GL thread; see VrTheaterView.recenter(). */
    fun recenter() {
        if (!hasHeadPose) {
            recenterPending = true
            return
        }
        headQuaternion.copyInto(centerQuaternion)
        recenterPending = false
    }

    override fun onDrawEye(eye: CardboardView.Eye) = drawView(eye.getEyeFromHead(), eye.getPerspective(0.1f, 100f))

    internal fun drawView(eyeFromHead: FloatArray, projection: FloatArray) {
        val s = frameSettings
        if (s.headTrackingEnabled && waitingForPose) return
        val tracking = s.headTrackingEnabled && hasHeadPose
        if (s.screenScale != lastScale || s.screenDistanceMeters != lastDistance ||
            s.curvature != lastCurvature || s.verticalFlip != lastVerticalFlip ||
            ((framePanelOpen || frameDockVisible) && tracking != lastTracking)) meshDirty = true
        if (meshDirty && (textureWidth > 0 || frameTool != null || hasVideoFrame)) {
            // A hardware-only window can fail capture before our first UI upload.
            val aspect = if (textureWidth > 0) textureWidth.toFloat() / textureHeight
                else VrScreenGeometry.DEFAULT_ASPECT
            lastTracking = tracking
            rebuildMesh(aspect)
        }
        val panelProgram = panel

        // The SDK owns the framebuffer and eye viewport. These layers are composited in order.
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        val head = if (tracking) VrHeadPose.viewRotationInto(
            headRotation, headQuaternion, centerQuaternion, s.headTrackingSensitivity,
            relativeQuaternionScratch,
        ) else identity
        if (s.environmentEnabled && envProgram != 0) drawEnvironment(projection, head, s.environmentStyle)
        val layout = toolLayout
        val lift = when {
            layout == null -> 0f
            tracking -> layout.liftFor(s.headTrackingSensitivity)
            else -> layout.lift
        }
        val scene = if (lift > 0f) {
            VrMatrix4.rotationInto(toolLift, 1f, 0f, 0f, lift)
            VrMatrix4.multiplyInto(liftedHead, head, toolLift)
        } else head
        // Without a tracked pose, pitch only the tools. Translate the video and its
        // telemetry together so their lower edge keeps its angle with no keystone.
        val upright = isVideoHost && !tracking && !frameConnecting && lift > 0f
        if (upright) {
            uprightVideo[13] = VrToolGeometry.uprightOffset(videoHalfHeight, s.screenDistanceMeters, lift)
        }
        VrMatrix4.multiplyInto(viewMatrix, eyeFromHead, if (upright) uprightVideo else scene)
        VrMatrix4.multiplyInto(mvpMatrix, projection, viewMatrix)
        if (vertexCount != 0) {
            val videoProgram = video
            if (!frameConnecting && hasVideoFrame && videoProgram != null && videoTextureId != 0) {
                drawQuad(videoProgram, mvpMatrix, s.brightness,
                    GLES11Ext.GL_TEXTURE_EXTERNAL_OES, videoTextureId, videoPositionBuffer,
                    videoTexCoordBuffer, videoVertexCount, stMatrix)
            }
            if (panelProgram != null && textureWidth > 0) {
                enableBitmapBlending()
                drawQuad(panelProgram, mvpMatrix, s.brightness, GLES20.GL_TEXTURE_2D, panelTextureId,
                    positionBuffer, texCoordBuffer, vertexCount)
            }
        }

        if (isQuickPanelFrameVisible() && panelProgram != null) {
            if (upright) {
                VrMatrix4.multiplyInto(viewMatrix, eyeFromHead, scene)
                VrMatrix4.multiplyInto(mvpMatrix, projection, viewMatrix)
            }
            // Stream tools share scene rotation so that looking down reveals them.
            enableBitmapBlending()
            drawQuad(panelProgram, mvpMatrix, 1f, GLES20.GL_TEXTURE_2D, quickPanelTextureId,
                if (toolLayout != null) toolPositions else quickPanelPositions, quickPanelTexCoords, 4)
        }
        GLES20.glDisable(GLES20.GL_BLEND)
    }

    /** Fullscreen procedural environment behind everything else in the eye. */
    private fun drawEnvironment(projection: FloatArray, headView: FloatArray, style: Int) {
        // Transpose the view rotation to get view->world for ray directions.
        headInv3[0] = headView[0]; headInv3[1] = headView[4]; headInv3[2] = headView[8]
        headInv3[3] = headView[1]; headInv3[4] = headView[5]; headInv3[5] = headView[9]
        headInv3[6] = headView[2]; headInv3[7] = headView[6]; headInv3[8] = headView[10]
        GLES20.glUseProgram(envProgram)
        GLES20.glUniform4f(envProj, projection[0], projection[5], projection[8], projection[9])
        GLES20.glUniformMatrix3fv(envHeadInv, 1, false, headInv3, 0)
        GLES20.glUniform1f(envStyle, style.toFloat())
        envQuad.position(0)
        GLES20.glEnableVertexAttribArray(envNdc)
        GLES20.glVertexAttribPointer(envNdc, 2, GLES20.GL_FLOAT, false, 8, envQuad)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 3)
        GLES20.glDisableVertexAttribArray(envNdc)
    }

    private fun drawQuad(
        h: Handles,
        mvp: FloatArray,
        brightness: Float,
        target: Int,
        texture: Int,
        positions: FloatBuffer?,
        coords: FloatBuffer?,
        count: Int,
        st: FloatArray? = null,
    ) {
        val pos = positions ?: return
        val tex = coords ?: return
        GLES20.glUseProgram(h.program)
        GLES20.glUniformMatrix4fv(h.mvp, 1, false, mvp, 0)
        GLES20.glUniform1f(h.brightness, brightness)
        if (h.alpha >= 0) GLES20.glUniform1f(h.alpha, 1f)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(target, texture)
        GLES20.glUniform1i(h.texture, 0)
        if (h.stMatrix >= 0 && st != null) {
            GLES20.glUniformMatrix4fv(h.stMatrix, 1, false, st, 0)
        }
        pos.position(0)
        tex.position(0)
        GLES20.glEnableVertexAttribArray(h.position)
        GLES20.glVertexAttribPointer(h.position, 3, GLES20.GL_FLOAT, false, 12, pos)
        GLES20.glEnableVertexAttribArray(h.texCoord)
        GLES20.glVertexAttribPointer(h.texCoord, 2, GLES20.GL_FLOAT, false, 8, tex)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, count)
        GLES20.glDisableVertexAttribArray(h.position)
        GLES20.glDisableVertexAttribArray(h.texCoord)
    }

    private fun enableBitmapBlending() {
        // Android's Canvas writes premultiplied RGB. SRC_ALPHA would darken transparent edges.
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
    }

    private fun uploadWindow(bitmap: Bitmap) {
        val changed = bitmap.width != textureWidth || bitmap.height != textureHeight
        if (!uploadBitmap(panelTextureId, bitmap, changed)) return
        if (changed) {
            textureWidth = bitmap.width
            textureHeight = bitmap.height
            meshDirty = true
        }
        if (!loggedFirstFrame) {
            loggedFirstFrame = true
            Log.i(TAG, "first window frame ${bitmap.width}x${bitmap.height} uploaded")
        }
    }

    internal fun isQuickPanelFrameVisible(): Boolean = (framePanelOpen || frameDockVisible) && hasQuickPanelFrame &&
        uploadedPanelGeneration == framePanelGeneration &&
        (frameDialogVisible == (quickPanelTextureWidth == 1600 && quickPanelTextureHeight == 900))

    private fun uploadQuickPanel(frame: VrPanelCaptureFrame) {
        val bitmap = frame.bitmap
        val changed = bitmap.width != quickPanelTextureWidth || bitmap.height != quickPanelTextureHeight
        if (!uploadBitmap(quickPanelTextureId, bitmap, changed)) {
            // The control image is cached until input changes. Invalidate even a matching
            // generation so a failed highlight update cannot leave the user typing blind.
            hasQuickPanelFrame = false
            quickPanelTextureWidth = 0
            quickPanelTextureHeight = 0
            capture.retryPanel(frame.generation)
            return
        }
        if (changed) {
            meshDirty = true
            quickPanelTextureWidth = bitmap.width
            quickPanelTextureHeight = bitmap.height
            val aspect = bitmap.width.toFloat() / bitmap.height
            // The controls are fit inside a transparent canvas with the window aspect.
            val scale = QUICK_PANEL_SCALE * maxOf(1f, aspect / VrScreenGeometry.DEFAULT_ASPECT)
            val mesh = VrScreenGeometry.build(scale, QUICK_PANEL_DISTANCE, 0f, 0f, aspect)
            quickPanelPositions = direct(mesh.positions)
            quickPanelTexCoords = direct(mesh.texCoords)
        }
        uploadedPanelGeneration = frame.generation
        hasQuickPanelFrame = true
    }

    private fun uploadBitmap(textureId: Int, bitmap: Bitmap, allocate: Boolean): Boolean {
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
        if (allocate) {
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
        } else {
            GLUtils.texSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, bitmap)
        }
        if (!takeGlErrors()) return true
        if (!loggedBitmapUploadError) {
            loggedBitmapUploadError = true
            Log.w(TAG, "could not upload a VR bitmap (${bitmap.width}x${bitmap.height})")
        }
        return false
    }

    private fun placeTool(
        mesh: VrScreenGeometry.Mesh,
        dock: Boolean = frameTool == VrTool.DOCK,
        dialog: Boolean = false,
    ) {
        if (!framePanelOpen && !frameDockVisible) {
            toolLayout = null
            toolPositions = null
            return
        }
        val layout = VrToolGeometry.build(mesh, dock = dock, dialog = dialog)
        toolLayout = layout
        toolPositions = direct(layout.positions)
    }

    private fun rebuildMesh(aspect: Float) {
        val s = frameSettings
        val shape = if (isVideoHost) s.copy(curvature = 0f)
            else s.copy(curvature = .24f + s.curvature * .76f)
        val ratio = if (isVideoHost && !frameConnecting)
            videoAspect.takeIf { it > 0f } ?: VrScreenGeometry.DEFAULT_ASPECT else aspect
        val scale = if (framePanelOpen || frameDockVisible) VrToolGeometry.scaleForTools(shape, ratio, lastTracking)
            else s.screenScale
        val mesh = VrScreenGeometry.build(
            scale = scale,
            distance = s.screenDistanceMeters,
            verticalOffset = 0f,
            curvature = shape.curvature,
            aspect = aspect,
        )
        val fittedVideoMesh = if (isVideoHost) VrScreenGeometry.buildStreamVideo(
            scale = scale,
            distance = s.screenDistanceMeters,
            videoAspect = videoAspect.takeIf { it.isFinite() && it > 0f }
                ?: VrScreenGeometry.DEFAULT_ASPECT,
        ) else null
        // The stream dock follows the actual video edges, which may differ from
        // the Android window ratio on ultrawide (21:9) streams.
        placeTool(if (frameConnecting) mesh else fittedVideoMesh ?: mesh,
            dock = (frameTool == VrTool.DOCK || frameDockVisible) && !frameDialogVisible,
            dialog = frameDialogVisible)
        lastScale = s.screenScale
        lastDistance = s.screenDistanceMeters
        lastCurvature = s.curvature
        lastVerticalFlip = s.verticalFlip
        meshDirty = false
        val surface = if (isVideoHost && !frameConnecting && textureWidth == 480 && textureHeight == 800)
            VrScreenGeometry.telemetry(checkNotNull(fittedVideoMesh)) else mesh
        vertexCount = surface.vertexCount
        positionBuffer = direct(surface.positions)
        // GLUtils uploads bitmap row zero to V=0. The bitmap mesh already maps its top to V=0.
        texCoordBuffer = direct(surface.texCoords)
        if (isVideoHost) {
            val videoMesh = checkNotNull(fittedVideoMesh)
            videoHalfHeight = videoMesh.positions[4]
            videoVertexCount = videoMesh.vertexCount
            videoPositionBuffer = direct(videoMesh.positions)
            // Transform or flip video independently of the Android UI.
            videoTexCoordBuffer = direct(videoMesh.videoTexCoords(s.verticalFlip))
        }
    }

    private fun direct(values: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(values.size * 4).order(ByteOrder.nativeOrder())
            .asFloatBuffer().apply { put(values); position(0) }

    /** Cardboard has already distorted and composited the stereo image. Never resample it. */
    override fun onFinishFrame(viewport: Viewport) {
        if (frameSettings.showCenterAlignmentLine) drawAlignmentLine(viewport)
    }

    private fun takeGlErrors(): Boolean {
        var sawError = false
        while (GLES20.glGetError() != GLES20.GL_NO_ERROR) sawError = true
        return sawError
    }

    /** P-D7: one fixed white vertical line at the physical screen centre. */
    private fun drawAlignmentLine(viewport: Viewport) {
        val h = panel ?: return
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        GLES20.glViewport(viewport.x, viewport.y, viewport.width, viewport.height)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glDisable(GLES20.GL_SCISSOR_TEST)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        val texture = whiteTextureId()
        if (texture != 0) drawQuad(h, identity, 1f, GLES20.GL_TEXTURE_2D, texture, alignmentLine, unitUv, 4)
    }

    private var whiteTex = 0
    private fun whiteTextureId(): Int {
        if (whiteTex == 0) {
            whiteTex = genTexture(GLES20.GL_TEXTURE_2D)
            if (whiteTex == 0) return 0
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, 1, 1, 0,
                GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE,
                java.nio.ByteBuffer.allocateDirect(4)
                    .put(byteArrayOf(0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte()))
                    .apply { position(0) })
        }
        return whiteTex
    }

    override fun onRendererShutdown() = release()

    private fun releaseVideoSurface() {
        if (videoSurface == null) return
        videoSurfaceTexture?.setOnFrameAvailableListener(null)
        VrVideoSurfaceRegistry.clear(this)
        videoSurface?.release()
        videoSurfaceTexture?.release()
        videoSurface = null
        videoSurfaceTexture = null
        hasVideoFrame = false
    }

    /**
     * Idempotent cleanup. CardboardView.onDestroy() only stops the GL thread, so
     * VrTheaterView also calls this through queueEvent() before shutting down.
     */
    fun release() {
        releaseVideoSurface()
        if (panelTextureId != 0) GLES20.glDeleteTextures(1, intArrayOf(panelTextureId), 0)
        if (quickPanelTextureId != 0) GLES20.glDeleteTextures(1, intArrayOf(quickPanelTextureId), 0)
        if (videoTextureId != 0) GLES20.glDeleteTextures(1, intArrayOf(videoTextureId), 0)
        if (whiteTex != 0) GLES20.glDeleteTextures(1, intArrayOf(whiteTex), 0)
        whiteTex = 0
        panel?.let { GLES20.glDeleteProgram(it.program) }
        video?.let { GLES20.glDeleteProgram(it.program) }
        if (envProgram != 0) GLES20.glDeleteProgram(envProgram)
        envProgram = 0
        envNdc = -1
        envProj = -1
        envHeadInv = -1
        envStyle = -1
        panelTextureId = 0
        quickPanelTextureId = 0
        videoTextureId = 0
        panel = null
        video = null
        capture.releasePending()
        hasQuickPanelFrame = false
        uploadedPanelGeneration = -1L
        hasVideoFrame = false
    }
}
