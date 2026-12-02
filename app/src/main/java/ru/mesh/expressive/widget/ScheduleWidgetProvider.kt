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

        private fun update(context: Context, manager: AppWidgetManager, ids: IntArray) {
            val session = SessionManager(context)
            val loggedIn = session.isLoggedIn
            val week = session.cachedWeekSchedule.orEmpty()
            val subjects = session.cachedSubjectSummaries.orEmpty()
            val now = LocalDateTime.now()
            val (current, next, refreshAt) = pickLessons(week, now)
            val marks = latestMarks(subjects)

            val open = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            ids.forEach { id ->
                val views = RemoteViews(context.packageName, R.layout.widget_schedule)
                views.setTextViewText(
                    R.id.widget_now,
                    when {
                        !loggedIn -> "Войдите в приложение"
                        current != null -> describe(current)
                        else -> "Урока сейчас нет"
                    }
                )
                views.setTextViewText(
                    R.id.widget_next,
                    next?.let { n ->
                        val tomorrow = n.date != now.toLocalDate().toString()
                        (if (tomorrow) "${n.date.substring(8, 10)}.${n.date.substring(5, 7)}: " else "") + describe(n)
                    } ?: "Уроков впереди нет"
                )
                views.setTextViewText(
                    R.id.widget_marks,
                    if (marks.isEmpty()) "Оценок пока нет"
                    else marks.joinToString("\n") { (subject, mark) -> "${mark.rawValue}  $subject" }
                )
                views.setOnClickPendingIntent(R.id.widget_root, open)
                manager.updateAppWidget(id, views)
            }
            scheduleTick(context, refreshAt)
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
