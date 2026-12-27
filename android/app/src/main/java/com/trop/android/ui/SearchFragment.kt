package com.trop.android.ui

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.ListView
import android.widget.ProgressBar
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.trop.android.R
import com.trop.android.TropApp
import com.trop.android.network.InnerTubeClient
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class SearchFragment : Fragment() {

    private lateinit var input: EditText
    private lateinit var progress: ProgressBar
    private lateinit var suggestionsList: ListView
    private lateinit var recycler: RecyclerView
    private lateinit var adapter: MixedListAdapter
    private var suggestJob: Job? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_search, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        input = view.findViewById(R.id.searchInput)
        progress = view.findViewById(R.id.searchProgress)
        suggestionsList = view.findViewById(R.id.listSuggestions)
        recycler = view.findViewById(R.id.recyclerSearch)

        adapter = MixedListAdapter(
            onSongClick = { song -> (activity as? MainActivity)?.playSong(song) },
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

        showSuggestions(TropApp.instance.database.getSearchHistory())

        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val query = s?.toString()?.trim().orEmpty()
                suggestJob?.cancel()
                if (query.isEmpty()) {
                    showSuggestions(TropApp.instance.database.getSearchHistory())
                    return
                }
                suggestJob = viewLifecycleOwner.lifecycleScope.launch {
                    delay(280L)
                    val suggestions = InnerTubeClient.getSearchSuggestions(query)
                    if (suggestions.isNotEmpty()) showSuggestions(suggestions)
                }
            }
        })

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

    private fun showSuggestions(items: List<String>) {
        if (items.isEmpty()) {
            suggestionsList.visibility = View.GONE
            return
        }
        suggestionsList.visibility = View.VISIBLE
        suggestionsList.adapter =
            ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, items)
        suggestionsList.setOnItemClickListener { _, _, position, _ ->
            val chosen = items[position]
            input.setText(chosen)
            input.setSelection(chosen.length)
            performSearch(chosen)
        }
    }

    private fun performSearch(query: String) {
        suggestJob?.cancel()
        suggestionsList.visibility = View.GONE
        TropApp.instance.database.saveSearchQuery(query)
        progress.visibility = View.VISIBLE
        viewLifecycleOwner.lifecycleScope.launch {
            val results = InnerTubeClient.search(query)
            adapter.submitList(results)
            progress.visibility = View.GONE
        }
    }
}
