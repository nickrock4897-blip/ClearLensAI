package com.nickrock.trifinder.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

private val Context.triDataStore by preferencesDataStore(name = "tri_finder_settings")

data class UsernameLookup(
    val username: String,
    val accountExists: Boolean,
    val userId: String?,
    val checkedAt: Long
)

class LookupException(message: String) : IOException(message)

class FinderRepository(context: Context) {
    private val appContext = context.applicationContext
    private val cursorKey = intPreferencesKey("alphabet_cursor")
    private val client = OkHttpClient.Builder()
        .callTimeout(20, TimeUnit.SECONDS)
        .connectTimeout(10, TimeUnit.SECONDS)
        .build()

    val cursorFlow = appContext.triDataStore.data.map { prefs ->
        (prefs[cursorKey] ?: 0).coerceIn(0, 26 * 26 * 26)
    }

    suspend fun getCursor(): Int = cursorFlow.first()

    suspend fun saveCursor(cursor: Int) {
        appContext.triDataStore.edit { prefs ->
            prefs[cursorKey] = cursor.coerceIn(0, 26 * 26 * 26)
        }
    }

    suspend fun lookup(username: String): UsernameLookup = withContext(Dispatchers.IO) {
        require(username.matches(Regex("^[a-z]{3}$"))) {
            "Ein Username muss genau drei Buchstaben von A bis Z enthalten."
        }

        val payload = JSONObject()
            .put("usernames", JSONArray().put(username))
            .put("excludeBannedUsers", false)
            .toString()
        val body = payload.toRequestBody("application/json; charset=utf-8".toMediaType())
        val request = Request.Builder()
            .url("https://users.roblox.com/v1/usernames/users")
            .header("Accept", "application/json")
            .post(body)
            .build()

        client.newCall(request).execute().use { response ->
            if (response.code == 429) {
                val retry = response.header("Retry-After")
                throw LookupException(
                    if (retry != null) "Roblox hat das Limit erreicht. Bitte mindestens ${retry} Sekunden warten."
                    else "Roblox hat das Anfrage-Limit erreicht. Die Suche wurde sicher pausiert."
                )
            }
            if (response.code >= 500) {
                throw LookupException("Roblox ist vorübergehend nicht erreichbar (HTTP ${response.code}). Suche pausiert.")
            }
            if (!response.isSuccessful) {
                throw LookupException("Roblox-Abfrage fehlgeschlagen (HTTP ${response.code}). Suche pausiert.")
            }

            val json = try {
                JSONObject(response.body?.string().orEmpty())
            } catch (_: Exception) {
                throw LookupException("Roblox hat eine unlesbare Antwort gesendet. Suche pausiert.")
            }
            val rows = json.optJSONArray("data") ?: JSONArray()
            var foundId: String? = null
            var exists = false
            for (i in 0 until rows.length()) {
                val row = rows.optJSONObject(i) ?: continue
                if (row.optString("requestedUsername").equals(username, ignoreCase = true)) {
                    exists = true
                    foundId = row.optLong("id").takeIf { it > 0L }?.toString()
                    break
                }
            }
            UsernameLookup(username, exists, foundId, System.currentTimeMillis())
        }
    }

    companion object {
        const val TOTAL_COMBINATIONS = 17_576
        const val MIN_INTERVAL_MS = 2_500L
        const val MAX_REQUESTS_PER_RUN = 100

        fun usernameAt(index: Int): String {
            require(index in 0 until TOTAL_COMBINATIONS)
            val a = index / 676
            val b = (index % 676) / 26
            val c = index % 26
            return charArrayOf(
                ('a'.code + a).toChar(),
                ('a'.code + b).toChar(),
                ('a'.code + c).toChar()
            ).concatToString()
        }
    }
}
