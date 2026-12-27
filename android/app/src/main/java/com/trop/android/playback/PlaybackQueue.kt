package com.trop.android.playback

import com.trop.android.data.Song

object PlaybackQueue {
    private val items = mutableListOf<Song>()
    var currentIndex: Int = -1
        private set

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

    fun playNext(): Song? {
        if (items.isEmpty()) return null
        return if (currentIndex < items.lastIndex) {
            currentIndex++
            items[currentIndex]
        } else {
            null
        }
    }

    fun playPrevious(): Song? {
        if (items.isEmpty()) return null
        return if (currentIndex > 0) {
            currentIndex--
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
