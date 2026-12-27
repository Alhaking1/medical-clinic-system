package com.medical.clinic.ui.auth

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.tasks.Task
import com.google.android.material.button.MaterialButton
import com.medical.clinic.R
import com.medical.clinic.ui.main.MainActivity
import com.medical.clinic.ui.patient.CompletePatientProfileActivity
import com.medical.clinic.utils.Constants
import com.medical.clinic.viewmodel.AuthViewModel
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

@AndroidEntryPoint
class ForgotPasswordActivity : AppCompatActivity() {

    private val viewModel: AuthViewModel by viewModels()

    private lateinit var btnBack: ImageButton
    private lateinit var btnGoogleSignIn: MaterialButton
    private lateinit var btnContinue: MaterialButton
    private lateinit var etLogin: EditText
    private lateinit var progressBar: ProgressBar
    private lateinit var tvResult: TextView

    private var role: String = Constants.ROLE_PATIENT
    private lateinit var googleSignInClient: GoogleSignInClient

    private val googleSignInLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val task: Task<GoogleSignInAccount> = GoogleSignIn.getSignedInAccountFromIntent(result.data)
        try {
            val account = task.getResult(ApiException::class.java)
            val idToken = account?.idToken
            if (!idToken.isNullOrBlank()) {
                setLoading(true)
                viewModel.loginWithGoogle(idToken, role)
            } else {
                Toast.makeText(this, "تعذر الحصول على رمز تعريف Google", Toast.LENGTH_LONG).show()
            }
        } catch (e: ApiException) {
            setLoading(false)
            val explanation = when (e.statusCode) {
                7 -> com.medical.clinic.utils.NetworkUtils.NO_INTERNET_MESSAGE
                10, 12500 -> "إعداد Google OAuth غير مكتمل على الجهاز. جرّب الدخول برقم الهاتف"
                16 -> "تم إلغاء عملية الدخول"
                else -> "خطأ Google: ${e.statusCode}"
            }
            Toast.makeText(this, explanation, Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            setLoading(false)
            Toast.makeText(this, "خطأ: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_forgot_password)

        role = intent.getStringExtra("role") ?: Constants.ROLE_PATIENT

        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(Constants.GOOGLE_WEB_CLIENT_ID)
            .requestEmail()
            .requestProfile()
            .build()
        googleSignInClient = GoogleSignIn.getClient(this, gso)

        btnBack = findViewById(R.id.btnBack)
        btnGoogleSignIn = findViewById(R.id.btnGoogleSignIn)
        btnContinue = findViewById(R.id.btnContinue)
        etLogin = findViewById(R.id.etLogin)
        progressBar = findViewById(R.id.progressBar)
        tvResult = findViewById(R.id.tvResult)

        btnBack.setOnClickListener {
            finish()
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
        }

        etLogin.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) etLogin.error = null
        }

        btnContinue.setOnClickListener { onContinueClick() }

        btnGoogleSignIn.setOnClickListener { openGoogleSignIn() }

        observeCheckAccountState()
        observeGoogleLoginState()
    }

    private fun observeGoogleLoginState() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.loginState.collect { state ->
                    when (state) {
                        is AuthViewModel.LoginState.Loading -> setLoading(true)
                        is AuthViewModel.LoginState.Success -> {
                            setLoading(false)
                            val target = if (state.user.mustCompleteProfile) {
                                CompletePatientProfileActivity::class.java
                            } else {
                                MainActivity::class.java
                            }
                            startActivity(Intent(this@ForgotPasswordActivity, target).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                            })
                            finish()
                        }
                        is AuthViewModel.LoginState.Error -> {
                            setLoading(false)
                            Toast.makeText(this@ForgotPasswordActivity, state.message, Toast.LENGTH_LONG).show()
                        }
                        else -> Unit
                    }
                }
            }
        }
    }

    private fun onContinueClick() {
        if (!com.medical.clinic.utils.NetworkUtils.isInternetAvailable(this)) {
            Toast.makeText(this, com.medical.clinic.utils.NetworkUtils.NO_INTERNET_MESSAGE, Toast.LENGTH_LONG).show()
            return
        }
        val login = etLogin.text.toString().trim()

        if (login.isEmpty()) {
            etLogin.error = "أدخل رقم الهاتف أو البريد الإلكتروني"
            etLogin.requestFocus()
            return
        }

        // التحقق من الصيغة
        val isEmail = android.util.Patterns.EMAIL_ADDRESS.matcher(login).matches()
        val isPhone = login.matches(Regex("^(70|71|73|77|78)\\d{7}$"))

        if (!isEmail && !isPhone) {
            etLogin.error = "أدخل رقم هاتف صحيح (9 أرقام تبدأ بـ 70/71/73/77/78) أو بريدًا إلكترونيًا صحيحًا"
            etLogin.requestFocus()
            return
        }

        viewModel.checkAccountExists(login)
    }

    private fun observeCheckAccountState() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.checkAccountState.collect { state ->
                    when (state) {
                        is AuthViewModel.CheckAccountState.Idle -> setLoading(false)
                        is AuthViewModel.CheckAccountState.Loading -> setLoading(true)
                        is AuthViewModel.CheckAccountState.Success -> {
                            setLoading(false)
                            handleCheckAccountResponse(state.response)
                        }
                        is AuthViewModel.CheckAccountState.Error -> {
                            setLoading(false)
                            Toast.makeText(
                                this@ForgotPasswordActivity,
                                "خطأ: ${state.message}",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                }
            }
        }
    }

    private fun handleCheckAccountResponse(response: com.medical.clinic.data.api.CheckAccountResponse) {
        val login = etLogin.text.toString().trim()

        if (!response.account_exists) {
            // 📝 الحساب غير موجود → RoleSelection
            Toast.makeText(
                this,
                "الحساب غير مسجل — سيتم توجيهك للتسجيل",
                Toast.LENGTH_LONG
            ).show()

            startActivity(
                Intent(this, RoleSelectionActivity::class.java)
                    .putExtra("from_recovery", true)
                    .putExtra("login", login)
            )
            finish()
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
            return
        }

        // ✅ الحساب موجود → انتقل إلى VerifyOldPasswordActivity
        val userRole = response.user_type ?: role

        startActivity(
            Intent(this, VerifyOldPasswordActivity::class.java)
                .putExtra("login", login)
                .putExtra("user_role", userRole)
                .putExtra("has_password", response.has_password)
                .putExtra("has_google", response.has_google)
                .putExtra("display_name", response.display_name)
        )
        finish()
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
    }

    private fun openGoogleSignIn() {
        if (!com.medical.clinic.utils.NetworkUtils.isInternetAvailable(this)) {
            Toast.makeText(this, com.medical.clinic.utils.NetworkUtils.NO_INTERNET_MESSAGE, Toast.LENGTH_LONG).show()
            return
        }
        setLoading(true)
        try {
            googleSignInClient.signOut().addOnCompleteListener {
                googleSignInLauncher.launch(googleSignInClient.signInIntent)
            }
        } catch (_: Exception) {
            try {
                googleSignInLauncher.launch(googleSignInClient.signInIntent)
            } catch (_: Exception) {
                setLoading(false)
                Toast.makeText(this, "تعذر فتح تسجيل الدخول عبر Google", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun setLoading(loading: Boolean) {
        progressBar.visibility = if (loading) View.VISIBLE else View.GONE
        btnContinue.isEnabled = !loading
        btnGoogleSignIn.isEnabled = !loading
        btnBack.isEnabled = !loading
        etLogin.isEnabled = !loading
    }
}