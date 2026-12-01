package ru.mesh.expressive.data.remote

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import ru.mesh.expressive.data.model.AttendanceDayRecord
import ru.mesh.expressive.data.model.AttendanceSummary
import ru.mesh.expressive.data.model.AttendanceType
import ru.mesh.expressive.data.model.HomeworkItem
import ru.mesh.expressive.data.model.LessonScheduleItem
import ru.mesh.expressive.data.model.MarkItem
import ru.mesh.expressive.data.model.MissedLessonItem
import ru.mesh.expressive.data.model.StudentProfile
import ru.mesh.expressive.data.model.SubjectPeriodInfo
import ru.mesh.expressive.data.model.SubjectSummary
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Данные дневника. null в расписании, домашке или пропусках: этот раздел загрузить не удалось. */
data class DnevnikRuDiary(
    val profile: StudentProfile,
    val subjects: List<SubjectSummary>,
    val schedule: Map<String, List<LessonScheduleItem>>?,
    val homework: List<HomeworkItem>?,
    val attendance: AttendanceSummary?,
    val session: DnevnikRuSession,
    val warnings: List<String>
)

/** То, что нужно для догрузки расписания за другие даты. */
data class DnevnikRuSession(
    val personId: String,
    val groupId: String,
    val subjectNames: Map<String, String>,
    val marksByLesson: Map<String, List<MarkItem>>
)

class DnevnikRuHttpException(val code: Int, val body: String) : Exception("HTTP $code") {
    /** Токен просрочен или выдан без нужных прав: нужно войти заново. */
    val needsLogin: Boolean
        get() = code == 401 || "outOfAuthScope" in body || "invalidToken" in body ||
            "expiredToken" in body
}

object DnevnikRuApi {
    const val SCOPE = "CommonInfo,EducationalInfo,FriendsAndRelatives"

    // client_id взят из README сторонней библиотеки DnevnikRuAPI; лучше заменить на свой
    const val AUTH_URL = "https://login.dnevnik.ru/oauth2?response_type=token" +
        "&client_id=b8006d75-70a9-4291-885c-13d8511bb2ae&scope=$SCOPE"

    const val ATTENDANCE_ID_PREFIX = "att_"
    private const val SCHEDULE_DAYS_AROUND = 14L
    private const val MAX_LESSON_LOOKUPS = 150
    private val readableDate = DateTimeFormatter.ofPattern("d MMMM", Locale("ru"))
    private val weekDay = DateTimeFormatter.ofPattern("EEEE", Locale("ru"))
    private val timeRegex = Regex("""\d{1,2}:\d{2}""")

    // Разбор намеренно терпимый: отсутствующее или неожиданное поле не должно ронять загрузку
    private fun JsonElement?.obj(): JsonObject? = this?.takeIf { it.isJsonObject }?.asJsonObject

    private fun JsonObject.string(name: String): String =
        get(name)?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()

    private fun JsonObject.array(name: String): JsonArray =
        get(name)?.takeIf { it.isJsonArray }?.asJsonArray ?: JsonArray()

    private fun JsonObject.objects(name: String): List<JsonObject> = array(name).mapNotNull { it.obj() }

    private fun JsonObject.firstObject(name: String): JsonObject? = objects(name).firstOrNull()

    /** id_str сохраняет длинные идентификаторы без потерь. */
    private fun JsonObject.id(): String = string("id_str").ifEmpty { string("id") }

    /** Ссылка на объект: "lesson_str", "lesson": 1 или "lesson": {"id": 1}. */
    private fun JsonObject.ref(vararg names: String): String {
        for (name in names) {
            val value = string("${name}_str").ifEmpty { string(name) }
                .ifEmpty { get(name).obj()?.id().orEmpty() }
            if (value.isNotEmpty() && value != "0") return value
        }
        return ""
    }

    private fun isoDate(raw: String): LocalDate? =
        runCatching { LocalDate.parse(raw.take(10)) }.getOrNull()

    private fun readable(date: LocalDate, today: LocalDate): String = when (date) {
        today -> "Сегодня"
        today.plusDays(1) -> "Завтра"
        else -> date.format(readableDate)
    }

    private fun parseArray(body: String): List<JsonObject> {
        val root = JsonParser.parseString(body)
        // В сообщение попадают только названия полей: само тело ответа может содержать личные данные
        check(root.isJsonArray) {
            "неожиданный формат ответа (поля: ${root.obj()?.let { fieldNames(it) }.orEmpty()})"
        }
        return root.asJsonArray.mapNotNull { it.obj() }
    }

