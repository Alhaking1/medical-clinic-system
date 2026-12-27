package com.medical.clinic.staff.ui.chat

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.View
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.medical.clinic.staff.R

/**
 * In-app encrypted video consultation screen powered by Jitsi Meet (WebRTC).
 */
class VideoConsultationActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var pbLoading: ProgressBar
    private var roomUrl: String = ""

    private val permissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val granted = result[Manifest.permission.CAMERA] == true ||
            result[Manifest.permission.RECORD_AUDIO] == true
        if (granted) {
            loadRoom()
        } else {
            Toast.makeText(this, "يرجى السماح بالكاميرا والميكروفون لبدء المكالمة", Toast.LENGTH_LONG).show()
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_video_consultation)

        val title = intent.getStringExtra(EXTRA_TITLE) ?: "استشارة مرئية"
        val roomId = intent.getStringExtra(EXTRA_ROOM_ID) ?: "general"
        val safeRoom = "tabeebak-${roomId.replace(Regex("[^a-zA-Z0-9_-]"), "")}"
        val encodedTitle = android.net.Uri.encode(title)
        // meet.ffmuc.net is a public Jitsi instance with NO login required — joins straight into the call
        roomUrl = "https://meet.ffmuc.net/$safeRoom#config.prejoinPageEnabled=false&config.prejoinConfig.enabled=false&config.startWithAudioMuted=false&config.disableDeepLinking=true&config.requireDisplayName=false&userInfo.displayName=$encodedTitle"

        findViewById<TextView>(R.id.tvVideoTitle).text = title
        findViewById<MaterialButton>(R.id.btnEndVideoCall).setOnClickListener {
            finish()
        }
        webView = findViewById(R.id.webViewVideo)
        pbLoading = findViewById(R.id.pbVideoLoading)

        setupWebView()
        ensurePermissionsAndLoad()
    }

    private fun ensurePermissionsAndLoad() {
        val camOk = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val micOk = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (camOk && micOk) {
            loadRoom()
        } else {
            permissionsLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            cacheMode = WebSettings.LOAD_DEFAULT
            userAgentString = "$userAgentString TabeebakStaffApp/2.4"
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val url = request?.url?.toString().orEmpty()
                return !(url.startsWith("https://meet.ffmuc.net") || url.startsWith("about:"))
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                pbLoading.visibility = View.GONE
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onPermissionRequest(request: PermissionRequest?) {
                runOnUiThread {
                    request?.grant(request.resources)
                }
            }
        }
    }

    private fun loadRoom() {
        pbLoading.visibility = View.VISIBLE
        webView.loadUrl(roomUrl)
    }

    override fun onDestroy() {
        webView.stopLoading()
        webView.loadUrl("about:blank")
        webView.destroy()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_ROOM_ID = "extra_room_id"
        const val EXTRA_TITLE = "extra_title"

        fun start(context: Context, roomId: String, title: String) {
            val intent = Intent(context, VideoConsultationActivity::class.java).apply {
                putExtra(EXTRA_ROOM_ID, roomId)
                putExtra(EXTRA_TITLE, title)
            }
            context.startActivity(intent)
        }
    }
}
