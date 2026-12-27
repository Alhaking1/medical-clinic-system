package com.medical.clinic.ui.patient

import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import com.bumptech.glide.Glide
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.medical.clinic.BuildConfig
import com.medical.clinic.R
import com.medical.clinic.data.models.DoctorItem

/**
 * مساعد مشترك للنوافذ المنبثقة الأنيقة وملف الطبيب التعريفي
 */
object LuxuryDialogs {

    fun showDoctorProfileSheet(
        context: Context,
        doctor: DoctorItem,
        onBookClick: (DoctorItem) -> Unit
    ) {
        val sheet = BottomSheetDialog(context)
        val view = LayoutInflater.from(context).inflate(R.layout.dialog_doctor_profile, null)
        sheet.setContentView(view)
        (view.parent as? View)?.setBackgroundColor(Color.TRANSPARENT)

        val ivAvatar = view.findViewById<ImageView>(R.id.ivSheetDocAvatar)
        val ivDefaultIcon = view.findViewById<View?>(R.id.ivSheetDocDefaultIcon)
        val tvName = view.findViewById<TextView>(R.id.tvSheetDocName)
        val tvSpecialty = view.findViewById<TextView>(R.id.tvSheetDocSpecialty)
        val tvClinic = view.findViewById<TextView>(R.id.tvSheetDocClinic)
        val tvExp = view.findViewById<TextView>(R.id.tvSheetDocExp)
        val tvRating = view.findViewById<TextView>(R.id.tvSheetDocRating)
        val tvFee = view.findViewById<TextView>(R.id.tvSheetDocFee)
        val tvBio = view.findViewById<TextView>(R.id.tvSheetDocBio)
        val tvHours = view.findViewById<TextView>(R.id.tvSheetDocHours)
        val btnBook = view.findViewById<MaterialButton>(R.id.btnSheetBookDoc)
        val btnClose = view.findViewById<MaterialButton>(R.id.btnSheetCloseDoc)

        tvName.text = doctor.displayName
        tvSpecialty.text = doctor.specialty
        val locationParts = listOfNotNull(doctor.clinicName, doctor.governorate).filter { it.isNotBlank() }
        tvClinic.text = if (locationParts.isNotEmpty()) locationParts.joinToString(" • ") else "عيادة تخصصية"

        val years = doctor.experienceYears ?: 0
        tvExp.text = if (years > 0) "$years سنوات" else "معتمد"
        tvRating.text = if (doctor.rating != null && doctor.rating > 0f) "★ ${doctor.rating}" else "★ جديد"
        val finalFee = doctor.discountedFee ?: doctor.consultationFee ?: 0
        tvFee.text = "${String.format(java.util.Locale.US, "%,d", finalFee)} ر.ي"

        tvBio.text = doctor.bio?.takeIf { it.isNotBlank() }
            ?: "طبيب معتمد في منظومة طبيبك لتقديم الاستشارات والفحوصات الطبية بدقة وعناية."

        if (!doctor.clinicWorkingHours.isNullOrBlank()) {
            tvHours.text = "أوقات الدوام: ${doctor.clinicWorkingHours}"
            tvHours.visibility = View.VISIBLE
        } else {
            tvHours.visibility = View.GONE
        }

        val avatarUrl = doctor.avatar
        if (!avatarUrl.isNullOrBlank()) {
            val fullUrl = if (avatarUrl.startsWith("http")) avatarUrl
            else BuildConfig.BASE_URL.removeSuffix("/api/v1/").removeSuffix("/") +
                if (avatarUrl.startsWith("/")) avatarUrl else "/$avatarUrl"
            Glide.with(context).load(fullUrl).circleCrop().into(ivAvatar)
            ivAvatar.visibility = View.VISIBLE
            ivDefaultIcon?.visibility = View.GONE
        } else {
            ivAvatar.visibility = View.GONE
            ivDefaultIcon?.visibility = View.VISIBLE
        }

        btnBook.setOnClickListener {
            sheet.dismiss()
            onBookClick(doctor)
        }
        btnClose.setOnClickListener { sheet.dismiss() }
        sheet.show()
    }

