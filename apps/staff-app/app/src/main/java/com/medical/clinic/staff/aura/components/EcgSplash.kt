package com.medical.clinic.staff.aura.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.medical.clinic.staff.aura.theme.Cairo
import com.medical.clinic.staff.aura.theme.LocalAuraPalette
import com.medical.clinic.staff.aura.theme.SereneEmerald
import com.medical.clinic.staff.aura.theme.SereneEmeraldDark
import com.medical.clinic.staff.aura.theme.SilkWhite
import kotlinx.coroutines.delay

/**
 * 👑 TABEEBAK STAFF EXECUTIVE SPLASH SCREEN
 * Dedicated luxury loading screen for Doctors & Clinical Staff:
 * - Royal Tabeebak Emblem with breathing golden spark.
 * - Arabic branding: «طبيبك الكادر» · TABEEBAK CLINICAL SUITE.
 * - Smooth indeterminate progress capsule.
 * - HIPAA & AES-256 clinical data encryption badge.
 */
@Composable
fun EcgSplashScreen(
    onFinished: () -> Unit
) {
    val palette = LocalAuraPalette.current
    val haptics = rememberAuraHaptics()

    val scaleAnim = remember { Animatable(0.72f) }
    val alphaAnim = remember { Animatable(0f) }
    val textSlide = remember { Animatable(24f) }
    var loaded by remember { mutableStateOf(false) }

    val infinite = rememberInfiniteTransition(label = "staff-splash-infinite")
    val shimmerOffset by infinite.animateFloat(
        initialValue = -1f,
        targetValue = 2f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "staff-shimmer"
    )

    LaunchedEffect(Unit) {
        haptics.tap()
        scaleAnim.animateTo(
            targetValue = 1f,
            animationSpec = spring(dampingRatio = 0.75f, stiffness = 420f)
        )
        alphaAnim.animateTo(1f, tween(450))
        textSlide.animateTo(0f, tween(500, easing = FastOutSlowInEasing))
        loaded = true
        haptics.success()
        delay(1200)
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SilkWhite)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        // 1. خلفية الهالة الشعاعية الزمردية
        Canvas(Modifier.fillMaxSize()) {
            val c = center
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        SereneEmerald.copy(alpha = 0.08f),
                        SereneEmerald.copy(alpha = 0.02f),
                        Color.Transparent
                    ),
                    center = c,
                    radius = size.minDimension * 0.7f
                ),
                radius = size.minDimension * 0.7f,
                center = c
            )
        }

        // 2. المحتوى المركزي
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 24.dp)
        ) {
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = scaleAnim.value
                        scaleY = scaleAnim.value
                        alpha = alphaAnim.value
                    },
                contentAlignment = Alignment.Center
            ) {
                TabeebakLogoMark(size = 116)
            }

            Spacer(Modifier.height(28.dp))

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.graphicsLayer {
                    alpha = alphaAnim.value
                    translationY = textSlide.value
                }
            ) {
                Text(
                    text = "طبيبك الكادر",
                    color = palette.textPrimary,
                    fontFamily = Cairo,
                    fontWeight = FontWeight.Bold,
                    fontSize = 38.sp,
                    letterSpacing = 0.5.sp,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(4.dp))

                Text(
                    text = "TABEEBAK CLINICAL SUITE",
                    color = SereneEmerald,
                    fontFamily = Cairo,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    letterSpacing = 3.sp,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(6.dp))

                Text(
                    text = "منظومة الأطباء وإدارة العيادات والكشوفات الطبية",
                    color = palette.textSecondary,
                    fontFamily = Cairo,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(Modifier.height(44.dp))

            // كبسولة التحميل الفاخرة
            Box(
                modifier = Modifier
                    .width(140.dp)
                    .height(5.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color(0xFFE2E8F0))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    SereneEmerald,
                                    Color(0xFF2DD4BF),
                                    Color.Transparent
                                ),
                                startX = 140.dp.value * shimmerOffset,
                                endX = 140.dp.value * (shimmerOffset + 1.2f)
                            )
                        )
                )
            }

            Spacer(Modifier.height(14.dp))

            Text(
                text = "جارٍ مزامنة جدول العيادات وملفات الكشوفات…",
                color = palette.textMuted,
                fontFamily = Cairo,
                fontSize = 11.sp,
                textAlign = TextAlign.Center
            )
        }

        // 3. تذييل الأمان
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 28.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AuraIcon(
                glyph = AuraGlyph.Shield,
                contentDescription = null,
                size = 14.dp,
                tint = palette.textMuted
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "بوابة الكادر الطبي المعتمدة · مشفرة بالكامل",
                color = palette.textMuted,
                fontFamily = Cairo,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

/**
 * 👑 THE ROYAL TABEEBAK CREST (Staff App Component)
 */
@Composable
fun TabeebakLogoMark(
    size: Int = 96,
    modifier: Modifier = Modifier
) {
    val palette = LocalAuraPalette.current
    val transition = rememberInfiniteTransition(label = "staff-crest-loop")

    val breathe by transition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "staff-crest-breathe"
    )

    val spinRing by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(24000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "staff-crest-ring-spin"
    )

    Box(
        modifier = modifier
            .size(size.dp)
            .graphicsLayer {
                scaleX = breathe
                scaleY = breathe
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val c = center
            val r = this.size.minDimension * 0.44f

            // 1. هالة النبض الخارجية
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        SereneEmerald.copy(alpha = 0.22f),
                        Color(0xFF2DD4BF).copy(alpha = 0.08f),
                        Color.Transparent
                    ),
                    center = c,
                    radius = r * 1.55f
                ),
                radius = r * 1.55f,
                center = c
            )

            // 2. حلقة المدار
            rotate(spinRing) {
                drawCircle(
                    color = SereneEmerald.copy(alpha = 0.14f),
                    radius = r * 1.16f,
                    center = c,
                    style = Stroke(width = 1.2.dp.toPx())
                )
                val orbitDotOffset = Offset(
                    x = c.x + (r * 1.16f) * kotlin.math.cos(0f),
                    y = c.y + (r * 1.16f) * kotlin.math.sin(0f)
                )
                drawCircle(
                    color = Color(0xFFF59E0B),
                    radius = 2.4.dp.toPx(),
                    center = orbitDotOffset
                )
            }

            // 3. سكويركل الشعار
            val squircleSize = r * 1.95f
            val corner = squircleSize * 0.28f
            val badgeRect = androidx.compose.ui.geometry.Rect(
                c.x - squircleSize / 2f,
                c.y - squircleSize / 2f,
                c.x + squircleSize / 2f,
                c.y + squircleSize / 2f
            )
            val badgePath = Path().apply {
                addRoundRect(RoundRect(badgeRect, CornerRadius(corner, corner)))
            }

            drawPath(
                path = badgePath,
                brush = Brush.verticalGradient(
                    colors = listOf(Color.White, Color(0xFFF0FDFA)),
                    startY = badgeRect.top,
                    endY = badgeRect.bottom
                )
            )
            drawPath(
                path = badgePath,
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFFCCFBF1), SereneEmerald.copy(alpha = 0.45f)),
                    start = Offset(badgeRect.left, badgeRect.top),
                    end = Offset(badgeRect.right, badgeRect.bottom)
                ),
                style = Stroke(width = 1.8.dp.toPx())
            )

            // 4. الدائرة المركزية
            val innerR = r * 0.76f
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(SereneEmerald, SereneEmeraldDark),
                    start = Offset(c.x - innerR, c.y - innerR),
                    end = Offset(c.x + innerR, c.y + innerR)
                ),
                radius = innerR,
                center = c
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.35f),
                radius = innerR,
                center = c,
                style = Stroke(width = 1.dp.toPx())
            )

            // 5. قلب وسماعة الرعاية
            val heartPath = Path().apply {
                val scale = innerR * 0.055f
                val hx = c.x
                val hy = c.y - 2.dp.toPx()
                moveTo(hx, hy + 6f * scale)
                cubicTo(
                    hx - 9f * scale, hy - 4f * scale,
                    hx - 14f * scale, hy - 13f * scale,
                    hx, hy - 14f * scale
                )
                cubicTo(
                    hx + 14f * scale, hy - 13f * scale,
                    hx + 9f * scale, hy - 4f * scale,
                    hx, hy + 6f * scale
                )
            }
            drawPath(
                path = heartPath,
                color = Color.White.copy(alpha = 0.22f),
                style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            // 6. النبض الحيوي
            val pulseY = c.y + 1.dp.toPx()
            val pw = innerR * 1.25f
            val pulse = Path().apply {
                moveTo(c.x - pw * 0.48f, pulseY)
                lineTo(c.x - pw * 0.24f, pulseY)
                lineTo(c.x - pw * 0.12f, pulseY + innerR * 0.28f)
                lineTo(c.x + pw * 0.02f, pulseY - innerR * 0.48f)
                lineTo(c.x + pw * 0.14f, pulseY + innerR * 0.36f)
                lineTo(c.x + pw * 0.24f, pulseY)
                lineTo(c.x + pw * 0.48f, pulseY)
            }
            drawPath(
                path = pulse,
                color = Color.White,
                style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            // 7. نقطة النبض الذهبية
            val peakX = c.x + pw * 0.02f
            val peakY = pulseY - innerR * 0.48f
            drawCircle(
                color = Color(0xFFF59E0B),
                radius = 3.dp.toPx(),
                center = Offset(peakX, peakY)
            )
            drawCircle(
                color = Color.White,
                radius = 1.4.dp.toPx(),
                center = Offset(peakX, peakY)
            )

            // 8. نجمة التميز
            val starX = c.x + innerR * 0.55f
            val starY = c.y - innerR * 0.55f
            drawCircle(
                color = Color(0xFFF59E0B),
                radius = 2.2.dp.toPx(),
                center = Offset(starX, starY)
            )
        }
    }
}

@Composable
fun AuraLogoMark(size: Int = 92) {
    TabeebakLogoMark(size = size)
}
