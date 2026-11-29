package com.medical.clinic.ui.patient

import android.content.Intent
import android.os.Bundle
import android.text.method.HideReturnsTransformationMethod
import android.text.method.PasswordTransformationMethod
import android.view.View
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.medical.clinic.R
import com.medical.clinic.data.local.SessionManager
import com.medical.clinic.data.repository.AuthRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class CompletePatientProfileActivity : AppCompatActivity() {

    @Inject lateinit var sessionManager: SessionManager
    @Inject lateinit var authRepository: AuthRepository

    private lateinit var btnBack: ImageButton
    private lateinit var etFullName: EditText
    private lateinit var etPhone: EditText
    private lateinit var etAge: EditText
    private lateinit var actvGovernorate: AutoCompleteTextView
    private lateinit var actvBlood: AutoCompleteTextView
    private lateinit var btnConnectGoogle: MaterialButton
    private lateinit var etEmail: EditText
    private lateinit var etPassword: EditText
    private lateinit var etConfirmPassword: EditText
    private lateinit var btnTogglePassword: ImageButton
    private lateinit var btnToggleConfirmPassword: ImageButton
    private lateinit var btnSaveProfile: MaterialButton
    private lateinit var progressBar: ProgressBar

    private lateinit var tvErrFullName: TextView
    private lateinit var tvErrPhone: TextView
    private lateinit var tvErrAge: TextView
    private lateinit var tvErrPassword: TextView
    private lateinit var tvErrConfirmPassword: TextView

    private val yemeniGovernorates = arrayOf("صنعاء", "عدن", "تعز", "إب", "الحديدة", "حضرموت", "ذمار", "مأرب", "عمران", "حجة", "لحج", "أبين", "صعدة", "شبوة", "المهرة")
    private val bloodGroups = arrayOf("O+", "A+", "B+", "AB+", "O-", "A-", "B-", "AB-")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_complete_patient_profile)

        initViews()
        setupDropdowns()
        populateExistingData()
        setupListeners()
    }

    private fun initViews() {
        btnBack = findViewById(R.id.btnBack)
        etFullName = findViewById(R.id.etFullName)
        etPhone = findViewById(R.id.etPhone)
        etAge = findViewById(R.id.etAge)
        actvGovernorate = findViewById(R.id.actvGovernorate)
        actvBlood = findViewById(R.id.actvBlood)
        btnConnectGoogle = findViewById(R.id.btnConnectGoogle)
        etEmail = findViewById(R.id.etEmail)
        etPassword = findViewById(R.id.etPassword)
        etConfirmPassword = findViewById(R.id.etConfirmPassword)
        btnTogglePassword = findViewById(R.id.btnTogglePassword)
        btnToggleConfirmPassword = findViewById(R.id.btnToggleConfirmPassword)
        btnSaveProfile = findViewById(R.id.btnSaveProfile)

        setupPasswordToggle(etPassword, btnTogglePassword)
        setupPasswordToggle(etConfirmPassword, btnToggleConfirmPassword)
        progressBar = findViewById(R.id.progressBar)

        tvErrFullName = findViewById(R.id.tvErrFullName)
        tvErrPhone = findViewById(R.id.tvErrPhone)
        tvErrAge = findViewById(R.id.tvErrAge)
        tvErrPassword = findViewById(R.id.tvErrPassword)
        tvErrConfirmPassword = findViewById(R.id.tvErrConfirmPassword)
    }

    private fun setupPasswordToggle(editText: EditText, toggleBtn: ImageButton) {
        var isVisible = false
        toggleBtn.setOnClickListener {
            isVisible = !isVisible
            val pos = editText.selectionStart
            editText.transformationMethod = if (isVisible) {
                HideReturnsTransformationMethod.getInstance()
            } else {
                PasswordTransformationMethod.getInstance()
            }
            val tint = ContextCompat.getColor(
                this,
                if (isVisible) R.color.brand_primary else R.color.on_surface_dark_tertiary
            )
            toggleBtn.setColorFilter(tint)
            if (pos >= 0) editText.setSelection(pos)
        }
    }

    private fun setupDropdowns() {
        actvGovernorate.setAdapter(ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, yemeniGovernorates))
        actvBlood.setAdapter(ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, bloodGroups))
        actvGovernorate.setOnClickListener { actvGovernorate.showDropDown() }
        actvBlood.setOnClickListener { actvBlood.showDropDown() }
    }

    private fun populateExistingData() {
        val user = sessionManager.getUser() ?: return
        if (user.fullName.isNotBlank()) etFullName.setText(user.fullName)
        if (!user.phone.isNullOrBlank()) etPhone.setText(user.phone)
        if (user.age != null && user.age > 0) etAge.setText(user.age.toString())
        if (!user.governorate.isNullOrBlank()) actvGovernorate.setText(user.governorate, false)
        if (!user.bloodGroup.isNullOrBlank()) actvBlood.setText(user.bloodGroup, false)
        if (!user.email.isNullOrBlank()) {
            etEmail.setText(user.email)
            etEmail.isEnabled = false
            etEmail.isFocusable = false
            etEmail.alpha = 0.7f
            btnConnectGoogle.isEnabled = false
            btnConnectGoogle.alpha = 0.6f
            btnConnectGoogle.text = "✓ مرتبط بحساب Google"
        }
    }

    private fun setupListeners() {
        btnBack.setOnClickListener { finish() }

        btnConnectGoogle.setOnClickListener {
            val user = sessionManager.getUser()
            if (!user?.email.isNullOrBlank()) {
                etEmail.setText(user?.email)
                Toast.makeText(this, "الحساب مرتبط بالفعل: ${user?.email}", Toast.LENGTH_SHORT).show()
            } else {
                try {
                    val googleIntent = android.accounts.AccountManager.newChooseAccountIntent(
                        null, null, arrayOf("com.google"), null, null, null, null
                    )
                    startActivityForResult(googleIntent, 1001)
                } catch (e: Exception) {
                    Toast.makeText(this, "أدخل البريد الإلكتروني في الخانة أدناه", Toast.LENGTH_SHORT).show()
                    etEmail.requestFocus()
                }
            }
        }

        btnSaveProfile.setOnClickListener {
            saveProfile()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 1001 && resultCode == RESULT_OK && data != null) {
            val accountName = data.getStringExtra(android.accounts.AccountManager.KEY_ACCOUNT_NAME)
            if (!accountName.isNullOrBlank()) {
                etEmail.setText(accountName)
                Toast.makeText(this, "تم ربط حساب Google: $accountName", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun clearErrors() {
        tvErrFullName.visibility = View.GONE
        tvErrPhone.visibility = View.GONE
        tvErrAge.visibility = View.GONE
        tvErrPassword.visibility = View.GONE
        tvErrConfirmPassword.visibility = View.GONE
    }

    private fun showFieldError(tv: TextView, msg: String, focusView: View) {
        tv.text = msg
        tv.visibility = View.VISIBLE
        focusView.requestFocus()
    }

    private fun saveProfile() {
        clearErrors()

        val fullName = etFullName.text.toString().trim()
        val phone = etPhone.text.toString().trim()
        val ageStr = etAge.text.toString().trim()
        val governorate = actvGovernorate.text.toString().trim()
        val bloodGroup = actvBlood.text.toString().trim().ifBlank { "O+" }
        val email = etEmail.text.toString().trim().ifBlank { null }
        val password = etPassword.text?.toString()?.trim().orEmpty()
        val confirmPassword = etConfirmPassword.text?.toString()?.trim().orEmpty()

        val nameWords = fullName.split("\\s+".toRegex()).filter { it.isNotBlank() }
        if (nameWords.size < 3) {
            showFieldError(tvErrFullName, "الاسم ثلاثي على الأقل", etFullName)
            return
        }

        val yemeniPhoneRegex = Regex("^(70|71|73|77|78)\\d{7}$")
        if (!yemeniPhoneRegex.matches(phone)) {
            showFieldError(tvErrPhone, "رقم هاتف غير صحيح (9 أرقام)", etPhone)
            return
        }

        val age = ageStr.toIntOrNull()
        if (age == null || age !in 1..120) {
            showFieldError(tvErrAge, "العمر بين 1 و 120", etAge)
            return
        }

        if (password.length < 6) {
            showFieldError(tvErrPassword, "6 خانات على الأقل", etPassword)
            return
        }

        if (password != confirmPassword) {
            showFieldError(tvErrConfirmPassword, "كلمتا المرور غير متطابقتين", etConfirmPassword)
            return
        }

        // حفظ محلي فوري (Offline-First) حتى لو لم يكن المريض متصلاً بالإنترنت
        val currentUser = sessionManager.getUser()
        if (currentUser != null) {
            val updatedUser = currentUser.copy(
                fullName = fullName,
                phone = phone,
                age = age,
                governorate = governorate,
                bloodGroup = bloodGroup,
                email = email ?: currentUser.email
            )
            sessionManager.saveUser(updatedUser)
        }

        setLoading(true)

        lifecycleScope.launch {
            try {
                val result = authRepository.updatePatientProfile(
                    fullName = fullName,
                    phone = phone,
                    governorate = governorate,
                    age = age,
                    bloodGroup = bloodGroup,
                    email = email,
                    password = password
                )

                setLoading(false)

                result.onSuccess {
                    Toast.makeText(this@CompletePatientProfileActivity, "تم حفظ البيانات بنجاح", Toast.LENGTH_SHORT).show()
                    setResult(RESULT_OK)
                    finish()
                }.onFailure {
                    Toast.makeText(this@CompletePatientProfileActivity, "تم الحفظ محلياً وستتم المزامنة عند توفر الإنترنت", Toast.LENGTH_LONG).show()
                    setResult(RESULT_OK)
                    finish()
                }
            } catch (e: Exception) {
                setLoading(false)
                Toast.makeText(this@CompletePatientProfileActivity, "تم الحفظ محلياً وستتم المزامنة عند توفر الإنترنت", Toast.LENGTH_LONG).show()
                setResult(RESULT_OK)
                finish()
            }
        }
    }

    private fun setLoading(isLoading: Boolean) {
        btnSaveProfile.isEnabled = !isLoading
        btnSaveProfile.visibility = if (isLoading) View.INVISIBLE else View.VISIBLE
        progressBar.visibility = if (isLoading) View.VISIBLE else View.GONE
    }
}
