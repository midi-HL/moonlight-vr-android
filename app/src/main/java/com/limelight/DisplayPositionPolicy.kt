package com.limelight

import android.annotation.SuppressLint
import android.view.Gravity
import com.limelight.preferences.PreferenceConfiguration.ScreenPosition

internal data class DisplayPositionPlacement(
    val gravity: Int,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
)

/** Calculates a complete placement, without carrying margins from the preceding anchor. */
internal object DisplayPositionPolicy {
    // ScreenPosition names and saved offsets describe physical display edges, not text direction.
    @SuppressLint("RtlHardcoded")
    fun resolve(
        position: ScreenPosition,
        streamWidth: Int,
        streamHeight: Int,
        offsetPercentX: Int,
        offsetPercentY: Int
    ): DisplayPositionPlacement {
        val gravity = when (position) {
            ScreenPosition.TOP_LEFT -> Gravity.TOP or Gravity.LEFT
            ScreenPosition.TOP_CENTER -> Gravity.TOP or Gravity.CENTER_HORIZONTAL
            ScreenPosition.TOP_RIGHT -> Gravity.TOP or Gravity.RIGHT
            ScreenPosition.CENTER_LEFT -> Gravity.CENTER_VERTICAL or Gravity.LEFT
            ScreenPosition.CENTER -> Gravity.CENTER
            ScreenPosition.CENTER_RIGHT -> Gravity.CENTER_VERTICAL or Gravity.RIGHT
            ScreenPosition.BOTTOM_LEFT -> Gravity.BOTTOM or Gravity.LEFT
            ScreenPosition.BOTTOM_CENTER -> Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            ScreenPosition.BOTTOM_RIGHT -> Gravity.BOTTOM or Gravity.RIGHT
        }
        // Keep the existing units: percentage of the configured stream dimensions.
        val xOffset = streamWidth * offsetPercentX / 100
        val yOffset = streamHeight * offsetPercentY / 100
        val horizontal = gravity and Gravity.HORIZONTAL_GRAVITY_MASK
        val vertical = gravity and Gravity.VERTICAL_GRAVITY_MASK
        return DisplayPositionPlacement(
            gravity = gravity,
            left = if (horizontal == Gravity.LEFT) xOffset else 0,
            top = if (vertical == Gravity.TOP) yOffset else 0,
            right = if (horizontal == Gravity.RIGHT) xOffset else 0,
            bottom = if (vertical == Gravity.BOTTOM) yOffset else 0
        )
    }
}
