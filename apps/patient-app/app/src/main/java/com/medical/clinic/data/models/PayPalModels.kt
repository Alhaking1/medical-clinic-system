package com.medical.clinic.data.models

import com.google.gson.annotations.SerializedName

data class CreateOrderRequest(
    @SerializedName("planId") val planId: String,
    @SerializedName("currency") val currency: String = "USD"
)

data class CreateOrderResponse(
    @SerializedName("id") val id: String? = null,
    @SerializedName("status") val status: String? = null,
    @SerializedName("approveUrl") val approveUrl: String? = null,
    @SerializedName("message") val message: String? = null
)

data class CaptureOrderRequest(
    @SerializedName("orderId") val orderId: String,
    @SerializedName("deviceId") val deviceId: String,
    @SerializedName("planId") val planId: String
)

data class CaptureOrderResponse(
    @SerializedName("paid") val paid: Boolean = false,
    @SerializedName("license") val license: LicenseData? = null,
    @SerializedName("message") val message: String? = null
)

data class LicenseData(
    @SerializedName("payload") val payload: Map<String, Any>? = null,
    @SerializedName("signature") val signature: String? = null
)