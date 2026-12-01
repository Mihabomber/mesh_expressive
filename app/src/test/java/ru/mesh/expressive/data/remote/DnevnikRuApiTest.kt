package ru.mesh.expressive.data.remote

import org.junit.Assert.*
import org.junit.Test
import ru.mesh.expressive.data.model.AttendanceType
import ru.mesh.expressive.ui.viewmodel.MainTab
import ru.mesh.expressive.ui.viewmodel.isAvailableIn
import java.time.LocalDate

/** Ответы сервера здесь поддельные: проверяется только логика приложения. */
class DnevnikRuApiTest {
    private val today = LocalDate.of(2026, 12, 1)

    private val scheduleBody = """{"days":[{"date":"2026-12-01T00:00:00",
        "subjects":[{"id":1,"name":"Алгебра"}],
        "teachers":[{"id":7,"person":{"shortName":"Учитель У.У."}}],
        "logEntries":[{"person":100,"lesson":501,"status":"Ill"},{"person":999,"lesson":500,"status":"Absent"}],
        "homeworks":[{"id":900,"lesson":500,"subjectId":1,"text":"№ 5","targetDate":"2026-12-03T00:00:00",
            "sentDate":"2026-11-30T10:00:00"},{"id":901,"lesson":501,"subjectId":2,"text":""}],
        "lessons":[
            {"id":501,"number":2,"subjectId":2,"hours":"9:25 - 10:10","teachers":[]},
            {"id":500,"number":1,"subjectId":1,"hours":"8:30 - 9:15","place":"12","teachers":[7],"title":"Тема"}
        ]}]}"""

    private fun fakeServer(
        paths: MutableList<String> = mutableListOf(),
        fail: (String) -> Boolean = { false }
    ): (String) -> String = { path ->
        paths += path
        if (fail(path)) throw DnevnikRuHttpException(403, """{"type":"apiRequestAccessDenied"}""")
        when {
            path == "users/me/context" ->
                """{"personId":100,"firstName":"Тест","lastName":"Ученик",
                    "schools":[{"id":55,"name":"Школа"}],
                    "eduGroups":[{"id_str":"2000000000000000002","id":1,"name":"8А"}]}"""
            path.endsWith("/subjects") ->
                """[{"id":2,"name":"Физика"},{"id":1,"name":"Алгебра"},{"id":3,"name":"Без оценок"}]"""
            "/subjects/1/marks/" in path ->
                """[{"id":11,"date":"2026-09-10T00:00:00","value":"4"},
                    {"id":12,"date":"2026-11-30T00:00:00","value":"5-","lesson":500},
                    {"id":13,"date":"2026-11-18T00:00:00","value":"","textValue":"Зачёт"},
                    {"id":14,"date":"2026-11-17T00:00:00","value":"3"}]"""
            "/subjects/2/marks/" in path -> """[{"id":15,"date":"2026-11-30T00:00:00","value":"3","mood":null}]"""
            "/schedules?" in path -> if ("startDate=2026-12-01" in path || "endDate=2026-12-01" in path) scheduleBody
                else """{"days":[]}"""
            "/homeworks?" in path ->
                """{"works":[{"id":902,"lesson":700,"subjectId":2,"text":"Параграф 3"},
                    {"id":900,"lesson":500,"subjectId":1,"text":"№ 5","targetDate":"2026-12-03T00:00:00"}],
                    "lessons":[{"id":700,"date":"2026-11-27T00:00:00"}]}"""
            "/lesson-log-entries?" in path ->
                """[{"lesson":501,"status":"Ill"},{"lesson_str":"600","status":"Absent"},
                    {"lesson":601,"status":"Attend"}]"""
            path == "lessons/600" ->
                """{"id":600,"date":"2026-10-05T00:00:00","number":3,"subject":{"id":3,"name":"Без оценок"}}"""
            else -> "[]"
        }
    }

    @Test
    fun buildsProfileMarksAndPassMarks() {
        val diary = DnevnikRuApi.loadDiary(today, get = fakeServer())
        assertTrue(diary.warnings.toString(), diary.warnings.isEmpty())
        assertEquals("8А", diary.profile.className)
        assertEquals(8, diary.profile.classLevelId)
        val algebra = diary.subjects.first { it.subject == "Алгебра" }
        assertEquals(listOf("5-", "Зачёт", "3", "4"), algebra.marks.map { it.rawValue })
        assertEquals(4.0, algebra.averageMark, 0.001)
    }

