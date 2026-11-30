package ru.mesh.expressive.data.remote

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.time.LocalDate

data class DnevnikRuMark(val date: String, val subject: String, val value: String)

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

    /** id_str сохраняет длинные идентификаторы без потерь. */
    private fun JsonObject.id(): String = string("id_str").ifEmpty { string("id") }

    /** Оценки за последние 30 дней, новые сверху. [get] получает путь относительно /v2/. */
    fun recentMarks(
        today: LocalDate,
        pause: () -> Unit = {},
        get: (String) -> String
    ): List<DnevnikRuMark> {
        val context = JsonParser.parseString(get("users/me/context")).asJsonObject
        val personId = context.string("personId")
        val group = context.getAsJsonArray("eduGroups")?.firstOrNull()?.asJsonObject
        check(personId.isNotEmpty() && group != null) {
            "В аккаунте нет класса. Нужен аккаунт ученика."
        }
        val from = today.minusDays(30)
        val subjects = JsonParser.parseString(get("edu-groups/${group.id()}/subjects")).asJsonArray
        return subjects.flatMap { element ->
            val subject = element.asJsonObject
            pause()
            val body = get("persons/$personId/subjects/${subject.id()}/marks/$from/$today")
            JsonParser.parseString(body).asJsonArray.map {
                val mark = it.asJsonObject
                DnevnikRuMark(mark.string("date"), subject.string("name"), mark.string("value"))
            }
        }.sortedByDescending { it.date }
    }
}