    /** Профиль, оценки с начала года, расписание, домашка и пропуски. [get] получает путь после /v2/. */
    fun loadDiary(
        today: LocalDate,
        pause: () -> Unit = {},
        lessonCache: MutableMap<String, String> = mutableMapOf(),
        get: (String) -> String
    ): DnevnikRuDiary {
        val context = JsonParser.parseString(get("users/me/context")).asJsonObject
        val ownPersonId = context.string("personId")
        val group = context.firstObject("eduGroups")
        check(ownPersonId.isNotEmpty() && group != null) {
            "В аккаунте нет класса. Нужен аккаунт ученика."
        }
        val groupId = group.id()
        // Аккаунт родителя: собственный personId учебные запросы не проходит — сервер
        // отвечает 403 «пользователь не имеет детей с таким же идентификатором».
        // В этом случае ученик — ребёнок из context.children или users/me/children.
        val personId = studentPersonId(context, ownPersonId, groupId, get)
        val school = context.firstObject("schools")
        val className = group.string("name")
        // У родителя имя и фото в context — его собственные, поэтому сначала
        // спрашиваем карточку ученика (persons/{personId}) и только потом context.
        val identity = loadOwnIdentity(context, personId, get, useContextFirst = personId == ownPersonId)
        val profile = StudentProfile(
            id = personId,
            personId = personId.toLongOrNull() ?: 0L,
            classLevelId = className.takeWhile { it.isDigit() }.toIntOrNull() ?: 0,
            firstName = identity.firstName,
            lastName = identity.lastName,
            middleName = identity.middleName,
            avatarUrl = identity.avatarUrl,
            className = className,
            schoolName = school?.string("name").orEmpty()
        )

        val startYear = if (today.monthValue >= 9) today.year else today.year - 1
        val from = LocalDate.of(startYear, 9, 1)
        val subjectNames = LinkedHashMap<String, String>()
        parseArray(get("edu-groups/$groupId/subjects")).forEach {
            subjectNames[it.id()] = it.string("name")
        }

        val marksBySubject = LinkedHashMap<String, MutableList<MarkItem>>()
        val marksByLesson = mutableMapOf<String, MutableList<MarkItem>>()
        for ((subjectId, name) in subjectNames) {
            pause()
            parseArray(get("persons/$personId/subjects/$subjectId/marks/$from/$today"))
                .forEachIndexed { index, mark ->
                    val raw = mark.string("value").trim().ifEmpty { mark.string("textValue").trim() }
                    if (raw.isEmpty()) return@forEachIndexed
                    val date = mark.string("date")
                    val item = MarkItem(
                        id = mark.id().ifEmpty { "dnevnik_${subjectId}_${date}_$index" },
                        subject = name,
                        subjectId = subjectId.toLongOrNull() ?: 0L,
                        // Нечисловые отметки (зачёт и т. п.) не участвуют в среднем балле
                        value = numericValue(raw),
                        rawValue = raw,
                        date = date.take(10),
                        createdAt = date.ifEmpty { null }
                    )
                    marksBySubject.getOrPut(name) { mutableListOf() }.add(item)
                    val lessonId = mark.ref("lesson", "lessonId")
                    if (lessonId.isNotEmpty()) marksByLesson.getOrPut(lessonId) { mutableListOf() }.add(item)
                }
        }

        val session = DnevnikRuSession(personId, groupId, subjectNames, marksByLesson)
        val warnings = mutableListOf<String>()
        fun <T> optional(title: String, block: () -> T): T? = try {
            block()
        } catch (e: Exception) {
            warnings += "$title: ${shortError(e)}"
            null
        }

        if (profile.firstName.isBlank() && profile.lastName.isBlank()) {
            warnings += "Имя ученика: сервер его не прислал (поля ответа: ${fieldNames(context)})"
        }

        val finals = optional("Итоговые оценки") { loadFinalGrades(session, from, get) }

        val week = optional("Расписание") {
            loadSchedule(
                session, today.minusDays(SCHEDULE_DAYS_AROUND), today.plusDays(SCHEDULE_DAYS_AROUND),
                today, pause, get
            )
        }

        val schoolId = school?.id().orEmpty()
        val direct = optional("Домашние задания") {
            check(schoolId.isNotEmpty()) { "в аккаунте не указана школа" }
            loadHomework(
                session, schoolId, today.minusDays(SCHEDULE_DAYS_AROUND),
                today.plusDays(SCHEDULE_DAYS_AROUND), today, get
            )
        }
        val homework = if (direct == null && week == null) null else {
            val merged = (direct.orEmpty() + week?.homework.orEmpty()).distinctBy { it.id }
            sortHomework(merged, today)
        }

        var attendanceMarks = optional("Пропуски") {
            loadAttendance(session, from, today, week?.lessons.orEmpty(), lessonCache, pause, get)
        }
        if (attendanceMarks == null) {
            // Журнал за год недоступен: берём то, что пришло вместе с расписанием
            val recent = attendanceFromSchedule(week?.lessons.orEmpty().values, today)
            if (recent.isNotEmpty()) {
                attendanceMarks = recent
                warnings += "Пропуски показаны только за последние две недели"
            }
        }
        attendanceMarks?.forEach { entry ->
            marksBySubject.getOrPut(entry.mark.subject) { mutableListOf() }.add(entry.mark)
        }

        // Предмет с итоговой оценкой показываем, даже если текущих оценок в нём нет
        finals?.bySubject?.keys?.forEach { subjectId ->
            subjectNames[subjectId]?.let { marksBySubject.getOrPut(it) { mutableListOf() } }
        }

        val summaries = marksBySubject.map { (name, marks) ->
            val subjectId = subjectNames.entries.firstOrNull { it.value == name }?.key.orEmpty()
            val grades = finals?.bySubject?.get(subjectId)
            val numbers = marks.map { it.value }.filter { it in 2..5 }
            SubjectSummary(
                subject = name,
                subjectId = marks.firstOrNull()?.subjectId ?: subjectId.toLongOrNull() ?: 0L,
                finalMark = grades?.year,
                periods = finals?.periods.orEmpty().map { period ->
                    SubjectPeriodInfo(
                        title = period.title,
                        fixedValue = grades?.byPeriod?.get(period.title),
                        startDate = period.startDate,
                        endDate = period.endDate
                    )
                },
                averageMark = if (numbers.isEmpty()) 0.0 else numbers.average(),
                marks = marks.sortedByDescending { it.createdAt ?: it.date },
                teacher = ""
            )
        }.sortedBy { it.subject }

        return DnevnikRuDiary(
            profile = profile,
            subjects = summaries,
            schedule = week?.days,
            homework = homework,
            attendance = attendanceMarks?.let { buildAttendance(it, today) },
            session = session,
            warnings = warnings
        )
    }

