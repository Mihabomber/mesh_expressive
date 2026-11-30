package ru.mesh.expressive.data.remote

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import ru.mesh.expressive.data.model.MarkItem
import ru.mesh.expressive.data.model.StudentProfile
import ru.mesh.expressive.data.model.SubjectSummary
import java.time.LocalDate

data class DnevnikRuDiary(val profile: StudentProfile, val subjects: List<SubjectSummary>)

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

    private fun JsonObject.string(name: String): String =
        get(name)?.takeUnless { it.isJsonNull }?.asString.orEmpty()

    private fun JsonObject.firstObject(name: String): JsonObject? =
        get(name)?.takeIf { it.isJsonArray }?.asJsonArray?.firstOrNull()?.asJsonObject

    /** id_str сохраняет длинные идентификаторы без потерь. */
    private fun JsonObject.id(): String = string("id_str").ifEmpty { string("id") }

    /** Профиль и оценки с начала учебного года. [get] получает путь относительно /v2/. */
    fun loadDiary(
        today: LocalDate,
        pause: () -> Unit = {},
        get: (String) -> String
    ): DnevnikRuDiary {
        val context = JsonParser.parseString(get("users/me/context")).asJsonObject
        val personId = context.string("personId")
        val group = context.firstObject("eduGroups")
        check(personId.isNotEmpty() && group != null) {
            "В аккаунте нет класса. Нужен аккаунт ученика."
        }
        val className = group.string("name")
        val profile = StudentProfile(
            id = personId,
            personId = personId.toLongOrNull() ?: 0L,
            classLevelId = className.takeWhile { it.isDigit() }.toIntOrNull() ?: 0,
            firstName = context.string("firstName"),
            lastName = context.string("lastName"),
            middleName = context.string("middleName"),
            className = className,
            schoolName = context.firstObject("schools")?.string("name").orEmpty()
        )

        val startYear = if (today.monthValue >= 9) today.year else today.year - 1
        val from = LocalDate.of(startYear, 9, 1)
        val subjects = JsonParser.parseString(get("edu-groups/${group.id()}/subjects")).asJsonArray
        val summaries = subjects.mapNotNull { element ->
            val subject = element.asJsonObject
            val name = subject.string("name")
            val subjectId = subject.id()
            val numericSubjectId = subjectId.toLongOrNull() ?: 0L
            pause()
            val body = get("persons/$personId/subjects/$subjectId/marks/$from/$today")
            val marks = JsonParser.parseString(body).asJsonArray.mapIndexed { index, item ->
                val mark = item.asJsonObject
                val raw = mark.string("value").trim()
                val date = mark.string("date")
                MarkItem(
                    id = mark.id().ifEmpty { "dnevnik_${subjectId}_${date}_$index" },
                    subject = name,
                    subjectId = numericSubjectId,
                    // Нечисловые отметки (зачёт и т. п.) не участвуют в среднем балле
                    value = numericValue(raw),
                    rawValue = raw,
                    date = date.take(10),
                    createdAt = date.ifEmpty { null }
                )
            }.sortedByDescending { it.createdAt }
            if (marks.isEmpty()) return@mapNotNull null
            val numbers = marks.map { it.value }.filter { it in 2..5 }
            SubjectSummary(
                subject = name,
                subjectId = numericSubjectId,
                averageMark = if (numbers.isEmpty()) 0.0 else numbers.average(),
                marks = marks,
                teacher = ""
            )
        }.sortedBy { it.subject }
        return DnevnikRuDiary(profile, summaries)
    }

    /** "5", "5-", "4+" считаются числом; "10", "Зач" и прочее дают 0. */
    internal fun numericValue(raw: String): Int =
        raw.trimEnd('+', '-').toIntOrNull()?.takeIf { it in 1..5 } ?: 0

    fun errorMessage(e: Throwable): String = when {
        e is DnevnikRuHttpException && e.needsLogin ->
            "Дневник.ру не дал доступ. Войдите заново и разрешите запрошенные права."
        e is DnevnikRuHttpException -> "Не удалось обновить оценки: ошибка Дневник.ру ${e.code}."
        e is java.io.IOException -> "Не удалось обновить оценки: нет связи с Дневник.ру."
        e is IllegalStateException && !e.message.isNullOrBlank() -> e.message!!
        else -> "Не удалось разобрать ответ Дневник.ру."
    }
}
