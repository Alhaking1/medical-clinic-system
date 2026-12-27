package com.medical.clinic.staff.ui.auth

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.medical.clinic.staff.R
import com.medical.clinic.staff.data.utils.Constants
import com.medical.clinic.staff.databinding.ActivityRoleSelectionBinding
import dagger.hilt.android.AndroidEntryPoint

import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.medical.clinic.staff.data.local.SessionManager
import com.medical.clinic.staff.data.models.User
import com.medical.clinic.staff.ui.main.MainActivity
import javax.inject.Inject

@AndroidEntryPoint
class RoleSelectionActivity : AppCompatActivity() {

    private lateinit var binding: ActivityRoleSelectionBinding
    private var selectedRole: String? = null

    @Inject
    lateinit var sessionManager: SessionManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityRoleSelectionBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupListeners()
    }

    private fun setupListeners() {
        binding.cardDoctor.setOnClickListener {
            selectRole(Constants.ROLE_DOCTOR)
        }

        binding.cardSecretary.setOnClickListener {
            selectRole(Constants.ROLE_SECRETARY)
        }

        binding.btnContinue.setOnClickListener {
            if (selectedRole == null) {
                Toast.makeText(this, getString(R.string.role_select_prompt), Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val role = selectedRole!!
            val cachedUser = sessionManager.getCachedUser(role)
            val cachedToken = sessionManager.getCachedToken(role)
            if (cachedUser != null && cachedUser.status != "guest" && !cachedToken.isNullOrBlank()) {
                showRestoreAccountDialog(cachedUser, role)
            } else {
                navigateToLogin(role)
            }
        }
    }

    private fun showRestoreAccountDialog(cachedUser: User, role: String) {
        val roleTitle = if (role == Constants.ROLE_DOCTOR) "طبيب/ة" else "سكرتير/ة"
        val displayName = cachedUser.fullName?.takeIf { it.isNotBlank() } ?: roleTitle

        com.medical.clinic.staff.ui.utils.ProfileGuard.showCompactDialog(
            context = this,
            title = "استعادة الحساب",
            message = "هل تريد المتابعة بحساب ($displayName)؟",
            positiveText = "استعادة",
            negativeText = "جديد",
            onPositive = {
                val restored = sessionManager.restoreCachedSession(role)
                if (restored) {
                    Toast.makeText(this, "تمت استعادة الحساب", Toast.LENGTH_SHORT).show()
                    val intent = Intent(this, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    }
                    startActivity(intent)
                    finish()
                } else {
                    navigateToLogin(role)
                }
            },
            onNegative = {
                navigateToLogin(role)
            }
        )
    }

    private fun navigateToLogin(role: String) {
        val intent = Intent(this, LoginActivity::class.java).apply {
            putExtra(Constants.EXTRA_ROLE, role)
        }
        startActivity(intent)
    }

    private fun selectRole(role: String) {
        selectedRole = role
        val activeStroke = ContextCompat.getColor(this, R.color.brand_primary_light)
        val idleStroke = ContextCompat.getColor(this, R.color.border_field)
        val activeBg = ContextCompat.getColor(this, R.color.brand_primary_soft)
        val idleBg = ContextCompat.getColor(this, R.color.surface_deep)

        if (role == Constants.ROLE_DOCTOR) {
            binding.rbDoctor.isChecked = true
            binding.rbSecretary.isChecked = false
            binding.cardDoctor.strokeColor = activeStroke
            binding.cardDoctor.strokeWidth = 4
            binding.cardDoctor.setCardBackgroundColor(activeBg)
            binding.cardDoctor.cardElevation = 6f

            binding.cardSecretary.strokeColor = idleStroke
            binding.cardSecretary.strokeWidth = 2
            binding.cardSecretary.setCardBackgroundColor(idleBg)
            binding.cardSecretary.cardElevation = 2f
        } else {
            binding.rbDoctor.isChecked = false
            binding.rbSecretary.isChecked = true
            binding.cardSecretary.strokeColor = activeStroke
            binding.cardSecretary.strokeWidth = 4
            binding.cardSecretary.setCardBackgroundColor(activeBg)
            binding.cardSecretary.cardElevation = 6f

            binding.cardDoctor.strokeColor = idleStroke
            binding.cardDoctor.strokeWidth = 2
            binding.cardDoctor.setCardBackgroundColor(idleBg)
            binding.cardDoctor.cardElevation = 2f
        }
    }
}