    private data class Identity(
        val firstName: String,
        val lastName: String,
        val middleName: String,
        val avatarUrl: String?
    )

    private val photoFields = listOf(
        "avatarUrl", "avatar_url", "photoLarge", "photoMedium", "photoSmall", "photoUrl", "photo", "avatar"
    )

    private fun photoOf(source: JsonObject): String? {
        for (name in photoFields) {
            val raw = source.string(name).ifEmpty {
                source.get(name).obj()?.let { it.string("url").ifEmpty { it.string("path") } }.orEmpty()
            }
            if (raw.startsWith("https://")) return raw
            if (raw.startsWith("http://")) return "https://" + raw.removePrefix("http://")
        }
        return null
    }

    /**
     * Имя и фото самого ученика. В users/me/context их может не быть, тогда спрашиваем
     * карточку своей персоны и своего пользователя. Эти запросы необязательные.
     * [useContextFirst] = false (аккаунт родителя): сначала карточку ученика —
     * имя и фото в context принадлежат родителю, а не ребёнку.
     */
    private fun loadOwnIdentity(
        context: JsonObject,
        personId: String,
        get: (String) -> String,
        useContextFirst: Boolean = true
    ): Identity {
        var first = ""
        var last = ""
        var middle = ""
        var photo: String? = null
        fun take(source: JsonObject?) {
            if (source == null) return
            if (first.isBlank() && last.isBlank()) {
                first = source.string("firstName").trim()
                last = source.string("lastName").trim()
                middle = source.string("middleName").trim()
                if (first.isBlank() && last.isBlank()) {
                    // shortName имеет вид "Фамилия Имя"
                    val parts = source.string("shortName").trim().split(' ').filter { it.isNotEmpty() }
                    if (parts.isNotEmpty()) {
                        last = parts.first()
                        first = parts.drop(1).joinToString(" ")
                    }
                }
            }
            if (photo == null) photo = photoOf(source)
        }
        if (useContextFirst) take(context)
        for (path in listOf("persons/$personId", "users/me")) {
            if ((first.isNotBlank() || last.isNotBlank()) && photo != null) break
            val body = try {
                JsonParser.parseString(get(path)).obj()
            } catch (e: Exception) {
                null
            }
            take(body)
        }
        if (!useContextFirst) take(context)
        return Identity(first, last, middle, photo)
    }

