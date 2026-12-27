package com.medical.clinic.staff.ui.auth

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.medical.clinic.staff.R
import com.medical.clinic.staff.data.repository.AuthRepository
import com.medical.clinic.staff.data.utils.Constants
import com.medical.clinic.staff.data.utils.Resource
import com.medical.clinic.staff.databinding.ActivityResetPasswordBinding
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class ResetPasswordActivity : AppCompatActivity() {

    private lateinit var binding: ActivityResetPasswordBinding
    private var phone: String = ""
    private var role: String? = null
    private var resetToken: String = ""

    @Inject
    lateinit var authRepository: AuthRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityResetPasswordBinding.inflate(layoutInflater)
        setContentView(binding.root)

        phone = intent.getStringExtra(Constants.EXTRA_PHONE) ?: ""
        role = intent.getStringExtra(Constants.EXTRA_ROLE)
        resetToken = intent.getStringExtra("reset_token") ?: ""

        com.medical.clinic.staff.ui.utils.InputValidationUtils.applyPasswordRules(binding.etNewPassword, 128)
        com.medical.clinic.staff.ui.utils.InputValidationUtils.applyPasswordRules(binding.etConfirmPassword, 128)

        setupListeners()
    }

    private fun setupListeners() {
        binding.btnBack.setOnClickListener { finish() }

        binding.btnSubmitReset.setOnClickListener {
            val newPass = binding.etNewPassword.text?.toString()?.trim() ?: ""
            val confirmPass = binding.etConfirmPassword.text?.toString()?.trim() ?: ""

            if (newPass.length < 6 || newPass.length > 128) {
                binding.tilNewPassword.error = "كلمة المرور يجب أن تكون بين 6 و 128 حرفاً"
                return@setOnClickListener
            }
            binding.tilNewPassword.error = null

            if (newPass != confirmPass) {
                binding.tilConfirmPassword.error = getString(R.string.passwords_dont_match)
                return@setOnClickListener
            }
            binding.tilConfirmPassword.error = null

            if (resetToken.isNotBlank()) {
                submitNewPassword(newPass, resetToken)
            } else {
                val input = android.widget.EditText(this).apply {
                    hint = "رمز الاستعادة المؤقت الصادر من الإدارة"
                    inputType = android.text.InputType.TYPE_CLASS_TEXT
                    setPadding(48, 32, 48, 32)
                }
                androidx.appcompat.app.AlertDialog.Builder(this)
                    .setTitle("تأكيد رمز الاستعادة")
                    .setMessage("أدخل رمز الاستعادة المؤقت الذي تم اعتماده لحسابك:")
                    .setView(input)
                    .setPositiveButton("تأكيد") { _, _ ->
                        val entered = input.text?.toString()?.trim() ?: ""
                        if (entered.isBlank()) {
                            Toast.makeText(this, "رمز الاستعادة مطلوب", Toast.LENGTH_SHORT).show()
                        } else {
                            resetToken = entered
                            submitNewPassword(newPass, resetToken)
                        }
                    }
                    .setNegativeButton("إلغاء", null)
                    .show()
            }
        }
    }

    private fun submitNewPassword(newPass: String, token: String) {
        binding.btnSubmitReset.isEnabled = false
        binding.btnSubmitReset.text = ""
        binding.pbReset.visibility = View.VISIBLE

        lifecycleScope.launch {
            val res = authRepository.resetPassword(phone, newPass, role, token)
            binding.btnSubmitReset.isEnabled = true
            binding.btnSubmitReset.text = getString(R.string.save)
            binding.pbReset.visibility = View.GONE

            when (res) {
                is Resource.Success -> {
                    Toast.makeText(this@ResetPasswordActivity, getString(R.string.reset_password_success), Toast.LENGTH_LONG).show()
                    val intent = Intent(this@ResetPasswordActivity, LoginActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                        putExtra(Constants.EXTRA_ROLE, role ?: Constants.ROLE_DOCTOR)
                    }
                    startActivity(intent)
                    finish()
                }
                is Resource.Error -> {
                    Toast.makeText(this@ResetPasswordActivity, res.message, Toast.LENGTH_LONG).show()
                }
                else -> {}
            }
        }
    }
}
