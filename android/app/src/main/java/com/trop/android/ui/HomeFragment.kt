package com.trop.android.ui

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.trop.android.R
import com.trop.android.data.HomeChip
import com.trop.android.data.HomeItem
import com.trop.android.network.InnerTubeClient
import kotlinx.coroutines.launch

class HomeFragment : Fragment() {

    private lateinit var swipeRefresh: SwipeRefreshLayout
    private lateinit var emptyText: TextView
    private lateinit var chipsScroll: HorizontalScrollView
    private lateinit var chipsRow: LinearLayout
    private lateinit var adapter: HomeSectionAdapter
    private var activeParams: String? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_home, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        swipeRefresh = view.findViewById(R.id.swipeRefresh)
        emptyText = view.findViewById(R.id.emptyText)
        chipsScroll = view.findViewById(R.id.chipsScroll)
        chipsRow = view.findViewById(R.id.chipsRow)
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

        swipeRefresh.setOnRefreshListener { loadHome(activeParams) }
        loadHome(null)
    }

    private fun loadHome(params: String?) {
        activeParams = params
        swipeRefresh.isRefreshing = true
        viewLifecycleOwner.lifecycleScope.launch {
            val feed = InnerTubeClient.getHomeFeed(params)
            if (feed.chips.isNotEmpty() && params == null) {
                renderChips(feed.chips)
            }
            adapter.submitList(feed.sections)
            emptyText.visibility = if (feed.sections.isEmpty()) View.VISIBLE else View.GONE
            swipeRefresh.isRefreshing = false
        }
    }

    private fun renderChips(chips: List<HomeChip>) {
        chipsRow.removeAllViews()
        chipsScroll.visibility = View.VISIBLE
        for (chip in chips) {
            val button = Button(requireContext()).apply {
                text = chip.title
                isAllCaps = false
                textSize = 12f
                setTextColor(ContextCompat.getColor(context, R.color.trop_text_primary))
                setBackgroundResource(R.drawable.bg_rounded_card)
                setPadding(28, 8, 28, 8)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    88
                ).apply { marginEnd = 12 }
                setOnClickListener {
                    val next = if (activeParams == chip.params) null else chip.params
                    loadHome(next)
                }
            }
            chipsRow.addView(button)
        }
    }
}
