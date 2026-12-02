package ru.mesh.expressive.util

import org.junit.Assert.*
import org.junit.Test
import ru.mesh.expressive.data.model.MarkItem
import ru.mesh.expressive.data.model.SubjectSummary
import ru.mesh.expressive.ui.components.WhatsNew
import java.time.LocalDate
import java.util.TimeZone

class Round32Test {
    private fun mark(id: Int, date: String, v: Int) =
        MarkItem(id = "$id", subject = "Алгебра", value = v, rawValue = "$v", date = date)

    @Test fun fiveFivesInARow() {
        val marks = (1..5).map { mark(it, "2026-12-0$it", 5) }
        val (s, list) = Achievements.compute(listOf(SubjectSummary(subject = "Алгебра", marks = marks)), LocalDate.parse("2026-12-05"))
        assertEquals(5, s.bestFives)
        assertTrue(list.first { it.id == "five5" }.unlocked)
        assertFalse(list.first { it.id == "ten5" }.unlocked)
    }

    @Test fun threeBreaksSeries() {
        val marks = listOf(mark(1, "2026-12-01", 5), mark(2, "2026-12-02", 3), mark(3, "2026-12-03", 5))
        val s = Achievements.series(Achievements.chronological(listOf(SubjectSummary(marks = marks))), LocalDate.parse("2026-12-03"))
        assertEquals(1, s.currentFives)
        assertEquals(1, s.daysWithoutLow)
    }

    @Test fun updatedLabels() {
        val z = TimeZone.getTimeZone("UTC")
        val now = java.time.LocalDateTime.parse("2026-12-02T12:00:00").toInstant(java.time.ZoneOffset.UTC).toEpochMilli()
        val y = java.time.LocalDateTime.parse("2026-12-01T18:40:00").toInstant(java.time.ZoneOffset.UTC).toEpochMilli()
        val t = java.time.LocalDateTime.parse("2026-12-02T09:05:00").toInstant(java.time.ZoneOffset.UTC).toEpochMilli()
        assertEquals("обновлено вчера в 18:40", DateUtils.updatedLabel(y, now, z))
        assertEquals("обновлено сегодня в 09:05", DateUtils.updatedLabel(t, now, z))
        assertEquals("", DateUtils.updatedLabel(0, now, z))
    }

    @Test fun whatsNewRules() {
        assertFalse(WhatsNew.shouldShow(-1, 42))
        assertFalse(WhatsNew.shouldShow(42, 42))
        assertTrue(WhatsNew.shouldShow(41, 42))
    }
}
