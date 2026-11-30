@file:Suppress("DEPRECATION")
package com.limelight

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Presentation
import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Display
import android.view.Gravity
import android.view.SurfaceHolder
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import com.limelight.utils.VrToast as Toast
import com.limelight.preferences.PreferenceConfiguration
import com.limelight.ui.StreamView
import com.limelight.utils.UiHelper

/**
 * 外接显示器管理器
 * 负责管理外接显示器的检测、连接、断开和内容显示
 */
class ExternalDisplayManager(
    private val activity: Activity,
    private val prefConfig: PreferenceConfiguration,
    private val targetDisplayResolver: TargetDisplayResolver
) {
    private val displayManager =
        activity.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
    private var displayListener: DisplayManager.DisplayListener? = null
    private var externalPresentation: ExternalDisplayPresentation? = null
    private var displayModeSelection: DisplayModeManager.DisplayModeSelection? = null
    private var originalScreenBrightness: Float? = null
    private var disconnectHandled = false
    private val batteryOverlayHandler = Handler(Looper.getMainLooper())
    private var batteryOverlay: TextView? = null

    interface ExternalDisplayCallback {
        fun onExternalDisplayConnected(display: Display)
        fun onExternalDisplayDisconnected()
        fun onStreamViewReady(streamView: StreamView)
    }

    var callback: ExternalDisplayCallback? = null

    /**
     * Creates the Presentation synchronously and resolves rejected displays back to local output.
     * Callbacks may run during this call. A host that still needs to build its connection must
     * attach them afterward and bind the settled [getTargetDisplay] / [getStreamView] snapshot.
     */
    fun initialize(initialDisplayMode: DisplayModeManager.DisplayModeSelection? = null) {
        displayModeSelection = initialDisplayMode
        targetDisplayResolver.resolve(prefConfig.useExternalDisplay)

        setupDisplayListener()
        checkForExternalDisplay()

        if (isUsingExternalDisplay()) {
            startExternalDisplayPresentation()
        }
    }

    fun cleanup() {
        dismissExternalPresentation()

        displayListener?.let {
            displayManager.unregisterDisplayListener(it)
            displayListener = null
        }
    }

    fun getTargetDisplay(): Display {
        return targetDisplayResolver.currentDisplay()
    }

    fun getStreamView(): StreamView? = externalPresentation?.findViewById(R.id.surfaceView)

    fun isUsingExternalDisplay(): Boolean = targetDisplayResolver.isExternalDisplaySelected()

    /**
     * Stores the mode selected for a specific display and applies it to the Presentation when
     * that display is rendered. The display id prevents a stale mode id from being used after a
     * hotplug event changes the target display.
     */
    fun updateDisplayMode(selection: DisplayModeManager.DisplayModeSelection) {
        displayModeSelection = selection

        if (externalPresentation?.isForDisplay(selection.displayId) == true) {
            externalPresentation?.window?.let { DisplayModeWindowApplier.apply(it, selection) }
        }
    }

    private fun setupDisplayListener() {
        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) {
                LimeLog.info("Display added: $displayId")
                if (displayId != Display.DEFAULT_DISPLAY) disconnectHandled = false
                if (prefConfig.useExternalDisplay && displayId != Display.DEFAULT_DISPLAY) {
                    checkForExternalDisplay()
                    if (isUsingExternalDisplay()) {
                        startExternalDisplayPresentation()
                    }
                }
            }

            override fun onDisplayRemoved(displayId: Int) {
                LimeLog.info("Display removed: $displayId")
                handleDisplayRemoval(displayId)
            }

            override fun onDisplayChanged(displayId: Int) {
                LimeLog.info("Display changed: $displayId")
            }
        }

        displayListener = listener
        displayManager.registerDisplayListener(listener, null)
    }

    private fun handleDisplayRemoval(displayId: Int) {
        if (displayId == Display.DEFAULT_DISPLAY || disconnectHandled ||
            !targetDisplayResolver.onDisplayRemoved(displayId)) return
        disconnectHandled = true
        // Select and attach the local fallback while the Presentation holder is still alive.
        // Its later destroy callback is then stale and cannot tear down the new output.
        activity.findViewById<View>(R.id.surfaceView)?.visibility = View.VISIBLE
        callback?.onExternalDisplayDisconnected()
        dismissExternalPresentation()
        Toast.makeText(activity, activity.getString(R.string.toast_external_display_disconnected), Toast.LENGTH_SHORT).show()
    }

    private fun dismissExternalPresentation() {
        batteryOverlayHandler.removeCallbacksAndMessages(null)
        batteryOverlay?.let { (it.parent as? android.view.ViewGroup)?.removeView(it) }
        batteryOverlay = null
        externalPresentation?.dismiss()
        externalPresentation = null
        originalScreenBrightness?.let { brightness ->
            activity.window?.let { window ->
                window.attributes = window.attributes.apply { screenBrightness = brightness }
            }
        }
        originalScreenBrightness = null
    }

    private fun checkForExternalDisplay() {
        if (!prefConfig.useExternalDisplay) {
            LimeLog.info("External display disabled by user preference")
            targetDisplayResolver.resolve(false)
            return
        }

        val display = targetDisplayResolver.resolve(true)
        if (display.displayId == Display.DEFAULT_DISPLAY) {
            LimeLog.info("No external display found, using default display")
            return
        }

        LimeLog.info("Found external display: ${display.name} (ID: ${display.displayId})")
        callback?.onExternalDisplayConnected(display)
    }

    private inner class ExternalDisplayPresentation(
        outerContext: Context,
        display: Display
    ) : Presentation(outerContext, display) {
        private val presentationDisplayId = display.displayId

        override fun onCreate(savedInstanceState: Bundle?) {
            super.onCreate(savedInstanceState)

            window?.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
            @Suppress("DEPRECATION")
            window?.decorView?.systemUiVisibility =
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                        View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                        View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN

            val selection = displayModeSelection
            if (selection != null && selection.displayId == presentationDisplayId) {
                window?.let { DisplayModeWindowApplier.apply(it, selection) }
            }

            setContentView(R.layout.activity_game)

            val externalStreamView = findViewById<StreamView>(R.id.surfaceView)
            if (externalStreamView != null) {
                val presentation = this
                externalStreamView.holder.addCallback(object : SurfaceHolder.Callback {
                    override fun surfaceCreated(holder: SurfaceHolder) = Unit
                    override fun surfaceDestroyed(holder: SurfaceHolder) = Unit
                    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                        // Let Game attach its new output before hiding the old SurfaceView.
                        externalStreamView.post {
                            if (externalPresentation === presentation && holder.surface.isValid &&
                                isUsingExternalDisplay()) {
                                activity.findViewById<View>(R.id.surfaceView)?.visibility = View.GONE
                            }
                        }
                    }
                })
                callback?.onStreamViewReady(externalStreamView)
            }
        }

        override fun onDisplayRemoved() {
            handleDisplayRemoval(presentationDisplayId)
            super.onDisplayRemoved()
        }

        fun isForDisplay(displayId: Int): Boolean = presentationDisplayId == displayId

        fun releaseAfterFailedShow() {
            // Dialog.dismiss() skips onStop() when addView() failed before mShowing was set.
            onStop()
        }
    }

    @SuppressLint("ResourceAsColor", "SetTextI18n")
    private fun startExternalDisplayPresentation() {
        if (externalPresentation != null) {
            return
        }

        val display = targetDisplayResolver.currentDisplay()
        if (display.displayId == Display.DEFAULT_DISPLAY) {
            return
        }

        val presentation = ExternalDisplayPresentation(activity, display)
        disconnectHandled = false
        externalPresentation = presentation
        try {
            presentation.show()
        } catch (e: WindowManager.InvalidDisplayException) {
            LimeLog.warning("Unable to show presentation on display ${display.displayId}: ${e.message}")
            targetDisplayResolver.resolve(false)
            presentation.releaseAfterFailedShow()
            dismissExternalPresentation()
            activity.findViewById<View>(R.id.surfaceView)?.visibility = View.VISIBLE
            callback?.onExternalDisplayDisconnected()
            return
        }

        activity.window?.let { window ->
            if (originalScreenBrightness == null) originalScreenBrightness = window.attributes.screenBrightness
            window.attributes = window.attributes.apply { screenBrightness = 0.3f }
        }

        if (prefConfig.enablePerfOverlay) {
            val batteryTextView = TextView(activity)
            batteryOverlay = batteryTextView
            batteryTextView.gravity = Gravity.CENTER
            batteryTextView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 48f)
            batteryTextView.setTextColor(androidx.core.content.ContextCompat.getColor(activity, R.color.scene_color_1))

            val params = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
            params.gravity = Gravity.CENTER
            batteryTextView.layoutParams = params

            val rootView = activity.findViewById<FrameLayout>(android.R.id.content)
            rootView?.addView(batteryTextView)

            val gravityOptions = intArrayOf(
                Gravity.CENTER,
                Gravity.TOP or Gravity.CENTER_HORIZONTAL,
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL,
                Gravity.CENTER_VERTICAL or Gravity.LEFT,
                Gravity.CENTER_VERTICAL or Gravity.RIGHT,
                Gravity.TOP or Gravity.LEFT,
                Gravity.TOP or Gravity.RIGHT,
                Gravity.BOTTOM or Gravity.LEFT,
                Gravity.BOTTOM or Gravity.RIGHT
            )

            val updateBatteryTask = object : Runnable {
                override fun run() {
                    batteryTextView.text = String.format("🔋 %d%%", UiHelper.getBatteryLevel(activity))

                    val randomGravity = gravityOptions[(Math.random() * gravityOptions.size).toInt()]
                    val randomMarginLeft = (Math.random() * 401).toInt() - 200
                    val randomMarginTop = (Math.random() * 401).toInt() - 200
                    val randomMarginRight = (Math.random() * 401).toInt() - 200
                    val randomMarginBottom = (Math.random() * 401).toInt() - 200

                    val p = batteryTextView.layoutParams as FrameLayout.LayoutParams
                    p.gravity = randomGravity
                    p.setMargins(randomMarginLeft, randomMarginTop, randomMarginRight, randomMarginBottom)
                    batteryTextView.layoutParams = p

                    batteryOverlayHandler.postDelayed(this, 60000)
                }
            }
            updateBatteryTask.run()
        }

        Toast.makeText(activity, activity.getString(R.string.toast_switched_to_external_display), Toast.LENGTH_LONG).show()
    }

    companion object {
        fun hasExternalDisplay(context: Context): Boolean {
            val displayManager = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
            if (displayManager != null) {
                for (display in displayManager.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)) {
                    if (display.displayId != Display.DEFAULT_DISPLAY && display.isValid) {
                        return true
                    }
                }
            }
            return false
        }
    }
}
