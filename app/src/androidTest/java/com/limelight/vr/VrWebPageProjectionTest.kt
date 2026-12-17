package com.limelight.vr

import android.webkit.WebView
import android.webkit.WebViewClient
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VrWebPageProjectionTest {
    @Test fun documentTextAndLinksAreControllerCards() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val scenario = ActivityScenario.launch(ComponentActivity::class.java)
        val projectionRef = AtomicReference<VrWebPageProjection>()
        val openedUrl = AtomicReference<String>()
        try {
            scenario.onActivity { activity ->
                val webView = WebView(activity).apply {
                    settings.javaScriptEnabled = true
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView, url: String) {
                            projectionRef.get().refresh()
                        }
                    }
                }
                val projection = VrWebPageProjection(webView, "VR help", openedUrl::set)
                projectionRef.set(projection)
                activity.setContentView(webView)
                webView.loadDataWithBaseURL("https://example.test/help", """
                    <html><head><title>VR help article</title></head><body>
                    <h1>Visible help text</h1><p>Controller-readable article body.</p>
                    <a href="https://example.test/next">Next help topic</a>
                    <a href="javascript:void(0)">Invalid navigation</a>
                    <a href="file:///data/local">Local file</a>
                    </body></html>
                """.trimIndent(), "text/html", "UTF-8", null)
            }
            val deadline = SystemClock.elapsedRealtime() + 10_000
            var page: VrScenePage? = null
            while (SystemClock.elapsedRealtime() < deadline) {
                instrumentation.runOnMainSync { page = projectionRef.get().page {} }
                if (page?.cards?.any { it.key.startsWith("web-link-") && it.title == "Next help topic" } == true) break
                SystemClock.sleep(50)
            }
            val loaded = checkNotNull(page)
            assertTrue(loaded.cards.any { it.key.startsWith("web-link-") && it.title == "Next help topic" })
            assertEquals(1, loaded.cards.count { it.key.startsWith("web-link-") })
            assertTrue(loaded.title.contains("VR help article"))
            assertTrue(loaded.cards.any { it.title.contains("Visible help text") })
            val link = checkNotNull(loaded.cards.firstOrNull { it.key.startsWith("web-link-") && it.title == "Next help topic" })
            instrumentation.runOnMainSync { link.activate?.invoke() }
            assertEquals("https://example.test/next", openedUrl.get())
        } finally {
            scenario.onActivity { projectionRef.get()?.dispose() }
            scenario.close()
        }
    }
}