    /**
     * PersonId ученика, от лица которого идут учебные запросы (оценки, расписание,
     * домашка, пропуски). Ученику подходит его собственный personId из context.
     * У родителя в context.personId стоит он сам, и учебные запросы сервер
     * отклоняет с 403 «пользователь не имеет детей с таким же идентификатором»,
     * поэтому берём ребёнка: из context.children, а если их нет — из
     * users/me/children. Из нескольких детей выбираем того, кто учится
     * в классе из context, иначе первого.
     */
    private fun studentPersonId(
        context: JsonObject,
        ownId: String,
        groupId: String,
        get: (String) -> String
    ): String {
        // Аккаунт ученика: детей не запрашиваем
        val roles = context.array("roles").mapNotNull { it.takeIf { it.isJsonPrimitive }?.asString }
        if ("EduStudent" in roles) return ownId
        var children = context.objects("children")
        if (children.isEmpty()) {
            children = try {
                parseArray(get("users/me/children"))
            } catch (e: Exception) {
                // Дети недоступны: останется собственный personId (запросы от ученика)
                emptyList()
            }
        }
        if (children.isEmpty()) return ownId
        // Форма записи ребёнка бывает разной: {"personId":300},
        // {"person":{"id":300}} или {"person":300} — все ведут к id ребёнка
        fun childId(child: JsonObject): String {
            val person = child.get("person")
            return child.string("personId")
                .ifEmpty {
                    when {
                        person == null -> ""
                        person.isJsonPrimitive -> person.asString
                        else -> person.obj()?.id().orEmpty()
                    }
                }
                .ifEmpty { child.id() }
        }
        val inGroup = children.firstOrNull { child ->
            groupId.isNotEmpty() && (
                child.string("groupId") == groupId ||
                    child.objects("eduGroups").any { it.id() == groupId } ||
                    child.array("groupIds").any { it.isJsonPrimitive && it.asString == groupId }
                )
        }
        return (inGroup ?: children.first()).let { childId(it) }.ifEmpty { ownId }
    }

    /** Только названия полей, без значений: помогает разобраться с незнакомым ответом. */
    private fun fieldNames(source: JsonObject): String = source.keySet().take(20).joinToString(", ")

    data class StudyPeriod(
        val type: String,
        val number: String,
        val title: String,
        val startDate: String,
        val endDate: String
    )

    private data class SubjectGrades(
        var year: String? = null,
        val byPeriod: MutableMap<String, String> = mutableMapOf()
    )

    private data class FinalGrades(
        val periods: List<StudyPeriod>,
        val bySubject: Map<String, SubjectGrades>
    )

    private val periodWords = mapOf(
        "quarter" to "четверть",
        "trimester" to "триместр",
        "semester" to "полугодие",
        "halfyear" to "полугодие",
        "module" to "модуль"
    )

    /** Учебные периоды этого года. Номер в названии считается по порядку дат. */
    private fun loadStudyPeriods(
        session: DnevnikRuSession,
        yearStart: LocalDate,
        get: (String) -> String
    ): List<StudyPeriod> {
        val raw = parseArray(get("edu-groups/${session.groupId}/reporting-periods"))
        return raw.mapNotNull { period ->
            val type = period.string("type").lowercase()
            val start = isoDate(period.string("start").ifEmpty { period.string("startDate") })
            val end = isoDate(period.string("finish").ifEmpty { period.string("endDate") })
            if (type !in periodWords || start == null || end == null) return@mapNotNull null
            if (start.isBefore(yearStart.minusMonths(1))) return@mapNotNull null
            Triple(type, period.string("number"), start to end)
        }.groupBy { it.first }.flatMap { (type, sameType) ->
            sameType.sortedBy { it.third.first }.mapIndexed { index, (_, number, range) ->
                StudyPeriod(
                    type = type,
                    number = number,
                    title = "${index + 1} ${periodWords.getValue(type)}",
                    startDate = range.first.toString(),
                    endDate = range.second.toString()
                )
            }
        }.sortedBy { it.startDate }
    }