    @Test
    fun absencesAppearInMarksButNotInAverage() {
        val diary = DnevnikRuApi.loadDiary(today, get = fakeServer())
        val physics = diary.subjects.first { it.subject == "Физика" }
        assertEquals(listOf("3", "Б"), physics.marks.map { it.rawValue }.sortedBy { it != "3" })
        assertEquals(3.0, physics.getEffectiveAverage(true), 0.001)
        val onlyAbsence = diary.subjects.first { it.subject == "Без оценок" }
        assertEquals("Н", onlyAbsence.marks.single().rawValue)
        assertEquals(0.0, onlyAbsence.getEffectiveAverage(false), 0.001)
        val attendance = diary.attendance!!
        assertEquals(2, attendance.totalAbsenceLessons)
        assertEquals(1, attendance.excusedAbsences)
        assertEquals(1, attendance.unexcusedAbsences)
        assertEquals(listOf("2026-12-01", "2026-10-05"), attendance.days.map { it.rawDate })
    }

    @Test
    fun buildsScheduleAndHomework() {
        val diary = DnevnikRuApi.loadDiary(today, get = fakeServer())
        val lessons = diary.schedule!!.getValue("2026-12-01")
        assertEquals(listOf("Алгебра", "Физика"), lessons.map { it.subject })
        val first = lessons.first()
        assertEquals("08:30", first.startTime)
        assertEquals("09:15", first.endTime)
        assertEquals("12", first.room)
        assertEquals("Учитель У.У.", first.teacherName)
        assertEquals("№ 5", first.homework)
        assertEquals("5-", first.rawMark)
        assertEquals(AttendanceType.PRESENT, first.attendanceStatus)
        assertEquals(AttendanceType.ABSENT_ILLNESS, lessons[1].attendanceStatus)
        val homework = diary.homework!!
        assertEquals(listOf("900", "902"), homework.map { it.id })
        assertEquals("2026-12-03", homework[0].rawDueDate)
        assertEquals("2026-11-27", homework[1].rawDueDate)
    }

    @Test
    fun failedOptionalSectionsDoNotBreakMarks() {
        val diary = DnevnikRuApi.loadDiary(today, get = fakeServer(fail = {
            "/schedules?" in it || "/homeworks?" in it || "/lesson-log-entries?" in it
        }))
        assertNull(diary.schedule)
        assertNull(diary.homework)
        assertNull(diary.attendance)
        assertEquals(3, diary.warnings.size)
        assertTrue(diary.warnings.first().contains("403 apiRequestAccessDenied"))
        assertTrue(diary.subjects.isNotEmpty())
    }

    @Test
    fun parentAccountRequestsDiaryForTheChild() {
        val server = fakeServer()
        val requested = mutableListOf<String>()
        val diary = DnevnikRuApi.loadDiary(today) { path ->
            requested += path
            when {
                path == "users/me/context" ->
                    """{"personId":100,"firstName":"Мария","lastName":"Мамина",
                        "roles":["EduParent"],
                        "schools":[{"id":55,"name":"Школа"}],
                        "eduGroups":[{"id_str":"2000000000000000002","id":1,"name":"8А"}],
                        "children":[{"personId":300}]}"""
                path == "persons/300" ->
                    """{"id":300,"firstName":"Анна","lastName":"Дочкина"}"""
                else -> server(path)
            }
        }
        // Учебные запросы идут от лица ребёнка, а не самого родителя
        assertTrue(requested.none { it.startsWith("persons/100/") })
        assertTrue(requested.any { it.startsWith("persons/300/subjects/1/marks/") })
        assertTrue(requested.any { it == "persons/300" })
        // Имя и фото берутся с карточки ребёнка, а не из context родителя
        assertEquals("Анна", diary.profile.firstName)
        assertEquals("Дочкина", diary.profile.lastName)
        assertEquals("8А", diary.profile.className)
        assertTrue(diary.warnings.toString(), diary.warnings.isEmpty())
    }

