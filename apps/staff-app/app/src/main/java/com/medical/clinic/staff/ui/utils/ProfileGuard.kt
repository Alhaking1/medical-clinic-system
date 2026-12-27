package com.medical.clinic.staff.ui.utils

import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.TextView
import com.google.android.material.button.MaterialButton
import com.medical.clinic.staff.R
import com.medical.clinic.staff.data.local.SessionManager
import com.medical.clinic.staff.data.utils.Constants
import com.medical.clinic.staff.ui.auth.CompleteDoctorProfileActivity
import com.medical.clinic.staff.ui.auth.CompleteSecretaryProfileActivity

object ProfileGuard {

    fun checkOrPrompt(
        context: Context,
        sessionManager: SessionManager,
        onAllowed: () -> Unit
    ) {
        val user = sessionManager.getUser()
        if (sessionManager.isGuestMode() || sessionManager.mustCompleteProfile()) {
            val role = sessionManager.getRole() ?: Constants.ROLE_DOCTOR
            val isDoctor = role == Constants.ROLE_DOCTOR

            showCompactDialog(
                context = context,
                title = "إكمال الملف",
                message = "أكمل بياناتك للمتابعة",
                positiveText = "إكمال",
                negativeText = "لاحقاً",
                onPositive = {
                    val intent = if (isDoctor) {
                        Intent(context, CompleteDoctorProfileActivity::class.java).apply {
                            putExtra("is_guest", true)
                            putExtra(Constants.EXTRA_ROLE, Constants.ROLE_DOCTOR)
                        }
                    } else {
                        Intent(context, CompleteSecretaryProfileActivity::class.java).apply {
                            putExtra("is_guest", true)
                            putExtra(Constants.EXTRA_ROLE, Constants.ROLE_SECRETARY)
                        }
                    }
                    context.startActivity(intent)
                }
            )
        } else if (user?.status == Constants.STATUS_PENDING) {
            showCompactDialog(
                context = context,
                title = "قيد المراجعة",
                message = "حسابك بانتظار الاعتماد",
                positiveText = "حسناً",
                negativeText = null,
                onPositive = {}
            )
        } else {
            onAllowed()
        }
    }

    fun showCompactDialog(
        context: Context,
        title: String,
        message: String,
        positiveText: String,
        negativeText: String?,
        isDanger: Boolean = false,
        onNegative: (() -> Unit)? = null,
        onPositive: () -> Unit
    ) {
        val dialog = Dialog(context)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val view = LayoutInflater.from(context).inflate(R.layout.dialog_profile_guard, null)
        dialog.setContentView(view)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            val width = (context.resources.displayMetrics.widthPixels * 0.82f).toInt()
            setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT)
        }

        view.findViewById<TextView>(R.id.tvGuardTitle).text = title
        view.findViewById<TextView>(R.id.tvGuardMessage).text = message

        val btnPos = view.findViewById<MaterialButton>(R.id.btnGuardPositive)
        val btnNeg = view.findViewById<MaterialButton>(R.id.btnGuardNegative)

        if (isDanger) {
            btnPos.backgroundTintList = android.content.res.ColorStateList.valueOf(
                androidx.core.content.ContextCompat.getColor(context, R.color.brand_danger)
            )
        }

        btnPos.text = positiveText
        btnPos.setOnClickListener {
            dialog.dismiss()
            onPositive()
        }

        if (negativeText.isNullOrBlank()) {
            btnNeg.visibility = View.GONE
        } else {
            btnNeg.text = negativeText
            btnNeg.setOnClickListener {
                dialog.dismiss()
                onNegative?.invoke()
            }
        }

        dialog.show()
    }
}
