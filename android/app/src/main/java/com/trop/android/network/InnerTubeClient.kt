package com.trop.android.network

import com.trop.android.TropApp
import com.trop.android.data.CollectionDetail
import com.trop.android.data.CommentItem
import com.trop.android.data.HomeChip
import com.trop.android.data.HomeFeed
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
 * YouTube Music InnerTube API client supporting Home (with chips), Explore, Search + Suggestions,
 * Album/Playlist/Artist detail, Account library sync, Likes sync, Comments, Audio & Video streams.
 */
object InnerTubeClient {

    private const val BASE_URL = "https://music.youtube.com/youtubei/v1"
    private const val YT_BASE_URL = "https://www.youtube.com/youtubei/v1"
    private const val CLIENT_NAME = "WEB_REMIX"
    private const val CLIENT_VERSION = "1.20250101.01.00"
    private const val ANDROID_VR_VERSION = "1.60.19"
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    suspend fun getHomeFeed(params: String? = null): HomeFeed = withContext(Dispatchers.IO) {
        val body = buildBaseContext().apply {
            put("browseId", "FEmusic_home")
            if (!params.isNullOrBlank()) put("params", params)
        }
        val json = post("$BASE_URL/browse", body) ?: return@withContext HomeFeed(emptyList(), emptyList())
        HomeFeed(chips = parseChips(json), sections = parseHomeSections(json))
    }

    suspend fun getHome(): List<HomeSection> = getHomeFeed().sections

    suspend fun getExplore(): List<HomeSection> = withContext(Dispatchers.IO) {
        val body = buildBaseContext().apply {
            put("browseId", "FEmusic_explore")
        }
        val json = post("$BASE_URL/browse", body) ?: return@withContext emptyList()
        parseHomeSections(json)
    }

