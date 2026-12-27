package com.medical.clinic.staff.utils

import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.medical.clinic.staff.BuildConfig
import com.medical.clinic.staff.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Checks GitHub Releases and Google Play Store for newer app versions.
 * Downloads APK updates inside the app with live progress and launches the Android installer automatically.
 */
object AppUpdateChecker {

    private const val GITHUB_REPO = "Alhaking1/medical-clinic-system"
    private const val GITHUB_LATEST_URL = "https://api.github.com/repos/$GITHUB_REPO/releases/latest"
    private const val APK_MATCH_KEYWORD = "staff"
    private const val PREFS_NAME = "app_update_prefs"
    private const val KEY_DISMISSED_VERSION = "dismissed_version"
    private const val KEY_DISMISSED_AT = "dismissed_at"
    private const val SNOOZE_MS = 12L * 60L * 60L * 1000L

    private var checkedThisSession = false

    data class UpdateInfo(
        val version: String,
        val notes: String,
        val downloadUrl: String,
        val sourceLabel: String,
        val isPlayStore: Boolean,
        val isDirectApk: Boolean
    )

    fun checkForUpdates(activity: AppCompatActivity, force: Boolean = false) {
        if (checkedThisSession && !force) return
        checkedThisSession = true

        val currentVersion = BuildConfig.VERSION_NAME
        val packageName = activity.packageName

        activity.lifecycleScope.launch {
            val update = withContext(Dispatchers.IO) {
                checkPlayStore(packageName, currentVersion)
                    ?: checkGitHubReleases(currentVersion)
            } ?: return@launch

            if (!force && isSnoozed(activity, update.version)) return@launch
            if (activity.isFinishing || activity.isDestroyed) return@launch

            showUpdateDialog(activity, update)
        }
    }

    private fun checkGitHubReleases(currentVersion: String): UpdateInfo? {
        return try {
            val conn = (URL(GITHUB_LATEST_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                requestMethod = "GET"
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Tabeebak-Staff-Android")
            }
            if (conn.responseCode !in 200..299) {
                conn.disconnect()
                return null
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()

            val json = JSONObject(body)
            val tagName = json.optString("tag_name", "").trim()
            val remoteVersion = tagName.removePrefix("v").removePrefix("V").trim()
            if (remoteVersion.isBlank() || !isNewerVersion(remoteVersion, currentVersion)) {
                return null
            }

            val rawNotes = json.optString("body", "")
                .lineSequence()
                .map { it.trim().removePrefix("-").removePrefix("*").removePrefix("#").trim() }
                .firstOrNull { it.isNotBlank() }
                .orEmpty()
                .take(90)

            var downloadUrl = json.optString("html_url", "https://github.com/$GITHUB_REPO/releases/latest")
            var isDirectApk = false
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name", "").lowercase()
                    val url = asset.optString("browser_download_url", "")
                    if (name.endsWith(".apk") && name.contains(APK_MATCH_KEYWORD) && url.isNotBlank()) {
                        downloadUrl = url
                        isDirectApk = true
                        break
                    }
                }
            }

            UpdateInfo(
                version = remoteVersion,
                notes = rawNotes.ifBlank { "يتوفر إصدار جديد بتحسينات وأداء أسرع لتجربة أفضل." },
                downloadUrl = downloadUrl,
                sourceLabel = "GitHub",
                isPlayStore = false,
                isDirectApk = isDirectApk
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun checkPlayStore(packageName: String, currentVersion: String): UpdateInfo? {
        return try {
            val playUrl = "https://play.google.com/store/apps/details?id=$packageName&hl=ar"
            val conn = (URL(playUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 4500
                readTimeout = 4500
                requestMethod = "GET"
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36")
            }
            if (conn.responseCode !in 200..299) {
                conn.disconnect()
                return null
            }
            val html = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()

            val regex = Regex("""\[\[\["(\d+\.\d+(?:\.\d+)*)"\]\]""")
            val remoteVersion = regex.find(html)?.groupValues?.getOrNull(1)?.trim() ?: return null
            if (!isNewerVersion(remoteVersion, currentVersion)) return null

            UpdateInfo(
                version = remoteVersion,
                notes = "يتوفر إصدار جديد على متجر Google Play بتحسينات وأداء أسرع.",
                downloadUrl = "market://details?id=$packageName",
                sourceLabel = "متجر بلاي",
                isPlayStore = true,
                isDirectApk = false
            )
        } catch (_: Exception) {
            null
        }
    }

    fun isNewerVersion(remote: String, local: String): Boolean {
        val rParts = remote.split(".").mapNotNull { it.filter(Char::isDigit).toIntOrNull() }
        val lParts = local.split(".").mapNotNull { it.filter(Char::isDigit).toIntOrNull() }
        if (rParts.isEmpty() || lParts.isEmpty()) return false
        val maxLen = maxOf(rParts.size, lParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val l = lParts.getOrElse(i) { 0 }
            if (r > l) return true
            if (r < l) return false
        }
        return false
    }

    private fun isSnoozed(context: Context, version: String): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val dismissedVersion = prefs.getString(KEY_DISMISSED_VERSION, null)
        val dismissedAt = prefs.getLong(KEY_DISMISSED_AT, 0L)
        return dismissedVersion == version && (System.currentTimeMillis() - dismissedAt) < SNOOZE_MS
    }

    private fun snoozeVersion(context: Context, version: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_DISMISSED_VERSION, version)
            .putLong(KEY_DISMISSED_AT, System.currentTimeMillis())
            .apply()
    }

    private fun showUpdateDialog(activity: AppCompatActivity, info: UpdateInfo) {
        val dialog = Dialog(activity)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val view = LayoutInflater.from(activity).inflate(R.layout.dialog_app_update, null)
        dialog.setContentView(view)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            val width = (activity.resources.displayMetrics.widthPixels * 0.86).toInt()
            setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        dialog.setCancelable(true)

        val tvVersion = view.findViewById<TextView>(R.id.tvUpdateVersion)
        val tvMessage = view.findViewById<TextView>(R.id.tvUpdateMessage)
        val llProgress = view.findViewById<LinearLayout>(R.id.llUpdateProgress)
        val progressBar = view.findViewById<ProgressBar>(R.id.progressUpdateDownload)
        val tvProgress = view.findViewById<TextView>(R.id.tvUpdateProgress)
        val btnUpdate = view.findViewById<MaterialButton>(R.id.btnUpdateNow)
        val btnLater = view.findViewById<MaterialButton>(R.id.btnUpdateLater)

        tvVersion.text = "الإصدار ${info.version} • ${info.sourceLabel}"
        tvMessage.text = info.notes

        btnUpdate.setOnClickListener {
            if (info.isDirectApk) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !activity.packageManager.canRequestPackageInstalls()) {
                    Toast.makeText(activity, "يرجى السماح بتثبيت التحديثات ثم اضغط تحديث مجدداً", Toast.LENGTH_LONG).show()
                    try {
                        val settingsIntent = Intent(
                            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:${activity.packageName}")
                        )
                        activity.startActivity(settingsIntent)
                    } catch (_: Exception) {}
                    return@setOnClickListener
                }
                startInAppDownloadAndInstall(
                    activity, info, dialog, llProgress, progressBar, tvProgress, btnUpdate, btnLater
                )
            } else {
                dialog.dismiss()
                openExternalUpdateUrl(activity, info)
            }
        }

        btnLater.setOnClickListener {
            snoozeVersion(activity, info.version)
            dialog.dismiss()
        }

        dialog.show()
    }

