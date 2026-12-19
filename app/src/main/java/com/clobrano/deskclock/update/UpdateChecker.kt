package com.clobrano.deskclock.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** A published GitHub release of the app. */
data class ReleaseInfo(
    val version: String,
    val tag: String,
    val pageUrl: String,
    val apkUrl: String?,
    val apkSize: Long,
)

/**
 * Checks this app's GitHub releases for a newer version and downloads its APK.
 * Only talks to GitHub; nothing about the phone or the calendar is sent.
 */
class UpdateChecker(private val repo: String = REPO) {

    suspend fun latest(): ReleaseInfo = withContext(Dispatchers.IO) {
        parseRelease(get("https://api.github.com/repos/$repo/releases/latest"))
    }

    /** Downloads [url] to [target], reporting progress from 0 to 1 when the size is known. */
    suspend fun download(url: String, target: File, onProgress: (Float) -> Unit) = withContext(Dispatchers.IO) {
        target.parentFile?.mkdirs()
        val partial = File(target.path + ".part")
        val conn = open(url)
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw IOException("Download failed: HTTP $code")
            val total = conn.contentLengthLong
            conn.inputStream.use { input ->
                partial.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        output.write(buffer, 0, n)
                        done += n
                        if (total > 0) onProgress(done.toFloat() / total)
                    }
                }
            }
            if (!partial.renameTo(target)) throw IOException("Could not save the update")
        } finally {
            conn.disconnect()
            partial.delete()
        }
    }

    private fun get(url: String): String {
        val conn = open(url)
        try {
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            val code = conn.responseCode
            if (code == 404) throw IOException("No releases published yet")
            if (code !in 200..299) throw IOException("GitHub returned HTTP $code")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "deskclock-android")
        }

    companion object {
        const val REPO = "clobrano/deskclock"

        fun parseRelease(json: String): ReleaseInfo {
            val o = JSONObject(json)
            val tag = o.getString("tag_name")
            val assets = o.optJSONArray("assets")
            var apkUrl: String? = null
            var apkSize = 0L
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val a = assets.getJSONObject(i)
                    if (a.optString("name").endsWith(".apk")) {
                        apkUrl = a.optString("browser_download_url").ifEmpty { null }
                        apkSize = a.optLong("size")
                        break
                    }
                }
            }
            return ReleaseInfo(
                version = tag.removePrefix("v").removePrefix("V"),
                tag = tag,
                pageUrl = o.optString("html_url"),
                apkUrl = apkUrl,
                apkSize = apkSize,
            )
        }

        /**
         * Whether [remote] is a newer version than [current], comparing dot-separated numbers
         * ("0.10.0" > "0.9.2"). Anything after a "-" or "+" is ignored.
         */
        fun isNewer(remote: String, current: String): Boolean {
            val r = numbers(remote)
            val c = numbers(current)
            for (i in 0 until maxOf(r.size, c.size)) {
                val a = r.getOrElse(i) { 0 }
                val b = c.getOrElse(i) { 0 }
                if (a != b) return a > b
            }
            return false
        }

        private fun numbers(version: String): List<Int> =
            version.trim().removePrefix("v").substringBefore('-').substringBefore('+')
                .split('.').map { part -> part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }
    }
}
