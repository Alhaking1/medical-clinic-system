package com.medical.clinic.ui.patient

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.lifecycle.LifecycleCoroutineScope
import com.google.android.material.button.MaterialButton
import com.medical.clinic.R
import com.medical.clinic.data.api.ApiClient
import com.medical.clinic.data.local.SessionManager
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * مساعد موحد لحوارات محفظة طبيبك والشحن المباشر عبر OTP والتحويلات البنكية
 */
object WalletDialogs {

    fun showWalletOverview(
        context: Context,
        scope: LifecycleCoroutineScope,
        apiClient: ApiClient,
        sessionManager: SessionManager,
        onBalanceUpdated: (Double) -> Unit
    ) {
        val currentBalance = sessionManager.getUser()?.balance ?: 0.0
        val content = LayoutInflater.from(context).inflate(R.layout.dialog_wallet_overview, null)
        val tvBalance = content.findViewById<TextView>(R.id.tvWalletOverviewBalance)
        val tvHistory = content.findViewById<TextView>(R.id.tvWalletHistoryContent)
        val btnOtp = content.findViewById<MaterialButton>(R.id.btnWalletOtpRecharge)
        val btnTransfer = content.findViewById<MaterialButton>(R.id.btnWalletBankTransfer)

        tvBalance.text = "${String.format(Locale.US, "%,.2f", currentBalance)} ر.ي"

        val dialog = LuxuryDialogs.showStyledFormDialog(
            context = context,
            icon = "◆",
            title = "محفظة طبيبك",
            contentView = content,
            positiveText = "إغلاق",
            negativeText = "",
            onPositive = { d -> d.dismiss() }
        )

        btnOtp.setOnClickListener {
            dialog.dismiss()
            showOtpRechargeDialog(context, scope, apiClient, sessionManager, onBalanceUpdated)
        }

        btnTransfer.setOnClickListener {
            dialog.dismiss()
            showBankTransferDialog(context, scope, apiClient, onBalanceUpdated)
        }

        scope.launch {
            try {
                val res = apiClient.apiService.getPatientWallet()
                if (res.success && res.data != null) {
                    val bal = (res.data["balance"] as? Number)?.toDouble() ?: currentBalance
                    tvBalance.text = "${String.format(Locale.US, "%,.2f", bal)} ر.ي"
                    sessionManager.getUser()?.let { sessionManager.saveUser(it.copy(balance = bal)) }
                    onBalanceUpdated(bal)

                    val txList = res.data["transactions"] as? List<Map<String, Any>>
                    if (txList.isNullOrEmpty()) {
                        tvHistory.text = "لا توجد حركات مسجلة بعد.\nيمكنك شحن رصيدك فورياً عبر OTP أو بحوالة."
                    } else {
                        val sb = StringBuilder()
                        txList.take(5).forEach { tx ->
                            val amt = (tx["amount"] as? Number)?.toDouble() ?: 0.0
                            val desc = tx["description"] as? String ?: "عملية محفظة"
                            val type = tx["type"] as? String ?: ""
                            val sign = if (type == "deposit" || amt > 0) "+" else "-"
                            sb.append("• $sign${String.format(Locale.US, "%,.0f", kotlin.math.abs(amt))} ر.ي — $desc\n")
                        }
                        tvHistory.text = sb.toString().trimEnd()
                    }
                } else {
                    tvHistory.text = "لا توجد حركات مسجلة حالياً."
                }
            } catch (_: Exception) {
                tvHistory.text = "يمكنك شحن الرصيد عبر الخيارات أعلاه وسيتم تحديث السجل تلقائياً."
            }
        }
    }

    fun showDepositChoiceDialog(
        context: Context,
        scope: LifecycleCoroutineScope,
        apiClient: ApiClient,
        sessionManager: SessionManager,
        onBalanceUpdated: (Double) -> Unit
    ) {
        LuxuryDialogs.showSelectionDialog(
            context = context,
            icon = "◆",
            title = "شحن رصيد المحفظة",
            items = listOf(
                LuxuryDialogs.SelectionItem(
                    icon = "⚡",
                    title = "شحن فوري عبر المحفظة (OTP)",
                    badge = "مباشر",
                    onClick = { showOtpRechargeDialog(context, scope, apiClient, sessionManager, onBalanceUpdated) }
                ),
                LuxuryDialogs.SelectionItem(
                    icon = "▤",
                    title = "حوالة بنك الكريمي أو صرافة",
                    onClick = { showBankTransferDialog(context, scope, apiClient, onBalanceUpdated) }
                )
            )
        )
    }

