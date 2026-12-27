package com.trop.android.data

data class Song(
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationSec: Int = 0,
    val thumbnailUrl: String? = null,
    val liked: Boolean = false,
    val localPath: String? = null
) {
    val isDownloaded: Boolean
        get() = !localPath.isNullOrBlank()
}

data class MediaCollection(
    val browseId: String,
    val title: String,
    val subtitle: String = "",
    val thumbnailUrl: String? = null,
    val isAlbum: Boolean = false,
    val isArtist: Boolean = false
)

data class HomeChip(
    val title: String,
    val params: String
)

data class HomeFeed(
    val chips: List<HomeChip>,
    val sections: List<HomeSection>
)

data class HomeSection(
    val title: String,
    val items: List<HomeItem>
)

sealed class HomeItem {
    data class SongItem(val song: Song) : HomeItem()
    data class CollectionItem(val collection: MediaCollection) : HomeItem()
}

data class CollectionDetail(
    val browseId: String,
    val title: String,
    val subtitle: String,
    val thumbnailUrl: String?,
    val songs: List<Song>,
    val relatedSections: List<HomeSection> = emptyList(),
    val isArtist: Boolean = false
)

data class CommentItem(
    val author: String,
    val authorThumb: String?,
    val text: String,
    val publishedTime: String,
    val likeCount: String
)

data class LyricLine(
    val text: String,
    val startTimeMs: Long?,
    val romanized: String? = null
)

data class LyricsResult(
    val provider: String,
    val lines: List<LyricLine>,
    val synced: Boolean
)

data class EqualizerPreset(
    val id: String,
    val name: String,
    val gainsDb: IntArray
)

data class SponsorSegment(
    val startSec: Double,
    val endSec: Double,
    val category: String
)

enum class RepeatMode { OFF, ALL, ONE }
enum class SleepTimerMode { OFF, DURATION, END_OF_TRACK }
