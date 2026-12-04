package com.azlan.soundmark

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/** A song match found on YouTube. */
data class YouTubeMatch(
    val videoId: String,
    val title: String,
    val author: String,
    val durationSeconds: Int = 0
)

/** A temporary, playable audio URL plus the YouTube video it belongs to. */
data class StreamResult(
    val url: String,
    val videoId: String,
    val title: String,
    val author: String
)

/**
 * Finds the YouTube copy of a saved song and resolves a temporary audio URL.
 *
 * Soundmark does not keep a YouTube catalog. It asks public Invidious/Piped
 * instances (open YouTube front-ends) to search YouTube and return an audio
 * stream for the matching video. Those URLs expire after a few hours, so they
 * are resolved again every time playback starts.
 */
object YouTube {

    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/126.0 Mobile Safari/537.36"

    // Primary: Invidious returns audio-only streams (small bandwidth).
    private val INVIDIOUS_INSTANCES = listOf(
        "https://yt.chocolatemoo53.com"
    )

    // Fallback: Piped instances. Some only expose a muxed 360p stream, which
    // still contains audio and is perfectly playable.
    private val PIPED_INSTANCES = listOf(
        "https://pipedapi.ducks.party",
        "https://api.piped.private.coffee",
        "https://pipedapi.kavin.rocks",
        "https://pipedapi.adminforge.de",
        "https://pipedapi.leptons.xyz"
    )

    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(9, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    /**
     * Returns a playable stream for [song]. Uses the cached YouTube id when it
     * still resolves, otherwise searches YouTube again by title + artist.
     */
    fun resolveStream(song: Song): StreamResult? {
        val cachedId = song.youtubeId.trim()
        if (cachedId.isNotBlank()) {
            streamForVideo(cachedId)?.let { return it }
        }

        if (song.title.isBlank()) return null
        val match = findBestMatch(song.title, song.artist) ?: return null
        return streamForVideo(match.videoId)
    }

    /**
     * Searches YouTube for [query] and returns up to [limit] playable videos.
     * Used by the in-app search screen; results are not saved on their own.
     */
    fun search(query: String, limit: Int = 20): List<YouTubeMatch> {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return emptyList()

        val results = mutableListOf<YouTubeMatch>()
        for (base in INVIDIOUS_INSTANCES) {
            results += searchInvidious(base, trimmed, limit)
            if (results.isNotEmpty()) break
        }
        if (results.isEmpty()) {
            for (base in PIPED_INSTANCES) {
                results += searchPiped(base, trimmed, limit)
                if (results.isNotEmpty()) break
            }
        }

        return results.distinctBy { it.videoId }.take(limit)
    }

    /** Public playable link for a video, used when saving a search result. */
    fun watchUrl(videoId: String): String = "https://www.youtube.com/watch?v=$videoId"

    /** Small artwork URL that YouTube serves for every video. */
    fun thumbnailUrl(videoId: String): String =
        "https://i.ytimg.com/vi/$videoId/mqdefault.jpg"

    private fun findBestMatch(title: String, artist: String): YouTubeMatch? {
        val query = buildString {
            append(title.trim())
            if (artist.isNotBlank()) {
                append(' ')
                append(artist.trim())
            }
        }.take(140)

        val candidates = mutableListOf<YouTubeMatch>()

        for (base in INVIDIOUS_INSTANCES) {
            candidates += searchInvidious(base, query)
            if (candidates.isNotEmpty()) break
        }

        if (candidates.isEmpty()) {
            for (base in PIPED_INSTANCES) {
                candidates += searchPiped(base, query)
                if (candidates.isNotEmpty()) break
            }
        }

        if (candidates.isEmpty()) return null
        return pickBest(candidates, title, artist)
    }

    fun streamForVideo(videoId: String): StreamResult? {
        for (base in INVIDIOUS_INSTANCES) {
            streamFromInvidious(base, videoId)?.let { return it }
        }
        for (base in PIPED_INSTANCES) {
            streamFromPiped(base, videoId)?.let { return it }
        }
        return null
    }

    // ---------------------------------------------------------------- search

    private fun searchInvidious(
        base: String,
        query: String,
        limit: Int = 8
    ): List<YouTubeMatch> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val body = httpGet("$base/api/v1/search?q=$encoded&type=video") ?: return emptyList()
        val array = runCatching { JSONArray(body) }.getOrNull() ?: return emptyList()

        val results = mutableListOf<YouTubeMatch>()
        for (i in 0 until array.length()) {
            val o = array.optJSONObject(i) ?: continue
            val type = o.text("type")
            if (type.isNotBlank() && type != "video") continue
            val id = o.text("videoId")
            val title = o.text("title")
            if (id.isBlank() || title.isBlank()) continue
            results += YouTubeMatch(
                videoId = id,
                title = title,
                author = o.text("author"),
                durationSeconds = o.optInt("lengthSeconds", 0)
            )
            if (results.size >= limit) break
        }
        return results
    }

