package com.clobrano.deskclock.tasks

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate

data class TaskList(val id: String, val title: String)

data class TaskItem(
    val id: String,
    val title: String,
    val due: LocalDate,
    val listTitle: String,
) {
    fun isOverdue(today: LocalDate) = due.isBefore(today)
}

/** Thrown when the user needs to sign in (again) before tasks can be read. */
class SignInRequiredException(val pendingIntent: PendingIntent?) : Exception("Google sign-in required")

/**
 * Reads Google Tasks through the Tasks REST API. Android's calendar database does not include
 * tasks, so this is the only part of the app that uses the network.
 */
class TasksRepository(context: Context) {
    private val appContext = context.applicationContext
    private val authClient = Identity.getAuthorizationClient(appContext)

    private val request: AuthorizationRequest = AuthorizationRequest.builder()
        .setRequestedScopes(listOf(Scope(TASKS_SCOPE)))
        .build()

    /**
     * Starts authorization. Returns a token right away if access was already granted, otherwise
     * throws [SignInRequiredException] carrying the consent screen to launch.
     */
    suspend fun authorize(): String {
        val result = authClient.authorize(request).await()
        return tokenOf(result)
    }

    /** Completes authorization from the consent screen's result intent. */
    fun completeAuthorization(data: Intent?): String =
        tokenOf(authClient.getAuthorizationResultFromIntent(data))

    private fun tokenOf(result: AuthorizationResult): String {
        if (result.hasResolution()) throw SignInRequiredException(result.pendingIntent)
        return result.accessToken ?: throw SignInRequiredException(null)
    }

    suspend fun taskLists(): List<TaskList> = withToken { token ->
        val lists = mutableListOf<TaskList>()
        paged("$API/users/@me/lists?maxResults=100", token) { item ->
            lists += TaskList(item.getString("id"), item.optString("title", "(untitled)"))
        }
        lists
    }

    /** Open tasks due today or earlier, from the given lists (null = every list). */
    suspend fun dueTasks(today: LocalDate, listIds: Set<String>?): List<TaskItem> = withToken { token ->
        val lists = mutableListOf<TaskList>()
        paged("$API/users/@me/lists?maxResults=100", token) { item ->
            lists += TaskList(item.getString("id"), item.optString("title", "(untitled)"))
        }
        val chosen = if (listIds == null) lists else lists.filter { it.id in listIds }
        // Due dates are date-only, stored as UTC midnight.
        val dueMax = URLEncoder.encode("${today}T23:59:59.000Z", "UTF-8")
        val tasks = mutableListOf<TaskItem>()
        for (list in chosen) {
            val id = URLEncoder.encode(list.id, "UTF-8")
            paged(
                "$API/lists/$id/tasks?showCompleted=false&showHidden=false&maxResults=100&dueMax=$dueMax",
                token,
            ) { item ->
                val dueText = item.optString("due", "")
                if (dueText.length < 10 || item.optString("status") == "completed") return@paged
                val due = runCatching { LocalDate.parse(dueText.substring(0, 10)) }.getOrNull() ?: return@paged
                if (due.isAfter(today)) return@paged
                val title = item.optString("title", "").trim()
                if (title.isEmpty()) return@paged
                tasks += TaskItem(item.getString("id"), title, due, list.title)
            }
        }
        tasks.sortedWith(compareBy({ it.due }, { it.title.lowercase() }))
    }

    private suspend fun <T> withToken(block: (String) -> T): T {
        val token = authorize()
        return withContext(Dispatchers.IO) {
            try {
                block(token)
            } catch (e: UnauthorizedException) {
                // The cached token expired or was revoked: drop it and try once more.
                runCatching { GoogleAuthUtil.clearToken(appContext, token) }
                    .onFailure { Log.w(TAG, "clearToken failed", it) }
                val fresh = authClient.authorize(request).await().let(::tokenOf)
                block(fresh)
            }
        }
    }

    private fun paged(baseUrl: String, token: String, onItem: (JSONObject) -> Unit) {
        var pageToken: String? = null
        do {
            val url = if (pageToken == null) baseUrl
            else "$baseUrl&pageToken=${URLEncoder.encode(pageToken, "UTF-8")}"
            val json = get(url, token)
            val items = json.optJSONArray("items")
            if (items != null) for (i in 0 until items.length()) onItem(items.getJSONObject(i))
            pageToken = json.optString("nextPageToken").takeIf { it.isNotEmpty() }
        } while (pageToken != null)
    }

    private fun get(url: String, token: String): JSONObject {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 15_000
            conn.readTimeout = 15_000
            conn.setRequestProperty("Authorization", "Bearer $token")
            conn.setRequestProperty("Accept", "application/json")
            val code = conn.responseCode
            if (code == 401) throw UnauthorizedException()
            if (code !in 200..299) {
                val body = conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                throw IOException("Google Tasks API returned $code: ${body.take(300)}")
            }
            return JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        } finally {
            conn.disconnect()
        }
    }

    private class UnauthorizedException : IOException("Unauthorized")

    private companion object {
        const val TAG = "TasksRepository"
        const val API = "https://tasks.googleapis.com/tasks/v1"
        const val TASKS_SCOPE = "https://www.googleapis.com/auth/tasks.readonly"
    }
}
