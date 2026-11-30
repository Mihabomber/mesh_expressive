package ru.mesh.expressive.data.remote

import okhttp3.OkHttpClient
import okhttp3.Request

class DnevnikRuClient {
    private val client = OkHttpClient()

    /** GET к api.dnevnik.ru; [path] задаётся относительно /v2/. */
    fun get(path: String, token: String): String {
        val request = Request.Builder()
            .url("https://api.dnevnik.ru/v2/$path")
            .header("Access-Token", token)
            .header("Accept", "application/json")
            .build()
        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw DnevnikRuHttpException(response.code, body)
            return body
        }
    }
}
