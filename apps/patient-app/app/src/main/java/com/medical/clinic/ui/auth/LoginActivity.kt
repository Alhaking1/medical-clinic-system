package com.medical.clinic.ui.auth

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.medical.clinic.R
import com.medical.clinic.data.local.SessionManager
import com.medical.clinic.data.models.User
import com.medical.clinic.ui.main.MainActivity
import com.medical.clinic.ui.patient.CompletePatientProfileActivity
import com.medical.clinic.utils.Constants
import com.medical.clinic.viewmodel.AuthViewModel
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import java.util.concurrent.Executor
import javax.inject.Inject

import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.tasks.Task
import androidx.activity.result.contract.ActivityResultContracts

@AndroidEntryPoint
class LoginActivity : AppCompatActivity() {

    private val viewModel: AuthViewModel by viewModels()

    @Inject
    lateinit var sessionManager: SessionManager

    @Inject
    lateinit var authRepository: com.medical.clinic.data.repository.AuthRepository

    private lateinit var googleSignInClient: GoogleSignInClient
    private var isGoogleLoginInFlight = false

    private val googleSignInLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val task: Task<GoogleSignInAccount> = GoogleSignIn.getSignedInAccountFromIntent(result.data)
        try {
            val account = task.getResult(ApiException::class.java)
            val idToken = account?.idToken
            if (!idToken.isNullOrBlank()) {
                Log.d(TAG, "✅ Got ID Token via GoogleSignInClient: ${idToken.take(15)}...")
                tvHint?.text = "جاري التحقق من الحساب مع السيرفر..."
                setLoading(true)
                isGoogleLoginInFlight = true
                viewModel.loginWithGoogle(idToken, role)
            } else {
                Toast.makeText(this, "تعذر الحصول على رمز تعريف Google (idToken null)", Toast.LENGTH_LONG).show()
            }
        } catch (e: ApiException) {
            Log.e(TAG, "GoogleSignInClient failed with statusCode: ${e.statusCode}", e)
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

    private var btnGoogleSignIn: Button? = null
    private var btnBiometricLogin: Button? = null
    private lateinit var btnGuestLogin: Button
    private var btnPasswordLogin: Button? = null
    private var progressBar: ProgressBar? = null
    private lateinit var tvForgotPassword: TextView
    private var tvCreateAccount: TextView? = null
    private var tvHint: TextView? = null
    private lateinit var etLogin: EditText
    private lateinit var etPassword: EditText

    private var role: String = Constants.ROLE_PATIENT
    private val TAG = "LoginActivity"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        role = intent.getStringExtra("role")
            ?.takeIf {
                it == Constants.ROLE_PATIENT ||
                    it == Constants.ROLE_DOCTOR ||
                    it == Constants.ROLE_SECRETARY
            }
            ?: Constants.ROLE_PATIENT
        setContentView(R.layout.activity_login)

        val gso = try {
            GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                .requestIdToken(Constants.GOOGLE_WEB_CLIENT_ID)
                .requestEmail()
                .requestProfile()
                .build()
        } catch (_: Exception) {
            GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                .requestEmail()
                .requestProfile()
                .build()
        }
        googleSignInClient = GoogleSignIn.getClient(this, gso)

        initViews()
        setupListeners()
        observeLoginState()
    }

