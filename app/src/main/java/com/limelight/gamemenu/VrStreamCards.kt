package com.limelight.gamemenu

import android.content.Context
import com.limelight.R
import com.limelight.binding.audio.AudioVibrationService
import com.limelight.preferences.PreferenceConfiguration
import com.limelight.vr.VrSceneCard

/** A parent can own both a submenu and a quick control. Keep both reachable with A. */
internal fun vrMenuOptionCards(
    items: List<GameMenu.MenuOption>,
    onOption: (GameMenu.MenuOption) -> Unit,
    onToggle: (GameMenu.InlineControl.Toggle) -> Unit,
    onSegment: (GameMenu.SegmentOption) -> Unit,
): List<VrSceneCard> = buildList {
    items.forEachIndexed { index, option ->
        val control = option.inlineControl
        val toggle = control as? GameMenu.InlineControl.Toggle
        val separateControl = control is GameMenu.InlineControl.Segmented || toggle?.toggleAction != null
        if (separateControl && option.showChevron && option.runnable != null) {
            add(VrSceneCard("submenu-$index", option.label, option.subtitle.orEmpty(), "›") { onOption(option) })
        }
        if (control is GameMenu.InlineControl.Segmented) {
            control.segments.forEachIndexed { part, segment ->
                add(VrSceneCard("segment-$index-$part", segment.label, segment.subtitle ?: option.label,
                    status = if (segment.selected) "✓" else "") { onSegment(segment) })
            }
        } else {
            val status = when {
                option.selected -> "✓"
                option.showChevron && !separateControl -> "›"
                else -> ""
            }
            add(VrSceneCard("option-$index", option.label, option.subtitle.orEmpty(), status,
                checked = toggle?.checked) {
                if (toggle?.toggleAction != null) onToggle(toggle) else onOption(option)
            })
        }
    }
}

internal fun vrMenuOpacity(percent: Int): Float = percent.coerceIn(
    PreferenceConfiguration.MIN_GAME_MENU_OPACITY,
    PreferenceConfiguration.MAX_GAME_MENU_OPACITY
) / 100f