    fun showOtpRechargeDialog(
        context: Context,
        scope: LifecycleCoroutineScope,
        apiClient: ApiClient,
        sessionManager: SessionManager,
        onBalanceUpdated: (Double) -> Unit
    ) {
        val view = LayoutInflater.from(context).inflate(R.layout.dialog_wallet_otp, null)
        val llInput = view.findViewById<View>(R.id.llOtpStepInput)
        val llVerify = view.findViewById<View>(R.id.llOtpStepVerify)
        val spProvider = view.findViewById<Spinner>(R.id.spOtpWalletProvider)
        val etPhone = view.findViewById<EditText>(R.id.etOtpWalletPhone)
        val etAmount = view.findViewById<EditText>(R.id.etOtpWalletAmount)
        val tvSummary = view.findViewById<TextView>(R.id.tvOtpVerifySummary)
        val etOtpCode = view.findViewById<EditText>(R.id.etOtpVerifyCode)
        val tvBackEdit = view.findViewById<TextView>(R.id.tvOtpBackEdit)

        val walletList = arrayOf(
            "محفظة جوالي",
            "محفظة ون كاش",
            "محفظة كاش (سبأفون)",
            "محفظة فلوسك (الكريمي)",
            "محفظة بي كاش"
        )
        spProvider.adapter = ArrayAdapter(context, R.layout.item_dropdown_cairo, walletList)
        sessionManager.getUser()?.phone?.takeIf { it.isNotBlank() }?.let { etPhone.setText(it) }

        listOf(
            R.id.chipOtpAmt5k to "5000",
            R.id.chipOtpAmt10k to "10000",
            R.id.chipOtpAmt20k to "20000"
        ).forEach { (id, amt) ->
            view.findViewById<View>(id)?.setOnClickListener {
                etAmount.setText(amt)
                etAmount.setSelection(amt.length)
            }
        }

        var inVerifyStep = false
        var selectedWallet = ""
        var selectedPhone = ""
        var selectedAmount = 0.0

        val dialog = LuxuryDialogs.showStyledFormDialog(
            context = context,
            icon = "⚡",
            title = "شحن فوري بالـ OTP",
            contentView = view,
            positiveText = "إرسال رمز OTP",
            negativeText = "إلغاء"
        ) { dlg ->
            val btnPositive = dlg.findViewById<MaterialButton>(R.id.btnDialogPositive)
            if (!inVerifyStep) {
                val phone = etPhone.text.toString().trim()
                val amount = etAmount.text.toString().trim().toDoubleOrNull()
                val wallet = spProvider.selectedItem?.toString() ?: walletList.first()

                when {
                    phone.length < 9 -> {
                        Toast.makeText(context, "يرجى إدخال رقم هاتف المحفظة (9 أرقام)", Toast.LENGTH_SHORT).show()
                    }
                    amount == null || amount <= 0 -> {
                        Toast.makeText(context, "يرجى إدخال مبلغ صحيح", Toast.LENGTH_SHORT).show()
                    }
                    else -> {
                        selectedWallet = wallet
                        selectedPhone = phone
                        selectedAmount = amount
                        inVerifyStep = true
                        llInput.visibility = View.GONE
                        llVerify.visibility = View.VISIBLE
                        tvSummary.text = "سيتم التحقق لشحن ${String.format(Locale.US, "%,.0f", amount)} ر.ي عبر $wallet للرقم \u200E+967 $phone"
                        btnPositive?.text = "تأكيد الشحن الآن"
                        etOtpCode.requestFocus()
                    }
                }
            } else {
                val otp = etOtpCode.text.toString().trim()
                if (otp.length < 4) {
                    Toast.makeText(context, "أدخل رمز التحقق المكون من 4 إلى 6 أرقام", Toast.LENGTH_SHORT).show()
                    return@showStyledFormDialog
                }
                btnPositive?.isEnabled = false
                scope.launch {
                    try {
                        val body = mapOf(
                            "amount" to selectedAmount,
                            "method" to "otp_$selectedWallet",
                            "reference_number" to "OTP-$otp",
                            "notes" to "شحن مباشر بالـ OTP عبر $selectedWallet ($selectedPhone)"
                        )
                        val res = apiClient.apiService.submitWalletDepositRequest(body)
                        if (res.success) {
                            dlg.dismiss()
                            val user = sessionManager.getUser()
                            if (user != null) {
                                val updated = (user.balance ?: 0.0) + selectedAmount
                                sessionManager.saveUser(user.copy(balance = updated))
                                onBalanceUpdated(updated)
                            }
                            Toast.makeText(
                                context,
                                "تم تأكيد شحن ${String.format(Locale.US, "%,.0f", selectedAmount)} ر.ي بنجاح",
                                Toast.LENGTH_LONG
                            ).show()
                        } else {
                            btnPositive?.isEnabled = true
                            Toast.makeText(context, res.message ?: "تعذر تنفيذ طلب الشحن", Toast.LENGTH_SHORT).show()
                        }
                    } catch (_: Exception) {
                        btnPositive?.isEnabled = true
                        Toast.makeText(context, "تعذر الاتصال بالخادم، حاول مجدداً", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }

        tvBackEdit.setOnClickListener {
            inVerifyStep = false
            llVerify.visibility = View.GONE
            llInput.visibility = View.VISIBLE
            dialog.findViewById<MaterialButton>(R.id.btnDialogPositive)?.text = "إرسال رمز OTP"
        }
    }

    fun showBankTransferDialog(
        context: Context,
        scope: LifecycleCoroutineScope,
        apiClient: ApiClient,
        onSubmitted: (Double) -> Unit
    ) {
        val view = LayoutInflater.from(context).inflate(R.layout.dialog_wallet_transfer, null)
        val spMethods = view.findViewById<Spinner>(R.id.spTransferMethod)
        val etAmount = view.findViewById<EditText>(R.id.etTransferAmount)
        val etReference = view.findViewById<EditText>(R.id.etTransferRef)
        val etNotes = view.findViewById<EditText>(R.id.etTransferNotes)

        val methodOptions = arrayOf(
            "حوالة صرافة (النجم / الامتياز)",
            "بنك الكريمي",
            "محفظة جوالي / ون كاش",
            "حوالة مصرفية أخرى"
        )
        spMethods.adapter = ArrayAdapter(context, R.layout.item_dropdown_cairo, methodOptions)

        LuxuryDialogs.showStyledFormDialog(
            context = context,
            icon = "▤",
            title = "طلب شحن عبر حوالة",
            contentView = view,
            positiveText = "إرسال الطلب",
            negativeText = "إلغاء"
        ) { dlg ->
            val amountNum = etAmount.text.toString().trim().toDoubleOrNull()?.let { kotlin.math.abs(it) }
            val refStr = etReference.text.toString().trim()
            val notesStr = etNotes.text.toString().trim()
            val methodStr = spMethods.selectedItem?.toString() ?: "حوالة"

            when {
                amountNum == null || amountNum <= 0.0 -> {
                    Toast.makeText(context, "يرجى إدخال مبلغ صحيح", Toast.LENGTH_SHORT).show()
                }
                refStr.isBlank() -> {
                    Toast.makeText(context, "يرجى إدخال رقم الحوالة أو السند", Toast.LENGTH_SHORT).show()
                }
                else -> {
                    dlg.dismiss()
                    scope.launch {
                        try {
                            val body = mapOf(
                                "amount" to amountNum,
                                "method" to methodStr,
                                "reference_number" to refStr,
                                "notes" to notesStr
                            )
                            val res = apiClient.apiService.submitWalletDepositRequest(body)
                            if (res.success) {
                                Toast.makeText(
                                    context,
                                    res.message ?: "تم إرسال طلب الشحن للإدارة بنجاح",
                                    Toast.LENGTH_LONG
                                ).show()
                                onSubmitted(0.0)
                            } else {
                                Toast.makeText(context, res.message ?: "تعذر إرسال الطلب", Toast.LENGTH_LONG).show()
                            }
                        } catch (_: Exception) {
                            Toast.makeText(context, "تعذر الاتصال بالخادم حالياً", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }
    }
}
