package com.trop.android.network

import com.trop.android.data.SponsorSegment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import java.net.URLEncoder
import java.security.MessageDigest

/**
 * Mirrors iOS Trop/SponsorBlock/SponsorBlockIntegration.swift using SHA-256 hash prefix lookup.
 */
object SponsorBlockClient {

    private val cache = LinkedHashMap<String, List<SponsorSegment>>()

    suspend fun fetchSegments(videoId: String): List<SponsorSegment> = withContext(Dispatchers.IO) {
        cache[videoId]?.let { return@withContext it }

        val prefix = sha256Hex(videoId).take(4)
        val categories = URLEncoder.encode("[\"music_offtopic\",\"sponsor\",\"intro\",\"outro\"]", "UTF-8")
        val url = "https://sponsor.ajay.app/api/skipSegments/$prefix?categories=$categories"
        val request = Request.Builder().url(url).build()

        val found = try {
            HttpClientProvider.client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use emptyList()
                val raw = response.body?.string() ?: return@use emptyList()
                val videos = JSONArray(raw)
                val segments = mutableListOf<SponsorSegment>()
                for (i in 0 until videos.length()) {
                    val video = videos.optJSONObject(i) ?: continue
                    if (video.optString("videoID") != videoId) continue
                    val rawSegments = video.optJSONArray("segments") ?: continue
                    for (j in 0 until rawSegments.length()) {
                        val s = rawSegments.optJSONObject(j) ?: continue
                        val actionType = s.optString("actionType", "skip")
                        if (actionType != "skip") continue
                        val bounds = s.optJSONArray("segment") ?: continue
                        if (bounds.length() < 2) continue
                        val start = bounds.optDouble(0, -1.0)
                        val end = bounds.optDouble(1, -1.0)
                        if (start >= 0.0 && end > start) {
                            segments.add(
                                SponsorSegment(
                                    startSec = start,
                                    endSec = end,
                                    category = s.optString("category", "music_offtopic")
                                )
                            )
                        }
                    }
                }
                segments.sortedBy { it.startSec }
            }
        } catch (_: Exception) {
            emptyList()
        }

        synchronized(cache) {
            if (cache.size > 64) {
                val first = cache.keys.firstOrNull()
                if (first != null) cache.remove(first)
            }
            cache[videoId] = found
        }
        found
    }

    private fun sha256Hex(value: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
