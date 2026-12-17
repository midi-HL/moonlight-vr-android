package com.limelight.vr

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import android.view.View
import com.limelight.R

/** Draws the controller menu onto its own stereo layer. */
class VrPanelView(context: Context) : View(context) {
    private val shape = Paint(Paint.ANTI_ALIAS_FLAG)
    private val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.25f
    }
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.4f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val regular = Typeface.create("sans-serif", Typeface.NORMAL)
    private val medium = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    private var widthPx = 1024
    private var heightPx = 576

    fun layoutFor(w: Int, h: Int) {
        widthPx = w
        heightPx = h
    }

    fun drawInto(canvas: Canvas, settings: VrSettings, selectedIndex: Int, editing: Boolean) {
        val save = canvas.save()
        val scale = minOf(widthPx / 1024f, heightPx / 576f)
        canvas.translate((widthPx - 1024f * scale) / 2f, (heightPx - 576f * scale) / 2f)
        canvas.scale(scale, scale)
        drawPanelBackground(canvas)
        round(canvas, 170f, 44f, 226f, 100f, 16f, focusFill)
        drawHeadsetMark(canvas, 198f, 72f)
        round(canvas, 170f, 112f, 854f, 113.5f, 0.75f, Color.argb(34, 197, 238, 242))
        line(canvas, context.getString(R.string.vr_panel_title), 244f, 79f, 450f, 35f, primaryText, true)
        val index = selectedIndex.coerceIn(VrQuickPanel.rows.indices)
        val window = VrQuickPanel.visibleWindowFor(index, 6)
        val section = context.getString(sectionLabel(VrQuickPanel.rows[index].key))
        line(canvas, section, 174f, 137f, 520f, 20f, secondary, true)
        val page = context.getString(R.string.vr_panel_position, index + 1, VrQuickPanel.rows.size)
        right(canvas, page, 842f, 137f, 19f, secondary)

        window.forEachIndexed { offset, i ->
            val row = VrQuickPanel.rows[i]
            val y = 151f + offset * 54f
            val selected = i == index
            val isEditing = selected && editing && row.kind == VrQuickPanel.Kind.RANGE
            if (selected) {
                round(canvas, 166f, y, 848f, y + 49f, 15f, if (isEditing) editingFill else focusFill)
                round(canvas, 174f, y + 10f, 180f, y + 39f, 3f, accent)
            }
            val iconColor = if (selected) accent else iconMuted
            round(canvas, 185f, y + 9f, 220f, y + 40f, 9f,
                if (selected) Color.argb(40, 141, 231, 218) else Color.argb(24, 177, 197, 216))
            drawRowIcon(canvas, row.key, 202.5f, y + 24.5f, iconColor)
            val label = context.getString(rowLabel(row.key))
            val current = VrQuickPanel.valueOf(settings, row.key)
            val color = if (row.key == "vr_exit") exitAccent else primaryText
            line(canvas, label, 232f, y + 33f, if (row.kind == VrQuickPanel.Kind.RANGE) 350f else 425f,
                24f, color, selected)
            when (row.kind) {
                VrQuickPanel.Kind.RANGE -> {
                    val fraction = ((current - row.min) / (row.max - row.min)).coerceIn(0f, 1f)
                    round(canvas, 594f, y + 21f, 715f, y + 28f, 3.5f, track)
                    if (fraction > 0f) round(canvas, 594f, y + 21f, 594f + fraction * 121f, y + 28f, 3.5f, accent)
                    round(canvas, 731f, y + 7f, 834f, y + 42f, 10f, if (isEditing) accent else chip)
                    right(canvas, rangeLabel(row, current), 823f, y + 32f, 20f, if (isEditing) surfaceMid else primaryText, true)
                }
                VrQuickPanel.Kind.TOGGLE -> {
                    val on = current >= 0.5f
                    val state = toggleLabel(row, on)
                    right(canvas, state, 761f, y + 32f, 19f, secondary)
                    round(canvas, 773f, y + 12f, 832f, y + 38f, 13f, if (on) accent else track)
                    shape.color = if (on) surfaceMid else secondary
                    canvas.drawCircle(if (on) 818f else 787f, y + 25f, 9f, shape)
                }
                VrQuickPanel.Kind.ACTION -> {
                    right(canvas, "A", 818f, y + 33f, 23f, if (selected) accent else secondary, true)
                }
            }
        }

        val marks = VrQuickPanel.rows.size - window.count()
        if (marks > 0) {
            val height = 312f
            val thumb = height * window.count() / VrQuickPanel.rows.size
            val y = 153f + (height - thumb) * window.first / marks
            round(canvas, 858f, 153f, 862f, 465f, 2f, track)
            round(canvas, 858f, y, 862f, y + thumb, 2f, accent)
        }
        rule(canvas, 169f, 488f, 855f)
        val hint = if (editing) R.string.vr_panel_edit_hint else R.string.vr_panel_hint
        line(canvas, context.getString(hint), 174f, 527f, 672f, 21f, secondary, true)
        canvas.restoreToCount(save)
    }

    private val focusStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 6f
    }

    private fun toolBackground(canvas: Canvas, keys: Boolean = false) {
        val right = canvas.width - 3f
        val bottom = canvas.height - 3f
        backgroundPaint.shader = if (keys) null else LinearGradient(
            0f, 0f, right, bottom, Color.rgb(22, 46, 53), surfaceBottom, Shader.TileMode.CLAMP)
        backgroundPaint.color = Color.rgb(16, 18, 24)
        canvas.drawRoundRect(3f, 3f, right, bottom, 36f, 36f, backgroundPaint)
        backgroundPaint.shader = null
        border.color = Color.rgb(80, 96, 114)
        canvas.drawRoundRect(3f, 3f, right, bottom, 36f, 36f, border)
    }

    private fun centered(canvas: Canvas, label: String, x: Float, y: Float, width: Float, size: Float, color: Int) {
        textStyle(size, color, true)
        val measured = text.measureText(label)
        if (measured > width) text.textSize = size * width / measured
        canvas.drawText(label, x - text.measureText(label) / 2, y - (text.ascent() + text.descent()) / 2, text)
    }

    internal fun drawDock(canvas: Canvas, selected: VrDockAction?) {
        toolBackground(canvas)
        for (action in VrDockAction.entries) {
            val x = 210f + action.ordinal * 360f
            val focused = selected == action
            val color = if (focused) pink else primaryText
            if (focused) {
                round(canvas, x - 170f, 25f, x + 170f, 275f, 31f, keyFocus)
                focusStroke.color = pink
                canvas.drawRoundRect(x - 170f, 25f, x + 170f, 275f, 31f, 31f, focusStroke)
            }
            val save = canvas.save()
            canvas.translate(x, 115f)
            canvas.scale(5f, 5f)
            iconPaint.color = color
            iconPaint.strokeWidth = 1.4f
            val label = when (action) {
                VrDockAction.RESUME -> {
                    canvas.drawPath(Path().apply {
                        moveTo(-5f, -9f)
                        lineTo(10f, 0f)
                        lineTo(-5f, 9f)
                        close()
                    }, iconPaint)
                    R.string.vr_tool_resume
                }
                VrDockAction.KEYBOARD -> {
                    canvas.drawRoundRect(-13f, -8f, 13f, 8f, 2f, 2f, iconPaint)
                    for (i in -2..2) {
                        canvas.drawPoint(i * 4f, -4f, iconPaint)
                        canvas.drawPoint(i * 4f, 0f, iconPaint)
                    }
                    canvas.drawLine(-6f, 4f, 6f, 4f, iconPaint)
                    R.string.vr_tool_keyboard
                }
                VrDockAction.SETTINGS -> {
                    for (i in -1..1) {
                        canvas.drawLine(-10f, i * 6f, 10f, i * 6f, iconPaint)
                        canvas.drawCircle(if (i == 0) 4f else -3f, i * 6f, 1.6f, iconPaint)
                    }
                    R.string.vr_tool_settings
                }
                VrDockAction.RECENTER -> {
                    drawRowIcon(canvas, "vr_recenter_now", 0f, 0f, color)
                    R.string.vr_tool_center
                }
            }
            iconPaint.strokeWidth = 2.4f
            canvas.restoreToCount(save)
            centered(canvas, context.getString(label), x, 208f, 312f, 48f, color)
        }
    }

    internal fun drawKeyboard(canvas: Canvas, keys: VrKeyboard) {
        toolBackground(canvas)
        line(canvas, context.getString(R.string.vr_tool_keyboard), 56f, 58f, 530f, 40f, primaryText, true)
        val layerLabel = when (keys.layer) {
            VrKeyboard.Layer.TEXT -> context.getString(R.string.vr_tool_keyboard_text_layer)
            VrKeyboard.Layer.SYMBOLS -> context.getString(R.string.vr_tool_keyboard_symbols_layer)
            VrKeyboard.Layer.PC -> context.getString(R.string.vr_tool_keyboard_pc_layer)
        }
        line(canvas, layerLabel, 600f, 58f, 490f, 31f, accent, true)
        val selectedLabel = if (keys.selected.code == VrKeyboard.CLOSE)
            context.getString(R.string.vr_tool_close) else keys.label(keys.selected)
        round(canvas, 1354f, 21f, 1464f, 92f, 20f, focusFill)
        centered(canvas, selectedLabel, 1409f, 56f, 88f, 39f, primaryText)

        val desktop = keys.currentRows.size > 5
        val keyTop = if (desktop) 126f else 96f
        val rowStep = if (desktop) 66f else 84f
        val keyHeight = if (desktop) 56f else 68f
        val rowLeft = 44f
        val rowWidth = 1412f
        keys.currentRows.forEachIndexed { row, buttons ->
            val edges = keys.currentBoundaries[row]
            val top = keyTop + row * rowStep
            buttons.forEachIndexed { column, key ->
                val left = rowLeft + rowWidth * edges[column] + 4f
                val right = rowLeft + rowWidth * edges[column + 1] - 4f
                if (right - left < 18f) return@forEachIndexed
                val focused = row == keys.row && column == keys.column
                val label = when (key.kind) {
                    VrKeyboard.Kind.CLOSE -> context.getString(R.string.vr_tool_close)
                    VrKeyboard.Kind.SPACE -> "space"
                    else -> keys.label(key)
                }
                val mode = keys.mode(key.modifier)
                val fill = when {
                    mode == VrKeyboard.Mode.ONCE -> Color.rgb(37, 100, 168)
                    mode == VrKeyboard.Mode.LOCKED -> Color.rgb(255, 166, 72)
                    focused -> keyFocus
                    key.kind == VrKeyboard.Kind.ENTER -> Color.rgb(32, 77, 71)
                    key.kind == VrKeyboard.Kind.DELETE || key.kind == VrKeyboard.Kind.CLOSE -> Color.rgb(73, 43, 55)
                    key.kind == VrKeyboard.Kind.LAYER -> Color.rgb(28, 66, 72)
                    key.kind == VrKeyboard.Kind.SPACE -> Color.rgb(36, 56, 68)
                    key.kind == VrKeyboard.Kind.MODIFIER -> Color.rgb(43, 54, 72)
                    else -> Color.rgb(42, 54, 68)
                }
                val radius = if (key.kind == VrKeyboard.Kind.SPACE) 19f else 15f
                round(canvas, left, top, right, top + keyHeight, radius, fill)
                border.color = if (focused) accent else Color.argb(100, 176, 201, 220)
                border.strokeWidth = if (focused) 1.8f else 1f
                canvas.drawRoundRect(left, top, right, top + keyHeight, radius, radius, border)
                if (focused) {
                    focusStroke.color = pink
                    focusStroke.strokeWidth = 5f
                    canvas.drawRoundRect(left, top, right, top + keyHeight, radius, radius, focusStroke)
                }
                val color = when {
                    mode == VrKeyboard.Mode.LOCKED -> surfaceBottom
                    key.kind == VrKeyboard.Kind.DELETE || key.kind == VrKeyboard.Kind.CLOSE -> Color.rgb(255, 194, 207)
                    key.kind == VrKeyboard.Kind.LAYER || key.kind == VrKeyboard.Kind.ENTER -> accent
                    else -> Color.WHITE
                }
                val font = when {
                    label.length == 1 -> 42f
                    key.kind == VrKeyboard.Kind.SPACE -> 26f
                    label.length > 5 -> 25f
                    label.length > 3 -> 28f
                    else -> 32f
                }
                centered(canvas, label, (left + right) / 2, top + keyHeight / 2f, right - left - 12f, font, color)
            }
        }
        drawFaceHint(canvas, 126f, "A", context.getString(R.string.vr_tool_button_select), Color.rgb(34, 179, 112))
        drawFaceHint(canvas, 423f, "B", context.getString(R.string.vr_tool_close), Color.rgb(223, 72, 83))
        val xTarget = if (keys.layer == VrKeyboard.Layer.SYMBOLS) R.string.vr_tool_keyboard_text_layer
            else R.string.vr_tool_keyboard_symbols_layer
        val yTarget = if (keys.layer == VrKeyboard.Layer.PC) R.string.vr_tool_keyboard_text_layer
            else R.string.vr_tool_keyboard_pc_layer
        drawFaceHint(canvas, 735f, "X", context.getString(xTarget), Color.rgb(57, 128, 224))
        drawFaceHint(canvas, 1087f, "Y", context.getString(yTarget), Color.rgb(227, 177, 48))
    }

    private fun drawFaceHint(canvas: Canvas, x: Float, button: String, label: String, color: Int) {
        shape.color = color
        canvas.drawCircle(x + 14f, 548f, 15f, shape)
        centered(canvas, button, x + 14f, 548f, 27f, 18f, Color.WHITE)
        line(canvas, label, x + 39f, 556f, 160f, 24f, secondary, true)
    }

    internal fun drawStreamSettings(canvas: Canvas, settings: VrSettings, index: Int, editing: Boolean) {
        toolBackground(canvas)
        line(canvas, context.getString(R.string.vr_panel_title), 51f, 74f, 1140f, 47f, primaryText, true)
        val position = context.getString(R.string.vr_panel_position, index + 1, VrQuickPanel.rows.size)
        right(canvas, position, 1446f, 74f, 36f, secondary)
        VrQuickPanel.visibleWindowFor(index, 4).forEachIndexed { offset, i ->
            val row = VrQuickPanel.rows[i]
            val y = 101f + offset * 97f
            val focused = i == index
            val color = if (focused) accent else primaryText
            if (focused) {
                round(canvas, 32f, y, 1468f, y + 90f, 18f, if (editing) editingFill else focusFill)
                focusStroke.color = accent
                canvas.drawRoundRect(32f, y, 1468f, y + 90f, 18f, 18f, focusStroke)
            }
            val range = row.kind == VrQuickPanel.Kind.RANGE
            line(canvas, context.getString(rowLabel(row.key)), 73f, y + 61f, if (range) 710f else 940f,
                43f, if (row.key == "vr_exit") exitAccent else color, focused)
            val value = VrQuickPanel.valueOf(settings, row.key)
            if (range) {
                val fraction = ((value - row.min) / (row.max - row.min)).coerceIn(0f, 1f)
                round(canvas, 805f, y + 39f, 1125f, y + 51f, 6f, track)
                val x = 805f + fraction * 320f
                round(canvas, 805f, y + 39f, x, y + 51f, 6f, accent)
                shape.color = if (editing && focused) pink else accent
                canvas.drawCircle(x, y + 45f, 13f, shape)
            }
            val label = when (row.kind) {
                VrQuickPanel.Kind.ACTION -> "A"
                VrQuickPanel.Kind.RANGE -> rangeLabel(row, value)
                VrQuickPanel.Kind.TOGGLE -> toggleLabel(row, value >= 0.5f)
            }
            right(canvas, label, 1417f, y + 61f, 39f, color, true)
        }
        val hint = if (editing) R.string.vr_panel_edit_hint else R.string.vr_panel_hint
        line(canvas, context.getString(hint), 63f, 557f, 1374f, 37f, secondary)
    }

    private fun toggleLabel(row: VrQuickPanel.Row, on: Boolean): String =
        if (row.key == VrSettingsStore.K_CENTERED) {
            context.getString(if (on) R.string.vr_alignment_center else R.string.vr_alignment_bottom)
        } else context.getString(if (on) R.string.vr_panel_on else R.string.vr_panel_off)

    private fun rangeLabel(row: VrQuickPanel.Row, value: Float): String {
        if (row.key != VrSettingsStore.K_ENVIRONMENT_STYLE) return row.format(value)
        return context.getString(when (value.toInt()) {
            1 -> R.string.vr_tool_space
            2 -> R.string.vr_tool_grid
            else -> R.string.vr_tool_dusk
        })
    }

    private fun sectionLabel(key: String): Int = when (key) {
        VrSettingsStore.K_HEAD, VrSettingsStore.K_HEAD_SENS, VrSettingsStore.K_RECENTER ->
            R.string.vr_panel_tracking
        VrSettingsStore.K_DEAD_ZONE, VrSettingsStore.K_REPEAT -> R.string.vr_panel_controller
        "vr_recenter_now", "vr_exit", VrSettingsStore.K_ENABLED -> R.string.vr_panel_session
        else -> R.string.vr_panel_display
    }

    private fun rowLabel(key: String): Int = when (key) {
        VrSettingsStore.K_ENABLED -> R.string.title_vr_enabled
        VrSettingsStore.K_SCALE -> R.string.title_vr_scale
        VrSettingsStore.K_DISTANCE -> R.string.title_vr_distance
        VrSettingsStore.K_BRIGHTNESS -> R.string.title_vr_brightness
        VrSettingsStore.K_CURVATURE -> R.string.title_vr_curvature
        VrSettingsStore.K_HEAD -> R.string.title_vr_head_tracking
        VrSettingsStore.K_HEAD_SENS -> R.string.title_vr_head_sensitivity
        VrSettingsStore.K_IPD -> R.string.title_vr_ipd
        VrSettingsStore.K_DEAD_ZONE -> R.string.title_vr_dead_zone
        VrSettingsStore.K_REPEAT -> R.string.title_vr_repeat
        VrSettingsStore.K_RECENTER -> R.string.title_vr_recenter_on_enter
        VrSettingsStore.K_SCREEN_TO_LENS -> R.string.title_vr_screen_to_lens
        VrSettingsStore.K_TRAY -> R.string.title_vr_tray
        VrSettingsStore.K_CENTERED -> R.string.title_vr_centered
        VrSettingsStore.K_DISTORTION_K1 -> R.string.title_vr_distortion_k1
        VrSettingsStore.K_DISTORTION_K2 -> R.string.title_vr_distortion_k2
        VrSettingsStore.RESET_VIEWER -> R.string.title_vr_reset_viewer
        VrSettingsStore.K_V_FLIP -> R.string.title_vr_vertical_flip
        VrSettingsStore.K_ALIGN_LINE -> R.string.title_vr_align_line
        VrSettingsStore.K_ENVIRONMENT -> R.string.vr_tool_environment
        VrSettingsStore.K_ENVIRONMENT_STYLE -> R.string.vr_tool_style
        VrSettingsStore.K_SINGLE_EYE_TEST -> R.string.vr_tool_single_eye_test
        "vr_recenter_now" -> R.string.vr_panel_recenter
        "vr_exit" -> R.string.vr_panel_exit
        else -> R.string.vr_panel_title
    }

    private fun drawPanelBackground(canvas: Canvas) {
        val bounds = RectF(142f, 18f, 882f, 558f)
        val clip = Path().apply { addRoundRect(bounds, 30f, 30f, Path.Direction.CW) }
        val save = canvas.save()
        canvas.clipPath(clip)

        backgroundPaint.shader = LinearGradient(
            142f, 18f, 882f, 558f, intArrayOf(surfaceTop, surfaceMid, surfaceBottom),
            floatArrayOf(0f, 0.54f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawRect(bounds, backgroundPaint)
        backgroundPaint.shader = RadialGradient(
            238f, 67f, 460f, intArrayOf(Color.argb(52, 55, 183, 177), Color.TRANSPARENT),
            null, Shader.TileMode.CLAMP
        )
        canvas.drawRect(bounds, backgroundPaint)
        backgroundPaint.shader = RadialGradient(
            850f, 535f, 360f, intArrayOf(Color.argb(36, 120, 103, 210), Color.TRANSPARENT),
            null, Shader.TileMode.CLAMP
        )
        canvas.drawRect(bounds, backgroundPaint)
        backgroundPaint.shader = null

        // Fine, low-contrast lines add depth without competing with the controls.
        shape.color = Color.argb(10, 206, 237, 242)
        for (x in 166..858 step 48) canvas.drawLine(x.toFloat(), 130f, x.toFloat(), 478f, shape)
        for (y in 142..478 step 48) canvas.drawLine(166f, y.toFloat(), 856f, y.toFloat(), shape)
        canvas.restoreToCount(save)

        border.color = Color.argb(76, 181, 224, 228)
        canvas.drawRoundRect(bounds, 30f, 30f, border)
        border.color = Color.argb(24, 255, 255, 255)
        canvas.drawRoundRect(RectF(149f, 25f, 875f, 551f), 24f, 24f, border)
    }

    private fun drawHeadsetMark(canvas: Canvas, centerX: Float, centerY: Float) {
        iconPaint.color = accent
        iconPaint.strokeWidth = 2.8f
        canvas.drawArc(centerX - 13f, centerY - 11f, centerX + 13f, centerY + 12f,
            202f, 136f, false, iconPaint)
        canvas.drawRoundRect(centerX - 13f, centerY - 1f, centerX - 4f, centerY + 8f, 3.5f, 3.5f, iconPaint)
        canvas.drawRoundRect(centerX + 4f, centerY - 1f, centerX + 13f, centerY + 8f, 3.5f, 3.5f, iconPaint)
        canvas.drawLine(centerX - 4f, centerY + 3.5f, centerX + 4f, centerY + 3.5f, iconPaint)
        iconPaint.strokeWidth = 2.4f
    }

    private fun drawRowIcon(canvas: Canvas, key: String, cx: Float, cy: Float, color: Int) {
        iconPaint.color = color
        val l = cx - 9f
        val t = cy - 9f
        val r = cx + 9f
        val b = cy + 9f
        when (key) {
            VrSettingsStore.K_ENABLED -> {
                canvas.drawRoundRect(l, cy - 5f, r, cy + 5f, 4f, 4f, iconPaint)
                canvas.drawLine(cx, cy - 5f, cx, cy + 5f, iconPaint)
            }
            VrSettingsStore.K_SCALE -> {
                canvas.drawLine(cx - 6f, cy + 6f, cx + 6f, cy - 6f, iconPaint)
                canvas.drawLine(cx + 1f, cy - 6f, cx + 6f, cy - 6f, iconPaint)
                canvas.drawLine(cx + 6f, cy - 6f, cx + 6f, cy - 1f, iconPaint)
                canvas.drawLine(cx - 1f, cy + 6f, cx - 6f, cy + 6f, iconPaint)
                canvas.drawLine(cx - 6f, cy + 6f, cx - 6f, cy + 1f, iconPaint)
            }
            VrSettingsStore.K_DISTANCE -> {
                canvas.drawCircle(cx, cy, 6.5f, iconPaint)
                canvas.drawCircle(cx, cy, 2f, iconPaint)
                canvas.drawLine(cx - 9f, cy, cx - 7f, cy, iconPaint)
                canvas.drawLine(cx + 7f, cy, cx + 9f, cy, iconPaint)
            }
            VrSettingsStore.K_BRIGHTNESS -> {
                canvas.drawCircle(cx, cy, 4f, iconPaint)
                for (i in 0..7) {
                    val angle = Math.PI * i / 4.0
                    val x1 = cx + kotlin.math.cos(angle).toFloat() * 6.5f
                    val y1 = cy + kotlin.math.sin(angle).toFloat() * 6.5f
                    val x2 = cx + kotlin.math.cos(angle).toFloat() * 9f
                    val y2 = cy + kotlin.math.sin(angle).toFloat() * 9f
                    canvas.drawLine(x1, y1, x2, y2, iconPaint)
                }
            }
            VrSettingsStore.K_CURVATURE, VrSettingsStore.K_DISTORTION_K1, VrSettingsStore.K_DISTORTION_K2 -> {
                val path = Path().apply { moveTo(l, b - 1f); cubicTo(cx - 5f, cy - 4f, cx + 3f, cy - 4f, r, t + 1f) }
                canvas.drawPath(path, iconPaint)
                canvas.drawLine(l, cy, r, cy, iconPaint)
            }
            VrSettingsStore.K_HEAD -> {
                canvas.drawCircle(cx, cy, 6f, iconPaint)
                canvas.drawCircle(cx, cy, 2f, iconPaint)
                canvas.drawArc(l, t, r, b, 205f, 130f, false, iconPaint)
            }
            VrSettingsStore.K_HEAD_SENS -> {
                canvas.drawLine(l, cy - 5f, r, cy - 5f, iconPaint)
                canvas.drawLine(l, cy + 5f, r, cy + 5f, iconPaint)
                canvas.drawCircle(cx - 2f, cy - 5f, 2.4f, iconPaint)
                canvas.drawCircle(cx + 4f, cy + 5f, 2.4f, iconPaint)
            }
            VrSettingsStore.K_IPD -> {
                canvas.drawCircle(cx - 4.5f, cy, 3.2f, iconPaint)
                canvas.drawCircle(cx + 4.5f, cy, 3.2f, iconPaint)
                canvas.drawLine(cx - 1f, cy, cx + 1f, cy, iconPaint)
            }
            VrSettingsStore.K_DEAD_ZONE -> {
                canvas.drawCircle(cx, cy, 7f, iconPaint)
                canvas.drawCircle(cx, cy, 2.5f, iconPaint)
            }
            VrSettingsStore.K_REPEAT -> {
                canvas.drawArc(l, t, r, b, 205f, 125f, false, iconPaint)
                canvas.drawLine(cx + 6f, cy - 6f, cx + 9f, cy - 6f, iconPaint)
                canvas.drawLine(cx + 9f, cy - 6f, cx + 8f, cy - 3f, iconPaint)
                canvas.drawArc(l, t, r, b, 25f, 125f, false, iconPaint)
                canvas.drawLine(cx - 6f, cy + 6f, cx - 9f, cy + 6f, iconPaint)
                canvas.drawLine(cx - 9f, cy + 6f, cx - 8f, cy + 3f, iconPaint)
            }
            VrSettingsStore.K_RECENTER, VrSettingsStore.RESET_VIEWER, "vr_recenter_now" -> {
                canvas.drawCircle(cx, cy, 7.5f, iconPaint)
                canvas.drawCircle(cx, cy, 2f, iconPaint)
                canvas.drawLine(cx - 10f, cy, cx - 7.5f, cy, iconPaint)
                canvas.drawLine(cx + 7.5f, cy, cx + 10f, cy, iconPaint)
                canvas.drawLine(cx, cy - 10f, cx, cy - 7.5f, iconPaint)
                canvas.drawLine(cx, cy + 7.5f, cx, cy + 10f, iconPaint)
            }
            VrSettingsStore.K_SCREEN_TO_LENS -> {
                canvas.drawCircle(cx - 2f, cy - 2f, 5f, iconPaint)
                canvas.drawLine(cx + 2f, cy + 2f, cx + 8f, cy + 8f, iconPaint)
                canvas.drawLine(cx - 2f, cy - 5f, cx - 2f, cy + 1f, iconPaint)
                canvas.drawLine(cx - 5f, cy - 2f, cx + 1f, cy - 2f, iconPaint)
            }
            VrSettingsStore.K_V_FLIP, VrSettingsStore.K_TRAY, VrSettingsStore.K_CENTERED -> {
                canvas.drawLine(cx, t, cx, b, iconPaint)
                canvas.drawLine(cx, t, cx - 3f, t + 3f, iconPaint)
                canvas.drawLine(cx, t, cx + 3f, t + 3f, iconPaint)
                canvas.drawLine(cx, b, cx - 3f, b - 3f, iconPaint)
                canvas.drawLine(cx, b, cx + 3f, b - 3f, iconPaint)
            }
            VrSettingsStore.K_ALIGN_LINE -> {
                canvas.drawCircle(cx, cy, 6f, iconPaint)
                canvas.drawLine(cx, t, cx, cy - 3f, iconPaint)
                canvas.drawLine(cx, cy + 3f, cx, b, iconPaint)
                canvas.drawLine(l, cy, cx - 3f, cy, iconPaint)
                canvas.drawLine(cx + 3f, cy, r, cy, iconPaint)
            }
            "vr_exit" -> {
                canvas.drawRoundRect(l, t, r, b, 3f, 3f, iconPaint)
                canvas.drawLine(cx + 1f, cy, cx + 9f, cy, iconPaint)
                canvas.drawLine(cx + 9f, cy, cx + 5f, cy - 4f, iconPaint)
                canvas.drawLine(cx + 9f, cy, cx + 5f, cy + 4f, iconPaint)
            }
            else -> canvas.drawCircle(cx, cy, 6f, iconPaint)
        }
    }

    private fun round(canvas: Canvas, left: Float, top: Float, right: Float, bottom: Float, radius: Float, color: Int) {
        shape.color = color
        canvas.drawRoundRect(left, top, right, bottom, radius, radius, shape)
    }

    private fun rule(canvas: Canvas, x: Float, y: Float, right: Float) {
        shape.color = track
        canvas.drawRect(x, y, right, y + 1f, shape)
    }

    private fun textStyle(fontSize: Float, color: Int, strong: Boolean) {
        text.typeface = if (strong) medium else regular
        text.textSize = fontSize
        text.color = color
    }

    private fun line(canvas: Canvas, label: String, x: Float, y: Float, maxWidth: Float, size: Float,
                     color: Int, strong: Boolean = false) {
        textStyle(size, color, strong)
        canvas.drawText(TextUtils.ellipsize(label, text, maxWidth, TextUtils.TruncateAt.END).toString(), x, y, text)
    }

    private fun right(canvas: Canvas, label: String, x: Float, y: Float, size: Float, color: Int, strong: Boolean = false) {
        textStyle(size, color, strong)
        canvas.drawText(label, x - text.measureText(label), y, text)
    }

    private companion object {
        val pink = Color.rgb(255, 107, 157)
        val keyFocus = Color.rgb(76, 39, 60)
        val surfaceTop = Color.rgb(17, 28, 40)
        val surfaceMid = Color.rgb(19, 25, 38)
        val surfaceBottom = Color.rgb(13, 17, 29)
        val focusFill = Color.rgb(37, 52, 66)
        val editingFill = Color.rgb(38, 61, 67)
        val primaryText = Color.rgb(246, 249, 252)
        val secondary = Color.rgb(181, 198, 214)
        val iconMuted = Color.rgb(154, 183, 198)
        val accent = Color.rgb(142, 235, 211)
        val exitAccent = Color.rgb(255, 191, 185)
        val track = Color.rgb(66, 83, 98)
        val chip = Color.rgb(44, 59, 72)
    }
}