/** Same visibility and callbacks as GameMenuCards. Selection belongs to the VR cursor. */
internal fun vrStreamCards(
    context: Context,
    state: GameMenuComposeUiState,
    actions: GameMenuCallbacks,
    onOpacityChanged: (Int) -> Unit,
): List<VrSceneCard> = buildList {
    fun label(id: Int) = context.getString(id)
    fun toggle(key: String, title: Int, checked: Boolean, change: (Boolean) -> Unit) {
        add(VrSceneCard(key, label(title), checked = checked) { change(!checked) })
    }
    fun addTouchModeCards() {
        val touchpad = state.touchpadSensitivity.pointer.applicable
        val pointer = if (touchpad) state.touchpadSensitivity.pointer else state.touchPointerSensitivity
        if (!pointer.applicable) return
        val title = if (touchpad) label(TouchpadPresetField.SENSITIVITY.label)
            else label(R.string.game_menu_touch_pointer_speed)
        val maximum = if (touchpad) TouchpadPresetField.SENSITIVITY.max
            else TouchPointerSensitivityPolicy.MAX_PERCENT
        add(VrSceneCard("pointer-sensitivity", title,
            status = context.getString(R.string.game_menu_touch_pointer_speed_value, pointer.percent),
            fraction = pointer.percent / maximum.toFloat(),
            adjust = { direction ->
                val next = (pointer.percent + direction * TouchPointerSensitivityPolicy.DPAD_STEP_PERCENT)
                    .coerceIn(if (touchpad) 1 else TouchPointerSensitivityPolicy.MIN_PERCENT, maximum)
                if (touchpad) actions.onTouchpadSensitivity(TouchpadPresetField.SENSITIVITY, next.toFloat())
                else actions.onTouchPointerSensitivity(next.toFloat())
            }, activate = {
                if (touchpad) actions.onTouchpadSensitivityFinished()
                else actions.onTouchPointerSensitivityFinished()
            }))
        if (touchpad) {
            val scroll = state.touchpadSensitivity.scrollPercent
            add(VrSceneCard("scroll-sensitivity", label(TouchpadPresetField.SCROLL_SPEED.label),
                status = context.getString(R.string.game_menu_touch_pointer_speed_value, scroll),
                fraction = scroll / TouchpadPresetField.SCROLL_SPEED.max.toFloat(),
                adjust = { direction ->
                    val next = (scroll + direction * TouchPointerSensitivityPolicy.DPAD_STEP_PERCENT)
                        .coerceIn(1, TouchpadPresetField.SCROLL_SPEED.max)
                    actions.onTouchpadSensitivity(TouchpadPresetField.SCROLL_SPEED, next.toFloat())
                }, activate = actions.onTouchpadSensitivityFinished))
        }
        pointer.presets.forEach { preset ->
            add(VrSceneCard("touch-preset-${preset.id}", preset.name,
                detail = label(R.string.game_menu_touch_pointer_saved_presets),
                status = if (preset.id == pointer.activePresetId) "✓" else "",
                activate = {
                    if (touchpad) actions.onApplyTouchpadPreset(preset.id)
                    else actions.onApplyTouchPointerSensitivityPreset(preset.id)
                }))
        }
        add(VrSceneCard("touch-save-preset", label(R.string.game_menu_touch_pointer_save_preset),
            activate = if (touchpad) actions.onSaveTouchpadPreset else actions.onSaveTouchPointerSensitivityPreset))
        add(VrSceneCard("touch-manage-presets", label(R.string.game_menu_touch_pointer_manage_presets),
            activate = if (touchpad) actions.onManageTouchpadPresets else actions.onManageTouchPointerSensitivityPresets))
    }
    if (state.pageLayout == GameMenuPageLayout.MICROPHONE) {
        val mic = state.microphone
        for (choice in mic.choices) {
            add(VrSceneCard("mic-" + choice.key, choice.name, mic.status,
                if (choice.key == mic.selectedKey) "✓" else "") { actions.onMicrophoneInput(choice.key) })
        }
        mic.bluetoothWarning?.let { add(VrSceneCard("warning", it)) }
        return@buildList
    }
    if (state.pageLayout == GameMenuPageLayout.TOUCH_MODE) addTouchModeCards()
    if (state.isSubmenu) return@buildList
    val visible = state.visibleCards
    val video = state.bitrate
    for ((index, action) in state.quickActions.withIndex()) {
        val previous = state.quickActions.getOrNull(index - 1)
        val next = state.quickActions.getOrNull(index + 1)
        add(VrSceneCard("quick-" + action.id, action.label,
            detail = if (state.quickEditMode) label(R.string.quick_button_editor_title) else "",
            enabled = action.enabled || state.quickEditMode,
            options = if (state.quickEditMode) ({ actions.onRemoveQuickAction(action.id) }) else null,
            adjust = if (state.quickEditMode) ({ direction ->
                val target = if (direction < 0) previous else next
                target?.let { actions.onMoveQuickAction(action.id, it.id) }
            }) else null) {
            if (!state.quickEditMode) actions.onQuickAction(action.id)
        })
    }
    if (!state.isSubmenu) {
        add(VrSceneCard("quick-edit", label(R.string.quick_button_editor_title),
            status = if (state.quickEditMode) "✓" else "",
            checked = state.quickEditMode, activate = actions.onToggleQuickEdit))
        if (state.quickEditMode) add(VrSceneCard("quick-add", label(R.string.quick_button_editor_title),
            status = "+", activate = actions.onAddQuickAction))
        add(VrSceneCard("crown", state.crownToggleText, activate = actions.onCrownToggle))
        if (state.usbForwardingEnabled) add(VrSceneCard("usb-devices", label(R.string.usb_forward_title),
            activate = actions.onUsbDevices))
        val opacity = state.gameMenuOpacity
        val minOpacity = PreferenceConfiguration.MIN_GAME_MENU_OPACITY
        val maxOpacity = PreferenceConfiguration.MAX_GAME_MENU_OPACITY
        add(VrSceneCard("opacity", label(R.string.title_game_menu_opacity), status = "$opacity%",
            fraction = (opacity - minOpacity).toFloat() / (maxOpacity - minOpacity),
            adjust = { direction ->
                val next = GameMenuOpacityEditor.step(opacity, direction)
                if (next != opacity) onOpacityChanged(next)
            }))
    }
    if (visible.bitrate) {
        add(VrSceneCard("rate", label(R.string.game_menu_tab_bitrate),
            label(R.string.vr_scene_change), BitrateCardController.formatBitrateMbps(video.selectedBitrateKbps),
            enabled = !video.bitrateUpdating, fraction = video.progress / video.maxProgress.coerceAtLeast(1),
            adjust = { direction ->
                actions.onBitrateProgress((video.progress + direction).coerceIn(0f, video.maxProgress.toFloat()))
            }, activate = actions.onBitrateApply))
        add(VrSceneCard("rate-haptics", video.hapticMode.label(context), activate = actions.onBitrateHapticMode))
        toggle("adaptive", R.string.title_adaptive_bitrate, video.adaptiveBitrate, actions.onBitrateAdaptive)
        if (video.adaptiveBitrate) add(VrSceneCard("abr", label(R.string.title_abr_mode),
            status = video.abrMode, activate = actions.onOpenAbrModeMenu))
    }
    if (visible.display) {
        fun selector(key: String, title: Int, value: String, choices: List<DisplayChoice>, open: () -> Unit) {
            if (choices.isNotEmpty()) add(VrSceneCard(key, label(title), status = value,
                enabled = choices.any { it.enabled }, activate = open))
        }
        selector("size", R.string.title_resolution_list, video.resolutionLabel, video.resolutions, actions.onOpenResolutionSheet)
        selector("fps", R.string.title_fps_list, video.fpsLabel, video.frameRates, actions.onOpenFrameRateSheet)
        selector("layout", R.string.title_screen_combination_mode, video.screenModeLabel, video.screenModes, actions.onOpenScreenModeSheet)
        val scale = video.displayScale
        if (scale.available) for (percent in scale.supportedPercents) {
            add(VrSceneCard("scale-$percent", label(R.string.display_scale_title) + "  $percent%",
                scale.friendlyName, if (percent == scale.currentPercent) "✓" else "",
                enabled = !scale.loading && scale.pendingPercent == null) { actions.onSetDisplayScale(percent) })
        }
        if (scale.available || scale.errorCode != null) add(VrSceneCard("refresh",
            label(R.string.display_scale_refresh), enabled = !scale.loading, activate = actions.onRefreshDisplayScale))
    }
    if (visible.audioHaptics) {
        val audio = state.audioHaptics
        toggle("haptics", R.string.game_menu_tab_audio_haptics, audio.enabled, actions.onAudioHapticsEnabled)
        if (audio.enabled) {
            val max = AudioVibrationService.MAX_STRENGTH.toFloat()
            add(VrSceneCard("strength", label(R.string.title_seekbar_audio_vibration_strength),
                status = context.getString(R.string.game_menu_audio_haptics_strength_value, audio.strength),
                fraction = audio.strength / max, adjust = {
                    actions.onAudioHapticsStrength((audio.strength + it).toFloat().coerceIn(0f, max))
                }, activate = actions.onAudioHapticsStrengthFinished))
            fun choices(title: Int, labels: Int, values: Int, current: String, choose: (String) -> Unit) {
                context.resources.getStringArray(values).zip(context.resources.getStringArray(labels)).forEach { (value, name) ->
                    add(VrSceneCard("$title-$value", name, label(title), if (current == value) "✓" else "") { choose(value) })
                }
            }
            choices(R.string.title_list_audio_vibration_mode, R.array.audio_vibration_mode_names,
                R.array.audio_vibration_mode_values, audio.mode, actions.onAudioHapticsMode)
            choices(R.string.title_list_audio_vibration_scene, R.array.audio_vibration_scene_names,
                R.array.audio_vibration_scene_values, audio.scene.toString()) { it.toIntOrNull()?.let(actions.onAudioHapticsScene) }
        }
        add(VrSceneCard("reset-haptics", label(R.string.game_menu_audio_haptics_reset),
            if (audio.pendingRestart) label(R.string.game_menu_audio_haptics_pending_restart) else "",
            activate = actions.onAudioHapticsReset))
    }
    if (visible.gyro) {
        val gyro = state.gyro
        toggle("gyro", R.string.game_menu_tab_gyro, gyro.enabled, actions.onGyroEnabled)
        if (gyro.enabled) {
            toggle("mouse", R.string.gyro_mouse_mode_label, gyro.mouseMode, actions.onGyroMouseMode)
            add(VrSceneCard("activation", label(R.string.gyro_activation_method),
                status = gyro.activationKeyLabel, activate = actions.onGyroActivationKey))
            add(VrSceneCard("sensitivity", label(R.string.gyro_sensitivity),
                status = "%.1f".format(gyro.sensitivity), fraction = (gyro.sensitivity - .5f) / 9.5f, adjust = {
                    actions.onGyroSensitivity((gyro.sensitivity + it * .1f).coerceIn(.5f, 10f))
                }, activate = actions.onGyroSensitivityFinished))
            toggle("invert-x", R.string.gyro_invert_x_axis, gyro.invertX, actions.onGyroInvertX)
            toggle("invert-y", R.string.gyro_invert_y_axis, gyro.invertY, actions.onGyroInvertY)
        }
    }
    if (visible.shortcuts) state.customKeys.forEachIndexed { index, key ->
        add(VrSceneCard("key-$index", key.name, label(R.string.game_menu_tab_shortcuts)) { actions.onCustomKey(key) })
    }
    if (visible.waveformHaptics) for (route in state.waveformHaptics.routes) {
        val action = when {
            route.testing -> label(R.string.waveform_test_cancel)
            route.canTest -> label(R.string.waveform_test_channels)
            else -> ""
        }
        add(VrSceneCard("wave-" + route.id, route.label, route.status, action,
            enabled = route.canTest || route.testing) { actions.onWaveformTest(route.id, route.testing) })
    }
    add(VrSceneCard("cards", label(R.string.game_menu_card_config_title), activate = actions.onEditCards))
}
