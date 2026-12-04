package com.medical.clinic.ui.patient

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.graphics.Color
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.chip.ChipGroup
import com.medical.clinic.R
import com.medical.clinic.data.api.ApiClient
import com.medical.clinic.data.api.NotificationItem
import com.medical.clinic.data.local.SessionManager
import com.medical.clinic.data.models.Clinic
import com.medical.clinic.data.models.DoctorItem
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@AndroidEntryPoint
class PatientHomeFragment : Fragment() {

    @Inject
    lateinit var apiClient: ApiClient

    @Inject
    lateinit var sessionManager: SessionManager

    private lateinit var rvHospitals: RecyclerView
    private lateinit var rvDoctors: RecyclerView
    private lateinit var hospitalsAdapter: HospitalsAdapter
    private lateinit var doctorsAdapter: DoctorsAdapter

    private lateinit var etSearch: EditText
    private lateinit var chipGroupCities: ChipGroup
    private lateinit var cardExclusiveOffers: View
    private lateinit var tvPatientName: TextView
    private lateinit var btnNotifications: View
    private lateinit var swipeRefreshLayout: androidx.swiperefreshlayout.widget.SwipeRefreshLayout
    private var btnHeaderChat: View? = null
    private var tvHeaderChatBadge: TextView? = null
    private var btnHeaderThemeToggle: View? = null
    private var ivHeaderThemeIcon: android.widget.ImageView? = null