    /**
     * Итоговые оценки за периоды и за год. Оценка связана с работой (works), а у работы указаны
     * предмет, тип периода и его номер. Если период определить нельзя, оценку не показываем.
     */
    private fun loadFinalGrades(
        session: DnevnikRuSession,
        yearStart: LocalDate,
        get: (String) -> String
    ): FinalGrades {
        val periods = loadStudyPeriods(session, yearStart, get)
        val root = JsonParser.parseString(
            get("persons/${session.personId}/edu-groups/${session.groupId}/allfinalmarks")
        )
        val body = root.obj()
        check(root.isJsonArray || body?.get("marks")?.isJsonArray == true) {
            "неожиданный формат (поля: ${body?.let { fieldNames(it) }.orEmpty()})"
        }
        val marks = body?.objects("marks") ?: root.asJsonArray.mapNotNull { it.obj() }
        val works = body?.objects("works").orEmpty().associateBy { it.id() }
        val bySubject = mutableMapOf<String, SubjectGrades>()
        var recognized = 0
        for (mark in marks) {
            val person = mark.ref("person", "personId")
            if (person.isNotEmpty() && person != session.personId) continue
            val value = mark.string("value").trim().ifEmpty { mark.string("textValue").trim() }
            if (value.isEmpty()) continue
            val work = works[mark.ref("work", "workId")]
            fun field(name: String) = work?.string(name).orEmpty().ifEmpty { mark.string(name) }
            val subjectId = work?.ref("subjectId", "subject").orEmpty()
                .ifEmpty { mark.ref("subjectId", "subject") }
            if (subjectId !in session.subjectNames) continue
            val periodType = field("periodType").lowercase()
            val workType = field("type").lowercase()
            if (periodType == "year" || "year" in workType) {
                bySubject.getOrPut(subjectId) { SubjectGrades() }.year = value
                recognized++
                continue
            }
            val number = field("periodNumber")
            val periodId = field("periodId")
            val period = periods.firstOrNull { periodId.isNotEmpty() && it.number == periodId }
                ?: periods.firstOrNull { it.type == periodType && number.isNotEmpty() && it.number == number }
                ?: continue
            bySubject.getOrPut(subjectId) { SubjectGrades() }.byPeriod[period.title] = value
            recognized++
        }
        check(marks.isEmpty() || recognized > 0) {
            val sample = works.values.firstOrNull() ?: marks.first()
            "не удалось определить период (поля: ${fieldNames(sample)})"
        }
        return FinalGrades(periods, bySubject)
    }

    data class Schedule(
        val days: Map<String, List<LessonScheduleItem>>,
        val homework: List<HomeworkItem>,
        val lessons: Map<String, LessonScheduleItem>
    )

    fun loadSchedule(
        session: DnevnikRuSession,
        from: LocalDate,
        to: LocalDate,
        today: LocalDate,
        pause: () -> Unit = {},
        get: (String) -> String
    ): Schedule {
        val days = sortedMapOf<String, MutableMap<String, LessonScheduleItem>>()
        val homework = LinkedHashMap<String, HomeworkItem>()
        var start = from
        while (!start.isAfter(to)) {
            val end = minOf(start.plusDays(7), to)
            pause()
            val root = JsonParser.parseString(
                get("persons/${session.personId}/groups/${session.groupId}/schedules?startDate=$start&endDate=$end")
            ).asJsonObject
            check(root.get("days")?.isJsonArray == true) { "неожиданный формат ответа" }
            for (day in root.objects("days")) {
                val date = isoDate(day.string("date")) ?: continue
                val names = session.subjectNames +
                    day.objects("subjects").associate { it.id() to it.string("name") }
                val teachers = day.objects("teachers").associate { entry ->
                    val person = entry.get("person").obj() ?: entry
                    val name = person.string("shortName").ifEmpty {
                        listOf(person.string("lastName"), person.string("firstName"), person.string("middleName"))
                            .filter { it.isNotBlank() }.joinToString(" ")
                    }
                    entry.id().ifEmpty { person.id() } to name
                }
                val logs = day.objects("logEntries")
                    .filter { it.ref("person", "personId").let { id -> id.isEmpty() || id == session.personId } }
                    .associate { it.ref("lesson", "lessonId") to it.string("status") }
                val dayHomework = day.objects("homeworks")
                val dayLessons = days.getOrPut(date.toString()) { linkedMapOf() }

                for (lesson in day.objects("lessons")) {
                    val lessonId = lesson.id()
                    val subjectId = lesson.ref("subjectId", "subject")
                    val times = timeRegex.findAll(lesson.string("hours"))
                        .map { it.value.padStart(5, '0') }.toList()
                    val teacherId = lesson.array("teachers").firstOrNull()
                        ?.let { if (it.isJsonPrimitive) it.asString else it.obj()?.id() }
                    val marks = session.marksByLesson[lessonId].orEmpty()
                    val main = marks.firstOrNull()
                    val texts = dayHomework
                        .filter { it.ref("lesson", "lessonId") == lessonId }
                        .map { it.string("text").trim() }.filter { it.isNotEmpty() }
                    val status = logs[lessonId]
                    dayLessons[lessonId] = LessonScheduleItem(
                        id = lessonId,
                        subject = names[subjectId].orEmpty().ifEmpty { "Урок" },
                        subjectId = subjectId.toLongOrNull() ?: 0L,
                        date = date.toString(),
                        lessonNumber = lesson.string("number").toIntOrNull() ?: 0,
                        startTime = times.getOrElse(0) { "" },
                        endTime = times.getOrElse(1) { "" },
                        room = lesson.string("place"),
                        teacherName = teachers[teacherId].orEmpty(),
                        isCanceled = lesson.string("status").startsWith("Cancel", ignoreCase = true),
                        attendanceStatus = when (status) {
                            "Absent" -> AttendanceType.ABSENT_UNEXCUSED
                            "Ill" -> AttendanceType.ABSENT_ILLNESS
                            "Pass" -> AttendanceType.ABSENT_EXCUSED
                            "Late" -> AttendanceType.LATE
                            else -> AttendanceType.PRESENT
                        },
                        mark = main?.value?.takeIf { it > 0 },
                        rawMark = main?.rawValue,
                        markId = main?.id?.toLongOrNull(),
                        markCreatedAt = main?.createdAt,
                        marks = marks,
                        homework = texts.joinToString("\n").ifEmpty { null },
                        topic = lesson.string("title").ifEmpty { null }
                    )
                }
                for (work in dayHomework) {
                    val item = homeworkItem(work, names, today, fallbackDate = date) ?: continue
                    homework[item.id] = item
                }
            }
            if (end == to) break
            start = end
        }
        val sorted = days.mapValues { (_, lessons) ->
            lessons.values.sortedWith(compareBy({ it.lessonNumber }, { it.startTime }))
        }
        return Schedule(
            days = sorted,
            homework = homework.values.toList(),
            lessons = sorted.values.flatten().associateBy { it.id }
        )
    }

