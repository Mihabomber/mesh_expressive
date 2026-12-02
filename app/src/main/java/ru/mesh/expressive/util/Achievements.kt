package ru.mesh.expressive.util

import ru.mesh.expressive.data.model.MarkItem
import ru.mesh.expressive.data.model.SubjectSummary
import ru.mesh.expressive.data.remote.DnevnikRuApi
import java.time.LocalDate

/** Значок-достижение: считается из оценок, ничего не хранится. */
data class Achievement(
    val id: String,
    val emoji: String,
    val title: String,
    val description: String,
    val unlocked: Boolean,
    /** Прогресс для ещё не открытых, например «3 из 5». */
    val progress: String = ""
)

data class MarkSeries(
    val currentFives: Int,
    val bestFives: Int,
    /** Дней подряд (до сегодня) без оценок ниже четвёрки, считая только дни с оценками. */
    val daysWithoutLow: Int
)

object Achievements {

    private fun numeric(m: MarkItem): Int = DnevnikRuApi.numericValue(m.rawValue)

    /** Все числовые оценки по порядку выставления. */
    fun chronological(subjects: List<SubjectSummary>): List<MarkItem> =
        subjects.flatMap { it.marks }
            .filter { !it.id.startsWith(DnevnikRuApi.ATTENDANCE_ID_PREFIX) && numeric(it) in 1..5 }
            .sortedWith(
                compareBy<MarkItem> { it.date }
                    .thenBy { it.createdAt ?: "" }
                    .thenBy { it.id.toLongOrNull() ?: 0L }
            )

    fun series(marks: List<MarkItem>, today: LocalDate): MarkSeries {
        var cur = 0
        var best = 0
        for (m in marks) {
            if (numeric(m) == 5) { cur++; if (cur > best) best = cur } else cur = 0
        }
        // дни без троек: идём от сегодня назад по дням, где были оценки
        val byDay = marks.groupBy { it.date }
        var days = 0
        var d = today
        var guard = 0
        while (guard++ < 120) {
            val dayMarks = byDay[d.toString()]
            if (dayMarks != null) {
                if (dayMarks.any { numeric(it) <= 3 }) break
                days++
            }
            d = d.minusDays(1)
        }
        return MarkSeries(cur, best, days)
    }

    fun compute(subjects: List<SubjectSummary>, today: LocalDate = LocalDate.now()): Pair<MarkSeries, List<Achievement>> {
        val marks = chronological(subjects)
        val s = series(marks, today)
        val weekStart = today.minusDays(6).toString()
        val week = marks.filter { it.date >= weekStart && it.date <= today.toString() }
        val fives = marks.count { numeric(it) == 5 }
        val weekNoThrees = week.size >= 3 && week.none { numeric(it) <= 3 }
        val weekAllFives = week.size >= 3 && week.all { numeric(it) == 5 }
        val noTwos = marks.size >= 10 && marks.none { numeric(it) == 2 || numeric(it) == 1 }
        val activeSubjects = week.map { it.subject }.distinct().size
        val list = listOf(
            Achievement("five5", "🔥", "Пять пятёрок подряд", "5 пятёрок без перерыва",
                s.bestFives >= 5, if (s.bestFives >= 5) "" else "${s.bestFives} из 5"),
            Achievement("ten5", "🏅", "Десять пятёрок подряд", "Серия из 10 пятёрок",
                s.bestFives >= 10, if (s.bestFives >= 10) "" else "${s.bestFives} из 10"),
            Achievement("week3", "🛡️", "Неделя без троек", "7 дней без оценок ниже четвёрки",
                weekNoThrees, if (weekNoThrees) "" else "нужно 3+ оценки за неделю без троек"),
            Achievement("weekTop", "👑", "Отличник недели", "Все оценки недели — пятёрки",
                weekAllFives),
            Achievement("hundred", "💯", "Коллекционер", "20 пятёрок в дневнике",
                fives >= 20, if (fives >= 20) "" else "$fives из 20"),
            Achievement("noTwos", "✨", "Чистый дневник", "Ни одной двойки при 10+ оценках",
                noTwos),
            Achievement("wide", "🚀", "Во всех предметах", "Оценки по 4+ предметам за неделю",
                activeSubjects >= 4, if (activeSubjects >= 4) "" else "$activeSubjects из 4")
        )
        return s to list
    }
}
