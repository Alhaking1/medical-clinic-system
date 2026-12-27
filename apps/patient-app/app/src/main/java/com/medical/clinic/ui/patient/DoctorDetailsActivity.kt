package com.medical.clinic.ui.patient

import android.app.DatePickerDialog
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.card.MaterialCardView
import com.medical.clinic.BuildConfig
import com.medical.clinic.R
import com.medical.clinic.data.api.ApiClient
import com.medical.clinic.data.local.SessionManager
import com.medical.clinic.data.models.DoctorItem
import com.medical.clinic.data.models.FamilyMember
import com.medical.clinic.data.models.PeriodItem
import com.medical.clinic.ui.auth.LoginActivity
import com.medical.clinic.ui.auth.RegisterPatientActivity
import com.medical.clinic.ui.chat.ChatActivity
import com.medical.clinic.ui.main.MainActivity
import com.medical.clinic.utils.DateTimeUtils
import com.medical.clinic.utils.ThemeManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import javax.inject.Inject

@AndroidEntryPoint
class DoctorDetailsActivity : AppCompatActivity() {

    @Inject
    lateinit var apiClient: ApiClient

    @Inject
    lateinit var sessionManager: SessionManager

    private var doctor: DoctorItem? = null
    private var selectedPeriodId: Int = -1
    private var selectedPaymentMethod: String = "cash"
    private var selectedConsultationType: String = "clinic"
    private var doctorPeriods: List<PeriodItem> = emptyList()
    private var isBookingInProgress: Boolean = false

    private var selectedBookingCalendar: Calendar = Calendar.getInstance(TimeZone.getTimeZone("GMT+3"))

    private lateinit var tvTotalPrice: TextView
    private lateinit var rgPayment: RadioGroup
    private lateinit var rgPeriods: RadioGroup
    private var etTxId: EditText? = null
    private var tvSelectedBookingDate: TextView? = null
    private var layoutNoPeriodsForDate: View? = null
    private var pbLoadingPeriods: ProgressBar? = null

    private fun requireAccountFor(action: String) {
        LuxuryDialogs.showLuxuryAlert(
            context = this,
            icon = "🔒",
            iconBgColor = ContextCompat.getColor(this, R.color.banner_warning_bg),
            title = "إنشاء حساب مطلوب",
            message = "$action متاح بعد إنشاء حساب. أنشئ حسابك الآن لإتمام ذلك.",
            positiveText = "إنشاء حساب",
            negativeText = "لاحقاً"
        ) {
            startActivity(Intent(this, RegisterPatientActivity::class.java))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_doctor_details)

        // مزامنة شريط الحالة والتنقل مع شاشة الحجز المريحة
        window.statusBarColor = ContextCompat.getColor(this, R.color.header_emerald_lighter_top)
        window.navigationBarColor = ContextCompat.getColor(this, R.color.surface_emerald_soft)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = !ThemeManager.isNightActive(this@DoctorDetailsActivity)
        }

        doctor = intent.getSerializableExtra("doctor") as? DoctorItem

        findViewById<ImageButton>(R.id.btnBackBooking)?.setOnClickListener { finish() }

        val tvName = findViewById<TextView>(R.id.tvBookingDoctorName)
        val tvSpecialty = findViewById<TextView>(R.id.tvBookingDoctorSpecialty)
        val tvHospital = findViewById<TextView>(R.id.tvBookingDoctorHospital)
        val tvRatingPill = findViewById<TextView?>(R.id.tvBookingDoctorRatingPill)
        tvTotalPrice = findViewById(R.id.tvTotalPrice)
        val btnConfirm = findViewById<Button>(R.id.btnConfirmBooking)
        rgPayment = findViewById(R.id.rgPayment)
        rgPeriods = findViewById(R.id.rgPeriods)
        etTxId = null
        tvSelectedBookingDate = findViewById(R.id.tvSelectedBookingDate)
        layoutNoPeriodsForDate = findViewById(R.id.layoutNoPeriodsForDate)
        pbLoadingPeriods = findViewById(R.id.pbLoadingPeriods)

