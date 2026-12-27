package com.medical.clinic.staff.utils

import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * Converts raw network/server exceptions into clear, human-friendly Arabic messages.
 */
object ArabicErrorFormatter {

    fun format(throwable: Throwable?, fallback: String = "تعذر إتمام العملية، حاول مرة أخرى"): String {
        if (throwable == null) return fallback
        return when (throwable) {
            is UnknownHostException -> "لا يوجد اتصال بالإنترنت، يرجى التحقق من الشبكة"
            is SocketTimeoutException -> "الاتصال بطيء جداً، يرجى المحاولة مرة أخرى"
            is ConnectException -> "تعذر الاتصال بالخادم، تحقق من الإنترنت"
            is IOException -> "مشكلة في الاتصال بالإنترنت، حاول مجدداً"
            else -> {
                val msg = throwable.message.orEmpty().trim()
                if (msg.isNotBlank() && msg.any { it in '\u0600'..'\u06FF' }) msg else fallback
            }
        }
    }

    fun formatHttpCode(code: Int, serverMessage: String? = null): String {
        if (!serverMessage.isNullOrBlank() && serverMessage.any { it in '\u0600'..'\u06FF' }) {
            return serverMessage
        }
        return when (code) {
            401 -> "انتهت صلاحية الجلسة، يرجى تسجيل الدخول مجدداً"
            403 -> "حسابك قيد المراجعة والاعتماد من قبل الإدارة"
            404 -> "البيانات المطلوبة غير موجودة"
            429 -> "طلبات كثيرة جداً، انتظر لحظة ثم حاول مجدداً"
            in 500..599 -> "الخادم يواجه مشكلة مؤقتة، حاول بعد قليل"
            else -> "تعذر إتمام الطلب، يرجى المحاولة مجدداً"
        }
    }
}
