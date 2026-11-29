package com.limelight.utils

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.widget.Toast
import com.limelight.vr.VrSession

/** VR-aware Toast facade with callback-based lifetime tracking. */
class VrToast private constructor(
    private val context: Context,
    private val createToast: () -> Toast,
    private val duration: Int,
) {
    private var currentEntry: Entry? = null

    fun show() = runOnMain {
        cancelCurrent()
        if (!VrToastPolicy.shouldShow(VrSession.enabled)) return@runOnMain
        // Each display owns its token, so a late callback cannot retire a later show().
        val entry = Entry(this, createToast())
        currentEntry = entry
        entry.expiry = Runnable { retire(entry, cancel = true) }
        active.register(entry, entry.expiry)
        try {
            observeHidden(entry)
            handler.postDelayed(entry.expiry, timeout(context, duration))
            entry.toast.show()
        } catch (failure: RuntimeException) {
            retire(entry, cancel = true)
            throw failure
        }
    }

    fun cancel() = runOnMain { cancelCurrent() }

    private fun cancelCurrent() {
        currentEntry?.let { retire(it, cancel = true) }
    }

    private fun observeHidden(entry: Entry) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val callback = object : Toast.Callback() {
                override fun onToastHidden() = runOnMain { retire(entry, cancel = false) }
            }
            entry.toast.addCallback(callback)
            entry.removeObserver = { entry.toast.removeCallback(callback) }
        } else {
            @Suppress("DEPRECATION")
            val view = entry.toast.view ?: return
            val listener = object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(view: View) = Unit
                override fun onViewDetachedFromWindow(view: View) =
                    runOnMain { retire(entry, cancel = false) }
            }
            view.addOnAttachStateChangeListener(listener)
            entry.removeObserver = { view.removeOnAttachStateChangeListener(listener) }
        }
    }

    companion object {
        const val LENGTH_SHORT = Toast.LENGTH_SHORT
        const val LENGTH_LONG = Toast.LENGTH_LONG
        private val handler = Handler(Looper.getMainLooper())
        private val active = ActiveToastRegistry<Entry>()

        @JvmStatic
        fun makeText(context: Context?, text: CharSequence, duration: Int): VrToast {
            val supplied = requireNotNull(context)
            val app = supplied.applicationContext ?: supplied
            val stable = text.toString()
            return VrToast(app, { Toast.makeText(app, stable, duration) }, duration)
        }

        @JvmStatic
        fun makeText(context: Context?, resId: Int, duration: Int): VrToast {
            val supplied = requireNotNull(context)
            val app = supplied.applicationContext ?: supplied
            return VrToast(app, { Toast.makeText(app, resId, duration) }, duration)
        }

        /** Cancel app-owned hints, including those still queued when VR is enabled. */
        @JvmStatic
        fun dismissAll() = runOnMain {
            active.drain().forEach { (entry, _) -> dispose(entry, cancel = true) }
        }

        private fun retire(entry: Entry, cancel: Boolean) {
            if (active.unregister(entry, entry.expiry)) dispose(entry, cancel)
        }

        private fun dispose(entry: Entry, cancel: Boolean) {
            handler.removeCallbacks(entry.expiry)
            entry.removeObserver?.invoke()
            entry.removeObserver = null
            if (entry.owner.currentEntry === entry) entry.owner.currentEntry = null
            if (cancel) entry.toast.cancel()
        }

        private fun timeout(context: Context, duration: Int): Long {
            val requested = if (duration == Toast.LENGTH_LONG) 3_500 else 2_000
            val recommended = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                context.getSystemService(AccessibilityManager::class.java)
                    ?.getRecommendedTimeoutMillis(requested, AccessibilityManager.FLAG_CONTENT_TEXT)
                    ?: requested
            } else requested
            return VrToastPolicy.trackingTimeoutMs(requested, recommended)
        }

        private fun runOnMain(action: () -> Unit) {
            if (Looper.myLooper() == Looper.getMainLooper()) action() else handler.post(action)
        }
    }

    private class Entry(val owner: VrToast, val toast: Toast) {
        lateinit var expiry: Runnable
        var removeObserver: (() -> Unit)? = null
    }
}

internal object VrToastPolicy {
    fun shouldShow(vrEnabled: Boolean): Boolean = !vrEnabled

    // Keep cancellation through queueing/accessibility delays. If callbacks never
    // arrive, the watchdog cancels the system token before releasing its handle.
    fun trackingTimeoutMs(requestedMs: Int, recommendedMs: Int): Long =
        maxOf(requestedMs, recommendedMs).toLong() * 6L + 30_000L
}
