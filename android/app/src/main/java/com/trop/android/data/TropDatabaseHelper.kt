package com.trop.android.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.io.File

/**
 * Lightweight SQLite database compatible with Android 5.1+ (API 22).
 * Mirrors core tables from iOS Trop/Database/DatabaseMigrations.swift.
 */
class TropDatabaseHelper(context: Context) :
    SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS song (
                id TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                artist TEXT NOT NULL,
                album TEXT NOT NULL DEFAULT '',
                duration INTEGER NOT NULL DEFAULT 0,
                thumbnail_url TEXT,
                liked INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS downloaded_track (
                id TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                artist TEXT NOT NULL,
                duration INTEGER NOT NULL DEFAULT 0,
                thumbnail_url TEXT,
                local_path TEXT NOT NULL,
                downloaded_at INTEGER NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS playlist (
                id TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                subtitle TEXT NOT NULL DEFAULT '',
                thumbnail_url TEXT,
                is_album INTEGER NOT NULL DEFAULT 0,
                bookmarked_at INTEGER NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS event (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                song_id TEXT NOT NULL,
                played_at INTEGER NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS search_history (
                query TEXT PRIMARY KEY,
                timestamp INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        onCreate(db)
    }

    fun upsertSong(song: Song, preserveLiked: Boolean = true) {
        val db = writableDatabase
        val existingLiked = if (preserveLiked) isLiked(song.id) else song.liked
        val values = ContentValues().apply {
            put("id", song.id)
            put("title", song.title)
            put("artist", song.artist)
            put("album", song.album)
            put("duration", song.durationSec)
            put("thumbnail_url", song.thumbnailUrl)
            put("liked", if (existingLiked) 1 else 0)
            put("updated_at", System.currentTimeMillis())
        }
        db.insertWithOnConflict("song", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun isLiked(songId: String): Boolean {
        val cursor = readableDatabase.rawQuery(
            "SELECT liked FROM song WHERE id = ? LIMIT 1",
            arrayOf(songId)
        )
        return cursor.use {
            if (it.moveToFirst()) it.getInt(0) == 1 else false
        }
    }

    fun setLiked(song: Song, liked: Boolean) {
        val values = ContentValues().apply {
            put("id", song.id)
            put("title", song.title)
            put("artist", song.artist)
            put("album", song.album)
            put("duration", song.durationSec)
            put("thumbnail_url", song.thumbnailUrl)
            put("liked", if (liked) 1 else 0)
            put("updated_at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("song", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun getLikedSongs(): List<Song> {
        val cursor = readableDatabase.rawQuery(
            """
            SELECT s.id, s.title, s.artist, s.album, s.duration, s.thumbnail_url, s.liked, d.local_path
            FROM song s
            LEFT JOIN downloaded_track d ON s.id = d.id
            WHERE s.liked = 1
            ORDER BY s.updated_at DESC
            """.trimIndent(),
            null
        )
        return cursor.use { readSongs(it) }
    }

    fun recordPlay(song: Song) {
        upsertSong(song, preserveLiked = true)
        val values = ContentValues().apply {
            put("song_id", song.id)
            put("played_at", System.currentTimeMillis())
        }
        writableDatabase.insert("event", null, values)
    }

    fun getHistory(limit: Int = 50): List<Song> {
        val cursor = readableDatabase.rawQuery(
            """
            SELECT s.id, s.title, s.artist, s.album, s.duration, s.thumbnail_url, s.liked, d.local_path
            FROM event e
            INNER JOIN song s ON e.song_id = s.id
            LEFT JOIN downloaded_track d ON s.id = d.id
            GROUP BY s.id
            ORDER BY MAX(e.played_at) DESC
            LIMIT ?
            """.trimIndent(),
            arrayOf(limit.toString())
        )
        return cursor.use { readSongs(it) }
    }

    fun saveDownload(song: Song, localPath: String) {
        upsertSong(song, preserveLiked = true)
        val values = ContentValues().apply {
            put("id", song.id)
            put("title", song.title)
            put("artist", song.artist)
            put("duration", song.durationSec)
            put("thumbnail_url", song.thumbnailUrl)
            put("local_path", localPath)
            put("downloaded_at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict(
            "downloaded_track",
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun getLocalPath(songId: String): String? {
        val cursor = readableDatabase.rawQuery(
            "SELECT local_path FROM downloaded_track WHERE id = ? LIMIT 1",
            arrayOf(songId)
        )
        return cursor.use {
            if (it.moveToFirst()) {
                val path = it.getString(0)
                if (!path.isNullOrBlank() && File(path).exists()) path else null
            } else {
                null
            }
        }
    }

    fun getDownloadedSongs(): List<Song> {
        val cursor = readableDatabase.rawQuery(
            """
            SELECT d.id, d.title, d.artist, '', d.duration, d.thumbnail_url,
                   COALESCE(s.liked, 0), d.local_path
            FROM downloaded_track d
            LEFT JOIN song s ON d.id = s.id
            ORDER BY d.downloaded_at DESC
            """.trimIndent(),
            null
        )
        return cursor.use { readSongs(it).filter { song -> song.localPath?.let { p -> File(p).exists() } == true } }
    }

    fun clearDownloads(): Int {
        var count = 0
        val tracks = getDownloadedSongs()
        for (track in tracks) {
            track.localPath?.let { path ->
                val f = File(path)
                if (f.exists() && f.delete()) count++
            }
        }
        writableDatabase.delete("downloaded_track", null, null)
        return count
    }

    fun savePlaylist(collection: MediaCollection) {
        val values = ContentValues().apply {
            put("id", collection.browseId)
            put("title", collection.title)
            put("subtitle", collection.subtitle)
            put("thumbnail_url", collection.thumbnailUrl)
            put("is_album", if (collection.isAlbum) 1 else 0)
            put("bookmarked_at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("playlist", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun getSavedPlaylists(): List<MediaCollection> {
        val cursor = readableDatabase.rawQuery(
            "SELECT id, title, subtitle, thumbnail_url, is_album FROM playlist ORDER BY bookmarked_at DESC",
            null
        )
        return cursor.use {
            val result = mutableListOf<MediaCollection>()
            while (it.moveToNext()) {
                result.add(
                    MediaCollection(
                        browseId = it.getString(0),
                        title = it.getString(1),
                        subtitle = it.getString(2) ?: "",
                        thumbnailUrl = it.getString(3),
                        isAlbum = it.getInt(4) == 1
                    )
                )
            }
            result
        }
    }

    fun saveSearchQuery(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        val values = ContentValues().apply {
            put("query", trimmed)
            put("timestamp", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict(
            "search_history",
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun getSearchHistory(limit: Int = 15): List<String> {
        val cursor = readableDatabase.rawQuery(
            "SELECT query FROM search_history ORDER BY timestamp DESC LIMIT ?",
            arrayOf(limit.toString())
        )
        return cursor.use {
            val list = mutableListOf<String>()
            while (it.moveToNext()) {
                list.add(it.getString(0))
            }
            list
        }
    }

    private fun readSongs(cursor: android.database.Cursor): List<Song> {
        val list = mutableListOf<Song>()
        while (cursor.moveToNext()) {
            list.add(
                Song(
                    id = cursor.getString(0),
                    title = cursor.getString(1),
                    artist = cursor.getString(2),
                    album = cursor.getString(3) ?: "",
                    durationSec = cursor.getInt(4),
                    thumbnailUrl = cursor.getString(5),
                    liked = cursor.getInt(6) == 1,
                    localPath = cursor.getString(7)
                )
            )
        }
        return list
    }

    companion object {
        private const val DB_NAME = "trop.db"
        private const val DB_VERSION = 1
    }
}
