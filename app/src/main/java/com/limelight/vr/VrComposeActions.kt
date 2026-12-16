package com.limelight.vr

import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import com.limelight.R

/** Use the merged Compose action tree for secondary screens without their own page model. */
internal object VrComposeActions {
    fun read(root: ViewGroup): List<VrSceneCard> {
        val cards = mutableListOf<VrSceneCard>()
        fun collect(node: SemanticsNode) {
            val values = node.config
            val key = "compose-" + node.id
            val click = values.getOrNull(SemanticsActions.OnClick)
            val title = values.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }
                ?: values.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ")
                ?: click?.label.orEmpty()
            val edit = values.getOrNull(SemanticsActions.SetText)?.action
            val password = SemanticsProperties.Password in values
            val value = values.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty()
            val range = values.getOrNull(SemanticsProperties.ProgressBarRangeInfo)
            val adjust = values.getOrNull(SemanticsActions.SetProgress)?.action
            val enabled = SemanticsProperties.Disabled !in values
            val status = values.getOrNull(SemanticsProperties.StateDescription)
                ?: values.getOrNull(SemanticsProperties.ToggleableState)?.name
                ?: if (values.getOrNull(SemanticsProperties.Selected) == true) "✓" else ""
            when {
                edit != null -> cards += VrSceneCard(key, if (password || title.isBlank())
                    root.context.getString(R.string.vr_scene_adjust) else title,
                    status = if (password) "•".repeat(value.length) else value, enabled = enabled,
                    input = VrTextInput(value, password) { edit(AnnotatedString(it)) })
                range != null && adjust != null -> cards += VrSceneCard(key,
                    title.ifBlank { root.context.getString(R.string.vr_scene_change) },
                    status = status.ifBlank { range.current.toString() }, enabled = enabled,
                    adjust = { direction ->
                        val steps = if (range.steps > 0) range.steps + 1 else 100
                        val delta = (range.range.endInclusive - range.range.start) / steps
                        adjust((range.current + direction * delta).coerceIn(range.range))
                    })
                title.isNotBlank() && click?.action != null -> cards += VrSceneCard(key, title,
                    status = status, enabled = enabled) { click.action?.invoke() }
                title.isNotBlank() && !password -> title.chunked(34).forEachIndexed { part, text ->
                    cards += VrSceneCard("$key-$part", text, status = status)
                }
            }
            node.children.forEach(::collect)
            val scroll = values.getOrNull(SemanticsActions.ScrollBy)?.action ?: return
            val vertical = values.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null
            for (direction in listOf(-1, 1)) {
                val delta = direction * .65f * (if (vertical) root.height else root.width)
                cards += VrSceneCard("$key-scroll-$direction",
                    (if (direction > 0) "↓ " else "↑ ") + root.context.getString(R.string.vr_scene_controls)) {
                    if (vertical) scroll(0f, delta) else scroll(delta, 0f)
                }
            }
        }
        fun visit(view: View) {
            if (view is RootForTest) collect(view.semanticsOwner.rootSemanticsNode)
            else if (view is ViewGroup) for (i in 0 until view.childCount) visit(view.getChildAt(i))
        }
        visit(root)
        return cards
    }
}
