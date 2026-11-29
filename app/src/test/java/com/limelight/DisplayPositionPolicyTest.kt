package com.limelight

import android.view.Gravity
import com.limelight.preferences.PreferenceConfiguration.ScreenPosition
import org.junit.Assert.assertEquals
import org.junit.Test

class DisplayPositionPolicyTest {
    @Test fun allNineAnchorsApplyOffsetsOnlyOnTheirAnchoredEdges() {
        val expected = mapOf(
            ScreenPosition.TOP_LEFT to DisplayPositionPlacement(Gravity.TOP or Gravity.LEFT, 200, 100, 0, 0),
            ScreenPosition.TOP_CENTER to DisplayPositionPlacement(Gravity.TOP or Gravity.CENTER_HORIZONTAL, 0, 100, 0, 0),
            ScreenPosition.TOP_RIGHT to DisplayPositionPlacement(Gravity.TOP or Gravity.RIGHT, 0, 100, 200, 0),
            ScreenPosition.CENTER_LEFT to DisplayPositionPlacement(Gravity.CENTER_VERTICAL or Gravity.LEFT, 200, 0, 0, 0),
            ScreenPosition.CENTER to DisplayPositionPlacement(Gravity.CENTER, 0, 0, 0, 0),
            ScreenPosition.CENTER_RIGHT to DisplayPositionPlacement(Gravity.CENTER_VERTICAL or Gravity.RIGHT, 0, 0, 200, 0),
            ScreenPosition.BOTTOM_LEFT to DisplayPositionPlacement(Gravity.BOTTOM or Gravity.LEFT, 200, 0, 0, 100),
            ScreenPosition.BOTTOM_CENTER to DisplayPositionPlacement(Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL, 0, 0, 0, 100),
            ScreenPosition.BOTTOM_RIGHT to DisplayPositionPlacement(Gravity.BOTTOM or Gravity.RIGHT, 0, 0, 200, 100)
        )
        assertEquals(ScreenPosition.values().toSet(), expected.keys)
        expected.forEach { (position, placement) ->
            assertEquals(position.name, placement, resolve(position))
        }
    }

    @Test fun switchingOppositeAnchorsAndReturningToCenterReplacesAllMargins() {
        val topLeft = resolve(ScreenPosition.TOP_LEFT)
        assertEquals(listOf(200, 100, 0, 0), topLeft.margins())
        val bottomRight = resolve(ScreenPosition.BOTTOM_RIGHT)
        assertEquals(listOf(0, 0, 200, 100), bottomRight.margins())
        val center = resolve(ScreenPosition.CENTER)
        assertEquals(listOf(0, 0, 0, 0), center.margins())
        assertEquals(topLeft, resolve(ScreenPosition.TOP_LEFT))
    }

    @Test fun zeroOffsetsClearEveryAnchorAndPreserveItsGravity() {
        ScreenPosition.values().forEach { position ->
            resolve(position)
            val cleared = DisplayPositionPolicy.resolve(position, 2000, 1000, 0, 0)
            assertEquals(position.name, listOf(0, 0, 0, 0), cleared.margins())
            assertEquals(resolve(position).gravity, cleared.gravity)
        }
    }

    @Test fun offsetUnitsRemainIntegerPercentOfStreamSize() {
        val placement = DisplayPositionPolicy.resolve(ScreenPosition.TOP_LEFT, 1920, 1080, 3, 7)
        assertEquals(listOf(57, 75, 0, 0), placement.margins())
        val full = DisplayPositionPolicy.resolve(ScreenPosition.BOTTOM_RIGHT, 1920, 1080, 100, 100)
        assertEquals(listOf(0, 0, 1920, 1080), full.margins())
    }

    private fun resolve(position: ScreenPosition) =
        DisplayPositionPolicy.resolve(position, 2000, 1000, 10, 10)

    private fun DisplayPositionPlacement.margins() = listOf(left, top, right, bottom)
}
