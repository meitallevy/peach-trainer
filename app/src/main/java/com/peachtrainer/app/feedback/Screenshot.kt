package com.peachtrainer.app.feedback

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.Window
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

private const val MAX_WIDTH = 1080

/** A point of a drawn line, as shares of the picture's width and height. */
data class Mark(val x: Float, val y: Float)

typealias Line = List<Mark>

const val PEN_COLOR = 0xFFE53935

/** Thickness of the pen as a share of the picture's width. */
const val PEN_WIDTH = 0.012f

/** What the app shows now, with the window that is open over it, if any. Null if Android won't give a picture. */
suspend fun takeScreenshot(main: Window, over: Window?): Bitmap? {
    val picture = copy(main) ?: return null
    if (over != null) {
        val top = copy(over) ?: return null
        val canvas = Canvas(picture)
        val dim = over.attributes.dimAmount
        if (dim > 0) canvas.drawColor(Color.argb((dim * 255).toInt(), 0, 0, 0))
        val (x, y) = over.place()
        val (mainX, mainY) = main.place()
        canvas.drawBitmap(top, (x - mainX).toFloat(), (y - mainY).toFloat(), null)
    }
    if (picture.width <= MAX_WIDTH) return picture
    return picture.scale(MAX_WIDTH, picture.height * MAX_WIDTH / picture.width)
}

private fun Window.place() = IntArray(2).also { decorView.getLocationOnScreen(it) }

private suspend fun copy(window: Window): Bitmap? {
    val view = window.decorView
    if (view.width == 0 || view.height == 0) return null
    val bitmap = createBitmap(view.width, view.height)
    val result = withTimeoutOrNull(3_000) {
        suspendCancellableCoroutine { waiting ->
            try {
                PixelCopy.request(window, bitmap, { waiting.resume(it) }, Handler(Looper.getMainLooper()))
            } catch (e: IllegalArgumentException) {
                // The window has nothing on screen yet.
                waiting.resume(PixelCopy.ERROR_SOURCE_NO_DATA)
            }
        }
    }
    return bitmap.takeIf { result == PixelCopy.SUCCESS }
}

/** The screenshot with the drawn lines on it, ready to send. */
fun Bitmap.withLines(lines: List<Line>): ByteArray {
    val drawn = copy(Bitmap.Config.ARGB_8888, true)
    val canvas = Canvas(drawn)
    val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = PEN_COLOR.toInt()
        strokeWidth = width * PEN_WIDTH
        strokeCap = Paint.Cap.ROUND
    }
    for (line in lines) {
        // A line of one point is a dot.
        for ((from, to) in line.zipWithNext().ifEmpty { listOf(line.first() to line.first()) }) {
            canvas.drawLine(from.x * width, from.y * height, to.x * width, to.y * height, pen)
        }
    }
    return ByteArrayOutputStream().also { drawn.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
}
