package com.limelight.vr

import android.content.Context
import android.graphics.Color
import android.util.TypedValue
import androidx.core.graphics.ColorUtils
import com.limelight.R
import com.limelight.utils.AppTheme

/** Resolve the same preference and background accent as the host, including detached tools. */
internal class VrPalette(private val context: Context) {
    private var lastBucket: Int? = null
    private var night = false
    private var accentColor = 0
    val surface get() = if (night) 0xff191a1c.toInt() else 0xffe1e2e5.toInt()
    val raised get() = if (night) 0xff2c2d30.toInt() else 0xfff3f3f5.toInt()
    val text get() = if (night) 0xffeeeef0.toInt() else 0xff202124.toInt()
    val secondary get() = if (night) 0xffc3c5ca.toInt() else 0xff484a50.toInt()
    val track get() = if (night) 0xff64676e.toInt() else 0xffa3a6ad.toInt()
    val error get() = if (night) 0xffffb4ab.toInt() else 0xff95251e.toInt()
    val accent get() = accentColor
    val selected get() = ColorUtils.blendARGB(surface, accent, .17f)
    val muted get() = ColorUtils.blendARGB(surface, text, .09f)
    val danger get() = ColorUtils.blendARGB(surface, error, .12f)

    init { refresh() }

    fun refresh(): Boolean {
        val bucket = AppTheme.activeBucket(context)
        val dark = AppTheme.wantedNight(context)
        if (lastBucket == bucket && night == dark) return false
        lastBucket = bucket
        night = dark
        val value = TypedValue()
        val theme = AppTheme.paletteContext(context, bucket).theme
        val seed = if (theme.resolveAttribute(R.attr.appAccent, value, true))
            ColorUtils.setAlphaComponent(value.data, 255) else 0xffb34b72.toInt()
        val target = if (dark) Color.WHITE else Color.BLACK
        // Keep the chosen hue legible on the tinted focus row as well as the plain surface.
        for (i in 0..20) {
            accentColor = ColorUtils.blendARGB(seed, target, i / 20f)
            if (ColorUtils.calculateContrast(accent, selected) >= 4.5) break
        }
        return true
    }
}
