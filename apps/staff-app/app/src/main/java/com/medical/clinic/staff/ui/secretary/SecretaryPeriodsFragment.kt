package com.medical.clinic.staff.ui.secretary

import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.medical.clinic.staff.data.models.PeriodItem
import com.medical.clinic.staff.data.models.SecretaryDoctorItem
import com.medical.clinic.staff.data.repository.SecretaryRepository
import com.medical.clinic.staff.data.utils.Resource
import com.medical.clinic.staff.databinding.FragmentSecretaryPeriodsBinding
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class SecretaryPeriodsFragment : Fragment() {

    private data class WeeklyPeriodSlot(
        var startTime: String = "09:00",
        var endTime: String = "13:00"
    )

    private data class WeeklyDayConfig(
        val calendarDay: Int,
        val label: String,
        var enabled: Boolean = false,
        val slots: MutableList<WeeklyPeriodSlot> = mutableListOf(WeeklyPeriodSlot())
    )

    private data class WeeklyPeriodOccurrence(
        val date: String,
        val slot: WeeklyPeriodSlot
    )

    private var _binding: FragmentSecretaryPeriodsBinding? = null
    private val binding get() = _binding!!

    @Inject
    lateinit var secretaryRepository: SecretaryRepository

    @Inject
    lateinit var sessionManager: com.medical.clinic.staff.data.local.SessionManager

    @Inject
    lateinit var apiService: com.medical.clinic.staff.data.api.ApiService

    private lateinit var periodsAdapter: PeriodsAdapter
    private var doctorsList = listOf<SecretaryDoctorItem>()
    private var selectedDoctorId: Int? = null

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSecretaryPeriodsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupRecyclerView()
        setupListeners()
        loadDoctors()
    }

    private fun setupRecyclerView() {
        periodsAdapter = PeriodsAdapter(
            onEditCapacity = { item ->
                com.medical.clinic.staff.ui.utils.ProfileGuard.checkOrPrompt(requireContext(), sessionManager) {
                    showEditCapacityDialog(item)
                }
            }
        )
        binding.rvPeriods.layoutManager = LinearLayoutManager(requireContext())
        binding.rvPeriods.adapter = periodsAdapter
    }

    private fun setupListeners() {
        binding.btnAddPeriod.setOnClickListener {
            com.medical.clinic.staff.ui.utils.ProfileGuard.checkOrPrompt(requireContext(), sessionManager) {
                val docId = selectedDoctorId
                if (docId == null) {
                    Toast.makeText(requireContext(), "يرجى اختيار الطبيب أولاً", Toast.LENGTH_SHORT).show()
                } else {
                    showAddPeriodDialog(docId)
                }
            }
        }

        binding.btnWeeklyPeriodTemplate.setOnClickListener {
            com.medical.clinic.staff.ui.utils.ProfileGuard.checkOrPrompt(requireContext(), sessionManager) {
                selectedDoctorId?.let(::showWeeklyPeriodTemplateDialog)
                    ?: Toast.makeText(requireContext(), "يرجى اختيار الطبيب أولاً", Toast.LENGTH_SHORT).show()
            }
        }

        binding.swipeRefreshPeriods.setOnRefreshListener {
            selectedDoctorId?.let { loadPeriods(it) } ?: run {
                binding.swipeRefreshPeriods.isRefreshing = false
            }
        }

        binding.spDoctors.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (position >= 0 && position < doctorsList.size) {
                    val doc = doctorsList[position]
                    selectedDoctorId = doc.id
                    loadPeriods(doc.id)
                }
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
    }

    private fun loadDoctors() {
        if (sessionManager.isGuestMode()) {
            binding.layoutEmptyPeriods.visibility = View.VISIBLE
            return
        }

        // ⚡ كاش الأطباء المحلي للعمل بسلاسة في ظروف الإنترنت الضعيف
        sessionManager.getString("cached_sec_doctors")?.let { cachedJson ->
            try {
                val listType = object : com.google.gson.reflect.TypeToken<List<SecretaryDoctorItem>>() {}.type
                val cached = com.google.gson.Gson().fromJson<List<SecretaryDoctorItem>>(cachedJson, listType)
                if (!cached.isNullOrEmpty() && doctorsList.isEmpty()) {
                    doctorsList = cached
                    val names = doctorsList.map { "${it.fullName} (${it.specialty ?: ""})" }
                    val adapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_dropdown_item, names)
                    binding.spDoctors.adapter = adapter
                    selectedDoctorId = doctorsList[0].id
                    loadPeriods(doctorsList[0].id)
                }
            } catch (_: Exception) {}
        }

        viewLifecycleOwner.lifecycleScope.launch {
            val res = secretaryRepository.getSecretaryDoctors()
            if (res is Resource.Success && res.data != null) {
                doctorsList = res.data
                sessionManager.saveString("cached_sec_doctors", com.google.gson.Gson().toJson(doctorsList))
                if (doctorsList.isNotEmpty()) {
                    val names = doctorsList.map { "${it.fullName} (${it.specialty ?: ""})" }
                    val adapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_dropdown_item, names)
                    binding.spDoctors.adapter = adapter
                    selectedDoctorId = doctorsList[0].id
                    loadPeriods(doctorsList[0].id)
                } else {
                    binding.layoutEmptyPeriods.visibility = View.VISIBLE
                }
            } else if (doctorsList.isEmpty()) {
                Toast.makeText(requireContext(), res.message ?: "فشل جلب الأطباء", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun filterActivePeriods(list: List<PeriodItem>): List<PeriodItem> {
        val yemenTz = java.util.TimeZone.getTimeZone("GMT+3")
        val nowCal = java.util.Calendar.getInstance(yemenTz)
        val todayStr = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).apply {
            timeZone = yemenTz
        }.format(nowCal.time)
        val currentMinutes = nowCal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + nowCal.get(java.util.Calendar.MINUTE)

        return list.filter { p ->
            val pDate = p.date.take(10)
            if (pDate < todayStr) {
                false
            } else if (pDate == todayStr) {
                val endMin = if (!p.endTime.isNullOrBlank()) {
                    val parts = p.endTime.split(":")
                    val h = parts.getOrNull(0)?.toIntOrNull() ?: 0
                    val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
                    h * 60 + m
                } else if (!p.startTime.isNullOrBlank()) {
                    val parts = p.startTime.split(":")
                    val h = parts.getOrNull(0)?.toIntOrNull() ?: 0
                    val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
                    h * 60 + m + 60
                } else {
                    1440
                }
                endMin > currentMinutes
            } else {
                true
            }
        }
    }

    private fun loadPeriods(doctorId: Int) {
        // ⚡ قراءة فترات الطبيب من الكاش المحلي أولاً مع فلترة المنتهية
        sessionManager.getString("cached_periods_doc_$doctorId")?.let { cachedJson ->
            try {
                val listType = object : com.google.gson.reflect.TypeToken<List<PeriodItem>>() {}.type
                val cachedList = com.google.gson.Gson().fromJson<List<PeriodItem>>(cachedJson, listType)
                val activeCached = filterActivePeriods(cachedList ?: emptyList())
                if (activeCached.isNotEmpty()) {
                    periodsAdapter.submitList(activeCached)
                    binding.layoutEmptyPeriods.visibility = View.GONE
                }
            } catch (_: Exception) {}
        }

        binding.swipeRefreshPeriods.isRefreshing = true
        viewLifecycleOwner.lifecycleScope.launch {
            val res = secretaryRepository.getDoctorPeriods(doctorId)
            binding.swipeRefreshPeriods.isRefreshing = false

            if (res is Resource.Success && res.data != null) {
                val activeList = filterActivePeriods(res.data)
                sessionManager.saveString("cached_periods_doc_$doctorId", com.google.gson.Gson().toJson(activeList))
                periodsAdapter.submitList(activeList)
                if (activeList.isEmpty()) {
                    binding.layoutEmptyPeriods.visibility = View.VISIBLE
                } else {
                    binding.layoutEmptyPeriods.visibility = View.GONE
                }
            } else {
                Toast.makeText(requireContext(), res.message ?: "فشل جلب الفترات", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun showEditCapacityDialog(item: PeriodItem) {
        val input = EditText(requireContext()).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            filters = arrayOf(android.text.InputFilter.LengthFilter(3))
            setText(item.maxBookings.toString())
            setSelection(text.length)
        }

        AlertDialog.Builder(requireContext())
            .setTitle("تعديل السعة القصوى للمقاعد")
            .setMessage("أدخل السعة الجديدة. يجب أن تكون أكبر من عدد الحجوزات الحالية (${item.bookedCount}).")
            .setView(input)
            .setPositiveButton("حفظ") { _, _ ->
                val newCap = input.text.toString().toIntOrNull()
                if (newCap != null && newCap > 0) {
                    if (newCap <= item.bookedCount) {
                        Toast.makeText(requireContext(), "يجب أن تكون السعة الجديدة أكبر من عدد الحجوزات الحالية (${item.bookedCount} حجز)", Toast.LENGTH_LONG).show()
                    } else {
                        updateCapacity(item, newCap)
                    }
                } else {
                    Toast.makeText(requireContext(), "يرجى إدخال رقم صحيح", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun updateCapacity(item: PeriodItem, newCapacity: Int) {
        if (newCapacity <= item.bookedCount) {
            Toast.makeText(
                requireContext(),
                "يجب أن تكون السعة الجديدة أكبر من عدد الحجوزات الحالية (${item.bookedCount} حجز)",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        viewLifecycleOwner.lifecycleScope.launch {
            val res = secretaryRepository.updateMaxBookings(item.id, newCapacity)
            if (res is Resource.Success) {
                Toast.makeText(requireContext(), "تم تعديل السعة بنجاح", Toast.LENGTH_SHORT).show()
                selectedDoctorId?.let { loadPeriods(it) }
            } else {
                Toast.makeText(requireContext(), res.message ?: "فشل تعديل السعة", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun showAddPeriodDialog(doctorId: Int) {
        val context = requireContext()
        val calendar = java.util.Calendar.getInstance().apply {
            add(java.util.Calendar.DAY_OF_MONTH, 1) // Start from tomorrow by default
        }
        val dateFmt = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ENGLISH)
        var selectedDate = dateFmt.format(calendar.time)
        var selectedStartTime = "09:00"
        var selectedEndTime = "13:00"
        val cairo = androidx.core.content.res.ResourcesCompat.getFont(context, com.medical.clinic.staff.R.font.font_cairo)
        val primaryColor = androidx.core.content.ContextCompat.getColor(context, com.medical.clinic.staff.R.color.brand_primary)
        val textColor = androidx.core.content.ContextCompat.getColor(context, com.medical.clinic.staff.R.color.on_surface_dark)

        val container = android.widget.LinearLayout(context).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(dp(18), dp(10), dp(18), dp(8))
        }

        // Date Picker + Next Day Row
        val dateRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
        }

        val btnDate = com.google.android.material.button.MaterialButton(context).apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(42), 1.3f).apply { marginEnd = dp(6) }
            text = selectedDate
            textSize = 12.5f
            typeface = cairo
            cornerRadius = dp(12)
            setBackgroundColor(primaryColor)
            setTextColor(android.graphics.Color.WHITE)
            setOnClickListener {
                val dpd = android.app.DatePickerDialog(
                    context,
                    { _, y, m, d ->
                        calendar.set(y, m, d)
                        selectedDate = dateFmt.format(calendar.time)
                        text = selectedDate
                    },
                    calendar.get(java.util.Calendar.YEAR),
                    calendar.get(java.util.Calendar.MONTH),
                    calendar.get(java.util.Calendar.DAY_OF_MONTH)
                )
                dpd.datePicker.minDate = System.currentTimeMillis() - 1000
                dpd.show()
            }
        }
        dateRow.addView(btnDate)

        val btnNextDay = com.google.android.material.button.MaterialButton(context).apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(42), 1f)
            text = "اليوم التالي"
            textSize = 12f
            typeface = cairo
            cornerRadius = dp(12)
            setBackgroundColor(androidx.core.content.ContextCompat.getColor(context, com.medical.clinic.staff.R.color.brand_primary_soft))
            setTextColor(androidx.core.content.ContextCompat.getColor(context, com.medical.clinic.staff.R.color.brand_primary_light))
            strokeColor = android.content.res.ColorStateList.valueOf(primaryColor)
            strokeWidth = dp(1)
            setOnClickListener {
                calendar.add(java.util.Calendar.DAY_OF_MONTH, 1)
                selectedDate = dateFmt.format(calendar.time)
                btnDate.text = selectedDate
            }
        }
        dateRow.addView(btnNextDay)
        container.addView(dateRow)

        // Time buttons layout
        val timeLayout = android.widget.LinearLayout(context).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL
            setPadding(0, dp(10), 0, dp(8))
        }

        val btnStartTime = com.google.android.material.button.MaterialButton(context).apply {
            layoutParams = android.widget.LinearLayout.LayoutParams(0, dp(42), 1f).apply {
                marginEnd = dp(6)
            }
            text = "من $selectedStartTime"
            textSize = 12.5f
            typeface = cairo
            cornerRadius = dp(12)
            setBackgroundColor(primaryColor)
            setTextColor(android.graphics.Color.WHITE)
            setOnClickListener {
                android.app.TimePickerDialog(
                    context,
                    { _, h, m ->
                        selectedStartTime = String.format(java.util.Locale.ENGLISH, "%02d:%02d", h, m)
                        text = "من $selectedStartTime"
                    },
                    9, 0, false
                ).show()
            }
        }
        timeLayout.addView(btnStartTime)

        val btnEndTime = com.google.android.material.button.MaterialButton(context).apply {
            layoutParams = android.widget.LinearLayout.LayoutParams(0, dp(42), 1f)
            text = "إلى $selectedEndTime"
            textSize = 12.5f
            typeface = cairo
            cornerRadius = dp(12)
            setBackgroundColor(primaryColor)
            setTextColor(android.graphics.Color.WHITE)
            setOnClickListener {
                android.app.TimePickerDialog(
                    context,
                    { _, h, m ->
                        selectedEndTime = String.format(java.util.Locale.ENGLISH, "%02d:%02d", h, m)
                        text = "إلى $selectedEndTime"
                    },
                    13, 0, false
                ).show()
            }
        }
        timeLayout.addView(btnEndTime)
        container.addView(timeLayout)

        // Max bookings
        val tvCapLabel = android.widget.TextView(context).apply {
            text = "السعة"
            textSize = 12f
            typeface = cairo
            setTextColor(textColor)
            setPadding(0, dp(4), 0, dp(2))
        }
        container.addView(tvCapLabel)

        val etCapacity = EditText(context).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setText("15")
            textSize = 13f
            typeface = cairo
            setTextColor(textColor)
        }
        container.addView(etCapacity)

        // Notes
        val tvNotesLabel = android.widget.TextView(context).apply {
            text = "الملاحظات"
            textSize = 12f
            typeface = cairo
            setTextColor(textColor)
            setPadding(0, dp(8), 0, dp(2))
        }
        container.addView(tvNotesLabel)

        val etNotes = EditText(context).apply {
            setText("فترة")
            textSize = 13f
            typeface = cairo
            setTextColor(textColor)
        }
        container.addView(etNotes)

        val dialog = AlertDialog.Builder(context)
            .setTitle("إضافة فترة")
            .setView(container)
            .setPositiveButton("حفظ") { _, _ ->
                val yemenTz = java.util.TimeZone.getTimeZone("GMT+3")
                val nowCal = java.util.Calendar.getInstance(yemenTz)
                val todayStr = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).apply {
                    timeZone = yemenTz
                }.format(nowCal.time)
                val currentMinutes = nowCal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + nowCal.get(java.util.Calendar.MINUTE)

                if (selectedDate < todayStr) {
                    Toast.makeText(context, "لا يمكن إضافة فترة لتاريخ سابق", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                if (selectedStartTime >= selectedEndTime) {
                    Toast.makeText(context, "وقت البداية يجب أن يكون قبل النهاية", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val endParts = selectedEndTime.split(":")
                val endMinutes = (endParts.getOrNull(0)?.toIntOrNull() ?: 0) * 60 + (endParts.getOrNull(1)?.toIntOrNull() ?: 0)
                if (selectedDate == todayStr && endMinutes <= currentMinutes) {
                    Toast.makeText(context, "انتهى وقت هذه الفترة اليوم", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val maxCap = etCapacity.text.toString().toIntOrNull() ?: 15
                val notes = etNotes.text.toString().trim()
                val payload = mapOf<String, Any>(
                    "doctor_id" to doctorId,
                    "date" to selectedDate,
                    "start_time" to selectedStartTime,
                    "end_time" to selectedEndTime,
                    "max_bookings" to maxCap,
                    "notes" to notes
                )
                createPeriod(doctorId, payload)
            }
            .setNeutralButton("قالب أسبوعي") { _, _ ->
                showWeeklyPeriodTemplateDialog(doctorId)
            }
            .setNegativeButton("إلغاء", null)
            .create()
        dialog.show()
    }

    private fun createPeriod(doctorId: Int, payload: Map<String, Any>) {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val res = apiService.createDirectPeriod(payload)
                if (res.isSuccessful && res.body()?.success == true) {
                    Toast.makeText(requireContext(), "تمت إضافة وتفعيل الفترة بنجاح ✅", Toast.LENGTH_SHORT).show()
                    loadPeriods(doctorId)
                } else {
                    Toast.makeText(requireContext(), res.body()?.message ?: "فشل إنشاء الفترة", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(requireContext(), com.medical.clinic.staff.data.utils.ErrorMapper.fromException(e), Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun showWeeklyPeriodTemplateDialog(doctorId: Int) {
        val context = requireContext()
        val days = listOf(
            WeeklyDayConfig(java.util.Calendar.SATURDAY, "السبت"),
            WeeklyDayConfig(java.util.Calendar.SUNDAY, "الأحد"),
            WeeklyDayConfig(java.util.Calendar.MONDAY, "الاثنين"),
            WeeklyDayConfig(java.util.Calendar.TUESDAY, "الثلاثاء"),
            WeeklyDayConfig(java.util.Calendar.WEDNESDAY, "الأربعاء"),
            WeeklyDayConfig(java.util.Calendar.THURSDAY, "الخميس"),
            WeeklyDayConfig(java.util.Calendar.FRIDAY, "الجمعة")
        )

        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(10))
        }
        val cairo = androidx.core.content.res.ResourcesCompat.getFont(context, com.medical.clinic.staff.R.font.font_cairo)
        val cardBg = androidx.core.content.ContextCompat.getColor(context, com.medical.clinic.staff.R.color.surface_dark_elevated)
        val strokeClr = androidx.core.content.ContextCompat.getColor(context, com.medical.clinic.staff.R.color.brand_stroke_alpha)
        val textClr = androidx.core.content.ContextCompat.getColor(context, com.medical.clinic.staff.R.color.on_surface_dark)

        val scrollView = ScrollView(context).apply {
            addView(content)
        }

        days.forEach { day ->
            val dayCard = com.google.android.material.card.MaterialCardView(context).apply {
                radius = dp(14).toFloat()
                cardElevation = dp(3).toFloat()
                strokeWidth = dp(1)
                strokeColor = strokeClr
                setCardBackgroundColor(cardBg)
                val params = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = dp(8)
                }
                layoutParams = params
            }
            val dayContent = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), dp(6), dp(12), dp(10))
            }
            val daySwitch = com.google.android.material.materialswitch.MaterialSwitch(context).apply {
                text = day.label
                textSize = 13.5f
                typeface = cairo
                setTextColor(textClr)
                isChecked = day.enabled
            }
            val slotsContainer = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
            }

            fun timeToMins(t: String): Int {
                val p = t.split(":")
                return (p.getOrNull(0)?.toIntOrNull() ?: 0) * 60 + (p.getOrNull(1)?.toIntOrNull() ?: 0)
            }
            fun minsToTime(total: Int): String {
                val clamped = total.coerceIn(0, 23 * 60 + 59)
                return String.format(java.util.Locale.US, "%02d:%02d", clamped / 60, clamped % 60)
            }

            fun renderSlots() {
                slotsContainer.removeAllViews()
                val primaryClr = androidx.core.content.ContextCompat.getColor(context, com.medical.clinic.staff.R.color.brand_primary)
                val softBg = androidx.core.content.ContextCompat.getColor(context, com.medical.clinic.staff.R.color.brand_primary_soft)
                val lightTint = androidx.core.content.ContextCompat.getColor(context, com.medical.clinic.staff.R.color.brand_primary_light)

                day.slots.forEachIndexed { index, slot ->
                    val slotRow = LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = android.view.Gravity.CENTER_VERTICAL
                        setPadding(0, dp(4), 0, dp(4))
                    }

                    val btnStart = com.google.android.material.button.MaterialButton(context).apply {
                        text = "من ${slot.startTime}"
                        textSize = 12f
                        typeface = cairo
                        cornerRadius = dp(10)
                        setBackgroundColor(softBg)
                        setTextColor(lightTint)
                        strokeColor = android.content.res.ColorStateList.valueOf(primaryClr)
                        strokeWidth = dp(1)
                        insetTop = 0
                        insetBottom = 0
                        layoutParams = LinearLayout.LayoutParams(0, dp(40), 1f).apply { marginEnd = dp(4) }
                        setOnClickListener {
                            val sp = slot.startTime.split(":")
                            android.app.TimePickerDialog(
                                context,
                                { _, h, m ->
                                    val newStart = h * 60 + m
                                    if (index > 0) {
                                        val prevEnd = timeToMins(day.slots[index - 1].endTime)
                                        if (newStart < prevEnd + 30) {
                                            Toast.makeText(
                                                context,
                                                "يجب أن تبدأ الفترة بعد نهاية السابقة بـ 30 دقيقة على الأقل",
                                                Toast.LENGTH_LONG
                                            ).show()
                                            return@TimePickerDialog
                                        }
                                    }
                                    slot.startTime = minsToTime(newStart)
                                    if (timeToMins(slot.endTime) <= newStart) {
                                        slot.endTime = minsToTime(newStart + 180)
                                    }
                                    renderSlots()
                                },
                                sp.getOrNull(0)?.toIntOrNull() ?: 9,
                                sp.getOrNull(1)?.toIntOrNull() ?: 0,
                                false
                            ).show()
                        }
                    }

                    val btnEnd = com.google.android.material.button.MaterialButton(context).apply {
                        text = "إلى ${slot.endTime}"
                        textSize = 12f
                        typeface = cairo
                        cornerRadius = dp(10)
                        setBackgroundColor(softBg)
                        setTextColor(lightTint)
                        strokeColor = android.content.res.ColorStateList.valueOf(primaryClr)
                        strokeWidth = dp(1)
                        insetTop = 0
                        insetBottom = 0
                        layoutParams = LinearLayout.LayoutParams(0, dp(40), 1f).apply { marginEnd = dp(4) }
                        setOnClickListener {
                            val ep = slot.endTime.split(":")
                            android.app.TimePickerDialog(
                                context,
                                { _, h, m ->
                                    val newEnd = h * 60 + m
                                    val curStart = timeToMins(slot.startTime)
                                    if (newEnd <= curStart) {
                                        Toast.makeText(context, "وقت النهاية يجب أن يكون بعد البداية", Toast.LENGTH_SHORT).show()
                                        return@TimePickerDialog
                                    }
                                    slot.endTime = minsToTime(newEnd)
                                    if (index + 1 < day.slots.size) {
                                        val nextStart = timeToMins(day.slots[index + 1].startTime)
                                        if (nextStart < newEnd + 30) {
                                            day.slots[index + 1].startTime = minsToTime(newEnd + 30)
                                        }
                                    }
                                    renderSlots()
                                },
                                ep.getOrNull(0)?.toIntOrNull() ?: 13,
                                ep.getOrNull(1)?.toIntOrNull() ?: 0,
                                false
                            ).show()
                        }
                    }

                    slotRow.addView(btnStart)
                    slotRow.addView(btnEnd)

                    if (day.slots.size > 1) {
                        val removeButton = com.google.android.material.button.MaterialButton(context).apply {
                            text = "×"
                            textSize = 15f
                            typeface = cairo
                            cornerRadius = dp(10)
                            setBackgroundColor(android.graphics.Color.parseColor("#33EF4444"))
                            setTextColor(android.graphics.Color.parseColor("#EF4444"))
                            insetTop = 0
                            insetBottom = 0
                            minimumWidth = 0
                            minWidth = 0
                            layoutParams = LinearLayout.LayoutParams(dp(40), dp(40))
                            setOnClickListener {
                                day.slots.removeAt(index)
                                renderSlots()
                            }
                        }
                        slotRow.addView(removeButton)
                    }
                    slotsContainer.addView(slotRow)
                }
                slotsContainer.visibility = if (day.enabled) View.VISIBLE else View.GONE
            }

            val addSlotButton = com.google.android.material.button.MaterialButton(context).apply {
                text = "+ فترة أخرى"
                textSize = 12f
                typeface = cairo
                cornerRadius = dp(10)
                insetTop = 0
                insetBottom = 0
                setBackgroundColor(androidx.core.content.ContextCompat.getColor(context, com.medical.clinic.staff.R.color.brand_primary))
                setTextColor(android.graphics.Color.WHITE)
                setOnClickListener {
                    val lastEnd = timeToMins(day.slots.lastOrNull()?.endTime ?: "13:00")
                    val nextStart = lastEnd + 30
                    if (nextStart >= 23 * 60 + 30) {
                        Toast.makeText(context, "لا يوجد وقت كافٍ لفترة إضافية في هذا اليوم", Toast.LENGTH_SHORT).show()
                        return@setOnClickListener
                    }
                    val nextEnd = (nextStart + 180).coerceAtMost(23 * 60 + 59)
                    day.slots.add(WeeklyPeriodSlot(minsToTime(nextStart), minsToTime(nextEnd)))
                    renderSlots()
                }
            }
            dayContent.addView(daySwitch)
            dayContent.addView(slotsContainer)
            dayContent.addView(addSlotButton)
            daySwitch.setOnCheckedChangeListener { _, checked ->
                day.enabled = checked
                slotsContainer.visibility = if (checked) View.VISIBLE else View.GONE
                addSlotButton.visibility = if (checked) View.VISIBLE else View.GONE
            }
            renderSlots()
            addSlotButton.visibility = if (day.enabled) View.VISIBLE else View.GONE
            dayCard.addView(dayContent)
            content.addView(dayCard)
        }

        val dialog = AlertDialog.Builder(context)
            .setTitle("قالب الفترات الأسبوعي")
            .setView(scrollView)
            .setPositiveButton("إنشاء للأربعة أسابيع", null)
            .setNegativeButton("إلغاء", null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val validationError = validateWeeklyDays(days)
                if (validationError != null) {
                    Toast.makeText(context, validationError, Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
                dialog.dismiss()
                createWeeklyPeriods(doctorId, days)
            }
        }
        dialog.show()
    }

    private fun validateWeeklyDays(days: List<WeeklyDayConfig>): String? {
        val enabledDays = days.filter { it.enabled }
        if (enabledDays.isEmpty()) return "فعّل يوماً واحداً على الأقل في القالب"

        for (day in enabledDays) {
            if (day.slots.isEmpty()) return "أضف فترة واحدة على الأقل ليوم ${day.label}"
            val sortedSlots = day.slots.sortedBy { timeToMinutes(it.startTime) }
            for (slot in sortedSlots) {
                if (timeToMinutes(slot.startTime) >= timeToMinutes(slot.endTime)) {
                    return "وقت نهاية فترة يوم ${day.label} يجب أن يكون بعد وقت بدايتها"
                }
            }
            for (index in 1 until sortedSlots.size) {
                if (timeToMinutes(sortedSlots[index].startTime) < timeToMinutes(sortedSlots[index - 1].endTime)) {
                    return "فترات يوم ${day.label} متداخلة؛ عدّل أوقاتها أولاً"
                }
            }
        }
        return null
    }

    private fun createWeeklyPeriods(doctorId: Int, days: List<WeeklyDayConfig>) {
        viewLifecycleOwner.lifecycleScope.launch {
            val existingResult = secretaryRepository.getDoctorPeriods(doctorId)
            if (existingResult !is Resource.Success || existingResult.data == null) {
                Toast.makeText(
                    requireContext(),
                    existingResult.message ?: "تعذر التحقق من الفترات المسجلة مسبقاً",
                    Toast.LENGTH_LONG
                ).show()
                return@launch
            }

            val yemenTimeZone = java.util.TimeZone.getTimeZone("GMT+3")
            val calendar = java.util.Calendar.getInstance(yemenTimeZone).apply {
                set(java.util.Calendar.HOUR_OF_DAY, 0)
                set(java.util.Calendar.MINUTE, 0)
                set(java.util.Calendar.SECOND, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }
            val dateFormat = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).apply {
                timeZone = yemenTimeZone
            }
            val today = dateFormat.format(calendar.time)
            val currentTime = java.util.Calendar.getInstance(yemenTimeZone)
            val currentMinutes = currentTime.get(java.util.Calendar.HOUR_OF_DAY) * 60 +
                currentTime.get(java.util.Calendar.MINUTE)
            val daysByWeekday = days.filter { it.enabled }.associateBy { it.calendarDay }
            val occurrences = mutableListOf<WeeklyPeriodOccurrence>()
            var skippedPast = 0

            repeat(28) {
                val dayConfig = daysByWeekday[calendar.get(java.util.Calendar.DAY_OF_WEEK)]
                if (dayConfig != null) {
                    val date = dateFormat.format(calendar.time)
                    dayConfig.slots.forEach { slot ->
                        if (date == today && timeToMinutes(slot.endTime) <= currentMinutes) {
                            skippedPast++
                        } else {
                            occurrences.add(WeeklyPeriodOccurrence(date, slot))
                        }
                    }
                }
                calendar.add(java.util.Calendar.DAY_OF_YEAR, 1)
            }

            val existingKeys = existingResult.data.mapTo(mutableSetOf()) {
                "${it.date.take(10)}|${it.startTime.take(5)}|${it.endTime.take(5)}"
            }
            val toCreate = occurrences.filterNot {
                "${it.date}|${it.slot.startTime}|${it.slot.endTime}" in existingKeys
            }
            val skippedExisting = occurrences.size - toCreate.size
            if (toCreate.isEmpty()) {
                showWeeklyCreationSummary(0, skippedExisting, skippedPast, emptyList())
                return@launch
            }

            val progressText = TextView(requireContext()).apply {
                text = "جاري إنشاء الفترات..."
                setPadding(dp(20), dp(12), dp(20), dp(8))
            }
            val progressBar = android.widget.ProgressBar(
                requireContext(),
                null,
                android.R.attr.progressBarStyleHorizontal
            ).apply {
                max = toCreate.size
                progress = 0
                setPadding(dp(20), 0, dp(20), dp(16))
            }
            val progressContent = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.VERTICAL
                addView(progressText)
                addView(progressBar)
            }
            val progressDialog = AlertDialog.Builder(requireContext())
                .setTitle("إنشاء الفترات")
                .setView(progressContent)
                .setCancelable(false)
                .create()
            progressDialog.show()

            var created = 0
            var failed = 0
            val failureMessages = mutableListOf<String>()
            toCreate.forEachIndexed { index, occurrence ->
                val payload = mapOf<String, Any>(
                    "doctor_id" to doctorId,
                    "date" to occurrence.date,
                    "start_time" to occurrence.slot.startTime,
                    "end_time" to occurrence.slot.endTime,
                    "max_bookings" to 15,
                    "notes" to "فترة من القالب الأسبوعي"
                )
                try {
                    val response = apiService.createDirectPeriod(payload)
                    if (response.isSuccessful && response.body()?.success == true) {
                        created++
                    } else {
                        failed++
                        if (failureMessages.size < 3) {
                            failureMessages.add(response.body()?.message ?: "فشل إنشاء ${occurrence.date} ${occurrence.slot.startTime}")
                        }
                    }
                } catch (error: Exception) {
                    failed++
                    if (failureMessages.size < 3) {
                        failureMessages.add(com.medical.clinic.staff.data.utils.ErrorMapper.fromException(error))
                    }
                }
                progressBar.progress = index + 1
                progressText.text = "تمت معالجة ${index + 1} من ${toCreate.size} فترة"
            }

            progressDialog.dismiss()
            selectedDoctorId?.let(::loadPeriods)
            showWeeklyCreationSummary(created, skippedExisting, skippedPast, failureMessages, failed)
        }
    }

    private fun showWeeklyCreationSummary(
        created: Int,
        skippedExisting: Int,
        skippedPast: Int,
        failureMessages: List<String>,
        failed: Int = failureMessages.size
    ) {
        val summary = buildString {
            append("تم إنشاء $created فترة.")
            if (skippedExisting > 0) append("\nتم تجاوز $skippedExisting فترة موجودة مسبقاً.")
            if (skippedPast > 0) append("\nتم تجاوز $skippedPast فترة انتهى وقتها اليوم.")
            if (failed > 0) {
                append("\nتعذر إنشاء $failed فترة.")
                failureMessages.forEach { append("\n• $it") }
            }
        }
        AlertDialog.Builder(requireContext())
            .setTitle(if (failed == 0) "اكتمل إنشاء القالب" else "اكتمل مع وجود أخطاء")
            .setMessage(summary)
            .setPositiveButton("حسناً", null)
            .show()
    }

    private fun timeToMinutes(time: String): Int {
        val parts = time.split(":")
        return (parts.getOrNull(0)?.toIntOrNull() ?: 0) * 60 +
            (parts.getOrNull(1)?.toIntOrNull() ?: 0)
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
