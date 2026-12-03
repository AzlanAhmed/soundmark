package com.azlan.soundmark

import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class UpdateInfo(
    val version: String,
    val changelog: String,
    val downloadUrl: String
)

object UpdateChecker {

    private const val LATEST_RELEASE_URL =
        "https://api.github.com/repos/AzlanAhmed/soundmark/releases/latest"
    private const val APK_ASSET_NAME = "app-debug.apk"
    private const val CHECK_INTERVAL_MS = 5 * 60 * 1000L

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private var lastCheckAt = 0L

    /** Stops repeated network checks when the app is resumed over and over. */
    fun shouldCheck(): Boolean {
        val now = System.currentTimeMillis()
        if (now - lastCheckAt < CHECK_INTERVAL_MS) return false
        lastCheckAt = now
        return true
    }

    suspend fun check(currentVersion: String): UpdateInfo? = withContext(Dispatchers.IO) {
        try {
            fetchLatest(currentVersion)
        } catch (e: Exception) {
            null
        }
    }

    private fun fetchLatest(currentVersion: String): UpdateInfo? {
        val request = Request.Builder()
            .url(LATEST_RELEASE_URL)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "Soundmark-Android")
            .build()

        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@use null

            val json = JSONObject(response.body?.string().orEmpty())
            val tag = json.optString("tag_name", "")
            if (!isNewer(tag, currentVersion)) return@use null

            val downloadUrl = json.optJSONArray("assets")
                ?.let { assets ->
                    (0 until assets.length())
                        .map { assets.getJSONObject(it) }
                        .firstOrNull { it.optString("name") == APK_ASSET_NAME }
                        ?.optString("browser_download_url", "")
                }
                .orEmpty()
                .ifBlank { json.optString("html_url", "") }

            if (downloadUrl.isBlank()) return@use null

            UpdateInfo(
                version = tag.removePrefix("v").removePrefix("V"),
                changelog = json.optString("body", "").trim(),
                downloadUrl = downloadUrl
            )
        }
    }

    /** Compares version tags like "v1.10.0" with a version name like "1.9". */
    fun isNewer(latestTag: String, currentVersion: String): Boolean {
        val latest = parseVersion(latestTag)
        val current = parseVersion(currentVersion)
        if (latest.isEmpty() || current.isEmpty()) return false

        val count = maxOf(latest.size, current.size)
        for (i in 0 until count) {
            val l = latest.getOrElse(i) { 0 }
            val c = current.getOrElse(i) { 0 }
            if (l != c) return l > c
        }
        return false
    }

    private fun parseVersion(value: String): List<Int> =
        Regex("\\d+")
            .findAll(value)
            .mapNotNull { it.value.toIntOrNull() }
            .take(4)
            .toList()

    fun download(context: Context, url: String) {
        try {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {
            // No browser available; nothing else we can do.
        }
    }
}
