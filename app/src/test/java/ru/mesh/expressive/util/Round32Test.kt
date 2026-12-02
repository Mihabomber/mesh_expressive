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

    @Test fun bellTimes() {
        val start = java.time.LocalTime.of(8, 30)
        assertEquals("08:30" to "09:10", BellSchedule.times(1, start)!!.let { it.first.toString() to it.second.toString() })
        assertEquals("09:25", BellSchedule.times(2, start)!!.first.toString())
        assertEquals("10:20", BellSchedule.times(3, start)!!.first.toString())
        assertEquals("11:15", BellSchedule.times(4, start)!!.first.toString())
        assertEquals("12:05", BellSchedule.times(5, start)!!.first.toString())
        assertEquals("12:55", BellSchedule.times(6, start)!!.first.toString())
        assertEquals("13:45", BellSchedule.times(7, start)!!.first.toString())
        assertEquals("14:30", BellSchedule.times(8, start)!!.first.toString())
        assertNull(BellSchedule.times(9, start))
    }

    @Test fun moreAchievementsAndSummary() {
        val marks = listOf(mark(1, "2026-12-01", 2), mark(2, "2026-12-02", 5))
        val subj = listOf(SubjectSummary(subject = "Алгебра", marks = marks))
        val (_, list) = Achievements.compute(subj, LocalDate.parse("2026-12-02"))
        assertTrue(list.size >= 15)
        assertTrue(list.first { it.id == "comeback" }.unlocked)
        assertTrue(list.first { it.id == "first5" }.unlocked)
        assertEquals(2, Achievements.weekSummary(subj, LocalDate.parse("2026-12-02")).count)
    }

    @Test fun seasons() {
        assertNotNull(Seasons.current(LocalDate.parse("2026-12-25")))
        assertNull(Seasons.current(LocalDate.parse("2026-10-15")))
    }

    @Test fun achievementIdsUniqueAndLeveled() {
        val (_, list) = Achievements.compute(emptyList(), LocalDate.parse("2026-12-02"))
        assertTrue(list.size >= 35)
        assertEquals(list.size, list.map { it.id }.distinct().size.let { it })
        assertEquals(setOf(1, 2, 3, 4), list.map { it.level }.toSet())
        assertTrue(list.none { it.unlocked })
    }
}
