package com.aj.apps.library

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import kotlin.math.abs

internal fun libraryPageTurnTarget(page: Int, count: Int, distance: Float, threshold: Float): Int =
    (page + if (abs(distance) < threshold) 0 else if (distance < 0) 1 else -1).coerceIn(0, (count - 1).coerceAtLeast(0))

// The incoming sheet is shaded at the moving page edge, like a paper page being replaced.
internal fun drawLibraryPageShadow(canvas: Canvas, width: Float, height: Float, displacement: Float) {
    if (width <= 0 || abs(displacement) < 1f || abs(displacement) >= width) return
    val edge = if (displacement < 0) width + displacement else displacement
    val end = (edge + if (displacement < 0) width * .35f else -width * .35f).coerceIn(0f, width)
    if (end == edge) return
    val paint = Paint().apply { shader = LinearGradient(edge, 0f, end, 0f, Color.argb(85, 0, 0, 0), Color.TRANSPARENT, Shader.TileMode.CLAMP) }
    canvas.drawRect(minOf(edge, end), 0f, maxOf(edge, end), height, paint)
}
