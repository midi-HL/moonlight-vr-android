package com.limelight.vr

import android.app.Activity
import android.content.Intent
import android.text.InputType
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.widget.*
import com.limelight.*
import com.limelight.preferences.AddComputerManually
import com.limelight.preferences.StreamSettings

/** Registered by model-backed dialogs before they become interactive. Lives as long as the decor. */
internal class VrSheet(val content: () -> VrScenePage)

/** Stable, row-aware keys for the app's controller-driven text editor. */
internal object VrSceneKeyboardLayout {
    enum class Action { SHIFT, SYMBOLS, TEXT, SPACE, DELETE, CLEAR, DONE, EMPTY }
    data class Key(val id: String, val label: String, val insert: String = "", val action: Action? = null)

    private fun characters(row: String, value: String, shifted: Boolean) = value.mapIndexed { index, char ->
        val output = if (shifted) char.uppercase() else char.toString()
        Key("char-$row-$index", output, output)
    }

    fun textRows(shifted: Boolean, symbolsPage: Boolean): List<List<Key>> = if (!symbolsPage) listOf(
        characters("digits", "1234567890", shifted),
        characters("qwerty", "qwertyuiop", shifted),
        characters("home", "asdfghjkl", shifted) + Key("action-delete", "⌫", action = Action.DELETE),
        listOf(Key("action-shift", "⇧", action = Action.SHIFT)) + characters("bottom", "zxcvbnm", shifted) +
            listOf(Key("action-space", "Space", action = Action.SPACE), Key("action-symbols", "?123", action = Action.SYMBOLS)),
    ) else listOf(
        characters("symbol-top", "!@#$%^&*()", shifted),
        characters("symbol-middle", "-_+=[]{}\\/", shifted),
        characters("symbol-bottom", "~.:;\"'<>?`", shifted),
        listOf(Key("action-text", "ABC", action = Action.TEXT), Key("symbol-period", ".", "."),
            Key("symbol-comma", ",", ","), Key("action-space", "Space", action = Action.SPACE),
            Key("symbol-at", "@", "@"), Key("symbol-slash", "/", "/"), Key("symbol-minus", "-", "-"),
            Key("action-delete", "⌫", action = Action.DELETE), Key("action-done", "Done", action = Action.DONE),
            Key("symbol-equals", "=", "=")),
    )

    fun numericRows(allowDecimal: Boolean, allowSigned: Boolean): List<List<Key>> {
        val decimal = if (allowDecimal) Key("number-decimal", ".", ".") else Key("empty-decimal", "", action = Action.EMPTY)
        val signed = if (allowSigned) Key("number-sign", "−", "-") else Key("empty-sign", "", action = Action.EMPTY)
        return listOf(
            listOf(Key("number-1", "1", "1"), Key("number-2", "2", "2"), Key("number-3", "3", "3"),
                Key("action-delete", "⌫", action = Action.DELETE)),
            listOf(Key("number-4", "4", "4"), Key("number-5", "5", "5"), Key("number-6", "6", "6"), decimal),
            listOf(Key("number-7", "7", "7"), Key("number-8", "8", "8"), Key("number-9", "9", "9"), signed),
            listOf(Key("action-clear", "Clear", action = Action.CLEAR), Key("number-0", "0", "0"),
                Key("action-done", "Done", action = Action.DONE), Key("empty", "", action = Action.EMPTY)),
        )
    }
}

