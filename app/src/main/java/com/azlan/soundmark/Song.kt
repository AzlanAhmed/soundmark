package com.azlan.soundmark

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

const val DEFAULT_PLAYLIST_ID = "default"
const val DEFAULT_PLAYLIST_NAME = "My Songs"

data class Playlist(
    val id: String = UUID.randomUUID().toString(),
    val name: String
)

data class Song(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val artist: String,
    val link: String,
    val date: String,
    val playlistIds: List<String> = listOf(DEFAULT_PLAYLIST_ID),
    /** File name inside the app's thumbnails folder, or blank when there is no artwork. */
    val thumbnailFile: String = "",
    /** Remote artwork URL (YouTube thumbnails), used when there is no local file. */
    val thumbnailUrl: String = "",
    /** File name inside the app's downloads folder, or blank when not downloaded. */
    val downloadFile: String = "",
    /** Resolved YouTube video id used for in-app playback, or blank when unknown. */
    val youtubeId: String = "",
    /** Title/channel of the matched YouTube video, shown while playing. */
    val youtubeTitle: String = "",
    val youtubeAuthor: String = ""
) {
    val displayName: String
        get() = listOf(title, artist).filter { it.isNotBlank() }.joinToString(" – ")
}

/** Case-insensitive title + artist match, used to avoid saving the same song twice. */
fun Song.matchesEntry(title: String, artist: String): Boolean {
    val draftTitle = normalizeEntry(title)
    if (draftTitle.isBlank()) return false
    return normalizeEntry(this.title) == draftTitle &&
        normalizeEntry(this.artist) == normalizeEntry(artist)
}

private fun normalizeEntry(value: String): String =
    value.trim().lowercase().replace(Regex("\\s+"), " ")

