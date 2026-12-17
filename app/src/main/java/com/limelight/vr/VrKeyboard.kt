package com.limelight.vr

import android.view.KeyEvent
import com.limelight.nvstream.input.KeyboardPacket
import kotlin.math.abs

/** Controller-first text and PC keyboard. All emitted keys still use Moonlight's normal input path. */
internal class VrKeyboard(initialLayer: Layer = Layer.TEXT) {
    enum class Modifier(val code: Int, val mask: Byte) {
        CTRL(KeyEvent.KEYCODE_CTRL_LEFT, KeyboardPacket.MODIFIER_CTRL),
        WIN(KeyEvent.KEYCODE_META_LEFT, KeyboardPacket.MODIFIER_META),
        ALT(KeyEvent.KEYCODE_ALT_LEFT, KeyboardPacket.MODIFIER_ALT),
        SHIFT(KeyEvent.KEYCODE_SHIFT_LEFT, KeyboardPacket.MODIFIER_SHIFT),
    }

    enum class Mode { OFF, ONCE, LOCKED }
    enum class Layer { TEXT, SYMBOLS, PC }
    enum class Action { TEXT, SYMBOLS, PC }
    enum class Kind { CHARACTER, LAYER, MODIFIER, SPACE, DELETE, ENTER, CLOSE, FUNCTION }

