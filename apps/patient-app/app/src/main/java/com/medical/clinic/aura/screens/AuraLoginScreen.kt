package com.medical.clinic.aura.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.medical.clinic.aura.components.AuraGhostButton
import com.medical.clinic.aura.components.AuraGlyph
import com.medical.clinic.aura.components.AuraIcon
import com.medical.clinic.aura.components.AuraPrimaryButton
import com.medical.clinic.aura.components.AuraTextField
import com.medical.clinic.aura.components.LiveDot
import com.medical.clinic.aura.components.TabeebakLogoMark
import com.medical.clinic.aura.components.rememberAuraHaptics
import com.medical.clinic.aura.components.rememberShakeController
import com.medical.clinic.aura.components.shake
import com.medical.clinic.aura.theme.Cairo
import com.medical.clinic.aura.theme.LocalAuraPalette
import com.medical.clinic.aura.theme.SereneEmerald
import com.medical.clinic.aura.theme.SilkWhite
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 👑 TABEEBAK PATIENT LOGIN SCREEN (Redesigned)
 * - Prestigious Tabeebak Royal Crest Header.
 * - Arabic-first medical luxury design with Cairo typography.
 * - Pristine White Glass/Card container with high-contrast borders and clear hints.
 * - Seamless validation with tactile haptics and spring shakes.
 * - Distinct guest access & new patient registration paths.
 */
