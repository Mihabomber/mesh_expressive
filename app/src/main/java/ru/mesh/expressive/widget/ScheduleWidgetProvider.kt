package ru.mesh.expressive.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import ru.mesh.expressive.MainActivity
import ru.mesh.expressive.R
import ru.mesh.expressive.data.local.SessionManager
import ru.mesh.expressive.data.model.LessonScheduleItem
import ru.mesh.expressive.data.model.MarkItem
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Виджет: текущий и следующий урок, три свежие оценки. Данные берутся из сохранённых в приложении. */
class ScheduleWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        update(context, manager, ids)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_TICK) refresh(context)
    }

    companion object {
        private const val ACTION_TICK = "ru.mesh.expressive.widget.TICK"

        fun refresh(context: Context) {
            val app = context.applicationContext
            val manager = AppWidgetManager.getInstance(app)
            val ids = manager.getAppWidgetIds(ComponentName(app, ScheduleWidgetProvider::class.java))
            if (ids.isNotEmpty()) update(app, manager, ids)
        }

        private fun time(text: String): LocalTime? = runCatching { LocalTime.parse(text.take(5)) }.getOrNull()

        private fun describe(lesson: LessonScheduleItem): String {
            val room = if (lesson.room.isNotBlank()) ", каб. ${lesson.room}" else ""
            return "${lesson.subject} · ${lesson.startTime.take(5)}–${lesson.endTime.take(5)}$room"
        }

        /** Текущий, следующий урок и момент, когда виджет надо обновить. */
        internal fun pickLessons(
            week: Map<String, List<LessonScheduleItem>>,
            now: LocalDateTime
        ): Triple<LessonScheduleItem?, LessonScheduleItem?, LocalDateTime?> {
            fun day(date: LocalDate) = week[date.toString()].orEmpty()
                .filter { !it.isCanceled && time(it.startTime) != null && time(it.endTime) != null }
                .sortedBy { time(it.startTime) }
            val today = day(now.toLocalDate())
            val nowTime = now.toLocalTime()
            val current = today.firstOrNull { time(it.startTime)!! <= nowTime && nowTime < time(it.endTime)!! }
            var next = today.firstOrNull { time(it.startTime)!! > nowTime }
            var nextDate = now.toLocalDate()
            if (next == null) {
                for (offset in 1..7) {
                    val candidate = day(now.toLocalDate().plusDays(offset.toLong())).firstOrNull()
                    if (candidate != null) {
                        next = candidate
                        nextDate = now.toLocalDate().plusDays(offset.toLong())
                        break
                    }
                }
            }
            val refreshAt = when {
                current != null -> now.toLocalDate().atTime(time(current.endTime))
                next != null -> nextDate.atTime(time(next.startTime))
                else -> null
            }
            return Triple(current, next, refreshAt)
        }

        internal fun latestMarks(subjects: List<ru.mesh.expressive.data.model.SubjectSummary>): List<Pair<String, MarkItem>> =
            subjects.flatMap { s -> s.marks.map { s.subject to it } }
                .filter { !it.second.id.startsWith("att_") }
                .sortedWith(
                    compareByDescending<Pair<String, MarkItem>> { it.second.createdAt ?: it.second.date }
                        .thenByDescending { it.second.id.toLongOrNull() ?: 0L }
                )
                .take(3)

        /** Сколько процентов текущего урока прошло. */
        internal fun lessonProgress(lesson: LessonScheduleItem, now: LocalTime): Int {
            val from = time(lesson.startTime) ?: return 0
            val to = time(lesson.endTime) ?: return 0
            val total = java.time.Duration.between(from, to).seconds.coerceAtLeast(1)
            val passed = java.time.Duration.between(from, now).seconds.coerceIn(0, total)
            return (passed * 100 / total).toInt()
        }

        /** «осталось 23 мин» / «через 12 мин» */
        internal fun minutesBetween(from: LocalDateTime, to: LocalDateTime): Long =
            java.time.Duration.between(from, to).toMinutes().coerceAtLeast(0)

        private fun chipBackground(raw: String): Int = when (raw.trimEnd('+', '-').toIntOrNull()) {
            5 -> R.drawable.widget_chip_5
            4 -> R.drawable.widget_chip_4
            3 -> R.drawable.widget_chip_3
            2, 1 -> R.drawable.widget_chip_2
            else -> R.drawable.widget_chip_0
        }

        private fun shortSubject(name: String) = name.trim().take(14)

        /** Градиент пользователя (если включён) вместо стандартного фона. */
        private fun gradientBitmap(style: ru.mesh.expressive.ui.theme.UiStyle): android.graphics.Bitmap {
            val w = 640
            val h = 480
            val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
            val c = android.graphics.Canvas(bmp)
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                shader = android.graphics.LinearGradient(
                    0f, 0f, w.toFloat(), h.toFloat(), style.gradientStart, style.gradientEnd,
                    android.graphics.Shader.TileMode.CLAMP
                )
            }
            c.drawRoundRect(android.graphics.RectF(0f, 0f, w.toFloat(), h.toFloat()), 56f, 56f, paint)
            if (style.liquidGlass) {
                val glass = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    color = android.graphics.Color.argb(40, 255, 255, 255)
                }
                c.drawCircle(w * 0.85f, 40f, 170f, glass)
            }
            return bmp
        }

        private fun update(context: Context, manager: AppWidgetManager, ids: IntArray) {
            val session = SessionManager(context)
            val loggedIn = session.isLoggedIn
            val week = session.cachedWeekSchedule.orEmpty()
            val subjects = session.cachedSubjectSummaries.orEmpty()
            val homework = session.cachedHomeworkList.orEmpty()
            val style = session.uiStyle
            val now = LocalDateTime.now()
            val (current, next, refreshAt) = pickLessons(week, now)
            val marks = latestMarks(subjects)
            val updated = ru.mesh.expressive.util.DateUtils.updatedLabel(session.lastSyncMillis)
            val pending = homework.count { !it.isDone }

            val open = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val chipIds = listOf(
                Triple(R.id.widget_chip1, R.id.widget_chip1_value, R.id.widget_chip1_subject),
                Triple(R.id.widget_chip2, R.id.widget_chip2_value, R.id.widget_chip2_subject),
                Triple(R.id.widget_chip3, R.id.widget_chip3_value, R.id.widget_chip3_subject)
            )
            ids.forEach { id ->
                val views = RemoteViews(context.packageName, R.layout.widget_schedule)
                if (style.gradientEnabled) {
                    views.setInt(R.id.widget_root, "setBackgroundColor", android.graphics.Color.TRANSPARENT)
                    views.setImageViewBitmap(R.id.widget_bg_img, gradientBitmap(style))
                    views.setViewVisibility(R.id.widget_bg_img, android.view.View.VISIBLE)
                } else {
                    views.setViewVisibility(R.id.widget_bg_img, android.view.View.GONE)
                }
                views.setTextViewText(R.id.widget_now_label, if (current != null) "СЕЙЧАС" else "УРОК")
                views.setTextViewText(
                    R.id.widget_now,
                    when {
                        !loggedIn -> "Войдите в приложение"
                        current != null -> "${current.subject}${if (current.room.isNotBlank()) " · каб. ${current.room}" else ""}"
                        else -> "Урока сейчас нет"
                    }
                )
                if (current != null) {
                    val end = now.toLocalDate().atTime(time(current.endTime))
                    views.setTextViewText(R.id.widget_left, "ещё ${minutesBetween(now, end)} мин")
                    views.setProgressBar(R.id.widget_progress, 100, lessonProgress(current, now.toLocalTime()), false)
                    views.setViewVisibility(R.id.widget_progress, android.view.View.VISIBLE)
                } else {
                    views.setTextViewText(R.id.widget_left, "")
                    views.setViewVisibility(R.id.widget_progress, android.view.View.INVISIBLE)
                }
                views.setTextViewText(
                    R.id.widget_next,
                    next?.let { n ->
                        val sameDay = n.date == now.toLocalDate().toString()
                        val whenText = if (sameDay) {
                            "через ${minutesBetween(now, now.toLocalDate().atTime(time(n.startTime)))} мин"
                        } else "${n.date.substring(8, 10)}.${n.date.substring(5, 7)} в ${n.startTime.take(5)}"
                        "Дальше: ${n.subject} · $whenText"
                    } ?: "Уроков впереди нет"
                )
                chipIds.forEachIndexed { i, (box, value, subject) ->
                    val item = marks.getOrNull(i)
                    if (item == null) {
                        views.setViewVisibility(box, android.view.View.GONE)
                    } else {
                        views.setViewVisibility(box, android.view.View.VISIBLE)
                        views.setInt(box, "setBackgroundResource", chipBackground(item.second.rawValue))
                        views.setTextViewText(value, item.second.rawValue)
                        views.setTextViewText(subject, shortSubject(item.first))
                    }
                }
                views.setViewVisibility(R.id.widget_marks_empty, if (marks.isEmpty()) android.view.View.VISIBLE else android.view.View.GONE)
                views.setTextViewText(
                    R.id.widget_footer,
                    listOfNotNull(
                        if (pending > 0) "Домашка: $pending" else null,
                        updated.ifBlank { null }
                    ).joinToString(" · ")
                )
                views.setOnClickPendingIntent(R.id.widget_root, open)
                manager.updateAppWidget(id, views)
            }
            // Пока идёт урок, обновляем каждые 5 минут ради полоски прогресса и счётчика
            val tickAt = if (current != null && refreshAt != null) {
                minOf(refreshAt, now.plusMinutes(5))
            } else refreshAt
            scheduleTick(context, tickAt)
        }

        /** Обновляем виджет, когда закончится урок или начнётся следующий. */
        private fun scheduleTick(context: Context, at: LocalDateTime?) {
            val alarms = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val intent = PendingIntent.getBroadcast(
                context, 77,
                Intent(context, ScheduleWidgetProvider::class.java).setAction(ACTION_TICK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            alarms.cancel(intent)
            if (at == null) return
            val millis = at.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() + 1000
            if (millis > System.currentTimeMillis()) {
                // Неточный будильник не требует особых разрешений; задержка в пару минут допустима
                alarms.set(AlarmManager.RTC, millis, intent)
            }
        }
    }
}
