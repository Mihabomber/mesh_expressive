package ru.mesh.expressive.data.remote

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

/** Ответы сервера здесь поддельные: проверяется только логика приложения. */
class DnevnikRuApiTest {
    private val today = LocalDate.of(2026, 11, 30)

    @Test
    fun loadsMarksNewestFirstAndKeepsLongIds() {
        val paths = mutableListOf<String>()
        val marks = DnevnikRuApi.recentMarks(today) { path ->
            paths += path
            when {
                path == "users/me/context" ->
                    """{"personId":1000000000001,"eduGroups":[{"id_str":"2000000000000000002","id":1}]}"""
                path.endsWith("/subjects") -> """[{"id":1,"name":"Алгебра"},{"id":2,"name":"Физика"}]"""
                "/subjects/1/" in path -> """[{"date":"2026-11-10T00:00:00","value":"4"}]"""
                else -> """[{"date":"2026-11-28T00:00:00","value":"5"}]"""
            }
        }
        assertEquals(listOf("Физика", "Алгебра"), marks.map { it.subject })
        assertEquals(listOf("5", "4"), marks.map { it.value })
        assertEquals("edu-groups/2000000000000000002/subjects", paths[1])
        assertEquals("persons/1000000000001/subjects/1/marks/2026-10-31/2026-11-30", paths[2])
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
        DnevnikRuApi.recentMarks(today) { """{"personId":1,"eduGroups":[]}""" }
    }
}
