package com.medical.clinic.staff.ui.secretary

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import android.graphics.Typeface
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.medical.clinic.staff.data.models.SecretaryDoctorItem
import com.medical.clinic.staff.data.models.StaffAppointmentItem
import com.medical.clinic.staff.data.repository.DoctorRepository
import com.medical.clinic.staff.data.repository.SecretaryRepository
import com.medical.clinic.staff.data.utils.Resource
import com.medical.clinic.staff.databinding.FragmentSecretaryDashboardBinding
import com.medical.clinic.staff.data.local.SessionManager
import com.medical.clinic.staff.ui.utils.ProfileGuard
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@AndroidEntryPoint
class SecretaryDashboardFragment : Fragment() {

    private var _binding: FragmentSecretaryDashboardBinding? = null
    private val binding get() = _binding!!

    @Inject
    lateinit var secretaryRepository: SecretaryRepository

    @Inject
    lateinit var doctorRepository: DoctorRepository

    @Inject
    lateinit var sessionManager: SessionManager

    @Inject
    lateinit var apiService: com.medical.clinic.staff.data.api.ApiService

    private var doctorsList = listOf<SecretaryDoctorItem>()
    private var allAppointments = listOf<StaffAppointmentItem>()
    private var currentAppointmentFilter: String = "all"
    private val confirmingAppointmentIds = mutableSetOf<Int>()

    // Jobs prevent duplicate requests and cancel work when a newer refresh starts.
    private var dashboardLoadJob: Job? = null
    private var pendingDoctorsLoadJob: Job? = null
    private var financialStatsLoadJob: Job? = null
    private var appointmentLoadJob: Job? = null
    private var appointmentFilterJob: Job? = null