    private fun homeworkItem(
        work: JsonObject,
        subjectNames: Map<String, String>,
        today: LocalDate,
        fallbackDate: LocalDate?
    ): HomeworkItem? {
        val text = work.string("text").trim()
        val id = work.id()
        if (text.isEmpty() || id.isEmpty()) return null
        // targetDate: к какому дню задано
        val due = isoDate(work.string("targetDate"))?.takeIf { it.year > 2000 } ?: fallbackDate ?: return null
        val subjectId = work.ref("subjectId", "subject")
        val assigned = isoDate(work.string("sentDate").ifEmpty { work.string("createdDate") })
            ?.takeIf { it.year > 2000 }
        return HomeworkItem(
            id = id,
            lessonId = work.ref("lesson", "lessonId").toLongOrNull(),
            subject = subjectNames[subjectId].orEmpty().ifEmpty { "Предмет не указан" },
            subjectId = subjectId.toLongOrNull() ?: 0L,
            description = text,
            date = assigned?.let { readable(it, today) }.orEmpty(),
            dueDate = readable(due, today),
            rawDueDate = due.toString(),
            rawTargetDate = due.toString(),
            targetDate = readable(due, today),
            assignedDate = assigned?.toString().orEmpty()
        )
    }

    private fun loadHomework(
        session: DnevnikRuSession,
        schoolId: String,
        from: LocalDate,
        to: LocalDate,
        today: LocalDate,
        get: (String) -> String
    ): List<HomeworkItem> {
        val root = JsonParser.parseString(
            get("persons/${session.personId}/school/$schoolId/homeworks?startDate=$from&endDate=$to")
        )
        val body = root.obj()
        check(root.isJsonArray || body?.get("works")?.isJsonArray == true) { "неожиданный формат ответа" }
        val works = body?.objects("works") ?: root.asJsonArray.mapNotNull { it.obj() }
        val names = session.subjectNames +
            body?.objects("subjects").orEmpty().associate { it.id() to it.string("name") }
        val lessonDates = body?.objects("lessons").orEmpty().associate { it.id() to isoDate(it.string("date")) }
        return works.mapNotNull {
            homeworkItem(it, names, today, lessonDates[it.ref("lesson", "lessonId")])
        }
    }

    /** Сначала предстоящие задания по возрастанию даты, затем прошедшие от новых к старым. */
    private fun sortHomework(items: List<HomeworkItem>, today: LocalDate): List<HomeworkItem> {
        val (upcoming, past) = items.partition { it.rawDueDate >= today.toString() }
        return upcoming.sortedBy { it.rawDueDate } + past.sortedByDescending { it.rawDueDate }
    }

    data class AttendanceMark(
        val mark: MarkItem,
        val status: String,
        val lessonNumber: Int,
        val time: String
    )

