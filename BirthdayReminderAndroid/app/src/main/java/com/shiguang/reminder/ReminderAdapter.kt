package com.shiguang.reminder

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.card.MaterialCardView

class ReminderAdapter(
    private val onClick: (Reminder) -> Unit,
    private val onToggle: (Reminder, Boolean) -> Unit
) : RecyclerView.Adapter<ReminderAdapter.VH>() {

    private var items: List<Pair<Reminder, SimpleDate>> = emptyList()

    fun submitList(newItems: List<Reminder>) {
        val today = todayDate()
        items = newItems.map { it to getNextOccurrence(it, today) }
            .sortedWith(
                compareBy<Pair<Reminder, SimpleDate>> { if (it.first.enabled) 0 else 1 }
                    .thenBy {
                        val d = today.daysUntil(it.second)
                        if (d >= 0) 0 else 1
                    }
                    .thenBy { kotlin.math.abs(today.daysUntil(it.second)) }
            )
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_reminder, parent, false)
        return VH(v)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val (item, occ) = items[position]
        holder.bind(item, occ, onClick, onToggle)
    }

    class VH(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val card: MaterialCardView = itemView.findViewById(R.id.cardItem)
        private val tvCategory: TextView = itemView.findViewById(R.id.tvCategory)
        private val tvTitle: TextView = itemView.findViewById(R.id.tvTitle)
        private val tvMeta: TextView = itemView.findViewById(R.id.tvMeta)
        private val tvAdvance: TextView = itemView.findViewById(R.id.tvAdvance)
        private val tvCountdown: TextView = itemView.findViewById(R.id.tvCountdown)
        private val switchEnabled: SwitchCompat = itemView.findViewById(R.id.switchEnabled)

        fun bind(
            item: Reminder,
            occ: SimpleDate,
            onClick: (Reminder) -> Unit,
            onToggle: (Reminder, Boolean) -> Unit
        ) {
            val ctx = itemView.context
            val daysLeft = todayDate().daysUntil(occ)

            tvCategory.text = if (item.isLunar) "${item.category}·农历" else item.category
            tvTitle.text = item.title
            tvMeta.text = if (item.isLunar) {
                val baseLabel = formatBaseDateLabel(item)
                "下次：$occ ($baseLabel) ${item.time} · ${item.repeat}"
            } else {
                "下次：$occ ${item.time} · ${item.repeat}"
            }
            tvAdvance.text = "提醒：${formatAdvanceDays(item.advanceDays)}"

            tvCountdown.text = when {
                daysLeft == 0 -> "今天！"
                daysLeft > 0 -> "还有 ${daysLeft} 天"
                else -> "已过 ${-daysLeft} 天"
            }

            when {
                !item.enabled -> {
                    card.setCardBackgroundColor(ContextCompat.getColor(ctx, R.color.card))
                    card.alpha = 0.55f
                    tvCountdown.setTextColor(ContextCompat.getColor(ctx, R.color.text_muted))
                }
                daysLeft == 0 -> {
                    card.setCardBackgroundColor(ContextCompat.getColor(ctx, R.color.danger_bg))
                    card.alpha = 1f
                    tvCountdown.setTextColor(ContextCompat.getColor(ctx, R.color.danger))
                }
                daysLeft in 1..7 -> {
                    card.setCardBackgroundColor(ContextCompat.getColor(ctx, R.color.warn_bg))
                    card.alpha = 1f
                    tvCountdown.setTextColor(ContextCompat.getColor(ctx, R.color.warn))
                }
                else -> {
                    card.setCardBackgroundColor(ContextCompat.getColor(ctx, R.color.card))
                    card.alpha = 1f
                    tvCountdown.setTextColor(ContextCompat.getColor(ctx, R.color.primary))
                }
            }

            switchEnabled.setOnCheckedChangeListener(null)
            switchEnabled.isChecked = item.enabled
            switchEnabled.setOnCheckedChangeListener { _, checked ->
                onToggle(item, checked)
            }

            itemView.setOnClickListener { onClick(item) }
        }
    }
}