    suspend fun getSearchSuggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val body = buildBaseContext().apply { put("input", query) }
        val json = post("$BASE_URL/music/get_search_suggestions", body) ?: return@withContext emptyList()
        val suggestions = mutableListOf<String>()
        val contents = json.optJSONArray("contents") ?: return@withContext emptyList()
        for (i in 0 until contents.length()) {
            val section = contents.optJSONObject(i)
                ?.optJSONObject("searchSuggestionsSectionRenderer")
                ?.optJSONArray("contents") ?: continue
            for (j in 0 until section.length()) {
                val item = section.optJSONObject(j)
                    ?.optJSONObject("searchSuggestionRenderer")
                    ?.optJSONObject("suggestion")
                    ?.let { extractRunsText(it) }
                if (!item.isNullOrBlank()) suggestions.add(item)
            }
        }
        suggestions.distinct().take(10)
    }

    suspend fun search(query: String): List<HomeItem> = withContext(Dispatchers.IO) {
        val body = buildBaseContext().apply { put("query", query) }
        val json = post("$BASE_URL/search", body) ?: return@withContext emptyList()
        parseSearchResults(json)
    }

    suspend fun getAccountPlaylists(): List<MediaCollection> = withContext(Dispatchers.IO) {
        if (!TropApp.instance.authStore.isSignedIn) return@withContext emptyList()
        val body = buildBaseContext().apply { put("browseId", "FEmusic_liked_playlists") }
        val json = post("$BASE_URL/browse", body) ?: return@withContext emptyList()
        val collections = mutableListOf<MediaCollection>()
        val tabs = json.optJSONObject("contents")
            ?.optJSONObject("singleColumnBrowseResultsRenderer")
            ?.optJSONArray("tabs") ?: return@withContext emptyList()
        val sections = tabs.optJSONObject(0)
            ?.optJSONObject("tabRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("sectionListRenderer")
            ?.optJSONArray("contents") ?: return@withContext emptyList()
        for (i in 0 until sections.length()) {
            val grid = sections.optJSONObject(i)?.optJSONObject("gridRenderer")?.optJSONArray("items") ?: continue
            for (j in 0 until grid.length()) {
                val item = grid.optJSONObject(j)?.optJSONObject("musicTwoRowItemRenderer") ?: continue
                val parsed = parseTwoRowItem(item)
                if (parsed is HomeItem.CollectionItem) collections.add(parsed.collection)
            }
        }
        collections
    }

    suspend fun getCollectionDetail(browseId: String): CollectionDetail? = withContext(Dispatchers.IO) {
        val body = buildBaseContext().apply { put("browseId", browseId) }
        val json = post("$BASE_URL/browse", body) ?: return@withContext null
        parseCollectionDetail(browseId, json)
    }

    suspend fun syncLikeStatus(videoId: String, liked: Boolean): Boolean = withContext(Dispatchers.IO) {
        if (!TropApp.instance.authStore.isSignedIn) return@withContext false
        val endpoint = if (liked) "like/like" else "like/removelike"
        val body = buildBaseContext().apply {
            put("target", JSONObject().put("videoId", videoId))
        }
        post("$BASE_URL/$endpoint", body, includeAuth = true) != null
    }

    suspend fun getComments(videoId: String): List<CommentItem> = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("videoId", videoId)
            .put(
                "context",
                JSONObject().put(
                    "client",
                    JSONObject()
                        .put("clientName", "WEB")
                        .put("clientVersion", "2.20250101.00.00")
                        .put("hl", Locale.getDefault().language.ifBlank { "en" })
                )
            )
        val nextJson = post("$YT_BASE_URL/next", body, includeAuth = false) ?: return@withContext emptyList()
        val token = findCommentsContinuation(nextJson) ?: return@withContext emptyList()

        val contBody = JSONObject(body.toString()).put("continuation", token)
        contBody.remove("videoId")
        val contJson = post("$YT_BASE_URL/next", contBody, includeAuth = false) ?: return@withContext emptyList()
        parseComments(contJson)
    }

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

    suspend fun getVideoStreamUrl(videoId: String): String? = withContext(Dispatchers.IO) {
        val body = buildPlayerBody(videoId, "ANDROID_VR", ANDROID_VR_VERSION, "Android VR")
        val json = post("$BASE_URL/player", body, includeAuth = false) ?: return@withContext null
        val streamingData = json.optJSONObject("streamingData") ?: return@withContext null
        val formats = streamingData.optJSONArray("formats") ?: return@withContext null
        var bestUrl: String? = null
        var bestHeight = -1
        for (i in 0 until formats.length()) {
            val item = formats.optJSONObject(i) ?: continue
            val mime = item.optString("mimeType")
            val url = item.optString("url")
            val height = item.optInt("height", 0)
            if (url.isNotBlank() && mime.startsWith("video/mp4") && height >= bestHeight) {
                bestHeight = height
                bestUrl = url
            }
        }
        bestUrl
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
            if (item.optString("url").isNotBlank() && item.optString("mimeType").startsWith("audio/")) {
                formats.add(item)
            }
        }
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

    private fun parseChips(root: JSONObject): List<HomeChip> {
        val chips = mutableListOf<HomeChip>()
        val rawChips = root.optJSONObject("contents")
            ?.optJSONObject("singleColumnBrowseResultsRenderer")
            ?.optJSONArray("tabs")
            ?.optJSONObject(0)
            ?.optJSONObject("tabRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("sectionListRenderer")
            ?.optJSONObject("header")
            ?.optJSONObject("chipCloudRenderer")
            ?.optJSONArray("chips") ?: return chips

        for (i in 0 until rawChips.length()) {
            val renderer = rawChips.optJSONObject(i)?.optJSONObject("chipCloudChipRenderer") ?: continue
            val text = renderer.optJSONObject("text")?.let { extractRunsText(it) } ?: continue
            val params = renderer.optJSONObject("navigationEndpoint")
                ?.optJSONObject("browseEndpoint")
                ?.optString("params")
                ?: continue
            if (text.isNotBlank() && params.isNotBlank()) {
                chips.add(HomeChip(title = text, params = params))
            }
        }
        return chips
    }

    private fun parseHomeSections(root: JSONObject): List<HomeSection> {
        val sections = mutableListOf<HomeSection>()
        val contentList = root.optJSONObject("contents")
            ?.optJSONObject("singleColumnBrowseResultsRenderer")
            ?.optJSONArray("tabs")
            ?.optJSONObject(0)
            ?.optJSONObject("tabRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("sectionListRenderer")
            ?.optJSONArray("contents") ?: return sections

        for (i in 0 until contentList.length()) {
            val obj = contentList.optJSONObject(i) ?: continue
            val carousel = obj.optJSONObject("musicCarouselShelfRenderer")
            if (carousel != null) {
                val headerTitle = carousel.optJSONObject("header")
                    ?.optJSONObject("musicCarouselShelfBasicHeaderRenderer")
                    ?.optJSONObject("title")
                    ?.let { extractRunsText(it) }
                    ?: continue
                val items = mutableListOf<HomeItem>()
                val rawContents = carousel.optJSONArray("contents") ?: continue
                for (j in 0 until rawContents.length()) {
                    val entry = rawContents.optJSONObject(j) ?: continue
                    entry.optJSONObject("musicTwoRowItemRenderer")?.let { twoRow ->
                        parseTwoRowItem(twoRow)?.let { items.add(it) }
                    }
                    entry.optJSONObject("musicResponsiveListItemRenderer")?.let { row ->
                        parseResponsiveSong(row)?.let { items.add(HomeItem.SongItem(it)) }
                    }
                }
                if (items.isNotEmpty()) sections.add(HomeSection(headerTitle, items))
            } else {
                val grid = obj.optJSONObject("gridRenderer") ?: continue
                val title = grid.optJSONObject("header")
                    ?.optJSONObject("gridHeaderRenderer")
                    ?.optJSONObject("title")
                    ?.let { extractRunsText(it) } ?: "Explore"
                val rawItems = grid.optJSONArray("items") ?: continue
                val items = mutableListOf<HomeItem>()
                for (j in 0 until rawItems.length()) {
                    val entry = rawItems.optJSONObject(j) ?: continue
                    entry.optJSONObject("musicTwoRowItemRenderer")?.let {
                        parseTwoRowItem(it)?.let { parsed -> items.add(parsed) }
                    }
                }
                if (items.isNotEmpty()) sections.add(HomeSection(title, items))
            }
        }
        return sections
    }

    private fun parseSearchResults(root: JSONObject): List<HomeItem> {
        val results = mutableListOf<HomeItem>()
        val sections = root.optJSONObject("contents")
            ?.optJSONObject("tabbedSearchResultsRenderer")
            ?.optJSONArray("tabs")
            ?.optJSONObject(0)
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
        val isArtist = browseId.startsWith("UC")
        val headerObj = root.optJSONObject("header")
        val header = headerObj?.optJSONObject("musicImmersiveHeaderRenderer")
            ?: headerObj?.optJSONObject("musicDetailHeaderRenderer")
            ?: headerObj?.optJSONObject("musicVisualHeaderRenderer")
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

        val title = header?.optJSONObject("title")?.let { extractRunsText(it) } ?: "Detail"
        val subtitle = header?.optJSONObject("subtitle")?.let { extractRunsText(it) }
            ?: header?.optJSONObject("description")?.let { extractRunsText(it) }
            ?: ""
        val thumb = header?.optJSONObject("thumbnail")?.let { findBestThumbnail(it) }

        val songs = mutableListOf<Song>()
        val related = mutableListOf<HomeSection>()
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
                val entry = sections.optJSONObject(i) ?: continue
                val shelf = entry.optJSONObject("musicShelfRenderer")
                    ?: entry.optJSONObject("musicPlaylistShelfRenderer")
                if (shelf != null) {
                    val items = shelf.optJSONArray("contents") ?: continue
                    for (j in 0 until items.length()) {
                        val renderer = items.optJSONObject(j)
                            ?.optJSONObject("musicResponsiveListItemRenderer") ?: continue
                        parseResponsiveSong(renderer, fallbackThumb = thumb)?.let { songs.add(it) }
                    }
                }
                val carousel = entry.optJSONObject("musicCarouselShelfRenderer")
                if (carousel != null) {
                    val cTitle = carousel.optJSONObject("header")
                        ?.optJSONObject("musicCarouselShelfBasicHeaderRenderer")
                        ?.optJSONObject("title")
                        ?.let { extractRunsText(it) } ?: continue
                    val rawItems = carousel.optJSONArray("contents") ?: continue
                    val items = mutableListOf<HomeItem>()
                    for (j in 0 until rawItems.length()) {
                        val itemObj = rawItems.optJSONObject(j) ?: continue
                        itemObj.optJSONObject("musicTwoRowItemRenderer")?.let {
                            parseTwoRowItem(it)?.let { p -> items.add(p) }
                        }
                    }
                    if (items.isNotEmpty()) related.add(HomeSection(cTitle, items))
                }
            }
        }

        return CollectionDetail(
            browseId = browseId,
            title = title,
            subtitle = subtitle,
            thumbnailUrl = thumb,
            songs = songs,
            relatedSections = related,
            isArtist = isArtist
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
        val browseId = nav?.optJSONObject("browseEndpoint")?.optString("browseId")
        if (!browseId.isNullOrBlank()) {
            return HomeItem.CollectionItem(
                MediaCollection(
                    browseId = browseId,
                    title = title,
                    subtitle = subtitle,
                    thumbnailUrl = thumb,
                    isAlbum = browseId.startsWith("MPRE") || browseId.startsWith("OLAK"),
                    isArtist = browseId.startsWith("UC")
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
            ?.let { extractRunsText(it) } ?: return null

        val subtitle = flex.optJSONObject(1)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
            ?.let { extractRunsText(it) } ?: ""

        val durationText = obj.optJSONArray("fixedColumns")
            ?.optJSONObject(0)
            ?.optJSONObject("musicResponsiveListItemFixedColumnRenderer")
            ?.optJSONObject("text")
            ?.let { extractRunsText(it) }

        return Song(
            id = videoId,
            title = title,
            artist = subtitle.substringBefore(" • ").trim(),
            durationSec = parseDurationSeconds(durationText),
            thumbnailUrl = findBestThumbnail(obj.optJSONObject("thumbnail")) ?: fallbackThumb,
            liked = TropApp.instance.database.isLiked(videoId),
            localPath = TropApp.instance.database.getLocalPath(videoId)
        )
    }

    private fun parseResponsiveCollection(obj: JSONObject): MediaCollection? {
        val browseId = obj.optJSONObject("navigationEndpoint")
            ?.optJSONObject("browseEndpoint")
            ?.optString("browseId")
            ?.takeIf { it.isNotBlank() } ?: return null

        val flex = obj.optJSONArray("flexColumns") ?: return null
        val title = flex.optJSONObject(0)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
            ?.let { extractRunsText(it) } ?: return null
        val subtitle = flex.optJSONObject(1)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
            ?.let { extractRunsText(it) } ?: ""
        return MediaCollection(
            browseId = browseId,
            title = title,
            subtitle = subtitle,
            thumbnailUrl = findBestThumbnail(obj.optJSONObject("thumbnail")),
            isAlbum = browseId.startsWith("MPRE") || browseId.startsWith("OLAK"),
            isArtist = browseId.startsWith("UC")
        )
    }

    private fun findCommentsContinuation(root: JSONObject): String? {
        val results = root.optJSONObject("contents")
            ?.optJSONObject("twoColumnWatchNextResults")
            ?.optJSONObject("results")
            ?.optJSONObject("results")
            ?.optJSONArray("contents") ?: return null
        for (i in 0 until results.length()) {
            val section = results.optJSONObject(i)?.optJSONObject("itemSectionRenderer") ?: continue
            if (section.optString("sectionIdentifier") == "comment-item-section") {
                val items = section.optJSONArray("contents") ?: continue
                for (j in 0 until items.length()) {
                    val token = items.optJSONObject(j)
                        ?.optJSONObject("continuationItemRenderer")
                        ?.optJSONObject("continuationEndpoint")
                        ?.optJSONObject("continuationCommand")
                        ?.optString("token")
                    if (!token.isNullOrBlank()) return token
                }
            }
        }
        return null
    }

    private fun parseComments(root: JSONObject): List<CommentItem> {
        val comments = mutableListOf<CommentItem>()
        val endpoints = root.optJSONArray("onResponseReceivedEndpoints") ?: return comments
        for (i in 0 until endpoints.length()) {
            val items = endpoints.optJSONObject(i)
                ?.optJSONObject("reloadContinuationItemsCommand")
                ?.optJSONArray("continuationItems") ?: continue
            for (j in 0 until items.length()) {
                val thread = items.optJSONObject(j)?.optJSONObject("commentThreadRenderer") ?: continue
                val renderer = thread.optJSONObject("comment")?.optJSONObject("commentRenderer") ?: continue
                val author = renderer.optJSONObject("authorText")?.optString("simpleText", "") ?: ""
                val text = renderer.optJSONObject("contentText")?.let { extractRunsText(it) } ?: ""
                val time = renderer.optJSONObject("publishedTimeText")?.let { extractRunsText(it) } ?: ""
                val likes = renderer.optJSONObject("voteCount")?.optString("simpleText", "") ?: ""
                val thumb = findBestThumbnail(renderer.optJSONObject("authorThumbnail"))
                if (text.isNotBlank()) {
                    comments.add(CommentItem(author, thumb, text, time, likes))
                }
            }
        }
        return comments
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
