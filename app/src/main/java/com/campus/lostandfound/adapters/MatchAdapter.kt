package com.campus.lostandfound.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.campus.lostandfound.R
import com.campus.lostandfound.models.MatchResult

/**
 * RecyclerView Adapter for displaying AI-generated match results.
 * Shows confidence percentage, matched item name, AI explanation, and dismiss button.
 */
class MatchAdapter(
    private val matches: MutableList<MatchResult>,
    private val onDismissClick: (MatchResult) -> Unit
) : RecyclerView.Adapter<MatchAdapter.MatchViewHolder>() {

    class MatchViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val progressConfidence: ProgressBar = itemView.findViewById(R.id.progressConfidence)
        val tvConfidencePercent: TextView = itemView.findViewById(R.id.tvConfidencePercent)
        val tvMatchItemName: TextView = itemView.findViewById(R.id.tvMatchItemName)
        val tvMatchReason: TextView = itemView.findViewById(R.id.tvMatchReason)
        val btnDismissMatch: ImageView = itemView.findViewById(R.id.btnDismissMatch)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MatchViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_match_card, parent, false)
        return MatchViewHolder(view)
    }

    override fun onBindViewHolder(holder: MatchViewHolder, position: Int) {
        val match = matches[position]
        val context = holder.itemView.context

        // Set confidence
        holder.progressConfidence.progress = match.confidence
        holder.tvConfidencePercent.text = context.getString(R.string.confidence_percent, match.confidence)

        // Color-code confidence
        val confidenceColor = when {
            match.confidence >= 80 -> ContextCompat.getColor(context, R.color.confidence_high)
            match.confidence >= 60 -> ContextCompat.getColor(context, R.color.confidence_medium)
            else -> ContextCompat.getColor(context, R.color.confidence_low)
        }
        holder.tvConfidencePercent.setTextColor(confidenceColor)

        // Set match info
        holder.tvMatchItemName.text = context.getString(R.string.match_found_item, match.foundItemName)
        holder.tvMatchReason.text = match.reason

        // Dismiss handler
        holder.btnDismissMatch.setOnClickListener {
            onDismissClick(match)
        }

        // Entrance animation
        holder.itemView.alpha = 0f
        holder.itemView.animate()
            .alpha(1f)
            .setDuration(300)
            .setStartDelay((position * 80).toLong().coerceAtMost(240))
            .start()
    }

    override fun getItemCount(): Int = matches.size

    fun removeMatch(match: MatchResult) {
        val index = matches.indexOfFirst { it.id == match.id }
        if (index != -1) {
            matches.removeAt(index)
            notifyItemRemoved(index)
        }
    }
}
