package com.limelight.preferences

import android.annotation.SuppressLint
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.MotionEvent
import android.view.View
import android.widget.ImageView
import android.widget.EditText
import android.widget.SeekBar
import android.widget.TextView
import com.limelight.utils.VrToast as Toast
import com.limelight.vr.VrSceneCard
import com.limelight.vr.VrScenePage
import com.limelight.vr.VrSession
import com.limelight.vr.VrSheet
import com.limelight.vr.VrSettingsStore
import com.limelight.vr.VrViewerProfile

import androidx.appcompat.app.AlertDialog
import androidx.preference.PreferenceDialogFragmentCompat
import androidx.preference.PreferenceManager
import androidx.core.content.edit
import androidx.core.widget.doAfterTextChanged

import com.limelight.R
import com.limelight.binding.input.isZeroControllerDeadzone
import com.limelight.gamemenu.BitrateCardController
import com.limelight.utils.AppDialogStyler
import kotlin.math.roundToInt
import kotlin.math.abs
import java.util.Locale
import com.limelight.utils.UiHelper

/** Accept only values that survive conversion to the integer preference without rounding. */
internal fun parseSeekBarNumber(text: String, divisor: Int, min: Int, max: Int): Int? {
    val raw = text.trim().replace(',', '.').toDoubleOrNull() ?: return null
    val scaled = raw * divisor
    if (!scaled.isFinite() || scaled < min || scaled > max) return null
    val value = scaled.roundToInt()
    return value.takeIf { abs(scaled - value) < 0.001 }
}

class SeekBarPreferenceDialogFragment : PreferenceDialogFragmentCompat() {

    private var seekBar: SeekBar? = null
    private lateinit var valueText: TextView
    private var numberInput: EditText? = null
    private var syncingNumber = false
    private var enteredValue: Int? = null
    private var useRecommendedBitrate = false
    private val stepButtonCleanups = mutableListOf<() -> Unit>()

