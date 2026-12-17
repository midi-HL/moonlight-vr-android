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
                val projection = VrWebPageProjection(webView, "VR help", openedUrl::set, formUrl = "https://example.test/")
                projectionRef.set(projection)
                activity.setContentView(webView)
                webView.loadDataWithBaseURL("https://example.test/help", """
                    <html><head><title>VR help article</title></head><body>
                    <h1>Visible help text</h1><p>Controller-readable article body.</p>
                    <a role="button" href="https://example.test/next">Next help topic</a>
                    <a href="javascript:void(0)">Invalid navigation</a>
                    <a href="file:///data/local">Local file</a>
                    <input id="hostname" aria-label="Host" value="Desk">
                    <input type="password" aria-label="Secret" value="NeverShown">
                    <input type="hidden" value="HiddenValue">
                    <input type="checkbox" id="active" aria-label="Active">
                    <select id="mode" aria-label="Mode">
                      <option>First</option><option disabled>Disabled</option><option>Last</option>
                    </select>
                    <button disabled>Unavailable</button>
                    <button style="display:none">Invisible</button>
                    <button onclick="setTimeout(function() {
                        var completed=document.getElementById('active').checked &amp;&amp;
                            document.getElementById('mode').selectedIndex===2 &amp;&amp;
                            document.getElementById('hostname').value==='New host';
                        if(completed) document.title='Updated';
                    }, 300)">Apply</button>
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
            val controls = loaded.cards.filter { it.key.startsWith("web-form-") }.associateBy { it.title }
            assertEquals(setOf("Host", "Active", "Mode", "Apply", "Unavailable"), controls.keys)
            assertTrue(loaded.cards.none { it.status == "NeverShown" || it.status == "HiddenValue" })
            assertTrue(!controls.getValue("Unavailable").enabled)
            assertEquals("Desk", controls.getValue("Host").input?.initial)
            assertEquals("First", controls.getValue("Mode").status)
            instrumentation.runOnMainSync {
                checkNotNull(controls.getValue("Host").input).save("New host")
                checkNotNull(controls.getValue("Active").activate).invoke()
                checkNotNull(controls.getValue("Mode").adjust).invoke(1)
                checkNotNull(controls.getValue("Apply").activate).invoke()
            }
            val updateDeadline = SystemClock.elapsedRealtime() + 10_000
            while (SystemClock.elapsedRealtime() < updateDeadline) {
                instrumentation.runOnMainSync { page = projectionRef.get().page {} }
                if (page?.title == "Updated") break
                SystemClock.sleep(60)
            }
            val updated = checkNotNull(page)
            assertEquals("Updated", updated.title)
            assertEquals(loaded.id, updated.id)
            assertTrue(updated.cards.any { it.title == "Active" && it.checked == true })
            assertTrue(updated.cards.any { it.title == "Mode" && it.status == "Last" })
        } finally {
            scenario.onActivity { projectionRef.get()?.dispose() }
            scenario.close()
        }
    }
}
