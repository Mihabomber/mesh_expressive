package ru.mesh.expressive.share

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Нарисованные значки достижений: у каждого свой сюжет, цвета, блики и детали.
 * Рисуются кодом, одинаково в приложении и на картинке. Закрытые — серый силуэт.
 */
object AchievementIcons {

    /** Основной цвет значка (для фона плашки и кольца). */
    fun tint(kind: String): Int = when (kind) {
        "flame" -> 0xFFFF6B2C; "crown" -> 0xFFFFC107; "shield" -> 0xFF3D8BFD; "star" -> 0xFFFFB300
        "sparkle" -> 0xFFB388FF; "rocket" -> 0xFFEF5350; "trophy" -> 0xFFFFA000; "medal" -> 0xFFFF7043
        "target" -> 0xFF26A69A; "arrow" -> 0xFF43A047; "book" -> 0xFF5C6BC0; "calendar" -> 0xFF29B6F6
        "bolt" -> 0xFFFFD600; "paper" -> 0xFF8D6E63; "sun" -> 0xFFFFCA28; "gem" -> 0xFF26C6DA
        else -> 0xFF9E9E9E
    }.toInt()

    fun shade(color: Int, f: Float): Int {
        fun ch(v: Int) = if (f <= 1f) (v * f).toInt() else (v + (255 - v) * (f - 1f)).toInt()
        return Color.argb(Color.alpha(color), ch(Color.red(color)).coerceIn(0, 255), ch(Color.green(color)).coerceIn(0, 255), ch(Color.blue(color)).coerceIn(0, 255))
    }

    private class Pen(val c: Canvas, val locked: Boolean) {
        fun pal(col: Int): Int {
            if (!locked) return col
            val l = (Color.red(col) * 0.3f + Color.green(col) * 0.59f + Color.blue(col) * 0.11f).toInt()
            return Color.argb(120, l, l, l)
        }
        fun paint(col: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal(col) }