    private fun searchPiped(
        base: String,
        query: String,
        limit: Int = 8
    ): List<YouTubeMatch> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val body = httpGet("$base/search?q=$encoded&filter=music_songs") ?: return emptyList()
        val json = runCatching { JSONObject(body) }.getOrNull() ?: return emptyList()
        val items = json.optJSONArray("items") ?: return emptyList()

        val results = mutableListOf<YouTubeMatch>()
        for (i in 0 until items.length()) {
            val o = items.optJSONObject(i) ?: continue
            if (o.text("type") != "stream") continue
            val url = o.text("url")
            val id = Regex("[?&]v=([A-Za-z0-9_-]{11})").find(url)?.groupValues?.getOrNull(1)
                ?: continue
            val title = o.text("title")
            if (title.isBlank()) continue
            results += YouTubeMatch(
                videoId = id,
                title = title,
                author = o.text("uploaderName"),
                durationSeconds = o.optInt("duration", 0)
            )
            if (results.size >= limit) break
        }
        return results
    }

    /** Prefers a result whose title and channel look like the saved song. */
    private fun pickBest(
        candidates: List<YouTubeMatch>,
        title: String,
        artist: String
    ): YouTubeMatch {
        val titleTokens = tokens(title)
        val artistTokens = tokens(artist)

        fun score(candidate: YouTubeMatch): Double {
            val candidateTitle = tokens(candidate.title)
            val candidateAuthor = tokens(candidate.author)

            val titleScore = overlap(titleTokens, candidateTitle)
            val artistScore = if (artistTokens.isEmpty()) 0.5 else overlap(artistTokens, candidateAuthor)

            var total = (titleScore * 0.74) + (artistScore * 0.26)

            val lowerTitle = candidate.title.lowercase()
            val wanted = title.lowercase()
            if (lowerTitle.contains("cover") && !wanted.contains("cover")) total -= 0.12
            if (lowerTitle.contains("remix") && !wanted.contains("remix")) total -= 0.10
            if (lowerTitle.contains("sped up") && !wanted.contains("sped")) total -= 0.12
            if (lowerTitle.contains("slowed") && !wanted.contains("slowed")) total -= 0.12
            if (candidate.durationSeconds > 15 * 60) total -= 0.18
            if (candidate.durationSeconds in 1..25) total -= 0.20

            return total
        }

        return candidates.maxByOrNull { score(it) } ?: candidates.first()
    }

    private fun tokens(value: String): Set<String> {
        val cleaned = value
            .lowercase()
            .replace(Regex("\\([^)]*\\)|\\[[^]]*]"), " ")
            .replace("&", " and ")
            .replace(Regex("[^a-z0-9]+"), " ")

        return cleaned.split(' ')
            .map { it.trim() }
            .filter { it.length > 1 && it !in NOISE_WORDS }
            .toSet()
    }

    private fun overlap(query: Set<String>, candidate: Set<String>): Double {
        if (query.isEmpty()) return 0.0
        val hits = query.count { q ->
            candidate.any { c ->
                c == q || (q.length >= 4 && c.contains(q)) || (c.length >= 4 && q.contains(c))
            }
        }
        return hits.toDouble() / query.size
    }

    // --------------------------------------------------------------- streams

    private fun streamFromInvidious(base: String, videoId: String): StreamResult? {
        // local=true makes Invidious proxy the media. Direct googlevideo URLs
        // are bound to the instance's IP and can return 403 on a phone.
        val body = httpGet("$base/api/v1/videos/$videoId?local=true") ?: return null
        val json = runCatching { JSONObject(body) }.getOrNull() ?: return null

        val url = pickInvidiousAudio(json.optJSONArray("adaptiveFormats"))
            ?: pickInvidiousMuxed(json.optJSONArray("formatStreams"))
            ?: return null

        return StreamResult(
            url = url,
            videoId = videoId,
            title = json.text("title"),
            author = json.text("author")
        )
    }

    /** Highest-quality audio-only stream, preferring AAC/MP4 for compatibility. */
    private fun pickInvidiousAudio(formats: JSONArray?): String? {
        if (formats == null) return null

        var bestMp4: Pair<String, Int>? = null
        var bestAny: Pair<String, Int>? = null

        for (i in 0 until formats.length()) {
            val o = formats.optJSONObject(i) ?: continue
            val type = o.text("type")
            if (!type.startsWith("audio/")) continue
            val url = o.text("url")
            if (!url.startsWith("http")) continue
            val bitrate = o.optString("bitrate", "0").toIntOrNull() ?: 0

            if (type.contains("mp4") || type.contains("mpeg")) {
                if (bestMp4 == null || bitrate > bestMp4.second) bestMp4 = url to bitrate
            }
            if (bestAny == null || bitrate > bestAny.second) bestAny = url to bitrate
        }

        return (bestMp4 ?: bestAny)?.first
    }

    private fun pickInvidiousMuxed(formats: JSONArray?): String? {
        if (formats == null) return null
        for (i in 0 until formats.length()) {
            val o = formats.optJSONObject(i) ?: continue
            val type = o.text("type")
            if (!type.startsWith("video/")) continue
            val url = o.text("url")
            if (url.startsWith("http")) return url
        }
        return null
    }

    private fun streamFromPiped(base: String, videoId: String): StreamResult? {
        val body = httpGet("$base/streams/$videoId") ?: return null
        val json = runCatching { JSONObject(body) }.getOrNull() ?: return null

        val url = pickPipedAudio(base, json.optJSONArray("audioStreams"))
            ?: pickPipedMuxed(base, json.optJSONArray("videoStreams"))
            ?: return null

        return StreamResult(
            url = url,
            videoId = videoId,
            title = json.text("title"),
            author = json.text("uploader")
        )
    }

    private fun pickPipedAudio(base: String, streams: JSONArray?): String? {
        if (streams == null) return null

        var best: Pair<String, Int>? = null
        for (i in 0 until streams.length()) {
            val o = streams.optJSONObject(i) ?: continue
            val mime = o.text("mimeType")
            val type = o.text("format")
            if (!mime.startsWith("audio/") && !type.equals("M4A", true)) continue
            val url = absoluteUrl(base, o.text("url"))
            if (!url.startsWith("http")) continue
            val bitrate = o.optInt("bitrate", 0)
            if (best == null || bitrate > best.second) best = url to bitrate
        }
        return best?.first
    }

    /** Piped's audio streams are often empty, so a muxed video stream is used. */
    private fun pickPipedMuxed(base: String, streams: JSONArray?): String? {
        if (streams == null) return null

        var bestUrl: String? = null
        var bestPriority = -1

        for (i in 0 until streams.length()) {
            val o = streams.optJSONObject(i) ?: continue
            if (o.optBoolean("videoOnly", false)) continue
            val url = absoluteUrl(base, o.text("url"))
            if (!url.startsWith("http")) continue

            val quality = o.text("quality")
            val priority = when {
                quality.contains("LBRY", ignoreCase = true) -> 0
                url.contains("videoplayback") -> 3
                else -> 1
            }
            if (priority > bestPriority) {
                bestUrl = url
                bestPriority = priority
            }
        }
        return bestUrl
    }

    private fun absoluteUrl(base: String, url: String): String {
        if (url.startsWith("http")) return url
        if (url.isBlank()) return ""
        return base.trimEnd('/') + "/" + url.trimStart('/')
    }

    // ----------------------------------------------------------------- utils

    private fun httpGet(url: String): String? {
        return try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                response.body?.string()?.takeIf { it.isNotBlank() }
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun JSONObject.text(key: String): String {
        val value = optString(key, "")
        return if (value == "null") "" else value.trim()
    }

    private val NOISE_WORDS = setOf(
        "official", "video", "audio", "lyrics", "lyric", "music", "mv",
        "ft", "feat", "the", "and", "for", "with", "from", "remaster",
        "remastered", "explicit", "version", "edit", "visualizer", "topic"
    )
}