    @Test
    fun childIdIsTakenFromUsersMeChildrenWhenContextHasNone() {
        val server = fakeServer()
        val requested = mutableListOf<String>()
        val diary = DnevnikRuApi.loadDiary(today) { path ->
            requested += path
            when {
                path == "users/me/context" ->
                    """{"personId":100,"roles":["EduParent"],
                        "schools":[{"id":55,"name":"Школа"}],
                        "eduGroups":[{"id_str":"2000000000000000002","id":1,"name":"8А"}]}"""
                path == "users/me/children" ->
                    """[{"person":300,"name":"Сын"}]"""
                path == "persons/300" ->
                    """{"id":300,"firstName":"Анна","lastName":"Дочкина"}"""
                else -> server(path)
            }
        }
        assertTrue(requested.any { it == "users/me/children" })
        assertTrue(requested.none { it.startsWith("persons/100/") })
        assertTrue(requested.any { it.startsWith("persons/300/subjects/1/marks/") })
        assertTrue(diary.warnings.toString(), diary.warnings.isEmpty())
    }

    @Test
    fun studentAccountKeepsOwnPersonId() {
        val server = fakeServer()
        val requested = mutableListOf<String>()
        DnevnikRuApi.loadDiary(today) { path ->
            requested += path
            if (path == "users/me/context") {
                server(path).replace(
                    "\"personId\":100,", "\"personId\":100,\"roles\":[\"EduStudent\"],"
                )
            } else server(path)
        }
        // Ученику не запрашиваем детей — его personId уже подходит
        assertFalse(requested.any { it == "users/me/children" })
        assertTrue(requested.any { it.startsWith("persons/100/") })
    }

    @Test
    fun wrappedLessonLogFormatIsUnwrapped() {
        val server = fakeServer()
        val requested = mutableListOf<String>()
        val diary = DnevnikRuApi.loadDiary(today) { path ->
            requested += path
            if ("/lesson-log-entries?" in path) {
                """{"logEntries":[{"lesson":501,"status":"Ill"},{"lesson_str":"600","status":"Absent"}],
                    "lessons":[{"id":600,"date":"2026-10-05T00:00:00","number":3,
                        "subject":{"id":3,"name":"Без оценок"}}]}"""
            } else server(path)
        }
        assertTrue(diary.warnings.toString(), diary.warnings.isEmpty())
        assertEquals(2, diary.attendance!!.totalAbsenceLessons)
        assertEquals(1, diary.attendance.excusedAbsences)
        assertEquals(1, diary.attendance.unexcusedAbsences)
        assertEquals(listOf("2026-12-01", "2026-10-05"), diary.attendance.days.map { it.rawDate })
        // Урок из ответа взят из кеша, без отдельного запроса lessons/600
        assertFalse(requested.any { it == "lessons/600" })
    }

    @Test
    fun unexpectedScheduleFormatIsReported() {
        val server = fakeServer()
        val diary = DnevnikRuApi.loadDiary(today) { if ("/schedules?" in it) "{}" else server(it) }
        assertNull(diary.schedule)
        assertTrue(diary.warnings.any { it.startsWith("Расписание") })
    }

    @Test
    fun recentMarksCoverFourteenDaysNewestFirst() {
        val diary = DnevnikRuApi.loadDiary(today, get = fakeServer())
        // 18 ноября входит в 14 дней, 17 ноября уже нет; пропуски не включаются
        assertEquals(listOf("15", "12", "13"), DnevnikRuApi.recentMarks(diary.subjects, today).map { it.id })
    }

    @Test
    fun onlyFivePointMarksAreNumeric() {
        assertEquals(listOf(5, 4, 0, 0), listOf("5", "4+", "10", "Н").map(DnevnikRuApi::numericValue))
    }

    @Test
    fun missingScopeRequiresNewLogin() {
        val body = """{"type":"outOfAuthScope"}"""
        assertTrue(DnevnikRuHttpException(403, body).needsLogin)
        assertFalse(DnevnikRuHttpException(500, "").needsLogin)
        assertTrue("FriendsAndRelatives" in DnevnikRuApi.AUTH_URL)
    }

    @Test(expected = IllegalStateException::class)
    fun accountWithoutClassIsReported() {
        DnevnikRuApi.loadDiary(today) { """{"personId":1,"eduGroups":[]}""" }
    }