        /** Объёмная заливка с контуром. */
        fun solid(p: Path, base: Int, outline: Boolean = true) {
            val b = pal(base)
            val g = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(-0.6f, -1f, 0.6f, 1f, intArrayOf(shade(b, 1.35f), b, shade(b, 0.72f)),
                    floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
            }
            c.drawPath(p, g)
            if (outline) c.drawPath(p, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = 0.06f; strokeJoin = Paint.Join.ROUND; color = shade(b, 0.55f)
            })
        }
        fun circle(x: Float, y: Float, r: Float, base: Int) {
            val b = pal(base)
            c.drawCircle(x, y, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(x - r * 0.3f, y - r * 0.3f, r * 1.3f, shade(b, 1.5f), shade(b, 0.8f), Shader.TileMode.CLAMP)
            })
            c.drawCircle(x, y, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = 0.045f; color = shade(b, 0.55f)
            })
        }
        fun gloss(x: Float, y: Float, rx: Float, ry: Float) {
            if (locked) return
            c.drawOval(RectF(x - rx, y - ry, x + rx, y + ry), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(110, 255, 255, 255) })
        }
        fun line(x1: Float, y1: Float, x2: Float, y2: Float, col: Int, w: Float) {
            c.drawLine(x1, y1, x2, y2, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = pal(col); style = Paint.Style.STROKE; strokeWidth = w; strokeCap = Paint.Cap.ROUND
            })
        }
        fun flat(p: Path, col: Int) = c.drawPath(p, paint(col))
    }

    private fun poly(vararg p: Float): Path = Path().apply {
        moveTo(p[0], p[1]); var i = 2
        while (i < p.size) { lineTo(p[i], p[i + 1]); i += 2 }
        close()
    }

    private fun starPath(cx: Float, cy: Float, ro: Float, ri: Float): Path = Path().apply {
        for (i in 0 until 10) {
            val a = -PI / 2 + i * PI / 5
            val rad = if (i % 2 == 0) ro else ri
            val x = cx + (cos(a) * rad).toFloat(); val y = cy + (sin(a) * rad).toFloat()
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }

    /** Рисует значок с центром (cx, cy) и «радиусом» r. color < 200 по альфе — закрытый (серый). */
    fun draw(c: Canvas, kind: String, cx: Float, cy: Float, r: Float, color: Int = tint(kind), accent: Int = Color.WHITE) {
        val locked = Color.alpha(color) < 200
        c.save()
        c.translate(cx, cy)
        c.scale(r, r)
        // мягкая тень под значком
        if (!locked) c.drawOval(RectF(-0.7f, 0.86f, 0.7f, 1.06f), Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = Color.argb(60, 0, 0, 0) })
        val p = Pen(c, locked)
        when (kind) {
            "flame" -> {
                p.solid(Path().apply {
                    moveTo(0f, -1f); cubicTo(0.2f, -0.6f, 0.85f, -0.3f, 0.82f, 0.3f)
                    cubicTo(0.8f, 0.78f, 0.45f, 1f, 0f, 1f); cubicTo(-0.45f, 1f, -0.82f, 0.78f, -0.82f, 0.3f)
                    cubicTo(-0.82f, -0.1f, -0.5f, -0.4f, -0.3f, -0.62f); cubicTo(-0.25f, -0.3f, -0.1f, -0.2f, 0f, -0.2f)
                    cubicTo(0.12f, -0.5f, 0f, -0.8f, 0f, -1f); close()
                }, 0xFFFF5A1F.toInt())
                p.solid(Path().apply {
                    moveTo(0f, 0.05f); cubicTo(0.4f, 0.35f, 0.52f, 0.55f, 0.5f, 0.68f)
                    cubicTo(0.48f, 0.92f, 0.25f, 1f, 0f, 1f); cubicTo(-0.25f, 1f, -0.5f, 0.92f, -0.5f, 0.68f)
                    cubicTo(-0.5f, 0.5f, -0.25f, 0.3f, 0f, 0.05f); close()
                }, 0xFFFFB300.toInt(), false)
                p.circle(0f, 0.72f, 0.2f, 0xFFFFF3C4.toInt())
                p.circle(-0.62f, -0.5f, 0.07f, 0xFFFFB300.toInt()); p.circle(0.55f, -0.62f, 0.05f, 0xFFFFD54F.toInt())
            }
            "crown" -> {
                p.solid(poly(-0.92f, 0.55f, -0.92f, -0.5f, -0.42f, 0.02f, 0f, -0.82f, 0.42f, 0.02f, 0.92f, -0.5f, 0.92f, 0.55f), 0xFFFFC107.toInt())
                p.solid(Path().apply { addRoundRect(RectF(-0.95f, 0.5f, 0.95f, 0.88f), 0.1f, 0.1f, Path.Direction.CW) }, 0xFFE59E00.toInt())
                p.circle(-0.92f, -0.55f, 0.11f, 0xFFFFF3C4.toInt()); p.circle(0f, -0.86f, 0.12f, 0xFFFFF3C4.toInt()); p.circle(0.92f, -0.55f, 0.11f, 0xFFFFF3C4.toInt())
                p.circle(-0.5f, 0.69f, 0.1f, 0xFF4FC3F7.toInt()); p.circle(0f, 0.69f, 0.13f, 0xFFE53935.toInt()); p.circle(0.5f, 0.69f, 0.1f, 0xFF66BB6A.toInt())
                p.gloss(-0.35f, -0.1f, 0.12f, 0.3f)
            }
            "shield" -> {
                val outline = Path().apply {
                    moveTo(0f, -1f); lineTo(0.88f, -0.62f); lineTo(0.88f, 0.1f)
                    cubicTo(0.88f, 0.62f, 0.42f, 0.92f, 0f, 1f); cubicTo(-0.42f, 0.92f, -0.88f, 0.62f, -0.88f, 0.1f)
                    lineTo(-0.88f, -0.62f); close()
                }
                p.solid(outline, 0xFF1E5FD6.toInt())
                p.flat(Path().apply {
                    moveTo(0f, -0.84f); lineTo(0.72f, -0.52f); lineTo(0.72f, 0.1f)
                    cubicTo(0.72f, 0.5f, 0.36f, 0.76f, 0f, 0.84f); close()
                }, 0xFF3D8BFD.toInt())
                p.flat(Path().apply {
                    moveTo(0f, -0.84f); lineTo(-0.72f, -0.52f); lineTo(-0.72f, 0.1f)
                    cubicTo(-0.72f, 0.5f, -0.36f, 0.76f, 0f, 0.84f); close()
                }, 0xFF6FB1FF.toInt())
                p.solid(starPath(0f, 0.02f, 0.38f, 0.16f), 0xFFFFE082.toInt())
            }
            "star" -> {
                p.solid(starPath(0f, 0.04f, 1f, 0.45f), 0xFFFFB300.toInt())
                for (i in 0 until 5) {
                    val a = -PI / 2 + i * 2 * PI / 5
                    val a2 = a + PI / 5
                    p.flat(poly(0f, 0.04f, (cos(a) * 1f).toFloat(), 0.04f + (sin(a) * 1f).toFloat(),
                        (cos(a2) * 0.45f).toFloat(), 0.04f + (sin(a2) * 0.45f).toFloat()), 0x66FFF59D.toInt())
                }
                p.circle(0f, 0.04f, 0.16f, 0xFFFFF3C4.toInt())
            }
            "sparkle" -> {
                if (!locked) c.drawCircle(0f, 0f, 0.95f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(0f, 0f, 0.95f, Color.argb(90, 179, 136, 255), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                })
                p.solid(Path().apply {
                    moveTo(0f, -0.95f); quadTo(0.06f, -0.06f, 0.95f, 0f); quadTo(0.06f, 0.06f, 0f, 0.95f)
                    quadTo(-0.06f, 0.06f, -0.95f, 0f); quadTo(-0.06f, -0.06f, 0f, -0.95f); close()
                }, 0xFFB388FF.toInt())
                p.solid(Path().apply {
                    moveTo(0.62f, -0.82f); quadTo(0.64f, -0.64f, 0.82f, -0.62f); quadTo(0.64f, -0.6f, 0.62f, -0.42f)
                    quadTo(0.6f, -0.6f, 0.42f, -0.62f); quadTo(0.6f, -0.64f, 0.62f, -0.82f); close()
                }, 0xFFE1BEE7.toInt())
                p.solid(Path().apply {
                    moveTo(-0.62f, 0.5f); quadTo(-0.6f, 0.66f, -0.44f, 0.68f); quadTo(-0.6f, 0.7f, -0.62f, 0.86f)
                    quadTo(-0.64f, 0.7f, -0.8f, 0.68f); quadTo(-0.64f, 0.66f, -0.62f, 0.5f); close()
                }, 0xFFE1BEE7.toInt())
                p.circle(0f, 0f, 0.14f, 0xFFFFFFFF.toInt())
            }
            "rocket" -> {
                p.solid(poly(0.32f, 0.1f, 0.88f, 0.82f, 0.28f, 0.66f), 0xFF1E88E5.toInt())
                p.solid(poly(-0.32f, 0.1f, -0.88f, 0.82f, -0.28f, 0.66f), 0xFF1E88E5.toInt())
                p.flat(Path().apply {
                    moveTo(-0.2f, 0.7f); quadTo(0f, 1.25f, 0.2f, 0.7f); close()
                }, 0xFFFFB300.toInt())
                p.flat(Path().apply {
                    moveTo(-0.1f, 0.7f); quadTo(0f, 1.02f, 0.1f, 0.7f); close()
                }, 0xFFFFF59D.toInt())
                p.solid(Path().apply {
                    moveTo(0f, -1f); cubicTo(0.58f, -0.5f, 0.52f, 0.4f, 0.34f, 0.72f)
                    lineTo(-0.34f, 0.72f); cubicTo(-0.52f, 0.4f, -0.58f, -0.5f, 0f, -1f); close()
                }, 0xFFF5F5F5.toInt())
                p.flat(Path().apply { moveTo(0f, -1f); cubicTo(0.3f, -0.8f, 0.42f, -0.55f, 0.46f, -0.4f); lineTo(-0.46f, -0.4f); cubicTo(-0.42f, -0.55f, -0.3f, -0.8f, 0f, -1f); close() }, 0xFFEF5350.toInt())
                p.circle(0f, -0.08f, 0.22f, 0xFF4FC3F7.toInt())
                p.line(-0.4f, 0.35f, 0.4f, 0.35f, 0xFFEF5350.toInt(), 0.1f)
                p.gloss(-0.22f, -0.1f, 0.06f, 0.28f)
            }
            "trophy" -> {
                val handle = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = p.pal(0xFFE59E00.toInt()); style = Paint.Style.STROKE; strokeWidth = 0.14f }
                c.drawArc(RectF(-1f, -0.78f, -0.38f, -0.08f), 90f, 180f, false, handle)
                c.drawArc(RectF(0.38f, -0.78f, 1f, -0.08f), -90f, 180f, false, handle)
                p.solid(Path().apply {
                    moveTo(-0.62f, -0.9f); lineTo(0.62f, -0.9f); lineTo(0.5f, 0f)
                    cubicTo(0.42f, 0.42f, -0.42f, 0.42f, -0.5f, 0f); close()
                }, 0xFFFFC107.toInt())
                p.solid(poly(-0.12f, 0.35f, 0.12f, 0.35f, 0.2f, 0.65f, -0.2f, 0.65f), 0xFFE59E00.toInt())
                p.solid(Path().apply { addRoundRect(RectF(-0.55f, 0.65f, 0.55f, 0.95f), 0.08f, 0.08f, Path.Direction.CW) }, 0xFF6D4C41.toInt())
                p.line(-0.3f, 0.8f, 0.3f, 0.8f, 0xFFFFD54F.toInt(), 0.07f)
                p.solid(starPath(0f, -0.4f, 0.26f, 0.11f), 0xFFFFF3C4.toInt())
                p.gloss(-0.35f, -0.45f, 0.08f, 0.28f)
            }
            "medal" -> {
                p.solid(poly(-0.7f, -1f, -0.28f, -1f, 0.12f, -0.15f, -0.3f, -0.15f), 0xFFE53935.toInt())
                p.solid(poly(0.7f, -1f, 0.28f, -1f, -0.12f, -0.15f, 0.3f, -0.15f), 0xFF1E88E5.toInt())
                p.circle(0f, 0.38f, 0.62f, 0xFFFFB300.toInt())
                p.circle(0f, 0.38f, 0.45f, 0xFFFFD54F.toInt())
                p.solid(starPath(0f, 0.4f, 0.3f, 0.13f), 0xFFFF7043.toInt())
                p.gloss(-0.28f, 0.15f, 0.07f, 0.16f)
            }
            "target" -> {
                p.circle(0f, 0f, 0.95f, 0xFFF5F5F5.toInt())
                p.circle(0f, 0f, 0.74f, 0xFFE53935.toInt())
                p.circle(0f, 0f, 0.54f, 0xFFF5F5F5.toInt())
                p.circle(0f, 0f, 0.34f, 0xFFE53935.toInt())
                p.circle(0f, 0f, 0.14f, 0xFFFFD54F.toInt())
                p.line(0.05f, -0.05f, 0.9f, -0.92f, 0xFF6D4C41.toInt(), 0.1f)
                p.flat(poly(0.62f, -0.98f, 0.98f, -0.98f, 0.98f, -0.62f, 0.86f, -0.74f, 0.74f, -0.86f), 0xFF26A69A.toInt())
            }
            "arrow" -> {
                p.solid(poly(0f, -1f, 0.88f, 0.05f, 0.34f, 0.05f, 0.34f, 0.95f, -0.34f, 0.95f, -0.34f, 0.05f, -0.88f, 0.05f), 0xFF43A047.toInt())
                p.line(0f, -0.5f, 0.45f, -0.02f, 0xFFC8E6C9.toInt(), 0.1f)
                p.line(0f, -0.5f, -0.45f, -0.02f, 0xFFC8E6C9.toInt(), 0.1f)
                p.line(-0.14f, 0.3f, 0.14f, 0.3f, 0xFFC8E6C9.toInt(), 0.09f)
                p.line(-0.14f, 0.6f, 0.14f, 0.6f, 0xFFC8E6C9.toInt(), 0.09f)
                p.gloss(-0.5f, -0.05f, 0.05f, 0.1f)
            }
            "book" -> {
                p.solid(Path().apply { addRoundRect(RectF(-1f, -0.65f, 1f, 0.85f), 0.14f, 0.14f, Path.Direction.CW) }, 0xFF3949AB.toInt())
                p.solid(Path().apply { addRoundRect(RectF(-0.9f, -0.78f, -0.03f, 0.74f), 0.1f, 0.1f, Path.Direction.CW) }, 0xFFFFFFFF.toInt())
                p.solid(Path().apply { addRoundRect(RectF(0.03f, -0.78f, 0.9f, 0.74f), 0.1f, 0.1f, Path.Direction.CW) }, 0xFFF1F3FF.toInt())
                for (y in listOf(-0.45f, -0.2f, 0.05f, 0.3f)) {
                    p.line(-0.72f, y, -0.22f, y, 0xFF9FA8DA.toInt(), 0.07f); p.line(0.22f, y, 0.72f, y, 0xFF9FA8DA.toInt(), 0.07f)
                }
                p.solid(poly(0.5f, -0.78f, 0.7f, -0.78f, 0.7f, -0.2f, 0.6f, -0.32f, 0.5f, -0.2f), 0xFFE53935.toInt())
            }
            "calendar" -> {
                p.solid(Path().apply { addRoundRect(RectF(-0.92f, -0.7f, 0.92f, 0.95f), 0.2f, 0.2f, Path.Direction.CW) }, 0xFFFFFFFF.toInt())
                p.solid(Path().apply {
                    addRoundRect(RectF(-0.92f, -0.7f, 0.92f, -0.2f), 0.2f, 0.2f, Path.Direction.CW)
                }, 0xFFE53935.toInt())
                p.line(-0.45f, -0.95f, -0.45f, -0.5f, 0xFF455A64.toInt(), 0.13f); p.line(0.45f, -0.95f, 0.45f, -0.5f, 0xFF455A64.toInt(), 0.13f)
                for (row in 0..1) for (col in 0..2) {
                    val x = -0.5f + col * 0.5f; val y = 0.08f + row * 0.4f
                    if (row == 1 && col == 2) p.circle(x, y, 0.15f, 0xFF43A047.toInt()) else p.circle(x, y, 0.11f, 0xFFB0BEC5.toInt())
                }
                p.line(0.4f, 0.48f, 0.48f, 0.56f, 0xFFFFFFFF.toInt(), 0.06f); p.line(0.48f, 0.56f, 0.62f, 0.4f, 0xFFFFFFFF.toInt(), 0.06f)
            }
            "bolt" -> {
                if (!locked) c.drawCircle(0f, 0f, 0.95f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(0f, 0f, 0.95f, Color.argb(110, 255, 214, 0), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                })
                p.solid(poly(0.24f, -1f, -0.66f, 0.15f, -0.06f, 0.15f, -0.28f, 1f, 0.66f, -0.22f, 0.06f, -0.22f), 0xFFFFD600.toInt())
                p.flat(poly(0.2f, -0.72f, -0.36f, 0.05f, 0.06f, 0.05f), 0x88FFFFFF.toInt().toInt())
            }
            "paper" -> {
                p.solid(Path().apply {
                    moveTo(-0.68f, -0.95f); lineTo(0.35f, -0.95f); lineTo(0.68f, -0.62f); lineTo(0.68f, 0.95f); lineTo(-0.68f, 0.95f); close()
                }, 0xFFFFFFFF.toInt())
                p.flat(poly(0.35f, -0.95f, 0.35f, -0.62f, 0.68f, -0.62f), 0xFFBCAAA4.toInt())
                for (y in listOf(-0.4f, -0.15f, 0.1f)) p.line(-0.45f, y, 0.4f, y, 0xFF90A4AE.toInt(), 0.07f)
                p.circle(0.2f, 0.58f, 0.3f, 0xFFE53935.toInt())
                p.line(0.07f, 0.58f, 0.17f, 0.68f, 0xFFFFFFFF.toInt(), 0.07f); p.line(0.17f, 0.68f, 0.34f, 0.46f, 0xFFFFFFFF.toInt(), 0.07f)
            }
            "sun" -> {
                for (i in 0 until 12) {
                    val a = i * PI / 6
                    val long = i % 2 == 0
                    p.line((cos(a) * 0.68f).toFloat(), (sin(a) * 0.68f).toFloat(),
                        (cos(a) * (if (long) 1f else 0.86f)).toFloat(), (sin(a) * (if (long) 1f else 0.86f)).toFloat(),
                        0xFFFFA000.toInt(), if (long) 0.15f else 0.11f)
                }
                p.circle(0f, 0f, 0.56f, 0xFFFFCA28.toInt())
                p.circle(0f, 0f, 0.38f, 0xFFFFE082.toInt())
                p.gloss(-0.2f, -0.22f, 0.12f, 0.07f)
            }
            "gem" -> {
                p.solid(poly(-0.92f, -0.28f, -0.52f, -0.9f, 0.52f, -0.9f, 0.92f, -0.28f, 0f, 1f), 0xFF26C6DA.toInt())
                p.flat(poly(-0.92f, -0.28f, -0.52f, -0.9f, -0.28f, -0.28f), 0xFF80DEEA.toInt())
                p.flat(poly(-0.52f, -0.9f, 0f, -0.9f, -0.28f, -0.28f), 0xFFB2EBF2.toInt())
                p.flat(poly(0f, -0.9f, 0.52f, -0.9f, 0.28f, -0.28f), 0xFF4DD0E1.toInt())
                p.flat(poly(0.52f, -0.9f, 0.92f, -0.28f, 0.28f, -0.28f), 0xFF00ACC1.toInt())
                p.flat(poly(-0.92f, -0.28f, -0.28f, -0.28f, 0f, 1f), 0xFF00BCD4.toInt())
                p.flat(poly(0.92f, -0.28f, 0.28f, -0.28f, 0f, 1f), 0xFF0097A7.toInt())
                p.flat(poly(-0.28f, -0.28f, 0.28f, -0.28f, 0f, 1f), 0xFF26C6DA.toInt())
                p.line(-0.2f, -0.78f, -0.1f, -0.5f, 0xFFFFFFFF.toInt(), 0.06f)
            }
            else -> p.circle(0f, 0f, 0.8f, color)
        }
        c.restore()
    }
}
