package com.trop.android.network

import com.trop.android.TropApp
import com.trop.android.data.CollectionDetail
import com.trop.android.data.HomeItem
import com.trop.android.data.HomeSection
import com.trop.android.data.MediaCollection
import com.trop.android.data.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * Lightweight YouTube Music InnerTube API client implemented directly over OkHttp + org.json
 * for minimal footprint and full Android 5.1 (API 22) compatibility.
 */
object InnerTubeClient {

    private const val BASE_URL = "https://music.youtube.com/youtubei/v1"
    private const val CLIENT_NAME = "WEB_REMIX"
    private const val CLIENT_VERSION = "1.20250101.01.00"
    private const val ANDROID_VR_VERSION = "1.60.19"
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    suspend fun getHome(): List<HomeSection> = withContext(Dispatchers.IO) {
        val body = buildBaseContext().apply {
            put("browseId", "FEmusic_home")
        }
        val json = post("$BASE_URL/browse", body) ?: return@withContext emptyList()
        parseHomeSections(json)
    }

    suspend fun search(query: String): List<HomeItem> = withContext(Dispatchers.IO) {
        val body = buildBaseContext().apply {
            put("query", query)
        }
        val json = post("$BASE_URL/search", body) ?: return@withContext emptyList()
        parseSearchResults(json)
    }

    suspend fun getCollectionDetail(browseId: String): CollectionDetail? = withContext(Dispatchers.IO) {
        val body = buildBaseContext().apply {
            put("browseId", browseId)
        }
        val json = post("$BASE_URL/browse", body) ?: return@withContext null
        parseCollectionDetail(browseId, json)
    }

    /**
     * Resolves a direct audio stream URL for a videoId using the ANDROID_VR / ANDROID InnerTube
     * player client (returns playable AAC/M4A or Opus direct URLs without browser JS deciphering
     * whenever available).
     */
    suspend fun getAudioStreamUrl(videoId: String): String? = withContext(Dispatchers.IO) {
        val localPath = TropApp.instance.database.getLocalPath(videoId)
        if (!localPath.isNullOrBlank()) return@withContext localPath

        val candidates = listOf(
            buildPlayerBody(videoId, "ANDROID_VR", ANDROID_VR_VERSION, "Android VR"),
            buildPlayerBody(videoId, "ANDROID_MUSIC", "7.03.52", "Android Music")
        )
        for (body in candidates) {
            val json = post("$BASE_URL/player", body, includeAuth = false) ?: continue
            val url = extractBestAudioUrl(json)
            if (!url.isNullOrBlank()) return@withContext url
        }
        null
    }

    private fun buildBaseContext(): JSONObject {
        val locale = Locale.getDefault()
        val hl = if (locale.language == "zh") "zh-TW" else locale.language.ifBlank { "en" }
        val gl = locale.country.ifBlank { "US" }
        return JSONObject().put(
            "context",
            JSONObject().put(
                "client",
                JSONObject()
                    .put("clientName", CLIENT_NAME)
                    .put("clientVersion", CLIENT_VERSION)
                    .put("hl", hl)
                    .put("gl", gl)
            )
        )
    }

    private fun buildPlayerBody(
        videoId: String,
        clientName: String,
        clientVersion: String,
        osName: String
    ): JSONObject {
        return JSONObject()
            .put("videoId", videoId)
            .put("contentCheckOk", true)
            .put("racyCheckOk", true)
            .put(
                "context",
                JSONObject().put(
                    "client",
                    JSONObject()
                        .put("clientName", clientName)
                        .put("clientVersion", clientVersion)
                        .put("osName", osName)
                        .put("hl", Locale.getDefault().language.ifBlank { "en" })
                )
            )
    }

