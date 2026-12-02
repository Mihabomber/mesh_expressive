package ru.mesh.expressive.share

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Нарисованные значки достижений. Рисуются кодом, одинаково в приложении и на картинке. */
object AchievementIcons {

    /** Основной цвет значка по его виду. */
    fun tint(kind: String): Int = when (kind) {
        "flame" -> 0xFFFF6B2C
        "crown" -> 0xFFFFC107
        "shield" -> 0xFF3D8BFD
        "star" -> 0xFFFFB300
        "sparkle" -> 0xFFB388FF
        "rocket" -> 0xFFEF5350
        "trophy" -> 0xFFFFA000
        "medal" -> 0xFFFF7043
        "target" -> 0xFF26A69A
        "arrow" -> 0xFF43A047
        "book" -> 0xFF5C6BC0
        "calendar" -> 0xFF29B6F6
        "bolt" -> 0xFFFFD600
        "paper" -> 0xFF8D6E63
        "sun" -> 0xFFFFCA28
        "gem" -> 0xFF26C6DA
        else -> 0xFF9E9E9E
    }.toInt()

    private fun poly(vararg p: Float): Path = Path().apply {
        moveTo(p[0], p[1]); var i = 2
        while (i < p.size) { lineTo(p[i], p[i + 1]); i += 2 }
        close()
    }

