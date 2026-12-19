package com.limelight.vr

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import com.limelight.R

internal enum class PadKey(val units: Float = 1f) {
    MOVE(2.3f), ADJUST(1.25f), PAGE(3.1f), A, B, X, Y
}

/** Draw one measured row in logical canvas coordinates, independent of device DPI. */
internal class VrControllerHints(private val context: Context, private val colors: VrPalette) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private val cross = Path().apply {
        moveTo(-.17f, -.5f); lineTo(.17f, -.5f); lineTo(.17f, -.17f); lineTo(.5f, -.17f)
        lineTo(.5f, .17f); lineTo(.17f, .17f); lineTo(.17f, .5f); lineTo(-.17f, .5f)
        lineTo(-.17f, .17f); lineTo(-.5f, .17f); lineTo(-.5f, -.17f); lineTo(-.17f, -.17f); close()
    }

    fun draw(c: Canvas, center: Float, y: Float, width: Float, size: Float,
             items: List<Pair<PadKey, Int>>) {
        val labels = items.map { context.getString(it.second) }
        paint.textSize = size * .71f
        val total = items.indices.sumOf { i ->
            ((items[i].first.units + .29f) * size + paint.measureText(labels[i])).toDouble()
        }.toFloat() + (items.size - 1) * size * .94f
        val scale = minOf(1f, width / total)
        val save = c.save()
        c.translate(center, y)
        c.scale(scale, scale)
        var x = -total / 2
        items.forEachIndexed { i, (key, _) ->
            glyph(c, key, x + key.units * size / 2, 0f, size)
            x += (key.units + .29f) * size
            paint.textAlign = Paint.Align.LEFT
            paint.textSize = size * .71f
            paint.color = colors.text
            c.drawText(labels[i], x, -(paint.ascent() + paint.descent()) / 2, paint)
            x += paint.measureText(labels[i]) + .94f * size
        }
        c.restoreToCount(save)
    }

    fun settings(c: Canvas, center: Float, y: Float, width: Float, size: Float, editing: Boolean, range: Boolean) {
        draw(c, center, y, width, size, buildList {
            add(PadKey.MOVE to if (editing) R.string.vr_hint_adjust else R.string.vr_hint_move)
            if (!editing && range) add(PadKey.ADJUST to R.string.vr_hint_adjust)
            add(PadKey.A to if (editing) R.string.vr_scene_keyboard_done else R.string.vr_tool_button_select)
            add(PadKey.B to if (editing) R.string.vr_scene_back else R.string.vr_tool_close)
        })
    }

    fun glyph(c: Canvas, key: PadKey, x: Float, y: Float, size: Float) {
        val save = c.save()
        c.translate(x, y)
        paint.color = colors.secondary
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = size * .61f
        fun letter(label: String, offset: Float = 0f, ink: Int = colors.surface) {
            paint.color = ink
            c.drawText(label, offset, -(paint.ascent() + paint.descent()) / 2, paint)
        }
        when (key) {
            PadKey.MOVE -> {
                c.drawCircle(.65f * size, 0f, .5f * size, paint)
                paint.color = colors.surface
                c.drawCircle(.65f * size, 0f, .43f * size, paint)
                paint.color = colors.secondary
                c.drawCircle(.65f * size, 0f, .37f * size, paint)
                paint.textSize = size * .52f
                letter("L", .65f * size)
                paint.color = colors.secondary
                c.translate(-.65f * size, 0f)
                c.scale(size, size)
                c.drawPath(cross, paint)
            }
            PadKey.ADJUST -> {
                c.scale(size, size)
                repeat(2) {
                    c.drawPath(Path().apply { moveTo(-.61f, 0f); lineTo(-.12f, -.36f); lineTo(-.12f, .36f); close() }, paint)
                    c.rotate(180f)
                }
            }
            PadKey.PAGE -> {
                paint.textSize = size * .52f
                for (side in listOf(-1, 1)) {
                    val cx = .81f * size * side
                    paint.color = colors.secondary
                    c.drawRoundRect(cx - .72f * size, -.44f * size, cx + .72f * size, .44f * size,
                        .22f * size, .22f * size, paint)
                    letter(if (side < 0) "LB" else "RB", cx)
                }
            }
            else -> {
                paint.color = when (key) {
                    PadKey.A -> Color.rgb(94, 207, 135)
                    PadKey.B -> Color.rgb(255, 115, 112)
                    PadKey.X -> Color.rgb(108, 171, 255)
                    else -> Color.rgb(255, 204, 79)
                }
                c.drawCircle(0f, 0f, size / 2, paint)
                letter(key.name, ink = 0xff161719.toInt())
            }
        }
        c.restoreToCount(save)
    }
}