    data class Key(
        val code: Int,
        val label: String,
        val shifted: String = label,
        val units: Float = 1f,
        val modifier: Modifier? = null,
        val requiredModifiers: List<Modifier> = emptyList(),
        val action: Action? = null,
        val kind: Kind = Kind.CHARACTER,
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
        private const val SWITCH_SYMBOLS = -2
        private const val SWITCH_TEXT = -3
        private const val SWITCH_PC = -4

        private fun letterRow(s: String) = s.map {
            Key(KeyEvent.KEYCODE_A + (it - 'a'), it.toString(), it.uppercaseChar().toString())
        }
        private fun digitRow() = "1234567890".map { digit ->
            Key(KeyEvent.KEYCODE_0 + (digit - '0'), digit.toString(),
                "!@#$%^&*()"["1234567890".indexOf(digit)].toString())
        }
        private fun mod(m: Modifier, s: String, width: Float) =
            Key(m.code, s, units = width, modifier = m, kind = Kind.MODIFIER)
        private fun key(code: Int, s: String, width: Float = 1f, kind: Kind = Kind.CHARACTER,
                        shifted: String = s, required: List<Modifier> = emptyList(), action: Action? = null) =
            Key(code, s, shifted, width, requiredModifiers = required, action = action, kind = kind)
        private fun shifted(code: Int, s: String, width: Float = 1f) =
            key(code, s, width, shifted = s, required = listOf(Modifier.SHIFT))

        private val textRows = listOf(
            digitRow(),
            letterRow("qwertyuiop"),
            letterRow("asdfghjkl"),
            listOf(mod(Modifier.SHIFT, "⇧", 1.5f)) + letterRow("zxcvbnm") +
                listOf(key(KeyEvent.KEYCODE_DEL, "⌫", 1.6f, Kind.DELETE)),
            listOf(
                key(SWITCH_SYMBOLS, "?123", 1.8f, Kind.LAYER, action = Action.SYMBOLS),
                key(SWITCH_PC, "PC", 1.25f, Kind.LAYER, action = Action.PC),
                key(KeyEvent.KEYCODE_COMMA, ",", shifted = "<"),
                key(KeyEvent.KEYCODE_SPACE, "space", 5.5f, Kind.SPACE),
                key(KeyEvent.KEYCODE_PERIOD, ".", shifted = ">"),
                key(KeyEvent.KEYCODE_ENTER, "↵", 1.7f, Kind.ENTER),
                key(CLOSE, "×", 1.5f, Kind.CLOSE),
            ),
        )

        private val symbolRows = listOf(
            "1234567890".mapIndexed { i, digit ->
                key(KeyEvent.KEYCODE_0 + (digit - '0'), "!@#$%^&*()"[i].toString(),
                    shifted = digit.toString(), required = listOf(Modifier.SHIFT))
            },
            listOf(
                shifted(KeyEvent.KEYCODE_2, "@"), shifted(KeyEvent.KEYCODE_3, "#"),
                shifted(KeyEvent.KEYCODE_4, "$"), shifted(KeyEvent.KEYCODE_5, "%"),
                shifted(KeyEvent.KEYCODE_7, "&"), key(KeyEvent.KEYCODE_MINUS, "-", shifted = "_"),
                key(KeyEvent.KEYCODE_EQUALS, "+", shifted = "+", required = listOf(Modifier.SHIFT)),
                shifted(KeyEvent.KEYCODE_9, "("), shifted(KeyEvent.KEYCODE_0, ")"),
                key(KeyEvent.KEYCODE_SLASH, "/", shifted = "?"),
            ),
            listOf(
                shifted(KeyEvent.KEYCODE_8, "*"), shifted(KeyEvent.KEYCODE_APOSTROPHE, "\""),
                key(KeyEvent.KEYCODE_APOSTROPHE, "'", shifted = "\""),
                shifted(KeyEvent.KEYCODE_SEMICOLON, ":"), key(KeyEvent.KEYCODE_SEMICOLON, ";", shifted = ":"),
                shifted(KeyEvent.KEYCODE_1, "!"), shifted(KeyEvent.KEYCODE_SLASH, "?"),
                key(KeyEvent.KEYCODE_EQUALS, "=", shifted = "+"),
                key(KeyEvent.KEYCODE_LEFT_BRACKET, "[", shifted = "{"),
                key(KeyEvent.KEYCODE_RIGHT_BRACKET, "]", shifted = "}"),
            ),
            listOf(mod(Modifier.SHIFT, "⇧", 1.5f)) +
                listOf(
                    shifted(KeyEvent.KEYCODE_GRAVE, "~"), key(KeyEvent.KEYCODE_GRAVE, "`", shifted = "~"),
                    key(KeyEvent.KEYCODE_BACKSLASH, "\\", shifted = "|"),
                    shifted(KeyEvent.KEYCODE_BACKSLASH, "|"),
                ) + listOf(key(KeyEvent.KEYCODE_DEL, "⌫", 1.6f, Kind.DELETE)),
            listOf(
                key(SWITCH_TEXT, "ABC", 1.8f, Kind.LAYER, action = Action.TEXT),
                key(SWITCH_PC, "PC", 1.25f, Kind.LAYER, action = Action.PC),
                key(KeyEvent.KEYCODE_COMMA, ",", shifted = "<"),
                key(KeyEvent.KEYCODE_SPACE, "space", 5.5f, Kind.SPACE),
                key(KeyEvent.KEYCODE_PERIOD, ".", shifted = ">"),
                key(KeyEvent.KEYCODE_ENTER, "↵", 1.7f, Kind.ENTER),
                key(CLOSE, "×", 1.5f, Kind.CLOSE),
            ),
        )

        private val pcRows = listOf(
            listOf(key(KeyEvent.KEYCODE_ESCAPE, "Esc")) +
                (0..11).map { key(KeyEvent.KEYCODE_F1 + it, "F${it + 1}", kind = Kind.FUNCTION) } +
                key(CLOSE, "×", 1.7f, Kind.CLOSE),
            listOf(key(KeyEvent.KEYCODE_GRAVE, "`", shifted = "~")) + digitRow() +
                listOf(key(KeyEvent.KEYCODE_MINUS, "-", shifted = "_"), key(KeyEvent.KEYCODE_EQUALS, "=", shifted = "+"),
                    key(KeyEvent.KEYCODE_DEL, "⌫", 1.6f, Kind.DELETE)),
            listOf(key(KeyEvent.KEYCODE_TAB, "Tab", 1.5f)) + letterRow("qwertyuiop") + listOf(
                key(KeyEvent.KEYCODE_LEFT_BRACKET, "[", shifted = "{"),
                key(KeyEvent.KEYCODE_RIGHT_BRACKET, "]", shifted = "}"),
                key(KeyEvent.KEYCODE_BACKSLASH, "\\", shifted = "|")),
            listOf(key(KeyEvent.KEYCODE_CAPS_LOCK, "Caps", 1.7f, Kind.MODIFIER)) +
                letterRow("asdfghjkl") + listOf(key(KeyEvent.KEYCODE_SEMICOLON, ";", shifted = ":"),
                    key(KeyEvent.KEYCODE_APOSTROPHE, "'", shifted = "\""),
                    key(KeyEvent.KEYCODE_ENTER, "Enter", 2f, Kind.ENTER)),
            listOf(mod(Modifier.SHIFT, "Shift", 2f)) + letterRow("zxcvbnm") + listOf(
                key(KeyEvent.KEYCODE_COMMA, ",", shifted = "<"), key(KeyEvent.KEYCODE_PERIOD, ".", shifted = ">"),
                key(KeyEvent.KEYCODE_SLASH, "/", shifted = "?"), key(VrKeys.DPAD_UP, "↑"),
                key(KeyEvent.KEYCODE_FORWARD_DEL, "Del", kind = Kind.DELETE)),
            listOf(mod(Modifier.CTRL, "Ctrl", 1.5f), mod(Modifier.WIN, "Win", 1.4f),
                mod(Modifier.ALT, "Alt", 1.4f), key(KeyEvent.KEYCODE_SPACE, "Space", 5f, Kind.SPACE),
                key(KeyEvent.KEYCODE_MOVE_HOME, "Home", kind = Kind.FUNCTION),
                key(KeyEvent.KEYCODE_MOVE_END, "End", kind = Kind.FUNCTION),
                key(VrKeys.DPAD_LEFT, "←"), key(VrKeys.DPAD_DOWN, "↓"), key(VrKeys.DPAD_RIGHT, "→"),
                key(SWITCH_TEXT, "ABC", 1.5f, Kind.LAYER, action = Action.TEXT)),
        )

        /** Full desktop key set stays available behind the clearly labeled PC tab. */
        val rows: List<List<Key>> get() = pcRows

        private fun boundaries(rows: List<List<Key>>) = rows.map { row ->
            val edges = row.runningFold(0f) { x, key -> x + key.units }
            edges.map { it / edges.last() }
        }
        private val textBoundaries = boundaries(textRows)
        private val symbolBoundaries = boundaries(symbolRows)
        private val pcBoundaries = boundaries(pcRows)
        private fun centers(rows: List<List<Key>>, bounds: List<List<Float>>) = rows.mapIndexed { row, keys ->
            keys.indices.map { column -> (bounds[row][column] + bounds[row][column + 1]) / 2f }
        }
        private val textCenters = centers(textRows, textBoundaries)
        private val symbolCenters = centers(symbolRows, symbolBoundaries)
        private val pcCenters = centers(pcRows, pcBoundaries)
    }

