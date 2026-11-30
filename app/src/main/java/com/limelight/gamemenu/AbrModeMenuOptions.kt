package com.limelight.gamemenu

/** ABR choices use the normal in-dialog page stack and retain its input owner. */
internal fun createAbrModeMenuOptions(
    names: List<String>,
    values: List<String>,
    selectedMode: String,
    cancelLabel: String,
    onSelect: (String) -> Unit,
    onBack: () -> Unit
): List<GameMenu.MenuOption> = values.mapIndexed { index, value ->
    GameMenu.MenuOption(
        label = names.getOrElse(index) { value },
        isWithGameFocus = false,
        runnable = Runnable {
            onSelect(value)
            onBack()
        },
        iconKey = null,
        isShowIcon = false,
        isKeepDialog = true,
        selected = value == selectedMode
    )
} + createGameMenuBackOption(cancelLabel, onBack)
