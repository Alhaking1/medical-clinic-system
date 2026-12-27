package com.medical.clinic.staff.utils

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.crashlytics.FirebaseCrashlytics

/**
 * Safe wrapper around Firebase Crashlytics.
 * Automatically activates once google-services.json is placed in apps/staff-app/app/.
 */
object CrashReporter {

    @Volatile
    private var enabled = false

    fun init(context: Context) {
        enabled = try {
            val initialized = FirebaseApp.getApps(context).isNotEmpty()
            if (initialized) {
                FirebaseCrashlytics.getInstance().setCrashlyticsCollectionEnabled(true)
            }
            initialized
        } catch (_: Exception) {
            false
        }
    }

    fun setUser(userId: String?, role: String) {
        if (!enabled) return
        try {
            val crashlytics = FirebaseCrashlytics.getInstance()
            if (!userId.isNullOrBlank()) crashlytics.setUserId(userId)
            crashlytics.setCustomKey("app_role", role)
            crashlytics.setCustomKey("app_variant", "staff")
        } catch (_: Exception) {}
    }

    fun recordNonFatal(throwable: Throwable, contextTag: String? = null) {
        if (!enabled) return
        try {
            val crashlytics = FirebaseCrashlytics.getInstance()
            if (!contextTag.isNullOrBlank()) {
                crashlytics.log("[$contextTag] ${throwable.message.orEmpty()}")
            }
            crashlytics.recordException(throwable)
        } catch (_: Exception) {}
    }
}