    // Render appointments in small batches to keep the UI responsive.
    private var filteredAppointments: List<StaffAppointmentItem> = emptyList()
    private var visibleAppointmentsCount = 0
    private val appointmentsPageSize = 10

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSecretaryDashboardBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        com.medical.clinic.staff.ui.utils.InputValidationUtils.applyArabicNameRules(binding.etWalkInName, 25)
        com.medical.clinic.staff.ui.utils.InputValidationUtils.applyPhoneRules(binding.etWalkInPhone, 9)
        loadData()
        setupListeners()
    }

    private fun loadData() {
        if (sessionManager.isGuestMode()) {
            binding.tvSecDocCount.text = "0"
            binding.tvSecOffersCount.text = "0"
            binding.tvSecScheduleStatusBadge.text = "وضع الزائر · استكمال بيانات الحساب مطلوب"
            binding.swipeRefreshDashboard.isRefreshing = false
            return
        }

        // Ignore repeated refresh taps while the main dashboard request is running.
        if (dashboardLoadJob?.isActive == true) {
            binding.swipeRefreshDashboard.isRefreshing = false
            return
        }

        // A refresh replaces older requests so results cannot race and overwrite newer data.
        pendingDoctorsLoadJob?.cancel()
        financialStatsLoadJob?.cancel()
        appointmentLoadJob?.cancel()
        appointmentFilterJob?.cancel()

        dashboardLoadJob = viewLifecycleOwner.lifecycleScope.launch {
            try {
                // Load cached schedule off the UI thread, then show it immediately.
                val cachedScheduleJson = withContext(Dispatchers.IO) {
                    sessionManager.getString("cached_sec_schedule")
                }
                val cachedSchedule = if (cachedScheduleJson.isNullOrBlank()) {
                    null
                } else {
                    withContext(Dispatchers.Default) {
                        runCatching {
                            com.google.gson.Gson().fromJson(
                                cachedScheduleJson,
                                com.medical.clinic.staff.data.models.ClinicScheduleData::class.java
                            )
                        }.getOrNull()
                    }
                }
                cachedSchedule?.let { if (_binding != null) updateScheduleCard(it) }

                // Load doctors.
                val docRes = secretaryRepository.getSecretaryDoctors()
                if (docRes is Resource.Success && docRes.data != null) {
                    doctorsList = docRes.data
                    val doctorsJson = withContext(Dispatchers.Default) {
                        com.google.gson.Gson().toJson(doctorsList)
                    }
                    withContext(Dispatchers.IO) {
                        sessionManager.saveString("cached_sec_doctors", doctorsJson)
                    }

                    _binding?.let { currentBinding ->
                        currentBinding.tvSecDocCount.text = "${doctorsList.size}"
                        val names = doctorsList.map { "${it.fullName} (${it.specialty ?: ""})" }
                        val adapter = ArrayAdapter(
                            currentBinding.root.context,
                            android.R.layout.simple_spinner_dropdown_item,
                            names
                        )
                        currentBinding.spWalkInDoctor.adapter = adapter
                    }
                }

                // Load offers.
                val offersRes = secretaryRepository.getOffers()
                if (offersRes is Resource.Success && offersRes.data != null) {
                    _binding?.tvSecOffersCount?.text = "${offersRes.data.size}"
                }

                // Load clinic schedule from the server. A schedule failure must not
                // prevent appointments, financials, or pending requests from loading.
                try {
                    val schedRes = apiService.getClinicSchedule()
                    if (schedRes.isSuccessful && schedRes.body()?.success == true) {
                        val schedData = schedRes.body()?.data
                        if (schedData != null) {
                            val scheduleJson = withContext(Dispatchers.Default) {
                                com.google.gson.Gson().toJson(schedData)
                            }
                            withContext(Dispatchers.IO) {
                                sessionManager.saveString("cached_sec_schedule", scheduleJson)
                            }
                            if (_binding != null) updateScheduleCard(schedData)
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Continue loading the other dashboard sections.
                }

                // These sections have their own jobs to avoid duplicate requests.
                loadPendingDoctors()
                loadAppointments()
                loadFinancialStats()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Keep already displayed cached data if a request fails.
            } finally {
                _binding?.swipeRefreshDashboard?.isRefreshing = false
            }
        }
    }

    private fun updateScheduleCard(data: com.medical.clinic.staff.data.models.ClinicScheduleData) {
        if (data.is24Hours == 1) {
            binding.tvSecScheduleStatusBadge.text = "مفتوح الآن · دوام متواصل 24 ساعة"
            binding.tvSecScheduleDetails.text = "استقبال المرضى والحجوزات متاح على مدار الساعة."
        } else {
            val status = data.statusLabel ?: if (data.isOpen == true) "مفتوح الآن" else "مغلق حالياً"
            val rawHours = data.workingHoursDisplay ?: "من ${data.openTime ?: "08:00"} إلى ${data.closeTime ?: "22:00"}"
            val hours = if (rawHours.contains("NaN")) "من 08:00 ص إلى 11:00 م" else rawHours
            binding.tvSecScheduleStatusBadge.text = "$status ($hours)"
            binding.tvSecScheduleDetails.text = "القالب: ${if (data.scheduleType == "weekly") "أسبوعي مخصص" else "يومي موحد"} | أوقات العمل: $hours"
        }
    }

    private fun setupListeners() {
        binding.swipeRefreshDashboard.setOnRefreshListener {
            loadData()
        }

        binding.btnLoadMoreAppointments.setOnClickListener {
            visibleAppointmentsCount =
                (visibleAppointmentsCount + appointmentsPageSize).coerceAtMost(filteredAppointments.size)
            renderNextAppointmentsPage()
        }

        val toggleWalkInForm = {
            if (binding.layoutWalkInForm.visibility == View.VISIBLE) {
                binding.layoutWalkInForm.visibility = View.GONE
                binding.tvWalkInHeaderIcon.text = "+"
                binding.tvWalkInToggleArrow.text = "فتح"
                binding.tvWalkInHeaderSubtitle.text = "عرض نموذج تسجيل مريض حضوري"
            } else {
                binding.layoutWalkInForm.visibility = View.VISIBLE
                binding.tvWalkInHeaderIcon.text = "−"
                binding.tvWalkInToggleArrow.text = "إغلاق"
                binding.tvWalkInHeaderSubtitle.text = "تسجيل مريض حضوري دون حجز مسبق"
            }
        }
        binding.layoutToggleWalkInHeader.setOnClickListener { toggleWalkInForm() }

        // فتح تفاصيل الحجوزات والسعة المتاحة عند الضغط على البطاقة
        binding.cardAppointmentsSection.setOnClickListener {
            AppointmentDetailsDialogHelper.showBookingsAndCapacityDialog(requireContext(), allAppointments)
        }
        binding.tvAppointmentsCountBadge.setOnClickListener {
            AppointmentDetailsDialogHelper.showBookingsAndCapacityDialog(requireContext(), allAppointments)
        }

        binding.chipGroupAppointmentFilter.setOnCheckedStateChangeListener { _, checkedIds ->
            val checkedId = checkedIds.firstOrNull() ?: com.medical.clinic.staff.R.id.chipFilterAll
            currentAppointmentFilter = when (checkedId) {
                com.medical.clinic.staff.R.id.chipFilterUpcoming -> "upcoming"
                com.medical.clinic.staff.R.id.chipFilterCompleted -> "completed"
                com.medical.clinic.staff.R.id.chipFilterPast -> "past"
                com.medical.clinic.staff.R.id.chipFilterNoShow -> "no_show"
                com.medical.clinic.staff.R.id.chipFilterCancelled -> "cancelled"
                else -> "all"
            }
            applyAppointmentFilter()
        }

        binding.chipGroupFinancialRange.setOnCheckedStateChangeListener { _, checkedIds ->
            val checkedId = checkedIds.firstOrNull() ?: com.medical.clinic.staff.R.id.chipFinAll
            val range = when (checkedId) {
                com.medical.clinic.staff.R.id.chipFinToday -> "today"
                com.medical.clinic.staff.R.id.chipFinWeek -> "week"
                com.medical.clinic.staff.R.id.chipFinMonth -> "month"
                else -> "all"
            }
            loadFinancialStats(range)
        }

        binding.cardClinicSchedule.setOnClickListener {
            ProfileGuard.checkOrPrompt(requireContext(), sessionManager) {
                com.medical.clinic.staff.ui.utils.ClinicDialogHelper.showClinicScheduleDialog(
                    context = requireContext(),
                    scope = viewLifecycleOwner.lifecycleScope,
                    apiService = apiService,
                    onSaved = { sched ->
                        updateScheduleCard(sched)
                    }
                )
            }
        }
        binding.btnAddWalkInToQueue.setOnClickListener {
            ProfileGuard.checkOrPrompt(requireContext(), sessionManager) {
                val rawName = binding.etWalkInName.text?.toString() ?: ""
                val name = com.medical.clinic.staff.ui.utils.InputValidationUtils.sanitize(rawName)

                if (!com.medical.clinic.staff.ui.utils.InputValidationUtils.isStrictlyArabicName(name)) {
                    binding.tilWalkInName.error = "اسم المريض يجب أن يكون بأحرف عربية فقط (بين 3 و 25 حرفاً)"
                    return@checkOrPrompt
                }
                binding.tilWalkInName.error = null

                val rawPhone = binding.etWalkInPhone.text?.toString()?.trim() ?: ""
                val cleanPhone = rawPhone.replace(Regex("^(\\+?967)"), "")
                if (cleanPhone.isNotEmpty() && !com.medical.clinic.staff.ui.utils.InputValidationUtils.isValidPhone(cleanPhone)) {
                    binding.tilWalkInPhone.error = "رقم هاتف المريض يجب أن يتكون من 9 أرقام تبدأ بـ 7"
                    return@checkOrPrompt
                }
                binding.tilWalkInPhone.error = null

                val docPos = binding.spWalkInDoctor.selectedItemPosition
                if (docPos < 0 || docPos >= doctorsList.size) {
                    Toast.makeText(requireContext(), "يرجى اختيار الطبيب", Toast.LENGTH_SHORT).show()
                    return@checkOrPrompt
                }
                val doctorId = doctorsList[docPos].id

                addWalkInPatient(doctorId, name, cleanPhone.takeIf { it.isNotEmpty() })
            }
        }
    }

    private fun addWalkInPatient(doctorId: Int, name: String, phone: String?) {
        binding.btnAddWalkInToQueue.isEnabled = false
        viewLifecycleOwner.lifecycleScope.launch {
            val res = doctorRepository.addPatientToQueue(doctorId, name, phone)
            binding.btnAddWalkInToQueue.isEnabled = true

            if (res is Resource.Success && res.data != null) {
                Toast.makeText(requireContext(), "تمت إضافة المريض بنجاح، رقم الدور: #${res.data.queueNumber}", Toast.LENGTH_LONG).show()
                binding.etWalkInName.text?.clear()
                binding.etWalkInPhone.text?.clear()
            } else {
                Toast.makeText(requireContext(), res.message ?: "فشل إضافة المريض", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // ═══════════════════════════════════════════
    // CLINIC FINANCIAL & REVENUE SECTION
    // ═══════════════════════════════════════════

    private fun loadFinancialStats(range: String = "all") {
        financialStatsLoadJob?.cancel()
        financialStatsLoadJob = viewLifecycleOwner.lifecycleScope.launch {
            try {
                // Show cached totals first, but decode JSON away from the main thread.
                if (range == "all") {
                    val cachedJson = withContext(Dispatchers.IO) {
                        sessionManager.getString("cached_sec_financials")
                    }
                    if (!cachedJson.isNullOrBlank()) {
                        val cachedStats = withContext(Dispatchers.Default) {
                            runCatching {
                                com.google.gson.Gson().fromJson(
                                    cachedJson,
                                    com.medical.clinic.staff.data.models.ClinicFinancialStats::class.java
                                )
                            }.getOrNull()
                        }
                        if (cachedStats != null && _binding != null) {
                            displayFinancialStats(cachedStats)
                        }
                    }
                }

                val res = apiService.getClinicFinancialStats(range)
                if (res.isSuccessful && res.body()?.success == true) {
                    val stats = res.body()?.data
                    if (stats != null) {
                        if (range == "all") {
                            val statsJson = withContext(Dispatchers.Default) {
                                com.google.gson.Gson().toJson(stats)
                            }
                            withContext(Dispatchers.IO) {
                                sessionManager.saveString("cached_sec_financials", statsJson)
                            }
                        }
                        if (_binding != null) displayFinancialStats(stats)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Cached figures remain visible if the network is unavailable.
            }
        }
    }

    private fun displayFinancialStats(stats: com.medical.clinic.staff.data.models.ClinicFinancialStats) {
        val formatMoney = { num: Double ->
            "${String.format(java.util.Locale.US, "%,.0f", num)} ر.ي"
        }

        binding.tvSecCommissionNotice.text = "عمولة المنصة: ${stats.commissionRate}% (للاطلاع فقط وغير قابلة للتعديل)"
        binding.tvSecTotalNetRevenueBadge.text = formatMoney(stats.totalNetRevenue)
        binding.tvSecTotalApptCount.text = "${stats.totalAppointments} حجز"
        binding.tvSecTotalNetRevenue.text = formatMoney(stats.totalNetRevenue)

        binding.layoutDoctorsFinancialContainer.removeAllViews()

        if (stats.doctors.isEmpty()) {
            binding.tvNoDoctorsFinancial.visibility = View.VISIBLE
        } else {
            binding.tvNoDoctorsFinancial.visibility = View.GONE
            for (doc in stats.doctors) {
                binding.layoutDoctorsFinancialContainer.addView(createDoctorFinancialCard(doc, stats.commissionRate))
            }
        }
    }

    private fun createDoctorFinancialCard(doc: com.medical.clinic.staff.data.models.DoctorFinancialItem, commRate: Double): View {
        val context = requireContext()
        val card = com.google.android.material.card.MaterialCardView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 12
            }
            radius = 14f * resources.displayMetrics.density
            cardElevation = 1.5f * resources.displayMetrics.density
            strokeWidth = (1 * resources.displayMetrics.density).toInt()
            setStrokeColor(ContextCompat.getColor(context, com.medical.clinic.staff.R.color.divider))
            setCardBackgroundColor(ContextCompat.getColor(context, com.medical.clinic.staff.R.color.surface_deep))
        }

        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 16, 20, 16)
        }

        // Row 1: Doctor Name & Net Revenue Badge
        val row1 = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
        }

        val tvName = TextView(context).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            text = "د. ${doc.doctorName}"
            textSize = 14.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(ContextCompat.getColor(context, com.medical.clinic.staff.R.color.on_surface_dark))
        }
        row1.addView(tvName)

        val tvDoctorNet = TextView(context).apply {
            text = "العائد: ${String.format(java.util.Locale.US, "%,.0f", doc.netRevenue)} ر.ي"
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(ContextCompat.getColor(context, com.medical.clinic.staff.R.color.brand_primary))
        }
        row1.addView(tvDoctorNet)
        content.addView(row1)

        // Row 2: Specialty + Pricing details after commission deduction
        val tvPricing = TextView(context).apply {
            val originalFee = String.format(java.util.Locale.US, "%,.0f", doc.consultationFee)
            val netPerBooking = String.format(java.util.Locale.US, "%,.0f", doc.netFeePerBooking)
            text = "${doc.specialty ?: "طبيب"} • سعر الحجز: $originalFee ر.ي (صافي الحجز بعد الخصم: $netPerBooking ر.ي)"
            textSize = 11.5f
            setTextColor(ContextCompat.getColor(context, com.medical.clinic.staff.R.color.on_surface_dark_tertiary))
            setPadding(0, 4, 0, 0)
        }
        content.addView(tvPricing)

        // Row 3: Bookings count & Gross vs Net Breakdown
        val rowStats = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 10, 0, 0)
        }

        val tvApptCount = TextView(context).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            text = "عدد الحجوزات: ${doc.appointmentsCount} حجز"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(ContextCompat.getColor(context, com.medical.clinic.staff.R.color.on_surface_dark_secondary))
        }
        rowStats.addView(tvApptCount)

        val tvCommissionDeducted = TextView(context).apply {
            text = "عمولة الإدارة المخصومة: ${String.format(java.util.Locale.US, "%,.0f", doc.adminCommission)} ر.ي"
            textSize = 11f
            setTextColor(ContextCompat.getColor(context, com.medical.clinic.staff.R.color.on_surface_dark_tertiary))
        }
        rowStats.addView(tvCommissionDeducted)
        content.addView(rowStats)

        card.addView(content)
        return card
    }

    // ═══════════════════════════════════════════
    // PENDING DOCTORS APPROVAL SECTION
    // ═══════════════════════════════════════════

    private fun loadPendingDoctors() {
        pendingDoctorsLoadJob?.cancel()
        pendingDoctorsLoadJob = viewLifecycleOwner.lifecycleScope.launch {
            try {
                val res = apiService.getPendingDoctors()
                if (res.isSuccessful && res.body()?.success == true) {
                    val list = res.body()?.data ?: emptyList()
                    _binding?.let { currentBinding ->
                        currentBinding.tvPendingCountBadge.text = "${list.size} طلب"
                        currentBinding.layoutPendingDoctorsContainer.removeAllViews()

                        if (list.isEmpty()) {
                            currentBinding.tvNoPendingDoctors.visibility = View.VISIBLE
                        } else {
                            currentBinding.tvNoPendingDoctors.visibility = View.GONE
                            for (doc in list) {
                                currentBinding.layoutPendingDoctorsContainer.addView(
                                    createPendingDoctorCard(doc)
                                )
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Keep the current pending-doctors view if the request fails.
            }
        }
    }

    private fun createPendingDoctorCard(doc: SecretaryDoctorItem): View {
        val context = requireContext()
        val card = com.google.android.material.card.MaterialCardView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 16
            }
            radius = 16f * resources.displayMetrics.density
            cardElevation = 2f * resources.displayMetrics.density
            strokeWidth = (1 * resources.displayMetrics.density).toInt()
            setStrokeColor(ContextCompat.getColor(context, com.medical.clinic.staff.R.color.divider))
            setCardBackgroundColor(ContextCompat.getColor(context, com.medical.clinic.staff.R.color.surface_dark_elevated))
        }

        val contentLayout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 20, 24, 20)
        }

        val infoRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
        }

        val iconSize = (40 * resources.displayMetrics.density).toInt()
        val tvIcon = TextView(context).apply {
            layoutParams = LinearLayout.LayoutParams(iconSize, iconSize).apply {
                marginEnd = (12 * resources.displayMetrics.density).toInt()
            }
            text = "د."
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            gravity = android.view.Gravity.CENTER
            setTextColor(
                ContextCompat.getColor(
                    context,
                    com.medical.clinic.staff.R.color.brand_primary
                )
            )
            setBackgroundResource(
                com.medical.clinic.staff.R.drawable.bg_circle_primary_soft
            )
        }
        infoRow.addView(tvIcon)

        val textLayout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val tvName = TextView(context).apply {
            text = "د. ${doc.fullName}"
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(ContextCompat.getColor(context, com.medical.clinic.staff.R.color.on_surface_dark))
        }
        textLayout.addView(tvName)

        val tvDetails = TextView(context).apply {
            text = "${doc.specialty ?: "طبيب عام"} • ${doc.phone ?: ""}"
            textSize = 12f
            setTextColor(ContextCompat.getColor(context, com.medical.clinic.staff.R.color.on_surface_dark_tertiary))
            setPadding(0, 4, 0, 0)
        }
        textLayout.addView(tvDetails)
        infoRow.addView(textLayout)
        contentLayout.addView(infoRow)

        val btnRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 16, 0, 0)
        }

        val btnApprove = com.google.android.material.button.MaterialButton(context).apply {
            layoutParams = LinearLayout.LayoutParams(0, (40 * resources.displayMetrics.density).toInt(), 1f).apply {
                marginEnd = 8
            }
            text = "اعتماد الطبيب"
            textSize = 12f
            setBackgroundColor(ContextCompat.getColor(context, com.medical.clinic.staff.R.color.brand_primary))
            setOnClickListener {
                ProfileGuard.checkOrPrompt(context, sessionManager) {
                    performApproveDoctor(doc.id, doc.fullName)
                }
            }
        }
        btnRow.addView(btnApprove)

        val btnReject = com.google.android.material.button.MaterialButton(
            context,
            null,
            com.google.android.material.R.attr.materialButtonOutlinedStyle
        ).apply {
            layoutParams = LinearLayout.LayoutParams(0, (40 * resources.displayMetrics.density).toInt(), 1f)
            text = "رفض الطلب"
            textSize = 12f
            setTextColor(ContextCompat.getColor(context, com.medical.clinic.staff.R.color.brand_danger))
            strokeColor = android.content.res.ColorStateList.valueOf(
                ContextCompat.getColor(context, com.medical.clinic.staff.R.color.brand_danger)
            )
            setOnClickListener {
                ProfileGuard.checkOrPrompt(context, sessionManager) {
                    performRejectDoctor(doc.id, doc.fullName)
                }
            }
        }
        btnRow.addView(btnReject)
        contentLayout.addView(btnRow)

        card.addView(contentLayout)
        return card
    }

    private fun performApproveDoctor(doctorId: Int, name: String) {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val res = apiService.approveDoctor(doctorId)
                if (res.isSuccessful && res.body()?.success == true) {
                    Toast.makeText(requireContext(), "تم اعتماد الطبيب $name بنجاح", Toast.LENGTH_SHORT).show()
                    loadData()
                } else {
                    Toast.makeText(requireContext(), res.body()?.message ?: "فشل اعتماد الطبيب", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(requireContext(), "خطأ: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun performRejectDoctor(doctorId: Int, name: String) {
        AlertDialog.Builder(requireContext())
            .setTitle("تأكيد رفض الطلب")
            .setMessage("هل أنت متأكد من رفض انضمام الطبيب $name للعيادة؟")
            .setPositiveButton("رفض") { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    try {
                        val res = apiService.rejectDoctor(doctorId)
                        if (res.isSuccessful && res.body()?.success == true) {
                            Toast.makeText(requireContext(), "تم رفض طلب الانضمام", Toast.LENGTH_SHORT).show()
                            loadData()
                        } else {
                            Toast.makeText(requireContext(), res.body()?.message ?: "فشل الرفض", Toast.LENGTH_SHORT).show()
                        }
                    } catch (e: Exception) {
                        Toast.makeText(requireContext(), "خطأ: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    // ═══════════════════════════════════════════
    // APPOINTMENTS & CONFIRMATIONS SECTION
    // ═══════════════════════════════════════════

    private fun loadAppointments() {
        appointmentLoadJob?.cancel()
        appointmentLoadJob = viewLifecycleOwner.lifecycleScope.launch {
            try {
                // Read cache on IO and parse the potentially large JSON on Default.
                val cachedJson = withContext(Dispatchers.IO) {
                    sessionManager.getString("cached_sec_appointments")
                }

                if (!cachedJson.isNullOrBlank()) {
                    val cachedList = withContext(Dispatchers.Default) {
                        runCatching {
                            val listType = object :
                                com.google.gson.reflect.TypeToken<List<StaffAppointmentItem>>() {}.type
                            com.google.gson.Gson().fromJson<List<StaffAppointmentItem>>(
                                cachedJson,
                                listType
                            ) ?: emptyList()
                        }.getOrDefault(emptyList())
                    }
                    allAppointments = cachedList
                    applyAppointmentFilter()
                }

                val res = apiService.getAppointments()
                if (res.isSuccessful && res.body()?.success == true) {
                    val list = res.body()?.data ?: emptyList()
                    allAppointments = list
                    applyAppointmentFilter()

                    // Serialize large appointment lists away from the UI thread.
                    val cacheJson = withContext(Dispatchers.Default) {
                        com.google.gson.Gson().toJson(list)
                    }
                    withContext(Dispatchers.IO) {
                        sessionManager.saveString("cached_sec_appointments", cacheJson)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Keep cached appointments visible if the network request fails.
            }
        }
    }

    private fun applyAppointmentFilter() {
        val source = allAppointments
        val selectedFilter = currentAppointmentFilter

        appointmentFilterJob?.cancel()
        appointmentFilterJob = viewLifecycleOwner.lifecycleScope.launch {
            val filtered = withContext(Dispatchers.Default) {
                buildFilteredAppointments(source, selectedFilter)
            }
            if (_binding != null) {
                displayAppointments(filtered)
            }
        }
    }

    private fun buildFilteredAppointments(
        source: List<StaffAppointmentItem>,
        selectedFilter: String
    ): List<StaffAppointmentItem> {
        val yemenTz = java.util.TimeZone.getTimeZone("GMT+3")
        val nowCal = java.util.Calendar.getInstance(yemenTz)
        val todayStr = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).apply {
            timeZone = yemenTz
        }.format(nowCal.time)
        val currentMinutes = nowCal.get(java.util.Calendar.HOUR_OF_DAY) * 60 +
                nowCal.get(java.util.Calendar.MINUTE)

        return source.filter { appt ->
            val apptDate = appt.periodDate?.take(10) ?: ""
            val endMin = if (!appt.periodEndTime.isNullOrBlank()) {
                val parts = appt.periodEndTime.split(":")
                val h = parts.getOrNull(0)?.toIntOrNull() ?: 0
                val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
                h * 60 + m
            } else if (!appt.slotTime.isNullOrBlank()) {
                val parts = appt.slotTime.split(":")
                val h = parts.getOrNull(0)?.toIntOrNull() ?: 0
                val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
                h * 60 + m + 30
            } else {
                1440
            }

            val isPastDateTime = (apptDate.isNotEmpty() && apptDate < todayStr) ||
                    (apptDate == todayStr && endMin <= currentMinutes)

            when (selectedFilter) {
                "upcoming" -> appt.status != "cancelled" && appt.status != "no_show" &&
                        appt.status != "completed" && !isPastDateTime
                "completed" -> appt.status == "completed"
                "past" -> isPastDateTime || appt.status == "completed"
                "no_show" -> appt.status == "no_show"
                "cancelled" -> appt.status == "cancelled"
                else -> true
            }
        }.sortedWith(
            // Keep the original booking order: oldest created_at first.
            // When created_at is equal, use ID for stable ordering; missing dates go last.
            compareBy<StaffAppointmentItem> { it.createdAt.isNullOrBlank() }
                .thenBy { it.createdAt.orEmpty() }
                .thenBy { it.id }
        )
    }

    private fun displayAppointments(list: List<StaffAppointmentItem>) {
        filteredAppointments = list
        visibleAppointmentsCount = minOf(appointmentsPageSize, filteredAppointments.size)
        binding.tvAppointmentsCountBadge.text = "${filteredAppointments.size} حجز"
        binding.layoutAppointmentsContainer.removeAllViews()

        if (filteredAppointments.isEmpty()) {
            binding.tvNoAppointments.visibility = View.VISIBLE
            binding.btnLoadMoreAppointments.visibility = View.GONE
            return
        }

        binding.tvNoAppointments.visibility = View.GONE
        renderNextAppointmentsPage()
    }

    private fun renderNextAppointmentsPage() {
        val currentBinding = _binding ?: return
        val container = currentBinding.layoutAppointmentsContainer
        val endIndex = visibleAppointmentsCount.coerceAtMost(filteredAppointments.size)

        // Only inflate the next batch, not the complete appointment history.
        for (index in container.childCount until endIndex) {
            container.addView(createAppointmentCard(filteredAppointments[index]))
        }

        val remaining = filteredAppointments.size - endIndex
        currentBinding.btnLoadMoreAppointments.visibility =
            if (remaining > 0) View.VISIBLE else View.GONE
        currentBinding.btnLoadMoreAppointments.text = "عرض المزيد ($remaining)"
    }

    private fun createAppointmentCard(appt: StaffAppointmentItem): View {
        val context = requireContext()
        val card = com.google.android.material.card.MaterialCardView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 16
            }
            radius = 16f * resources.displayMetrics.density
            cardElevation = 2f * resources.displayMetrics.density
            strokeWidth = (1 * resources.displayMetrics.density).toInt()
            setStrokeColor(ContextCompat.getColor(context, com.medical.clinic.staff.R.color.divider))
            setCardBackgroundColor(ContextCompat.getColor(context, com.medical.clinic.staff.R.color.surface_dark_elevated))
        }

        val contentLayout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 20, 24, 20)
        }

        // Header: Patient Name & Status Badge
        val topRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
        }

        val tvPatName = TextView(context).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            text = appt.patientName?.takeIf { it.isNotBlank() } ?: "اسم المريض غير متوفر"
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(ContextCompat.getColor(context, com.medical.clinic.staff.R.color.on_surface_dark))
        }
        topRow.addView(tvPatName)

        val tvStatus = TextView(context).apply {
            val (statusText, bgRes, colorRes) = when (appt.status) {
                "confirmed" -> Triple("مؤكد", com.medical.clinic.staff.R.drawable.bg_status_accepted, com.medical.clinic.staff.R.color.brand_primary)
                "completed" -> Triple("مكتمل", com.medical.clinic.staff.R.drawable.bg_status_accepted, com.medical.clinic.staff.R.color.brand_primary)
                "cancelled" -> Triple("ملغي", com.medical.clinic.staff.R.drawable.bg_status_cancelled, com.medical.clinic.staff.R.color.brand_danger)
                "no_show" -> Triple("لم يحضر", com.medical.clinic.staff.R.drawable.bg_status_cancelled, com.medical.clinic.staff.R.color.brand_danger)
                else -> Triple("قيد الانتظار", com.medical.clinic.staff.R.drawable.bg_status_pending, com.medical.clinic.staff.R.color.status_waiting)
            }
            text = statusText
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(ContextCompat.getColor(context, colorRes))
            setBackgroundResource(bgRes)
            setPadding(16, 6, 16, 6)
        }
        topRow.addView(tvStatus)
        contentLayout.addView(topRow)

        // Details: Doctor name + Date + Time + Queue number
        val dateDisplay = if (!appt.periodDate.isNullOrBlank()) appt.periodDate.take(10) else "اليوم"
        val timeDisplay = when {
            !appt.slotTime.isNullOrBlank() -> appt.slotTime
            !appt.periodStartTime.isNullOrBlank() -> "${appt.periodStartTime} - ${appt.periodEndTime ?: ""}"
            else -> ""
        }
        val doctorDisplay = appt.doctorName ?: "الطبيب"
        val queueDisplay = if (appt.queueNumber != null && appt.queueNumber > 0) "• دور: #${appt.queueNumber}" else ""

        val tvSub = TextView(context).apply {
            text = "الطبيب: د. $doctorDisplay  •  $dateDisplay  •  $timeDisplay  $queueDisplay"
            textSize = 12f
            setTextColor(ContextCompat.getColor(context, com.medical.clinic.staff.R.color.on_surface_dark_secondary))
            setPadding(0, 6, 0, 0)
        }
        contentLayout.addView(tvSub)

        // If status is pending, show a confirmation button.
        // Disable it when a request for this appointment is already in progress.
        if (appt.status == "pending") {
            val isConfirming = appt.id in confirmingAppointmentIds

            val btnConfirm = com.google.android.material.button.MaterialButton(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    (40 * resources.displayMetrics.density).toInt()
                ).apply {
                    topMargin = 14
                }
                text = if (isConfirming) "جارٍ تأكيد الحجز..." else "تأكيد الحجز"
                textSize = 12f
                isEnabled = !isConfirming
                setBackgroundColor(
                    ContextCompat.getColor(
                        context,
                        com.medical.clinic.staff.R.color.brand_primary
                    )
                )
            }

            btnConfirm.setOnClickListener {
                ProfileGuard.checkOrPrompt(context, sessionManager) {
                    performConfirmAppointment(appt.id, btnConfirm)
                }
            }

            contentLayout.addView(btnConfirm)
        }

        card.addView(contentLayout)
        return card
    }

    private fun performConfirmAppointment(
        appointmentId: Int,
        confirmButton: com.google.android.material.button.MaterialButton
    ) {
        // Prevent duplicate requests for the same appointment.
        if (!confirmingAppointmentIds.add(appointmentId)) {
            return
        }

        confirmButton.isEnabled = false
        confirmButton.text = "جارٍ تأكيد الحجز..."

        viewLifecycleOwner.lifecycleScope.launch {
            var confirmationSucceeded = false

            try {
                val res = apiService.confirmAppointment(appointmentId)

                if (res.isSuccessful && res.body()?.success == true) {
                    confirmationSucceeded = true

                    // Update the local list immediately so the UI reflects
                    // the successful operation without waiting for the next API fetch.
                    allAppointments = withContext(Dispatchers.Default) {
                        allAppointments.map { appointment ->
                            if (appointment.id == appointmentId) {
                                appointment.copy(status = "confirmed")
                            } else {
                                appointment
                            }
                        }
                    }

                    val updatedCacheJson = withContext(Dispatchers.Default) {
                        com.google.gson.Gson().toJson(allAppointments)
                    }
                    withContext(Dispatchers.IO) {
                        sessionManager.saveString(
                            "cached_sec_appointments",
                            updatedCacheJson
                        )
                    }

                    applyAppointmentFilter()

                    context?.let { ctx ->
                        Toast.makeText(
                            ctx,
                            "تم تأكيد الحجز وإشعار المريض بنجاح",
                            Toast.LENGTH_SHORT
                        ).show()
                    }

                    // Re-fetch from the server to keep the local cache in sync.
                    loadAppointments()
                } else {
                    val message = res.body()?.message ?: "فشل تأكيد الحجز"

                    context?.let { ctx ->
                        Toast.makeText(
                            ctx,
                            message,
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            } catch (e: CancellationException) {
                // Preserve coroutine cancellation when the screen is destroyed.
                throw e
            } catch (e: Exception) {
                context?.let { ctx ->
                    Toast.makeText(
                        ctx,
                        "تعذر تأكيد الحجز: ${e.localizedMessage ?: "خطأ غير معروف"}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            } finally {
                confirmingAppointmentIds.remove(appointmentId)

                // On failure, restore the button so the user can retry.
                // On success the appointment card has already been refreshed.
                if (!confirmationSucceeded && _binding != null) {
                    confirmButton.isEnabled = true
                    confirmButton.text = "تأكيد الحجز"
                }
            }
        }
    }

    override fun onDestroyView() {
        dashboardLoadJob?.cancel()
        pendingDoctorsLoadJob?.cancel()
        financialStatsLoadJob?.cancel()
        appointmentLoadJob?.cancel()
        appointmentFilterJob?.cancel()
        super.onDestroyView()
        _binding = null
    }
}
