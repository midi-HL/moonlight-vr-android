package com.limelight.handbook

import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.widget.FrameLayout
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.limelight.HelpActivity
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HandbookDocumentFragmentTest {
    @get:Rule
    val activityRule = ActivityScenarioRule<HelpActivity>(
        Intent(ApplicationProvider.getApplicationContext(), HelpActivity::class.java)
            .setData(Uri.parse("about:blank"))
    )

    private var webView: LockedHandbookWebView? = null
    private val rendered = AtomicInteger()
    private val routed = AtomicBoolean(false)

    @After
    fun cleanup() {
        activityRule.scenario.onActivity {
            webView?.apply {
                onDocumentRendered = null
                stopLoading()
                (parent as? FrameLayout)?.removeView(this)
                destroy()
            }
            webView = null
        }
    }

    @Test
    fun initialLoadScrollsToTheRequestedFragmentWithScriptsDisabled() {
        prepareWebView()
        loadAndAssertAnchor("https://www.alkaidlab.com/docs/guide/start.html", "initial-section")
    }

    @Test
    fun crossDocumentLoadAndHistoryRestoreScrollToTheirOwnFragments() {
        prepareWebView()
        val firstBase = "https://www.alkaidlab.com/docs/first.html"
        val secondBase = "https://www.alkaidlab.cn/docs/second.html?mode=compact"
        loadAndAssertAnchor(firstBase, "first-section")
        loadAndAssertAnchor(secondBase, "second-section")
        loadAndAssertAnchor(firstBase, "first-section")
    }

    private fun prepareWebView() {
        activityRule.scenario.onActivity { activity ->
            webView = createLockedHandbookWebView(
                context = activity,
                onNavigate = { routed.set(true) },
                onOpenExternal = { routed.set(true) }
            ).apply {
                onDocumentRendered = { rendered.incrementAndGet() }
            }
            activity.setContentView(FrameLayout(activity).apply {
                addView(
                    webView,
                    FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT
                    )
                )
            })
        }
    }

    private fun loadAndAssertAnchor(baseUrl: String, fragment: String) {
        val before = rendered.get()
        val page = requireNotNull(HandbookUrlPolicy.parse("$baseUrl#$fragment"))
        activityRule.scenario.onActivity {
            val view = requireNotNull(webView)
            view.renderStartedAtMs = SystemClock.elapsedRealtime().coerceAtLeast(1L)
            loadHandbookDocument(
                view,
                page,
                HandbookLoadResult.Success(
                    html = """
                        <!doctype html><html><head>
                        <meta name="viewport" content="width=device-width, initial-scale=1">
                        </head><body style="margin: 0">
                        <div style="height: 240vh">Document start</div>
                        <h2 id="$fragment">Target section</h2>
                        <div style="height: 240vh"></div>
                        </body></html>
                    """.trimIndent(),
                    baseUrl = baseUrl
                )
            )
        }

        waitUntil {
            var atAnchor = false
            activityRule.scenario.onActivity {
                val view = requireNotNull(webView)
                atAnchor = rendered.get() > before && view.height > 0 &&
                    view.scrollY >= 2 * view.height
            }
            atAnchor
        }
        activityRule.scenario.onActivity {
            val view = requireNotNull(webView)
            assertEquals("$baseUrl#$fragment", view.url)
            assertFalse(view.settings.javaScriptEnabled)
            assertTrue(view.settings.blockNetworkLoads)
            assertFalse(view.settings.allowFileAccess)
            assertFalse(view.settings.allowContentAccess)
        }
        assertFalse("Displaying the local document must not route another navigation", routed.get())
    }

    private fun waitUntil(condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 5_000L
        while (!condition() && SystemClock.uptimeMillis() < deadline) {
            SystemClock.sleep(50L)
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        }
        assertTrue(condition())
    }
}
