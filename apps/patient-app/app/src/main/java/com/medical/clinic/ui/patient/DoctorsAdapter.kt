package com.medical.clinic.ui.patient

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.medical.clinic.R
import com.medical.clinic.data.models.DoctorItem

class DoctorsAdapter(
    initialDoctors: List<DoctorItem>,
    private val onDoctorClick: (DoctorItem) -> Unit,
    private val onBookClick: (DoctorItem) -> Unit,
    private val onProfileClick: ((DoctorItem) -> Unit)? = null
) : ListAdapter<DoctorItem, DoctorsAdapter.DoctorViewHolder>(Diff) {

    init {
        submitList(initialDoctors)
    }

    object Diff : DiffUtil.ItemCallback<DoctorItem>() {
        override fun areItemsTheSame(oldItem: DoctorItem, newItem: DoctorItem): Boolean =
            oldItem.id == newItem.id

        override fun areContentsTheSame(oldItem: DoctorItem, newItem: DoctorItem): Boolean =
            oldItem == newItem
    }

    fun updateData(newDoctors: List<DoctorItem>) {
        submitList(newDoctors)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): DoctorViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_doctor_card, parent, false)
        return DoctorViewHolder(view)
    }

    override fun onBindViewHolder(holder: DoctorViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    override fun onViewRecycled(holder: DoctorViewHolder) {
        holder.clearAvatar()
        super.onViewRecycled(holder)
    }

    inner class DoctorViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvName: TextView = itemView.findViewById(R.id.tvDoctorName)
        private val tvSpecialty: TextView = itemView.findViewById(R.id.tvDoctorSpecialty)
        private val tvClinic: TextView = itemView.findViewById(R.id.tvDoctorClinic)
        private val tvRating: TextView = itemView.findViewById(R.id.tvDoctorRating)
        private val tvFee: TextView = itemView.findViewById(R.id.tvDoctorFee)
        private val btnBook: Button = itemView.findViewById(R.id.btnBookDoctor)
        private val tvProfileBtn: TextView? = itemView.findViewById(R.id.tvDoctorProfileBtn)
        private val flAvatar: View? = itemView.findViewById(R.id.flDoctorAvatar)
        private val ivDoctorDefaultIcon: View? = itemView.findViewById(R.id.ivDoctorDefaultIcon)
        private val ivDoctorAvatar: android.widget.ImageView = itemView.findViewById(R.id.ivDoctorAvatar)

        fun bind(doc: DoctorItem) {
            val cleanName = doc.fullName.trim().removePrefix("د.").trim()
            val nameParts = cleanName.split("\\s+".toRegex()).filter { it.isNotBlank() }
            val shortName = if (nameParts.size >= 2) "${nameParts.first()} ${nameParts.last()}" else cleanName
            tvName.text = "د. $shortName"
            tvSpecialty.text = doc.specialty
            tvClinic.text = doc.clinicName ?: "عيادة تخصصية"

            val avatarUrl = doc.avatar
            if (!avatarUrl.isNullOrBlank()) {
                val fullUrl = if (avatarUrl.startsWith("http")) avatarUrl
                else "${com.medical.clinic.utils.Constants.BASE_URL_LOCAL.removeSuffix("api/v1/")}${avatarUrl.removePrefix("/")}"
                ivDoctorAvatar.visibility = View.VISIBLE
                ivDoctorDefaultIcon?.visibility = View.GONE
                com.bumptech.glide.Glide.with(itemView.context)
                    .load(fullUrl)
                    .circleCrop()
                    .into(ivDoctorAvatar)
            } else {
                ivDoctorAvatar.visibility = View.GONE
                ivDoctorDefaultIcon?.visibility = View.VISIBLE
            }

            if (doc.rating != null && doc.rating > 0f) {
                tvRating.text = "★ ${doc.rating}"
                tvRating.visibility = View.VISIBLE
            } else {
                tvRating.visibility = View.GONE
            }

            tvFee.text = doc.formattedFee

            val seats = doc.availableSeats ?: 8
            if (seats > 0) {
                btnBook.isEnabled = true
                btnBook.text = "حجز"
            } else {
                btnBook.isEnabled = false
                btnBook.text = "مكتمل"
            }

            itemView.setOnClickListener { onDoctorClick(doc) }
            btnBook.setOnClickListener { onBookClick(doc) }

            val profileHandler: (View) -> Unit = {
                if (onProfileClick != null) {
                    onProfileClick.invoke(doc)
                } else {
                    LuxuryDialogs.showDoctorProfileSheet(itemView.context, doc, onBookClick)
                }
            }
            tvProfileBtn?.setOnClickListener(profileHandler)
            flAvatar?.setOnClickListener(profileHandler)
        }

        fun clearAvatar() {
            com.bumptech.glide.Glide.with(itemView.context).clear(ivDoctorAvatar)
        }
    }
}
