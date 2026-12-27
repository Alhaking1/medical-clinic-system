package com.medical.clinic.staff.ui.splash

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.medical.clinic.staff.data.local.SessionManager
import com.medical.clinic.staff.data.repository.AuthRepository
import com.medical.clinic.staff.data.utils.Constants
import com.medical.clinic.staff.data.utils.Resource
import com.medical.clinic.staff.databinding.ActivitySplashBinding
import com.medical.clinic.staff.ui.auth.*
import com.medical.clinic.staff.ui.main.MainActivity
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

@SuppressLint("CustomSplashScreen")
@AndroidEntryPoint
class SplashActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySplashBinding

    @Inject
    lateinit var sessionManager: SessionManager

    @Inject
    lateinit var authRepository: AuthRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySplashBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Splash sound removed per user request

        binding.logoRevealView.startReveal(4600L)

        binding.tvAppName.apply {
            alpha = 0f
            translationY = 26f
            animate().alpha(1f).translationY(0f).setDuration(650L).setStartDelay(2850L)
                .setInterpolator(android.view.animation.DecelerateInterpolator(1.6f)).start()
        }
        binding.tvTagline.apply {
            alpha = 0f
            translationY = 18f
            animate().alpha(1f).translationY(0f).setDuration(600L).setStartDelay(3250L)
                .setInterpolator(android.view.animation.DecelerateInterpolator(1.5f)).start()
        }

        lifecycleScope.launch {
            delay(4650)
            if (sessionManager.isGuestMode()) {
                startActivity(Intent(this@SplashActivity, MainActivity::class.java))
                finish()
            } else if (sessionManager.isLoggedIn()) {
                refreshAndNavigate()
            } else {
                navigateToRoleSelection()
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
    }

    private suspend fun refreshAndNavigate() {
        val result = try {
            kotlinx.coroutines.withTimeoutOrNull(2000L) { authRepository.getMe() }
        } catch (_: Exception) {
            null
        }
        val user = (if (result is Resource.Success && result.data != null) result.data else null)
            ?: sessionManager.getUser()

        if (user != null) {
            when {
                user.mustChangePassword == 1 -> {
                    startActivity(Intent(this@SplashActivity, ChangePasswordActivity::class.java))
                }
                user.mustCompleteProfile == 1 -> {
                    // Enforce profile completion BEFORE pending/approved dashboard access (including Google Sign-In)
                    if (sessionManager.isDoctor()) {
                        startActivity(Intent(this@SplashActivity, CompleteDoctorProfileActivity::class.java))
                    } else {
                        startActivity(Intent(this@SplashActivity, CompleteSecretaryProfileActivity::class.java))
                    }
                }
                user.status == Constants.STATUS_PENDING -> {
                    // Profile is complete and awaiting admin approval
                    startActivity(Intent(this@SplashActivity, MainActivity::class.java))
                }
                else -> {
                    startActivity(Intent(this@SplashActivity, MainActivity::class.java))
                }
            }
        } else {
            // Token is invalid and no cached user found
            sessionManager.clearSession()
            navigateToRoleSelection()
            return
        }
        finish()
    }

    private fun navigateToRoleSelection() {
        startActivity(Intent(this, RoleSelectionActivity::class.java))
        finish()
    }
}
