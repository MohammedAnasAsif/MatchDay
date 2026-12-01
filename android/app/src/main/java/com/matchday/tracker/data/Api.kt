package com.matchday.tracker.data

import com.matchday.tracker.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class ApiException(message: String) : Exception(message)

/** Client for the Matchday Tracker API (worker/). */
object Api {
    val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        explicitNulls = false
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private val base = BuildConfig.API_BASE_URL.trimEnd('/')

    private suspend fun <T> get(path: String, serializer: KSerializer<T>): T {
        val request = Request.Builder().url(base + path).build()
        val response = try {
            client.newCall(request).await()
        } catch (e: IOException) {
            throw ApiException("Can't reach the Matchday Tracker API. Check your connection and try again.")
        }
        return withContext(Dispatchers.Default) {
            response.use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    val message = runCatching { json.parseToJsonElement(body).jsonObject["error"]?.jsonPrimitive?.content }.getOrNull()
                    throw ApiException(message ?: "Request failed (${res.code})")
                }
                try {
                    json.decodeFromString(serializer, body)
                } catch (e: Exception) {
                    throw ApiException("The API sent data this app doesn't understand. Is the app up to date?")
                }
            }
        }
    }

    /** The user's UTC offset in minutes on [date] (handles daylight saving). */
    fun tzOffset(date: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Int =
        zone.rules.getOffset(date.atTime(12, 0).atZone(zone).toInstant()).totalSeconds / 60

    suspend fun matches(date: LocalDate) = get("/api/matches?date=$date&tz=${tzOffset(date)}", MatchesResponse.serializer())
    suspend fun live() = get("/api/live", LiveResponse.serializer())
    suspend fun match(id: Long) = get("/api/matches/$id", MatchResponse.serializer())
    suspend fun standings(code: String) = get("/api/competitions/$code/standings", StandingsResponse.serializer())
    suspend fun competitions() = get("/api/competitions", CompetitionsResponse.serializer())
}

private suspend fun Call.await(): Response = suspendCancellableCoroutine { cont ->
    enqueue(object : Callback {
        override fun onResponse(call: Call, response: Response) = cont.resume(response)
        override fun onFailure(call: Call, e: IOException) {
            if (!cont.isCancelled) cont.resumeWithException(e)
        }
    })
    cont.invokeOnCancellation { runCatching { cancel() } }
}
