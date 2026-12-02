package ru.mesh.expressive.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import ru.mesh.expressive.data.model.LessonScheduleItem
import java.time.LocalDateTime

class ScheduleWidgetProviderTest {
    private fun lesson(id: String, date: String, from: String, to: String, canceled: Boolean = false) =
        LessonScheduleItem(id = id, subject = id, date = date, startTime = from, endTime = to, isCanceled = canceled)

    private val week = mapOf(
        "2026-12-02" to listOf(
            lesson("a", "2026-12-02", "08:00", "08:45"),
            lesson("b", "2026-12-02", "08:55", "09:40"),
            lesson("x", "2026-12-02", "09:50", "10:35", canceled = true)
        ),
        "2026-12-03" to listOf(lesson("c", "2026-12-03", "08:00", "08:45"))
    )

    @Test
    fun duringLessonShowsCurrentAndNext() {
        val (current, next, refresh) = ScheduleWidgetProvider.pickLessons(week, LocalDateTime.parse("2026-12-02T08:20:00"))
        assertEquals("a", current?.id)
        assertEquals("b", next?.id)
        assertEquals(LocalDateTime.parse("2026-12-02T08:45:00"), refresh)
    }

    @Test
    fun breakShowsOnlyNext() {
        val (current, next, _) = ScheduleWidgetProvider.pickLessons(week, LocalDateTime.parse("2026-12-02T08:50:00"))
        assertNull(current)
        assertEquals("b", next?.id)
    }

    @Test
    fun afterLastLessonNextIsTomorrowAndCanceledSkipped() {
        val (current, next, _) = ScheduleWidgetProvider.pickLessons(week, LocalDateTime.parse("2026-12-02T09:45:00"))
        assertNull(current)
        assertEquals("c", next?.id)
    }
}
