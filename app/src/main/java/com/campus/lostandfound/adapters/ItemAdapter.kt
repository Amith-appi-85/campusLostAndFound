package com.campus.lostandfound.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions
import com.campus.lostandfound.R
import com.campus.lostandfound.ai.MatchService
import com.campus.lostandfound.models.Item
import com.campus.lostandfound.models.MatchResult
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * RecyclerView Adapter for displaying Lost & Found items.
 * Now includes AI match display for Lost items owned by the current user.
 */
class ItemAdapter(
    private var itemList: MutableList<Item>,
    private val currentUserEmail: String = "",
    private val onFoundClick: ((Item) -> Unit)? = null,
    private val onMarkFoundClick: ((Item) -> Unit)? = null
) : RecyclerView.Adapter<ItemAdapter.ItemViewHolder>() {

    private var lastAnimatedPosition = -1

    class ItemViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val ivItemPhoto: ImageView = itemView.findViewById(R.id.ivItemPhoto)
        val tvItemType: TextView = itemView.findViewById(R.id.tvItemType)
        val tvItemDate: TextView = itemView.findViewById(R.id.tvItemDate)
        val tvItemName: TextView = itemView.findViewById(R.id.tvItemName)
        val tvItemDescription: TextView = itemView.findViewById(R.id.tvItemDescription)
        val tvItemLocation: TextView = itemView.findViewById(R.id.tvItemLocation)
        val tvItemContact: TextView = itemView.findViewById(R.id.tvItemContact)
        val tvPostedBy: TextView = itemView.findViewById(R.id.tvPostedBy)

        // Workflow views
        val layoutFinderInfo: LinearLayout = itemView.findViewById(R.id.layoutFinderInfo)
        val tvFinderInfoTitle: TextView = itemView.findViewById(R.id.tvFinderInfoTitle)
        val tvFinderName: TextView = itemView.findViewById(R.id.tvFinderName)
        val tvFinderPhone: TextView = itemView.findViewById(R.id.tvFinderPhone)
        val tvFinderLocation: TextView = itemView.findViewById(R.id.tvFinderLocation)
        val layoutFinderLocationRow: LinearLayout = itemView.findViewById(R.id.layoutFinderLocationRow)
        val btnIFoundThis: MaterialButton = itemView.findViewById(R.id.btnIFoundThis)
        val btnMarkFound: MaterialButton = itemView.findViewById(R.id.btnMarkFound)

        // AI Matches views
        val layoutMatchesSection: LinearLayout = itemView.findViewById(R.id.layoutMatchesSection)
        val tvMatchCount: TextView = itemView.findViewById(R.id.tvMatchCount)
        val rvMatches: RecyclerView = itemView.findViewById(R.id.rvMatches)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ItemViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_card, parent, false)
        return ItemViewHolder(view)
    }

    override fun onBindViewHolder(holder: ItemViewHolder, position: Int) {
        val item = itemList[position]
        val context = holder.itemView.context

        // Set item data
        holder.tvItemName.text = item.name
        holder.tvItemDescription.text = item.description
        holder.tvItemLocation.text = item.location
        holder.tvItemDate.text = item.date
        holder.tvItemContact.text = item.contact
        holder.tvPostedBy.text = context.getString(R.string.posted_by_format, item.postedBy)

        // Image with Glide
        if (!item.imageUrl.isNullOrEmpty()) {
            holder.ivItemPhoto.visibility = View.VISIBLE
            Glide.with(context)
                .load(item.imageUrl)
                .centerCrop()
                .placeholder(android.R.drawable.ic_menu_gallery)
                .error(android.R.drawable.ic_menu_gallery)
                .transition(DrawableTransitionOptions.withCrossFade())
                .into(holder.ivItemPhoto)
        } else {
            holder.ivItemPhoto.visibility = View.GONE
        }

        setupBadge(holder, item)
        setupWorkflow(holder, item)
        setupMatchesSection(holder, item)

        // First-appearance animation
        if (position > lastAnimatedPosition) {
            holder.itemView.alpha = 0f
            holder.itemView.animate()
                .alpha(1f)
                .setDuration(300)
                .setStartDelay((position * 50).toLong().coerceAtMost(200))
                .start()
            lastAnimatedPosition = position
        }
    }

    private fun setupBadge(holder: ItemViewHolder, item: Item) {
        val context = holder.itemView.context
        when {
            item.status == "claimed" -> {
                holder.tvItemType.text = context.getString(R.string.badge_claimed)
                holder.tvItemType.setBackgroundResource(R.drawable.badge_claimed_bg)
                holder.tvItemType.setTextColor(ContextCompat.getColor(context, R.color.claimed_color))
            }
            item.status == "resolved" -> {
                holder.tvItemType.text = context.getString(R.string.badge_resolved)
                holder.tvItemType.setBackgroundResource(R.drawable.badge_resolved_bg)
                holder.tvItemType.setTextColor(ContextCompat.getColor(context, R.color.resolved_color))
            }
            item.type.equals("Lost", ignoreCase = true) -> {
                holder.tvItemType.text = context.getString(R.string.badge_lost)
                holder.tvItemType.setBackgroundResource(R.drawable.badge_lost_bg)
                holder.tvItemType.setTextColor(ContextCompat.getColor(context, R.color.lost_color))
            }
            else -> {
                holder.tvItemType.text = context.getString(R.string.badge_found)
                holder.tvItemType.setBackgroundResource(R.drawable.badge_found_bg)
                holder.tvItemType.setTextColor(ContextCompat.getColor(context, R.color.found_color))
            }
        }
    }

    private fun setupWorkflow(holder: ItemViewHolder, item: Item) {
        val context = holder.itemView.context
        val isLostItem = item.type.equals("Lost", ignoreCase = true)
        val isOwnItem = item.postedByEmail == currentUserEmail
        val isClaimed = item.status == "claimed"
        val isActive = item.status == "lost" || item.status == "found" || item.status.isEmpty()
        val isResolved = item.status == "resolved"

        if (!isOwnItem && isActive && currentUserEmail.isNotEmpty()) {
            holder.btnIFoundThis.visibility = View.VISIBLE
            if (isLostItem) {
                holder.btnIFoundThis.text = context.getString(R.string.btn_i_found_this)
                holder.btnIFoundThis.setBackgroundColor(ContextCompat.getColor(context, R.color.found_color))
            } else {
                holder.btnIFoundThis.text = context.getString(R.string.btn_this_is_mine)
                holder.btnIFoundThis.setBackgroundColor(ContextCompat.getColor(context, R.color.primary))
            }
            holder.btnIFoundThis.setOnClickListener { onFoundClick?.invoke(item) }
        } else {
            holder.btnIFoundThis.visibility = View.GONE
        }

        if (isClaimed && isOwnItem) {
            holder.layoutFinderInfo.visibility = View.VISIBLE
            holder.tvFinderName.text = item.finderName ?: "Unknown"
            holder.tvFinderPhone.text = item.finderPhone ?: "N/A"

            if (isLostItem) {
                holder.tvFinderInfoTitle.text = context.getString(R.string.finder_info_title)
                holder.layoutFinderLocationRow.visibility = View.VISIBLE
                holder.tvFinderLocation.text = item.finderLocation ?: "N/A"
                holder.btnMarkFound.text = context.getString(R.string.mark_as_retrieved)
            } else {
                holder.tvFinderInfoTitle.text = context.getString(R.string.claimant_info_title)
                holder.layoutFinderLocationRow.visibility = View.GONE
                holder.btnMarkFound.text = context.getString(R.string.mark_as_returned)
            }

            holder.btnMarkFound.visibility = View.VISIBLE
            holder.btnMarkFound.setOnClickListener { onMarkFoundClick?.invoke(item) }
        } else {
            holder.layoutFinderInfo.visibility = View.GONE
            holder.btnMarkFound.visibility = View.GONE
        }

        if (isResolved) {
            holder.btnIFoundThis.visibility = View.GONE
            holder.btnMarkFound.visibility = View.GONE
            holder.layoutFinderInfo.visibility = View.GONE
        }
    }

    /**
     * Show AI matches section for Lost items owned by current user.
     * Loads matches asynchronously from Firestore.
     */
    private fun setupMatchesSection(holder: ItemViewHolder, item: Item) {
        val isLostItem = item.type.equals("Lost", ignoreCase = true)
        val isOwnItem = item.postedByEmail == currentUserEmail
        val isActive = item.status == "lost" || item.status.isEmpty()

        if (!isLostItem || !isOwnItem || !isActive) {
            holder.layoutMatchesSection.visibility = View.GONE
            return
        }

        // Load matches asynchronously
        CoroutineScope(Dispatchers.Main).launch {
            try {
                val matches = withContext(Dispatchers.IO) {
                    MatchService.getMatchesForLostItem(item.id)
                }

                if (matches.isNotEmpty()) {
                    holder.layoutMatchesSection.visibility = View.VISIBLE
                    holder.tvMatchCount.text = holder.itemView.context.getString(
                        R.string.matches_count, matches.size
                    )

                    val matchAdapter = MatchAdapter(
                        matches.toMutableList()
                    ) { match ->
                        // Dismiss match
                        CoroutineScope(Dispatchers.IO).launch {
                            MatchService.dismissMatch(match.id)
                        }
                        (holder.rvMatches.adapter as? MatchAdapter)?.removeMatch(match)
                        // Hide section if no more matches
                        val remaining = (holder.rvMatches.adapter as? MatchAdapter)?.itemCount ?: 0
                        if (remaining == 0) {
                            holder.layoutMatchesSection.visibility = View.GONE
                        }
                    }

                    holder.rvMatches.layoutManager = LinearLayoutManager(holder.itemView.context)
                    holder.rvMatches.adapter = matchAdapter
                } else {
                    holder.layoutMatchesSection.visibility = View.GONE
                }
            } catch (e: Exception) {
                holder.layoutMatchesSection.visibility = View.GONE
            }
        }
    }

    override fun getItemCount(): Int = itemList.size

    fun updateList(newList: List<Item>) {
        lastAnimatedPosition = -1
        itemList.clear()
        itemList.addAll(newList)
        notifyDataSetChanged()
    }

    override fun onViewDetachedFromWindow(holder: ItemViewHolder) {
        super.onViewDetachedFromWindow(holder)
        holder.itemView.clearAnimation()
    }
}
