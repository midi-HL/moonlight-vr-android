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

internal class VrSceneActions(
    private val activity: Activity,
    val dock: VrHomeDockRouter = VrHomeDockRouter(),
) {
    val navigation = VrPageNavigation()
    private var editor: Editor? = null
    private class Editor(val owner: View, val field: EditText?, val input: VrTextInput?) {
        var value = input?.initial ?: field?.text?.toString().orEmpty()
        private val type = field?.inputType ?: 0
        private val numeric = type and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_NUMBER
        val symbols = if (numeric) buildString {
            append("1234567890")
            if (type and InputType.TYPE_NUMBER_FLAG_DECIMAL != 0) append('.')
            if (type and InputType.TYPE_NUMBER_FLAG_SIGNED != 0) append('-')
        } else ("1234567890.:abcdefghijklmnopqrstuvwxyz-_" + (' '..'~').joinToString(""))
            .toList().distinct().joinToString("")

        fun delete() {
            if (value.isNotEmpty()) value = value.substring(0, value.offsetByCodePoints(value.length, -1))
        }

        fun type(event: android.view.KeyEvent): Boolean {
            if (event.keyCode == android.view.KeyEvent.KEYCODE_DEL) {
                delete()
                return true
            }
            if (event.isCtrlPressed || event.isAltPressed || event.isMetaPressed) return false
            val code = event.unicodeChar
            if (!Character.isValidCodePoint(code) || Character.isISOControl(code)) return false
            if (!numeric || code.toChar() in symbols) value += String(Character.toChars(code))
            return true
        }
    }

    fun content(root: View, modal: Boolean): VrScenePage {
        val edit = editor
        if (edit != null && edit.owner === root && edit.field?.isAttachedToWindow != false) {
            val hidden = edit.input?.password == true || edit.field?.transformationMethod is android.text.method.PasswordTransformationMethod
            return VrScenePage("edit-" + edit.symbols.length, (if (hidden) "•".repeat(edit.value.length) else edit.value) + "│",
                edit.symbols.mapIndexed { i, ch -> VrSceneCard("key$i", if (ch == ' ') "␣" else ch.toString()) {
                    edit.value += ch
                } }, edit.field?.hint?.toString().orEmpty(), grid = true, input = true)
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
                if (!cancel) edit.input?.save?.invoke(edit.value) ?: edit.field?.setText(edit.value)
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
