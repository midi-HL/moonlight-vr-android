package com.limelight.vr

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Bitmap.Config
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import com.google.zxing.LuminanceSource
import com.google.zxing.MultiFormatReader
import com.google.zxing.Result
import com.google.zxing.ResultPoint
import com.google.zxing.client.android.R as ScanR
import com.journeyapps.barcodescanner.CaptureManager
import com.journeyapps.barcodescanner.Decoder
import com.journeyapps.barcodescanner.DecoratedBarcodeView

/** The finder uses the very same rotated, cropped camera samples as ZXing. */
class VrScanActivity : Activity() {
    private lateinit var scanner: DecoratedBarcodeView
    private lateinit var capture: CaptureManager
    private var error: AlertDialog? = null
    private val filter = Paint(Paint.FILTER_BITMAP_FLAG)
    @Volatile private var frame: Bitmap? = null
    private var rgbBuffer: Bitmap? = null
    private var previewTexture: TextureView? = null
    private val previewPacer = VrScanPreviewPacer(66L)
    private var lastGrayFallback = 0L
    @Volatile private var lastColorPreviewMs = 0L
    @Volatile private var generation = 0

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        // This Activity is only launched for the VR camera path. The ordinary 2D scanner
        // continues using JourneyApps' CaptureActivity and the user's normal orientation.
        if (VrSession.enabled) requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        setContentView(ScanR.layout.zxing_capture)
        scanner = findViewById(ScanR.id.zxing_barcode_scanner)
        previewTexture = findTextureView(scanner)
        capture = object : CaptureManager(this, scanner) {
            override fun displayFrameworkBugMessageAndExit(message: String?) {
                if (isFinishing || isDestroyed || error?.isShowing == true) return
                error = AlertDialog.Builder(this@VrScanActivity)
                    .setTitle(ScanR.string.zxing_app_name)
                    .setMessage(message?.takeIf { it.isNotBlank() } ?: getString(ScanR.string.zxing_msg_camera_framework_bug))
                    .setPositiveButton(android.R.string.ok) { _, _ -> this@VrScanActivity.finish() }
                    .setOnCancelListener { this@VrScanActivity.finish() }.show().also(VrSession::registerDialog)
            }
        }
        capture.initializeFromIntent(intent, state)
        val factory = scanner.decoderFactory
        scanner.setDecoderFactory { hints ->
            val delegate = factory.createDecoder(hints)
            val owner = generation
            object : Decoder(MultiFormatReader()) {
                override fun decode(source: LuminanceSource): Result? {
                    val now = SystemClock.elapsedRealtime()
                    if (owner == generation && previewPacer.shouldCapture(now)) {
                        runOnUiThread { captureColorPreview(owner) }
                    }
                    // Keep the decoded frame as a low-rate fallback for cameras that do not
                    // expose a TextureView. ZXing itself still decodes its full-rate Y plane.
                    if (owner == generation && now - lastColorPreviewMs >= 500L && now - lastGrayFallback >= 300L) {
                        lastGrayFallback = now
                        val w = source.width
                        val h = source.height
                        val y = source.matrix
                        val downsample = minOf(1f, 480f / maxOf(w, h))
                        val outWidth = (w * downsample).toInt().coerceAtLeast(1)
                        val outHeight = (h * downsample).toInt().coerceAtLeast(1)
                        val pixels = IntArray(outWidth * outHeight)
                        for (row in 0 until outHeight) {
                            val sourceRow = (row * h / outHeight).coerceAtMost(h - 1) * w
                            for (column in 0 until outWidth) {
                                val value = y[sourceRow + (column * w / outWidth).coerceAtMost(w - 1)].toInt() and 255
                                pixels[row * outWidth + column] = (value * 0x010101) or -0x1000000
                            }
                        }
                        @Suppress("UseKtx")
                        val next = Bitmap.createBitmap(pixels, outWidth, outHeight, Bitmap.Config.ARGB_8888)
                        runOnUiThread {
                            if (owner == generation && !isFinishing && !isDestroyed) {
                                if (SystemClock.elapsedRealtime() - lastColorPreviewMs >= 500L) {
                                    val previous = frame
                                    frame = next
                                    if (previous !== rgbBuffer && previous !== next && previous?.isRecycled == false) previous.recycle()
                                } else next.recycle()
                            } else next.recycle()
                        }
                    }
                    return delegate.decode(source)
                }
                override fun foundPossibleResultPoint(point: ResultPoint) = delegate.foundPossibleResultPoint(point)
                override fun getPossibleResultPoints(): MutableList<ResultPoint> = delegate.possibleResultPoints
            }
        }
        capture.decode()
    }

    private fun captureColorPreview(owner: Int) {
        if (owner != generation || isFinishing || isDestroyed) return
        val texture = previewTexture?.takeIf { it.isAvailable && it.width > 0 && it.height > 0 }
            ?: findTextureView(scanner)?.also { previewTexture = it }
            ?: return
        val scale = minOf(1f, 480f / maxOf(texture.width, texture.height))
        val width = (texture.width * scale).toInt().coerceAtLeast(1)
        val height = (texture.height * scale).toInt().coerceAtLeast(1)
        var bitmap = rgbBuffer
        if (bitmap == null || bitmap.width != width || bitmap.height != height || bitmap.isRecycled) {
            bitmap?.takeIf { it !== frame }?.recycle()
            bitmap = Bitmap.createBitmap(width, height, Config.ARGB_8888)
            rgbBuffer = bitmap
        }
        val captured = runCatching { texture.getBitmap(bitmap) }.getOrNull() ?: return
        val previous = frame
        frame = captured
        lastColorPreviewMs = SystemClock.elapsedRealtime()
        if (previous !== captured && previous !== rgbBuffer && previous?.isRecycled == false) previous.recycle()
    }

    private fun findTextureView(root: View): TextureView? {
        if (root is TextureView) return root
        if (root is ViewGroup) for (i in 0 until root.childCount) {
            findTextureView(root.getChildAt(i))?.let { return it }
        }
        return null
    }

    internal fun drawPreview(canvas: Canvas, area: RectF): Boolean {
        val pixels = frame ?: return false
        val scale = minOf(area.width() / pixels.width, area.height() / pixels.height)
        val dx = pixels.width * scale / 2
        val dy = pixels.height * scale / 2
        canvas.drawBitmap(pixels, null, RectF(area.centerX()-dx, area.centerY()-dy,
            area.centerX()+dx, area.centerY()+dy), filter)
        return true
    }

    override fun onResume() { super.onResume(); capture.onResume() }
    override fun onPause() {
        super.onPause()
        generation++
        capture.onPause()
        frame?.takeIf { it !== rgbBuffer }?.recycle()
        frame = null
        rgbBuffer?.recycle()
        rgbBuffer = null
        previewTexture = null
        lastColorPreviewMs = 0L
    }
    override fun onDestroy() {
        error?.dismiss()
        frame?.takeIf { it !== rgbBuffer && !it.isRecycled }?.recycle()
        rgbBuffer?.takeIf { !it.isRecycled }?.recycle()
        frame = null
        rgbBuffer = null
        capture.onDestroy()
        super.onDestroy()
    }
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        capture.onSaveInstanceState(outState)
    }
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, results)
        capture.onRequestPermissionsResult(requestCode, permissions, results)
    }
    override fun onKeyDown(code: Int, event: KeyEvent): Boolean =
        scanner.onKeyDown(code, event) || super.onKeyDown(code, event)
}

/** Paces color copies from the camera TextureView without changing ZXing's decode cadence. */
internal class VrScanPreviewPacer(private val intervalMs: Long) {
    private var lastCaptureMs = Long.MIN_VALUE

    init { require(intervalMs > 0L) }

    fun shouldCapture(nowMs: Long): Boolean {
        if (lastCaptureMs == Long.MIN_VALUE || nowMs < lastCaptureMs || nowMs - lastCaptureMs >= intervalMs) {
            lastCaptureMs = nowMs
            return true
        }
        return false
    }
}