    private fun loadAttendance(
        session: DnevnikRuSession,
        from: LocalDate,
        today: LocalDate,
        knownLessons: Map<String, LessonScheduleItem>,
        lessonCache: MutableMap<String, String>,
        pause: () -> Unit,
        get: (String) -> String
    ): List<AttendanceMark> {
        val entries = loadLessonLog(session, from, today, lessonCache, pause, get)
        var lookups = 0
        return entries.mapNotNull { entry ->
            val status = entry.string("status")
            val letter = when (status) {
                "Absent" -> "Н"
                "Ill" -> "Б"
                "Pass" -> "П"
                "Late" -> "Оп"
                else -> return@mapNotNull null
            }
            val lessonId = entry.ref("lesson", "lessonId")
            if (lessonId.isEmpty()) return@mapNotNull null
            var subject: String
            var subjectId: Long
            var date: String
            val number: Int
            var time = ""
            val known = knownLessons[lessonId]
            if (known != null) {
                subject = known.subject
                subjectId = known.subjectId
                date = known.date
                number = known.lessonNumber
                time = known.startTime
            } else {
                // Урок вне загруженного расписания: запрашиваем его отдельно
                val body = lessonCache[lessonId] ?: run {
                    if (lookups++ >= MAX_LESSON_LOOKUPS) return@mapNotNull null
                    pause()
                    get("lessons/$lessonId").also { lessonCache[lessonId] = it }
                }
                val lesson = JsonParser.parseString(body).asJsonObject
                val nested = lesson.get("subject").obj()
                val id = nested?.id()?.ifEmpty { null } ?: lesson.ref("subjectId")
                subject = nested?.string("name").orEmpty().ifEmpty { session.subjectNames[id].orEmpty() }
                subjectId = id.toLongOrNull() ?: 0L
                date = lesson.string("date").take(10)
                number = lesson.string("number").toIntOrNull() ?: 0
            }
            if (subject.isEmpty() || isoDate(date) == null) return@mapNotNull null
            AttendanceMark(
                mark = MarkItem(
                    id = "$ATTENDANCE_ID_PREFIX$lessonId",
                    subject = subject,
                    subjectId = subjectId,
                    value = 0,
                    rawValue = letter,
                    date = date,
                    createdAt = date,
                    controlFormName = statusTitle(status),
                    comment = entry.string("comment").ifEmpty { null }
                ),
                status = status,
                lessonNumber = number,
                time = time
            )
        }
    }

    /**
     * Сервер может отклонить запрос журнала с ошибкой 400. Пробуем по очереди разные формы
     * запроса: с временем, только с датами, по месяцам и по каждому предмету.
     */
    private fun loadLessonLog(
        session: DnevnikRuSession,
        from: LocalDate,
        today: LocalDate,
        lessonCache: MutableMap<String, String>,
        pause: () -> Unit,
        get: (String) -> String
    ): List<JsonObject> {
        val base = "persons/${session.personId}/lesson-log-entries"
        fun withTime(start: LocalDate, end: LocalDate) =
            "startDate=${start}T00:00:00&endDate=${end}T23:59:59"
        val months = generateSequence(from) { it.plusMonths(1) }
            .takeWhile { !it.isAfter(today) }
            .map { it to minOf(it.plusMonths(1).minusDays(1), today) }
            .toList()
        val attempts: List<() -> List<String>> = listOf(
            { listOf("$base?${withTime(from, today)}") },
            { listOf("$base?startDate=$from&endDate=$today") },
            { months.map { (start, end) -> "$base?${withTime(start, end)}" } },
            {
                session.subjectNames.keys.map {
                    "lesson-log-entries/person/${session.personId}/subject/$it" +
                        "?from=${from}T00:00:00&to=${today}T23:59:59"
                }
            }
        )
        var failure: DnevnikRuHttpException? = null
        for (attempt in attempts) {
            try {
                return attempt().flatMap { path ->
                    pause()
                    parseLessonLog(get(path), lessonCache)
                }.distinctBy { it.ref("lesson", "lessonId") }
            } catch (e: DnevnikRuHttpException) {
                if (e.needsLogin || (e.code != 400 && e.code != 404)) throw e
                if (failure == null) failure = e
            }
        }
        throw failure ?: IllegalStateException("нет подходящего запроса")
    }

    /**
     * Журнал приходит либо массивом записей, либо объектом
     * {"logEntries": [...], "lessons": [...]}. Во второй форме заодно сохраняем
     * уроки в [lessonCache] — не придётся запрашивать их по одному ради
     * предмета и даты пропуска.
     */
    private fun parseLessonLog(body: String, lessonCache: MutableMap<String, String>): List<JsonObject> {
        val wrapped = JsonParser.parseString(body).obj() ?: return parseArray(body)
        val entries = wrapped.get("logEntries")?.takeIf { it.isJsonArray }?.asJsonArray
            ?: return parseArray(body)
        for (lesson in wrapped.objects("lessons")) {
            val id = lesson.id()
            if (id.isNotEmpty()) lessonCache[id] = lesson.toString()
        }
        return entries.mapNotNull { it.obj() }
    }

