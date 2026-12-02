package ru.mesh.expressive.util

import ru.mesh.expressive.data.model.LessonScheduleItem
import java.time.LocalTime

/** Свой звонковый режим: уроки по 40 минут, перемены 15-15-15-10-10-10-5. */
object BellSchedule {
    const val LESSON_MIN = 40L
    val BREAKS = listOf(15L, 15L, 15L, 10L, 10L, 10L, 5L)

    /** Время начала и конца урока по номеру (1..8); null, если номер вне 1..8. */
    fun times(number: Int, firstStart: LocalTime): Pair<LocalTime, LocalTime>? {
        if (number !in 1..BREAKS.size + 1) return null
        var start = firstStart
        for (i in 1 until number) start = start.plusMinutes(LESSON_MIN + BREAKS[i - 1])
        return start to start.plusMinutes(LESSON_MIN)
    }

    fun parseStart(text: String): LocalTime =
        runCatching { LocalTime.parse(text.trim().padStart(5, '0').take(5)) }.getOrDefault(LocalTime.of(8, 30))

    fun apply(week: Map<String, List<LessonScheduleItem>>, firstStart: LocalTime): Map<String, List<LessonScheduleItem>> =
        week.mapValues { (_, lessons) ->
            lessons.map { l ->
                val t = times(l.lessonNumber, firstStart)
                if (t == null) l else l.copy(startTime = t.first.toString(), endTime = t.second.toString())
            }
        }
}
