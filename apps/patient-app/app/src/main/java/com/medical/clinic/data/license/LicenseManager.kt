package com.medical.clinic.data.license

import android.content.Context
import android.provider.Settings
import android.util.Base64
import com.google.gson.Gson
import com.google.gson.JsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer
import java.util.UUID
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

data class License(val payload: JsonObject, val signature: String)

data class CreateOrderResult(val orderId: String, val approveUrl: String, val status: String?)
data class CaptureResult(val paid: Boolean, val license: License?)

@Singleton
class LicenseManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val gson = Gson()
    private val prefs = context.getSharedPreferences("netcat_license", Context.MODE_PRIVATE)

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
        .writeTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    fun getStableDeviceId(context: Context): String {
        val existing = prefs.getString("device_id", null)
        if (!existing.isNullOrBlank()) return existing
        val androidId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        val id = if (!androidId.isNullOrBlank()) androidId else UUID.randomUUID().toString()
        prefs.edit().putString("device_id", id).apply()
        return id
    }

    fun createPayPalOrder(planId: String, currency: String = "USD"): CreateOrderResult {
        val body = gson.toJson(mapOf("planId" to planId, "currency" to currency))
        val request = Request.Builder()
            .url("https://netcat.mjyblwan0.workers.dev/create-order")
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IllegalStateException("HTTP ${response.code}")
            val json = gson.fromJson(response.body?.string(), JsonObject::class.java)
            val id = json.get("id")?.asString ?: json.get("orderId")?.asString
                ?: throw IllegalStateException("orderId missing")
            val approveUrl = json.get("approveUrl")?.asString ?: json.get("approve_url")?.asString
                ?: throw IllegalStateException("approveUrl missing")
            val status = json.get("status")?.asString
            return CreateOrderResult(id, approveUrl, status)
        }
    }

    fun capturePayPalOrderAndFetchLicense(orderId: String, deviceId: String, planId: String): CaptureResult {
        val body = gson.toJson(mapOf("orderId" to orderId, "deviceId" to deviceId, "planId" to planId))
        val request = Request.Builder()
            .url("https://netcat.mjyblwan0.workers.dev/capture-order")
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IllegalStateException("HTTP ${response.code}")
            val json = gson.fromJson(response.body?.string(), JsonObject::class.java)
            val paid = json.get("paid")?.asBoolean == true
            val licenseEl = json.get("license")
            val license = if (licenseEl != null && licenseEl.isJsonObject) gson.fromJson(licenseEl, License::class.java) else null
            if (paid && license != null) {
                saveLicenseLocally(gson.toJson(license))
            }
            return CaptureResult(paid, license)
        }
    }

    fun saveLicenseLocally(licenseJson: String) {
        prefs.edit().putString("license_json", licenseJson).apply()
    }

    fun loadLicenseLocally(): License? {
        val raw = prefs.getString("license_json", null) ?: return null
        return try {
            gson.fromJson(raw, License::class.java)
        } catch (e: Exception) {
            null
        }
    }

    fun clearLicenseLocally() {
        prefs.edit().remove("license_json").remove("pending_order_id").remove("pending_plan_id").apply()
    }

    fun savePendingOrder(orderId: String, planId: String) {
        prefs.edit().putString("pending_order_id", orderId).putString("pending_plan_id", planId).apply()
    }

    fun getPendingOrderId(): String? = prefs.getString("pending_order_id", null)
    fun getPendingPlanId(): String? = prefs.getString("pending_plan_id", null)

    fun verifyLicenseOffline(license: License, expectedDeviceId: String, publicKeyBase64: String): Boolean {
        return try {
            val payloadJson = license.payload.toString()
            val sigBytes = Base64.decode(license.signature, Base64.DEFAULT)
            val pubBytes = Base64.decode(publicKeyBase64, Base64.DEFAULT)
            val pubKey = Ed25519PublicKeyParameters(pubBytes, 0)
            val verifier = Ed25519Signer()
            verifier.init(false, pubKey)
            val data = payloadJson.toByteArray(Charsets.UTF_8)
            verifier.update(data, 0, data.size)
            if (!verifier.verifySignature(sigBytes)) return false

            if (license.payload.get("app")?.asString != "netcat") return false
            if (license.payload.get("deviceId")?.asString != expectedDeviceId) return false

            val planId = license.payload.get("planId")?.asString ?: return false
            if (planId == "basic") {
                val issuedMs = parseIssuedAt(license.payload.get("issuedAt")) ?: return false
                val expiry = issuedMs + 365L * 24 * 60 * 60 * 1000
                if (System.currentTimeMillis() > expiry) return false
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    fun isPlanActive(requiredPlan: String): Boolean {
        val license = loadLicenseLocally() ?: return false
        val deviceId = getStableDeviceId(context)
        if (!verifyLicenseOffline(license, deviceId, PUBLIC_KEY)) return false
        val planId = license.payload.get("planId")?.asString ?: return false
        if (requiredPlan == "basic" && planId == "basic") {
            val issuedMs = parseIssuedAt(license.payload.get("issuedAt")) ?: return false
            val expiry = issuedMs + 365L * 24 * 60 * 60 * 1000
            if (System.currentTimeMillis() > expiry) return false
        }
        return when (requiredPlan) {
            "pro" -> planId == "pro"
            "basic" -> planId == "basic" || planId == "pro"
            else -> false
        }
    }

    private fun parseIssuedAt(value: com.google.gson.JsonElement?): Long? {
        if (value == null || value.isJsonNull) return null
        if (value.isJsonPrimitive) {
            val prim = value.asJsonPrimitive
            if (prim.isNumber) {
                val raw = prim.asLong
                return if (raw < 1_000_000_000_000L) raw * 1000L else raw
            }
            if (prim.isString) {
                val str = prim.asString.trim()
                str.toLongOrNull()?.let { raw ->
                    return if (raw < 1_000_000_000_000L) raw * 1000L else raw
                }
                val patterns = listOf(
                    "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
                    "yyyy-MM-dd'T'HH:mm:ss'Z'",
                    "yyyy-MM-dd HH:mm:ss",
                    "yyyy-MM-dd"
                )
                for (p in patterns) {
                    try {
                        val sdf = java.text.SimpleDateFormat(p, java.util.Locale.US)
                        sdf.timeZone = java.util.TimeZone.getTimeZone("UTC")
                        val date = sdf.parse(str)
                        if (date != null) return date.time
                    } catch (e: Exception) {
                    }
                }
            }
        }
        return null
    }

    companion object {
        const val PUBLIC_KEY = "m/wjOUkMN5yc0x1FtzHZ51eVeRF6H8vNSBtJ3TwEArU="
    }
}