class SongStore(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("soundmark_prefs", Context.MODE_PRIVATE)

    var apiKey: String
        get() = prefs.getString(KEY_API_KEY, "") ?: ""
        set(value) { prefs.edit().putString(KEY_API_KEY, value.trim()).apply() }

    fun loadPlaylists(): List<Playlist> {
        val raw = prefs.getString(KEY_PLAYLISTS, null)
        val parsed = if (raw == null) {
            emptyList()
        } else {
            try {
                val arr = JSONArray(raw)
                (0 until arr.length()).mapNotNull { i ->
                    val o = arr.getJSONObject(i)
                    val name = o.optString("name", "").trim()
                    if (name.isBlank()) null else Playlist(
                        id = o.optString("id", "")
                            .ifBlank { UUID.randomUUID().toString() },
                        name = name
                    )
                }
            } catch (e: Exception) {
                emptyList()
            }
        }

        if (parsed.isEmpty()) {
            val default = Playlist(DEFAULT_PLAYLIST_ID, DEFAULT_PLAYLIST_NAME)
            savePlaylists(listOf(default))
            return listOf(default)
        }

        if (parsed.none { it.id == DEFAULT_PLAYLIST_ID }) {
            val withDefault = listOf(Playlist(DEFAULT_PLAYLIST_ID, DEFAULT_PLAYLIST_NAME)) + parsed
            savePlaylists(withDefault)
            return withDefault
        }

        return parsed
    }

    fun savePlaylists(playlists: List<Playlist>) {
        val arr = JSONArray()
        playlists.forEach { p ->
            val o = JSONObject()
            o.put("id", p.id)
            o.put("name", p.name)
            arr.put(o)
        }
        prefs.edit().putString(KEY_PLAYLISTS, arr.toString()).apply()
    }

    fun createPlaylist(name: String): Playlist {
        val playlist = Playlist(name = name.trim())
        val current = loadPlaylists().toMutableList()
        current.add(playlist)
        savePlaylists(current)
        return playlist
    }

    /** Deletes a playlist and moves its songs back to the default playlist. */
    fun deletePlaylist(id: String) {
        if (id == DEFAULT_PLAYLIST_ID) return

        val remaining = loadPlaylists().filterNot { it.id == id }
            .ifEmpty { listOf(Playlist(DEFAULT_PLAYLIST_ID, DEFAULT_PLAYLIST_NAME)) }
        savePlaylists(remaining)

        save(load().map { song ->
            if (id !in song.playlistIds) {
                song
            } else {
                val ids = song.playlistIds - id
                if (ids.isEmpty()) {
                    song.copy(playlistIds = listOf(DEFAULT_PLAYLIST_ID))
                } else {
                    song.copy(playlistIds = ids)
                }
            }
        })
    }

    fun load(): List<Song> {
        val raw = prefs.getString(KEY_SONGS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Song(
                    id = o.optString("id", UUID.randomUUID().toString()),
                    title = o.optString("title", ""),
                    artist = o.optString("artist", ""),
                    link = o.optString("link", ""),
                    date = o.optString("date", ""),
                    playlistIds = readPlaylistIds(o),
                    thumbnailFile = o.optString("thumbnailFile", ""),
                    thumbnailUrl = o.optString("thumbnailUrl", ""),
                    downloadFile = o.optString("downloadFile", ""),
                    youtubeId = o.optString("youtubeId", ""),
                    youtubeTitle = o.optString("youtubeTitle", ""),
                    youtubeAuthor = o.optString("youtubeAuthor", "")
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun readPlaylistIds(o: JSONObject): List<String> {
        // Current format: an array of playlist ids.
        val array = o.optJSONArray("playlistIds")
        if (array != null) {
            val ids = (0 until array.length())
                .map { index -> array.optString(index, "") }
                .filter { it.isNotBlank() }
                .distinct()
            if (ids.isNotEmpty()) return ids
        }

        // Older format: a single playlistId string.
        return listOf(
            o.optString("playlistId", DEFAULT_PLAYLIST_ID)
                .ifBlank { DEFAULT_PLAYLIST_ID }
        )
    }

    fun save(songs: List<Song>) {
        val arr = JSONArray()
        songs.forEach { s ->
            val o = JSONObject()
            o.put("id", s.id)
            o.put("title", s.title)
            o.put("artist", s.artist)
            o.put("link", s.link)
            o.put("date", s.date)
            o.put("playlistIds", JSONArray(s.playlistIds))
            o.put("thumbnailFile", s.thumbnailFile)
            o.put("thumbnailUrl", s.thumbnailUrl)
            o.put("downloadFile", s.downloadFile)
            o.put("youtubeId", s.youtubeId)
            o.put("youtubeTitle", s.youtubeTitle)
            o.put("youtubeAuthor", s.youtubeAuthor)
            arr.put(o)
        }
        prefs.edit().putString(KEY_SONGS, arr.toString()).apply()
    }

    fun add(song: Song) {
        val current = load().toMutableList()
        current.add(0, song)
        save(current)
    }

    /** Remembers which YouTube video a song plays, so later plays skip the search. */
    fun updateYouTubeMatch(songId: String, videoId: String, title: String, author: String) {
        save(load().map { song ->
            if (song.id == songId) {
                song.copy(
                    youtubeId = videoId,
                    youtubeTitle = title,
                    youtubeAuthor = author
                )
            } else {
                song
            }
        })
    }

    /** Marks a song as downloaded, or clears it when the offline file is removed. */
    fun updateDownloadFile(songId: String, fileName: String) {
        save(load().map { song ->
            if (song.id == songId) song.copy(downloadFile = fileName) else song
        })
    }

    fun delete(id: String) {
        val songs = load()
        songs.firstOrNull { it.id == id }?.let { song ->
            ThumbnailStore.delete(appContext, song.thumbnailFile)
            DownloadStore.delete(appContext, song.downloadFile)
        }
        save(songs.filterNot { it.id == id })
    }

    /** Removes a song from one playlist, deleting it only if no playlists are left. */
    fun removeFromPlaylist(songId: String, playlistId: String) {
        val updated = load().mapNotNull { song ->
            if (song.id != songId) {
                song
            } else {
                val ids = song.playlistIds - playlistId
                if (ids.isEmpty()) {
                    ThumbnailStore.delete(appContext, song.thumbnailFile)
                    DownloadStore.delete(appContext, song.downloadFile)
                    null
                } else {
                    song.copy(playlistIds = ids)
                }
            }
        }
        save(updated)
    }

    fun clear() {
        prefs.edit().remove(KEY_SONGS).apply()
        ThumbnailStore.deleteAll(appContext)
        DownloadStore.deleteAll(appContext)
    }

    private companion object {
        const val KEY_SONGS = "songs"
        const val KEY_PLAYLISTS = "playlists"
        const val KEY_API_KEY = "igram_api_key"
    }
}