    private val pref: SeekBarPreference
        get() = preference as SeekBarPreference

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setStyle(STYLE_NORMAL, R.style.AppDialogStyle)
    }

    override fun onPrepareDialogBuilder(builder: AlertDialog.Builder) {
        super.onPrepareDialogBuilder(builder)
        if (pref.isLogarithmic) {
            builder.setNeutralButton(R.string.title_restore_recommended_bitrate, null)
        }
    }

    override fun onStart() {
        dialog?.let { AppDialogStyler.installDismissKeys(it) }
        super.onStart()
        dialog?.window?.setBackgroundDrawableResource(R.drawable.app_dialog_bg_cute)
        tintDialogButtons()
        val alert = dialog as? AlertDialog ?: return
        val recommended = if (pref.isLogarithmic) PreferenceConfiguration.getDefaultBitrate(requireContext()) else null
        alert.window?.decorView?.setTag(R.id.vr_sheet_model, VrSheet { vrValuePage(alert, recommended) })
        if (recommended != null) {
            alert.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                syncingNumber = true
                seekBar?.progress = pref.logToLinear(recommended)
                syncingNumber = false
                updateValueText(recommended)
                numberInput?.error = null
                useRecommendedBitrate = true
            }
        }
        numberInput?.let { input ->
            alert.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val value = readNumber()
                if (value == null) {
                    input.error = getString(R.string.numeric_parameter_range,
                        pref.formatDisplayValue(pref.minValue), pref.formatDisplayValue(pref.maxValue),
                        pref.suffix.orEmpty())
                    if (!VrSession.enabled) input.requestFocus()
                } else {
                    enteredValue = value
                    onClick(alert, AlertDialog.BUTTON_POSITIVE)
                    dismiss()
                }
            }
        }
    }

    // AppDialogStyler installs the VR window hook. Reuse this dialog's validation,
    // range mapping and commit/cancel paths without exposing its Android layout.
    private fun vrValuePage(alert: AlertDialog, recommended: Int?): VrScenePage {
        val bar = checkNotNull(seekBar)
        val input = numberInput
        val title = pref.title.toString()
        val range = getString(R.string.numeric_parameter_range, pref.formatDisplayValue(pref.minValue),
            pref.formatDisplayValue(pref.maxValue), pref.suffix.orEmpty())
        val cards = buildList {
            add(VrSceneCard("vr-value", title, input?.error?.toString() ?: range,
                if (input != null) input.text.toString() + " " + pref.suffix.orEmpty()
                else valueText.text.toString(), field = input,
                fraction = bar.progress.toFloat() / bar.max.coerceAtLeast(1),
                adjust = { direction ->
                    useRecommendedBitrate = false
                    val step = (pref.keyStepSize.takeIf { it > 0 } ?: pref.stepSize).coerceAtLeast(1)
                    bar.progress += direction * step
                }))
            if (recommended != null) {
                val restore = alert.getButton(AlertDialog.BUTTON_NEUTRAL)
                add(VrSceneCard("vr-recommend", restore.text.toString(),
                    getString(R.string.summary_recommended_bitrate,
                        pref.formatDisplayValue(recommended)),
                    if (useRecommendedBitrate) "✓" else "") { restore.performClick() })
            }
            val save = alert.getButton(AlertDialog.BUTTON_POSITIVE)
            val cancel = alert.getButton(AlertDialog.BUTTON_NEGATIVE)
            add(VrSceneCard("vr-save", save.text.toString()) { save.performClick() })
            add(VrSceneCard("vr-cancel", cancel.text.toString()) { cancel.performClick() })
        }
        return VrScenePage("vr-adjust-" + pref.key, title, cards,
            subtitle = pref.dialogMessageText.orEmpty(), back = { alert.cancel() })
    }

    @SuppressLint("UseCompatLoadingForDrawables")
    override fun onBindDialogView(layout: View) {
        super.onBindDialogView(layout)
        stepButtonCleanups.forEach { it() }
        stepButtonCleanups.clear()

        val pref = pref
        // 确保从持久化存储加载最新值
        pref.refreshCurrentValue()
        if (pref.isLogarithmic) {
            useRecommendedBitrate = PreferenceManager.getDefaultSharedPreferences(requireContext())
                .getBoolean(PreferenceConfiguration.AUTO_ADJUST_BITRATE_PREF_STRING, true)
        }

        // Message text
        val messageView = layout.findViewById<TextView>(R.id.pref_seekbar_message)
        if (pref.dialogMessageText != null) {
            messageView.text = pref.dialogMessageText
            if (pref.isLogarithmic) {
                messageView.append("\n" + getString(R.string.summary_recommended_bitrate,
                    pref.formatDisplayValue(PreferenceConfiguration.getDefaultBitrate(requireContext()))))
            }
            messageView.visibility = View.VISIBLE
        }

        // Value display
        valueText = layout.findViewById(R.id.pref_seekbar_value)
        val numeric = pref.isLogarithmic || pref.key == "seekbar_fec_percentage"
        numberInput = layout.findViewById<EditText>(R.id.pref_seekbar_input).takeIf { numeric }
        if (numeric) {
            valueText.visibility = View.GONE
            numberInput?.apply {
                visibility = View.VISIBLE
                contentDescription = pref.title
                if (VrSession.enabled) showSoftInputOnFocus = false
                inputType = InputType.TYPE_CLASS_NUMBER or
                    (if (pref.divisor == 1) 0 else InputType.TYPE_NUMBER_FLAG_DECIMAL)
            }
            layout.findViewById<TextView>(R.id.pref_seekbar_unit).apply {
                visibility = View.VISIBLE
                text = pref.suffix
            }
        }

        // +/- buttons (logarithmic mode only)
        val btnMinus = layout.findViewById<ImageView>(R.id.pref_seekbar_btn_minus)
        val btnPlus = layout.findViewById<ImageView>(R.id.pref_seekbar_btn_plus)
        if (numeric) {
            btnMinus.setImageResource(R.drawable.ic_pref_minus)
            btnPlus.setImageResource(R.drawable.ic_pref_plus)
            btnMinus.visibility = View.VISIBLE
            btnPlus.visibility = View.VISIBLE
            setupLongPressView(btnMinus, -1)
            setupLongPressView(btnPlus, 1)
        }

        // SeekBar
        // 当最小值为负数（如 -20dB）时使用偏移映射：progress 范围 0..(max-min)，
        // 显示值 = min + progress，保证 0 值位于滑块正中且负值可调。
        val viewerRange = VrSettingsStore.isViewerRange(pref.key)
        val usesOffsetRange = !pref.isLogarithmic && (pref.minValue < 0 || viewerRange)
        seekBar = layout.findViewById(R.id.pref_seekbar)
        seekBar!!.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar, value: Int, fromUser: Boolean) {
                if (fromUser) useRecommendedBitrate = false
                if (pref.isLogarithmic) {
                    if (!syncingNumber) updateValueText(pref.linearToLog(value))
                    return
                }
                // 将 progress 换算为显示值
                val displayValue = if (usesOffsetRange) value + pref.minValue else value

                if (displayValue < pref.minValue) {
                    seekBar.progress = if (usesOffsetRange) 0 else pref.minValue
                    return
                }
                if (displayValue > pref.maxValue) {
                    seekBar.progress = if (usesOffsetRange) pref.maxValue - pref.minValue else pref.maxValue
                    return
                }

                if (!pref.isLogarithmic) {
                    // Preserve off-grid V2 defaults and migrated IPD when opening a slider.
                    val roundedValue = if (viewerRange) {
                        VrViewerProfile.snapMilli(displayValue, pref.currentValue, pref.stepSize,
                            pref.minValue, pref.maxValue)
                    } else maxOf(pref.minValue, (displayValue.toFloat() / pref.stepSize).roundToInt() * pref.stepSize)
                    val snappedProgress = if (usesOffsetRange) roundedValue - pref.minValue else roundedValue
                    if (snappedProgress != value) {
                        seekBar.progress = snappedProgress
                        return
                    }
                }

                if (!syncingNumber) {
                    updateValueText(if (pref.isLogarithmic) pref.linearToLog(displayValue) else displayValue)
                }
            }

            override fun onStartTrackingTouch(seekBar: SeekBar) {}
            override fun onStopTrackingTouch(seekBar: SeekBar) {}
        })

        // Tick marks
        if (pref.showTickMarks && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val tickDrawable: Drawable? = requireContext().getDrawable(R.drawable.pref_seekbar_tick)
            seekBar!!.tickMark = tickDrawable
        }

        // Range labels
        val minLabel = layout.findViewById<TextView>(R.id.pref_seekbar_min_label)
        val maxLabel = layout.findViewById<TextView>(R.id.pref_seekbar_max_label)
        minLabel.text = pref.formatDisplayValue(pref.minValue)
        maxLabel.text = pref.formatDisplayValue(pref.maxValue)

        // Initialize seekbar
        // 负值域时 seekbar 最大进度为 (max-min)，进度 = 当前值 - min
        seekBar!!.max = when {
            pref.isLogarithmic -> BitrateCardController.bitrateToProgress(pref.maxValue, pref.maxValue)
            usesOffsetRange -> pref.maxValue - pref.minValue
            else -> pref.maxValue
        }
        if (pref.keyStepSize != 0) {
            seekBar!!.keyProgressIncrement = pref.keyStepSize
        }
        seekBar!!.progress = if (pref.isLogarithmic && pref.currentValue > 0) {
            pref.logToLinear(pref.currentValue)
        } else if (usesOffsetRange) {
            (pref.currentValue - pref.minValue).coerceIn(0, pref.maxValue - pref.minValue)
        } else {
            pref.currentValue
        }

        seekBar!!.post { seekBar!!.requestFocus() }
        updateValueText(pref.currentValue)
        numberInput?.doAfterTextChanged {
            if (!syncingNumber) {
                useRecommendedBitrate = false
                readNumber()?.let { value ->
                    numberInput?.error = null
                    syncingNumber = true
                    seekBar?.progress = if (pref.isLogarithmic) pref.logToLinear(value) else value
                    syncingNumber = false
                }
            }
        }
    }

    private fun updateValueText(displayValue: Int) {
        val pref = pref
        var text = pref.formatDisplayValue(displayValue)
        if (pref.suffix != null) {
            text += if (pref.suffix.length > 1) " ${pref.suffix}" else pref.suffix
        }
        valueText.text = text
        numberInput?.let { input ->
            input.error = null
            syncingNumber = true
            val raw = if (pref.divisor == 1) displayValue.toString()
                      else String.format(Locale.ROOT, "%.3f", displayValue / pref.divisor.toDouble())
                          .trimEnd('0').trimEnd('.')
            input.setText(raw)
            syncingNumber = false
        }
    }

    private fun readNumber(): Int? = parseSeekBarNumber(
        numberInput?.text?.toString().orEmpty(), pref.divisor, pref.minValue, pref.maxValue
    )

    private fun adjustValue(direction: Int) {
        val seekBar = seekBar ?: return
        val pref = pref
        useRecommendedBitrate = false

        val currentProgress = seekBar.progress
        val newProgress: Int

        if (pref.isLogarithmic) {
            newProgress = (currentProgress + direction).coerceIn(0, seekBar.max)
        } else {
            newProgress = maxOf(pref.minValue, minOf(pref.maxValue, currentProgress + direction * pref.stepSize))
        }

        seekBar.progress = newProgress
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupLongPressView(view: View, direction: Int) {
        val handler = Handler(Looper.getMainLooper())
        val controller = SeekBarStepButtonController(
            schedule = { runnable, delay -> handler.postDelayed(runnable, delay) },
            unschedule = { runnable -> handler.removeCallbacks(runnable) },
            step = { adjustValue(direction) },
        )
        val cancelRepeat = {
            controller.cancel()
            view.isPressed = false
            view.cancelLongPress()
        }
        stepButtonCleanups += cancelRepeat

        view.setOnClickListener { controller.onClick() }
        view.setOnTouchListener { target, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    controller.onTouchDown()
                    false
                }
                MotionEvent.ACTION_UP -> {
                    val consumeRelease = controller.onTouchUp()
                    if (consumeRelease) {
                        // Consumed UP does not reach View's normal pressed-state cleanup.
                        target.isPressed = false
                        target.cancelLongPress()
                    }
                    consumeRelease
                }
                MotionEvent.ACTION_CANCEL -> {
                    controller.cancel()
                    false
                }
                else -> false
            }
        }
        view.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(view: View) = Unit
            override fun onViewDetachedFromWindow(view: View) {
                cancelRepeat()
            }
        })
    }

    override fun onStop() {
        stepButtonCleanups.forEach { it() }
        super.onStop()
    }

    override fun onDestroyView() {
        stepButtonCleanups.forEach { it() }
        stepButtonCleanups.clear()
        super.onDestroyView()
    }

    private fun tintDialogButtons() {
        val alert = dialog as? AlertDialog ?: return
        AppDialogStyler.tintTitle(alert, requireContext())
        val accentColor = UiHelper.accentColor(requireContext())
        listOf(AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_NEUTRAL)
            .forEach { buttonId ->
                alert.getButton(buttonId)?.setTextColor(accentColor)
            }
    }

    override fun onDialogClosed(positiveResult: Boolean) {
        if (positiveResult && seekBar != null) {
            val pref = pref
            val valueToSave = when {
                enteredValue != null -> enteredValue!!
                pref.isLogarithmic -> pref.linearToLog(seekBar!!.progress)
                pref.minValue < 0 || VrSettingsStore.isViewerRange(pref.key) -> seekBar!!.progress + pref.minValue
                else -> seekBar!!.progress
            }
            if (persistValue(pref, valueToSave) &&
                isZeroControllerDeadzone(pref.key, valueToSave)
            ) {
                Toast.makeText(
                    requireContext(),
                    R.string.toast_zero_deadzone_warning,
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun persistValue(pref: SeekBarPreference, value: Int): Boolean {
        if (!pref.callChangeListener(value)) return false
        if (pref.isLogarithmic) {
            PreferenceManager.getDefaultSharedPreferences(requireContext()).edit {
                putBoolean(PreferenceConfiguration.AUTO_ADJUST_BITRATE_PREF_STRING, useRecommendedBitrate)
            }
        }
        pref.setProgress(value)
        return true
    }

    companion object {
        fun newInstance(key: String): SeekBarPreferenceDialogFragment {
            return SeekBarPreferenceDialogFragment().apply {
                arguments = Bundle(1).apply {
                    putString(ARG_KEY, key)
                }
            }
        }
    }
}