    private fun initViews() {
        btnGoogleSignIn = findViewById(R.id.btnGoogleSignIn)
        btnBiometricLogin = findViewById(R.id.btnBiometricLogin)
        btnGuestLogin = findViewById(R.id.btnGuestLogin)
        btnPasswordLogin = findViewById(R.id.btnLogin)
        progressBar = findViewById(R.id.progressBar)
        tvForgotPassword = findViewById(R.id.tvForgotPassword)
        tvCreateAccount = findViewById(R.id.tvRegister)
        tvHint = null
        etLogin = findViewById(R.id.etLogin)
        etPassword = findViewById(R.id.etPassword)
        etPassword.filters = arrayOf(
            android.text.InputFilter.LengthFilter(32),
            android.text.InputFilter { source, _, _, _, _, _ ->
                if (source.isNullOrEmpty()) null
                else source.filter { it.code in 32..126 }
            }
        )

        etLogin.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) etLogin.error = null
        }
    }

    private fun setupListeners() {
        btnGoogleSignIn?.setOnClickListener { launchGoogleSignIn() }
        btnBiometricLogin?.setOnClickListener { launchBiometricAuth() }
        btnGuestLogin.setOnClickListener { handleGuestLogin() }
        btnPasswordLogin?.setOnClickListener { onPasswordLoginClick() }

        tvForgotPassword.setOnClickListener {
            startActivity(Intent(this, ForgotPasswordActivity::class.java))
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
        }

        tvCreateAccount?.setOnClickListener {
            val intent = Intent(this, RegisterPatientActivity::class.java)
            startActivity(intent)
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
        }
    }

    // ═══════════════════════════════════════════
    // Biometric Authentication (بصمة الإصبع أو الوجه)
    // ═══════════════════════════════════════════
    private fun launchBiometricAuth() {
        val biometricManager = BiometricManager.from(this)
        val canAuth = biometricManager.canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK
        )

        when (canAuth) {
            BiometricManager.BIOMETRIC_SUCCESS -> {
                showBiometricPrompt()
            }
            BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> {
                Toast.makeText(this, "جهازك لا يحتوي على مستشعر بصمة", Toast.LENGTH_SHORT).show()
            }
            BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> {
                Toast.makeText(this, "مستشعر البصمة غير متاح حالياً", Toast.LENGTH_SHORT).show()
            }
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> {
                Toast.makeText(this, "يرجى تفعيل قفل البصمة في إعدادات هاتفك أولاً", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun showBiometricPrompt() {
        val executor: Executor = ContextCompat.getMainExecutor(this)
        val biometricPrompt = BiometricPrompt(this, executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    
                    // إذا كان للمريض جلسة سابقة محفوظة نتوجه مباشرة
                    val savedToken = sessionManager.getToken()
                    if (!savedToken.isNullOrBlank()) {
                        Toast.makeText(this@LoginActivity, "تم التحقق بالبصمة بنجاح! مرحباً بعودتك", Toast.LENGTH_SHORT).show()
                        navigateToHome()
                    } else {
                        Toast.makeText(this@LoginActivity, "تم توثيق البصمة بنجاح! يرجى تسجيل الدخول برقمك لربط بصمتك بحسابك للمرات القادمة", Toast.LENGTH_LONG).show()
                    }
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    if (errorCode != BiometricPrompt.ERROR_USER_CANCELED && errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON) {
                        Toast.makeText(this@LoginActivity, "فشل التحقق: $errString", Toast.LENGTH_SHORT).show()
                    }
                }

                override fun onAuthenticationFailed() {
                    super.onAuthenticationFailed()
                    Toast.makeText(this@LoginActivity, "لم يتم التعرف على البصمة، حاول مجدداً", Toast.LENGTH_SHORT).show()
                }
            })

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("تسجيل الدخول السريع - طبيبك")
            .setSubtitle("تحقق من هويتك بواسطة بصمة الإصبع أو الوجه للمتابعة")
            .setNegativeButtonText("إلغاء")
            .build()

        biometricPrompt.authenticate(promptInfo)
    }

    // ═══════════════════════════════════════════
    // Google Sign-In (Verified ID Token via GoogleSignInClient)
    // ═══════════════════════════════════════════
    private fun launchGoogleSignIn() {
        if (!com.medical.clinic.utils.NetworkUtils.isInternetAvailable(this)) {
            Toast.makeText(this, com.medical.clinic.utils.NetworkUtils.NO_INTERNET_MESSAGE, Toast.LENGTH_LONG).show()
            return
        }
        setLoading(true)
        try {
            googleSignInClient.signOut().addOnCompleteListener {
                googleSignInLauncher.launch(googleSignInClient.signInIntent)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to signOut before Google signInIntent", e)
            try {
                googleSignInLauncher.launch(googleSignInClient.signInIntent)
            } catch (err: Exception) {
                setLoading(false)
                Toast.makeText(this, "تعذر فتح تسجيل الدخول عبر Google", Toast.LENGTH_LONG).show()
            }
        }
    }

    // ═══════════════════════════════════════════
    // Password Login (الهاتف أو البريد)
    // ═══════════════════════════════════════════
    private fun onPasswordLoginClick() {
        if (!com.medical.clinic.utils.NetworkUtils.isInternetAvailable(this)) {
            Toast.makeText(this, com.medical.clinic.utils.NetworkUtils.NO_INTERNET_MESSAGE, Toast.LENGTH_LONG).show()
            return
        }
        val login = etLogin.text.toString().trim()
        val password = etPassword.text.toString()

        val validationError = validateLoginInput(login)
        if (validationError != null) {
            etLogin.error = validationError
            etLogin.requestFocus()
            Toast.makeText(this, validationError, Toast.LENGTH_SHORT).show()
            return
        }

        if (password.length < 6) {
            val message = "كلمة المرور يجب أن تكون 6 خانات على الأقل"
            etPassword.error = message
            etPassword.requestFocus()
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
            return
        }

        tvHint?.text = ""
        isGoogleLoginInFlight = false
        viewModel.login(login, password, role)
    }

    private fun validateLoginInput(input: String): String? {
        if (input.isEmpty()) {
            return "أدخل رقم الهاتف أو البريد الإلكتروني"
        }

        // أرقام الهواتف اليمنية (9 أرقام تبدأ بـ 7)
        if (input.all { it.isDigit() }) {
            if (input.length != 9) {
                return "رقم الهاتف اليمني يتكون من 9 أرقام"
            }
            if (!input.matches(Regex("^(70|71|73|77|78)\\d{7}$"))) {
                return "يجب أن يبدأ الرقم بـ 77 أو 73 أو 71 أو 70 أو 78"
            }
            return null
        }

        // البريد الإلكتروني
        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(input).matches()) {
            return "صيغة البريد الإلكتروني غير صحيحة"
        }
        return null
    }

    // ═══════════════════════════════════════════
    // Guest Login (تصفح كزائر بدون حساب)
    // ═══════════════════════════════════════════
    private fun handleGuestLogin() {
        sessionManager.setGuestMode(true)
        Toast.makeText(this, "مرحباً بك كزائر. أنشئ حساباً لإضافة العائلة والحجز.", Toast.LENGTH_LONG).show()
        navigateToHome()
    }

    // ═══════════════════════════════════════════
    // Observe State
    // ═══════════════════════════════════════════
    private fun observeLoginState() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.loginState.collect { state ->
                    when (state) {
                        is AuthViewModel.LoginState.Idle -> setLoading(false)
                        is AuthViewModel.LoginState.Loading -> setLoading(true)
                        is AuthViewModel.LoginState.Success -> {
                            setLoading(false)
                            handleAuthenticatedUser(state.user, isGoogleLoginInFlight)
                            isGoogleLoginInFlight = false
                        }
                        is AuthViewModel.LoginState.Error -> {
                            setLoading(false)
                            tvHint?.text = state.message
                            Toast.makeText(
                                this@LoginActivity,
                                state.message,
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                }
            }
        }
    }

    private fun handleAuthenticatedUser(user: User, viaGoogle: Boolean) {
        val identity = user.email ?: user.phone ?: ""
        if (identity.isNotBlank()) {
            sessionManager.restoreUserHistory(identity)
        }

        if (user.mustCompleteProfile) {
            Toast.makeText(
                this,
                "أهلاً بك! أكمل بياناتك الطبية للمتابعة.",
                Toast.LENGTH_LONG
            ).show()
            startActivity(Intent(this, CompletePatientProfileActivity::class.java))
            finish()
            return
        }

        if (viaGoogle && !user.phone.isNullOrBlank() &&
            user.phone.matches(Regex("^(70|71|73|77|78)\\d{7}$"))
        ) {
            Toast.makeText(this, "تم استعادة بيانات حسابك السابق", Toast.LENGTH_LONG).show()
        } else {
            val firstName = user.fullName.trim().split(" ").firstOrNull() ?: user.fullName
            Toast.makeText(this, "مرحباً $firstName", Toast.LENGTH_SHORT).show()
        }
        navigateToHome()
    }

    private fun navigateToHome() {
        val intent = Intent(this, MainActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        finish()
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
    }

    private fun setLoading(loading: Boolean) {
        progressBar?.visibility = if (loading) View.VISIBLE else View.GONE
        btnGoogleSignIn?.isEnabled = !loading
        btnBiometricLogin?.isEnabled = !loading
        btnGuestLogin.isEnabled = !loading
        btnPasswordLogin?.isEnabled = !loading
        tvForgotPassword.isEnabled = !loading
        tvCreateAccount?.isEnabled = !loading
    }
}