    @Test
    fun finalGradesAreMatchedToPeriodsAndYear() {
        val server = fakeServer()
        val diary = DnevnikRuApi.loadDiary(today) { path ->
            when {
                path.endsWith("/reporting-periods") ->
                    """[{"number":1,"type":"Quarter","start":"2026-11-05T00:00:00","finish":"2026-12-29T00:00:00"},
                        {"number":0,"type":"Quarter","start":"2026-09-01T00:00:00","finish":"2026-10-25T00:00:00"},
                        {"number":0,"type":"Quarter","start":"2025-09-01T00:00:00","finish":"2025-10-25T00:00:00"}]"""
                path.endsWith("/allfinalmarks") ->
                    """{"works":[{"id":1,"subjectId":1,"periodType":"Quarter","periodNumber":0},
                            {"id":2,"subjectId":1,"periodType":"Year","periodNumber":0},
                            {"id":3,"subjectId":2,"periodType":"Quarter","periodNumber":7}],
                        "marks":[{"work":1,"person":100,"value":"4"},{"work":2,"person":100,"value":"5"},
                            {"work":3,"person":100,"value":"3"},{"work":1,"person":999,"value":"2"}]}"""
                else -> server(path)
            }
        }
        assertTrue(diary.warnings.toString(), diary.warnings.isEmpty())
        val algebra = diary.subjects.first { it.subject == "Алгебра" }
        assertEquals(listOf("1 четверть", "2 четверть"), algebra.periods.map { it.title })
        assertEquals(listOf("4", null), algebra.periods.map { it.fixedValue })
        assertEquals("5", algebra.finalMark)
        // Период с незнакомым номером не угадываем
        val physics = diary.subjects.first { it.subject == "Физика" }
        assertNull(physics.finalMark)
        assertTrue(physics.periods.all { it.fixedValue == null })
    }

    @Test
    fun unknownFinalGradeFormatIsReportedWithFieldNames() {
        val server = fakeServer()
        val diary = DnevnikRuApi.loadDiary(today) { path ->
            if (path.endsWith("/allfinalmarks")) """{"items":[]}""" else server(path)
        }
        assertTrue(diary.warnings.single(), "items" in diary.warnings.single())
        assertTrue(diary.subjects.isNotEmpty())
    }

    @Test
    fun nameAndPhotoComeFromOwnPersonCard() {
        val server = fakeServer()
        val requested = mutableListOf<String>()
        val diary = DnevnikRuApi.loadDiary(today) { path ->
            requested += path
            when (path) {
                "users/me/context" -> server(path).replace("\"firstName\":\"Тест\",\"lastName\":\"Ученик\",", "")
                "persons/100" -> """{"id":100,"firstName":"Анна","lastName":"Проверкина"}"""
                "users/me" -> """{"id":5,"photoMedium":"http://static.example/a.jpg"}"""
                else -> server(path)
            }
        }
        assertEquals("Анна", diary.profile.firstName)
        assertEquals("Проверкина", diary.profile.lastName)
        assertEquals("https://static.example/a.jpg", diary.profile.avatarUrl)
        // Карточки других людей не запрашиваются
        assertEquals(listOf("persons/100"), requested.filter { Regex("persons/\\d+").matches(it) })
    }

    @Test
    fun rejectedLessonLogRequestFallsBackToOtherForms() {
        val server = fakeServer()
        val diary = DnevnikRuApi.loadDiary(today) { path ->
            if ("/lesson-log-entries?" in path && "T00:00:00" in path) {
                throw DnevnikRuHttpException(400, """{"type":"invalidRequest"}""")
            }
            server(path)
        }
        assertTrue(diary.warnings.toString(), diary.warnings.isEmpty())
        assertEquals(2, diary.attendance!!.totalAbsenceLessons)
    }

    @Test
    fun scheduleProvidesAbsencesWhenLessonLogIsUnavailable() {
        val server = fakeServer()
        val diary = DnevnikRuApi.loadDiary(today) { path ->
            if ("lesson-log-entries" in path) {
                throw DnevnikRuHttpException(400, """{"type":"invalidRequest","description":"bad date"}""")
            }
            server(path)
        }
        assertEquals(1, diary.attendance!!.totalAbsenceLessons)
        assertTrue(diary.warnings.any { "bad date" in it })
        assertTrue(diary.warnings.any { "две недели" in it })
    }

    @Test
    fun ivanovoShowsOnlyWorkingTabs() {
        val ivanovo = RegionRegistry.findById(37)
        assertTrue(ivanovo.isDnevnikRu)
        assertEquals(
            listOf(
                MainTab.DASHBOARD, MainTab.SCHEDULE, MainTab.HOMEWORK, MainTab.MARKS,
                MainTab.ATTENDANCE, MainTab.SETTINGS, MainTab.AUTH
            ),
            MainTab.values().filter { it.isAvailableIn(ivanovo) }
        )
        assertTrue(MainTab.values().all { it.isAvailableIn(RegionRegistry.MOSCOW) })
    }
}
