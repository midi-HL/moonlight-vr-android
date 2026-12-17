package com.limelight.vr

import android.graphics.Paint
import android.os.SystemClock
import android.webkit.WebView
import androidx.core.net.toUri
import com.limelight.R
import org.json.JSONObject
import org.json.JSONTokener

/** Snapshot only when the VR scene requests a page. 2D browsing never runs this script. */
internal class VrWebPageProjection(
    private val webView: WebView,
    private val pageTitle: String,
    private val openUrl: (String) -> Unit,
    private val evaluate: (String, (String) -> Unit) -> Unit = { script, result ->
        webView.evaluateJavascript(script) { result(it ?: "null") }
    },
    formUrl: String? = null,
) {
    private val form = formUrl?.let(::VrWebForm)
    private val snapshotScript = if (form == null) SCRIPT else SCRIPT.replace("controls:[]", "controls:" + form.snapshot)
    private var nextSnapshot = Long.MAX_VALUE
    private var lastEncoded: String? = null
    private var snapshotNumber = 0
    private var revision = 0
    private var disposed = false
    private var needsSnapshot = false
    private var title = pageTitle
    private var cards = emptyList<VrSceneCard>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 34f }

    fun refresh() {
        if (disposed) return
        revision++
        lastEncoded = null
        showLinks = false
        cards = emptyList()
        needsSnapshot = true
        VrSession.onWindowDirty?.invoke()
    }

    fun dispose() {
        disposed = true
        lastEncoded = null
        revision++
        cards = emptyList()
    }

    fun showText(title: String, text: String) {
        if (disposed) return
        revision++
        nextSnapshot = Long.MAX_VALUE
        lastEncoded = null
        needsSnapshot = false
        showLinks = false
        this.title = title
        cards = paragraphs(text)
        VrSession.onWindowDirty?.invoke()
    }

    private fun paragraphs(text: String): List<VrSceneCard> = buildList {
        // The scene cursor pages these rows directly. Scrolling the hidden WebView would
        // leave exactly the same paragraphs in the headset.
        val whitespace = Regex("\\s+")
        for (line in text.lineSequence()) {
            val clean = line.trim().replace(whitespace, " ")
            var start = 0
            while (start < clean.length) {
                var end = start + paint.breakText(clean, start, clean.length, true, 900f, null).coerceAtLeast(1)
                if (end < clean.length) {
                    val space = clean.lastIndexOf(' ', end)
                    if (space > (start + end) / 2) end = space
                    if (clean[end - 1].isHighSurrogate()) end++
                }
                add(VrSceneCard("web-text-$size", clean.substring(start, end)))
                start = if (clean.getOrNull(end) == ' ') end + 1 else end
            }
        }
    }

    private fun snapshot() {
        needsSnapshot = false
        val owner = revision
        val number = ++snapshotNumber
        nextSnapshot = Long.MAX_VALUE
        evaluate(snapshotScript) { encoded ->
            if (disposed || revision != owner || number != snapshotNumber) return@evaluate
            if (form != null) nextSnapshot = SystemClock.uptimeMillis() + 800
            if (encoded == lastEncoded) return@evaluate
            lastEncoded = encoded
            val value = runCatching { JSONTokener(encoded).nextValue() as? JSONObject }.getOrNull()
            title = value?.optString("title").orEmpty().ifBlank { pageTitle }
            val body = paragraphs(value?.optString("text").orEmpty())
            val links = buildList {
                val links = value?.optJSONArray("links") ?: return@buildList
                for (i in 0 until links.length()) {
                    val link = links.optJSONObject(i) ?: continue
                    val url = link.optString("url")
                    val uri = url.toUri()
                    if (uri.scheme !in setOf("http", "https") || uri.host.isNullOrBlank() || uri.userInfo != null) continue
                    val name = link.optString("text").trim().ifBlank { uri.host.orEmpty() }
                    add(VrSceneCard("web-link-$i", name, detail = uri.host.orEmpty(), activate = {
                        if (!disposed && revision == owner) openUrl(url)
                    }))
                }
            }
            val controls = value?.optJSONArray("controls")
            val fields = if (form != null && controls != null) {
                form.cards(controls, webView.context.getString(R.string.vr_scene_adjust)) { action ->
                    if (!disposed && owner == revision) {
                        evaluate(action) {
                            if (!disposed && owner == revision) {
                                needsSnapshot = true
                                VrSession.onWindowDirty?.invoke()
                            }
                        }
                    }
                }
            } else emptyList()
            if (links.isEmpty()) showLinks = false
            cards = buildList {
                if (links.isNotEmpty() && body.size + fields.size >= 5) {
                    add(VrSceneCard("web-links", webView.context.getString(R.string.vr_scene_more_actions),
                        status = links.size.toString()) { showLinks = true })
                }
                addAll(fields)
                addAll(body)
                addAll(links)
                if (isEmpty()) add(VrSceneCard("web-reload", webView.context.getString(R.string.display_scale_refresh)) {
                    if (!disposed) webView.reload()
                })
            }
            VrSession.onWindowDirty?.invoke()
        }
    }

    private var showLinks = false

    fun page(back: () -> Unit): VrScenePage {
        if (!disposed && (needsSnapshot || SystemClock.uptimeMillis() >= nextSnapshot)) snapshot()
        val visible = if (showLinks) cards.filter { it.key.startsWith("web-link-") } else cards
        return VrScenePage("web-$revision-$showLinks", title, visible, back = {
            if (showLinks) showLinks = false else back()
        })
    }

    private companion object {
        const val SCRIPT = """(function(){
            var links=[],nodes=document.querySelectorAll('a[href]');
            for(var i=0;i<nodes.length&&links.length<200;i++){
                var e=nodes[i],r=e.getBoundingClientRect();
                if(r.width>0&&r.height>0&&getComputedStyle(e).visibility!=='hidden')
                    links.push({text:(e.innerText||e.getAttribute('aria-label')||'').slice(0,256),url:e.href});
            }
            return {controls:[],title:document.title||'',text:document.body?document.body.innerText.slice(0,60000):'',links:links};
        })()"""
    }
}
