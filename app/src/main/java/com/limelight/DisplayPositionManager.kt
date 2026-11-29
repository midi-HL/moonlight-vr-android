package com.limelight

import android.app.Activity
import android.widget.FrameLayout

import com.limelight.preferences.PreferenceConfiguration
import com.limelight.ui.StreamView

/**
 * 屏幕位置管理器
 * 负责根据用户偏好设置（位置与偏移）调整串流视图的位置与边距。
 */
class DisplayPositionManager(
    private val activity: Activity,
    private val prefConfig: PreferenceConfiguration,
    private val streamView: StreamView
) {

    fun setupDisplayPosition() {
        // 获取当前偏好设置
        val config = PreferenceConfiguration.readPreferences(activity)

        // 获取视图容器
        val layoutParams = streamView.layoutParams
        if (layoutParams is FrameLayout.LayoutParams) {
            val placement = DisplayPositionPolicy.resolve(
                config.screenPosition, prefConfig.width, prefConfig.height,
                config.screenOffsetX, config.screenOffsetY
            )
            layoutParams.gravity = placement.gravity
            // Replace all margins: a prior anchor must not shift the next placement.
            layoutParams.setMargins(placement.left, placement.top, placement.right, placement.bottom)

            // 应用更新后的布局参数
            streamView.layoutParams = layoutParams
        }
    }

    // 更新刷新显示位置方法
    fun refreshDisplayPosition(surfaceCreated: Boolean) {
        if (surfaceCreated) {
            setupDisplayPosition()
        }
    }
}
