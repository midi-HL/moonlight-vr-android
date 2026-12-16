package com.limelight.vr

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.TextureView
import com.journeyapps.barcodescanner.CaptureActivity
import com.journeyapps.barcodescanner.DecoratedBarcodeView

/** ZXing still owns permissions, autofocus, decoding, cancellation and the result Intent. */
class VrScanActivity : CaptureActivity() {
    private lateinit var scanner: DecoratedBarcodeView
    private var frame: Bitmap? = null
    internal var previewDrawn = false
        private set
    private val filter = Paint(Paint.FILTER_BITMAP_FLAG)

    override fun initializeContent(): DecoratedBarcodeView {
        scanner = super.initializeContent()
        scanner.barcodeView.isUseTextureView = true
        return scanner
    }

    internal fun drawPreview(canvas: Canvas, area: RectF): Boolean {
        if (!::scanner.isInitialized || isFinishing || isDestroyed) return false
        val preview = scanner.barcodeView
        if (!preview.isPreviewActive) return false
        val texture = (0 until preview.childCount).map { preview.getChildAt(it) }
            .filterIsInstance<TextureView>().firstOrNull() ?: return false
        if (!texture.isAvailable || texture.width <= 0 || texture.height <= 0) return false
        val width = minOf(960, texture.width)
        val height = (texture.height.toLong() * width / texture.width).toInt().coerceAtLeast(1)
        val target = frame?.takeIf { it.width == width && it.height == height } ?: run {
            frame?.recycle()
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { frame = it }
        }
        val pixels = try { texture.getBitmap(target) } catch (_: IllegalStateException) { null } ?: return false
        val scale = minOf(area.width() / width, area.height() / height)
        val x = area.centerX() - width * scale / 2
        val y = area.centerY() - height * scale / 2
        canvas.drawBitmap(pixels, null, RectF(x, y, x + width * scale, y + height * scale), filter)
        previewDrawn = true
        return true
    }

    override fun onPause() {
        super.onPause()
        releaseFrame()
    }

    override fun onDestroy() {
        releaseFrame()
        super.onDestroy()
    }

    private fun releaseFrame() {
        frame?.takeUnless { it.isRecycled }?.recycle()
        frame = null
        previewDrawn = false
    }
}