        findViewById<View>(R.id.btnChangeBookingDate)?.setOnClickListener { showDatePicker() }
        findViewById<View>(R.id.btnNextBookingDate)?.setOnClickListener { advanceToNextDay() }
        findViewById<View>(R.id.btnEmptyNextDay)?.setOnClickListener { advanceToNextDay() }

        tvName.text = doctor?.displayName ?: "د. الطبيب الاستشاري"
        tvSpecialty.text = doctor?.specialty ?: "استشاري"
        tvHospital.text = doctor?.clinicName ?: "العيادة الطبية"

        val docRating = doctor?.rating
        if (docRating != null && docRating > 0f) {
            tvRatingPill?.text = "★ $docRating"
            tvRatingPill?.visibility = View.VISIBLE
        } else {
            tvRatingPill?.visibility = View.GONE
        }

        val ivAvatar = findViewById<ImageView>(R.id.ivBookingDoctorAvatar)
        val tvEmoji = findViewById<View>(R.id.tvBookingDoctorEmoji)
        val docAvatar = doctor?.avatar
        if (ivAvatar != null) {
            if (!docAvatar.isNullOrBlank()) {
                val fullUrl = if (docAvatar.startsWith("http")) docAvatar
                else BuildConfig.BASE_URL.removeSuffix("/api/v1/").removeSuffix("/") +
                    if (docAvatar.startsWith("/")) docAvatar else "/$docAvatar"
                com.bumptech.glide.Glide.with(this)
                    .load(fullUrl)
                    .transition(com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions.withCrossFade(300))
                    .circleCrop()
                    .into(ivAvatar)
                ivAvatar.visibility = View.VISIBLE
                tvEmoji?.visibility = View.GONE
            } else {
                ivAvatar.visibility = View.GONE
                tvEmoji?.visibility = View.VISIBLE
            }
        }

        findViewById<View>(R.id.btnViewDoctorProfile)?.setOnClickListener {
            doctor?.let { doc ->
                LuxuryDialogs.showDoctorProfileSheet(this, doc) {
                    // المستخدم بالفعل في شاشة الحجز
                }
            }
        }

        updatePriceDisplay()
        setupOptionCardsSelection()
        updateBookingDateDisplay()
        loadDoctorPeriodsForSelectedDate()
        refreshPatientWalletBalance()

        val btnChat = findViewById<com.google.android.material.button.MaterialButton>(R.id.btnDoctorChat)
        btnChat?.text = "مراسلة العيادة"

        btnChat?.setOnClickListener {
            if (!sessionManager.isLoggedIn()) {
                Toast.makeText(this, "يرجى تسجيل الدخول أولاً", Toast.LENGTH_SHORT).show()
                startActivity(Intent(this, LoginActivity::class.java))
                return@setOnClickListener
            }
            val doc = doctor ?: return@setOnClickListener
            if (doc.allowDirectChat == 1) {
                ChatActivity.start(
                    context = this,
                    doctorId = doc.id,
                    secretaryId = 0,
                    targetType = "doctor",
                    name = doc.displayName,
                    clinicName = doc.clinicName ?: "العيادة الطبية"
                )
            } else {
                val secTitle = "سكرتيرة ${doc.clinicName ?: "العيادة"}"
                LuxuryDialogs.showLuxuryAlert(
                    context = this,
                    icon = "💬",
                    iconBgColor = ContextCompat.getColor(this, R.color.brand_primary_soft),
                    title = "مراسلة العيادة",
                    message = "التواصل المباشر متاح حالياً عبر سكرتيرة العيادة.",
                    positiveText = "مراسلة السكرتيرة",
                    negativeText = "إغلاق"
                ) {
                    ChatActivity.start(
                        context = this,
                        doctorId = doc.id,
                        secretaryId = doc.secretaryId ?: 0,
                        targetType = "secretary",
                        name = secTitle,
                        clinicName = doc.clinicName ?: "العيادة الطبية"
                    )
                }
            }
        }

