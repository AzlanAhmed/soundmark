package com.azlan.soundmark

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class SongInfo(val title: String, val artist: String)

object LinkResolver {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    /**
     * Best-effort, no-API resolution.
     * 1) Try to read title/artist directly from the shared text.
     * 2) Otherwise fetch the page and read its OpenGraph / <title> metadata.
     * 3) If nothing works, return blanks so the user can type them in.
     */
    suspend fun resolve(sharedText: String): SongInfo = withContext(Dispatchers.IO) {
        val fromText = parseFromSharedText(sharedText)
        if (fromText != null && fromText.hasAny()) return@withContext fromText

        val url = extractFirstUrl(sharedText)
        if (url != null) {
            val fromPage = resolveFromPage(url)
            if (fromPage != null && fromPage.hasAny()) return@withContext fromPage
        }

        SongInfo("", "")
    }

    private fun SongInfo.hasAny() = title.isNotBlank() || artist.isNotBlank()

    private fun extractFirstUrl(text: String): String? {
        val regex = Regex("https?://[^\\s<>\"']+", RegexOption.IGNORE_CASE)
        return regex.find(text)?.value?.trimEnd('.', ',', ')', ']')
    }

    private fun parseFromSharedText(text: String): SongInfo? {
        // Strip URLs and common Instagram boilerplate
        val clean = text
            .replace(Regex("https?://[^\\s<>\"']+", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("(?i)check out|instagram|watch the latest|reels?|audio", ""), " ")
            .trim()
            .trim('"', '\'', '-', ' ', '\n')

        if (clean.isBlank()) return null

        // Patterns: "Song – Artist", "Song - Artist", "Song by Artist", "Artist - Song"
        val dash = Regex("\\s+[-–—]\\s+").split(clean)
        if (dash.size >= 2) {
            return SongInfo(dash[0].trim(), dash.drop(1).joinToString(" - ").trim())
        }
        val by = Regex("(?i)\\s+by\\s+").split(clean)
        if (by.size >= 2) {
            return SongInfo(by[0].trim(), by.drop(1).joinToString(" by ").trim())
        }
        return null
    }

    private fun resolveFromPage(url: String): SongInfo? {
        return try {
            val request = Request.Builder()
                .url(url)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120 Mobile Safari/537.36"
                )
                .build()

            client.newCall(request).execute().use { response ->
                val html = response.body?.string() ?: return null
                val rawTitle = extractMetaContent(html, "og:title")
                    ?: extractMetaContent(html, "twitter:title")
                    ?: extractHtmlTitle(html)
                    ?: return null
                return cleanPageTitle(rawTitle)
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun extractMetaContent(html: String, property: String): String? {
        val patterns = listOf(
            Regex("<meta[^>]+property=[\"']$property[\"'][^>]+content=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE),
            Regex("<meta[^>]+content=[\"']([^\"']+)[\"'][^>]+property=[\"']$property[\"']", RegexOption.IGNORE_CASE),
            Regex("<meta[^>]+name=[\"']$property[\"'][^>]+content=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
        )
        for (p in patterns) {
            p.find(html)?.let { return decodeEntities(it.groupValues[1]) }
        }
        return null
    }

    private fun extractHtmlTitle(html: String): String? {
        val regex = Regex("<title[^>]*>([^<]+)</title>", RegexOption.IGNORE_CASE)
        return regex.find(html)?.let { decodeEntities(it.groupValues[1]) }
    }

    private fun cleanPageTitle(raw: String): SongInfo {
        var s = raw
            .replace(Regex("(?i)\\s*•\\s*Instagram.*$"), "")
            .replace(Regex("(?i)\\s*on Instagram.*$"), "")
            .replace(Regex("(?i)\\s*\\|\\s*Instagram.*$"), "")
            .replace(Regex("(?i)^sound\\s*[:=-]\\s*"), "")
            .trim()
            .trim('"', '\'')

        // Instagram often: "Song Name - Artist"
        val dash = Regex("\\s+[-–—]\\s+").split(s)
        if (dash.size >= 2 && dash[0].length <= 80) {
            return SongInfo(dash[0].trim(), dash.drop(1).joinToString(" - ").trim())
        }
        val by = Regex("(?i)\\s+by\\s+").split(s)
        if (by.size >= 2) {
            return SongInfo(by[0].trim(), by.drop(1).joinToString(" by ").trim())
        }
        return SongInfo(s, "")
    }

    private fun decodeEntities(value: String): String {
        return value
            .replace("&amp;", "&")
            .replace("&#39;", "'")
            .replace("&quot;", "\"")
            .replace("&#39", "'")
            .replace("&apos;", "'")
            .replace("&nbsp;", " ")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .trim()
    }
}
