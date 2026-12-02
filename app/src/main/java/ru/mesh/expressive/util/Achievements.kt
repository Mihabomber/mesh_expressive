package ru.mesh.expressive.util

import ru.mesh.expressive.data.model.MarkItem
import ru.mesh.expressive.data.model.SubjectSummary
import ru.mesh.expressive.data.remote.DnevnikRuApi
import java.time.LocalDate
import java.util.Locale

/** Значок-достижение: считается из оценок, ничего не хранится. */
data class Achievement(
    val id: String,
    /** Вид нарисованного значка (см. AchievementIcons). */
    val icon: String,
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

data class WeekSummary(val count: Int, val average: Double, val fives: Int, val previousAverage: Double?) {
    fun text(): String {
        if (count == 0) return "На этой неделе оценок пока нет"
        val avg = "%.2f".format(java.util.Locale.US, average).replace('.', ',')
        val trend = previousAverage?.let {
            val d = average - it
            when {
                d > 0.04 -> ", выше прошлой недели на ${"%.2f".format(java.util.Locale.US, d).replace('.', ',')}"
                d < -0.04 -> ", ниже прошлой недели на ${"%.2f".format(java.util.Locale.US, -d).replace('.', ',')}"
                else -> ", как на прошлой неделе"
            }
        }.orEmpty()
        return "Оценок: $count, пятёрок: $fives, средний балл $avg$trend"
    }
}

object Achievements {

    /** Итоги последних 7 дней и сравнение с предыдущими 7. */
    fun weekSummary(subjects: List<SubjectSummary>, today: LocalDate = LocalDate.now()): WeekSummary {
        val marks = chronological(subjects)
        fun range(from: Long, to: Long) = marks.filter {
            it.date >= today.minusDays(from).toString() && it.date <= today.minusDays(to).toString()
        }
        val cur = range(6, 0)
        val prev = range(13, 7)
        fun avg(l: List<MarkItem>) = if (l.isEmpty()) 0.0 else l.map { numeric(it) }.average()
        return WeekSummary(cur.size, avg(cur), cur.count { numeric(it) == 5 }, if (prev.isEmpty()) null else avg(prev))
    }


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
        val total = marks.size
        val perDay = marks.groupBy { it.date }
        val perfectDay = perDay.values.any { d -> d.size >= 3 && d.all { numeric(it) == 5 } }
        val monthStart = today.minusDays(29).toString()
        val month = marks.filter { it.date >= monthStart && it.date <= today.toString() }
        val monthAvg = if (month.isEmpty()) 0.0 else month.map { numeric(it) }.average()
        val bySubject = marks.groupBy { it.subject }
        val allGood = bySubject.size >= 4 && bySubject.values.all { l -> l.map { numeric(it) }.average() >= 4.0 }
        val comeback = bySubject.values.any { l ->
            l.windowed(2).any { (x, y) -> numeric(x) <= 3 && numeric(y) == 5 }
        }
        val examFive = marks.any { it.isExam && numeric(it) == 5 }
        val daysWithMarksWeek = week.map { it.date }.distinct().size
        fun a(id: String, icon: String, title: String, desc: String, ok: Boolean, prog: String = "") =
            Achievement(id, icon, title, desc, ok, if (ok) "" else prog)
        val list = listOf(
            a("first5", "medal", "Первая пятёрка", "Получите любую пятёрку в дневнике", fives >= 1),
            a("five5", "flame", "Пять пятёрок подряд", "Получите пять пятёрок подряд, без других оценок между ними (по порядку выставления)", s.bestFives >= 5, "${s.bestFives} из 5"),
            a("ten5", "trophy", "Десять подряд", "Получите десять пятёрок подряд без других оценок между ними", s.bestFives >= 10, "${s.bestFives} из 10"),
            a("week3", "shield", "Неделя без троек", "За последние 7 дней получите минимум 3 оценки, и ни одной тройки или двойки", weekNoThrees, "нужно 3+ оценки без троек"),
            a("days5", "bolt", "5 дней без троек", "Пять дней с оценками подряд, и в эти дни ни одной тройки и двойки", s.daysWithoutLow >= 5, "${s.daysWithoutLow} из 5"),
            a("weekTop", "crown", "Отличник недели", "За последние 7 дней минимум 3 оценки, и все — пятёрки", weekAllFives),
            a("perfectDay", "sun", "Идеальный день", "В один день получите три и более оценок, и все — пятёрки", perfectDay),
            a("fives20", "star", "Коллекционер", "Наберите 20 пятёрок за всё время в дневнике", fives >= 20, "$fives из 20"),
            a("fives50", "gem", "Сокровищница", "Наберите 50 пятёрок за всё время в дневнике", fives >= 50, "$fives из 50"),
            a("noTwos", "sparkle", "Чистый дневник", "Иметь 10 и более оценок и ни одной двойки", noTwos),
            a("wide", "rocket", "Во всех предметах", "За последние 7 дней получите оценки минимум по четырём разным предметам", activeSubjects >= 4, "$activeSubjects из 4"),
            a("monthAvg", "target", "Месяц на 4,5+", "За последние 30 дней (минимум 10 оценок) средний балл не ниже 4,5", month.size >= 10 && monthAvg >= 4.5, "сейчас ${"%.2f".format(Locale.US, monthAvg)}"),
            a("allGood", "book", "Все предметы на 4+", "По каждому предмету средний балл от 4, при оценках минимум по четырём предметам", allGood),
            a("comeback", "arrow", "Реванш", "Исправьте оценку: получите пятёрку по предмету сразу после тройки или двойки", comeback),
            a("exam", "paper", "Контрольная на отлично", "Получите пятёрку за контрольную работу", examFive),
            a("steady", "calendar", "Стабильность", "За последние 7 дней получите оценки в пять разных дней", daysWithMarksWeek >= 5, "$daysWithMarksWeek из 5"),
            a("hundred", "flame", "Бывалый", "Накопите 100 оценок в дневнике", total >= 100, "$total из 100")
        )
        return s to list
    }
}
