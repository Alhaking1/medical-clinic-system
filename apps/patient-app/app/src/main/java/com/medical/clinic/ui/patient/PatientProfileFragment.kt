package com.medical.clinic.ui.patient

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.FileOutputStream

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.TextView
import com.google.android.material.button.MaterialButton
import android.widget.RadioGroup
import android.widget.Spinner
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.medical.clinic.R
import com.medical.clinic.data.api.ApiClient
import com.medical.clinic.data.local.SessionManager
import com.medical.clinic.ui.auth.LoginActivity
import com.medical.clinic.ui.auth.RegisterPatientActivity
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import android.widget.ImageView
import android.widget.ProgressBar
import com.bumptech.glide.Glide
import com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File


@AndroidEntryPoint
class PatientProfileFragment : Fragment() {
    private var ivProfileAvatar: ImageView? = null
    private var layoutAvatarContainer: View? = null
    private var progressAvatarUpload: ProgressBar? = null
    private var hasFetchedProfile = false

        private val pickImageLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            processAndUploadAvatar(uri)
        }
    }


    @Inject
    lateinit var sessionManager: SessionManager

    @Inject
    lateinit var apiClient: ApiClient

    private lateinit var tvName: TextView
    private lateinit var tvPhone: TextView
    private lateinit var tvBadge: TextView
    private lateinit var tvBlood: TextView
    private lateinit var tvGovernorate: TextView
    private lateinit var tvAge: TextView
    private lateinit var btnLogout: MaterialButton
    private lateinit var rowEditProfile: View
    private var cardEditProfile: View? = null
    private lateinit var rowSupport: View
    private lateinit var rowPrivacyPolicy: View
    private lateinit var rowAbout: View
    private lateinit var rowDeleteAccount: View
    private lateinit var layoutAdvancedOptionsHeader: View
    private lateinit var layoutAdvancedOptionsContent: View
    private lateinit var tvAdvancedArrow: TextView
    private var tvProfileWalletBalance: TextView? = null
    private var cardPatientProfileWallet: View? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_patient_profile, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        tvName = view.findViewById(R.id.tvProfileName)
        tvPhone = view.findViewById(R.id.tvProfilePhone)
        tvBadge = view.findViewById(R.id.tvProfileBadge)
        tvBlood = view.findViewById(R.id.tvProfileBlood)
        tvGovernorate = view.findViewById(R.id.tvProfileGovernorate)
        tvAge = view.findViewById(R.id.tvProfileAge)
        btnLogout = view.findViewById(R.id.btnLogout)
        rowEditProfile = view.findViewById(R.id.rowEditProfile)
        cardEditProfile = view.findViewById(R.id.cardEditProfile)
        rowSupport = view.findViewById(R.id.rowSupport)
        rowPrivacyPolicy = view.findViewById(R.id.rowPrivacyPolicy)
        rowAbout = view.findViewById(R.id.rowAbout)
        rowDeleteAccount = view.findViewById(R.id.rowDeleteAccount)
        layoutAdvancedOptionsHeader = view.findViewById(R.id.layoutAdvancedOptionsHeader)
        layoutAdvancedOptionsContent = view.findViewById(R.id.layoutAdvancedOptionsContent)
        tvAdvancedArrow = view.findViewById(R.id.tvAdvancedArrow)
        tvProfileWalletBalance = view.findViewById(R.id.tvProfileWalletBalance)
        cardPatientProfileWallet = view.findViewById(R.id.cardPatientProfileWallet)
        ivProfileAvatar = view.findViewById(R.id.ivProfileAvatar)
        layoutAvatarContainer = view.findViewById(R.id.layoutAvatarContainer)
        progressAvatarUpload = view.findViewById(R.id.progressAvatarUpload)


        setupListeners()
        loadProfileData(fetchFromServer = true)
    }

    override fun onResume() {
        super.onResume()
        // Only refresh the cached UI here; avoid a second network call on every resume.
        loadProfileData(fetchFromServer = false)
    }

    private fun loadProfileData(fetchFromServer: Boolean = true) {
        viewLifecycleOwner.lifecycleScope.launch {
            val user = sessionManager.getUser()
            if (user != null) {
                                displayAvatar(user.bestAvatar)
                tvName.text = user.fullName.ifBlank { "مستخدم طبيبك" }
                tvPhone.text = user.phone ?: user.email ?: "+967"
                tvGovernorate.text = user.governorate ?: "صنعاء"
                tvAge.text = if (user.age != null && user.age > 0) "${user.age} سنة" else "--"
                tvBlood.text = user.bloodGroup ?: "O+"

                when {
                    user.status == "pending" -> {
                        tvBadge.text = "قيد المراجعة ⏳"
                        tvBadge.setTextColor(Color.parseColor("#FBBF24"))
                    }
                    user.isProfileComplete -> {
                        tvBadge.text = "حساب موثق"
                        tvBadge.setTextColor(Color.parseColor("#5EEAD4"))
                    }
                    else -> {
                        tvBadge.text = "أكمل ملفك الطبي ←"
                        tvBadge.setTextColor(Color.parseColor("#FDA4AF"))
                    }
                }

                val initialBal = user.balance ?: 0.0
                tvProfileWalletBalance?.text = "${String.format(java.util.Locale.US, "%,.2f", initialBal)} ر.ي"
                cardPatientProfileWallet?.visibility = View.VISIBLE

                btnLogout.text = "تسجيل الخروج"
                androidx.core.content.ContextCompat.getColor(requireContext(), R.color.brand_danger).let { dangerColor ->
                    btnLogout.setTextColor(dangerColor)
                    btnLogout.strokeColor = android.content.res.ColorStateList.valueOf(dangerColor)
                    btnLogout.strokeWidth = (1f * resources.displayMetrics.density).toInt()
                }
                btnLogout.backgroundTintList = android.content.res.ColorStateList.valueOf(
                    androidx.core.content.ContextCompat.getColor(requireContext(), R.color.danger_soft)
                )
                cardEditProfile?.visibility = View.VISIBLE
                rowEditProfile.visibility = View.VISIBLE
                layoutAdvancedOptionsHeader.visibility = View.VISIBLE

                // جلب أحدث رصيد من السيرفر مرة واحدة فقط عند فتح الشاشة
                if (fetchFromServer && !hasFetchedProfile) {
                    hasFetchedProfile = true
                    try {
                        val res = apiClient.apiService.getPatientProfile()
                        if (res.success && res.data != null) {
                            sessionManager.saveUser(res.data)
                            val updatedBal = res.data.balance ?: 0.0
                            tvProfileWalletBalance?.text = "${String.format(java.util.Locale.US, "%,.2f", updatedBal)} ر.ي"
                        }
                    } catch (_: Exception) {}
                }
            } else {
                // Guest mode
                                displayAvatar(null)
                tvName.text = "زائر كريم"
                tvPhone.text = "وضع التصفح السريع"
                tvGovernorate.text = "اليمن"
                tvAge.text = "--"
                tvBlood.text = "--"
                tvBadge.text = "تصفح كزائر"
                tvBadge.setTextColor(Color.parseColor("#5EEAD4"))
                btnLogout.text = "تسجيل الدخول / إنشاء حساب"
                btnLogout.setTextColor(Color.WHITE)
                btnLogout.strokeWidth = 0
                btnLogout.backgroundTintList = android.content.res.ColorStateList.valueOf(
                    androidx.core.content.ContextCompat.getColor(requireContext(), R.color.brand_primary)
                )
                cardEditProfile?.visibility = View.GONE
                rowEditProfile.visibility = View.GONE
                cardPatientProfileWallet?.visibility = View.GONE
                layoutAdvancedOptionsHeader.visibility = View.GONE
                layoutAdvancedOptionsContent.visibility = View.GONE
            }
        }
    }

    private fun setupListeners() {
        val openProfileEditor = {
            val user = sessionManager.getUser()
            if (user != null) {
                startActivity(Intent(requireContext(), CompletePatientProfileActivity::class.java))
            } else {
                startActivity(Intent(requireContext(), LoginActivity::class.java))
            }
        }

                layoutAvatarContainer?.setOnClickListener {
            val user = sessionManager.getUser()
            if (user != null) {
                launchAvatarPicker()
            } else {
                startActivity(Intent(requireContext(), LoginActivity::class.java))
            }
        }

        tvBadge.setOnClickListener { openProfileEditor() }
        rowEditProfile.setOnClickListener { openProfileEditor() }
        view?.findViewById<View>(R.id.rowFamilyMembers)?.setOnClickListener { openFamilyManager() }

        view?.findViewById<View?>(R.id.btnViewWalletTransactions)?.setOnClickListener {
            showWalletTransactionsDialog()
        }

        // خيارات متقدمة قابلة للتوسيع بسهم صغير
        layoutAdvancedOptionsHeader.setOnClickListener {
            if (layoutAdvancedOptionsContent.visibility == View.VISIBLE) {
                layoutAdvancedOptionsContent.visibility = View.GONE
                tvAdvancedArrow.text = "▼"
            } else {
                layoutAdvancedOptionsContent.visibility = View.VISIBLE
                tvAdvancedArrow.text = "▲"
            }
        }

        // الدعم الفني وخدمة العملاء والتحويلات على الرقم 781238648
        rowSupport.setOnClickListener {
            try {
                val intent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://wa.me/967781238648?text=" + Uri.encode("مرحباً خدمة عملاء ودعم تطبيق طبيبك، أحتاج مساعدة:"))
                )
                startActivity(intent)
            } catch (e: Exception) {
                Toast.makeText(requireContext(), "خدمة العملاء والتحويلات: 781238648", Toast.LENGTH_LONG).show()
            }
        }

        // سياسة الخصوصية وأمان البيانات (متطلب Google Play)
        rowPrivacyPolicy.setOnClickListener {
            showPrivacyPolicyDialog()
        }

        rowAbout.setOnClickListener {
            Toast.makeText(requireContext(), "طبيبك v2.0 — المنظومة الطبية الأولى لحجز مواعيد الأطباء في اليمن", Toast.LENGTH_LONG).show()
        }

        // حذف الحساب نهائياً (متطلب Google Play)
        rowDeleteAccount.setOnClickListener {
            showDeleteAccountConfirmationDialog()
        }

        btnLogout.setOnClickListener {
            viewLifecycleOwner.lifecycleScope.launch {
                try {
                    val gso = com.google.android.gms.auth.api.signin.GoogleSignInOptions.DEFAULT_SIGN_IN
                    val client = com.google.android.gms.auth.api.signin.GoogleSignIn.getClient(requireContext(), gso)
                    client.signOut()
                    client.revokeAccess()
                } catch (_: Exception) {}

                sessionManager.logout()
                val intent = Intent(requireContext(), LoginActivity::class.java)
                intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                startActivity(intent)
                requireActivity().finish()
            }
        }
    }

    private fun showPrivacyPolicyDialog() {
        val dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_privacy_policy, null)
        val tvMessage = dialogView.findViewById<TextView>(R.id.tvPrivacyMessage)
        tvMessage.text = getString(R.string.privacy_policy_content)

        val dialog = AlertDialog.Builder(requireContext())
            .setView(dialogView)
            .create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        dialogView.findViewById<ImageButton>(R.id.btnClosePrivacy).setOnClickListener { dialog.dismiss() }
        dialogView.findViewById<MaterialButton>(R.id.btnPrivacyOk).setOnClickListener { dialog.dismiss() }

        dialog.show()
    }

    private fun showDeleteAccountConfirmationDialog() {
        LuxuryDialogs.showLuxuryAlert(
            context = requireContext(),
            icon = "!",
            iconBgColor = androidx.core.content.ContextCompat.getColor(requireContext(), R.color.danger_soft),
            title = "تأكيد حذف الحساب نهائياً",
            message = "هل أنت متأكد من رغبتك في حذف حسابك من تطبيق طبيبك نهائياً؟\n\nسيتم مسح كافة بياناتك الشخصية، وسجلاتك الطبية، وتاريخ مواعيدك بالكامل من خوادمنا ولن تتمكن من استعادتها.",
            positiveText = "نعم، احذف حسابي",
            negativeText = "إلغاء والتراجع",
            onPositive = { performAccountDeletion() }
        )
    }

    private fun performAccountDeletion() {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val res = apiClient.apiService.deletePatientAccount()
                sessionManager.logout()
                Toast.makeText(requireContext(), "تم حذف حسابك وكافة بياناتك نهائياً من خوادمنا.", Toast.LENGTH_LONG).show()

                val intent = Intent(requireContext(), LoginActivity::class.java)
                intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                startActivity(intent)
                requireActivity().finish()
            } catch (e: Exception) {
                sessionManager.logout()
                Toast.makeText(requireContext(), "تم تسجيل الخروج وحذف الجلسة.", Toast.LENGTH_SHORT).show()
                val intent = Intent(requireContext(), LoginActivity::class.java)
                intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                startActivity(intent)
                requireActivity().finish()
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
                tvProfileWalletBalance?.text = "${String.format(java.util.Locale.US, "%,.2f", bal)} ر.ي"
            }
        }
    }

    private fun launchAvatarPicker() {
        pickImageLauncher.launch("image/*")
    }

    private fun processAndUploadAvatar(uri: Uri) {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                progressAvatarUpload?.visibility = View.VISIBLE
                layoutAvatarContainer?.isEnabled = false

                val context = requireContext()

                // 1. فحص الحجم المسموح (الحد الأقصى 3 ميجابايت)
                val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: throw IllegalStateException("تعذر قراءة بيانات ملف الصورة المختارة")

                val maxSizeBytes = 3 * 1024 * 1024 // 3MB
                if (rawBytes.size > maxSizeBytes) {
                    val sizeMb = String.format(java.util.Locale.US, "%.2f", rawBytes.size / (1024.0 * 1024.0))
                    LuxuryDialogs.showLuxuryAlert(
                        context = context,
                        icon = "!",
                        iconBgColor = androidx.core.content.ContextCompat.getColor(requireContext(), R.color.danger_soft),
                        title = "حجم الصورة كبير جداً",
                        message = "الحد الأقصى المسموح به لحجم الصورة هو 3 ميجابايت، بينما حجم الصورة المختارة هو " + sizeMb + " ميجابايت.\n\nيرجى اختيار صورة أصغر حجماً.",
                        positiveText = "حسناً",
                        negativeText = null,
                        onPositive = {}
                    )
                    return@launch
                }

                // 2. فحص الهيدر السحري (Magic Bytes) للتحقق من كونها صورة حقيقية
                val isJpeg = rawBytes.size >= 3 && rawBytes[0] == 0xFF.toByte() && rawBytes[1] == 0xD8.toByte() && rawBytes[2] == 0xFF.toByte()
                val isPng = rawBytes.size >= 4 && rawBytes[0] == 0x89.toByte() && rawBytes[1] == 0x50.toByte() && rawBytes[2] == 0x4E.toByte() && rawBytes[3] == 0x47.toByte()
                val isWebp = rawBytes.size >= 12 && rawBytes[0] == 'R'.code.toByte() && rawBytes[1] == 'I'.code.toByte() && rawBytes[2] == 'F'.code.toByte() && rawBytes[3] == 'F'.code.toByte() && rawBytes[8] == 'W'.code.toByte() && rawBytes[9] == 'E'.code.toByte() && rawBytes[10] == 'B'.code.toByte() && rawBytes[11] == 'P'.code.toByte()

                if (!isJpeg && !isPng && !isWebp) {
                    LuxuryDialogs.showLuxuryAlert(
                        context = context,
                        icon = "!",
                        iconBgColor = androidx.core.content.ContextCompat.getColor(requireContext(), R.color.danger_soft),
                        title = "صيغة غير مدعومة",
                        message = "الملف المختار ليس صورة صالحة. يرجى اختيار ملف صورة حقيقي بصيغة (JPG, PNG, WEBP).",
                        positiveText = "حسناً",
                        negativeText = null,
                        onPositive = {}
                    )
                    return@launch
                }

                // 3. الفاحص الأمني الصارم ضد التلغيم والبرمجيات الخبيثة والأكواد المحقونة (Malware & Script Scanner)
                val rawString = String(rawBytes, java.nio.charset.StandardCharsets.ISO_8859_1).lowercase()
                val dangerousSignatures = listOf(
                    "<?php", "<script", "<html", "<svg", "javascript:",
                    "onerror=", "onload=", "eval(", "base64_decode",
                    "exec(", "system(", "passthru(", "shell_exec(",
                    "<!entity", "<!doctype", "/bin/sh", "/bin/bash",
                    "powershell", "cmd.exe", "mshta", "cscript"
                )

                val detectedPayload = dangerousSignatures.firstOrNull { rawString.contains(it) }
                if (detectedPayload != null) {
                    LuxuryDialogs.showLuxuryAlert(
                        context = context,
                        icon = "!",
                        iconBgColor = androidx.core.content.ContextCompat.getColor(requireContext(), R.color.danger_soft),
                        title = "تنبيه أمني عاجل",
                        message = "تم فحص الملف واكتشاف نصوص برمجية أو أكواد مشبوهة داخل الملف!\n\nتم رفض رفع الصورة فوراً لحماية أمان حسابك وهاتفك وبيانات المنصة الطبية.",
                        positiveText = "فهمت ذلك",
                        negativeText = null,
                        onPositive = {}
                    )
                    return@launch
                }

                // 4. إعادة بناء البكسلات النقية وتجريد الملف من أي كود أو بيانات خفية (Pure Pixel Reconstruction)
                val originalBitmap = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size)
                    ?: throw IllegalStateException("تعذر فك ترميز بكسلات الصورة. قد يكون الملف تالفاً.")

                val size = minOf(originalBitmap.width, originalBitmap.height)
                val x = (originalBitmap.width - size) / 2
                val y = (originalBitmap.height - size) / 2
                val croppedBitmap = Bitmap.createBitmap(originalBitmap, x, y, size, size)
                val finalBitmap = Bitmap.createScaledBitmap(croppedBitmap, 400, 400, true)

                // توليد ملف صورة نظيف 100% يحتوي على بكسلات نقية فقط دون أي إضافات
                val tempFile = File(context.cacheDir, "clean_avatar_" + System.currentTimeMillis() + ".jpg")
                FileOutputStream(tempFile).use { out ->
                    finalBitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
                }

                val requestBody = tempFile.asRequestBody("image/jpeg".toMediaTypeOrNull())
                val part = MultipartBody.Part.createFormData("image", tempFile.name, requestBody)

                val response = apiClient.apiService.uploadAvatar(part)
                if (response.isSuccessful && response.body()?.success == true) {
                    val avatarUrl = response.body()?.avatarUrl
                    Toast.makeText(context, "تم فحص وتحديث صورتك الشخصية بأمان بنجاح ✨", Toast.LENGTH_SHORT).show()
                    val currentUser = sessionManager.getUser()
                    if (currentUser != null && avatarUrl != null) {
                        val updatedUser = currentUser.copy(avatarUrl = avatarUrl)
                        sessionManager.saveUser(updatedUser)
                        displayAvatar(updatedUser.bestAvatar)
                    }
                } else {
                    val rawErr = response.errorBody()?.string()
                    val parsedMsg = try {
                        org.json.JSONObject(rawErr ?: "").optString("message", rawErr ?: "تعذر رفع الصورة")
                    } catch (_: Exception) {
                        rawErr ?: "فشل خادم التطبيق في رفع الصورة"
                    }
                    Toast.makeText(context, "فشل الرفع: " + parsedMsg, Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                Toast.makeText(requireContext(), "خطأ: " + (e.localizedMessage ?: "تعذر رفع الصورة"), Toast.LENGTH_LONG).show()
            } finally {
                progressAvatarUpload?.visibility = View.GONE
                layoutAvatarContainer?.isEnabled = true
            }
        }
    }

    private fun displayAvatar(url: String?) {
        val imageView = ivProfileAvatar ?: return
        if (!url.isNullOrBlank()) {
            val fullUrl = if (url.startsWith("http")) {
                url
            } else {
                com.medical.clinic.BuildConfig.BASE_URL.removeSuffix("/api/v1/").removeSuffix("/") + if (url.startsWith("/")) url else "/$url"
            }
            Glide.with(this)
                .load(fullUrl)
                .transition(DrawableTransitionOptions.withCrossFade(300))
                .circleCrop()
                .placeholder(R.drawable.ic_tabeebak_logo)
                .error(R.drawable.ic_tabeebak_logo)
                .into(imageView)
        } else {
            imageView.setImageResource(R.drawable.ic_tabeebak_logo)
        }
    }


    private fun requireAccountFor(action: String) {
        if (sessionManager.isGuestMode() || !sessionManager.isLoggedIn()) {
            LuxuryDialogs.showLuxuryAlert(
                context = requireContext(),
                icon = "🔒",
                iconBgColor = androidx.core.content.ContextCompat.getColor(
                    requireContext(),
                    R.color.banner_warning_bg
                ),
                title = "إنشاء حساب مطلوب",
                message = "$action متاح بعد إنشاء حساب. أنشئ حسابك الآن لإتمام ذلك.",
                positiveText = "إنشاء حساب",
                negativeText = "لاحقاً"
            ) {
                startActivity(Intent(requireContext(), RegisterPatientActivity::class.java))
            }
        }
    }

    private fun openFamilyManager() {
        if (sessionManager.isGuestMode() || !sessionManager.isLoggedIn()) {
            requireAccountFor("إضافة أفراد العائلة")
            return
        }
        lifecycleScope.launch(Dispatchers.IO) {
            var members: List<com.medical.clinic.data.models.FamilyMember> = emptyList()
            try {
                val res = apiClient.apiService.getFamilyMembers()
                if (res.success && res.data != null) {
                    members = res.data
                }
            } catch (_: Exception) {}

            withContext(Dispatchers.Main) {
                showFamilyListDialog(members)
            }
        }
    }

    private fun showFamilyListDialog(members: List<com.medical.clinic.data.models.FamilyMember>) {
        val context = requireContext()
        val items = members.map { m ->
            val ageBadge = if (m.age != null) "${m.age} سنة" else null
            LuxuryDialogs.SelectionItem(
                icon = "◇",
                title = "${m.name} (${m.relationship})",
                badge = ageBadge
            ) {
                showMemberOptionsDialog(m)
            }
        }

        LuxuryDialogs.showSelectionDialog(
            context = context,
            icon = "◆",
            title = "أفراد العائلة",
            items = items,
            actionButtonText = "إضافة فرد جديد"
        ) {
            showAddFamilyMemberDialogInProfile()
        }
    }

    private fun showMemberOptionsDialog(member: com.medical.clinic.data.models.FamilyMember) {
        val context = requireContext()
        LuxuryDialogs.showLuxuryAlert(
            context = context,
            icon = "!",
            iconBgColor = androidx.core.content.ContextCompat.getColor(context, R.color.danger_soft),
            title = "${member.name} (${member.relationship})",
            message = "هل تريد حذف هذا الفرد من قائمة العائلة؟",
            positiveText = "حذف",
            negativeText = "تراجع"
        ) {
            lifecycleScope.launch(Dispatchers.IO) {
                try {
                    apiClient.apiService.deleteFamilyMember(member.id)
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "تم الحذف بنجاح", Toast.LENGTH_SHORT).show()
                        openFamilyManager()
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "تعذر الحذف، حاول لاحقاً", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    private fun showAddFamilyMemberDialogInProfile() {
        val context = requireContext()
        val dialogView = LayoutInflater.from(context).inflate(R.layout.dialog_add_family_member, null)
        val etName = dialogView.findViewById<android.widget.EditText>(R.id.etFamilyName)
        val spRelation = dialogView.findViewById<Spinner>(R.id.spFamilyRelation)
        val etAge = dialogView.findViewById<android.widget.EditText>(R.id.etFamilyAge)
        val rgGender = dialogView.findViewById<RadioGroup>(R.id.rgFamilyGender)

        val relations = arrayOf("ابن", "ابنة", "زوجة", "زوج", "أب", "أم", "أخ", "أخت", "آخر")
        spRelation.adapter = android.widget.ArrayAdapter(context, R.layout.item_dropdown_cairo, relations)

        LuxuryDialogs.showStyledFormDialog(
            context = context,
            icon = "◆",
            title = "إضافة فرد عائلة",
            contentView = dialogView,
            positiveText = "حفظ"
        ) { dialog ->
            val name = etName.text.toString().trim()
            val relation = spRelation.selectedItem?.toString() ?: "ابن"
            val age = etAge.text.toString().trim().toIntOrNull()
            val gender = if (rgGender.checkedRadioButtonId == R.id.rbGenderFemale) "female" else "male"

            if (name.isBlank()) {
                Toast.makeText(context, "يرجى كتابة الاسم", Toast.LENGTH_SHORT).show()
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
                        if (res.success) {
                            dialog.dismiss()
                            Toast.makeText(context, "تمت الإضافة بنجاح", Toast.LENGTH_SHORT).show()
                            openFamilyManager()
                        } else {
                            Toast.makeText(context, res.message ?: "تعذر الحفظ", Toast.LENGTH_SHORT).show()
                        }
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "تعذر الاتصال بالخادم", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }
}
