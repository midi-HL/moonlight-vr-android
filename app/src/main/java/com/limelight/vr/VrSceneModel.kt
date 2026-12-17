package com.limelight.vr

import android.graphics.drawable.Drawable
import android.widget.EditText

internal class VrTextInput(val initial: String, val password: Boolean, val save: (String) -> Unit)

internal data class VrSceneCard(
    val key: String,
    val title: String,
    val detail: String = "",
    val status: String = "",
    val icon: Drawable? = null,
    val enabled: Boolean = true,
    val field: EditText? = null,
    val input: VrTextInput? = null,
    val options: (() -> Unit)? = null,
    val adjust: ((Int) -> Unit)? = null,
    val checked: Boolean? = null,
    val fraction: Float? = null,
    val activate: (() -> Unit)? = null,
)

internal data class VrScenePage(
    val id: String,
    val title: String,
    val cards: List<VrSceneCard>,
    val subtitle: String = "",
    val grid: Boolean = false,
    val input: Boolean = false,
    val initial: Int = 0,
    val back: (() -> Unit)? = null,
    val opacity: Float = 1f,
    val keyboardColumns: Int = 10,
    val keyboardRows: Int = 0,
    val inputPreview: String? = null,
) {
    val columns get() = if (input) keyboardColumns.coerceAtLeast(1) else if (grid) 3 else 1
    val capacity get() = if (input) columns * (keyboardRows.takeIf { it > 0 } ?: 4) else if (grid) 6 else 5
    val keys get() = cards.map { it.key }
}
