package com.trop.android.ui

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.ProgressBar
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.trop.android.R
import com.trop.android.TropApp
import com.trop.android.network.InnerTubeClient
import kotlinx.coroutines.launch

class SearchFragment : Fragment() {

    private lateinit var progress: ProgressBar
    private lateinit var adapter: MixedListAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_search, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val input = view.findViewById<EditText>(R.id.searchInput)
        progress = view.findViewById(R.id.searchProgress)
        val recycler = view.findViewById<RecyclerView>(R.id.recyclerSearch)

        adapter = MixedListAdapter(
            onSongClick = { song ->
                (activity as? MainActivity)?.playSong(song)
            },
            onCollectionClick = { item ->
                val intent = Intent(requireContext(), DetailActivity::class.java).apply {
                    putExtra(DetailActivity.EXTRA_BROWSE_ID, item.collection.browseId)
                    putExtra(DetailActivity.EXTRA_TITLE, item.collection.title)
                    putExtra(DetailActivity.EXTRA_SUBTITLE, item.collection.subtitle)
                    putExtra(DetailActivity.EXTRA_THUMB, item.collection.thumbnailUrl)
                }
                startActivity(intent)
            }
        )

        recycler.layoutManager = LinearLayoutManager(requireContext())
        recycler.adapter = adapter

        input.setOnEditorActionListener { v, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                val query = v.text?.toString()?.trim().orEmpty()
                if (query.isNotEmpty()) performSearch(query)
                true
            } else {
                false
            }
        }
    }

    private fun performSearch(query: String) {
        TropApp.instance.database.saveSearchQuery(query)
        progress.visibility = View.VISIBLE
        viewLifecycleOwner.lifecycleScope.launch {
            val results = InnerTubeClient.search(query)
            adapter.submitList(results)
            progress.visibility = View.GONE
        }
    }
}