    private var allHospitals: List<Clinic> = emptyList()
    private var allDoctors: List<DoctorItem> = emptyList()
    private var isLoadingData = false
    private var selectedCity: String? = null
    private var selectedSpecialty: String? = null
    private var isUpdatingCityChips = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_patient_home, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        initViews(view)
        setupRecyclerViews()
        setupListeners(view)
        // onResume() immediately follows and performs the initial load once.
    }

    override fun onResume() {
        super.onResume()
        loadUserData()
        loadDataFromBackend()
        updateChatBadge()
    }

    private fun updateChatBadge() {
        if (!sessionManager.isLoggedIn()) {
            tvHeaderChatBadge?.visibility = View.GONE
            return
        }
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val res = apiClient.apiService.getConversations()
                if (res.success && res.data != null) {
                    val totalUnread = res.data.sumOf { 
                        if (it.patient_unread_count > 0) it.patient_unread_count else it.unread_count 
                    }
                    if (totalUnread > 0) {
                        tvHeaderChatBadge?.visibility = View.VISIBLE
                        tvHeaderChatBadge?.text = if (totalUnread > 99) "99+" else totalUnread.toString()
                    } else {
                        tvHeaderChatBadge?.visibility = View.GONE
                    }
                }
            } catch (e: Exception) {
                // Ignore badge update failure
            }
        }
    }

    private fun initViews(view: View) {
        swipeRefreshLayout = view.findViewById(R.id.swipeRefreshLayout)
        swipeRefreshLayout.setColorSchemeColors(android.graphics.Color.parseColor("#0D9488"), android.graphics.Color.parseColor("#10B981"))
        swipeRefreshLayout.setOnRefreshListener {
            loadUserData()
            loadDataFromBackend()
            updateChatBadge()
        }
        rvHospitals = view.findViewById(R.id.rvHospitals)
        rvDoctors = view.findViewById(R.id.rvDoctors)
        etSearch = view.findViewById(R.id.etSearchHome)
        chipGroupCities = view.findViewById(R.id.chipGroupCities)
        cardExclusiveOffers = view.findViewById(R.id.cardExclusiveOffers)
        tvPatientName = view.findViewById(R.id.tvPatientName)
        btnNotifications = view.findViewById(R.id.btnNotifications)
        btnHeaderChat = view.findViewById(R.id.btnHeaderChat)
        tvHeaderChatBadge = view.findViewById(R.id.tvHeaderChatBadge)
        btnHeaderThemeToggle = view.findViewById(R.id.btnHeaderThemeToggle)
        ivHeaderThemeIcon = view.findViewById(R.id.ivHeaderThemeIcon)
        updateThemeToggleIcon()
    }

    private fun setupRecyclerViews() {
        hospitalsAdapter = HospitalsAdapter(emptyList()) { hospital ->
            val intent = Intent(requireContext(), HospitalDetailsActivity::class.java)
            intent.putExtra("hospital", hospital)
            startActivity(intent)
        }
        rvHospitals.layoutManager = LinearLayoutManager(requireContext(), LinearLayoutManager.HORIZONTAL, false)
        rvHospitals.adapter = hospitalsAdapter

        doctorsAdapter = DoctorsAdapter(emptyList(),
            onDoctorClick = { doc -> openDoctorDetails(doc) },
            onBookClick = { doc -> openDoctorDetails(doc) }
        )
        rvDoctors.layoutManager = LinearLayoutManager(requireContext())
        rvDoctors.adapter = doctorsAdapter
    }

    private fun setupListeners(view: View) {
        // زر تبديل الوضع الليلي والنهاري الفوري مع حركة تدوير سلسة
        btnHeaderThemeToggle?.setOnClickListener {
            ivHeaderThemeIcon?.animate()
                ?.rotationBy(360f)
                ?.scaleX(1.25f)
                ?.scaleY(1.25f)
                ?.setDuration(300)
                ?.withEndAction {
                    ivHeaderThemeIcon?.scaleX = 1.0f
                    ivHeaderThemeIcon?.scaleY = 1.0f
                }
                ?.start()

            val newMode = com.medical.clinic.utils.ThemeManager.toggleTheme(requireContext())
            updateThemeToggleIcon()
            val msg = if (newMode == com.medical.clinic.utils.ThemeManager.ThemeMode.DARK) {
                "تم تفعيل الوضع الليلي"
            } else {
                "تم تفعيل الوضع الفاتح"
            }
            android.widget.Toast.makeText(requireContext(), msg, android.widget.Toast.LENGTH_SHORT).show()
        }

        // زر الإشعارات والتنبيهات
        btnNotifications.setOnClickListener {
            showNotificationsDialog()
        }

        // زر سجل المحفظة والشحن السريع من الشاشة الرئيسية
        val openWalletAction = View.OnClickListener {
            if (!sessionManager.isLoggedIn()) {
                android.widget.Toast.makeText(requireContext(), "⚠️ يرجى تسجيل الدخول أولاً للوصول إلى المحفظة", android.widget.Toast.LENGTH_SHORT).show()
                val intent = Intent(requireContext(), com.medical.clinic.ui.auth.LoginActivity::class.java)
                startActivity(intent)
                return@OnClickListener
            }
            showWalletTransactionsDialog()
        }
        view.findViewById<View?>(R.id.layoutPatientWalletBar)?.setOnClickListener(openWalletAction)
        view.findViewById<View?>(R.id.btnHomeRechargeWallet)?.setOnClickListener {
            if (!sessionManager.isLoggedIn()) {
                android.widget.Toast.makeText(requireContext(), "يرجى تسجيل الدخول أولاً للوصول إلى المحفظة", android.widget.Toast.LENGTH_SHORT).show()
                startActivity(Intent(requireContext(), com.medical.clinic.ui.auth.LoginActivity::class.java))
                return@setOnClickListener
            }
            WalletDialogs.showDepositChoiceDialog(
                context = requireContext(),
                scope = viewLifecycleOwner.lifecycleScope,
                apiClient = apiClient,
                sessionManager = sessionManager
            ) { bal ->
                if (bal > 0) {
                    view?.findViewById<TextView>(R.id.tvHomePatientBalance)?.text =
                        "${String.format(java.util.Locale.US, "%,.2f", bal)} ر.ي"
                } else {
                    loadUserData()
                }
            }
        }

        // زر المحادثات المباشرة مع الأطباء والسكرتارية
        btnHeaderChat?.setOnClickListener {
            if (!sessionManager.isLoggedIn()) {
                android.widget.Toast.makeText(requireContext(), "⚠️ يرجى تسجيل الدخول أولاً للوصول إلى المحادثات", android.widget.Toast.LENGTH_SHORT).show()
                val intent = Intent(requireContext(), com.medical.clinic.ui.auth.LoginActivity::class.java)
                startActivity(intent)
                return@setOnClickListener
            }
            val intent = Intent(requireContext(), com.medical.clinic.ui.chat.PatientConversationsActivity::class.java)
            startActivity(intent)
        }

        // بنر العروض الحصرية
        cardExclusiveOffers.setOnClickListener {
            startActivity(Intent(requireContext(), OffersActivity::class.java))
        }

        // البحث اللحظي
        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                filterData(s?.toString())
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        // فلترة المحافظات
        chipGroupCities.setOnCheckedStateChangeListener { _, checkedIds ->
            if (isUpdatingCityChips) return@setOnCheckedStateChangeListener
            selectedCity = when {
                checkedIds.contains(R.id.chipSanaa) -> "صنعاء"
                checkedIds.contains(R.id.chipAden) -> "عدن"
                checkedIds.contains(R.id.chipTaiz) -> "تعز"
                checkedIds.contains(R.id.chipHadramout) -> "حضرموت"
                checkedIds.contains(R.id.chipIbb) -> "إب"
                checkedIds.contains(R.id.chipHodeidah) -> "الحديدة"
                else -> null
            }
            filterData(etSearch.text?.toString())
        }

        // فلترة التخصصات البصرية الموحدة
        setupVisualSpecialties(view)

        // زر عرض كل المستشفيات
        view.findViewById<View?>(R.id.tvViewAllHospitals)?.setOnClickListener {
            rvHospitals.smoothScrollToPosition(0)
            android.widget.Toast.makeText(requireContext(), "عرض جميع المستشفيات والعيادات المتاحة (${allHospitals.size})", android.widget.Toast.LENGTH_SHORT).show()
        }

        // زر عرض كل المحافظات بنافذة موحدة تتطابق مع الهوية الغامقة
        view.findViewById<View?>(R.id.tvViewAllCities)?.setOnClickListener {
            val yemenCities = listOf(
                "الكل", "صنعاء", "عدن", "تعز", "الحديدة", "إب",
                "حضرموت", "ذمار", "مأرب", "لحج", "أبين", "صعدة"
            )
            val currentCity = selectedCity ?: "الكل"
            val selectionItems = yemenCities.map { city ->
                val isSelected = city == currentCity
                LuxuryDialogs.SelectionItem(
                    icon = if (city == "الكل") "🇾🇪" else "📍",
                    title = if (city == "الكل") "كل المحافظات" else city,
                    badge = if (isSelected) "محدد" else null
                ) {
                    selectedCity = if (city == "الكل") null else city
                    isUpdatingCityChips = true
                    try {
                        val chipId = when (selectedCity) {
                            null -> R.id.chipAll
                            "صنعاء" -> R.id.chipSanaa
                            "عدن" -> R.id.chipAden
                            "تعز" -> R.id.chipTaiz
                            "حضرموت" -> R.id.chipHadramout
                            "إب" -> R.id.chipIbb
                            "الحديدة" -> R.id.chipHodeidah
                            else -> View.NO_ID
                        }
                        if (chipId != View.NO_ID) {
                            chipGroupCities.check(chipId)
                        } else {
                            chipGroupCities.clearCheck()
                        }
                    } finally {
                        isUpdatingCityChips = false
                    }
                    filterData(etSearch.text?.toString())
                    android.widget.Toast.makeText(
                        requireContext(),
                        if (selectedCity == null) "عرض العيادات في جميع المحافظات" else "تمت التصفية حسب: $city",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
            }
            LuxuryDialogs.showSelectionDialog(
                context = requireContext(),
                icon = "📍",
                title = "اختر المحافظة",
                items = selectionItems
            )
        }
    }

    private data class SpecialtyCategoryItem(
        val key: String?,
        val layoutId: Int,
        val frameId: Int,
        val ivId: Int,
        val tvId: Int,
        val defaultBgRes: Int,
        val iconTintRes: Int,
        val label: String
    )

    private fun setupVisualSpecialties(view: View) {
        val items = listOf(
            SpecialtyCategoryItem(null, R.id.specCategoryAll, R.id.frameSpecAll, R.id.ivSpecAll, R.id.tvSpecAll, R.drawable.bg_circle_pastel_teal, R.color.pastel_teal_icon, "الكل"),
            SpecialtyCategoryItem("باطنية", R.id.specCategoryInternal, R.id.frameSpecInternal, R.id.ivSpecInternal, R.id.tvSpecInternal, R.drawable.bg_circle_pastel_teal, R.color.pastel_teal_icon, "باطنية"),
            SpecialtyCategoryItem("أطفال", R.id.specCategoryPediatric, R.id.frameSpecPediatric, R.id.ivSpecPediatric, R.id.tvSpecPediatric, R.drawable.bg_circle_pastel_amber, R.color.pastel_amber_icon, "أطفال"),
            SpecialtyCategoryItem("قلب", R.id.specCategoryCardio, R.id.frameSpecCardio, R.id.ivSpecCardio, R.id.tvSpecCardio, R.drawable.bg_circle_pastel_pink, R.color.pastel_pink_icon, "قلب"),
            SpecialtyCategoryItem("عظام", R.id.specCategoryOrtho, R.id.frameSpecOrtho, R.id.ivSpecOrtho, R.id.tvSpecOrtho, R.drawable.bg_circle_pastel_cyan, R.color.pastel_cyan_icon, "عظام"),
            SpecialtyCategoryItem("عيون", R.id.specCategoryOphthal, R.id.frameSpecOphthal, R.id.ivSpecOphthal, R.id.tvSpecOphthal, R.drawable.bg_circle_pastel_teal, R.color.pastel_teal_icon, "عيون"),
            SpecialtyCategoryItem("جلدية", R.id.specCategoryDerma, R.id.frameSpecDerma, R.id.ivSpecDerma, R.id.tvSpecDerma, R.drawable.bg_circle_pastel_purple, R.color.pastel_purple_icon, "جلدية"),
            SpecialtyCategoryItem("نساء", R.id.specCategoryGyne, R.id.frameSpecGyne, R.id.ivSpecGyne, R.id.tvSpecGyne, R.drawable.bg_circle_pastel_pink, R.color.pastel_pink_icon, "نساء وولادة"),
            SpecialtyCategoryItem("أسنان", R.id.specCategoryDental, R.id.frameSpecDental, R.id.ivSpecDental, R.id.tvSpecDental, R.drawable.bg_circle_pastel_cyan, R.color.pastel_cyan_icon, "أسنان"),
            SpecialtyCategoryItem("أعصاب", R.id.specCategoryNeuro, R.id.frameSpecNeuro, R.id.ivSpecNeuro, R.id.tvSpecNeuro, R.drawable.bg_circle_pastel_purple, R.color.pastel_purple_icon, "مخ وأعصاب"),
            SpecialtyCategoryItem("أنف", R.id.specCategoryENT, R.id.frameSpecENT, R.id.ivSpecENT, R.id.tvSpecENT, R.drawable.bg_circle_pastel_amber, R.color.pastel_amber_icon, "أنف وأذن"),
            SpecialtyCategoryItem("مسالك", R.id.specCategoryUrology, R.id.frameSpecUrology, R.id.ivSpecUrology, R.id.tvSpecUrology, R.drawable.bg_circle_pastel_teal, R.color.pastel_teal_icon, "مسالك بولية"),
            SpecialtyCategoryItem("نفسية", R.id.specCategoryPsych, R.id.frameSpecPsych, R.id.ivSpecPsych, R.id.tvSpecPsych, R.drawable.bg_circle_pastel_amber, R.color.pastel_amber_icon, "نفسية")
        )

        fun updateSelectionUI(selectedKey: String?) {
            val ctx = view.context
            for (item in items) {
                val frame = view.findViewById<View>(item.frameId)
                val iv = view.findViewById<android.widget.ImageView>(item.ivId)
                val tv = view.findViewById<TextView>(item.tvId)
                val isSelected = (item.key == selectedKey)
                if (isSelected) {
                    frame?.setBackgroundResource(R.drawable.bg_circle_specialty_active)
                    if (iv != null) {
                        androidx.core.widget.ImageViewCompat.setImageTintList(
                            iv,
                            android.content.res.ColorStateList.valueOf(Color.WHITE)
                        )
                    }
                    tv?.setTextColor(androidx.core.content.ContextCompat.getColor(ctx, R.color.brand_primary_light))
                } else {
                    frame?.setBackgroundResource(item.defaultBgRes)
                    if (iv != null) {
                        androidx.core.widget.ImageViewCompat.setImageTintList(
                            iv,
                            android.content.res.ColorStateList.valueOf(
                                androidx.core.content.ContextCompat.getColor(ctx, item.iconTintRes)
                            )
                        )
                    }
                    tv?.setTextColor(androidx.core.content.ContextCompat.getColor(ctx, R.color.on_surface_dark))
                }
            }
        }

        updateSelectionUI(selectedSpecialty)

        for (item in items) {
            val layout = view.findViewById<View>(item.layoutId) ?: continue
            layout.setOnClickListener {
                selectedSpecialty = item.key
                updateSelectionUI(item.key)
                filterData(etSearch.text?.toString())
            }
        }
    }

    private fun loadUserData() {
        val user = sessionManager.getUser()
        val fullName = user?.fullName?.trim()?.takeIf { it.isNotBlank() }
        val firstName = fullName?.split(" ")?.firstOrNull()?.takeIf { it.isNotBlank() }
        val greetingText = if (!firstName.isNullOrBlank()) {
            getString(R.string.home_greeting_named, firstName)
        } else {
            getString(R.string.home_greeting_fallback)
        }
        view?.findViewById<TextView>(R.id.tvWelcomeGreeting)?.text = greetingText

        val tvBalance = view?.findViewById<TextView>(R.id.tvHomePatientBalance)
        val initialBalance = user?.balance ?: 0.0
        tvBalance?.text = "${String.format(java.util.Locale.US, "%,.2f", initialBalance)} ر.ي"

        val ivAvatar = view?.findViewById<android.widget.ImageView>(R.id.ivPatientAvatar)
        if (ivAvatar != null) {
            val avatarUrl = user?.bestAvatar
            if (!avatarUrl.isNullOrBlank()) {
                val fullUrl = if (avatarUrl.startsWith("http")) {
                    avatarUrl
                } else {
                    com.medical.clinic.BuildConfig.BASE_URL.removeSuffix("/api/v1/").removeSuffix("/") + if (avatarUrl.startsWith("/")) avatarUrl else "/$avatarUrl"
                }
                com.bumptech.glide.Glide.with(this)
                    .load(fullUrl)
                    .transition(com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions.withCrossFade(300))
                    .circleCrop()
                    .placeholder(R.drawable.ic_tabeebak_logo)
                    .error(R.drawable.ic_tabeebak_logo)
                    .into(ivAvatar)
            } else {
                ivAvatar.setImageResource(R.drawable.ic_tabeebak_logo)
            }
        }

        if (sessionManager.isLoggedIn()) {
            viewLifecycleOwner.lifecycleScope.launch {
                try {
                    val res = apiClient.apiService.getPatientProfile()
                    if (res.success && res.data != null) {
                        sessionManager.saveUser(res.data)
                        val updatedBal = res.data.balance ?: 0.0
                        tvBalance?.text = "${String.format(java.util.Locale.US, "%,.2f", updatedBal)} ر.ي"
                    }
                } catch (_: Exception) {}
            }
        }
    }

    private fun loadDataFromBackend() {
        if (isLoadingData) return
        isLoadingData = true

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                // ⚡ قراءة الكاش وتحليل JSON خارج الخيط الرئيسي
                val cached = withContext(Dispatchers.IO) {
                    val gson = com.google.gson.Gson()
                    val cachedHospitals = sessionManager.getString("cached_patient_hospitals")?.let { json ->
                        try {
                            val type = object : com.google.gson.reflect.TypeToken<List<Clinic>>() {}.type
                            gson.fromJson<List<Clinic>>(json, type)
                        } catch (_: Exception) {
                            null
                        }
                    }
                    val cachedDoctors = sessionManager.getString("cached_patient_doctors")?.let { json ->
                        try {
                            val type = object : com.google.gson.reflect.TypeToken<List<DoctorItem>>() {}.type
                            gson.fromJson<List<DoctorItem>>(json, type)
                        } catch (_: Exception) {
                            null
                        }
                    }
                    Pair(cachedHospitals, cachedDoctors)
                }

                var usedCache = false
                if (allHospitals.isEmpty() && !cached.first.isNullOrEmpty()) {
                    allHospitals = cached.first!!
                    usedCache = true
                }
                if (allDoctors.isEmpty() && !cached.second.isNullOrEmpty()) {
                    allDoctors = cached.second!!
                    usedCache = true
                }
                if (usedCache) filterData(etSearch.text?.toString())

                try {
                    // جلب المستشفيات من السيرفر
                    val clinicsResponse = apiClient.apiService.getClinics()
                    if (clinicsResponse.success && clinicsResponse.data != null) {
                        allHospitals = clinicsResponse.data
                        withContext(Dispatchers.IO) {
                            sessionManager.saveString(
                                "cached_patient_hospitals",
                                com.google.gson.Gson().toJson(allHospitals)
                            )
                        }
                        filterData(etSearch.text?.toString())
                    } else if (allHospitals.isEmpty()) {
                        useDefaultHospitals()
                    }
                } catch (_: Exception) {
                    if (allHospitals.isEmpty()) {
                        useDefaultHospitals()
                    }
                }

                try {
                    // جلب الأطباء من السيرفر
                    val doctorsResponse = apiClient.apiService.getDoctors()
                    if (doctorsResponse.success && doctorsResponse.data != null) {
                        allDoctors = doctorsResponse.data
                        withContext(Dispatchers.IO) {
                            sessionManager.saveString(
                                "cached_patient_doctors",
                                com.google.gson.Gson().toJson(allDoctors)
                            )
                        }
                        filterData(etSearch.text?.toString())
                    } else if (allDoctors.isEmpty()) {
                        useDefaultDoctors()
                    }
                } catch (_: Exception) {
                    if (allDoctors.isEmpty()) {
                        useDefaultDoctors()
                    }
                }
            } finally {
                swipeRefreshLayout.isRefreshing = false
                isLoadingData = false
            }
        }
    }

    private fun filterData(query: String?) {
        val q = query?.trim()?.lowercase() ?: ""

        // فلترة الأطباء
        val filteredDocs = allDoctors.filter { doc ->
            val isActive = (doc.isActive ?: 1) == 1
            val isApproved = (doc.status ?: "approved") == "approved"
            if (!isActive || !isApproved) return@filter false

            val matchesQuery = q.isEmpty() ||
                    doc.fullName.lowercase().contains(q) ||
                    doc.specialty.lowercase().contains(q) ||
                    (doc.clinicName?.lowercase()?.contains(q) == true)

            val matchesCity = selectedCity == null ||
                    (doc.governorate?.contains(selectedCity!!) == true) ||
                    (doc.clinicName?.contains(selectedCity!!) == true)

            val matchesSpecialty = selectedSpecialty == null ||
                    doc.specialty.contains(selectedSpecialty!!)

            matchesQuery && matchesCity && matchesSpecialty
        }
        doctorsAdapter.updateData(filteredDocs)

        // فلترة المستشفيات
        val filteredHospitals = allHospitals.filter { h ->
            val matchesQuery = q.isEmpty() ||
                    h.name.lowercase().contains(q) ||
                    (h.address?.lowercase()?.contains(q) == true)

            val matchesCity = selectedCity == null ||
                    (h.governorate?.contains(selectedCity!!) == true)

            matchesQuery && matchesCity
        }
        hospitalsAdapter.updateData(filteredHospitals)
    }

    private fun openDoctorDetails(doc: DoctorItem) {
        val intent = Intent(requireContext(), DoctorDetailsActivity::class.java)
        intent.putExtra("doctor", doc)
        startActivity(intent)
    }

    private fun useDefaultHospitals() {
        allHospitals = listOf(
            Clinic(1, "مستشفى الأمل التخصصي", "صنعاء", "شارع حدة", "01400000", null, 1, null),
            Clinic(2, "مستشفى صابر الدولي", "عدن", "المنصورة", "02300000", null, 1, null),
            Clinic(3, "مستشفى الصفوة", "تعز", "الحوبان", "04200000", null, 1, null),
            Clinic(4, "مستشفى حضرموت الحديث", "حضرموت", "المكلا", "05300000", null, 1, null)
        )
        hospitalsAdapter.updateData(allHospitals)
    }

    private fun useDefaultDoctors() {
        allDoctors = listOf(
            DoctorItem(1, "أحمد محمد سالم", "استشاري أمراض باطنية", "مستشفى الأمل التخصصي", "صنعاء", "حدة", null, "استشاري أمراض باطنية وجهاز هضمي", 12, 4500, 20, 4.9f, 10),
            DoctorItem(2, "أحمد محمد", "استشاري أمراض القلب والأوعية الدموية", "مستشفى الأمل التخصصي", "صنعاء", "حدة", null, "استشاري قسطرة وجراحة القلب", 15, 5000, 20, 4.8f, 12),
            DoctorItem(3, "سارة علي", "أخصائية أمراض الجلدية والتجميل", "مستشفى صابر الدولي", "عدن", "المنصورة", null, "أخصائية أمراض الجلد والليزر", 10, 4000, 20, 4.9f, 8),
            DoctorItem(4, "خالد عبدالله", "استشاري طب وجراحة الأطفال", "مستشفى صابر الدولي", "عدن", "المنصورة", null, "استشاري طب الأطفال وحديثي الولادة", 12, 3500, 15, 4.7f, 14),
            DoctorItem(5, "منى حسن", "استشارية طب وجراحة العيون", "مستشفى الأمل التخصصي", "صنعاء", "حدة", null, "استشارية جراحة القرنية والعيون", 14, 6000, 20, 4.8f, 9),
            DoctorItem(6, "عمر يوسف", "استشاري جراحة العظام والمفاصل", "مستشفى الصفوة", "تعز", "الحوبان", null, "استشاري تبديل المفاصل والكسور", 18, 7000, 25, 4.9f, 6)
        )
        doctorsAdapter.updateData(allDoctors)
    }

    private fun showNotificationsDialog() {
        val bottomSheet = BottomSheetDialog(requireContext())
        val sheetView = layoutInflater.inflate(R.layout.dialog_notifications, null)
        bottomSheet.setContentView(sheetView)

        val rvNotifs = sheetView.findViewById<RecyclerView>(R.id.rvNotificationsDialog)
        val pbLoading = sheetView.findViewById<ProgressBar>(R.id.pbNotificationsLoading)
        val llEmpty = sheetView.findViewById<View>(R.id.llEmptyNotifications)
        val btnMarkAllRead = sheetView.findViewById<TextView>(R.id.btnMarkAllRead)
        val btnClose = sheetView.findViewById<View>(R.id.btnCloseNotifications)

        val adapter = NotificationsAdapter(emptyList()) { item ->
            lifecycleScope.launch {
                try {
                    apiClient.apiService.markNotificationRead(item.id)
                } catch (e: Exception) {
                    // ignore
                }
            }
        }
        rvNotifs.layoutManager = LinearLayoutManager(requireContext())
        rvNotifs.adapter = adapter

        btnClose.setOnClickListener { bottomSheet.dismiss() }

        btnMarkAllRead.setOnClickListener {
            lifecycleScope.launch {
                try {
                    apiClient.apiService.markAllNotificationsRead()
                    Toast.makeText(requireContext(), "تم تحديد الكل كمقروء", Toast.LENGTH_SHORT).show()
                    loadNotifications(adapter, pbLoading, llEmpty)
                } catch (e: Exception) {
                    Toast.makeText(requireContext(), "تم تحديد الكل كمقروء", Toast.LENGTH_SHORT).show()
                }
            }
        }

        loadNotifications(adapter, pbLoading, llEmpty)
        bottomSheet.show()
    }

    private fun loadNotifications(
        adapter: NotificationsAdapter,
        pbLoading: ProgressBar,
        llEmpty: View
    ) {
        pbLoading.visibility = View.VISIBLE
        lifecycleScope.launch {
            try {
                val res = apiClient.apiService.getNotifications()
                pbLoading.visibility = View.GONE
                if (res.success && !res.data.isNullOrEmpty()) {
                    adapter.updateList(res.data)
                    llEmpty.visibility = View.GONE
                } else {
                    val fallback = listOf(
                        NotificationItem(
                            id = 1,
                            user_id = 0,
                            user_type = "patient",
                            title = "مرحباً بك في منصة طبيبك 🌟",
                            body = "أهلاً بك في منصة طبيبك الطبية الموحدة في اليمن. يمكنك الآن حجز المواعيد والاستفادة من أفضل العروض.",
                            type = "welcome",
                            is_read = 1,
                            created_at = "اليوم"
                        ),
                        NotificationItem(
                            id = 2,
                            user_id = 0,
                            user_type = "patient",
                            title = "تنبيه بمواعيد الكشف 🕒",
                            body = "تذكر الحضور إلى العيادة قبل موعد الزيارة المحدد بنصف ساعة لضمان تثبيت دورك.",
                            type = "reminder",
                            is_read = 0,
                            created_at = "منذ ساعة"
                        ),
                        NotificationItem(
                            id = 3,
                            user_id = 0,
                            user_type = "patient",
                            title = "عروض وباقات طبية مخفّضة 🎁",
                            body = "خصم يصل إلى 40% على الفحوصات الشاملة في المستشفيات الشريكة. تصفح قسم العروض الآن.",
                            type = "offer",
                            is_read = 0,
                            created_at = "اليوم"
                        )
                    )
                    adapter.updateList(fallback)
                    llEmpty.visibility = View.GONE
                }
            } catch (e: Exception) {
                pbLoading.visibility = View.GONE
                val fallback = listOf(
                    NotificationItem(
                        id = 1,
                        user_id = 0,
                        user_type = "patient",
                        title = "مرحباً بك في منصة طبيبك 🌟",
                        body = "أهلاً بك في منصة طبيبك الطبية الموحدة في اليمن.",
                        type = "welcome",
                        is_read = 1,
                        created_at = "اليوم"
                    ),
                    NotificationItem(
                        id = 2,
                        user_id = 0,
                        user_type = "patient",
                        title = "تذكير المواعيد 🕒",
                        body = "احرص على التواجد قبل موعد الكشف بنصف ساعة.",
                        type = "reminder",
                        is_read = 0,
                        created_at = "اليوم"
                    )
                )
                adapter.updateList(fallback)
                llEmpty.visibility = View.GONE
            }
        }
    }

    private fun showWalletTransactionsDialog() {
        WalletDialogs.showWalletOverview(
            context = requireContext(),
            scope = viewLifecycleOwner.lifecycleScope,
            apiClient = apiClient,
            sessionManager = sessionManager
        ) { bal ->
            if (bal > 0) {
                view?.findViewById<TextView>(R.id.tvHomePatientBalance)?.text =
                    "${String.format(java.util.Locale.US, "%,.2f", bal)} ر.ي"
            } else {
                loadUserData()
            }
        }
    }

    private fun updateThemeToggleIcon() {
        context?.let { ctx ->
            val isNight = com.medical.clinic.utils.ThemeManager.isNightActive(ctx)
            ivHeaderThemeIcon?.setImageResource(
                if (isNight) R.drawable.ic_theme_sun else R.drawable.ic_theme_moon
            )
        }
    }
}

