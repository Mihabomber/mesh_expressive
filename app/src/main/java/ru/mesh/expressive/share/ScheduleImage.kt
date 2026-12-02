package ru.mesh.expressive.share

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextUtils
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import ru.mesh.expressive.R
import ru.mesh.expressive.data.model.HomeworkItem
import ru.mesh.expressive.data.model.LessonScheduleItem
import ru.mesh.expressive.ui.theme.AppFont
import ru.mesh.expressive.ui.theme.UiStyle
import ru.mesh.expressive.ui.theme.loadTypeface
import ru.mesh.expressive.util.Achievement
import ru.mesh.expressive.util.MarkSeries
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** Рисует расписание недели в виде картинки в стиле пользователя (градиент, стекло, шрифт) с достижениями. */
object ScheduleImage {

    private const val W = 1080

    /** Дни недели, которые попадают на картинку: пн–сб текущей недели (в воскресенье — следующей). */
    fun weekDays(today: LocalDate): List<LocalDate> {
        var monday = today.with(java.time.temporal.TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        if (today.dayOfWeek == DayOfWeek.SUNDAY) monday = monday.plusWeeks(1)
        return (0..5).map { monday.plusDays(it.toLong()) }
    }

    /** Завтра; если уроков нет — ближайший день с уроками (до 7 дней вперёд). */
    fun targetDay(week: Map<String, List<LessonScheduleItem>>, today: LocalDate): LocalDate? =
        (1..7).map { today.plusDays(it.toLong()) }.firstOrNull { d -> week[d.toString()].orEmpty().any { !it.isCanceled } }

    /** Домашка по уроку: сначала по дате и предмету, затем из самого урока. */
    fun homeworkFor(lesson: LessonScheduleItem, day: LocalDate?, homework: List<HomeworkItem>): String {
        val date = day?.toString().orEmpty()
        val items = homework.filter {
            !it.isDone && it.subject.trim().equals(lesson.subject.trim(), ignoreCase = true) &&
                (it.dueDate.take(10) == date || it.targetDate.take(10) == date || it.date.take(10) == date)
        }
        val text = items.joinToString("; ") { it.description.trim() }.ifBlank { lesson.homework.orEmpty().trim() }
        return text.replace(Regex("\\s+"), " ")
    }

    fun lessonsByDay(
        week: Map<String, List<LessonScheduleItem>>,
        days: List<LocalDate>
    ): List<Pair<LocalDate, List<LessonScheduleItem>>> =
        days.map { d ->
            d to week[d.toString()].orEmpty()
                .filter { !it.isCanceled }
                .sortedWith(compareBy({ it.startTime }, { it.lessonNumber }))
        }.filter { it.second.isNotEmpty() }

    private fun typeface(context: Context, style: UiStyle): Typeface = when (style.font) {
        AppFont.STANDARD -> Typeface.DEFAULT
        AppFont.UNBOUNDED -> ResourcesCompat.getFont(context, R.font.unbounded) ?: Typeface.DEFAULT
        AppFont.CUSTOM -> loadTypeface(File(style.customFontPath)) ?: Typeface.DEFAULT
    }

    fun render(
        context: Context,
        week: Map<String, List<LessonScheduleItem>>,
        style: UiStyle,
        series: MarkSeries?,
        achievements: List<Achievement>,
        summary: String = "",
        homework: List<HomeworkItem> = emptyList(),
        today: LocalDate = LocalDate.now()
    ): Bitmap {
        val target = targetDay(week, today)
        val days = if (target == null) emptyList() else lessonsByDay(week, listOf(target))
        val tf = typeface(context, style)
        val boldTf = Typeface.create(tf, Typeface.BOLD)
        val k = if (style.font == AppFont.UNBOUNDED) 0.8f else 1f
        val hwPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 27f * k; typeface = tf }
        val hwWidth = W - 48f * 2 - 40f - 120f
        // Домашка под каждым уроком (до двух строк)
        val hwLines: Map<String, List<String>> = days.flatMap { it.second }.associate { l ->
            l.id to homeworkFor(l, target, homework).let { t ->
                if (t.isBlank()) emptyList() else wrap(t, hwPaint, hwWidth).let { ls ->
                    if (ls.size > 2) ls.take(2).mapIndexed { i, x -> if (i == 1) x.dropLast(1) + "…" else x } else ls
                }
            }
        }
        val pad = 48f
        val rowH = 68f
        val dayHead = 78f
        val gap = 26f
        val badgeCols = 4
        val badgeRows = if (achievements.isEmpty()) 0 else (achievements.size + badgeCols - 1) / badgeCols
        var h = 230f
        val extra = if (summary.isNotBlank()) 90f else 0f
        h += extra
        if (days.isEmpty()) h += 160f
        days.forEach { (_, ls) ->
            h += dayHead + rowH * ls.size + 24f + gap
            ls.forEach { h += (hwLines[it.id]?.size ?: 0) * 34f + if (hwLines[it.id].isNullOrEmpty()) 0f else 10f }
        }
        if (series != null) h += 150f + gap
        h += if (badgeRows > 0) 90f + badgeRows * 230f else 0f
        h += 110f

        val bmp = Bitmap.createBitmap(W, h.toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val season = ru.mesh.expressive.util.Seasons.current(today)
        val start = when {
            style.gradientEnabled -> style.gradientStart
            season != null -> season.start
            else -> 0xFF3F2B96.toInt()
        }
        val end = when {
            style.gradientEnabled -> style.gradientEnd
            season != null -> season.end
            else -> 0xFF0E7C86.toInt()
        }
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, W.toFloat(), h, start, end, Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, W.toFloat(), h, bg)
        // мягкие световые пятна — «жидкое» ощущение
        val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(if (style.liquidGlass) 60 else 30, 255, 255, 255) }
        c.drawCircle(W * 0.85f, 120f, 260f, glow)
        c.drawCircle(W * 0.1f, h * 0.55f, 320f, glow)