    var layer: Layer = initialLayer
        private set
    var row = 2
        private set
    var column = 4
        private set
    private var aim = centersForLayer()[row][column]
    private val modes = mutableMapOf<Modifier, Mode>()

    val currentRows: List<List<Key>> get() = when (layer) {
        Layer.TEXT -> textRows
        Layer.SYMBOLS -> symbolRows
        Layer.PC -> pcRows
    }
    val currentBoundaries: List<List<Float>> get() = when (layer) {
        Layer.TEXT -> textBoundaries
        Layer.SYMBOLS -> symbolBoundaries
        Layer.PC -> pcBoundaries
    }
    private fun centersForLayer() = when (layer) {
        Layer.TEXT -> textCenters
        Layer.SYMBOLS -> symbolCenters
        Layer.PC -> pcCenters
    }

    val selected get() = currentRows[row][column]
    fun mode(mod: Modifier?) = modes[mod] ?: Mode.OFF
    fun label(key: Key) = if (Modifier.SHIFT in key.requiredModifiers || mode(Modifier.SHIFT) == Mode.OFF) {
        key.label
    } else {
        key.shifted
    }

    fun switchLayer(target: Layer) {
        layer = target
        val action = when (target) {
            Layer.TEXT -> Action.TEXT
            Layer.SYMBOLS -> Action.SYMBOLS
            Layer.PC -> Action.PC
        }
        val preferredCode = if (target == Layer.PC) KeyEvent.KEYCODE_Q else null
        val actionRow = currentRows.indexOfFirst { keys -> keys.any { it.action == action } }
        val preferredRow = preferredCode?.let { code -> currentRows.indexOfFirst { keys -> keys.any { it.code == code } } } ?: -1
        row = if (actionRow >= 0) actionRow else preferredRow.coerceAtLeast(0)
        column = currentRows[row].indexOfFirst { it.action == action }.takeIf { it >= 0 }
            ?: preferredCode?.let { code -> currentRows[row].indexOfFirst { it.code == code }.takeIf { it >= 0 } }
            ?: 0
        aim = centersForLayer()[row][column]
    }

