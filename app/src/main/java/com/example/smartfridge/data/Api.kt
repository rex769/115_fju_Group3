package com.example.smartfridge.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

/** 伺服器回傳的錯誤（4xx/5xx）。網路斷線則是 IOException。 */
class ApiException(val status: Int, val code: String, message: String, val body: String = "") : Exception(message)

class Api(private val prefs: Prefs) {
    val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; coerceInputValues = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS) // 拍照辨識比較久
        .build()
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    suspend fun call(
        method: String,
        path: String,
        body: String? = null,
        idempotencyKey: String? = null,
        baseUrl: String = prefs.now.serverUrl,
        token: String? = prefs.now.token,
    ): String = withContext(Dispatchers.IO) {
        val url = baseUrl.trim().trimEnd('/') + path
        val reqBody = body?.toRequestBody(jsonType) ?: if (method in setOf("POST", "PUT", "PATCH")) "{}".toRequestBody(jsonType) else null
        val req = try {
            Request.Builder().url(url).method(method, reqBody).apply {
                token?.let { header("Authorization", "Bearer $it") }
                idempotencyKey?.let { header("Idempotency-Key", it) }
            }.build()
        } catch (e: IllegalArgumentException) {
            throw ApiException(0, "bad_url", "伺服器位址格式不正確")
        }
        client.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (resp.isSuccessful) return@withContext text
            val err = runCatching { json.decodeFromString<ErrorBody>(text) }.getOrNull()
            throw ApiException(
                resp.code,
                err?.error?.ifBlank { null } ?: "http_${resp.code}",
                err?.message?.ifBlank { null } ?: "伺服器錯誤（${resp.code}）",
                text,
            )
        }
    }

    suspend inline fun <reified T> get(path: String): T = json.decodeFromString(call("GET", path))
    suspend inline fun <reified B, reified T> send(method: String, path: String, body: B, key: String? = null): T =
        json.decodeFromString(call(method, path, json.encodeToString(body), key))
}

fun Throwable.isOffline() = this is IOException
