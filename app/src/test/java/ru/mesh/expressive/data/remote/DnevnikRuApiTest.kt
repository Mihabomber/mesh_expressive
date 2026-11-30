package ru.mesh.expressive.data.remote

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

/** Ответы сервера здесь поддельные: проверяется только логика приложения. */
class DnevnikRuApiTest {
    private val today = LocalDate.of(2026, 11, 30)

    private fun fakeServer(paths: MutableList<String> = mutableListOf()): (String) -> String = { path ->
        paths += path
        when {
            path == "users/me/context" ->
                """{"personId":1000000000001,"firstName":"Тест","lastName":"Ученик",
                    "schools":[{"name":"Школа"}],
                    "eduGroups":[{"id_str":"2000000000000000002","id":1,"name":"8А"}]}"""
            path.endsWith("/subjects") ->
                """[{"id":2,"name":"Физика"},{"id":1,"name":"Алгебра"},{"id":3,"name":"Без оценок"}]"""
            "/subjects/1/" in path ->
                """[{"id":11,"date":"2026-09-10T00:00:00","value":"4"},
                    {"id":12,"date":"2026-11-20T00:00:00","value":"5-"},
                    {"id":13,"date":"2026-11-01T00:00:00","value":"Зач"}]"""
            "/subjects/2/" in path -> """[{"date":"2026-11-28T00:00:00","value":"3","mood":null}]"""
            else -> "[]"
        }
    }

    @Test
    fun buildsProfileAndSubjectsForMainScreens() {
        val diary = DnevnikRuApi.loadDiary(today, get = fakeServer())
        assertEquals("Тест", diary.profile.firstName)
        assertEquals("8А", diary.profile.className)
        assertEquals(8, diary.profile.classLevelId)
        assertEquals("Школа", diary.profile.schoolName)
        assertEquals(listOf("Алгебра", "Физика"), diary.subjects.map { it.subject })
        val algebra = diary.subjects.first()
        assertEquals(listOf("5-", "Зач", "4"), algebra.marks.map { it.rawValue })
        assertEquals(listOf("2026-11-20", "2026-11-01", "2026-09-10"), algebra.marks.map { it.date })
        assertEquals(4.5, algebra.averageMark, 0.001)
        assertEquals(4.5, algebra.getEffectiveAverage(true), 0.001)
        assertTrue(diary.subjects[1].marks.single().id.isNotEmpty())
    }

    @Test
    fun requestsWholeSchoolYearAndKeepsLongIds() {
        val paths = mutableListOf<String>()
        DnevnikRuApi.loadDiary(today, get = fakeServer(paths))
        assertEquals("edu-groups/2000000000000000002/subjects", paths[1])
        assertEquals("persons/1000000000001/subjects/2/marks/2026-09-01/2026-11-30", paths[2])

        paths.clear()
        DnevnikRuApi.loadDiary(LocalDate.of(2027, 3, 1), get = fakeServer(paths))
        assertTrue(paths[2].endsWith("/marks/2026-09-01/2027-03-01"))
    }

    @Test
    fun onlyFivePointMarksAreNumeric() {
        assertEquals(listOf(5, 4, 0, 0), listOf("5", "4+", "10", "Н").map(DnevnikRuApi::numericValue))
    }

    @Test
    fun missingScopeRequiresNewLogin() {
        val body = """{"type":"outOfAuthScope","description":"FriendsAndRelatives scope required for this request"}"""
        assertTrue(DnevnikRuHttpException(403, body).needsLogin)
        assertFalse(DnevnikRuHttpException(500, "").needsLogin)
        assertTrue("FriendsAndRelatives" in DnevnikRuApi.AUTH_URL)
    }

    @Test(expected = IllegalStateException::class)
    fun accountWithoutClassIsReported() {
        DnevnikRuApi.loadDiary(today) { """{"personId":1,"eduGroups":[]}""" }
    }

    @Test
    fun ivanovoUsesDnevnikRuWithoutMealCard() {
        val ivanovo = RegionRegistry.findById(37)
        assertTrue(ivanovo.isDnevnikRu)
        assertFalse(ivanovo.supportsMeals)
        assertTrue(RegionRegistry.MOSCOW.supportsMeals)
        assertEquals(1, RegionRegistry.PRESET_REGIONS.count { it.rgn == 37 })
    }
}
