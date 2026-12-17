package com.limelight

import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.webkit.WebView
import android.webkit.WebViewClient
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import com.limelight.vr.VrScenePage
import com.limelight.vr.VrWebPageProjection

import com.limelight.ui.ThemedActivity
import com.limelight.utils.SpinnerDialog

class HelpActivity : ThemedActivity() {

    private var loadingDialog: SpinnerDialog? = null
    private lateinit var webView: WebView
    private lateinit var vrProjection: VrWebPageProjection

    private var backCallbackRegistered = false
    private var onBackInvokedCallback: OnBackInvokedCallback? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            onBackInvokedCallback = OnBackInvokedCallback {
                // We should always be able to go back because we unregister our callback
                // when we can't go back. Nonetheless, we will still check anyway.
                if (webView.canGoBack()) {
                    webView.goBack()
                }
            }
        }

        webView = WebView(this)
        vrProjection = VrWebPageProjection(webView, getString(R.string.help_loading_title), webView::loadUrl)
        setContentView(webView)

        // These allow the user to zoom the page
        webView.settings.builtInZoomControls = true
        webView.settings.displayZoomControls = false

        // This sets the view to display the whole page by default
        webView.settings.useWideViewPort = true
        webView.settings.loadWithOverviewMode = true

        // This allows the links to places on the same page to work
        webView.settings.javaScriptEnabled = true

        webView.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                vrProjection.showText(getString(R.string.help_loading_title), getString(R.string.help_loading_msg))
                if (loadingDialog == null) {
                    loadingDialog = SpinnerDialog.displayDialog(
                        this@HelpActivity,
                        resources.getString(R.string.help_loading_title),
                        resources.getString(R.string.help_loading_msg),
                        false
                    )
                }
                refreshBackDispatchState()
            }

            override fun onPageFinished(view: WebView, url: String) {
                loadingDialog?.dismiss()
                loadingDialog = null
                vrProjection.refresh()
                refreshBackDispatchState()
            }
        }

        webView.loadUrl(intent.data.toString())
    }

    internal fun vrScenePage(): VrScenePage = vrProjection.page {
        if (webView.canGoBack()) webView.goBack() else onBackPressed()
    }

    private fun refreshBackDispatchState() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (webView.canGoBack() && !backCallbackRegistered) {
                onBackInvokedDispatcher.registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, onBackInvokedCallback!!
                )
                backCallbackRegistered = true
            } else if (!webView.canGoBack() && backCallbackRegistered) {
                onBackInvokedDispatcher.unregisterOnBackInvokedCallback(onBackInvokedCallback!!)
                backCallbackRegistered = false
            }
        }
    }

    override fun onDestroy() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (backCallbackRegistered) {
                onBackInvokedDispatcher.unregisterOnBackInvokedCallback(onBackInvokedCallback!!)
            }
        }
        vrProjection.dispose()
        loadingDialog?.dismiss()
        loadingDialog = null
        webView.webViewClient = WebViewClient()
        (webView.parent as? android.view.ViewGroup)?.removeView(webView)
        webView.stopLoading()
        webView.destroy()
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // Back goes back through the WebView history
        // until no more history remains
        if (webView.canGoBack()) {
            webView.goBack()
        } else {
            @Suppress("DEPRECATION")
            super.onBackPressed()
        }
    }
}
