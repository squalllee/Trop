package com.trop.android.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.trop.android.R
import com.trop.android.TropApp
import com.trop.android.data.Song
import com.trop.android.download.TropDownloadManager
import kotlinx.coroutines.launch

class LibraryFragment : Fragment() {

    private enum class Tab { LIKED, DOWNLOADS, HISTORY }

    private var activeTab = Tab.LIKED
    private lateinit var emptyText: TextView
    private lateinit var adapter: SongAdapter
    private var currentSongs: List<Song> = emptyList()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_library, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        emptyText = view.findViewById(R.id.emptyLibrary)
        val recycler = view.findViewById<RecyclerView>(R.id.recyclerLibrary)

        adapter = SongAdapter(
            onClick = { song, index ->
                (activity as? MainActivity)?.playSong(song, currentSongs, index)
            },
            onMoreClick = { song, anchor -> showSongMenu(song, anchor) }
        )

        recycler.layoutManager = LinearLayoutManager(requireContext())
        recycler.adapter = adapter

        view.findViewById<Button>(R.id.chipLiked).setOnClickListener {
            activeTab = Tab.LIKED
            refresh()
        }
        view.findViewById<Button>(R.id.chipDownloads).setOnClickListener {
            activeTab = Tab.DOWNLOADS
            refresh()
        }
        view.findViewById<Button>(R.id.chipHistory).setOnClickListener {
            activeTab = Tab.HISTORY
            refresh()
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        val db = TropApp.instance.database
        currentSongs = when (activeTab) {
            Tab.LIKED -> db.getLikedSongs()
            Tab.DOWNLOADS -> db.getDownloadedSongs()
            Tab.HISTORY -> db.getHistory()
        }
        adapter.submitList(currentSongs)
        emptyText.visibility = if (currentSongs.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun showSongMenu(song: Song, anchor: View) {
        val menu = PopupMenu(requireContext(), anchor)
        menu.menu.add(0, 1, 0, getString(R.string.queue))
        menu.menu.add(0, 2, 1, if (song.isDownloaded) getString(R.string.downloaded) else getString(R.string.download))
        menu.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> {
                    (activity as? MainActivity)?.enqueueSong(song)
                    Toast.makeText(requireContext(), R.string.added_to_queue, Toast.LENGTH_SHORT).show()
                }
                2 -> {
                    if (!song.isDownloaded) {
                        Toast.makeText(requireContext(), R.string.downloading, Toast.LENGTH_SHORT).show()
                        viewLifecycleOwner.lifecycleScope.launch {
                            val ok = TropDownloadManager.downloadSong(requireContext(), song)
                            Toast.makeText(
                                requireContext(),
                                if (ok) R.string.downloaded else R.string.empty_library,
                                Toast.LENGTH_SHORT
                            ).show()
                            refresh()
                        }
                    }
                }
            }
            true
        }
        menu.show()
    }
}