    private fun attendanceFromSchedule(
        lessons: Collection<LessonScheduleItem>,
        today: LocalDate
    ): List<AttendanceMark> = lessons.mapNotNull { lesson ->
        if (lesson.date > today.toString()) return@mapNotNull null
        val (status, letter) = when (lesson.attendanceStatus) {
            AttendanceType.ABSENT_UNEXCUSED -> "Absent" to "Н"
            AttendanceType.ABSENT_ILLNESS -> "Ill" to "Б"
            AttendanceType.ABSENT_EXCUSED -> "Pass" to "П"
            AttendanceType.LATE -> "Late" to "Оп"
            else -> return@mapNotNull null
        }
        AttendanceMark(
            mark = MarkItem(
                id = "$ATTENDANCE_ID_PREFIX${lesson.id}",
                subject = lesson.subject,
                subjectId = lesson.subjectId,
                value = 0,
                rawValue = letter,
                date = lesson.date,
                createdAt = lesson.date,
                controlFormName = statusTitle(status)
            ),
            status = status,
            lessonNumber = lesson.lessonNumber,
            time = lesson.startTime
        )
    }

    private fun statusTitle(status: String): String = when (status) {
        "Absent" -> "Пропуск"
        "Ill" -> "Пропуск по болезни"
        "Pass" -> "Пропуск по уважительной причине"
        else -> "Опоздание"
    }

    /** Опоздания видны в оценках, но пропусками не считаются. */
    private fun buildAttendance(entries: List<AttendanceMark>, today: LocalDate): AttendanceSummary {
        val missed = entries.filter { it.status != "Late" }
        val days = missed.groupBy { it.mark.date }.toSortedMap(reverseOrder()).map { (raw, items) ->
            val date = LocalDate.parse(raw)
            AttendanceDayRecord(
                rawDate = raw,
                dateFormatted = date.format(readableDate),
                dayOfWeek = date.format(weekDay),
                isToday = date == today,
                missedLessons = items.sortedBy { it.lessonNumber }.map {
                    MissedLessonItem(
                        lessonNumber = it.lessonNumber,
                        subjectName = it.mark.subject,
                        timeStr = it.time,
                        reason = statusTitle(it.status),
                        description = it.mark.comment.orEmpty(),
                        isExcused = it.status != "Absent"
                    )
                },
                hasIllness = items.any { it.status == "Ill" },
                isExcused = items.none { it.status == "Absent" },
                summary = "Пропущено уроков: ${items.size}"
            )
        }
        return AttendanceSummary(
            excusedAbsences = missed.count { it.status != "Absent" },
            unexcusedAbsences = missed.count { it.status == "Absent" },
            illnessAbsences = missed.count { it.status == "Ill" },
            totalAbsenceLessons = missed.size,
            days = days
        )
    }

    /**
     * Оценки и зачёты за последние [days] дней, новые сверху. Время выставления API здесь не
     * используется: порядок по дате оценки, внутри даты по номеру записи.
     */
    fun recentMarks(subjects: List<SubjectSummary>, today: LocalDate, days: Long = 14): List<MarkItem> {
        val oldest = today.minusDays(days - 1).toString()
        return subjects.flatMap { it.marks }
            .filter { !it.id.startsWith(ATTENDANCE_ID_PREFIX) && it.date >= oldest && it.date <= today.toString() }
            .sortedWith(
                compareByDescending<MarkItem> { it.createdAt ?: it.date }
                    .thenByDescending { it.id.toLongOrNull() ?: 0L }
            )
    }

    /** "5", "5-", "4+" считаются числом; "10", "Зач" и прочее дают 0. */
    internal fun numericValue(raw: String): Int =
        raw.trimEnd('+', '-').toIntOrNull()?.takeIf { it in 1..5 } ?: 0

    /** Короткая причина для необязательного раздела, с типом ошибки сервера. */
    private fun shortError(e: Throwable): String = when (e) {
        is DnevnikRuHttpException -> {
            val body = runCatching { JsonParser.parseString(e.body).asJsonObject }.getOrNull()
            val type = body?.string("type").orEmpty()
            val details = body?.string("description").orEmpty().take(120)
            "ошибка ${e.code} $type".trim() + if (details.isEmpty()) "" else " ($details)"
        }
        // Сообщения Gson ("Not a JSON ...") содержат тело ответа, их не показываем
        is IllegalStateException -> e.message?.takeUnless { it.startsWith("Not a JSON") }
            ?: "не удалось разобрать ответ"
        is java.io.IOException -> "нет связи"
        else -> "не удалось разобрать ответ"
    }

    fun errorMessage(e: Throwable): String = when {
        e is DnevnikRuHttpException && e.needsLogin ->
            "Дневник.ру не дал доступ. Войдите заново и разрешите запрошенные права."
        e is DnevnikRuHttpException -> "Не удалось обновить дневник: ошибка Дневник.ру ${e.code}."
        e is java.io.IOException -> "Не удалось обновить дневник: нет связи с Дневник.ру."
        e is IllegalStateException && !e.message.isNullOrBlank() &&
            !e.message!!.startsWith("Not a JSON") -> e.message!!
        else -> "Не удалось разобрать ответ Дневник.ру."
    }
}
