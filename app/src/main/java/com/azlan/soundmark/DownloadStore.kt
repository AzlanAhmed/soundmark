package com.azlan.soundmark

import android.content.Context
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Stores downloaded songs in the app's private files folder.
 *
 * Files are written to a temporary ".part" name first and only renamed when
 * complete, so an interrupted download is never treated as a playable song.
 * The OS removes them automatically when the app is uninstalled or its data is
 * cleared.
 */
object DownloadStore {

    private const val FOLDER = "downloads"
    private const val EXTENSION = "m4a"
    private const val MIN_BYTES = 1024L
    private const val MAX_BYTES = 200L * 1024 * 1024

    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/126.0 Mobile Safari/537.36"

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(5, TimeUnit.MINUTES)
        .followRedirects(true)
        .build()

    fun fileNameFor(songId: String): String {
        val safeId = songId.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return "$safeId.$EXTENSION"
    }

    fun file(context: Context, fileName: String): File? {
        if (fileName.isBlank()) return null
        val folder = File(context.filesDir, FOLDER)
        return File(folder, File(fileName).name)
    }

    fun exists(context: Context, song: Song): Boolean {
        val file = file(context, song.downloadFile) ?: return false
        return file.isFile && file.length() >= MIN_BYTES
    }

    fun localFile(context: Context, song: Song): File? {
        val file = file(context, song.downloadFile) ?: return null
        return file.takeIf { it.isFile && it.length() >= MIN_BYTES }
    }

    /**
     * Downloads [url] as the song's offline copy. Progress is reported as
     * (bytesWritten, totalBytes); totalBytes is -1 when the server omits it.
     */
    fun download(
        context: Context,
        songId: String,
        url: String,
        onProgress: (Long, Long) -> Unit = { _, _ -> }
    ): String {
        val folder = File(context.filesDir, FOLDER)
        if (!folder.exists() && !folder.mkdirs()) {
            throw IOException("Could not create the downloads folder")
        }

        val targetName = fileNameFor(songId)
        val target = File(folder, targetName)
        val part = File(folder, "$targetName.part")
        if (part.exists()) part.delete()

        try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "*/*")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Server returned HTTP ${response.code}")
                }
                val body = response.body ?: throw IOException("Empty download")
                val total = body.contentLength()
                if (total > MAX_BYTES) {
                    throw IOException("The audio file is too large")
                }

                var written = 0L
                var lastPercent = -1
                var lastUnknownStep = 0L

                body.byteStream().use { input ->
                    FileOutputStream(part).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break

                            written += read
                            if (written > MAX_BYTES) {
                                throw IOException("The audio file is too large")
                            }
                            output.write(buffer, 0, read)

                            if (total > 0) {
                                val percent = ((written * 100) / total).toInt()
                                if (percent != lastPercent) {
                                    lastPercent = percent
                                    onProgress(written, total)
                                }
                            } else if (written - lastUnknownStep >= 1024 * 1024) {
                                lastUnknownStep = written
                                onProgress(written, -1)
                            }
                        }
                        output.flush()
                    }
                }

                if (written < MIN_BYTES) {
                    throw IOException("The downloaded audio was empty")
                }
            }

            if (target.exists()) target.delete()
            if (!part.renameTo(target)) {
                part.copyTo(target, overwrite = true)
                part.delete()
            }
            return targetName
        } catch (e: Exception) {
            part.delete()
            throw e
        }
    }

    fun delete(context: Context, fileName: String) {
        file(context, fileName)?.delete()
    }

    fun deleteAll(context: Context) {
        File(context.filesDir, FOLDER).deleteRecursively()
    }

    /** Deletes abandoned temp files and downloads no song points at anymore. */
    fun prune(context: Context, referenced: Set<String>) {
        val folder = File(context.filesDir, FOLDER)
        if (!folder.exists()) return
        folder.listFiles()?.forEach { file ->
            if (file.name.endsWith(".part") || file.name !in referenced) {
                file.delete()
            }
        }
    }
}
