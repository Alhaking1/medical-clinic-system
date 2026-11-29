
package com.medical.clinic.staff.ui.doctor

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.medical.clinic.staff.data.local.SessionManager
import com.medical.clinic.staff.data.models.DoctorQueueItem
import com.medical.clinic.staff.data.repository.DoctorRepository
import com.medical.clinic.staff.data.utils.Constants
import com.medical.clinic.staff.data.utils.Resource
import com.medical.clinic.staff.databinding.FragmentDoctorQueueBinding
import com.medical.clinic.staff.ui.utils.ProfileGuard
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class DoctorQueueFragment : Fragment() {

    private var _binding: FragmentDoctorQueueBinding? = null
    private val binding get() = _binding!!

    @Inject
    lateinit var doctorRepository: DoctorRepository

    @Inject
    lateinit var sessionManager: SessionManager

    private lateinit var queueAdapter: QueueAdapter

    private var allQueueItems = listOf<DoctorQueueItem>()
    private var selectedFilter = "all"

    private var queueJob: Job? = null

    companion object {
        private const val QUEUE_REFRESH_INTERVAL = 8000L
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentDoctorQueueBinding.inflate(
            inflater,
            container,
            false
        )
        return binding.root
    }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?
    ) {
        super.onViewCreated(view, savedInstanceState)

        setupRecyclerView()
        setupListeners()
    }

    override fun onResume() {
        super.onResume()
        startPeriodicQueueUpdates()
    }

    override fun onPause() {
        queueJob?.cancel()
        queueJob = null

        _binding?.swipeRefreshQueue?.isRefreshing = false

        super.onPause()
    }

    /**
     * تشغيل التحديث الدوري لقائمة الانتظار.
     * يمنع إنشاء أكثر من مهمة تحديث في الوقت نفسه.
     */
    private fun startPeriodicQueueUpdates(
        forceRefresh: Boolean = false
    ) {
        if (!forceRefresh && queueJob?.isActive == true) {
            return
        }

        queueJob?.cancel()

        queueJob = viewLifecycleOwner.lifecycleScope.launch {

            // تحميل البيانات مباشرة عند بدء الشاشة
            loadQueue(silent = false)

            // لا نحتاج تحديثاً دورياً في وضع التجربة
            // أو قبل استكمال الملف الشخصي.
            if (
                sessionManager.isGuestMode() ||
                sessionManager.mustCompleteProfile() ||
                sessionManager.getUser() == null
            ) {
                return@launch
            }

            // تحديث دوري دون تداخل طلبات الشبكة
            while (isActive) {
                delay(QUEUE_REFRESH_INTERVAL)
                loadQueue(silent = true)
            }
        }
    }

    private fun setupRecyclerView() {

        queueAdapter = QueueAdapter(

            onStart = { item ->
                ProfileGuard.checkOrPrompt(
                    requireContext(),
                    sessionManager
                ) {
                    updatePatientStatus(
                        item.id,
                        Constants.QUEUE_IN_PROGRESS
                    )
                }
            },

            onFinish = { item ->
                ProfileGuard.checkOrPrompt(
                    requireContext(),
                    sessionManager
                ) {
                    updatePatientStatus(
                        item.id,
                        Constants.QUEUE_DONE
                    )
                }
            },

            onCancel = { item ->
                ProfileGuard.checkOrPrompt(
                    requireContext(),
                    sessionManager
                ) {
                    updatePatientStatus(
                        item.id,
                        Constants.QUEUE_CANCELLED
                    )
                }
            },

            onWritePrescription = { item ->
                ProfileGuard.checkOrPrompt(
                    requireContext(),
                    sessionManager
                ) {
                    val apptId = item.appointmentId ?: item.id

                    val intent = android.content.Intent(
                        requireContext(),
                        DoctorPrescriptionActivity::class.java
                    ).apply {

                        putExtra(
                            DoctorPrescriptionActivity.EXTRA_APPOINTMENT_ID,
                            apptId
                        )

                        putExtra(
                            DoctorPrescriptionActivity.EXTRA_PATIENT_NAME,
                            item.patientName
                        )

                        putExtra(
                            DoctorPrescriptionActivity.EXTRA_BOOKING_CODE,
                            item.bookingCode ?: ""
                        )
                    }

                    startActivity(intent)
                }
            }
        )

        binding.rvQueue.layoutManager =
            LinearLayoutManager(requireContext())

        binding.rvQueue.adapter = queueAdapter
    }

    private fun setupListeners() {

        // السحب للتحديث
        binding.swipeRefreshQueue.setOnRefreshListener {
            startPeriodicQueueUpdates(forceRefresh = true)
        }

        // زر تحديث القائمة الفارغة
        binding.btnRefreshEmptyQueue.setOnClickListener {
            startPeriodicQueueUpdates(forceRefresh = true)
        }

        // فلاتر حالات المرضى
        binding.chipGroupStatus.setOnCheckedStateChangeListener {
                _, checkedIds ->

            when (checkedIds.firstOrNull()) {

                binding.chipWaiting.id -> {
                    selectedFilter = Constants.QUEUE_WAITING
                }

                binding.chipInProgress.id -> {
                    selectedFilter = Constants.QUEUE_IN_PROGRESS
                }

                binding.chipDone.id -> {
                    selectedFilter = Constants.QUEUE_DONE
                }

                else -> {
                    selectedFilter = "all"
                }
            }

            applyFilter()
        }
    }

    /**
     * جلب قائمة الانتظار.
     * Suspend function حتى ينتظر التحديث الدوري انتهاء طلب API.
     */
    private suspend fun loadQueue(
        silent: Boolean = false
    ) {

        if (
            sessionManager.isGuestMode() ||
            sessionManager.mustCompleteProfile()
        ) {

            _binding?.swipeRefreshQueue?.isRefreshing = false

            allQueueItems = emptyList()
            applyFilter()

            return
        }

        val user = sessionManager.getUser()

        if (user == null) {

            allQueueItems = emptyList()
            applyFilter()

            _binding?.swipeRefreshQueue?.isRefreshing = false

            return
        }

        if (!silent) {
            _binding?.swipeRefreshQueue?.isRefreshing = true
        }

        try {

            val res = doctorRepository.getQueue(user.id)

            // التأكد من أن الشاشة ما زالت موجودة
            if (_binding == null) return

            if (res is Resource.Success && res.data != null) {

                allQueueItems = res.data
                applyFilter()

            } else if (!silent) {

                context?.let { ctx ->

                    Toast.makeText(
                        ctx,
                        res.message ?: "فشل جلب قائمة الانتظار",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }

        } catch (e: CancellationException) {

            // الحفاظ على سلوك إلغاء Coroutine
            throw e

        } catch (e: Exception) {

            if (!silent) {

                context?.let { ctx ->

                    Toast.makeText(
                        ctx,
                        "تعذر تحديث قائمة الانتظار",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }

        } finally {

            // لا نوقف مؤشر التحديث الخاص بطلب أحدث
            if (
                !silent &&
                currentCoroutineContext().isActive
            ) {
                _binding?.swipeRefreshQueue?.isRefreshing = false
            }
        }
    }

    /**
     * تطبيق الفلتر المختار على قائمة المرضى.
     */
    private fun applyFilter() {

        val b = _binding ?: return

        val filtered = if (selectedFilter == "all") {

            allQueueItems

        } else {

            allQueueItems.filter {
                it.status == selectedFilter
            }
        }

        queueAdapter.submitList(filtered)

        b.layoutEmptyQueue.visibility =
            if (filtered.isEmpty()) {
                View.VISIBLE
            } else {
                View.GONE
            }
    }

    /**
     * تحديث حالة المريض.
     */
    private fun updatePatientStatus(
        queueId: Int,
        newStatus: String
    ) {

        viewLifecycleOwner.lifecycleScope.launch {

            val res = doctorRepository.updateQueueStatus(
                queueId,
                newStatus
            )

            if (_binding == null) return@launch

            if (res is Resource.Success) {

                context?.let { ctx ->

                    Toast.makeText(
                        ctx,
                        "تم تحديث حالة المريض بنجاح",
                        Toast.LENGTH_SHORT
                    ).show()
                }

                // إعادة تشغيل دورة التحديث لجلب الحالة الجديدة فوراً
                startPeriodicQueueUpdates(forceRefresh = true)

            } else {

                context?.let { ctx ->

                    Toast.makeText(
                        ctx,
                        res.message ?: "فشل تحديث حالة المريض",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    override fun onDestroyView() {

        queueJob?.cancel()
        queueJob = null

        _binding = null

        super.onDestroyView()
    }
}
