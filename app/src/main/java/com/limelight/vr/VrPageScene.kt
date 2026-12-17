package com.limelight.vr

import android.app.Activity
import android.graphics.*
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.text.TextPaint
import android.text.TextUtils
import android.view.View
import androidx.core.content.ContextCompat
import androidx.core.graphics.withClip
import androidx.core.graphics.withScale
import com.limelight.Game
import com.limelight.R
import com.limelight.preferences.StreamSettings

/** A transparent scene with a page, a separate dock texture, and a stream telemetry plane. */
internal class VrPageScene(
    private val activity: Activity,
    val actions: VrSceneActions = VrSceneActions(activity),
    private val isVideoHost: Boolean = activity is Game,
    private val performance: () -> com.limelight.binding.video.PerformanceInfo? = { (activity as? Game)?.vrPerformance() },
) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val medium = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    private val mint = Color.rgb(115, 243, 219)
    private val secondary = Color.rgb(180, 203, 222)
    private val base = Color.argb(245, 12, 22, 39)
    private val selected = Color.rgb(29, 70, 86)
    private val icons = mutableMapOf<Int, Drawable?>()

    private fun label(c: Canvas, s: String, x: Float, y: Float, width: Float, size: Float,
                      color: Int = Color.WHITE, align: Paint.Align = Paint.Align.LEFT) {
        text.textSize = size
        text.textAlign = align
        text.typeface = medium
        text.color = color
        val line = TextUtils.ellipsize(s.replace('\n', ' '), text, width, TextUtils.TruncateAt.END)
        c.drawText(line.toString(), x, y - (text.ascent() + text.descent()) / 2, text)
    }

    private fun plate(c: Canvas, r: RectF, radius: Float, color: Int, active: Boolean = false) {
        paint.color = color
        c.drawRoundRect(r, radius, radius, paint)
        paint.color = if (active) mint else Color.argb(72, 150, 190, 216)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = if (active) 7f else 2f
        c.drawRoundRect(r, radius, radius, paint)
        paint.style = Paint.Style.FILL
    }

    private fun icon(res: Int) = icons.getOrPut(res) {
        ContextCompat.getDrawable(activity, res)?.mutate()?.also { it.setTint(mint) }
    }

    private fun glyph(c: Canvas, d: Drawable?, x: Float, y: Float, size: Int) {
        if (d == null) return
        val l = (x - size * .5f).toInt()
        val t = (y - size * .5f).toInt()
        d.setBounds(l, t, l + size, t + size)
        d.draw(c)
    }

    val scanner get() = activity is VrScanActivity
    val connecting get() = (activity as? Game)?.progressOverlay?.isShowing() == true

    fun drawPage(c: Canvas, root: View, modal: Boolean) {
        if (isVideoHost && !modal) {
            if (connecting) {
                val (title, detail) = (activity as Game).progressOverlay?.vrStatus() ?: return
                plate(c, RectF(180f, 290f, 1420f, 610f), 46f, base)
                label(c, title, 800f, 386f, 1150f, 52f, mint, Paint.Align.CENTER)
                label(c, detail, 800f, 493f, 1150f, 36f, secondary, Paint.Align.CENTER)
            } else performance()?.let { drawStats(c, it) }
            return
        }
        c.withScale(c.width / 1600f, c.height / 900f) {
            val page = if (scanner && !modal) null else actions.content(root, modal)
            val backdrop = Color.argb((245 * (page?.opacity ?: 1f).coerceIn(0f, 1f)).toInt(), 12, 22, 39)
            val panel = RectF(12f, 12f, 1588f, 888f)
            plate(c, panel, 48f, backdrop)
            c.withClip(Path().apply { addRoundRect(panel, 48f, 48f, Path.Direction.CW) }) {
                if (activity is VrScanActivity && !modal) {
                    val preview = RectF(60f, 42f, 1540f, 744f)
                    if (!activity.drawPreview(c, preview)) {
                        label(c, activity.getString(R.string.vr_scene_camera), 800f, 392f, 1400f, 42f, mint, Paint.Align.CENTER)
                    } else {
                        paint.color = mint
                        paint.strokeWidth = 6f
                        for (x in listOf(548f, 1052f)) for (y in listOf(160f, 626f)) {
                            c.drawLine(x, y, x + if (x < 800f) 48f else -48f, y, paint)
                            c.drawLine(x, y, x, y + if (y < 410f) 48f else -48f, paint)
                        }
                    }
                    label(c, activity.getString(R.string.qr_scan_prompt), 800f, 813f, 1450f, 36f, Color.WHITE, Paint.Align.CENTER)
                } else {
                    drawPageContents(c, checkNotNull(page), modal)
                }
            }
        }
    }

    /** Rebuilds native dialogs as VR cards. The window's 2D pixels are never projected. */
    fun drawDialog(c: Canvas, root: View, dimAmount: Float) {
        val sx = c.width / 1600f
        val sy = c.height / 900f
        val panel = RectF(12f * sx, 12f * sy, 1588f * sx, 888f * sy)
        c.withClip(Path().apply { addRoundRect(panel, 48f * sx, 48f * sy, Path.Direction.CW) }) {
            if (dimAmount > 0f) {
                paint.color = Color.argb((dimAmount.coerceIn(0f, 1f) * 175f).toInt(), 0, 0, 0)
                c.drawRect(0f, 0f, c.width.toFloat(), c.height.toFloat(), paint)
            }
            drawPage(c, root, modal = true)
        }
    }

    private fun drawPageContents(c: Canvas, page: VrScenePage, modal: Boolean) {
        val index = actions.navigation.selected(page.id, page.keys, page.initial)
        val first = index / page.capacity * page.capacity
        val pages = (page.cards.size + page.capacity - 1) / page.capacity
        paint.color = mint
        c.drawRoundRect(54f, 49f, 65f, 105f, 6f, 6f, paint)
        label(c, page.title, 90f, 76f, 1070f, 54f)
        if (pages > 1) label(c, "‹    " + (index / page.capacity + 1) + "   /   " + pages + "    ›",
            1536f, 76f, 335f, 39f, mint, Paint.Align.RIGHT)
        label(c, page.subtitle, 57f, 144f, 1485f, 32f, secondary)
        if (page.cards.isEmpty()) label(c, activity.getString(R.string.vr_scene_wait),
            800f, 430f, 1400f, 44f, secondary, Paint.Align.CENTER)
        val rows = page.capacity / page.columns
        val step = 1512f / page.columns
        if (page.input) {
            val preview = RectF(58f, 164f, 1542f, 248f)
            plate(c, preview, 22f, Color.rgb(19, 33, 49))
            label(c, activity.getString(R.string.vr_scene_keyboard_preview), 83f, 184f, 350f, 21f, mint)
            label(c, page.inputPreview.orEmpty(), 83f, 220f, 1430f, 34f, Color.WHITE)
        }
        val contentTop = if (page.input) 260f else 194f
        val height = (806f - contentTop) / rows
        for (i in first until minOf(first + page.capacity, page.cards.size)) {
            val x = 54f + (i - first) % page.columns * step
            val y = contentTop + (i - first) / page.columns * height
            val box = RectF(x, y, x + step - 20f, y + height - 14f)
            val focused = index == i && (modal || !actions.dock.focused)
            val item = page.cards[i]
            val color = if (item.enabled) Color.WHITE else secondary
            val background = if (focused) selected else if (page.input) when {
                item.key.contains("delete") -> Color.rgb(65, 39, 54)
                item.key.contains("shift") || item.key.contains("symbols") || item.key.contains("text") -> Color.rgb(27, 59, 67)
                item.key.contains("space") -> Color.rgb(30, 48, 63)
                item.key.contains("done") || item.key.contains("clear") -> Color.rgb(33, 62, 55)
                else -> Color.rgb(30, 43, 59)
            } else Color.rgb(26, 41, 62)
            val opacity = (255 * page.opacity.coerceIn(0f, 1f)).toInt()
            plate(c, box, 25f, (background and 0xffffff) or (opacity shl 24), focused)
            when {
                page.input -> {
                    val size = if (item.title.length > 4) 34f else if (item.title.length > 1) 42f else 56f
                    label(c, item.title, box.centerX(), box.centerY(), box.width() - 14f, size, color, Paint.Align.CENTER)
                }
                page.grid -> {
                    val art = (item.icon as? BitmapDrawable)?.bitmap
                    if (art != null && !art.isRecycled && (android.os.Build.VERSION.SDK_INT < 26 ||
                            art.config != Bitmap.Config.HARDWARE)) {
                        c.withClip(Path().apply { addRoundRect(box, 25f, 25f, Path.Direction.CW) }) {
                            val scale = maxOf(box.width() / art.width, box.height() / art.height)
                            val dx = art.width * scale / 2
                            val dy = art.height * scale / 2
                            c.drawBitmap(art, null, RectF(box.centerX()-dx, box.centerY()-dy, box.centerX()+dx, box.centerY()+dy), paint)
                            paint.shader = LinearGradient(x, y, x, box.bottom, 0x22000000, 0xee071020.toInt(), Shader.TileMode.CLAMP)
                            c.drawRect(box, paint)
                            paint.shader = null
                        }
                        if (focused) plate(c, box, 25f, Color.TRANSPARENT, true)
                    } else {
                        val symbol = item.icon?.takeUnless { it is BitmapDrawable }?.mutate()
                        symbol?.setTint(mint)
                        glyph(c, symbol ?: icon(R.drawable.phc_perf_monitor), box.centerX(), y + 82f, 90)
                    }
                    label(c, item.title, x+27f, box.bottom-47f, box.width()-54, 34f, color)
                    label(c, item.detail, x+27f, box.bottom-17f, box.width()-54, 24f, secondary)
                    label(c, item.status, box.right-22f, y+32f, box.width()-42f, 28f, mint, Paint.Align.RIGHT)
                }
                else -> {
                    val titleY = if (item.detail.isBlank()) box.centerY() else y+31
                    label(c, item.title, x+32, titleY, 938f, 34f, color)
                    label(c, item.detail, x+32, y+75, 950f, 26f, secondary)
                    val accent = if (item.enabled) mint else secondary
                    when {
                        item.checked != null -> {
                            val cy = box.centerY()
                            val end = box.right - 32f
                            paint.color = if (item.checked) accent else Color.rgb(75, 95, 116)
                            c.drawRoundRect(end - 96f, cy - 25f, end, cy + 25f, 25f, 25f, paint)
                            paint.color = if (item.checked) base else Color.WHITE
                            c.drawCircle(end - if (item.checked) 25f else 71f, cy, 18f, paint)
                            label(c, item.status, end - 120f, cy, 300f, 32f, accent, Paint.Align.RIGHT)
                        }
                        item.adjust != null -> {
                            val cx = box.right - 236f
                            label(c, "‹", cx - 187f, box.centerY(), 50f, 55f, accent, Paint.Align.CENTER)
                            label(c, "›", cx + 187f, box.centerY(), 50f, 55f, accent, Paint.Align.CENTER)
                            label(c, item.status, cx, box.centerY() - 8f, 308f, 34f, accent, Paint.Align.CENTER)
                            item.fraction?.let { position ->
                                val left = cx - 144f
                                val cy = box.centerY() + 25f
                                paint.color = Color.rgb(78, 98, 117)
                                c.drawRoundRect(left, cy, left + 288f, cy + 7f, 4f, 4f, paint)
                                paint.color = accent
                                c.drawRoundRect(left, cy, left + 288f * position.coerceIn(0f, 1f), cy + 7f, 4f, 4f, paint)
                            }
                        }
                        else -> label(c, item.status, box.right-28, box.centerY(), 440f, 32f, accent, Paint.Align.RIGHT)
                    }
                }
            }
        }
        val hint = when {
            page.input -> R.string.vr_scene_input
            page.cards.getOrNull(index)?.adjust != null -> R.string.vr_panel_hint
            modal -> R.string.vr_scene_confirm_hint
            else -> R.string.vr_scene_dock_hint
        }
        val extras = if (page.cards.getOrNull(index)?.options != null) "     X  " + activity.getString(R.string.vr_scene_tools) else ""
        val paging = if (pages > 1) "     " + activity.getString(R.string.vr_scene_pages) else ""
        if (page.input) {
            drawInputHint(c, 405f, "A", R.string.vr_scene_keyboard_type, Color.rgb(37, 179, 111))
            drawInputHint(c, 650f, "X", R.string.vr_scene_keyboard_delete, Color.rgb(62, 132, 231))
            drawInputHint(c, 900f, "Y", R.string.vr_scene_keyboard_done, Color.rgb(227, 177, 48))
            drawInputHint(c, 1145f, "B", R.string.vr_scene_keyboard_back, Color.rgb(221, 74, 87))
        } else label(c, activity.getString(hint) + extras + paging, 800f, 840f, 1500f, 30f, secondary, Paint.Align.CENTER)
    }

    private fun drawInputHint(c: Canvas, x: Float, key: String, labelRes: Int, color: Int) {
        paint.color = color
        c.drawCircle(x, 840f, 18f, paint)
        label(c, key, x, 840f, 30f, 22f, Color.WHITE, Paint.Align.CENTER)
        label(c, activity.getString(labelRes), x + 30f, 840f, 170f, 27f, secondary)
    }

    fun drawDock(c: Canvas) {
        c.withScale(c.width / 1500f, c.height / 300f) {
            plate(c, RectF(12f, 61f, 1488f, 239f), 89f, Color.argb(225, 13, 27, 43))
            val names = listOf(R.string.vr_scene_hosts, R.string.vr_scene_settings_title,
                R.string.vr_scene_back, R.string.vr_scene_recenter, R.string.vr_panel_exit)
            val symbols = listOf(R.drawable.phc_host, R.drawable.phc_settings, R.drawable.ic_arrow_back_24,
                R.drawable.ic_vr_headset, R.drawable.phc_perf_monitor)
            val dock = actions.dock
            for (i in names.indices) {
                val x = 34f + 286f * i
                val active = dock.focused && dock.selectedIndex == i
                val current = !dock.focused && i == (if (activity is StreamSettings) 1 else 0)
                if (active || current) plate(c, RectF(x, 80f, x+286, 220f), 70f, selected, active)
                glyph(c, icon(symbols[i]), x + 47, 150f, 46)
                label(c, if (i == 4) "2D" else activity.getString(names[i]), x + 81, 150f, 189f, 35f,
                    if (active || current) mint else Color.WHITE)
            }
        }
    }

    private fun drawStats(c: Canvas, info: com.limelight.binding.video.PerformanceInfo) {
        plate(c, RectF(3f, 3f, 477f, 797f), 34f, base)
        label(c, activity.getString(R.string.vr_scene_stream_title), 32f, 60f, 400f, 39f, mint)
        label(c, "${info.initialWidth} × ${info.initialHeight}", 32f, 131f, 418f, 49f)
        val rows = listOf(
            R.string.perf_rd_fps to "%.1f FPS".format(info.renderedFps),
            R.string.perf_rx_fps to "%.1f FPS".format(info.receivedFps),
            R.string.perf_bandwidth to (info.bandWidth ?: "—"),
            R.string.perf_network_rtt to if (info.rttInfo == -1L) "—" else "${info.rttInfo ushr 32} ms",
            R.string.vr_scene_jitter to if (info.rttInfo == -1L) "—" else "${info.rttInfo and 0xffffffffL} ms",
            R.string.perf_frame_loss to "%.1f %%".format(info.lostFrameRate),
            R.string.perf_decode_time to "%.2f ms".format(info.decodeTimeMs))
        rows.forEachIndexed { i, (name, value) ->
            label(c, activity.getString(name), 30f, 210f + i*85, 220f, 28f, secondary)
            label(c, value, 450f, 210f + i*85, 190f, 29f, Color.WHITE, Paint.Align.RIGHT)
        }
    }
}
