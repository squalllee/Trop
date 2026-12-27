package com.trop.android.playback

import com.trop.android.data.RepeatMode
import com.trop.android.data.Song

object PlaybackQueue {
    private val items = mutableListOf<Song>()
    var currentIndex: Int = -1
        private set
    var shuffleEnabled: Boolean = false
    var repeatMode: RepeatMode = RepeatMode.OFF

    val currentSong: Song?
        get() = items.getOrNull(currentIndex)

    val all: List<Song>
        get() = items.toList()

    fun setQueue(songs: List<Song>, startIndex: Int = 0) {
        items.clear()
        items.addAll(songs)
        currentIndex = if (items.isEmpty()) -1 else startIndex.coerceIn(0, items.lastIndex)
    }

    fun enqueue(song: Song) {
        items.add(song)
        if (currentIndex == -1) currentIndex = 0
    }

    fun toggleShuffle(): Boolean {
        shuffleEnabled = !shuffleEnabled
        return shuffleEnabled
    }

    fun cycleRepeatMode(): RepeatMode {
        repeatMode = when (repeatMode) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
        return repeatMode
    }

    fun playNext(fromCompletion: Boolean = false): Song? {
        if (items.isEmpty()) return null
        if (fromCompletion && repeatMode == RepeatMode.ONE) {
            return items.getOrNull(currentIndex)
        }
        if (shuffleEnabled && items.size > 1) {
            val candidates = items.indices.filter { it != currentIndex }
            currentIndex = candidates.random()
            return items[currentIndex]
        }
        return if (currentIndex < items.lastIndex) {
            currentIndex++
            items[currentIndex]
        } else if (repeatMode == RepeatMode.ALL) {
            currentIndex = 0
            items[0]
        } else {
            null
        }
    }

    fun playPrevious(): Song? {
        if (items.isEmpty()) return null
        return if (currentIndex > 0) {
            currentIndex--
            items[currentIndex]
        } else if (repeatMode == RepeatMode.ALL) {
            currentIndex = items.lastIndex
            items[currentIndex]
        } else {
            items.firstOrNull()
        }
    }

    fun selectIndex(index: Int): Song? {
        if (index !in items.indices) return null
        currentIndex = index
        return items[currentIndex]
    }
}
