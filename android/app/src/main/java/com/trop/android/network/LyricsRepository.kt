package com.trop.android.network

import com.trop.android.TropApp
import com.trop.android.data.LyricLine
import com.trop.android.data.LyricsResult
import com.trop.android.data.SettingsStore
import com.trop.android.data.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/**
 * Fetches synced / plain lyrics from LRCLIB and Netease Cloud Music.
 */
object LyricsRepository {

    private val cache = LinkedHashMap<String, LyricsResult>()
    private val lrcRegex = Regex("""\[(\d{2}):(\d{2})\.(\d{2,3})](.*)""")

    suspend fun fetchLyrics(song: Song): LyricsResult? = withContext(Dispatchers.IO) {
        cache[song.id]?.let { return@withContext it }

        val order = when (TropApp.instance.settings.preferredLyricsProvider) {
            SettingsStore.PROVIDER_NETEASE -> listOf("netease", "lrclib")
            SettingsStore.PROVIDER_LRCLIB -> listOf("lrclib", "netease")
            else -> listOf("lrclib", "netease")
        }

        for (provider in order) {
            val result = when (provider) {
                "lrclib" -> fetchFromLrclib(song)
                "netease" -> fetchFromNetease(song)
                else -> null
            }
            if (result != null && result.lines.isNotEmpty()) {
                synchronized(cache) {
                    if (cache.size > 64) {
                        val firstKey = cache.keys.firstOrNull()
                        if (firstKey != null) cache.remove(firstKey)
                    }
                    cache[song.id] = result
                }
                return@withContext result
            }
        }
        null
    }

    private fun fetchFromLrclib(song: Song): LyricsResult? {
        val artist = song.artist.substringBefore(",").trim()
        val encodedTitle = URLEncoder.encode(song.title, "UTF-8")
        val encodedArtist = URLEncoder.encode(artist, "UTF-8")
        val url = "https://lrclib.net/api/search?track_name=$encodedTitle&artist_name=$encodedArtist"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "TropAndroid/0.1 (Android 5.1)")
            .build()

        return try {
            HttpClientProvider.client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val raw = response.body?.string() ?: return null
                val array = JSONArray(raw)
                if (array.length() == 0) return null
                val best = array.optJSONObject(0) ?: return null
                val synced = best.optString("syncedLyrics")
                if (synced.isNotBlank() && synced != "null") {
                    LyricsResult(provider = "LRCLIB", lines = parseLrc(synced), synced = true)
                } else {
                    val plain = best.optString("plainLyrics")
                    if (plain.isNotBlank() && plain != "null") {
                        LyricsResult(
                            provider = "LRCLIB",
                            lines = plain.lines().map { LyricLine(it.trim(), null) },
                            synced = false
                        )
                    } else null
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchFromNetease(song: Song): LyricsResult? {
        val query = URLEncoder.encode("${song.title} ${song.artist}", "UTF-8")
        val searchUrl = "https://music.163.com/api/search/get/web?s=$query&type=1&limit=3"
        val searchReq = Request.Builder()
            .url(searchUrl)
            .header("Referer", "https://music.163.com/")
            .build()

        return try {
            val songId = HttpClientProvider.client.newCall(searchReq).execute().use { response ->
                if (!response.isSuccessful) return null
                val raw = response.body?.string() ?: return null
                val json = JSONObject(raw)
                json.optJSONObject("result")
                    ?.optJSONArray("songs")
                    ?.optJSONObject(0)
                    ?.optLong("id", -1L)
                    ?.takeIf { it > 0L }
            } ?: return null

            val lyricUrl = "https://music.163.com/api/song/lyric?os=pc&id=$songId&lv=-1"
            val lyricReq = Request.Builder()
                .url(lyricUrl)
                .header("Referer", "https://music.163.com/")
                .build()

            HttpClientProvider.client.newCall(lyricReq).execute().use { response ->
                if (!response.isSuccessful) return null
                val raw = response.body?.string() ?: return null
                val json = JSONObject(raw)
                val lrc = json.optJSONObject("lrc")?.optString("lyric") ?: return null
                val parsed = parseLrc(lrc)
                if (parsed.isNotEmpty()) {
                    LyricsResult(provider = "Netease", lines = parsed, synced = parsed.any { it.startTimeMs != null })
                } else null
            }
        } catch (_: Exception) {
            null
        }
    }

    internal fun parseLrc(raw: String): List<LyricLine> {
        val lines = mutableListOf<LyricLine>()
        for (line in raw.lines()) {
            val match = lrcRegex.find(line)
            if (match != null) {
                val min = match.groupValues[1].toLongOrNull() ?: 0L
                val sec = match.groupValues[2].toLongOrNull() ?: 0L
                val msPart = match.groupValues[3]
                val ms = if (msPart.length == 2) (msPart.toLongOrNull() ?: 0L) * 10L
                else msPart.toLongOrNull() ?: 0L
                val text = match.groupValues[4].trim()
                if (text.isNotEmpty()) {
                    lines.add(LyricLine(text = text, startTimeMs = min * 60_000L + sec * 1_000L + ms))
                }
            } else {
                val trimmed = line.trim()
                if (trimmed.isNotEmpty() && !trimmed.startsWith("[")) {
                    lines.add(LyricLine(text = trimmed, startTimeMs = null))
                }
            }
        }
        return lines.sortedBy { it.startTimeMs ?: Long.MAX_VALUE }
    }
}