@Composable
fun AuraLoginScreen(
    loading: Boolean,
    serverError: String?,
    onLogin: (login: String, password: String) -> Unit,
    onOpenRegister: () -> Unit,
    onForgotPassword: () -> Unit,
    onGuest: () -> Unit
) {
    val palette = LocalAuraPalette.current
    val haptics = rememberAuraHaptics()
    val scope = rememberCoroutineScope()
    val shakeController = rememberShakeController()

    var login by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var rememberMe by remember { mutableStateOf(true) }
    var submitted by remember { mutableStateOf(false) }

    val emailLike = login.contains("@")
    val loginError: String? = when {
        login.isEmpty() -> if (submitted) "يرجى إدخال رقم الهاتف أو البريد الإلكتروني" else null
        emailLike && !login.matches(Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) ->
            if (login.length > 4) "صيغة البريد الإلكتروني غير صحيحة" else null
        !emailLike && login.any { it.isLetter() } -> "أدخل رقم هاتف صحيح أو بريداً إلكترونياً"
        !emailLike && login.filter { it.isDigit() }.length >= 9 -> null
        !emailLike && login.length >= 9 -> "رقم الهاتف أطول من المتوقع"
        else -> null
    }

    val passwordError: String? = when {
        password.isEmpty() -> if (submitted) "كلمة المرور مطلوبة" else null
        password.isNotEmpty() && password.length < 6 -> "كلمة المرور ٦ أحرف أو أرقام على الأقل"
        else -> null
    }

    LaunchedEffect(loginError) {
        if (loginError != null && login.length >= 4) {
            delay(400)
            shakeController.shake()
            haptics.error()
        }
    }

    fun submit() {
        submitted = true
        if (loginError != null || passwordError != null) {
            scope.launch { shakeController.shake() }
            haptics.error()
        } else {
            haptics.tap()
            onLogin(login.trim(), password)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvasBackground)
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(28.dp))

            // 1. الشعار الملكي الرائع (The Royal Tabeebak Crest)
            TabeebakLogoMark(size = 88)

            Spacer(Modifier.height(18.dp))

            // 2. الهوية والعنوان الرئيسي الفخم
            Text(
                text = "طبيبك",
                color = palette.textPrimary,
                fontFamily = Cairo,
                fontWeight = FontWeight.Bold,
                fontSize = 32.sp,
                textAlign = TextAlign.Center
            )

            Text(
                text = "TABEEBAK HEALTHCARE",
                color = SereneEmerald,
                fontFamily = Cairo,
                fontWeight = FontWeight.Bold,
                fontSize = 10.5.sp,
                letterSpacing = 2.4.sp,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(6.dp))

            Text(
                text = "مرحباً بك مجدداً · سجّل الدخول لإدارة مواعيدك وملفك الطبي",
                color = palette.textSecondary,
                fontFamily = Cairo,
                fontSize = 12.5.sp,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(24.dp))

            // 3. بطاقة تسجيل الدخول الفاخرة (The Login Card)
            Column(Modifier.shake(shakeController)) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(
                            elevation = 8.dp,
                            shape = RoundedCornerShape(22.dp),
                            spotColor = SereneEmerald.copy(alpha = 0.08f)
                        ),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = palette.cardBackground),
                    border = androidx.compose.foundation.BorderStroke(1.2.dp, palette.canvasBorder)
                ) {
                    Column(Modifier.padding(22.dp)) {
                        // شريط أمان علوي للبطاقة
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.teal.copy(alpha = 0.10f))
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            LiveDot(color = palette.teal)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "بوابة المراجعين الآمنة",
                                color = palette.teal,
                                fontFamily = Cairo,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.weight(1f))
                            AuraIcon(
                                glyph = AuraGlyph.Shield,
                                contentDescription = null,
                                size = 14.dp,
                                tint = SereneEmerald
                            )
                        }

                        Spacer(Modifier.height(20.dp))

                        // حقل إدخال اسم المستخدم / الهاتف / البريد
                        AuraTextField(
                            value = login,
                            onValueChange = { login = it.trimStart() },
                            label = "رقم الهاتف (7xxxxxxxx) أو البريد",
                            error = loginError,
                            leading = AuraGlyph.Phone,
                            keyboardType = KeyboardType.Email,
                            imeAction = ImeAction.Next
                        )

                        Spacer(Modifier.height(12.dp))

                        // حقل كلمة المرور
                        AuraTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = "كلمة المرور",
                            error = passwordError,
                            leading = AuraGlyph.Lock,
                            secure = true,
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done
                        )

                        Spacer(Modifier.height(16.dp))

                        // خيارات التذكر واستعادة كلمة المرور
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) { rememberMe = !rememberMe }
                            ) {
                                Box(
                                    Modifier
                                        .size(20.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(
                                            if (rememberMe) palette.teal else palette.cardBackground
                                        )
                                        .border(
                                            width = 1.2.dp,
                                            color = if (rememberMe) palette.teal else palette.canvasBorder,
                                            shape = RoundedCornerShape(6.dp)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (rememberMe) {
                                        AuraIcon(
                                            AuraGlyph.Check,
                                            null,
                                            size = 12.dp,
                                            tint = Color.White,
                                            stroke = 2.4f
                                        )
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "تذكرني على هذا الجهاز",
                                    color = palette.textSecondary,
                                    fontFamily = Cairo,
                                    fontSize = 12.sp
                                )
                            }
                            Spacer(Modifier.weight(1f))
                            Text(
                                "نسيت كلمة المرور؟",
                                color = palette.teal,
                                fontFamily = Cairo,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { onForgotPassword() }
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                            )
                        }

                        // رسالة خطأ الخادم إن وجدت
                        AnimatedVisibility(
                            visible = serverError != null,
                            enter = fadeIn() + slideInVertically(initialOffsetY = { -it / 2 }),
                            exit = fadeOut()
                        ) {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(top = 16.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(palette.danger.copy(alpha = 0.10f))
                                    .border(1.dp, palette.danger.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AuraIcon(
                                    AuraGlyph.Close,
                                    null,
                                    size = 16.dp,
                                    tint = palette.danger,
                                    stroke = 2.2f
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    serverError ?: "",
                                    color = Color(0xFFDC2626),
                                    fontFamily = Cairo,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        Spacer(Modifier.height(22.dp))

                        // زر تسجيل الدخول الأساسي الفاخر
                        AuraPrimaryButton(
                            text = if (loading) "جارٍ فتح البوابة الطبية…" else "تسجيل الدخول",
                            onClick = { submit() },
                            loading = loading,
                            icon = AuraGlyph.Spark
                        )
                    }
                }
            }

            Spacer(Modifier.height(20.dp))

            // 4. فاصل أنيق (Divider)
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .height(1.dp)
                        .weight(1f)
                        .background(Brush.horizontalGradient(listOf(Color.Transparent, Color(0xFFE2E8F0))))
                )
                Text(
                    "أو المتابعة السريعة",
                    color = palette.textMuted,
                    fontFamily = Cairo,
                    fontSize = 10.5.sp,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
                Box(
                    Modifier
                        .height(1.dp)
                        .weight(1f)
                        .background(Brush.horizontalGradient(listOf(Color(0xFFE2E8F0), Color.Transparent)))
                )
            }

            Spacer(Modifier.height(16.dp))

            // 5. زر التصفح السريع كزائر
            AuraGhostButton(
                text = "تصفح العيادات والخدمات كزائر",
                onClick = onGuest,
                modifier = Modifier.fillMaxWidth(),
                icon = AuraGlyph.Route
            )

            Spacer(Modifier.height(22.dp))

            // 6. فتح ملف طبي جديد (إنشاء حساب)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    "ليس لديك ملف طبي؟",
                    color = palette.textSecondary,
                    fontFamily = Cairo,
                    fontSize = 12.sp
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "افتح ملفاً طبياً جديداً مجاناً",
                    color = SereneEmerald,
                    fontFamily = Cairo,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onOpenRegister() }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }

            Spacer(Modifier.height(20.dp))

            // 7. شهادة الأمان والتشفير الطبية في الأسفل
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 20.dp)
            ) {
                AuraIcon(
                    AuraGlyph.Lock,
                    null,
                    size = 12.dp,
                    tint = palette.textMuted
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "بياناتك الطبية مشفرة ومحمية وفق معايير الخصوصية الصحية AES-256",
                    color = palette.textMuted,
                    fontFamily = Cairo,
                    fontSize = 9.5.sp
                )
            }
        }
    }
}
