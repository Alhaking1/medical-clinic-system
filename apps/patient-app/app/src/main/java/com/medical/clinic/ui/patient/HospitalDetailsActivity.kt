package com.medical.clinic.ui.patient

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.medical.clinic.R
import com.medical.clinic.data.api.ApiClient
import com.medical.clinic.data.models.Clinic
import com.medical.clinic.data.models.DoctorItem
import com.medical.clinic.utils.Constants
import com.medical.clinic.utils.ThemeManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class HospitalDetailsActivity : AppCompatActivity() {

    @Inject
    lateinit var apiClient: ApiClient

    private lateinit var rvDoctors: RecyclerView
    private lateinit var doctorsAdapter: DoctorsAdapter
    private var tvDoctorsCount: TextView? = null

    private var hospital: Clinic? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_hospital_details)

        // مزامنة شريط الحالة مع الترويسة الزمردية المريحة
        window.statusBarColor = ContextCompat.getColor(this, R.color.header_emerald_lighter_top)
        window.navigationBarColor = ContextCompat.getColor(this, R.color.surface_emerald_soft)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = !ThemeManager.isNightActive(this@HospitalDetailsActivity)
        }

        hospital = intent.getSerializableExtra("hospital") as? Clinic

        findViewById<View>(R.id.btnBackHospital)?.setOnClickListener { finish() }

        val tvHeaderCity = findViewById<TextView>(R.id.tvHospitalHeaderCity)
        val tvTitle = findViewById<TextView>(R.id.tvHospitalTitle)
        val tvLocation = findViewById<TextView>(R.id.tvHospitalLocation)
        val tvStatus = findViewById<TextView>(R.id.tvHospitalDetailStatus)
        val tvHours = findViewById<TextView>(R.id.tvHospitalDetailHours)
        val ivIcon = findViewById<View>(R.id.ivHospitalDetailIcon)
        val ivImage = findViewById<ImageView>(R.id.ivHospitalDetailImage)
        val btnCall = findViewById<Button>(R.id.btnCallHospital)
        val btnMap = findViewById<Button>(R.id.btnMapHospital)
        tvDoctorsCount = findViewById(R.id.tvHospitalDoctorsCount)
        rvDoctors = findViewById(R.id.rvHospitalDoctors)

        tvHeaderCity.text = hospital?.governorate?.takeIf { it.isNotBlank() } ?: "اليمن"
        tvTitle.text = hospital?.name ?: "المستشفى"
        val locText = listOfNotNull(hospital?.governorate, hospital?.address)
            .filter { it.isNotBlank() }
            .joinToString(" - ")
        tvLocation.text = locText.ifEmpty { "اليمن" }

        val clinicImg = hospital?.image
        if (!clinicImg.isNullOrBlank() && ivImage != null) {
            val fullUrl = if (clinicImg.startsWith("http")) clinicImg
            else "${Constants.BASE_URL_LOCAL.removeSuffix("api/v1/")}${clinicImg.removePrefix("/")}"
            Glide.with(this).load(fullUrl).centerCrop().into(ivImage)
            ivImage.visibility = View.VISIBLE
            ivIcon?.visibility = View.GONE
        } else {
            ivImage?.visibility = View.GONE
            ivIcon?.visibility = View.VISIBLE
        }

        val isOpen = hospital?.isOpen ?: true
        tvStatus.text = if (isOpen) "مفتوح" else "مغلق"
        tvStatus.setBackgroundResource(
            if (isOpen) R.drawable.bg_status_hospital_open else R.drawable.bg_status_hospital_closed
        )
        tvStatus.setTextColor(Color.WHITE)

        val hoursDisplay = hospital?.workingHoursDisplay
        if (!hoursDisplay.isNullOrBlank()) {
            tvHours.text = hoursDisplay
            tvHours.visibility = View.VISIBLE
        } else {
            tvHours.visibility = View.GONE
        }

        btnCall.text = if (!hospital?.phone.isNullOrBlank()) "اتصال مباشر" else "خدمة العملاء"

        btnCall.setOnClickListener {
            val phone = hospital?.phone
            if (!phone.isNullOrBlank()) {
                val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone"))
                try {
                    startActivity(dialIntent)
                    return@setOnClickListener
                } catch (_: Exception) {}
            }
            val hospName = hospital?.name ?: "المستشفى"
            val waUri = Uri.parse("https://wa.me/967781238648?text=" + Uri.encode("مرحباً خدمة عملاء طبيبك، أحتاج استفسار بخصوص الحجز في $hospName"))
            try {
                startActivity(Intent(Intent.ACTION_VIEW, waUri))
            } catch (e: Exception) {
                android.widget.Toast.makeText(this, "خدمة العملاء: 781238648", android.widget.Toast.LENGTH_LONG).show()
            }
        }

        btnMap.setOnClickListener {
            val mapsUrl = hospital?.googleMapsUrl
            if (!mapsUrl.isNullOrBlank()) {
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(mapsUrl)))
                    return@setOnClickListener
                } catch (_: Exception) {}
            }
            val query = listOfNotNull(hospital?.name, hospital?.governorate, hospital?.address).joinToString(" ")
            val mapsUri = Uri.parse("geo:0,0?q=" + Uri.encode(query))
            try {
                val mapIntent = Intent(Intent.ACTION_VIEW, mapsUri)
                startActivity(mapIntent)
            } catch (e: Exception) {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/search/?api=1&query=" + Uri.encode(query))))
            }
        }

        setupRecyclerView()
        loadHospitalDoctors()
    }

    private fun setupRecyclerView() {
        doctorsAdapter = DoctorsAdapter(emptyList(),
            onDoctorClick = { doc -> openDoctorBooking(doc) },
            onBookClick = { doc -> openDoctorBooking(doc) }
        )
        rvDoctors.layoutManager = LinearLayoutManager(this)
        rvDoctors.adapter = doctorsAdapter
    }

    private fun loadHospitalDoctors() {
        lifecycleScope.launch {
            try {
                val res = apiClient.apiService.getDoctors(clinic = hospital?.name)
                if (res.success && res.data != null) {
                    val activeDocs = res.data.filter { (it.isActive ?: 1) == 1 && (it.status ?: "approved") == "approved" }
                    bindDoctorsList(activeDocs)
                } else {
                    fallbackDoctors()
                }
            } catch (e: Exception) {
                fallbackDoctors()
            }
        }
    }

    private fun fallbackDoctors() {
        val hName = hospital?.name ?: "مستشفى الأمل"
        val sample = listOf(
            DoctorItem(1, "أحمد خالد", "استشاري طب وجراحة العيون", hName, "صنعاء", "حدة", null, "استشاري طب وجراحة العيون", 12, 5000, 20, 4.9f, 8),
            DoctorItem(4, "محمد اليريمي", "أخصائي جراحة المسالك البولية", hName, "صنعاء", "حدة", null, "أخصائي جراحة المسالك البولية", 10, 4500, 20, 4.8f, 6)
        )
        bindDoctorsList(sample)
    }

    private fun bindDoctorsList(docs: List<DoctorItem>) {
        doctorsAdapter.updateData(docs)
        tvDoctorsCount?.apply {
            text = when (docs.size) {
                0 -> "لا يوجد أطباء"
                1 -> "طبيب واحد"
                2 -> "طبيبان"
                in 3..10 -> "${docs.size} أطباء"
                else -> "${docs.size} طبيب"
            }
            visibility = View.VISIBLE
        }
    }

    private fun openDoctorBooking(doc: DoctorItem) {
        val intent = Intent(this, DoctorDetailsActivity::class.java)
        intent.putExtra("doctor", doc)
        startActivity(intent)
    }
}
