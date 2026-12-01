package com.medical.clinic.data.api

import com.medical.clinic.data.models.CaptureOrderRequest
import com.medical.clinic.data.models.CaptureOrderResponse
import com.medical.clinic.data.models.CreateOrderRequest
import com.medical.clinic.data.models.CreateOrderResponse
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.POST

interface PayPalApiService {
    @POST("create-order")
    suspend fun createOrder(@Body request: CreateOrderRequest): Response<CreateOrderResponse>

    @POST("capture-order")
    suspend fun captureOrder(@Body request: CaptureOrderRequest): Response<CaptureOrderResponse>
}