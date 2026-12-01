package com.medical.clinic.ui.license

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.medical.clinic.R
import com.medical.clinic.data.license.LicenseManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@AndroidEntryPoint
class UpgradeLicenseActivity : AppCompatActivity() {

    @Inject lateinit var licenseManager: LicenseManager

    private lateinit var tvLicenseStatus: TextView
    private lateinit var tvLicenseMessage: TextView
    private lateinit var progress: ProgressBar
    private lateinit var btnBuyBasic: MaterialButton
    private lateinit var btnBuyPro: MaterialButton
    private lateinit var btnVerify: MaterialButton

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_upgrade_license)

        tvLicenseStatus = findViewById(R.id.tvLicenseStatus)
        tvLicenseMessage = findViewById(R.id.tvLicenseMessage)
        progress = findViewById(R.id.progressLicense)
        btnBuyBasic = findViewById(R.id.btnBuyBasic)
        btnBuyPro = findViewById(R.id.btnBuyPro)
        btnVerify = findViewById(R.id.btnVerifyLicense)

        updateStatus()

        btnBuyBasic.setOnClickListener { startPurchase("basic") }
        btnBuyPro.setOnClickListener { startPurchase("pro") }
        btnVerify.setOnClickListener { verifyPurchase() }
    }

    private fun updateStatus() {
        val pro = licenseManager.isPlanActive("pro")
        val basic = licenseManager.isPlanActive("basic")
        tvLicenseStatus.text = when {
            pro -> "الترخيص الحالي: Pro (مدى الحياة)"
            basic -> "الترخيص الحالي: Basic (ساري)"
            else -> "لا يوجد ترخيص نشط"
        }
    }

    private fun startPurchase(planId: String) {
        setBusy(true, "جارٍ إنشاء طلب PayPal...")
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val order = licenseManager.createPayPalOrder(planId, "USD")
                licenseManager.savePendingOrder(order.orderId, planId)
                withContext(Dispatchers.Main) {
                    setBusy(false, "افتح صفحة PayPal وأكمل الدفع، ثم اضغط «تم التحقق».")
                    try {
                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(order.approveUrl)))
                    } catch (e: Exception) {
                        Toast.makeText(this@UpgradeLicenseActivity, "تعذر فتح المتصفح", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    setBusy(false, "فشل إنشاء الطلب: ${e.message}")
                }
            }
        }
    }

    private fun verifyPurchase() {
        val orderId = licenseManager.getPendingOrderId()
        val planId = licenseManager.getPendingPlanId()
        if (orderId.isNullOrBlank() || planId.isNullOrBlank()) {
            Toast.makeText(this, "لا يوجد طلب معلّق", Toast.LENGTH_SHORT).show()
            return
        }
        val deviceId = licenseManager.getStableDeviceId(this)
        setBusy(true, "جارٍ التحقق من الدفع...")
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val result = licenseManager.capturePayPalOrderAndFetchLicense(orderId, deviceId, planId)
                withContext(Dispatchers.Main) {
                    setBusy(false, if (result.paid) "تم التفعيل بنجاح" else "لم يتم الدفع")
                    updateStatus()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    setBusy(false, "فشل التحقق: ${e.message}")
                }
            }
        }
    }

    private fun setBusy(busy: Boolean, message: String) {
        progress.visibility = if (busy) View.VISIBLE else View.GONE
        btnBuyBasic.isEnabled = !busy
        btnBuyPro.isEnabled = !busy
        btnVerify.isEnabled = !busy
        tvLicenseMessage.text = message
    }
}
