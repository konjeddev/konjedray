package com.konjed.ray.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlin.math.round

/** VPNizen's six-module quiet zone, rounded finders and 130-unit cockatiel. */
internal object ShareQr {
    private const val BORDER = 6
    private val ink = Color.rgb(82, 33, 57)
    private val burgundy = Color.rgb(153, 45, 71)

    fun render(text: String): Bitmap {
        val dense = text.toByteArray().size > 280
        val correction = if (dense) ErrorCorrectionLevel.M else ErrorCorrectionLevel.H
        val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(
            EncodeHintType.ERROR_CORRECTION to correction, EncodeHintType.MARGIN to 0,
            EncodeHintType.CHARACTER_SET to "UTF-8"))
        val n = matrix.width
        val unit = 2 * maxOf(6, 1080 / (n + 2 * BORDER))
        val side = (n + 2 * BORDER) * unit / 2
        val image = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image)
        canvas.drawColor(Color.WHITE)
        canvas.scale(.5f, .5f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink }
        val u = unit.toFloat()
        for (row in 0 until n) for (col in 0 until n) {
            if (!matrix[col, row]) continue
            if (row < 7 && (col < 7 || col >= n - 7) || row >= n - 7 && col < 7) continue
            val x = (col + BORDER) * u
            val y = (row + BORDER) * u
            if (dense) {
                val r = (unit / 3).toFloat()
                canvas.drawRoundRect(x, y, x + u, y + u, r, r, paint)
            } else canvas.drawCircle(x + u / 2, y + u / 2, u / 2 - 1, paint)
        }
        for ((col, row) in listOf(0 to 0, n - 7 to 0, 0 to n - 7)) {
            val x = (col + BORDER) * u
            val y = (row + BORDER) * u
            fun square(inset: Int, radius: Float, color: Int) {
                paint.color = color
                val r = round(radius * u * if (dense) .45f else 1f)
                val start = inset * u
                val end = (7 - inset) * u
                canvas.drawRoundRect(x + start, y + start, x + end, y + end, r, r, paint)
            }
            square(0, 2.8f, burgundy)
            square(1, 1.8f, Color.WHITE)
            square(2, 1.5f, ink)
        }
        canvas.translate(side.toFloat(), side.toFloat())
        val scale = round(n * u * if (dense) .085f else .13f) / 65f
        canvas.scale(scale, scale)
        cockatiel(canvas, paint)
        return image
    }

    private fun cockatiel(canvas: Canvas, paint: Paint) {
        fun circle(x: Int, y: Int, r: Float, color: Int) {
            paint.color = color
            canvas.drawCircle(x.toFloat(), y.toFloat(), r, paint)
        }
        fun polygon(color: Int, vararg points: Int) {
            paint.color = color
            canvas.drawPath(Path().apply {
                moveTo(points[0].toFloat(), points[1].toFloat())
                for (i in 2 until points.size step 2) lineTo(points[i].toFloat(), points[i+1].toFloat())
                close()
            }, paint)
        }
        val cream = Color.rgb(255, 231, 181)
        circle(0, 0, 65f, Color.WHITE)
        circle(0, 0, 56f, ink)
        polygon(cream, -19,-10, -39,-38, -9,-23, -24,-44, 7,-22, 3,-34, 22,-9)
        circle(0, 6, 30f, cream)
        polygon(cream, -27,-2, -37,32, 1,36, 14,24)
        polygon(Color.rgb(197,195,180), 26,-2, 40,9, 28,16, 22,10)
        circle(14, 0, 5f, Color.rgb(21,27,38))
        circle(15, -1, 1.7f, Color.WHITE)
        circle(-7, 12, 11f, Color.rgb(243,96,38))
    }
}
