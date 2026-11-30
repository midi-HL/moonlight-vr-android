package com.limelight.preferences

import android.content.Context
import androidx.preference.ListPreference
import android.util.AttributeSet

class PerfOverlayOrientationPreference : ListPreference {
    constructor(context: Context, attrs: AttributeSet?, defStyleAttr: Int, defStyleRes: Int) :
        super(context, attrs, defStyleAttr, defStyleRes)

    constructor(context: Context, attrs: AttributeSet?, defStyleAttr: Int) :
        super(context, attrs, defStyleAttr)

    constructor(context: Context, attrs: AttributeSet?) :
        super(context, attrs)

    constructor(context: Context) :
        super(context)

    override fun setValue(value: String?) {
        // The change listener runs before persistence; the dependent list reads storage.
        super.setValue(value)
        updatePositionPreference()
    }

    private fun updatePositionPreference() {
        val preferenceManager = preferenceManager ?: return
        val positionPref = preferenceManager.findPreference("list_perf_overlay_position")
                as? DynamicPerfOverlayPositionPreference
        positionPref?.refreshEntries()
    }
}
