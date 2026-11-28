package com.azlan.soundmark

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class Song(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val artist: String,
    val link: String,
    val date: String
) {
    val displayName: String
        get() = listOf(title, artist).filter { it.isNotBlank() }.joinToString(" – ")
}

class SongStore(context: Context) {

    private val prefs = context.getSharedPreferences("soundmark_prefs", Context.MODE_PRIVATE)

    var apiKey: String
        get() = prefs.getString(KEY_API_KEY, "") ?: ""
        set(value) { prefs.edit().putString(KEY_API_KEY, value.trim()).apply() }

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
                    date = o.optString("date", "")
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
        const val KEY_API_KEY = "igram_api_key"
    }
}
