package com.limelight.vr

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import com.google.zxing.LuminanceSource
import com.google.zxing.MultiFormatReader
import com.google.zxing.Result
import com.google.zxing.ResultPoint
import com.google.zxing.client.android.R as ScanR
import com.journeyapps.barcodescanner.CaptureManager
import com.journeyapps.barcodescanner.Decoder
import com.journeyapps.barcodescanner.DecoratedBarcodeView

/** The finder uses the very same rotated, cropped camera samples as ZXing. */
class VrScanActivity : Activity() {
    private lateinit var scanner: DecoratedBarcodeView
    private lateinit var capture: CaptureManager
    private var error: AlertDialog? = null
    private val filter = Paint(Paint.FILTER_BITMAP_FLAG)
    private var frame: Bitmap? = null
    private var lastSample = 0L
    @Volatile private var generation = 0

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        setContentView(ScanR.layout.zxing_capture)
        scanner = findViewById(ScanR.id.zxing_barcode_scanner)
        capture = object : CaptureManager(this, scanner) {
            override fun displayFrameworkBugMessageAndExit(message: String?) {
                if (isFinishing || isDestroyed || error?.isShowing == true) return
                error = AlertDialog.Builder(this@VrScanActivity)
                    .setTitle(ScanR.string.zxing_app_name)
                    .setMessage(message?.takeIf { it.isNotBlank() } ?: getString(ScanR.string.zxing_msg_camera_framework_bug))
                    .setPositiveButton(android.R.string.ok) { _, _ -> this@VrScanActivity.finish() }
                    .setOnCancelListener { this@VrScanActivity.finish() }.show().also(VrSession::registerDialog)
            }
        }
        capture.initializeFromIntent(intent, state)
        val factory = scanner.decoderFactory
        scanner.setDecoderFactory { hints ->
            val delegate = factory.createDecoder(hints)
            val owner = generation
            object : Decoder(MultiFormatReader()) {
                override fun decode(source: LuminanceSource): Result? {
                    if (owner == generation && SystemClock.elapsedRealtime() - lastSample >= 80L) {
                        lastSample = SystemClock.elapsedRealtime()
                        val w = source.width
                        val h = source.height
                        val y = source.matrix
                        val downsample = minOf(1f, 720f / maxOf(w, h))
                        val outWidth = (w * downsample).toInt().coerceAtLeast(1)
                        val outHeight = (h * downsample).toInt().coerceAtLeast(1)
                        val pixels = IntArray(outWidth * outHeight)
                        for (row in 0 until outHeight) {
                            val sourceRow = (row * h / outHeight).coerceAtMost(h - 1) * w
                            for (column in 0 until outWidth) {
                                val value = y[sourceRow + (column * w / outWidth).coerceAtMost(w - 1)].toInt() and 255
                                pixels[row * outWidth + column] = (value * 0x010101) or -0x1000000
                            }
                        }
                        val next = Bitmap.createBitmap(pixels, outWidth, outHeight, Bitmap.Config.ARGB_8888)
                        runOnUiThread {
                            if (owner == generation && !isFinishing && !isDestroyed) {
                                frame?.recycle()
                                frame = next
                            } else next.recycle()
                        }
                    }
                    return delegate.decode(source)
                }
                override fun foundPossibleResultPoint(point: ResultPoint) = delegate.foundPossibleResultPoint(point)
                override fun getPossibleResultPoints(): MutableList<ResultPoint> = delegate.possibleResultPoints
            }
        }
        capture.decode()
    }

    internal fun drawPreview(canvas: Canvas, area: RectF): Boolean {
        val pixels = frame ?: return false
        val scale = minOf(area.width() / pixels.width, area.height() / pixels.height)
        val dx = pixels.width * scale / 2
        val dy = pixels.height * scale / 2
        canvas.drawBitmap(pixels, null, RectF(area.centerX()-dx, area.centerY()-dy,
            area.centerX()+dx, area.centerY()+dy), filter)
        return true
    }

    override fun onResume() { super.onResume(); capture.onResume() }
    override fun onPause() {
        super.onPause()
        generation++
        capture.onPause()
        frame?.recycle()
        frame = null
    }
    override fun onDestroy() { error?.dismiss(); capture.onDestroy(); super.onDestroy() }
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        capture.onSaveInstanceState(outState)
    }
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, results)
        capture.onRequestPermissionsResult(requestCode, permissions, results)
    }
    override fun onKeyDown(code: Int, event: KeyEvent): Boolean =
        scanner.onKeyDown(code, event) || super.onKeyDown(code, event)
}