internal class VrSceneActions(
    private val activity: Activity,
    val dock: VrHomeDockRouter = VrHomeDockRouter(),
) {
    val navigation = VrPageNavigation()
    private var editor: Editor? = null
    private class Editor(val owner: View, val field: EditText?, val input: VrTextInput?) {
        var value = input?.initial ?: field?.text?.toString().orEmpty()
        private val type = field?.inputType ?: 0
        val numeric = type and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_NUMBER
        private val allowDecimal = type and InputType.TYPE_NUMBER_FLAG_DECIMAL != 0
        private val allowSigned = type and InputType.TYPE_NUMBER_FLAG_SIGNED != 0
        var shifted = false
            private set
        var symbolsPage = false
            private set
        var hasSwitchedLayer = false
            private set
        private var pendingLayerFocusReset = false
        val symbols = if (numeric) buildString {
            append("1234567890")
            if (allowDecimal) append('.')
            if (allowSigned) append('-')
        } else ("1234567890.:abcdefghijklmnopqrstuvwxyz-_" + (' '..'~').joinToString(""))
            .toList().distinct().joinToString("")

        val keyboardRows: List<List<VrSceneKeyboardLayout.Key>> get() =
            if (numeric) VrSceneKeyboardLayout.numericRows(allowDecimal, allowSigned)
            else VrSceneKeyboardLayout.textRows(shifted, symbolsPage)

        /** Returns true when the key accepts the edit and should leave text-entry mode. */
        fun press(key: VrSceneKeyboardLayout.Key): Boolean {
            when (key.action) {
                VrSceneKeyboardLayout.Action.SHIFT -> shifted = !shifted
                VrSceneKeyboardLayout.Action.SYMBOLS -> {
                    symbolsPage = true
                    hasSwitchedLayer = true
                    pendingLayerFocusReset = true
                }
                VrSceneKeyboardLayout.Action.TEXT -> {
                    symbolsPage = false
                    hasSwitchedLayer = true
                    pendingLayerFocusReset = true
                }
                VrSceneKeyboardLayout.Action.SPACE -> if (!numeric) value += " "
                VrSceneKeyboardLayout.Action.DELETE -> delete()
                VrSceneKeyboardLayout.Action.CLEAR -> value = ""
                VrSceneKeyboardLayout.Action.DONE -> { save(); return true }
                VrSceneKeyboardLayout.Action.EMPTY -> Unit
                null -> if (key.insert.isNotEmpty()) {
                    if (!numeric) value += key.insert
                    else when {
                        key.insert == "." && allowDecimal && '.' !in value -> value += if (value.isEmpty()) "0." else "."
                        key.insert == "-" && allowSigned -> value = if (value.startsWith('-')) value.drop(1) else "-$value"
                        key.insert.all { it in '0'..'9' } -> value += key.insert
                    }
                }
            }
            return false
        }

        fun consumeLayerFocusReset(): Boolean = pendingLayerFocusReset.also {
            pendingLayerFocusReset = false
        }

        fun delete() {
            if (value.isNotEmpty()) value = value.substring(0, value.offsetByCodePoints(value.length, -1))
        }

        fun save() {
            input?.save?.invoke(value) ?: field?.setText(value)
        }

        fun type(event: android.view.KeyEvent): Boolean {
            if (event.keyCode == android.view.KeyEvent.KEYCODE_DEL) {
                delete()
                return true
            }
            if (event.isCtrlPressed || event.isAltPressed || event.isMetaPressed) return false
            val code = event.unicodeChar
            if (!Character.isValidCodePoint(code) || Character.isISOControl(code)) return false
            if (!numeric) value += String(Character.toChars(code))
            else when (code.toChar()) {
                in '0'..'9' -> value += code.toChar()
                '.' -> if (allowDecimal && '.' !in value) value += if (value.isEmpty()) "0." else "."
                '-' -> if (allowSigned) value = if (value.startsWith('-')) value.drop(1) else "-$value"
            }
            return true
        }
    }

    fun content(root: View, modal: Boolean): VrScenePage {
        val edit = editor
        // Keep the VR editor across a native view rebind. A page can briefly detach its
        // EditText while Android rebuilds the underlying 2D layout, even though the same
        // Activity and VR root remain active. Dropping the editor here makes a layer switch
        // (for example ?123 -> ABC) unexpectedly exit to the host page.
        if (edit != null && edit.owner === root) {
            val hidden = edit.input?.password == true || edit.field?.transformationMethod is android.text.method.PasswordTransformationMethod
            val cards = edit.keyboardRows.flatten().map { key ->
                val display = if (hidden && key.insert.isNotEmpty()) "•" else key.label
                VrSceneCard("ime-${key.id}", display, enabled = key.action != VrSceneKeyboardLayout.Action.EMPTY) {
                    if (edit.press(key)) {
                        editor = null
                    } else if (key.action == VrSceneKeyboardLayout.Action.TEXT ||
                        key.action == VrSceneKeyboardLayout.Action.SYMBOLS) {
                        // A layer switch invalidates the old key id. Keep the cursor on a
                        // stable, visible key in the new layer instead of falling back to
                        // the row-3 editor entry (or a stale symbol-page position).
                        val targetKeys = edit.keyboardRows.flatten().map { "ime-${it.id}" }
                        navigation.selectFirst("edit-${edit.symbols.length}", targetKeys)
                    }
                }
            }
            if (edit.consumeLayerFocusReset()) {
                navigation.selectFirst("edit-${edit.symbols.length}", cards.map { it.key })
            }
            return VrScenePage("edit-" + edit.symbols.length, activity.getString(R.string.vr_scene_keyboard),
                cards, edit.field?.hint?.toString().orEmpty(), grid = true, input = true,
                initial = if (edit.numeric || edit.hasSwitchedLayer) 0 else 20,
                keyboardColumns = if (edit.numeric) 4 else 10,
                keyboardRows = edit.keyboardRows.size,
                inputPreview = if (hidden) "•".repeat(edit.value.length) + "│" else edit.value + "│")
        }
        editor = null
        if (modal) (root.getTag(R.id.vr_sheet_model) as? VrSheet)?.let { return it.content() }
        if (!modal) when (activity) {
            is HelpActivity -> return activity.vrScenePage()
            is SunshineWebUiActivity -> activity.vrScenePage()?.let { return it }
            is com.limelight.handbook.HandbookActivity -> return activity.vrScenePage()
            is PcView -> return activity.vrScenePage()
            is AppView -> return activity.vrScenePage()
            is AppSelectionActivity -> return activity.vrScenePage()
            is com.limelight.preferences.StickCalibrationActivity -> return activity.vrScenePage()
            is StreamSettings -> return activity.vrScenePage()
            is AddComputerManually -> return activity.vrScenePage()
        }
        return controls(root, modal)
    }

    /** Legacy native windows expose actions and values, never their pixels. */
    private fun controls(root: View, modal: Boolean): VrScenePage {
        val cards = mutableListOf<VrSceneCard>()
        val lines = mutableListOf<String>()
        var checkedRow: Int? = null
        fun visit(v: View) {
            if (v.visibility != View.VISIBLE || v is SurfaceView || v is VrTheaterView) return
            val name = if (v is EditText) v.hint else (v as? TextView)?.text
            val label = (name ?: v.contentDescription)?.toString().orEmpty().trim()
            val key = "control-" + System.identityHashCode(v)
            if (v is androidx.compose.ui.platform.AbstractComposeView) {
                cards.addAll(VrComposeActions.read(v))
                return
            }
            // An AlertDialog list recycles its children. Read all adapter choices, including
            // those outside the Android viewport, and let ListView own the choice state.
            if (v is ListView && v.onItemClickListener != null) {
                val adapter = v.adapter ?: return
                for (position in 0 until adapter.count) {
                    val item = adapter.getItem(position)
                    val id = adapter.getItemId(position)
                    fun row() = v.getChildAt(position - v.firstVisiblePosition)
                        ?: adapter.getView(position, null, v)
                    val title = (item as? CharSequence)?.toString() ?: row().let { child ->
                        child.findViewById<TextView>(android.R.id.text1)?.text?.toString()
                            ?: (child as? TextView)?.text?.toString()
                            ?: child.contentDescription?.toString()
                    } ?: continue
                    val checked = v.isItemChecked(position)
                    if (checked && checkedRow == null) checkedRow = cards.size
                    cards += VrSceneCard("$key-$position", title, status = if (checked) "✓" else "",
                        enabled = v.isEnabled && adapter.isEnabled(position)) {
                        if (v.adapter === adapter && position < adapter.count && adapter.isEnabled(position) &&
                            adapter.getItemId(position) == id) v.performItemClick(row(), position, id)
                    }
                }
                return
            }
            if (v is ViewGroup) {
                val begin = lines.size
                val count = cards.size
                for (i in 0 until v.childCount) visit(v.getChildAt(i))
                if (cards.size == count && v.isClickable && v !== root) {
                    val parts = lines.subList(begin, lines.size)
                    val title = label.ifEmpty { parts.firstOrNull().orEmpty() }
                    if (title.isNotEmpty()) {
                        cards += VrSceneCard(key, title, parts.drop(1).joinToString(" · "), enabled = v.isEnabled) { v.performClick() }
                        parts.clear()
                    }
                }
                return
            }
            when {
                v is EditText -> cards += VrSceneCard(key, label.ifEmpty { activity.getString(R.string.vr_scene_adjust) },
                    v.error?.toString().orEmpty(), v.transformationMethod?.getTransformation(v.text, v)?.toString()
                        ?: v.text.toString(), field = v, enabled = v.isEnabled)
                v is SeekBar -> cards += VrSceneCard(key, label.ifBlank { activity.getString(R.string.vr_scene_change) },
                    status = v.progress.toString(), adjust = { step ->
                        v.progress += step * v.keyProgressIncrement.coerceAtLeast(1)
                    })
                v.isClickable && label.isNotEmpty() -> cards += VrSceneCard(key, label,
                    status = if ((v as? Checkable)?.isChecked == true) "✓" else "", enabled = v.isEnabled) { v.performClick() }
                label.isNotEmpty() -> lines += label
            }
        }
        visit(root)
        val title = (if (modal) lines.firstOrNull() else activity.title?.toString())
            ?: activity.getString(R.string.vr_scene_app_title)
        val body = lines.drop(if (modal) 1 else 0)
        val info = body.flatMap { it.chunked(46) }.mapIndexed { i, msg -> VrSceneCard("text$i", msg) }
        return VrScenePage("window-" + System.identityHashCode(root), title, info + cards,
            initial = checkedRow?.let { it + info.size } ?: if (cards.isEmpty() || info.size < 4) 0 else info.size)
    }

    @Suppress("DEPRECATION")
    fun onKeyEvent(root: View, modal: Boolean, event: android.view.KeyEvent): Boolean {
        val key = event.keyCode
        val repeat = event.repeatCount > 0
        if (event.action != VrKeys.ACTION_DOWN) return false
        if (activity is Game && !modal) return false
        if (activity is VrScanActivity && !modal) {
            if (!repeat && (key == VrKeys.BUTTON_B || key == VrKeys.BACK || key == VrKeys.ESCAPE)) {
                activity.finish()
                return true
            }
            return false
        }
        val activeEditor = editor
        if (activeEditor != null && activeEditor.owner === root &&
            event.isFromSource(android.view.InputDevice.SOURCE_KEYBOARD) &&
            key !in VrKeys.FOCUS_KEYS && key != VrKeys.ENTER && key != VrKeys.BACK &&
            key != VrKeys.ESCAPE && activeEditor.type(event)) return true
        if (key !in VrKeys.FOCUS_KEYS && key !in intArrayOf(VrKeys.BUTTON_A, VrKeys.BUTTON_B, VrKeys.BUTTON_X,
                VrKeys.BUTTON_Y, VrKeys.BUTTON_L1, VrKeys.BUTTON_R1, VrKeys.ENTER, VrKeys.BACK, VrKeys.ESCAPE)) return false
        val page = content(root, modal)
        val edit = editor
        val cancel = key == VrKeys.BUTTON_B || key == VrKeys.BACK || key == VrKeys.ESCAPE
        if (edit != null && (key == VrKeys.BUTTON_X || key == VrKeys.BUTTON_Y || cancel)) {
            if (repeat) return true
            if (key == VrKeys.BUTTON_X) edit.delete()
            else {
                if (!cancel) edit.save()
                editor = null
            }
            return true
        }
        if (modal && cancel) {
            val back = page.back ?: return false
            if (!repeat) back()
            return true
        }
        if (!modal && edit == null && (key == VrKeys.BUTTON_Y || dock.focused)) {
            val action = dock.onKey(if (cancel) VrKeys.BUTTON_B else key, event.action, repeat)
            when (action) {
                VrHomeDockRouter.Action.ACTIVATE_COMPUTERS -> {
                    dock.resetFocus()
                    if (activity !is PcView) activity.startActivity(Intent(activity, PcView::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
                }
                VrHomeDockRouter.Action.ACTIVATE_SETTINGS -> {
                    dock.resetFocus()
                    if (activity !is StreamSettings) activity.startActivity(Intent(activity, StreamSettings::class.java))
                }
                VrHomeDockRouter.Action.RECENTER -> VrSession.onRecenter?.invoke()
                VrHomeDockRouter.Action.BACK -> { dock.resetFocus(); page.back?.invoke() ?: activity.onBackPressed() }
                VrHomeDockRouter.Action.EXIT -> VrSession.setEnabled(activity, false)
                else -> Unit
            }
            return true
        }
        if (cancel) {
            if (!repeat) {
                page.back?.invoke() ?: activity.onBackPressed()
            }
            return true
        }
        val keys = page.keys
        val selected = navigation.selected(page.id, keys, page.initial)
        val item = page.cards.getOrNull(selected) ?: return !modal
        when (key) {
            VrKeys.BUTTON_X -> if (!repeat && item.enabled) item.options?.invoke()
            VrKeys.BUTTON_A, VrKeys.ENTER, VrKeys.DPAD_CENTER -> if (!repeat && item.enabled) {
                if (item.field != null || item.input != null) editor = Editor(root, item.field, item.input)
                else item.activate?.invoke()
            }
            else -> {
                if (item.adjust != null && key in intArrayOf(VrKeys.DPAD_LEFT, VrKeys.DPAD_RIGHT)) {
                    if (item.enabled) item.adjust.invoke(if (key == VrKeys.DPAD_LEFT) -1 else 1)
                } else if (key == VrKeys.DPAD_DOWN && selected / page.columns == cardsLastRow(page) &&
                    !modal && edit == null) {
                    dock.focus()
                } else {
                    val next = navigation.move(page.id, keys, page.columns, page.capacity, key, page.initial)
                    if (!modal && activity is AppView && page.id == "apps") {
                        activity.onVrAppFocused(page.cards[next].key)
                    }
                }
            }
        }
        return true
    }

    private fun cardsLastRow(page: VrScenePage) = page.cards.lastIndex / page.columns
}
