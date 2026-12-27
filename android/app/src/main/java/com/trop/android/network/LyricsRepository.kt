package com.trop.android.network

import android.util.Base64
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
 * Multi-provider lyrics engine mirroring iOS Trop/Audio/Lyrics/Providers:
 * LRCLIB, SimpMusic, BetterLyrics (TTML), KuGou, Netease, and lrc.red.
 * Supports optional offline Hangul/Kana Romanization.
 */
object LyricsRepository {

    private val cache = LinkedHashMap<String, LyricsResult>()
    private val lrcRegex = Regex("""\[(\d{2}):(\d{2})[.:](\d{2,3})](.*)""")
    private val wordTagRegex = Regex("""<\d{2}:\d{2}[.:]\d{2,3}>""")
    private val ttmlLineRegex = Regex("""<p[^>]*begin="([^"]+)"[^>]*>(.*?)</p>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
    private val xmlTagRegex = Regex("""<[^>]+>""")

    suspend fun fetchLyrics(song: Song): LyricsResult? = withContext(Dispatchers.IO) {
        val includeRoman = TropApp.instance.settings.romanizeLyrics
        val cacheKey = "${song.id}|$includeRoman"
        cache[cacheKey]?.let { return@withContext it }

        val defaultOrder = listOf(
            SettingsStore.PROVIDER_LRCLIB,
            SettingsStore.PROVIDER_SIMPMUSIC,
            SettingsStore.PROVIDER_BETTERLYRICS,
            SettingsStore.PROVIDER_KUGOU,
            SettingsStore.PROVIDER_NETEASE,
            SettingsStore.PROVIDER_LRCRED
        )
        val preferred = TropApp.instance.settings.preferredLyricsProvider
        val order = if (preferred != SettingsStore.PROVIDER_AUTO && preferred in defaultOrder) {
            listOf(preferred) + defaultOrder.filter { it != preferred }
        } else {
            defaultOrder
        }

        for (provider in order) {
            val result = when (provider) {
                SettingsStore.PROVIDER_LRCLIB -> fetchFromLrclib(song)
                SettingsStore.PROVIDER_SIMPMUSIC -> fetchFromSimpMusic(song)
                SettingsStore.PROVIDER_BETTERLYRICS -> fetchFromBetterLyrics(song)
                SettingsStore.PROVIDER_KUGOU -> fetchFromKugou(song)
                SettingsStore.PROVIDER_NETEASE -> fetchFromNetease(song)
                SettingsStore.PROVIDER_LRCRED -> fetchFromLrcRed(song)
                else -> null
            }
            if (result != null && result.lines.isNotEmpty()) {
                val finalLines = if (includeRoman) {
                    result.lines.map { line ->
                        line.copy(romanized = Romanizer.romanizeIfNeeded(line.text))
                    }
                } else {
                    result.lines
                }
                val enriched = result.copy(lines = finalLines)
                synchronized(cache) {
                    if (cache.size > 64) {
                        cache.keys.firstOrNull()?.let { cache.remove(it) }
                    }
                    cache[cacheKey] = enriched
                }
                return@withContext enriched
            }
        }
        null
    }

    private fun fetchFromLrclib(song: Song): LyricsResult? {
        val artist = song.artist.substringBefore(",").trim()
        val url = "https://lrclib.net/api/search?track_name=${enc(song.title)}&artist_name=${enc(artist)}"
        val body = httpGet(url, mapOf("User-Agent" to "TropAndroid/0.2 (Android 5.1)")) ?: return null
        return try {
            val array = JSONArray(body)
            val best = array.optJSONObject(0) ?: return null
            val synced = best.optString("syncedLyrics")
            if (synced.isNotBlank() && synced != "null") {
                LyricsResult("LRCLIB", parseLrc(synced), synced = true)
            } else {
                val plain = best.optString("plainLyrics")
                if (plain.isNotBlank() && plain != "null") {
                    LyricsResult("LRCLIB", plain.lines().filter { it.isNotBlank() }.map { LyricLine(it.trim(), null) }, synced = false)
                } else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchFromSimpMusic(song: Song): LyricsResult? {
        val url = "https://api-lyrics.simpmusic.org/v1/${song.id}"
        val body = httpGet(url, mapOf("User-Agent" to "SimpMusicLyrics/1.0")) ?: return null
        return try {
            val json = JSONObject(body)
            if (json.optString("type") != "success") return null
            val data = json.optJSONArray("data") ?: return null
            var bestRaw: String? = null
            var bestDiff = Int.MAX_VALUE
            for (i in 0 until data.length()) {
                val item = data.optJSONObject(i) ?: continue
                val raw = item.optString("syncedLyrics").takeIf { it.isNotBlank() && it != "null" }
                    ?: item.optString("richSyncLyrics").takeIf { it.isNotBlank() && it != "null" }
                    ?: continue
                val dur = item.optInt("durationSeconds", 0)
                val diff = kotlin.math.abs(dur - song.durationSec)
                if (diff < bestDiff) {
                    bestDiff = diff
                    bestRaw = raw
                }
            }
            val parsed = bestRaw?.let { parseLrc(it) } ?: return null
            if (parsed.isNotEmpty()) LyricsResult("SimpMusic", parsed, parsed.any { it.startTimeMs != null }) else null
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchFromBetterLyrics(song: Song): LyricsResult? {
        val params = buildString {
            append("s=${enc(song.title)}")
            if (song.artist.isNotBlank()) append("&a=${enc(song.artist)}")
            if (song.album.isNotBlank()) append("&al=${enc(song.album)}")
            if (song.durationSec > 0) append("&d=${song.durationSec}")
        }
        val body = httpGet("https://lyrics-api.boidu.dev/getLyrics?$params") ?: return null
        return try {
            val ttml = JSONObject(body).optString("ttml")
            if (ttml.isBlank() || ttml == "null") return null
            val parsed = parseAnyMarkup(ttml)
            if (parsed.isNotEmpty()) LyricsResult("Better Lyrics", parsed, parsed.any { it.startTimeMs != null }) else null
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchFromKugou(song: Song): LyricsResult? {
        val query = "${song.title} ${song.artist}".trim()
        val searchUrl = "https://lyrics.kugou.com/search?ver=1&man=yes&client=pc&keyword=${enc(query)}" +
            (if (song.durationSec > 0) "&duration=${song.durationSec * 1000}" else "")
        val searchBody = httpGet(searchUrl) ?: return null
        return try {
            val candidates = JSONObject(searchBody).optJSONArray("candidates") ?: return null
            val best = candidates.optJSONObject(0) ?: return null
            val id = best.optString("id")
            val accessKey = best.optString("accesskey")
            if (id.isBlank() || accessKey.isBlank()) return null

            val dlUrl = "https://lyrics.kugou.com/download?ver=1&client=pc&id=${enc(id)}&accesskey=${enc(accessKey)}&fmt=lrc&charset=utf8"
            val dlBody = httpGet(dlUrl) ?: return null
            val encodedContent = JSONObject(dlBody).optString("content")
            if (encodedContent.isBlank()) return null
            val decoded = String(Base64.decode(encodedContent, Base64.DEFAULT), Charsets.UTF_8)
            val parsed = parseLrc(decoded)
            if (parsed.isNotEmpty()) LyricsResult("KuGou", parsed, parsed.any { it.startTimeMs != null }) else null
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchFromNetease(song: Song): LyricsResult? {
        val query = enc("${song.title} ${song.artist}")
        val searchBody = httpGet(
            "https://music.163.com/api/search/get/web?s=$query&type=1&limit=3",
            mapOf("Referer" to "https://music.163.com/")
        ) ?: return null
        return try {
            val songId = JSONObject(searchBody)
                .optJSONObject("result")
                ?.optJSONArray("songs")
                ?.optJSONObject(0)
                ?.optLong("id", -1L)
                ?.takeIf { it > 0L } ?: return null

            val lyricBody = httpGet(
                "https://music.163.com/api/song/lyric?os=pc&id=$songId&lv=-1",
                mapOf("Referer" to "https://music.163.com/")
            ) ?: return null
            val lrc = JSONObject(lyricBody).optJSONObject("lrc")?.optString("lyric") ?: return null
            val parsed = parseLrc(lrc)
            if (parsed.isNotEmpty()) LyricsResult("Netease", parsed, parsed.any { it.startTimeMs != null }) else null
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchFromLrcRed(song: Song): LyricsResult? {
        val searchBody = httpGet("https://lrc.red/api/v1?q=${enc("${song.title} ${song.artist}")}") ?: return null
        return try {
            val results = JSONObject(searchBody).optJSONArray("results") ?: return null
            val first = results.optJSONObject(0) ?: return null
            val rawUrl = first.optString("lyricsUrl")
            if (rawUrl.isBlank() || rawUrl == "null") return null
            val resolved = if (rawUrl.startsWith("/")) "https://lrc.red$rawUrl" else rawUrl
            val text = httpGet(resolved) ?: return null
            val parsed = parseAnyMarkup(text)
            if (parsed.isNotEmpty()) LyricsResult("lrc.red", parsed, parsed.any { it.startTimeMs != null }) else null
        } catch (_: Exception) {
            null
        }
    }

    private fun parseAnyMarkup(raw: String): List<LyricLine> {
        if (raw.contains("<p", ignoreCase = true) && raw.contains("begin=", ignoreCase = true)) {
            val ttml = parseTtml(raw)
            if (ttml.isNotEmpty()) return ttml
        }
        return parseLrc(raw)
    }

    private fun parseTtml(raw: String): List<LyricLine> {
        val lines = mutableListOf<LyricLine>()
        for (match in ttmlLineRegex.findAll(raw)) {
            val beginMs = parseTimestampMs(match.groupValues[1])
            val text = match.groupValues[2]
                .replace(xmlTagRegex, " ")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&#39;", "'")
                .replace("&quot;", "\"")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (text.isNotEmpty()) {
                lines.add(LyricLine(text = text, startTimeMs = beginMs))
            }
        }
        return lines.sortedBy { it.startTimeMs ?: Long.MAX_VALUE }
    }

    internal fun parseLrc(raw: String): List<LyricLine> {
        val lines = mutableListOf<LyricLine>()
        for (line in raw.lines()) {
            val cleaned = line.replace(wordTagRegex, "")
            val match = lrcRegex.find(cleaned)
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
                val trimmed = cleaned.trim()
                if (trimmed.isNotEmpty() && !trimmed.startsWith("[")) {
                    lines.add(LyricLine(text = trimmed, startTimeMs = null))
                }
            }
        }
        return lines.sortedBy { it.startTimeMs ?: Long.MAX_VALUE }
    }

    private fun parseTimestampMs(ts: String): Long? {
        val parts = ts.trim().split(":")
        return try {
            when (parts.size) {
                3 -> {
                    val h = parts[0].toLong()
                    val m = parts[1].toLong()
                    val s = parts[2].toDouble()
                    ((h * 3600 + m * 60 + s) * 1000).toLong()
                }
                2 -> {
                    val m = parts[0].toLong()
                    val s = parts[1].toDouble()
                    ((m * 60 + s) * 1000).toLong()
                }
                1 -> (parts[0].removeSuffix("s").toDouble() * 1000).toLong()
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun httpGet(url: String, headers: Map<String, String> = emptyMap()): String? {
        val builder = Request.Builder().url(url)
        headers.forEach { (k, v) -> builder.header(k, v) }
        return try {
            HttpClientProvider.client.newCall(builder.build()).execute().use { response ->
                if (!response.isSuccessful) return null
                response.body?.string()
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")
}
