package com.azlan.soundmark

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class SongInfo(
    val title: String,
    val artist: String,
    /** Short explanation shown in the form when detection fails. */
    val detail: String = "",
    /** Temporary CDN artwork link, downloaded and stored while saving. */
    val thumbnailUrl: String = ""
) {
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

    private class ApiException(val status: Int, message: String) : Exception(message)

    /** True for reel/post video shares, but not for direct audio-page links. */
    fun isReelUrl(text: String): Boolean {
        val url = extractFirstUrl(text)?.lowercase() ?: return false
        if (url.contains("/reels/audio/")) return false
        return Regex("(?:^|/)(?:reel|reels|p|tv|stories)/", RegexOption.IGNORE_CASE)
            .containsMatchIn(url)
    }

    /**
     * Resolution order:
     *  1) Canonicalise the shared link with IGramAPI's free /v1/resolve endpoint.
     *  2) Look up the track with /v1/audio?url= (works for reel URLs too).
     *  3) If that finds nothing for a reel, try /v1/media?url= and read its audio object.
     *  4) Otherwise return blanks plus a readable explanation for the user.
     */
    suspend fun resolve(sharedText: String, apiKey: String): SongInfo = withContext(Dispatchers.IO) {
        val url = extractFirstUrl(sharedText)

        if (apiKey.isBlank()) {
            return@withContext SongInfo("", "", "Add your IGramAPI key in Settings to identify songs automatically.")
        }
        if (url == null) {
            return@withContext SongInfo("", "", "No Instagram link found in what you shared.")
        }

        val reel = isReelUrl(url)
        val result = lookup(url, apiKey, reel)
        if (result.isValid) return@withContext result

        if (result.detail.isNotBlank()) {
            return@withContext SongInfo("", "", result.detail)
        }

        if (reel) {
            return@withContext SongInfo("", "", "This reel has no identifiable song name. Type it below.")
        }

        val fromText = parseFromSharedText(sharedText)
        if (fromText.isValid) return@withContext fromText

        SongInfo("", "")
    }

    private fun lookup(url: String, apiKey: String, reel: Boolean): SongInfo {
        val cleanUrl = url.substringBefore("?")
        val originalAudio = "This reel uses original audio, not a named song. Type the name below."

        return try {
            // Free call: turns share links / short links into a canonical Instagram URL.
            // A 404 here is harmless — we still try the original link.
            val canonical = try {
                resolveCanonical(cleanUrl, apiKey)
            } catch (e: ApiException) {
                if (isFatal(e)) return SongInfo("", "", explain(e))
                null
            }

            val target = canonical ?: cleanUrl

            // A 404/422 from the audio endpoint does not mean the reel is unavailable.
            // Keep going and try the media endpoint below.
            var audioFailure: ApiException? = null
            val audio = try {
                audioLookup(target, apiKey)
            } catch (e: ApiException) {
                if (isFatal(e)) return SongInfo("", "", explain(e))
                audioFailure = e
                SongInfo("", "")
            }
            if (audio.isValid) return audio
            if (audio.title.isNotBlank() && !audio.isValid) return SongInfo("", "", originalAudio)

            if (reel) {
                val media = try {
                    mediaLookup(target, apiKey)
                } catch (e: ApiException) {
                    if (isFatal(e)) return SongInfo("", "", explain(e))
                    return SongInfo("", "", explain(e))
                }
                if (media.isValid) return media
                if (media.title.isNotBlank() && !media.isValid) return SongInfo("", "", originalAudio)

                return SongInfo(
                    "",
                    "",
                    "IGramAPI couldn't read this reel. It may be private, deleted, or restricted. Type the name below."
                )
            }

            if (audioFailure != null) return SongInfo("", "", explain(audioFailure))
            SongInfo("", "", "Couldn't identify the song. Type the name below.")
        } catch (e: Exception) {
            SongInfo("", "", "No internet connection or the request timed out.")
        }
    }

    /** Auth, quota and rate-limit errors can't be fixed by trying another endpoint. */
    private fun isFatal(e: ApiException): Boolean = e.status in setOf(401, 402, 403, 429)

    private fun resolveCanonical(url: String, apiKey: String): String? {
        val encoded = URLEncoder.encode(url, "UTF-8")
        val json = getJson("https://api.igramapi.com/v1/resolve?url=$encoded&follow_redirects=true", apiKey)
        return json.stringOrBlank("canonical_url")
            .ifBlank { json.stringOrBlank("resolved_url") }
            .ifBlank { null }
    }

    private fun audioLookup(url: String, apiKey: String): SongInfo {
        val encoded = URLEncoder.encode(url, "UTF-8")
        val json = getJson("https://api.igramapi.com/v1/audio?url=$encoded", apiKey)

        val title = json.stringOrBlank("title")
        val artistObj = json.optJSONObject("artist")
        val artist = artistObj?.stringOrBlank("full_name")
            .orEmpty()
            .ifBlank { artistObj?.stringOrBlank("username").orEmpty() }
            .ifBlank { json.stringOrBlank("artist") }

        return SongInfo(
            singleLine(title),
            singleLine(artist),
            thumbnailUrl = json.stringOrBlank("cover_artwork_url")
        )
    }

    private fun mediaLookup(url: String, apiKey: String): SongInfo {
        val encoded = URLEncoder.encode(url, "UTF-8")
        val json = getJson("https://api.igramapi.com/v1/media?url=$encoded", apiKey)
        val audio = json.optJSONObject("audio") ?: return SongInfo("", "")

        val firstSlideThumb = json.optJSONArray("slides")
            ?.takeIf { it.length() > 0 }
            ?.optJSONObject(0)
            ?.stringOrBlank("thumbnail")
            .orEmpty()

        val thumbnail = json.stringOrBlank("thumbnail")
            .ifBlank { firstSlideThumb }
            .ifBlank { audio.stringOrBlank("cover_artwork_url") }

        return SongInfo(
            singleLine(audio.stringOrBlank("title")),
            singleLine(audio.stringOrBlank("artist")),
            thumbnailUrl = thumbnail
        )
    }

    private fun getJson(url: String, apiKey: String): JSONObject {
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer ${apiKey.trim()}")
            .header("Accept", "application/json")
            .build()

        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val message = try {
                    JSONObject(body).optJSONObject("error")?.stringOrBlank("message").orEmpty()
                } catch (e: Exception) {
                    ""
                }
                throw ApiException(response.code, message)
            }
            return JSONObject(body)
        }
    }

    private fun explain(e: ApiException): String = when (e.status) {
        401 -> "API key wasn't accepted. Open Settings and check it."
        402 -> "No IGramAPI credits left for this month."
        429 -> "Too many requests. Try again in a minute."
        404 -> "IGramAPI couldn't find that reel. It may be private, deleted, or restricted."
        422 -> "That link couldn't be read. Copy the reel link again."
        in 500..599 -> "The lookup service is temporarily unavailable. Try again."
        else -> "Lookup failed (HTTP ${e.status}). ${e.message}".trim()
    }

    private fun JSONObject.stringOrBlank(key: String): String {
        if (isNull(key)) return ""
        return optString(key, "").takeIf { it != "null" } ?: ""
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