        btnConfirm.setOnClickListener {
            if (sessionManager.isGuestMode() || !sessionManager.isLoggedIn()) {
                requireAccountFor("الحجز")
                return@setOnClickListener
            }

            val user = sessionManager.getUser()
            if (user == null || !user.isProfileComplete) {
                LuxuryDialogs.showLuxuryAlert(
                    context = this,
                    icon = "🩺",
                    iconBgColor = ContextCompat.getColor(this, R.color.banner_warning_bg),
                    title = "إكمال الملف الطبي",
                    message = "يرجى إكمال بيانات ملفك الطبي أولاً.",
                    positiveText = "إكمال الآن",
                    negativeText = "إلغاء"
                ) {
                    startActivity(Intent(this, CompletePatientProfileActivity::class.java))
                }
                return@setOnClickListener
            }
            if (user.status != "approved") {
                LuxuryDialogs.showLuxuryAlert(
                    context = this,
                    icon = "⏳",
                    iconBgColor = ContextCompat.getColor(this, R.color.banner_warning_bg),
                    title = "الحساب قيد المراجعة",
                    message = "يرجى انتظار اعتماد ملفك الشخصي قبل الحجز.",
                    positiveText = "حسناً",
                    negativeText = "إغلاق"
                ) {}
                return@setOnClickListener
            }

            if (selectedPeriodId <= 0 || doctorPeriods.isEmpty()) {
                LuxuryDialogs.showLuxuryAlert(
                    context = this,
                    icon = "📅",
                    iconBgColor = ContextCompat.getColor(this, R.color.banner_warning_bg),
                    title = "لا توجد فترات اليوم",
                    message = "انتقل لليوم التالي لاختيار موعد متاح.",
                    positiveText = "اليوم التالي",
                    negativeText = "إغلاق"
                ) {
                    advanceToNextDay()
                }
                return@setOnClickListener
            }

            val paymentMethod = selectedPaymentMethod
            val txId = etTxId?.text?.toString()?.trim() ?: ""

            if (paymentMethod == "wallet") {
                val currentBal = user.balance ?: 0.0
                val currentFee = calculateFinalBookingFee()
                if (currentBal < currentFee) {
                    LuxuryDialogs.showLuxuryAlert(
                        context = this,
                        icon = "💳",
                        iconBgColor = ContextCompat.getColor(this, R.color.banner_warning_bg),
                        title = "رصيد المحفظة غير كافٍ",
                        message = "رصيدك ${String.format(Locale.US, "%,.0f", currentBal)} ر.ي أقل من قيمة الحجز.",
                        positiveText = "شحن المحفظة",
                        negativeText = "تغيير الدفع"
                    ) {
                        finish()
                    }
                    return@setOnClickListener
                }
            }

            promptFamilyMemberSelection(paymentMethod, txId)
        }
    }

    private fun setupOptionCardsSelection() {
        val activeStrokeColor = ContextCompat.getColor(this, R.color.brand_primary_light)
        val activeTextColor = ContextCompat.getColor(this, R.color.brand_accent_price)
        val activeSoftBg = ContextCompat.getColor(this, R.color.card_emerald_active_bg)
        val idleSurface = ContextCompat.getColor(this, R.color.card_emerald_soft_bg)
        val idleBorder = ContextCompat.getColor(this, R.color.card_emerald_soft_stroke)
        val secondaryText = ContextCompat.getColor(this, R.color.on_surface_dark_secondary)
        val density = resources.displayMetrics.density
        val activeStroke = (1.6f * density).toInt()
        val idleStroke = (1f * density).toInt()
        val activeElevation = 2f * density

        val cardClinic = findViewById<MaterialCardView>(R.id.cardTypeClinic)
        val cardOnlineType = findViewById<MaterialCardView>(R.id.cardTypeOnline)
        val tvClinicCheck = findViewById<TextView>(R.id.tvTypeClinicCheck)
        val tvOnlineCheck = findViewById<TextView>(R.id.tvTypeOnlineCheck)

        fun applyConsultationType(isOnline: Boolean) {
            selectedConsultationType = if (isOnline) "online" else "clinic"
            cardClinic?.strokeColor = if (!isOnline) activeStrokeColor else idleBorder
            cardClinic?.strokeWidth = if (!isOnline) activeStroke else idleStroke
            cardClinic?.setCardBackgroundColor(if (!isOnline) activeSoftBg else idleSurface)
            tvClinicCheck?.setTextColor(if (!isOnline) activeTextColor else secondaryText)

            cardOnlineType?.strokeColor = if (isOnline) activeStrokeColor else idleBorder
            cardOnlineType?.strokeWidth = if (isOnline) activeStroke else idleStroke
            cardOnlineType?.setCardBackgroundColor(if (isOnline) activeSoftBg else idleSurface)
            tvOnlineCheck?.setTextColor(if (isOnline) activeTextColor else secondaryText)
        }
        val cardCash = findViewById<MaterialCardView>(R.id.cardPayCash)
        val cardWallet = findViewById<MaterialCardView>(R.id.cardPayWallet)
        val cardPayOnline = findViewById<MaterialCardView>(R.id.cardPayOnline)
        val rbCash = findViewById<RadioButton>(R.id.rbPayCash)
        val rbWallet = findViewById<RadioButton>(R.id.rbPayWallet)
        val rbOnlinePay = findViewById<RadioButton>(R.id.rbPayOnline)

        fun applyPayment(method: String) {
            selectedPaymentMethod = method
            rbCash?.isChecked = method == "cash"
            rbWallet?.isChecked = method == "wallet"
            rbOnlinePay?.isChecked = method == "online"

            val cashSelected = method == "cash"
            val walletSelected = method == "wallet"
            val onlineSelected = method == "online"

            cardCash?.strokeColor = if (cashSelected) activeStrokeColor else idleBorder
            cardCash?.strokeWidth = if (cashSelected) activeStroke else idleStroke
            cardCash?.setCardBackgroundColor(if (cashSelected) activeSoftBg else idleSurface)
            cardCash?.cardElevation = if (cashSelected) activeElevation else 0f

            cardWallet?.strokeColor = if (walletSelected) activeStrokeColor else idleBorder
            cardWallet?.strokeWidth = if (walletSelected) activeStroke else idleStroke
            cardWallet?.setCardBackgroundColor(if (walletSelected) activeSoftBg else idleSurface)
            cardWallet?.cardElevation = if (walletSelected) activeElevation else 0f

            cardPayOnline?.strokeColor = if (onlineSelected) activeStrokeColor else idleBorder
            cardPayOnline?.strokeWidth = if (onlineSelected) activeStroke else idleStroke
            cardPayOnline?.setCardBackgroundColor(if (onlineSelected) activeSoftBg else idleSurface)
            cardPayOnline?.cardElevation = if (onlineSelected) activeElevation else 0f

            updatePriceDisplay()
        }

        // For remote/online consultation: hide "Pay at Hospital/Clinic" and allow only wallet/balance
        fun updatePaymentVisibility(isOnline: Boolean) {
            cardCash?.visibility = if (isOnline) View.GONE else View.VISIBLE
            if (isOnline && selectedPaymentMethod == "cash") {
                applyPayment("wallet")
            }
        }

        cardClinic?.setOnClickListener {
            applyConsultationType(false)
            updatePaymentVisibility(false)
        }
        cardOnlineType?.setOnClickListener {
            applyConsultationType(true)
            updatePaymentVisibility(true)
        }

        cardCash?.setOnClickListener { applyPayment("cash") }
        rbCash?.setOnClickListener { applyPayment("cash") }
        cardWallet?.setOnClickListener { applyPayment("wallet") }
        rbWallet?.setOnClickListener { applyPayment("wallet") }
        cardPayOnline?.setOnClickListener { applyPayment("online") }
        rbOnlinePay?.setOnClickListener { applyPayment("online") }

        applyConsultationType(false)
        updatePaymentVisibility(false)
        applyPayment("cash")
    }

    private fun updateBookingDateDisplay() {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).apply {
            timeZone = TimeZone.getTimeZone("GMT+3")
        }
        val dateStr = sdf.format(selectedBookingCalendar.time)
        tvSelectedBookingDate?.text = DateTimeUtils.formatArabicDate(dateStr)
    }

    private fun showDatePicker() {
        val y = selectedBookingCalendar.get(Calendar.YEAR)
        val m = selectedBookingCalendar.get(Calendar.MONTH)
        val d = selectedBookingCalendar.get(Calendar.DAY_OF_MONTH)

        val dpd = DatePickerDialog(this, { _, year, month, dayOfMonth ->
            selectedBookingCalendar.set(Calendar.YEAR, year)
            selectedBookingCalendar.set(Calendar.MONTH, month)
            selectedBookingCalendar.set(Calendar.DAY_OF_MONTH, dayOfMonth)
            updateBookingDateDisplay()
            loadDoctorPeriodsForSelectedDate()
        }, y, m, d)

        dpd.datePicker.minDate = System.currentTimeMillis() - 1000
        dpd.show()
    }

    private fun advanceToNextDay() {
        selectedBookingCalendar.add(Calendar.DAY_OF_MONTH, 1)
        updateBookingDateDisplay()
        loadDoctorPeriodsForSelectedDate()
    }

    private fun calculateFinalBookingFee(): Int {
        val baseFee = doctor?.consultationFee ?: 5000
        val offerDiscount = doctor?.offerDiscountPercent ?: 0
        val feeAfterOffer = if (offerDiscount > 0) {
            Math.max(0, (baseFee * (100 - offerDiscount) / 100))
        } else {
            doctor?.discountedFee ?: baseFee
        }

        return if (selectedPaymentMethod == "online" || selectedPaymentMethod == "wallet") {
            (feeAfterOffer * 0.95).toInt()
        } else {
            feeAfterOffer
        }
    }

    private fun refreshPatientWalletBalance() {
        if (!sessionManager.isLoggedIn()) return
        lifecycleScope.launch {
            try {
                val res = apiClient.apiService.getPatientProfile()
                if (res.success && res.data != null) {
                    sessionManager.saveUser(res.data)
                    updateWalletRadioButtonText(res.data.balance ?: 0.0)
                }
            } catch (_: Exception) {
                val u = sessionManager.getUser()
                updateWalletRadioButtonText(u?.balance ?: 0.0)
            }
        }
    }

    private fun updateWalletRadioButtonText(balance: Double) {
        val tvSub = findViewById<TextView?>(R.id.tvWalletBalanceSub)
        tvSub?.text = "الرصيد المتاح: ${String.format(Locale.US, "%,.0f", balance)} ر.ي"
    }

    private fun updatePriceDisplay() {
        val baseFee = doctor?.consultationFee ?: 5000
        val offerDiscount = doctor?.offerDiscountPercent ?: 0
        val feeAfterOffer = if (offerDiscount > 0) {
            Math.max(0, (baseFee * (100 - offerDiscount) / 100))
        } else {
            doctor?.discountedFee ?: baseFee
        }

        val isDiscountEligible = (selectedPaymentMethod == "online" || selectedPaymentMethod == "wallet")
        val finalFee = if (isDiscountEligible) (feeAfterOffer * 0.95).toInt() else feeAfterOffer

        tvTotalPrice.text = String.format(Locale.US, "%,d ر.ي", finalFee)
        val priceColor = ContextCompat.getColor(
            this,
            if (isDiscountEligible) R.color.brand_accent_price else R.color.on_surface_dark
        )
        tvTotalPrice.setTextColor(priceColor)
    }

    private fun loadDoctorPeriodsForSelectedDate() {
        val docId = doctor?.id ?: return
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).apply {
            timeZone = TimeZone.getTimeZone("GMT+3")
        }
        val targetDateStr = sdf.format(selectedBookingCalendar.time)

        pbLoadingPeriods?.visibility = View.VISIBLE
        rgPeriods.visibility = View.GONE
        layoutNoPeriodsForDate?.visibility = View.GONE

        lifecycleScope.launch {
            try {
                val res = apiClient.apiService.getDoctorAvailablePeriods(docId, targetDateStr)
                pbLoadingPeriods?.visibility = View.GONE

                if (res.success && !res.data.isNullOrEmpty()) {
                    doctorPeriods = res.data
                    populatePeriodRadioButtons(doctorPeriods)
                    layoutNoPeriodsForDate?.visibility = View.GONE
                    rgPeriods.visibility = View.VISIBLE
                } else {
                    doctorPeriods = emptyList()
                    selectedPeriodId = -1
                    rgPeriods.removeAllViews()
                    rgPeriods.visibility = View.GONE
                    layoutNoPeriodsForDate?.visibility = View.VISIBLE
                }
            } catch (e: Exception) {
                pbLoadingPeriods?.visibility = View.GONE
                doctorPeriods = emptyList()
                selectedPeriodId = -1
                rgPeriods.removeAllViews()
                rgPeriods.visibility = View.GONE
                layoutNoPeriodsForDate?.visibility = View.VISIBLE
            }
        }
    }

    private fun populatePeriodRadioButtons(periods: List<PeriodItem>) {
        rgPeriods.removeAllViews()
        selectedPeriodId = -1

        val cairoFont = ResourcesCompat.getFont(this, R.font.font_cairo)
        val density = resources.displayMetrics.density
        val padH = (14 * density).toInt()
        val padV = (11 * density).toInt()
        val tintList = android.content.res.ColorStateList.valueOf(
            ContextCompat.getColor(this, R.color.brand_primary_light)
        )

        var firstSelectableSet = false
        for (period in periods) {
            val rb = RadioButton(this).apply {
                id = View.generateViewId()
                tag = period.id
                text = period.displayText
                typeface = cairoFont
                buttonTintList = tintList
                setTextColor(ContextCompat.getColor(this@DoctorDetailsActivity, R.color.on_surface_dark))
                textSize = 13f
                setPadding(padH, padV, padH, padV)
                setBackgroundResource(R.drawable.bg_period_slot_selector)
                alpha = if (period.isFull) 0.55f else 1f
                val params = RadioGroup.LayoutParams(
                    RadioGroup.LayoutParams.MATCH_PARENT,
                    RadioGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = (8 * density).toInt()
                }
                layoutParams = params
                isEnabled = !period.isFull
                if (!firstSelectableSet && !period.isFull) {
                    isChecked = true
                    selectedPeriodId = period.id
                    firstSelectableSet = true
                }
            }
            rgPeriods.addView(rb)
        }

        rgPeriods.setOnCheckedChangeListener { group, checkedId ->
            val checkedRb = group.findViewById<RadioButton>(checkedId)
            val pId = checkedRb?.tag as? Int
            if (pId != null) {
                selectedPeriodId = pId
            }
        }
    }

    private fun processBooking(paymentMethod: String, txId: String, familyMemberId: Int? = null) {
        if (isBookingInProgress) return
        isBookingInProgress = true
        val btnConfirm = findViewById<Button>(R.id.btnConfirmBooking)
        btnConfirm?.isEnabled = false
        btnConfirm?.alpha = 0.6f

        val docId = doctor?.id ?: 1

        lifecycleScope.launch {
            try {
                val bookingPayload = mutableMapOf<String, Any>(
                    "doctor_id" to docId,
                    "period_id" to selectedPeriodId,
                    "payment_method" to paymentMethod,
                    "consultation_type" to selectedConsultationType,
                    "reason" to (if (txId.isNotBlank()) "سند التحويل: $txId" else "كشف طبي")
                )
                if (familyMemberId != null && familyMemberId > 0) {
                    bookingPayload["family_member_id"] = familyMemberId
                }
                if (txId.isNotBlank()) {
                    bookingPayload["transaction_id"] = txId
                }

                val response = apiClient.apiService.bookAppointment(bookingPayload)
                var serverCode: String? = null
                var serverQueue: Int? = null

                if (isFinishing || isDestroyed) return@launch

                if (response.success && response.data != null) {
                    try {
                        val map = response.data as? Map<*, *>
                        serverCode = map?.get("booking_code")?.toString()
                        serverQueue = (map?.get("queue_number") as? Number)?.toInt()
                    } catch (_: Exception) {}
                    try {
                        showSuccessBookingDialog(paymentMethod, serverCode, serverQueue)
                    } catch (_: Exception) {}
                } else {
                    try {
                        LuxuryDialogs.showLuxuryAlert(
                            context = this@DoctorDetailsActivity,
                            icon = "⚠️",
                            iconBgColor = ContextCompat.getColor(this@DoctorDetailsActivity, R.color.banner_warning_bg),
                            title = "تنبيه الحجز",
                            message = response.message ?: "تعذر إتمام الحجز، حاول لاحقاً.",
                            positiveText = "حسناً",
                            negativeText = null
                        ) {}
                    } catch (_: Exception) {}
                }

            } catch (e: Exception) {
                if (isFinishing || isDestroyed) return@launch
                var errorMsg = "تعذر الاتصال، يرجى المحاولة لاحقاً."
                if (e is retrofit2.HttpException) {
                    try {
                        val errorBody = e.response()?.errorBody()?.string()
                        if (!errorBody.isNullOrBlank()) {
                            val json = org.json.JSONObject(errorBody)
                            errorMsg = json.optString("message", errorMsg)
                        }
                    } catch (_: Exception) {}
                }
                try {
                    LuxuryDialogs.showLuxuryAlert(
                        context = this@DoctorDetailsActivity,
                        icon = "⚠️",
                        iconBgColor = ContextCompat.getColor(this@DoctorDetailsActivity, R.color.danger_soft),
                        title = "تعذر إتمام الحجز",
                        message = errorMsg,
                        positiveText = "حسناً",
                        negativeText = null
                    ) {}
                } catch (_: Exception) {}
            } finally {
                isBookingInProgress = false
                if (!isFinishing && !isDestroyed) {
                    btnConfirm?.isEnabled = true
                    btnConfirm?.alpha = 1.0f
                }
            }
        }
    }

    private fun showSuccessBookingDialog(
        paymentMethod: String,
        serverBookingCode: String?,
        serverQueueNumber: Int?
    ) {
        val bookingCode = serverBookingCode ?: ("TB-" + (1000..9999).random())
        val queueNumber = serverQueueNumber ?: (1..10).random()

        val methodLabel = when (paymentMethod) {
            "wallet" -> "دفع من رصيدي (خصم 5%)"
            "online" -> "محفظة إلكترونية (خصم 5%)"
            else -> "دفع في المستشفى"
        }

        LuxuryDialogs.showLuxuryAlert(
            context = this,
            icon = "✅",
            iconBgColor = ContextCompat.getColor(this, R.color.brand_secondary_soft),
            title = "تم تأكيد الحجز",
            message = "الرمز: $bookingCode • الدور: #$queueNumber\n$methodLabel",
            positiveText = "عرض مواعيدي",
            negativeText = null
        ) {
            val intent = Intent(this, MainActivity::class.java)
            intent.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP
            startActivity(intent)
            finish()
        }
    }

    private fun promptFamilyMemberSelection(paymentMethod: String, txId: String) {
        if (sessionManager.isGuestMode() || !sessionManager.isLoggedIn()) {
            requireAccountFor("إضافة أفراد العائلة")
            return
        }
        val user = sessionManager.getUser()
        val firstName = user?.fullName?.trim()?.split(Regex("\\s+"))?.firstOrNull().orEmpty().ifBlank { "أنا" }

        lifecycleScope.launch(Dispatchers.IO) {
            var familyList: List<FamilyMember> = emptyList()
            try {
                val res = apiClient.apiService.getFamilyMembers()
                if (res.success && !res.data.isNullOrEmpty()) {
                    familyList = res.data
                }
            } catch (_: Exception) {}

            withContext(Dispatchers.Main) {
            val items = mutableListOf<LuxuryDialogs.SelectionItem>()
            items.add(
                LuxuryDialogs.SelectionItem(
                    icon = "👤",
                    title = "لنفسي ($firstName)",
                    badge = ""
                ) {
                    processBooking(paymentMethod, txId, null)
                }
            )
            familyList.forEach { member ->
                val ageBadge = if (member.age != null) "${member.age} سنة" else member.relationship
                items.add(
                    LuxuryDialogs.SelectionItem(
                        icon = "👨‍👩‍👧",
                        title = "${member.name} (${member.relationship})",
                        badge = ageBadge
                    ) {
                        processBooking(paymentMethod, txId, member.id)
                    }
                )
            }

            LuxuryDialogs.showSelectionDialog(
                context = this@DoctorDetailsActivity,
                icon = "📋",
                title = "لمن هذا الموعد؟",
                items = items,
                actionButtonText = "➕ إضافة فرد عائلة"
            ) {
                showAddNewFamilyMemberDialog { newMemberId ->
                    processBooking(paymentMethod, txId, newMemberId)
                }
            }
            }
        }
    }

    private fun showAddNewFamilyMemberDialog(onMemberAdded: (Int) -> Unit) {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_add_family_member, null)
        val etName = dialogView.findViewById<EditText>(R.id.etFamilyName)
        val spRelation = dialogView.findViewById<android.widget.Spinner>(R.id.spFamilyRelation)
        val etAge = dialogView.findViewById<EditText>(R.id.etFamilyAge)
        val rgGender = dialogView.findViewById<RadioGroup>(R.id.rgFamilyGender)

        val relations = arrayOf("ابن", "ابنة", "زوجة", "زوج", "أب", "أم", "أخ", "أخت", "آخر")
        spRelation.adapter = android.widget.ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, relations)

        LuxuryDialogs.showStyledFormDialog(
            context = this,
            icon = "👨‍👩‍👧",
            title = "إضافة فرد عائلة",
            contentView = dialogView,
            positiveText = "حفظ ومتابعة"
        ) { dialog ->
            val name = etName.text.toString().trim()
            val relation = spRelation.selectedItem?.toString() ?: "ابن"
            val age = etAge.text.toString().trim().toIntOrNull()
            val gender = if (rgGender.checkedRadioButtonId == R.id.rbGenderFemale) "female" else "male"

            if (name.isBlank()) {
                Toast.makeText(this, "يرجى إدخال اسم المريض", Toast.LENGTH_SHORT).show()
                return@showStyledFormDialog
            }

            lifecycleScope.launch(Dispatchers.IO) {
                try {
                    val payload = mutableMapOf<String, Any>(
                        "name" to name,
                        "relationship" to relation,
                        "gender" to gender
                    )
                    if (age != null) payload["age"] = age

                    val res = apiClient.apiService.addFamilyMember(payload)
                    withContext(Dispatchers.Main) {
                        if (res.success && res.data != null) {
                            dialog.dismiss()
                            Toast.makeText(this@DoctorDetailsActivity, "تمت إضافة ${res.data.name}", Toast.LENGTH_SHORT).show()
                            onMemberAdded(res.data.id)
                        } else {
                            Toast.makeText(this@DoctorDetailsActivity, res.message ?: "تعذر الإضافة", Toast.LENGTH_SHORT).show()
                        }
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(this@DoctorDetailsActivity, "تعذر الاتصال بالخادم", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }
}
