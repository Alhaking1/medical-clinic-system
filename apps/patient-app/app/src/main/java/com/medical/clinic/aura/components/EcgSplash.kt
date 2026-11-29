package com.medical.clinic.aura.components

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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.medical.clinic.aura.theme.Cairo
import com.medical.clinic.aura.theme.LocalAuraPalette
import com.medical.clinic.aura.theme.SereneEmerald
import com.medical.clinic.aura.theme.SereneEmeraldDark
import com.medical.clinic.aura.theme.SilkWhite
import kotlinx.coroutines.delay

/**
 * 👑 TABEEBAK EXECUTIVE SPLASH SCREEN
 * A world-class, ultra-luxurious welcome experience:
 * 1. Radiant medical crest with breathing halo and golden spark.
 * 2. Elegant Cairo typography: «طبيبك» with accredited healthcare subtitle.
 * 3. Indeterminate smooth capsule progress bar.
 * 4. AES-256 medical security compliance badge.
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

    val infinite = rememberInfiniteTransition(label = "splash-infinite")
    val shimmerOffset by infinite.animateFloat(
        initialValue = -1f,
        targetValue = 2f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer-progress"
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
            .background(palette.canvasBackground)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        // 1. خلفية الهالة الشعاعية الزمردية الناعمة جداً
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

        // 2. المحتوى المركزي: الشعار الملكي واسم التطبيق والنبض
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 24.dp)
        ) {
            // الشعار الفاخر مع أنيميشن الدخول والنبض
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

            // اسم التطبيق مع حركة الظهور والانزلاق للأعلى
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.graphicsLayer {
                    alpha = alphaAnim.value
                    translationY = textSlide.value
                }
            ) {
                Text(
                    text = "طبيبك",
                    color = palette.textPrimary,
                    fontFamily = Cairo,
                    fontWeight = FontWeight.Bold,
                    fontSize = 38.sp,
                    letterSpacing = 0.5.sp,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(4.dp))

                Text(
                    text = "TABEEBAK HEALTHCARE",
                    color = SereneEmerald,
                    fontFamily = Cairo,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    letterSpacing = 3.sp,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(6.dp))

                Text(
                    text = "منظومة الرعاية والعيادات التخصصية الذكية",
                    color = palette.textSecondary,
                    fontFamily = Cairo,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(Modifier.height(44.dp))

            // 3. كبسولة شريط التحميل الفاخرة (Luxury Progress Capsule)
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
                text = "جارٍ تهيئة الجلسة الطبية الآمنة…",
                color = palette.textMuted,
                fontFamily = Cairo,
                fontSize = 11.sp,
                textAlign = TextAlign.Center
            )
        }

        // 4. تذييل الأمان والاعتماد في أسفل الشاشة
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
                text = "نظام طبي مشفّر ومعتمد · AES-256",
                color = palette.textMuted,
                fontFamily = Cairo,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

/**
 * 👑 THE ROYAL TABEEBAK CREST (Vector Canvas Component)
 * - Layered Squircle badge with pure white-to-mint gradient & frosted border.
 * - Gentle ambient breathing halo.
 * - Medical Heart + Stethoscope + Vital Pulse (ECG) with golden star accent.
 */
@Composable
fun TabeebakLogoMark(
    size: Int = 96,
    modifier: Modifier = Modifier
) {
    val palette = LocalAuraPalette.current
    val transition = rememberInfiniteTransition(label = "crest-loop")

    val breathe by transition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "crest-breathe"
    )

    val spinRing by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(24000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "crest-ring-spin"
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
            val w = this.size.width
            val h = this.size.height
            val c = center
            val r: Float = (kotlin.math.min(w, h) * 0.44f)

            // 1. هالة النبض الخارجية المشعة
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

            // 2. حلقة المدار الدوارة الأنيقة ذات النقاط المضيئة
            rotate(spinRing) {
                drawCircle(
                    color = SereneEmerald.copy(alpha = 0.14f),
                    radius = r * 1.16f,
                    center = c,
                    style = Stroke(width = 1.2.dp.toPx())
                )
                // مؤشر المدار اللامع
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

            // 3. خلفية السكويركل الطبية الفاخرة (Squircle Emblem Badge)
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

            // تعبئة خلفية السكويركل بتدرج عاجي نقي مع ظلال
            drawPath(
                path = badgePath,
                brush = Brush.verticalGradient(
                    colors = listOf(Color.White, Color(0xFFF0FDFA)),
                    startY = badgeRect.top,
                    endY = badgeRect.bottom
                )
            )
            // إطار السكويركل الزجاجي
            drawPath(
                path = badgePath,
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFFCCFBF1), SereneEmerald.copy(alpha = 0.45f)),
                    start = Offset(badgeRect.left, badgeRect.top),
                    end = Offset(badgeRect.right, badgeRect.bottom)
                ),
                style = Stroke(width = 1.8.dp.toPx())
            )

            // 4. الدائرة المركزية الزمردية الفاخرة
            val innerR: Float = (r * 0.76f).toFloat()
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(SereneEmerald, SereneEmeraldDark),
                    start = Offset(c.x - innerR, c.y - innerR),
                    end = Offset(c.x + innerR, c.y + innerR)
                ),
                radius = innerR,
                center = c
            )
            // إطار الدائرة اللامع
            drawCircle(
                color = Color.White.copy(alpha = 0.35f),
                radius = innerR,
                center = c,
                style = Stroke(width = 1.dp.toPx())
            )

            // 5. درع وسماعة الطبيب المنسوجة مع القلب (Medical Care Heart & Stethoscope)
            val heartPath = Path().apply {
                val scale: Float = (innerR * 0.055f).toFloat()
                val hx: Float = c.x
                val hy: Float = c.y - 2.dp.toPx()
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

            // 6. نبضات القلب الحيوية الفائقة (Vital Dynamic Pulse Line)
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
            // رسم النبض باللون الأبيض المتوهج
            drawPath(
                path = pulse,
                color = Color.White,
                style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            // 7. نقطة النبض الذهبية (Golden Vital Spark Peak)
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

            // 8. نجمة التميز الطبي المصغرة في أعلى اليمين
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

/**
 * Compatibility alias: maps all legacy AuraLogoMark calls to the prestigious Tabeebak emblem.
 */
@Composable
fun AuraLogoMark(size: Int = 92) {
    TabeebakLogoMark(size = size)
}