    /** X toggles symbols, Y toggles the complete desktop key set. */
    fun onFaceButton(buttonCode: Int): Boolean = when (buttonCode) {
        VrKeys.BUTTON_X -> {
            switchLayer(if (layer == Layer.SYMBOLS) Layer.TEXT else Layer.SYMBOLS)
            true
        }
        VrKeys.BUTTON_Y -> {
            switchLayer(if (layer == Layer.PC) Layer.TEXT else Layer.PC)
            true
        }
        else -> false
    }

    fun move(horizontal: Int, vertical: Int) {
        if (vertical != 0) {
            row = (row + vertical).mod(currentRows.size)
            val centers = centersForLayer()[row]
            column = centers.indices.minBy { abs(centers[it] - aim) }
        } else {
            column = (column + horizontal).mod(currentRows[row].size)
            aim = centersForLayer()[row][column]
        }
    }

    /** Testable semantic focus operation, also useful when restoring a saved focus target. */
    fun focus(code: Int): Boolean {
        val targetRow = currentRows.indexOfFirst { line -> line.any { it.code == code } }
        if (targetRow < 0) return false
        row = targetRow
        column = currentRows[row].indexOfFirst { it.code == code }
        aim = centersForLayer()[row][column]
        return true
    }

    /** Testable focus operation for layouts that intentionally repeat a physical key code. */
    fun focusAt(targetRow: Int, targetColumn: Int): Boolean {
        if (targetRow !in currentRows.indices || targetColumn !in currentRows[targetRow].indices) return false
        row = targetRow
        column = targetColumn
        aim = centersForLayer()[row][column]
        return true
    }

    fun confirm(): Stroke? {
        val key = selected
        key.action?.let {
            switchLayer(when (it) {
                Action.TEXT -> Layer.TEXT
                Action.SYMBOLS -> Layer.SYMBOLS
                Action.PC -> Layer.PC
            })
            return null
        }
        if (key.code == CLOSE) return null
        key.modifier?.let {
            when (mode(it)) {
                Mode.OFF -> modes[it] = Mode.ONCE
                Mode.ONCE -> modes[it] = Mode.LOCKED
                Mode.LOCKED -> modes.remove(it)
            }
            return null
        }
        val stroke = Stroke(key.code, (modes.keys + key.requiredModifiers).distinct())
        modes.entries.removeAll { it.value == Mode.ONCE }
        return stroke
    }
}

internal enum class VrTool { DOCK, KEYBOARD, SETTINGS }
internal enum class VrDockAction { RESUME, KEYBOARD, SETTINGS, RECENTER }
