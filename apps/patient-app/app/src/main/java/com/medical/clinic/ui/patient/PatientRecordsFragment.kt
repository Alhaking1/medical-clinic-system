package com.medical.clinic.ui.patient

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.medical.clinic.R
import com.medical.clinic.data.api.ApiClient
import com.medical.clinic.data.local.OfflineCacheManager
import com.medical.clinic.data.local.SessionManager
import com.medical.clinic.data.models.MedicalRecord
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class PatientRecordsFragment : Fragment() {

    @Inject
    lateinit var apiClient: ApiClient

    @Inject
    lateinit var sessionManager: SessionManager

    private lateinit var rvRecords: RecyclerView
    private lateinit var recordsAdapter: RecordsAdapter
    private var layoutEmptyRecords: View? = null
    private var swipeRefresh: androidx.swiperefreshlayout.widget.SwipeRefreshLayout? = null

    private var allRecords: List<MedicalRecord> = emptyList()
    private var currentMode: String = "all"

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_patient_records, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        rvRecords = view.findViewById(R.id.rvPatientRecords)
        layoutEmptyRecords = view.findViewById(R.id.layoutEmptyRecords)
        swipeRefresh = view.findViewById(R.id.swipeRefreshRecords)
        swipeRefresh?.setColorSchemeResources(R.color.brand_primary)
        swipeRefresh?.setOnRefreshListener { loadRecords() }

        view.findViewById<View>(R.id.btnHeaderAddRecord)?.setOnClickListener {
            Toast.makeText(
                requireContext(),
                "تُصدر تقاريرك الطبية والروشتات تلقائياً من عيادتك بعد الزيارة",
                Toast.LENGTH_LONG
            ).show()
        }

        view.findViewById<View>(R.id.btnEmptyAddRecord)?.setOnClickListener {
            swipeRefresh?.isRefreshing = true
            loadRecords()
        }

        recordsAdapter = RecordsAdapter()
        rvRecords.layoutManager = LinearLayoutManager(requireContext())
        rvRecords.adapter = recordsAdapter

        val tabs = listOf(
            view.findViewById<TextView>(R.id.tabRecordsAll) to "all",
            view.findViewById<TextView>(R.id.tabRecordsRx) to "rx",
            view.findViewById<TextView>(R.id.tabRecordsLabs) to "labs"
        )
        LuxuryDialogs.bindSegmentedTabs(requireContext(), tabs, currentMode) { mode ->
            currentMode = mode
            applyRecordsFilter()
        }

        loadRecords()
    }

    private fun applyRecordsFilter() {
        val filtered = when (currentMode) {
            "rx" -> allRecords.filter { !it.prescription.isNullOrBlank() }
            "labs" -> allRecords.filter { !it.labTests.isNullOrBlank() }
            else -> allRecords
        }
        recordsAdapter.updateList(filtered)
        layoutEmptyRecords?.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun loadRecords() {
        val ctx = context ?: return

        // تحميل السجلات المحفوظة محلياً فوراً وتجنب بقاء الشاشة فارغة بدون توضيح
        sessionManager.getString("cached_patient_records")?.let { cachedJson ->
            try {
                val listType = object : com.google.gson.reflect.TypeToken<List<MedicalRecord>>() {}.type
                val cached = com.google.gson.Gson().fromJson<List<MedicalRecord>>(cachedJson, listType)
                if (!cached.isNullOrEmpty() && allRecords.isEmpty()) {
                    allRecords = cached
                }
            } catch (_: Exception) {}
        }
        applyRecordsFilter()

        if (!OfflineCacheManager.isNetworkAvailable(ctx)) {
            swipeRefresh?.isRefreshing = false
            return
        }

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val response = apiClient.apiService.getMyMedicalRecords()
                if (response.success && response.data != null) {
                    allRecords = response.data
                    sessionManager.saveString("cached_patient_records", com.google.gson.Gson().toJson(allRecords))
                } else if (allRecords.isEmpty()) {
                    allRecords = emptyList()
                }
            } catch (_: Exception) {
                if (allRecords.isEmpty()) {
                    allRecords = emptyList()
                }
            } finally {
                applyRecordsFilter()
                swipeRefresh?.isRefreshing = false
            }
        }
    }
}
