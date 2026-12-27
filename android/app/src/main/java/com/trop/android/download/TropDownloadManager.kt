package com.trop.android.download

import android.content.Context
import com.trop.android.TropApp
import com.trop.android.data.Song
import com.trop.android.network.HttpClientProvider
import com.trop.android.network.InnerTubeClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream

/**
 * Downloads audio tracks directly into app-private storage (no runtime storage permission needed
 * on Android 5.1 through Android 14) and indexes them in SQLite.
 */
object TropDownloadManager {

    suspend fun downloadSong(context: Context, song: Song): Boolean = withContext(Dispatchers.IO) {
        val streamUrl = InnerTubeClient.getAudioStreamUrl(song.id) ?: return@withContext false
        if (File(streamUrl).exists()) return@withContext true

        val dir = File(context.filesDir, "downloads").apply { mkdirs() }
        val targetFile = File(dir, "${song.id}.m4a")
        val tempFile = File(dir, "${song.id}.tmp")

        val request = Request.Builder()
            .url(streamUrl)
            .header(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 5.1.1) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/95.0.4638.74 Mobile Safari/537.36"
            )
            .build()

        return@withContext try {
            HttpClientProvider.client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext false
                val body = response.body ?: return@withContext false
                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        var read: Int
                        while (input.read(buffer).also { read = it } != -1) {
                            output.write(buffer, 0, read)
                        }
                        output.flush()
                    }
                }
            }
            if (targetFile.exists()) targetFile.delete()
            if (tempFile.renameTo(targetFile)) {
                TropApp.instance.database.saveDownload(song, targetFile.absolutePath)
                true
            } else {
                tempFile.delete()
                false
            }
        } catch (_: Exception) {
            tempFile.delete()
            false
        }
    }
}