    private fun startInAppDownloadAndInstall(
        activity: AppCompatActivity,
        info: UpdateInfo,
        dialog: Dialog,
        llProgress: LinearLayout,
        progressBar: ProgressBar,
        tvProgress: TextView,
        btnUpdate: MaterialButton,
        btnLater: MaterialButton
    ) {
        dialog.setCancelable(false)
        btnUpdate.isEnabled = false
        btnUpdate.text = "جاري التحديث..."
        btnLater.isEnabled = false
        llProgress.visibility = View.VISIBLE
        progressBar.progress = 0
        tvProgress.text = "جاري التحميل... 0%"

        activity.lifecycleScope.launch {
            val apkFile = withContext(Dispatchers.IO) {
                try {
                    val updatesDir = File(activity.cacheDir, "updates").apply { mkdirs() }
                    val target = File(updatesDir, "${APK_MATCH_KEYWORD}-update.apk")
                    if (target.exists()) target.delete()

                    val conn = (URL(info.downloadUrl).openConnection() as HttpURLConnection).apply {
                        instanceFollowRedirects = true
                        connectTimeout = 15000
                        readTimeout = 30000
                        setRequestProperty("User-Agent", "Tabeebak-Staff-Android")
                    }
                    if (conn.responseCode !in 200..299) {
                        conn.disconnect()
                        return@withContext null
                    }
                    val total = conn.contentLength.toLong()
                    var downloaded = 0L
                    var lastPercent = -1

                    conn.inputStream.use { input ->
                        FileOutputStream(target).use { output ->
                            val buf = ByteArray(8192)
                            while (true) {
                                val read = input.read(buf)
                                if (read == -1) break
                                output.write(buf, 0, read)
                                downloaded += read
                                if (total > 0) {
                                    val percent = ((downloaded * 100L) / total).toInt().coerceIn(0, 100)
                                    if (percent != lastPercent) {
                                        lastPercent = percent
                                        withContext(Dispatchers.Main) {
                                            progressBar.progress = percent
                                            tvProgress.text = "جاري التحميل... $percent%"
                                        }
                                    }
                                }
                            }
                            output.flush()
                        }
                    }
                    conn.disconnect()
                    if (target.exists() && target.length() > 100_000L) target else null
                } catch (_: Exception) {
                    null
                }
            }

            if (apkFile != null) {
                tvProgress.text = "تم التحميل، جاري فتح المثبّت..."
                dialog.dismiss()
                installApk(activity, apkFile)
            } else {
                dialog.setCancelable(true)
                btnUpdate.isEnabled = true
                btnUpdate.text = "إعادة المحاولة"
                btnLater.isEnabled = true
                tvProgress.text = "تعذر التحميل، تحقق من الإنترنت"
            }
        }
    }

    private fun installApk(context: Context, apkFile: File) {
        try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", apkFile)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(context, "تعذر فتح مثبّت التحديث", Toast.LENGTH_SHORT).show()
        }
    }

    private fun openExternalUpdateUrl(context: Context, info: UpdateInfo) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(info.downloadUrl)))
        } catch (_: Exception) {
            if (info.isPlayStore) {
                try {
                    val webUrl = "https://play.google.com/store/apps/details?id=${context.packageName}"
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(webUrl)))
                } catch (_: Exception) {}
            }
        }
    }
}
