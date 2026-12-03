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
    val playlistId: String = DEFAULT_PLAYLIST_ID
) {
    val displayName: String
        get() = listOf(title, artist).filter { it.isNotBlank() }.joinToString(" – ")
}

class SongStore(context: Context) {

    private val prefs = context.getSharedPreferences("soundmark_prefs", Context.MODE_PRIVATE)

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
            if (song.playlistId == id) song.copy(playlistId = DEFAULT_PLAYLIST_ID) else song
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
                    playlistId = o.optString("playlistId", DEFAULT_PLAYLIST_ID)
                        .ifBlank { DEFAULT_PLAYLIST_ID }
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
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
            o.put("playlistId", s.playlistId)
            arr.put(o)
        }
        prefs.edit().putString(KEY_SONGS, arr.toString()).apply()
    }

    fun add(song: Song) {
        val current = load().toMutableList()
        current.add(0, song)
        save(current)
    }

    fun delete(id: String) {
        save(load().filterNot { it.id == id })
    }

    fun clear() {
        prefs.edit().remove(KEY_SONGS).apply()
    }

    private companion object {
        const val KEY_SONGS = "songs"
        const val KEY_PLAYLISTS = "playlists"
        const val KEY_API_KEY = "igram_api_key"
    }
}
