package com.medical.clinic.staff.ui.chat

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.RequestBody.Companion.toRequestBody
import com.medical.clinic.staff.R
import com.medical.clinic.staff.data.api.ApiService
import com.medical.clinic.staff.data.local.ChatStorageManager
import com.medical.clinic.staff.data.local.SessionManager
import com.medical.clinic.staff.data.models.SendMessageRequest
import com.medical.clinic.staff.ui.utils.ChatFilterUtils
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class ChatActivity : AppCompatActivity() {

    @Inject
    lateinit var apiService: ApiService

    @Inject
    lateinit var sessionManager: SessionManager

    private lateinit var btnBack: ImageButton
    private lateinit var tvAvatarInitials: TextView
    private lateinit var tvChatTitle: TextView
    private lateinit var tvChatSubtitle: TextView
    private lateinit var tvRetentionNotice: TextView
    private lateinit var layoutFilterWarning: LinearLayout
    private lateinit var tvFilterWarning: TextView
    private lateinit var rvMessages: RecyclerView
    private lateinit var pbLoading: ProgressBar
    private lateinit var tvEmptyState: TextView
    private lateinit var etMessage: EditText
    private lateinit var btnSend: FrameLayout

    private lateinit var adapter: ChatMessagesAdapter
    private var conversationId: Int = 0
    private var patientName: String = "المريض"

    private var pollingJob: Job? = null
    private var isSending: Boolean = false

    private val attachmentPicker = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) uploadAttachment(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_chat)

        extractIntentData()
        initViews()
        setupRecyclerView()
        setupListeners()
        loadLocalCache()
        loadMessages(initial = true)
    }

    private fun loadLocalCache() {
        if (conversationId <= 0) return
        val cached = ChatStorageManager.getMessages(this, conversationId)
        if (cached.isNotEmpty()) {
            adapter.setMessages(cached)
            tvEmptyState.visibility = View.GONE
            rvMessages.scrollToPosition(cached.size - 1)
        }
    }

    private fun extractIntentData() {
        conversationId = intent.getIntExtra(EXTRA_CONVERSATION_ID, 0)
        patientName = intent.getStringExtra(EXTRA_PATIENT_NAME) ?: "المريض"
    }

    private fun initViews() {
        btnBack = findViewById(R.id.btnBack)
        val btnVideoCall = findViewById<ImageButton>(R.id.btnVideoCall)
        if (sessionManager.isDoctor()) {
            btnVideoCall?.visibility = View.VISIBLE
            btnVideoCall?.setOnClickListener {
                val room = if (conversationId > 0) "conv-$conversationId" else "general"
                VideoConsultationActivity.start(this, room, patientName)
            }
        } else {
            btnVideoCall?.visibility = View.GONE
        }
        tvAvatarInitials = findViewById(R.id.tvAvatarInitials)
        tvChatTitle = findViewById(R.id.tvChatTitle)
        tvChatSubtitle = findViewById(R.id.tvChatSubtitle)
        tvRetentionNotice = findViewById(R.id.tvRetentionNotice)
        layoutFilterWarning = findViewById(R.id.layoutFilterWarning)
        tvFilterWarning = findViewById(R.id.tvFilterWarning)
        rvMessages = findViewById(R.id.rvMessages)
        pbLoading = findViewById(R.id.pbLoading)
        tvEmptyState = findViewById(R.id.tvEmptyState)
        etMessage = findViewById(R.id.etMessage)
        btnSend = findViewById(R.id.btnSend)

        tvChatTitle.text = patientName
        tvChatSubtitle.text = "محادثة فورية مع المريض"
        val initial = if (patientName.isNotBlank()) patientName.trim().first().toString() else "م"
        tvAvatarInitials.text = initial
    }

    private fun setupRecyclerView() {
        adapter = ChatMessagesAdapter(
            patientName = patientName,
            authTokenProvider = { sessionManager.getToken() }
        )
        val layoutManager = LinearLayoutManager(this)
        layoutManager.stackFromEnd = true
        rvMessages.layoutManager = layoutManager
        rvMessages.adapter = adapter
    }

    private fun setupListeners() {
        btnBack.setOnClickListener { finish() }

        // فحص فوري ومباشر أثناء كتابة الرسالة
        etMessage.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val text = s?.toString()?.trim() ?: ""
                if (text.isEmpty()) {
                    layoutFilterWarning.visibility = View.GONE
                    return
                }

                val filterResult = ChatFilterUtils.validateMessage(text)
                if (!filterResult.isValid) {
                    val forbiddenWordsStr = if (filterResult.detectedWords.isNotEmpty()) {
                        " (" + filterResult.detectedWords.joinToString(", ") + ")"
                    } else ""
                    tvFilterWarning.text = (filterResult.reason ?: "محتوى غير مسموح") + forbiddenWordsStr
                    layoutFilterWarning.visibility = View.VISIBLE
                } else {
                    layoutFilterWarning.visibility = View.GONE
                }
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        btnSend.setOnClickListener {
            handleSendMessage()
        }

        findViewById<ImageButton>(R.id.btnAttach)?.setOnClickListener {
            if (conversationId <= 0) {
                Toast.makeText(this, "رقم المحادثة غير صالح", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            attachmentPicker.launch(arrayOf("image/*", "application/pdf"))
        }
    }

    private fun compressImageBytes(raw: ByteArray, maxDim: Int = 1280, quality: Int = 72): ByteArray {
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeByteArray(raw, 0, raw.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw IllegalStateException("الملف المختار ليس صورة صالحة")
        }
        var sample = 1
        while (bounds.outWidth / sample > maxDim * 2 || bounds.outHeight / sample > maxDim * 2) {
            sample *= 2
        }
        val decodeOpts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
        val bmp = android.graphics.BitmapFactory.decodeByteArray(raw, 0, raw.size, decodeOpts)
            ?: throw IllegalStateException("تعذر معالجة الصورة")
        val ratio = minOf(1f, maxDim.toFloat() / maxOf(bmp.width, bmp.height).toFloat())
        val scaled = if (ratio < 1f) {
            android.graphics.Bitmap.createScaledBitmap(
                bmp,
                (bmp.width * ratio).toInt().coerceAtLeast(1),
                (bmp.height * ratio).toInt().coerceAtLeast(1),
                true
            )
        } else bmp
        val out = java.io.ByteArrayOutputStream()
        scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, quality, out)
        if (scaled !== bmp) scaled.recycle()
        bmp.recycle()
        return out.toByteArray()
    }

    private fun uploadAttachment(uri: android.net.Uri) {
        if (isSending || conversationId <= 0) return
        val mime = contentResolver.getType(uri) ?: "application/octet-stream"
        val allowed = mime.startsWith("image/") || mime == "application/pdf"
        if (!allowed) {
            Toast.makeText(this, "يُسمح فقط بالصور وملفات PDF", Toast.LENGTH_SHORT).show()
            return
        }
        isSending = true
        pbLoading.visibility = View.VISIBLE
        Toast.makeText(this, "جاري ضغط ورفع المرفق...", Toast.LENGTH_SHORT).show()

        lifecycleScope.launch {
            try {
                val rawBytes = contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: throw IllegalStateException("تعذر قراءة الملف")
                val finalBytes: ByteArray
                val finalMime: String
                val ext: String
                if (mime == "application/pdf") {
                    if (rawBytes.size < 5 || String(rawBytes, 0, 5, Charsets.US_ASCII) != "%PDF-") {
                        throw IllegalStateException("ملف PDF غير صالح")
                    }
                    if (rawBytes.size > 10 * 1024 * 1024) {
                        throw IllegalStateException("الحد الأقصى لحجم ملف PDF هو 10 ميجابايت")
                    }
                    finalBytes = rawBytes
                    finalMime = "application/pdf"
                    ext = "pdf"
                } else {
                    finalBytes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                        compressImageBytes(rawBytes, 1280, 72)
                    }
                    finalMime = "image/jpeg"
                    ext = "jpg"
                }
                val fileName = "attachment_${System.currentTimeMillis()}.$ext"
                val reqBody = finalBytes.toRequestBody(finalMime.toMediaTypeOrNull())
                val part = okhttp3.MultipartBody.Part.createFormData("file", fileName, reqBody)
                val captionText = etMessage.text?.toString()?.trim().orEmpty()
                val captionBody = if (captionText.isNotEmpty()) {
                    captionText.toRequestBody("text/plain".toMediaTypeOrNull())
                } else null

                val response = apiService.uploadChatAttachment(conversationId, part, captionBody)
                if (response.isSuccessful && response.body()?.success == true && response.body()?.data != null) {
                    val sent = response.body()!!.data!!
                    etMessage.setText("")
                    adapter.addMessage(sent)
                    ChatStorageManager.saveMessages(this@ChatActivity, conversationId, listOf(sent))
                    tvEmptyState.visibility = View.GONE
                    rvMessages.scrollToPosition(adapter.itemCount - 1)
                } else {
                    val msg = response.body()?.message ?: "تعذر رفع المرفق"
                    Toast.makeText(this@ChatActivity, msg, Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                Toast.makeText(this@ChatActivity, e.message ?: "تعذر رفع المرفق", Toast.LENGTH_LONG).show()
            } finally {
                isSending = false
                pbLoading.visibility = View.GONE
            }
        }
    }

    private fun loadMessages(initial: Boolean = false) {
        if (conversationId == 0) {
            Toast.makeText(this, "رقم المحادثة غير صالح", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        if (initial) pbLoading.visibility = View.VISIBLE

        lifecycleScope.launch {
            try {
                val response = apiService.getMessages(conversationId)
                if (initial) pbLoading.visibility = View.GONE

                if (response.isSuccessful && response.body()?.success == true) {
                    val list = response.body()?.data ?: emptyList()
                    ChatStorageManager.saveMessages(this@ChatActivity, conversationId, list)
                    val filtered = ChatStorageManager.getMessages(this@ChatActivity, conversationId)
                    showRetentionNotice()
                    adapter.setMessages(filtered)
                    if (adapter.itemCount == 0) {
                        tvEmptyState.visibility = View.VISIBLE
                    } else {
                        tvEmptyState.visibility = View.GONE
                        if (initial) {
                            rvMessages.scrollToPosition(filtered.size - 1)
                        }
                    }
                }
            } catch (e: Exception) {
                if (initial) pbLoading.visibility = View.GONE
            }
        }
    }

    private fun startPolling() {
        pollingJob?.cancel()
        pollingJob = lifecycleScope.launch {
            while (isActive) {
                delay(3500)
                try {
                    adapter.removeExpiredMessages()
                    tvEmptyState.visibility = if (adapter.itemCount == 0) View.VISIBLE else View.GONE
                    val response = apiService.getMessages(conversationId)
                    if (response.isSuccessful && response.body()?.success == true) {
                        val list = response.body()?.data ?: emptyList()
                        ChatStorageManager.saveMessages(this@ChatActivity, conversationId, list)
                        val filtered = ChatStorageManager.getMessages(this@ChatActivity, conversationId)
                        showRetentionNotice()
                        adapter.setMessages(filtered)
                        tvEmptyState.visibility = if (adapter.itemCount == 0) View.VISIBLE else View.GONE
                    }
                } catch (ignored: Exception) {}
            }
        }
    }

    private fun showRetentionNotice() {
        val hours = ChatStorageManager.getRetentionHours(this)
        val txt = ChatStorageManager.getRetentionDisplayText(hours)
        tvRetentionNotice.text = "🔒 محادثة طبية مشفرة ومحمية بالكامل • $txt"
    }

    private fun handleSendMessage() {
        if (isSending) return

        val text = etMessage.text.toString().trim()
        if (text.isEmpty()) return

        // 1. الفحص الصارم للدردشة في التطبيق
        val filterResult = ChatFilterUtils.validateMessage(text)
        if (!filterResult.isValid) {
            val forbidden = if (filterResult.detectedWords.isNotEmpty()) {
                "\nالكلمات المكتشفة: " + filterResult.detectedWords.joinToString(", ")
            } else ""

            AlertDialog.Builder(this)
                .setTitle("⚠️ تنبيه أمني للرسائل")
                .setMessage((filterResult.reason ?: "الرسالة تحتوي على أرقام أو محتوى محظور") + forbidden + "\n\nيُمنع استخدام الأرقام الرقمية أو كتابة الأعداد بالحروف أو مشاركة وسائل التواصل لحماية بياناتك والالتزام بسياسة المنصة.")
                .setPositiveButton("حسناً", null)
                .show()
            return
        }

        isSending = true
        btnSend.isEnabled = false
        btnSend.alpha = 0.5f

        lifecycleScope.launch {
            try {
                val res = apiService.sendMessage(conversationId, SendMessageRequest(text))
                if (res.isSuccessful && res.body()?.success == true && res.body()?.data != null) {
                    etMessage.setText("")
                    val sentMsg = res.body()!!.data!!
                    ChatStorageManager.addMessage(this@ChatActivity, conversationId, sentMsg)
                    adapter.addMessage(sentMsg)
                    tvEmptyState.visibility = View.GONE
                    rvMessages.smoothScrollToPosition(adapter.itemCount - 1)
                } else {
                    val errorMsg = res.body()?.message ?: "تعذر إرسال الرسالة"
                    Toast.makeText(this@ChatActivity, "⚠️ $errorMsg", Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                Toast.makeText(this@ChatActivity, "⚠️ خطأ في الإرسال: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
            } finally {
                isSending = false
                btnSend.isEnabled = true
                btnSend.alpha = 1.0f
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (conversationId > 0 && pollingJob?.isActive != true) {
            startPolling()
        }
    }

    override fun onPause() {
        super.onPause()
        pollingJob?.cancel()
    }

    override fun onDestroy() {
        super.onDestroy()
        pollingJob?.cancel()
    }

    companion object {
        const val EXTRA_CONVERSATION_ID = "extra_conversation_id"
        const val EXTRA_PATIENT_NAME = "extra_patient_name"

        fun start(context: Context, conversationId: Int, patientName: String) {
            val intent = Intent(context, ChatActivity::class.java).apply {
                putExtra(EXTRA_CONVERSATION_ID, conversationId)
                putExtra(EXTRA_PATIENT_NAME, patientName)
            }
            context.startActivity(intent)
        }
    }
}
