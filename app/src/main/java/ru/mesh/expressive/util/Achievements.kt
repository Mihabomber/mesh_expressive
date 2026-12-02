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
    /** 1 — лёгкое, 2 — среднее, 3 — сложное, 4 — легендарное. */
    val level: Int = 1,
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
        val fiveSubjects = marks.filter { numeric(it) == 5 }.map { it.subject }.distinct().size
        val weekAvg = if (week.isEmpty()) 0.0 else week.map { numeric(it) }.average()
        val todayStr = today.toString()
        val fiveToday = marks.any { it.date == todayStr && numeric(it) == 5 }
        val threeInDay = perDay.values.any { it.size >= 3 }
        val twoSameSubject = marks.groupBy { it.date to it.subject }.values.any { g -> g.count { numeric(it) == 5 } >= 2 }
        val weekNoTwos = week.size >= 2 && week.none { numeric(it) <= 2 }
        val monthBig = month.size >= 20 && monthAvg >= 4.8
        val allSubjects45 = bySubject.size >= 5 && bySubject.values.all { l -> l.map { numeric(it) }.average() >= 4.5 }
        fun pr(cur: Int, need: Int) = "$cur из $need"
        fun a(level: Int, id: String, icon: String, title: String, desc: String, ok: Boolean, prog: String = "") =
            Achievement(id, icon, title, desc, ok, level, if (ok) "" else prog)
        val list = listOf(
            // Лёгкие
            a(1, "first5", "medal", "Первая пятёрка", "Получите любую пятёрку в дневнике", fives >= 1),
            a(1, "marks10", "book", "Первые шаги", "Накопите 10 оценок в дневнике", total >= 10, pr(total, 10)),
            a(1, "fives5", "star", "Пятёрочник", "Наберите 5 пятёрок за всё время", fives >= 5, pr(fives, 5)),
            a(1, "streak3", "flame", "Три подряд", "Получите три пятёрки подряд", s.bestFives >= 3, pr(s.bestFives, 3)),
            a(1, "today5", "sun", "Пятёрка сегодня", "Получите пятёрку сегодня", fiveToday),
            a(1, "day3", "calendar", "Насыщенный день", "Получите три и более оценок за один день", threeInDay),
            a(1, "subj3", "rocket", "Три предмета", "За последние 7 дней получите оценки минимум по трём предметам", activeSubjects >= 3, pr(activeSubjects, 3)),
            a(1, "weekNo2", "shield", "Без двоек", "За последние 7 дней минимум 2 оценки и ни одной двойки", weekNoTwos),
            // Средние
            a(2, "five5", "flame", "Пять подряд", "Получите пять пятёрок подряд, без других оценок между ними", s.bestFives >= 5, pr(s.bestFives, 5)),
            a(2, "days3", "bolt", "3 дня без троек", "Три дня с оценками подряд и в эти дни ни одной тройки или двойки", s.daysWithoutLow >= 3, pr(s.daysWithoutLow, 3)),
            a(2, "fives20", "star", "Коллекционер", "Наберите 20 пятёрок за всё время", fives >= 20, pr(fives, 20)),
            a(2, "marks50", "book", "Полсотни", "Накопите 50 оценок в дневнике", total >= 50, pr(total, 50)),
            a(2, "perfectDay", "sun", "Идеальный день", "В один день получите три и более оценок и все — пятёрки", perfectDay),
            a(2, "comeback", "arrow", "Реванш", "Исправьте оценку: получите пятёрку по предмету сразу после тройки или двойки", comeback),
            a(2, "exam", "paper", "Контрольная на отлично", "Получите пятёрку за контрольную работу", examFive),
            a(2, "wide", "rocket", "Во всех предметах", "За последние 7 дней получите оценки минимум по четырём предметам", activeSubjects >= 4, pr(activeSubjects, 4)),
            a(2, "steady", "calendar", "Стабильность", "За последние 7 дней получите оценки в пять разных дней", daysWithMarksWeek >= 5, pr(daysWithMarksWeek, 5)),
            a(2, "avg45", "target", "Неделя на 4,5+", "За последние 7 дней минимум 4 оценки и средний балл не ниже 4,5", week.size >= 4 && weekAvg >= 4.5, "сейчас ${"%.2f".format(Locale.US, weekAvg)}"),
            a(2, "fiveSub3", "medal", "Пятёрки по трём предметам", "Получите пятёрки минимум по трём разным предметам", fiveSubjects >= 3, pr(fiveSubjects, 3)),
            a(2, "double5", "sparkle", "Двойной удар", "Получите две пятёрки по одному предмету в один день", twoSameSubject),
            // Сложные
            a(3, "ten5", "trophy", "Десять подряд", "Получите десять пятёрок подряд без других оценок между ними", s.bestFives >= 10, pr(s.bestFives, 10)),
            a(3, "week3", "shield", "Неделя без троек", "За последние 7 дней минимум 3 оценки и ни одной тройки или двойки", weekNoThrees, "нужно 3+ оценки за неделю без троек"),
            a(3, "days5", "bolt", "5 дней без троек", "Пять дней с оценками подряд и в эти дни ни одной тройки или двойки", s.daysWithoutLow >= 5, pr(s.daysWithoutLow, 5)),
            a(3, "weekTop", "crown", "Отличник недели", "За последние 7 дней минимум 3 оценки и все — пятёрки", weekAllFives),
            a(3, "fives50", "gem", "Сокровищница", "Наберите 50 пятёрок за всё время", fives >= 50, pr(fives, 50)),
            a(3, "monthAvg", "target", "Месяц на 4,5+", "За последние 30 дней минимум 10 оценок и средний балл не ниже 4,5", month.size >= 10 && monthAvg >= 4.5, "сейчас ${"%.2f".format(Locale.US, monthAvg)}"),
            a(3, "noTwos", "sparkle", "Чистый дневник", "Иметь 10 и более оценок и ни одной двойки", noTwos),
            a(3, "marks100", "flame", "Бывалый", "Накопите 100 оценок в дневнике", total >= 100, pr(total, 100)),
            a(3, "allGood", "book", "Все предметы на 4+", "По каждому предмету средний балл от 4, оценки минимум по четырём предметам", allGood),
            a(3, "fiveSub6", "rocket", "Пятёрки по шести предметам", "Получите пятёрки минимум по шести разным предметам", fiveSubjects >= 6, pr(fiveSubjects, 6)),
            a(3, "avg48", "crown", "Неделя на 4,8+", "За последние 7 дней минимум 6 оценок и средний балл не ниже 4,8", week.size >= 6 && weekAvg >= 4.8, "сейчас ${"%.2f".format(Locale.US, weekAvg)}"),
            // Легендарные
            a(4, "five20", "trophy", "Двадцать подряд", "Получите двадцать пятёрок подряд без других оценок между ними", s.bestFives >= 20, pr(s.bestFives, 20)),
            a(4, "fives100", "gem", "Сотня пятёрок", "Наберите 100 пятёрок за всё время", fives >= 100, pr(fives, 100)),
            a(4, "days15", "bolt", "15 дней без троек", "Пятнадцать дней с оценками подряд и ни одной тройки или двойки", s.daysWithoutLow >= 15, pr(s.daysWithoutLow, 15)),
            a(4, "monthTop", "crown", "Идеальный месяц", "За последние 30 дней минимум 20 оценок и средний балл не ниже 4,8", monthBig, "сейчас ${"%.2f".format(Locale.US, monthAvg)}"),
            a(4, "stars", "star", "Звёздный дневник", "Средний балл по каждому предмету от 4,5, минимум пять предметов", allSubjects45),
            a(4, "marks300", "medal", "Легенда дневника", "Накопите 300 оценок в дневнике", total >= 300, pr(total, 300))
        )
        return s to list
    }
}