    fun showLuxuryAlert(
        context: Context,
        icon: String,
        iconBgColor: Int,
        title: String,
        message: String,
        positiveText: String,
        negativeText: String? = "إلغاء",
        onPositive: () -> Unit
    ) {
        val dialog = Dialog(context)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val view = LayoutInflater.from(context).inflate(R.layout.dialog_luxury_alert, null)
        dialog.setContentView(view)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            val targetWidth = (context.resources.displayMetrics.widthPixels * 0.84f).toInt()
            setLayout(targetWidth, ViewGroup.LayoutParams.WRAP_CONTENT)
        }

        view.findViewById<View>(R.id.flAlertIconWrap).backgroundTintList = ColorStateList.valueOf(iconBgColor)
        view.findViewById<TextView>(R.id.tvAlertIcon).text = icon
        view.findViewById<TextView>(R.id.tvAlertTitle).text = title
        view.findViewById<TextView>(R.id.tvAlertMessage).text = message

        val btnPos = view.findViewById<MaterialButton>(R.id.btnAlertPositive)
        val btnNeg = view.findViewById<MaterialButton>(R.id.btnAlertNegative)
        btnPos.text = positiveText
        btnPos.setOnClickListener {
            dialog.dismiss()
            onPositive()
        }

        if (negativeText.isNullOrBlank()) {
            btnNeg.visibility = View.GONE
        } else {
            btnNeg.text = negativeText
            btnNeg.setOnClickListener { dialog.dismiss() }
        }
        dialog.show()
    }

    fun showStyledFormDialog(
        context: Context,
        icon: String,
        title: String,
        contentView: View,
        positiveText: String,
        negativeText: String = "إلغاء",
        onPositive: (Dialog) -> Unit
    ): Dialog {
        val dialog = Dialog(context)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val root = LayoutInflater.from(context).inflate(R.layout.dialog_luxury_list, null)
        dialog.setContentView(root)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            val targetWidth = (context.resources.displayMetrics.widthPixels * 0.84f).toInt()
            setLayout(targetWidth, ViewGroup.LayoutParams.WRAP_CONTENT)
        }

        root.findViewById<TextView>(R.id.tvDialogIcon).text = icon
        root.findViewById<TextView>(R.id.tvDialogTitle).text = title
        root.findViewById<ImageButton>(R.id.btnDialogClose).setOnClickListener { dialog.dismiss() }
        root.findViewById<LinearLayout>(R.id.llDialogContent).addView(contentView)

        val btnPos = root.findViewById<MaterialButton>(R.id.btnDialogPositive)
        val btnNeg = root.findViewById<MaterialButton>(R.id.btnDialogNegative)
        btnPos.text = positiveText
        btnPos.setOnClickListener { onPositive(dialog) }
        if (negativeText.isBlank()) {
            btnNeg.visibility = View.GONE
        } else {
            btnNeg.text = negativeText
            btnNeg.setOnClickListener { dialog.dismiss() }
        }
        dialog.show()
        return dialog
    }

    data class SelectionItem(
        val icon: String,
        val title: String,
        val badge: String? = null,
        val onClick: () -> Unit
    )

    fun showSelectionDialog(
        context: Context,
        icon: String,
        title: String,
        items: List<SelectionItem>,
        actionButtonText: String? = null,
        onActionClick: (() -> Unit)? = null
    ) {
        val dialog = Dialog(context)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val root = LayoutInflater.from(context).inflate(R.layout.dialog_luxury_list, null)
        dialog.setContentView(root)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            val targetWidth = (context.resources.displayMetrics.widthPixels * 0.84f).toInt()
            setLayout(targetWidth, ViewGroup.LayoutParams.WRAP_CONTENT)
        }

        root.findViewById<TextView>(R.id.tvDialogIcon).text = icon
        root.findViewById<TextView>(R.id.tvDialogTitle).text = title
        root.findViewById<ImageButton>(R.id.btnDialogClose).setOnClickListener { dialog.dismiss() }

        val container = root.findViewById<LinearLayout>(R.id.llDialogContent)
        val cairo = ResourcesCompat.getFont(context, R.font.font_cairo)
        val density = context.resources.displayMetrics.density
        val surface = ContextCompat.getColor(context, R.color.surface_dark)
        val border = ContextCompat.getColor(context, R.color.border_field)
        val textPrimary = ContextCompat.getColor(context, R.color.on_surface_dark)
        val brandColor = ContextCompat.getColor(context, R.color.brand_primary_light)
        val brandSoft = ContextCompat.getColor(context, R.color.brand_primary_soft)

        items.forEach { item ->
            val card = MaterialCardView(context).apply {
                radius = 14f * density
                cardElevation = 0f
                strokeWidth = (1f * density).toInt()
                strokeColor = border
                setCardBackgroundColor(surface)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = (8 * density).toInt()
                }
            }

            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding((12 * density).toInt(), (11 * density).toInt(), (12 * density).toInt(), (11 * density).toInt())
                setOnClickListener {
                    dialog.dismiss()
                    item.onClick()
                }
            }

            val tvEmoji = TextView(context).apply {
                text = item.icon
                textSize = 16f
                gravity = Gravity.CENTER
                setPadding(0, 0, (10 * density).toInt(), 0)
            }
            row.addView(tvEmoji)

            val tvTitle = TextView(context).apply {
                text = item.title
                textSize = 13f
                typeface = cairo
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setTextColor(textPrimary)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            row.addView(tvTitle)

            if (!item.badge.isNullOrBlank()) {
                val tvBadge = TextView(context).apply {
                    text = item.badge
                    textSize = 12f
                    typeface = cairo
                    setTextColor(brandColor)
                    setBackgroundColor(brandSoft)
                    setPadding((8 * density).toInt(), (2 * density).toInt(), (8 * density).toInt(), (2 * density).toInt())
                }
                row.addView(tvBadge)
            }

            val tvArrow = TextView(context).apply {
                text = "‹"
                textSize = 18f
                setTextColor(brandColor)
                setPadding((8 * density).toInt(), 0, 0, 0)
            }
            row.addView(tvArrow)

            card.addView(row)
            container.addView(card)
        }

        val btnPos = root.findViewById<MaterialButton>(R.id.btnDialogPositive)
        val btnNeg = root.findViewById<MaterialButton>(R.id.btnDialogNegative)
        if (!actionButtonText.isNullOrBlank() && onActionClick != null) {
            btnPos.text = actionButtonText
            btnPos.setOnClickListener {
                dialog.dismiss()
                onActionClick()
            }
        } else {
            btnPos.visibility = View.GONE
        }
        btnNeg.text = "إغلاق"
        btnNeg.setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    /**
     * ربط شريط التبويبات الموحد بين الشاشات لضمان تناسق الحالة النشطة وعدم تكرار المنطق
     */
    fun bindSegmentedTabs(
        context: Context,
        tabs: List<Pair<TextView, String>>,
        selectedKey: String,
        onSelect: (String) -> Unit
    ) {
        val onPrimary = ContextCompat.getColor(context, R.color.on_primary)
        val onSecondary = ContextCompat.getColor(context, R.color.on_surface_dark_secondary)

        fun render(activeKey: String) {
            tabs.forEach { (tabView, key) ->
                val active = key == activeKey
                if (active) {
                    tabView.setBackgroundResource(R.drawable.bg_segmented_tab_active)
                    tabView.setTextColor(onPrimary)
                } else {
                    tabView.background = null
                    tabView.setTextColor(onSecondary)
                }
            }
        }

        render(selectedKey)
        tabs.forEach { (tabView, key) ->
            tabView.setOnClickListener {
                render(key)
                onSelect(key)
            }
        }
    }
}
