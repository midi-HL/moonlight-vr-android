package com.limelight.vr

import android.view.KeyEvent
import com.limelight.nvstream.input.KeyboardPacket
import kotlin.math.abs

/** Only inlined Android key constants. Navigation and chords run on the plain JVM. */
internal class VrKeyboard {
    enum class Modifier(val code: Int, val mask: Byte) {
        CTRL(KeyEvent.KEYCODE_CTRL_LEFT, KeyboardPacket.MODIFIER_CTRL),
        WIN(KeyEvent.KEYCODE_META_LEFT, KeyboardPacket.MODIFIER_META),
        ALT(KeyEvent.KEYCODE_ALT_LEFT, KeyboardPacket.MODIFIER_ALT),
        SHIFT(KeyEvent.KEYCODE_SHIFT_LEFT, KeyboardPacket.MODIFIER_SHIFT),
    }

    enum class Mode { OFF, ONCE, LOCKED }

    data class Key(
        val code: Int,
        val label: String,
        val shifted: String = label,
        val units: Float = 1f,
        val modifier: Modifier? = null,
    )

    data class Stroke(val code: Int, val modifiers: List<Modifier>) {
        // A lock lives only on the panel. Never leave the PC holding a key between confirmations.
        fun dispatch(physicalMask: Int, send: (Int, Boolean, Byte) -> Unit) {
            fun press(index: Int, mask: Int) {
                val mod = modifiers.getOrNull(index)
                val key = mod?.code ?: code
                val active = mask or (mod?.mask?.toInt() ?: 0)
                try {
                    send(key, true, active.toByte())
                    if (mod != null) press(index + 1, active)
                } finally {
                    send(key, false, mask.toByte())
                }
            }
            press(0, physicalMask)
        }
    }

    companion object {
        const val CLOSE = -1
        private fun letters(s: String) = s.map {
            Key(KeyEvent.KEYCODE_A + (it - 'a'), it.toString(), it.uppercaseChar().toString())
        }
        private fun mod(m: Modifier, s: String, width: Float) = Key(m.code, s, units = width, modifier = m)

        val rows = listOf(
            listOf(Key(KeyEvent.KEYCODE_ESCAPE, "Esc")) +
                (0..11).map { Key(KeyEvent.KEYCODE_F1 + it, "F${it + 1}") } +
                Key(CLOSE, "×", units = 1.7f),
            listOf(Key(KeyEvent.KEYCODE_GRAVE, "`", "~")) +
                "1234567890".mapIndexed { i, c ->
                    Key(KeyEvent.KEYCODE_0 + (c - '0'), c.toString(), "!@#$%^&*()"[i].toString())
                } + listOf(Key(KeyEvent.KEYCODE_MINUS, "-", "_"), Key(KeyEvent.KEYCODE_EQUALS, "=", "+"),
                    Key(KeyEvent.KEYCODE_DEL, "⌫", units = 1.6f)),
            listOf(Key(KeyEvent.KEYCODE_TAB, "Tab", units = 1.5f)) + letters("qwertyuiop") + listOf(
                Key(KeyEvent.KEYCODE_LEFT_BRACKET, "[", "{"), Key(KeyEvent.KEYCODE_RIGHT_BRACKET, "]", "}"),
                Key(KeyEvent.KEYCODE_BACKSLASH, "\\", "|")),
            listOf(Key(KeyEvent.KEYCODE_CAPS_LOCK, "Caps", units = 1.7f)) + letters("asdfghjkl") + listOf(
                Key(KeyEvent.KEYCODE_SEMICOLON, ";", ":"), Key(KeyEvent.KEYCODE_APOSTROPHE, "'", "\""),
                Key(KeyEvent.KEYCODE_ENTER, "Enter", units = 2f)),
            listOf(mod(Modifier.SHIFT, "Shift", 2f)) + letters("zxcvbnm") + listOf(
                Key(KeyEvent.KEYCODE_COMMA, ",", "<"), Key(KeyEvent.KEYCODE_PERIOD, ".", ">"),
                Key(KeyEvent.KEYCODE_SLASH, "/", "?"), Key(VrKeys.DPAD_UP, "↑"), Key(KeyEvent.KEYCODE_FORWARD_DEL, "Del")),
            listOf(mod(Modifier.CTRL, "Ctrl", 1.5f), mod(Modifier.WIN, "Win", 1.4f),
                mod(Modifier.ALT, "Alt", 1.4f), Key(KeyEvent.KEYCODE_SPACE, "Space", units = 5f),
                Key(KeyEvent.KEYCODE_MOVE_HOME, "Home"), Key(KeyEvent.KEYCODE_MOVE_END, "End"),
                Key(VrKeys.DPAD_LEFT, "←"), Key(VrKeys.DPAD_DOWN, "↓"), Key(VrKeys.DPAD_RIGHT, "→")),
        )

        // Shared by drawing and vertical navigation, including the wide space bar.
        val boundaries = rows.map { row ->
            val edges = row.runningFold(0f) { x, key -> x + key.units }
            edges.map { it / edges.last() }
        }
        private fun center(row: Int, column: Int) =
            (boundaries[row][column] + boundaries[row][column + 1]) / 2f
    }

    var row = 2
        private set
    var column = 5
        private set
    private var aim = center(row, column)
    private val modes = mutableMapOf<Modifier, Mode>()
    val selected get() = rows[row][column]
    fun mode(mod: Modifier?) = modes[mod] ?: Mode.OFF
    fun label(key: Key) = if (mode(Modifier.SHIFT) == Mode.OFF) key.label else key.shifted

    fun move(horizontal: Int, vertical: Int) {
        if (vertical != 0) {
            row = (row + vertical).mod(rows.size)
            column = rows[row].indices.minBy { abs(center(row, it) - aim) }
        } else {
            column = (column + horizontal).mod(rows[row].size)
            aim = center(row, column)
        }
    }

    fun confirm(): Stroke? {
        val key = selected
        if (key.code == CLOSE) return null
        key.modifier?.let {
            when (mode(it)) {
                Mode.OFF -> modes[it] = Mode.ONCE
                Mode.ONCE -> modes[it] = Mode.LOCKED
                Mode.LOCKED -> modes.remove(it)
            }
            return null
        }
        val stroke = Stroke(key.code, modes.keys.toList())
        modes.entries.removeAll { it.value == Mode.ONCE }
        return stroke
    }
}

internal enum class VrTool { DOCK, KEYBOARD, SETTINGS }
internal enum class VrDockAction { RESUME, KEYBOARD, SETTINGS, RECENTER }
