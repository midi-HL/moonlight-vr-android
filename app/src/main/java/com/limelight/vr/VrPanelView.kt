package com.limelight.vr

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import android.view.View
import com.limelight.R

/** Draws the controller menu onto its own stereo layer. */
class VrPanelView(context: Context) : View(context) {
    private val colors = VrPalette(context)
    private val hints = VrControllerHints(context, colors)
    private val focusFill get() = colors.selected
    private val editingFill get() = colors.muted
    private val primaryText get() = colors.text
    private val secondary get() = colors.secondary
    private val accent get() = colors.accent
    private val exitAccent get() = colors.error
    private val track get() = colors.track
    private val chip get() = colors.raised
    private val shape = Paint(Paint.ANTI_ALIAS_FLAG)
    private val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG)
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
        round(canvas, 170f, 112f, 854f, 113.5f, 0.75f, colors.muted)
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
            val iconColor = if (selected) accent else secondary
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
                    right(canvas, rangeLabel(row, current), 823f, y + 32f, 20f, if (isEditing) colors.surface else primaryText, true)
                }
                VrQuickPanel.Kind.TOGGLE -> {
                    val on = current >= 0.5f
                    val state = toggleLabel(row, on)
                    right(canvas, state, 761f, y + 32f, 19f, secondary)
                    round(canvas, 773f, y + 12f, 832f, y + 38f, 13f, if (on) accent else track)
                    shape.color = if (on) colors.surface else secondary
                    canvas.drawCircle(if (on) 818f else 787f, y + 25f, 9f, shape)
                }
                VrQuickPanel.Kind.ACTION -> {
                    if (selected) hints.glyph(canvas, PadKey.A, 806f, y + 25f, 31f)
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
        hints.settings(canvas, 512f, 520f, 685f, 30f, editing, VrQuickPanel.rows[index].kind == VrQuickPanel.Kind.RANGE)
        canvas.restoreToCount(save)
    }

    private val focusStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 6f
    }

    private fun toolBackground(canvas: Canvas) {
        colors.refresh()
        val right = canvas.width - 3f
        val bottom = canvas.height - 3f
        backgroundPaint.color = colors.surface
        canvas.drawRoundRect(3f, 3f, right, bottom, 36f, 36f, backgroundPaint)
    }

    /** Refresh palette before VrWindowCapture decides whether its cached bitmap is reusable. */
    internal fun refreshPalette(): Boolean = colors.refresh()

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
            val color = if (focused) accent else primaryText
            if (focused) {
                round(canvas, x - 170f, 25f, x + 170f, 218f, 31f, focusFill)
                focusStroke.color = accent
                canvas.drawRoundRect(x - 170f, 25f, x + 170f, 218f, 31f, 31f, focusStroke)
            }
            val save = canvas.save()
            canvas.translate(x, 92f)
            canvas.scale(4f, 4f)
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
            centered(canvas, context.getString(label), x, 174f, 312f, 43f, color)
        }
        if (selected != null) {
            hints.draw(canvas, 750f, 258f, 1390f, 39f, listOf(PadKey.MOVE to R.string.vr_hint_move,
                PadKey.A to R.string.vr_tool_button_select, PadKey.B to R.string.vr_tool_close))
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
                    mode == VrKeyboard.Mode.ONCE -> accent
                    mode == VrKeyboard.Mode.LOCKED -> Color.rgb(255, 166, 72)
                    focused -> focusFill
                    key.kind == VrKeyboard.Kind.DELETE || key.kind == VrKeyboard.Kind.CLOSE -> colors.danger
                    key.kind == VrKeyboard.Kind.LAYER || key.kind == VrKeyboard.Kind.ENTER ||
                        key.kind == VrKeyboard.Kind.SPACE || key.kind == VrKeyboard.Kind.MODIFIER -> colors.muted
                    else -> colors.raised
                }
                val radius = if (key.kind == VrKeyboard.Kind.SPACE) 19f else 15f
                round(canvas, left, top, right, top + keyHeight, radius, fill)
                if (focused) {
                    focusStroke.color = accent
                    focusStroke.strokeWidth = 5f
                    canvas.drawRoundRect(left, top, right, top + keyHeight, radius, radius, focusStroke)
                }
                val color = when {
                    mode == VrKeyboard.Mode.LOCKED -> Color.BLACK
                    mode == VrKeyboard.Mode.ONCE -> colors.surface
                    key.kind == VrKeyboard.Kind.DELETE || key.kind == VrKeyboard.Kind.CLOSE -> exitAccent
                    key.kind == VrKeyboard.Kind.LAYER || key.kind == VrKeyboard.Kind.ENTER -> accent
                    else -> primaryText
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
        val xTarget = if (keys.layer == VrKeyboard.Layer.SYMBOLS) R.string.vr_tool_keyboard_text_layer
            else R.string.vr_tool_keyboard_symbols_layer
        val yTarget = if (keys.layer == VrKeyboard.Layer.PC) R.string.vr_tool_keyboard_text_layer
            else R.string.vr_tool_keyboard_pc_layer
        hints.draw(canvas, 750f, 550f, 1400f, 38f, listOf(PadKey.MOVE to R.string.vr_hint_move,
            PadKey.A to R.string.vr_tool_button_select, PadKey.X to xTarget, PadKey.Y to yTarget,
            PadKey.B to R.string.vr_tool_close))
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
                shape.color = accent
                canvas.drawCircle(x, y + 45f, 13f, shape)
            }
            val label = when (row.kind) {
                VrQuickPanel.Kind.ACTION -> {
                    if (focused) hints.glyph(canvas, PadKey.A, 1390f, y + 45f, 48f)
                    return@forEachIndexed
                }
                VrQuickPanel.Kind.RANGE -> rangeLabel(row, value)
                VrQuickPanel.Kind.TOGGLE -> toggleLabel(row, value >= 0.5f)
            }
            right(canvas, label, 1417f, y + 61f, 39f, color, true)
        }
        hints.settings(canvas, 750f, 545f, 1374f, 44f, editing, VrQuickPanel.rows[index].kind == VrQuickPanel.Kind.RANGE)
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
        colors.refresh()
        round(canvas, 142f, 18f, 882f, 558f, 30f, colors.surface)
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

}
