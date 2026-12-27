package com.trop.android.ui

import android.content.Context
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.trop.android.R
import com.trop.android.network.InnerTubeClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Mirrors iOS Trop/Audio/Comments/CommentsSheet.swift using a Material BottomSheetDialog.
 */
object CommentsSheet {

    fun show(context: Context, scope: CoroutineScope, videoId: String) {
        val dialog = BottomSheetDialog(context)
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(ContextCompat.getColor(context, R.color.trop_surface_dark))
            setPadding(0, 24, 0, 24)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val title = TextView(context).apply {
            text = context.getString(R.string.comments)
            textSize = 18f
            setTextColor(ContextCompat.getColor(context, R.color.trop_text_primary))
            setPadding(48, 0, 48, 24)
        }
        val progress = ProgressBar(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = android.view.Gravity.CENTER_HORIZONTAL
                bottomMargin = 24
            }
        }
        val emptyView = TextView(context).apply {
            text = context.getString(R.string.no_comments)
            setTextColor(ContextCompat.getColor(context, R.color.trop_text_secondary))
            setPadding(48, 16, 48, 48)
            visibility = android.view.View.GONE
        }
        val recycler = RecyclerView(context).apply {
            layoutManager = LinearLayoutManager(context)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                900
            )
        }
        val adapter = CommentAdapter()
        recycler.adapter = adapter

        container.addView(title)
        container.addView(progress)
        container.addView(emptyView)
        container.addView(recycler)
        dialog.setContentView(container)
        dialog.show()

        scope.launch {
            val comments = InnerTubeClient.getComments(videoId)
            progress.visibility = android.view.View.GONE
            if (comments.isEmpty()) {
                emptyView.visibility = android.view.View.VISIBLE
                recycler.visibility = android.view.View.GONE
            } else {
                adapter.submitList(comments)
            }
        }
    }
}