    private fun shade(color: Int, f: Float): Int {
        val r = (Color.red(color) * f).toInt().coerceIn(0, 255)
        val g = (Color.green(color) * f).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) * f).toInt().coerceIn(0, 255)
        return Color.argb(Color.alpha(color), r, g, b)
    }

    /** Рисует значок с тенью, тёмным контуром и объёмной заливкой. */
    fun draw(c: Canvas, kind: String, cx: Float, cy: Float, r: Float, color: Int, accent: Int = Color.argb(200, 255, 255, 255)) {
        val flat = Color.alpha(color) < 200 // «закрытые» значки рисуем плоскими и без тени
        if (!flat) shape(c, kind, cx + r * 0.05f, cy + r * 0.09f, r, 0, color, accent)
        if (!flat) shape(c, kind, cx, cy, r, 1, color, accent)
        shape(c, kind, cx, cy, r, 2, color, accent)
    }

    /** mode: 0 — тень, 1 — контур, 2 — основная заливка. */
    private fun shape(c: Canvas, kind: String, cx: Float, cy: Float, r: Float, mode: Int, color: Int, accent0: Int) {
        val accent = if (mode == 2) accent0 else Color.TRANSPARENT
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        when (mode) {
            0 -> { fill.color = Color.argb(70, 0, 0, 0); fill.style = Paint.Style.FILL }
            1 -> {
                fill.color = shade(color, 0.55f); fill.style = Paint.Style.STROKE
                fill.strokeWidth = 0.17f; fill.strokeJoin = Paint.Join.ROUND
            }
            else -> {
                fill.style = Paint.Style.FILL
                fill.shader = LinearGradient(
                    0f, -1f, 0.35f, 1f,
                    intArrayOf(shade(color, 1.25f), color, shade(color, 0.78f)),
                    floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP
                )
            }
        }
        val acc = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = accent; style = Paint.Style.FILL }
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = accent; style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND; strokeWidth = 0.14f
        }
        c.save()
        c.translate(cx, cy)
        c.scale(r, r)
        when (kind) {
            "flame" -> {
                c.drawPath(Path().apply {
                    moveTo(0f, -1f); cubicTo(0.2f, -0.6f, 0.8f, -0.3f, 0.8f, 0.3f)
                    cubicTo(0.8f, 0.75f, 0.45f, 1f, 0f, 1f); cubicTo(-0.45f, 1f, -0.8f, 0.75f, -0.8f, 0.3f)
                    cubicTo(-0.8f, -0.1f, -0.5f, -0.4f, -0.3f, -0.6f); cubicTo(-0.25f, -0.3f, -0.1f, -0.2f, 0f, -0.2f)
                    cubicTo(0.1f, -0.5f, 0f, -0.8f, 0f, -1f); close()
                }, fill)
                c.drawPath(Path().apply {
                    moveTo(0f, 0.15f); cubicTo(0.3f, 0.4f, 0.4f, 0.55f, 0.4f, 0.65f)
                    cubicTo(0.4f, 0.9f, 0.2f, 1f, 0f, 1f); cubicTo(-0.2f, 1f, -0.4f, 0.9f, -0.4f, 0.65f)
                    cubicTo(-0.4f, 0.5f, -0.2f, 0.35f, 0f, 0.15f); close()
                }, acc)
            }
            "crown" -> {
                c.drawPath(poly(-0.9f, 0.5f, -0.9f, -0.5f, -0.4f, 0f, 0f, -0.8f, 0.4f, 0f, 0.9f, -0.5f, 0.9f, 0.5f), fill)
                c.drawRect(RectF(-0.9f, 0.6f, 0.9f, 0.85f), fill)
                c.drawCircle(0f, 0.15f, 0.14f, acc)
                c.drawCircle(-0.5f, 0.2f, 0.1f, acc); c.drawCircle(0.5f, 0.2f, 0.1f, acc)
            }
            "shield" -> {
                c.drawPath(Path().apply {
                    moveTo(0f, -1f); lineTo(0.85f, -0.6f); lineTo(0.85f, 0.1f)
                    cubicTo(0.85f, 0.6f, 0.4f, 0.9f, 0f, 1f); cubicTo(-0.4f, 0.9f, -0.85f, 0.6f, -0.85f, 0.1f)
                    lineTo(-0.85f, -0.6f); close()
                }, fill)
                c.drawPath(Path().apply { moveTo(-0.4f, 0f); lineTo(-0.1f, 0.3f); lineTo(0.45f, -0.3f) }, line)
            }
            "star" -> {
                val p = Path()
                for (i in 0 until 10) {
                    val a = -PI / 2 + i * PI / 5
                    val rad = if (i % 2 == 0) 1f else 0.42f
                    val x = (cos(a) * rad).toFloat(); val y = (sin(a) * rad).toFloat()
                    if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
                }
                p.close(); c.drawPath(p, fill)
            }
            "sparkle" -> {
                c.drawPath(Path().apply {
                    moveTo(0f, -1f); quadTo(0.05f, -0.05f, 1f, 0f); quadTo(0.05f, 0.05f, 0f, 1f)
                    quadTo(-0.05f, 0.05f, -1f, 0f); quadTo(-0.05f, -0.05f, 0f, -1f); close()
                }, fill)
                c.drawCircle(0.62f, -0.62f, 0.14f, fill); c.drawCircle(-0.62f, 0.62f, 0.1f, fill)
            }
            "rocket" -> {
                c.drawPath(Path().apply {
                    moveTo(0f, -1f); cubicTo(0.55f, -0.5f, 0.5f, 0.4f, 0.32f, 0.65f)
                    lineTo(-0.32f, 0.65f); cubicTo(-0.5f, 0.4f, -0.55f, -0.5f, 0f, -1f); close()
                }, fill)
                c.drawPath(poly(0.3f, 0.1f, 0.8f, 0.75f, 0.3f, 0.6f), fill)
                c.drawPath(poly(-0.3f, 0.1f, -0.8f, 0.75f, -0.3f, 0.6f), fill)
                c.drawCircle(0f, -0.2f, 0.2f, acc)
                c.drawPath(poly(-0.15f, 0.72f, 0.15f, 0.72f, 0f, 1f), acc)
            }
            "trophy" -> {
                c.drawPath(Path().apply {
                    moveTo(-0.6f, -0.85f); lineTo(0.6f, -0.85f); lineTo(0.5f, 0f)
                    cubicTo(0.4f, 0.4f, -0.4f, 0.4f, -0.5f, 0f); close()
                }, fill)
                c.drawRect(RectF(-0.1f, 0.3f, 0.1f, 0.65f), fill)
                c.drawRoundRect(RectF(-0.5f, 0.65f, 0.5f, 0.9f), 0.1f, 0.1f, fill)
                val handle = Paint(fill).apply { style = Paint.Style.STROKE; strokeWidth = if (mode == 1) 0.3f else 0.14f }
                c.drawArc(RectF(-0.95f, -0.75f, -0.4f, -0.1f), 90f, 180f, false, handle)
                c.drawArc(RectF(0.4f, -0.75f, 0.95f, -0.1f), -90f, 180f, false, handle)
                c.drawPath(poly(-0.25f, -0.6f, -0.1f, -0.6f, -0.1f, -0.1f, -0.25f, -0.3f), acc)
            }
            "medal" -> {
                c.drawPath(poly(-0.55f, -1f, -0.15f, -1f, 0.1f, -0.2f, -0.3f, -0.2f), fill)
                c.drawPath(poly(0.55f, -1f, 0.15f, -1f, -0.1f, -0.2f, 0.3f, -0.2f), fill)
                c.drawCircle(0f, 0.35f, 0.6f, fill)
                val p = Path()
                for (i in 0 until 10) {
                    val a = -PI / 2 + i * PI / 5
                    val rad = if (i % 2 == 0) 0.35f else 0.15f
                    val x = (cos(a) * rad).toFloat(); val y = 0.35f + (sin(a) * rad).toFloat()
                    if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
                }
                p.close(); c.drawPath(p, acc)
            }
            "target" -> {
                c.drawCircle(0f, 0f, 1f, fill); c.drawCircle(0f, 0f, 0.72f, acc)
                c.drawCircle(0f, 0f, 0.46f, fill); c.drawCircle(0f, 0f, 0.2f, acc)
            }
            "arrow" -> {
                c.drawPath(poly(0f, -1f, 0.85f, 0f, 0.32f, 0f, 0.32f, 1f, -0.32f, 1f, -0.32f, 0f, -0.85f, 0f), fill)
            }
            "book" -> {
                c.drawRoundRect(RectF(-0.95f, -0.7f, -0.04f, 0.8f), 0.12f, 0.12f, fill)
                c.drawRoundRect(RectF(0.04f, -0.7f, 0.95f, 0.8f), 0.12f, 0.12f, fill)
                for (y in listOf(-0.3f, 0f, 0.3f)) {
                    c.drawLine(-0.75f, y, -0.25f, y, line); c.drawLine(0.25f, y, 0.75f, y, line)
                }
            }
            "calendar" -> {
                c.drawRoundRect(RectF(-0.9f, -0.7f, 0.9f, 0.95f), 0.18f, 0.18f, fill)
                c.drawRect(RectF(-0.9f, -0.7f, 0.9f, -0.25f), acc)
                line.color = if (mode == 2) color else Color.TRANSPARENT
                c.drawLine(-0.4f, -0.95f, -0.4f, -0.5f, line)
                c.drawLine(0.4f, -0.95f, 0.4f, -0.5f, line)
                line.color = accent
                for (row in 0..1) for (col in 0..2) c.drawCircle(-0.45f + col * 0.45f, 0.1f + row * 0.4f, 0.11f, acc)
            }
            "bolt" -> c.drawPath(poly(0.2f, -1f, -0.6f, 0.15f, -0.05f, 0.15f, -0.25f, 1f, 0.6f, -0.2f, 0.05f, -0.2f), fill)
            "paper" -> {
                c.drawRoundRect(RectF(-0.65f, -0.95f, 0.65f, 0.95f), 0.12f, 0.12f, fill)
                for (y in listOf(-0.55f, -0.2f, 0.15f)) c.drawLine(-0.4f, y, 0.4f, y, line)
                c.drawPath(Path().apply { moveTo(-0.3f, 0.6f); lineTo(-0.1f, 0.78f); lineTo(0.3f, 0.4f) }, line)
            }
            "sun" -> {
                c.drawCircle(0f, 0f, 0.5f, fill)
                val ray = Paint(fill).apply { style = Paint.Style.STROKE; strokeWidth = if (mode == 1) 0.34f else 0.16f; strokeCap = Paint.Cap.ROUND }
                for (i in 0 until 8) {
                    val a = i * PI / 4
                    c.drawLine((cos(a) * 0.72f).toFloat(), (sin(a) * 0.72f).toFloat(), (cos(a) * 1f).toFloat(), (sin(a) * 1f).toFloat(), ray)
                }
            }
            "gem" -> {
                c.drawPath(poly(-0.9f, -0.3f, -0.5f, -0.9f, 0.5f, -0.9f, 0.9f, -0.3f, 0f, 1f), fill)
                c.drawLine(-0.9f, -0.3f, 0.9f, -0.3f, line)
                c.drawLine(-0.5f, -0.9f, -0.25f, -0.3f, line); c.drawLine(0.5f, -0.9f, 0.25f, -0.3f, line)
                c.drawLine(-0.25f, -0.3f, 0f, 1f, line); c.drawLine(0.25f, -0.3f, 0f, 1f, line)
            }
            else -> c.drawCircle(0f, 0f, 0.8f, fill)
        }
        c.restore()
    }
}