    private fun post(url: String, body: JSONObject, includeAuth: Boolean = true): JSONObject? {
        val requestBuilder = Request.Builder()
            .url(url)
            .header("Content-Type", "application/json")
            .header("Origin", "https://music.youtube.com")
            .header("Referer", "https://music.youtube.com/")
            .header(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 5.1.1) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/95.0.4638.74 Mobile Safari/537.36"
            )
            .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))

        if (includeAuth) {
            val authStore = TropApp.instance.authStore
            authStore.cookieHeader?.takeIf { it.isNotBlank() }?.let { cookies ->
                requestBuilder.header("Cookie", cookies)
            }
            authStore.buildAuthorizationHeader()?.let { authHeader ->
                requestBuilder.header("Authorization", authHeader)
            }
        }

        return try {
            HttpClientProvider.client.newCall(requestBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) return null
                val raw = response.body?.string() ?: return null
                JSONObject(raw)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun extractBestAudioUrl(json: JSONObject): String? {
        val streamingData = json.optJSONObject("streamingData") ?: return null
        val adaptive = streamingData.optJSONArray("adaptiveFormats") ?: JSONArray()
        val formats = mutableListOf<JSONObject>()
        for (i in 0 until adaptive.length()) {
            val item = adaptive.optJSONObject(i) ?: continue
            val mime = item.optString("mimeType")
            val url = item.optString("url")
            if (url.isNotBlank() && mime.startsWith("audio/")) {
                formats.add(item)
            }
        }
        // Prefer M4A (audio/mp4) on Android 5.1 MediaPlayer for best hardware codec compatibility.
        val preferred = formats
            .filter { it.optString("mimeType").startsWith("audio/mp4") }
            .maxByOrNull { it.optInt("bitrate", 0) }
            ?: formats.maxByOrNull { it.optInt("bitrate", 0) }

        if (preferred != null) return preferred.optString("url")

        val muxed = streamingData.optJSONArray("formats") ?: return null
        for (i in 0 until muxed.length()) {
            val url = muxed.optJSONObject(i)?.optString("url")
            if (!url.isNullOrBlank()) return url
        }
        return null
    }

    private fun parseHomeSections(root: JSONObject): List<HomeSection> {
        val sections = mutableListOf<HomeSection>()
        val tabs = root.optJSONObject("contents")
            ?.optJSONObject("singleColumnBrowseResultsRenderer")
            ?.optJSONArray("tabs") ?: return sections

        val contentList = tabs.optJSONObject(0)
            ?.optJSONObject("tabRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("sectionListRenderer")
            ?.optJSONArray("contents") ?: return sections

        for (i in 0 until contentList.length()) {
            val carousel = contentList.optJSONObject(i)
                ?.optJSONObject("musicCarouselShelfRenderer") ?: continue
            val headerTitle = carousel.optJSONObject("header")
                ?.optJSONObject("musicCarouselShelfBasicHeaderRenderer")
                ?.optJSONObject("title")
                ?.let { extractRunsText(it) }
                ?: continue

            val items = mutableListOf<HomeItem>()
            val rawContents = carousel.optJSONArray("contents") ?: continue
            for (j in 0 until rawContents.length()) {
                val obj = rawContents.optJSONObject(j) ?: continue
                obj.optJSONObject("musicTwoRowItemRenderer")?.let { twoRow ->
                    parseTwoRowItem(twoRow)?.let { items.add(it) }
                }
                obj.optJSONObject("musicResponsiveListItemRenderer")?.let { row ->
                    parseResponsiveSong(row)?.let { items.add(HomeItem.SongItem(it)) }
                }
            }
            if (items.isNotEmpty()) {
                sections.add(HomeSection(title = headerTitle, items = items))
            }
        }
        return sections
    }

    private fun parseSearchResults(root: JSONObject): List<HomeItem> {
        val results = mutableListOf<HomeItem>()
        val tabs = root.optJSONObject("contents")
            ?.optJSONObject("tabbedSearchResultsRenderer")
            ?.optJSONArray("tabs") ?: return results

        val sections = tabs.optJSONObject(0)
            ?.optJSONObject("tabRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("sectionListRenderer")
            ?.optJSONArray("contents") ?: return results

        for (i in 0 until sections.length()) {
            val shelf = sections.optJSONObject(i)?.optJSONObject("musicShelfRenderer")
                ?: sections.optJSONObject(i)?.optJSONObject("musicCardShelfRenderer")
                ?: continue
            val contents = shelf.optJSONArray("contents") ?: continue
            for (j in 0 until contents.length()) {
                val renderer = contents.optJSONObject(j)
                    ?.optJSONObject("musicResponsiveListItemRenderer") ?: continue
                val song = parseResponsiveSong(renderer)
                if (song != null) {
                    results.add(HomeItem.SongItem(song))
                } else {
                    parseResponsiveCollection(renderer)?.let {
                        results.add(HomeItem.CollectionItem(it))
                    }
                }
            }
        }
        return results
    }

    private fun parseCollectionDetail(browseId: String, root: JSONObject): CollectionDetail? {
        val header = root.optJSONObject("header")?.optJSONObject("musicDetailHeaderRenderer")
            ?: root.optJSONObject("contents")
                ?.optJSONObject("twoColumnBrowseResultsRenderer")
                ?.optJSONArray("tabs")
                ?.optJSONObject(0)
                ?.optJSONObject("tabRenderer")
                ?.optJSONObject("content")
                ?.optJSONObject("sectionListRenderer")
                ?.optJSONArray("contents")
                ?.optJSONObject(0)
                ?.optJSONObject("musicResponsiveHeaderRenderer")

        val title = header?.optJSONObject("title")?.let { extractRunsText(it) } ?: "Playlist"
        val subtitle = header?.optJSONObject("subtitle")?.let { extractRunsText(it) } ?: ""
        val thumb = header?.optJSONObject("thumbnail")
            ?.let { findBestThumbnail(it) }

        val songs = mutableListOf<Song>()
        val sectionLists = mutableListOf<JSONArray>()
        root.optJSONObject("contents")
            ?.optJSONObject("singleColumnBrowseResultsRenderer")
            ?.optJSONArray("tabs")
            ?.optJSONObject(0)
            ?.optJSONObject("tabRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("sectionListRenderer")
            ?.optJSONArray("contents")
            ?.let { sectionLists.add(it) }

        root.optJSONObject("contents")
            ?.optJSONObject("twoColumnBrowseResultsRenderer")
            ?.optJSONObject("secondaryContents")
            ?.optJSONObject("sectionListRenderer")
            ?.optJSONArray("contents")
            ?.let { sectionLists.add(it) }

        for (sections in sectionLists) {
            for (i in 0 until sections.length()) {
                val shelf = sections.optJSONObject(i)
                    ?.optJSONObject("musicShelfRenderer")
                    ?: sections.optJSONObject(i)?.optJSONObject("musicPlaylistShelfRenderer")
                    ?: continue
                val items = shelf.optJSONArray("contents") ?: continue
                for (j in 0 until items.length()) {
                    val renderer = items.optJSONObject(j)
                        ?.optJSONObject("musicResponsiveListItemRenderer") ?: continue
                    parseResponsiveSong(renderer, fallbackThumb = thumb)?.let { songs.add(it) }
                }
            }
        }

        return CollectionDetail(
            browseId = browseId,
            title = title,
            subtitle = subtitle,
            thumbnailUrl = thumb,
            songs = songs
        )
    }

    private fun parseTwoRowItem(obj: JSONObject): HomeItem? {
        val title = obj.optJSONObject("title")?.let { extractRunsText(it) } ?: return null
        val subtitle = obj.optJSONObject("subtitle")?.let { extractRunsText(it) } ?: ""
        val thumb = findBestThumbnail(obj.optJSONObject("thumbnailRenderer"))
        val nav = obj.optJSONObject("navigationEndpoint")
        val videoId = nav?.optJSONObject("watchEndpoint")?.optString("videoId")
        if (!videoId.isNullOrBlank()) {
            return HomeItem.SongItem(
                Song(
                    id = videoId,
                    title = title,
                    artist = subtitle,
                    thumbnailUrl = thumb
                )
            )
        }
        val browseEndpoint = nav?.optJSONObject("browseEndpoint")
        val browseId = browseEndpoint?.optString("browseId")
        if (!browseId.isNullOrBlank()) {
            val isAlbum = browseId.startsWith("MPRE") || browseId.startsWith("OLAK")
            return HomeItem.CollectionItem(
                MediaCollection(
                    browseId = browseId,
                    title = title,
                    subtitle = subtitle,
                    thumbnailUrl = thumb,
                    isAlbum = isAlbum
                )
            )
        }
        return null
    }

    private fun parseResponsiveSong(obj: JSONObject, fallbackThumb: String? = null): Song? {
        val videoId = obj.optJSONObject("playlistItemData")?.optString("videoId")
            ?.takeIf { it.isNotBlank() }
            ?: obj.optJSONObject("overlay")
                ?.optJSONObject("musicItemThumbnailOverlayRenderer")
                ?.optJSONObject("content")
                ?.optJSONObject("musicPlayButtonRenderer")
                ?.optJSONObject("playNavigationEndpoint")
                ?.optJSONObject("watchEndpoint")
                ?.optString("videoId")
                ?.takeIf { it.isNotBlank() }
            ?: return null

        val flex = obj.optJSONArray("flexColumns") ?: return null
        val title = flex.optJSONObject(0)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
            ?.let { extractRunsText(it) }
            ?: return null

        val subtitle = flex.optJSONObject(1)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
            ?.let { extractRunsText(it) }
            ?: ""

        val durationText = obj.optJSONArray("fixedColumns")
            ?.optJSONObject(0)
            ?.optJSONObject("musicResponsiveListItemFixedColumnRenderer")
            ?.optJSONObject("text")
            ?.let { extractRunsText(it) }

        val thumb = findBestThumbnail(obj.optJSONObject("thumbnail")) ?: fallbackThumb

        return Song(
            id = videoId,
            title = title,
            artist = subtitle.substringBefore(" • ").trim(),
            durationSec = parseDurationSeconds(durationText),
            thumbnailUrl = thumb,
            liked = TropApp.instance.database.isLiked(videoId),
            localPath = TropApp.instance.database.getLocalPath(videoId)
        )
    }

    private fun parseResponsiveCollection(obj: JSONObject): MediaCollection? {
        val browseId = obj.optJSONObject("navigationEndpoint")
            ?.optJSONObject("browseEndpoint")
            ?.optString("browseId")
            ?.takeIf { it.isNotBlank() }
            ?: return null

        val flex = obj.optJSONArray("flexColumns") ?: return null
        val title = flex.optJSONObject(0)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
            ?.let { extractRunsText(it) }
            ?: return null
        val subtitle = flex.optJSONObject(1)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
            ?.let { extractRunsText(it) }
            ?: ""
        val thumb = findBestThumbnail(obj.optJSONObject("thumbnail"))
        return MediaCollection(
            browseId = browseId,
            title = title,
            subtitle = subtitle,
            thumbnailUrl = thumb,
            isAlbum = browseId.startsWith("MPRE") || browseId.startsWith("OLAK")
        )
    }

    private fun extractRunsText(obj: JSONObject): String {
        val runs = obj.optJSONArray("runs") ?: return obj.optString("simpleText", "")
        val sb = StringBuilder()
        for (i in 0 until runs.length()) {
            sb.append(runs.optJSONObject(i)?.optString("text", "") ?: "")
        }
        return sb.toString()
    }

    private fun findBestThumbnail(obj: JSONObject?): String? {
        if (obj == null) return null
        val thumbnails = obj.optJSONArray("thumbnails")
            ?: obj.optJSONObject("musicThumbnailRenderer")
                ?.optJSONObject("thumbnail")
                ?.optJSONArray("thumbnails")
            ?: obj.optJSONObject("croppedSquareThumbnailRenderer")
                ?.optJSONObject("thumbnail")
                ?.optJSONArray("thumbnails")
            ?: obj.optJSONObject("thumbnail")
                ?.optJSONArray("thumbnails")
            ?: return null

        var bestUrl: String? = null
        var bestWidth = -1
        for (i in 0 until thumbnails.length()) {
            val t = thumbnails.optJSONObject(i) ?: continue
            val url = t.optString("url")
            val width = t.optInt("width", 0)
            if (url.isNotBlank() && width >= bestWidth) {
                bestWidth = width
                bestUrl = if (url.startsWith("//")) "https:$url" else url
            }
        }
        return bestUrl
    }

    private fun parseDurationSeconds(text: String?): Int {
        if (text.isNullOrBlank()) return 0
        val parts = text.trim().split(":").mapNotNull { it.toIntOrNull() }
        return when (parts.size) {
            2 -> parts[0] * 60 + parts[1]
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            else -> 0
        }
    }
}
