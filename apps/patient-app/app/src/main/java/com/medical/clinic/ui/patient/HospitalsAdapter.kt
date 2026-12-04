package com.medical.clinic.ui.patient

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.medical.clinic.R
import com.medical.clinic.data.models.Clinic

class HospitalsAdapter(
    initialHospitals: List<Clinic>,
    private val onHospitalClick: (Clinic) -> Unit
) : ListAdapter<Clinic, HospitalsAdapter.HospitalViewHolder>(Diff) {

    init {
        submitList(initialHospitals)
    }

    object Diff : DiffUtil.ItemCallback<Clinic>() {
        override fun areItemsTheSame(oldItem: Clinic, newItem: Clinic): Boolean =
            oldItem.id == newItem.id

        override fun areContentsTheSame(oldItem: Clinic, newItem: Clinic): Boolean =
            oldItem == newItem
    }

    fun updateData(newHospitals: List<Clinic>) {
        submitList(newHospitals)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): HospitalViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_hospital_card, parent, false)
        return HospitalViewHolder(view)
    }

    override fun onBindViewHolder(holder: HospitalViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    override fun onViewRecycled(holder: HospitalViewHolder) {
        holder.clearImage()
        super.onViewRecycled(holder)
    }

    inner class HospitalViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvName: TextView = itemView.findViewById(R.id.tvHospitalName)
        private val tvCity: TextView = itemView.findViewById(R.id.tvHospitalCity)
        private val tvCount: TextView = itemView.findViewById(R.id.tvHospitalSpecialtiesCount)
        private val tvStatusBadge: TextView? = itemView.findViewById(R.id.tvHospitalStatusBadge)
        private val ivHospitalIcon: android.widget.ImageView? = itemView.findViewById(R.id.ivHospitalIcon)
        private val flIconWrap: View? = itemView.findViewById(R.id.flHospitalIconWrap)
        private val ivHospitalImage: android.widget.ImageView? = itemView.findViewById(R.id.ivHospitalImage)

        fun bind(hospital: Clinic) {
            tvName.text = formatShortHospitalName(hospital.name)

            val clinicImg = hospital.image
            if (!clinicImg.isNullOrBlank() && ivHospitalImage != null) {
                val fullUrl = if (clinicImg.startsWith("http")) clinicImg
                else "${com.medical.clinic.utils.Constants.BASE_URL_LOCAL.removeSuffix("api/v1/")}${clinicImg.removePrefix("/")}"
                com.bumptech.glide.Glide.with(itemView.context)
                    .load(fullUrl)
                    .centerCrop()
                    .into(ivHospitalImage)
                ivHospitalImage.visibility = View.VISIBLE
                flIconWrap?.visibility = View.GONE
            } else {
                ivHospitalImage?.visibility = View.GONE
                flIconWrap?.visibility = View.VISIBLE
                ivHospitalIcon?.setImageResource(R.drawable.ic_hospital_building)
            }

            val cityText = hospital.governorate?.takeIf { it.isNotBlank() } ?: hospital.address ?: "اليمن"
            tvCity.text = cityText
            tvCount.text = "عرض الأطباء ‹"

            val isOpen = hospital.isOpen ?: true
            tvStatusBadge?.text = if (isOpen) "مفتوح" else "مغلق"
            tvStatusBadge?.setBackgroundResource(
                if (isOpen) R.drawable.bg_status_hospital_open else R.drawable.bg_status_hospital_closed
            )
            tvStatusBadge?.setTextColor(android.graphics.Color.WHITE)

            itemView.setOnClickListener {
                onHospitalClick(hospital)
            }
        }

        fun clearImage() {
            ivHospitalImage?.let { com.bumptech.glide.Glide.with(itemView.context).clear(it) }
        }
    }

    companion object {
        private val FACILITY_PREFIX_REGEX = Regex("^(?:مستشفى|عيادة|عيادات|مركز|مجمع)\\s+")

        /** يعرض اسم المنشأة المختصر داخل البطاقة مع بقاء الاسم الكامل في شاشة التفاصيل. */
        fun formatShortHospitalName(rawName: String): String {
            val trimmed = rawName.trim()
            val stripped = FACILITY_PREFIX_REGEX.replaceFirst(trimmed, "").trim()
            return stripped.ifEmpty { trimmed }
        }
    }
}
