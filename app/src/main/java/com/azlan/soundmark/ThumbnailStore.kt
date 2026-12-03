package com.azlan.soundmark

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Stores song artwork in the app's private files folder.
 *
 * IGramAPI returns temporary Instagram CDN links, so the image is downloaded
 * once while saving and kept locally instead of being fetched from the link
 * again later (it would expire).
 */
object ThumbnailStore {

    private const val FOLDER = "thumbnails"
    private const val MAX_BYTES = 5L * 1024 * 1024

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val memory = LruCache<String, Bitmap>(16)

    private fun folder(context: Context): File =
        File(context.applicationContext.filesDir, FOLDER).apply { mkdirs() }

    /** Downloads artwork and returns the stored file name, or blank on failure. */
    suspend fun download(context: Context, url: String): String = withContext(Dispatchers.IO) {
        if (url.isBlank()) return@withContext ""

        try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Soundmark-Android")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext ""
                val body = response.body ?: return@withContext ""
                if ((body.contentLength() ?: 0L) > MAX_BYTES) return@withContext ""

                val bytes = body.bytes()
                if (bytes.isEmpty() || bytes.size > MAX_BYTES) return@withContext ""

                // Reject error pages or anything that isn't actually an image.
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext ""

                val name = "thumb_${UUID.randomUUID()}.img"
                File(folder(context), name).writeBytes(bytes)
                name
            }
        } catch (e: Exception) {
            ""
        }
    }

    /** Decodes artwork at a small size so cards stay light on memory. */
    fun load(context: Context, fileName: String): Bitmap? {
        if (fileName.isBlank()) return null
        memory.get(fileName)?.let { return it }

        val file = File(folder(context), fileName)
        if (!file.isFile) return null

        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            val options = BitmapFactory.Options().apply {
                inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, 256)
            }
            val bitmap = BitmapFactory.decodeFile(file.absolutePath, options) ?: return null
            memory.put(fileName, bitmap)
            bitmap
        } catch (e: Exception) {
            null
        }
    }

    fun delete(context: Context, fileName: String) {
        if (fileName.isBlank()) return
        memory.remove(fileName)
        File(folder(context), fileName).delete()
    }

    fun deleteAll(context: Context) {
        memory.evictAll()
        folder(context).listFiles()?.forEach { it.delete() }
    }

    /** Removes image files that no saved song references any more. */
    fun prune(context: Context, keep: Set<String>) {
        memory.evictAll()
        folder(context).listFiles()?.forEach { file ->
            if (file.name !in keep) file.delete()
        }
    }

    private fun sampleSize(width: Int, height: Int, target: Int): Int {
        var sample = 1
        while (width / sample > target || height / sample > target) sample *= 2
        return sample
    }
}