        fun text(size: Float, bold: Boolean = false, alpha: Int = 255) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(alpha, 255, 255, 255)
            textSize = size * k
            typeface = if (bold) boldTf else tf
        }
        val fillCard = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (style.liquidGlass) Color.argb(70, 255, 255, 255) else Color.argb(90, 0, 0, 0)
        }
        val strokeCard = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.style = Paint.Style.STROKE
            strokeWidth = if (style.liquidGlass) 3f else 0f
            color = Color.argb(if (style.liquidGlass) 150 else 0, 255, 255, 255)
        }
        fun card(l: Float, t: Float, r: Float, b: Float, radius: Float = 44f) {
            val rect = RectF(l, t, r, b)
            c.drawRoundRect(rect, radius, radius, fillCard)
            if (style.liquidGlass) {
                c.drawRoundRect(rect, radius, radius, strokeCard)
                val shine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(l, t, l, t + (b - t) * 0.5f,
                        Color.argb(60, 255, 255, 255), Color.TRANSPARENT, Shader.TileMode.CLAMP)
                }
                c.drawRoundRect(rect, radius, radius, shine)
            }
        }
        fun fit(s: String, p: Paint, width: Float) =
            TextUtils.ellipsize(s, android.text.TextPaint(p), width, TextUtils.TruncateAt.END).toString()

        var y = 0f
        val dayTitle = when (target) {
            null -> "Расписание"
            today.plusDays(1) -> "На завтра"
            else -> "Расписание"
        }
        c.drawText(dayTitle, pad, 120f, text(76f, true))
        season?.let { c.drawText(it.greeting, W - pad, 176f, text(30f, true).apply { textAlign = Paint.Align.RIGHT }) }
        val range = target?.let {
            it.dayOfWeek.getDisplayName(TextStyle.FULL, Locale("ru")).replaceFirstChar { ch -> ch.uppercase() } + ", ${it.dayOfMonth} ${month(it)}"
        } ?: "Ближайших уроков нет"
        c.drawText(range, pad, 176f, text(36f, alpha = 210))
        y = 230f
        if (summary.isNotBlank()) {
            val sp = text(28f, alpha = 230)
            wrap(summary, sp, W - pad * 2).take(2).forEachIndexed { i, line -> c.drawText(line, pad, y + 16f + i * 36f, sp) }
            y += extra
        }

        if (days.isEmpty()) {
            card(pad, y, W - pad, y + 130f)
            c.drawText("Ближайших уроков нет", pad + 40f, y + 80f, text(40f))
            y += 160f
        }
        days.forEach { (date, lessons) ->
            val ch = dayHead + rowH * lessons.size + 24f +
                lessons.sumOf { ((hwLines[it.id]?.size ?: 0) * 34 + if (hwLines[it.id].isNullOrEmpty()) 0 else 10).toInt() }
            card(pad, y, W - pad, y + ch)
            val title = date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale("ru")).replaceFirstChar { it.uppercase() } +
                ", ${date.dayOfMonth} ${month(date)}"
            c.drawText(title, pad + 40f, y + 56f, text(38f, true))
            var ry = y + dayHead
            val subj = text(34f)
            val dim = text(30f, alpha = 200)
            lessons.forEach { l ->
                c.drawText("${l.lessonNumber}", pad + 40f, ry + 40f, text(34f, true, 180))
                c.drawText(l.startTime.take(5), pad + 100f, ry + 40f, dim)
                val room = if (l.room.isNotBlank()) "каб. ${l.room}" else ""
                val roomW = dim.measureText(room)
                c.drawText(room, W - pad - 40f - roomW, ry + 40f, dim)
                c.drawText(fit(l.subject, subj, W - pad * 2 - 40f - 230f - roomW - 24f), pad + 230f, ry + 40f, subj)
                ry += rowH
                val hl = hwLines[l.id].orEmpty()
                if (hl.isNotEmpty()) {
                    val hp = text(27f, alpha = 235)
                    val chip = RectF(pad + 100f, ry - 14f, W - pad - 40f, ry - 14f + hl.size * 34f + 12f)
                    c.drawRoundRect(chip, 18f, 18f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(60, 255, 255, 255) })
                    c.drawText("📝", pad + 112f, ry + 14f, hp)
                    hl.forEachIndexed { i, line -> c.drawText(line, pad + 160f, ry + 14f + i * 34f, hp) }
                    ry += hl.size * 34f + 10f
                }
            }
            y += ch + gap
        }

        if (series != null) {
            card(pad, y, W - pad, y + 150f)
            val half = (W - pad * 2) / 2
            c.drawText("🔥 ${series.currentFives}", pad + 40f, y + 88f, text(58f, true))
            c.drawText("пятёрок подряд (рекорд ${series.bestFives})", pad + 40f, y + 128f, text(26f, alpha = 210))
            c.drawText("🛡️ ${series.daysWithoutLow}", pad + half + 20f, y + 88f, text(58f, true))
            c.drawText("дней без троек подряд", pad + half + 20f, y + 128f, text(26f, alpha = 210))
            y += 150f + gap
        }

        if (badgeRows > 0) {
            c.drawText("Достижения", pad, y + 56f, text(46f, true))
            y += 90f
            val cell = (W - pad * 2) / badgeCols
            achievements.forEachIndexed { i, a ->
                val col = i % badgeCols
                val row = i / badgeCols
                val cx = pad + cell * col + cell / 2
                val top = y + row * 230f
                val r = 66f
                val circle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    if (a.unlocked) shader = android.graphics.RadialGradient(cx, top + 60f, r * 1.4f,
                        Color.rgb(58, 67, 102), Color.rgb(21, 26, 46), Shader.TileMode.CLAMP)
                    else color = Color.argb(60, 255, 255, 255)
                }
                c.drawCircle(cx, top + 80f, r, circle)
                val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.style = Paint.Style.STROKE; strokeWidth = 6f
                    color = if (a.unlocked) AchievementIcons.tint(a.icon) else Color.argb(90, 255, 255, 255)
                }
                c.drawCircle(cx, top + 80f, r, ring)
                AchievementIcons.draw(
                    c, a.icon, cx, top + 80f, r * 0.74f,
                    if (a.unlocked) AchievementIcons.tint(a.icon) else Color.argb(90, 255, 255, 255),
                    if (a.unlocked) Color.argb(220, 255, 255, 255) else Color.argb(70, 255, 255, 255)
                )
                val t = text(24f, a.unlocked, if (a.unlocked) 255 else 150).apply { textAlign = Paint.Align.CENTER }
                wrap(a.title, t, cell - 12f).take(2).forEachIndexed { li, line ->
                    c.drawText(line, cx, top + 190f + li * 28f, t)
                }
            }
            y += badgeRows * 230f
        }

        val foot = text(26f, alpha = 170).apply { textAlign = Paint.Align.CENTER }
        c.drawText("Mesh Expressive", W / 2f, h - 50f, foot)
        return bmp
    }

    private fun month(d: LocalDate) = arrayOf("января", "февраля", "марта", "апреля", "мая", "июня", "июля",
        "августа", "сентября", "октября", "ноября", "декабря")[d.monthValue - 1]

    internal fun wrap(s: String, p: Paint, width: Float): List<String> {
        val lines = mutableListOf<String>()
        var cur = ""
        for (word in s.split(' ')) {
            val trial = if (cur.isEmpty()) word else "$cur $word"
            if (p.measureText(trial) <= width || cur.isEmpty()) cur = trial else { lines += cur; cur = word }
        }
        if (cur.isNotEmpty()) lines += cur
        return lines
    }

    /** Сохраняет картинку и открывает системное окно «Поделиться». */
    fun share(context: Context, bmp: Bitmap) {
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        val file = File(dir, "schedule.png")
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(send, "Поделиться расписанием").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }
}
