package com.trop.android.ui

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.trop.android.R
import com.trop.android.data.HomeItem
import com.trop.android.network.InnerTubeClient
import kotlinx.coroutines.launch

/**
 * Mirrors iOS Trop/Explore/ExploreView.swift (New Releases, Charts, Moods & Genres).
 */
class ExploreFragment : Fragment() {

    private lateinit var swipeRefresh: SwipeRefreshLayout
    private lateinit var emptyText: TextView
    private lateinit var adapter: HomeSectionAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_home, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        swipeRefresh = view.findViewById(R.id.swipeRefresh)
        emptyText = view.findViewById(R.id.emptyText)
        val recycler = view.findViewById<RecyclerView>(R.id.recyclerHome)

        adapter = HomeSectionAdapter { item ->
            when (item) {
                is HomeItem.SongItem -> (activity as? MainActivity)?.playSong(item.song)
                is HomeItem.CollectionItem -> {
                    val intent = Intent(requireContext(), DetailActivity::class.java).apply {
                        putExtra(DetailActivity.EXTRA_BROWSE_ID, item.collection.browseId)
                        putExtra(DetailActivity.EXTRA_TITLE, item.collection.title)
                        putExtra(DetailActivity.EXTRA_SUBTITLE, item.collection.subtitle)
                        putExtra(DetailActivity.EXTRA_THUMB, item.collection.thumbnailUrl)
                    }
                    startActivity(intent)
                }
            }
        }
        recycler.layoutManager = LinearLayoutManager(requireContext())
        recycler.adapter = adapter
        swipeRefresh.setOnRefreshListener { loadExplore() }
        loadExplore()
    }

    private fun loadExplore() {
        swipeRefresh.isRefreshing = true
        viewLifecycleOwner.lifecycleScope.launch {
            val sections = InnerTubeClient.getExplore()
            adapter.submitList(sections)
            emptyText.visibility = if (sections.isEmpty()) View.VISIBLE else View.GONE
            swipeRefresh.isRefreshing = false
        }
    }
}
