package com.azlan.soundmark

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class SongInfo(val title: String, val artist: String) {
    /** Reject generic page labels such as "Instagram" or "Audio on Instagram". */
    val isValid: Boolean
        get() {
            val t = title.trim()
            if (t.isBlank()) return false
            return t.lowercase() !in GENERIC_TITLES
        }

    companion object {
        private val GENERIC_TITLES = setOf(
            "instagram",
            "audio",
            "audio on instagram",
            "instagram reels",
            "reels",
            "reel",
            "original audio",
            "original sound",
            "sound",
            "music",
            "check out",
            "video",
            "post",
            "discover the most recent and top videos on instagram"
        )
    }
}

object LinkResolver {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    /** True for reel/post video shares, but not for direct audio-page links. */
    fun isReelUrl(text: String): Boolean {
        val url = extractFirstUrl(text)?.lowercase() ?: return false
        if (url.contains("/reels/audio/")) return false
        return Regex("(?:^|/)(?:reel|reels|p|tv|stories)/", RegexOption.IGNORE_CASE)
            .containsMatchIn(url)
    }

    /**
     * Resolution order:
     *  1) IGramAPI (needs a key entered in the app's Settings) — reliable.
     *     The audio endpoint also accepts reel URLs and resolves the track used in them.
     *  2) Parse the shared text itself — only for non-reel shares.
     *  3) Otherwise return blanks so the user types the name manually.
     */
    suspend fun resolve(sharedText: String, apiKey: String): SongInfo = withContext(Dispatchers.IO) {
        val url = extractFirstUrl(sharedText)

        if (apiKey.isNotBlank() && url != null) {
            val fromApi = resolveViaApi(url, apiKey)
            if (fromApi.isValid) return@withContext fromApi
        }

        // Reel captions are unreliable for song names — never guess from them.
        if (url != null && isReelUrl(url)) return@withContext SongInfo("", "")

        val fromText = parseFromSharedText(sharedText)
        if (fromText.isValid) return@withContext fromText

        SongInfo("", "")
    }

    private fun resolveViaApi(url: String, apiKey: String): SongInfo {
        return try {
            val encoded = URLEncoder.encode(url, "UTF-8")
            val request = Request.Builder()
                .url("https://api.igramapi.com/v1/audio?url=$encoded")
                .header("Authorization", "Bearer ${apiKey.trim()}")
                .header("Accept", "application/json")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return SongInfo("", "")
                val body = response.body?.string() ?: return SongInfo("", "")
                val json = JSONObject(body)

                val title = json.optString("title", "")
                val artistObj = json.optJSONObject("artist")
                val artist = artistObj?.optString("full_name", "").orEmpty()
                    .ifBlank { artistObj?.optString("username", "").orEmpty() }
                    .ifBlank { json.optString("artist", "") }

                SongInfo(singleLine(title), singleLine(artist))
            }
        } catch (e: Exception) {
            SongInfo("", "")
        }
    }

    private fun parseFromSharedText(text: String): SongInfo {
        val clean = text
            .replace(Regex("https?://[^\\s<>\"']+", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("(?i)check out|instagram|watch the latest|reels?|audio|share"), " ")
            .trim()
            .trim('"', '\'', '-', ' ', '\n')

        if (clean.isBlank()) return SongInfo("", "")

        val dash = Regex("\\s+[-–—]\\s+").split(clean)
        if (dash.size >= 2 && dash[0].length <= 80) {
            return SongInfo(singleLine(dash[0]), singleLine(dash.drop(1).joinToString(" - ")))
        }
        val by = Regex("(?i)\\s+by\\s+").split(clean)
        if (by.size >= 2 && by[0].length <= 80) {
            return SongInfo(singleLine(by[0]), singleLine(by.drop(1).joinToString(" by ")))
        }
        return SongInfo("", "")
    }

    private fun extractFirstUrl(text: String): String? {
        val regex = Regex("https?://[^\\s<>\"']+", RegexOption.IGNORE_CASE)
        return regex.find(text)?.value?.trimEnd('.', ',', ')', ']')
    }

    private fun singleLine(value: String): String =
        value.trim().replace(Regex("\\s+"), " ")
}
