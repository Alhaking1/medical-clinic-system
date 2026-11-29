package com.medical.clinic.aura.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * 👑 THE ROYAL MEDICAL COLOR PALETTE (Ultra-Crisp & Calming)
 * Keep these values in sync with res/values/colors.xml so XML screens and AURA agree.
 * - Background: "Pure Ice White" (#F8FAFC) — A pristine, clean clinical white that eliminates yellowing.
 * - Primary Brand: "Medical Deep Teal" (#0D9488) & "Serene Emerald Dark" (#0F766E) — Luxury clinical authority.
 * - Secondary Accent: "Soft Apricot Gold" (#FFF7ED) — Warmth for appointments and VIP statuses.
 * - Text: "Deep Obsidian Slate" (#0F172A) for razor-sharp Arabic typography.
 */

val SilkWhite = Color(0xFFF8FAFC)
val SereneEmerald = Color(0xFF0D9488)
val SereneEmeraldDark = Color(0xFF0F766E)
val SereneEmeraldLight = Color(0xFFE6FBF9) // matches @color/brand_primary_soft
val SoftApricot = Color(0xFFFFF7ED)
val SoftApricotBorder = Color(0xFFFFEDD5)
val RichCharcoal = Color(0xFF0F172A)
val MutedCharcoal = Color(0xFF334155)
val SoftGray = Color(0xFF64748B)
val CanvasBorder = Color(0xFFE2E8F0)
val CardWhite = Color(0xFFFFFFFF)

// Night surfaces — kept in sync with res/values-night/colors.xml
val MidnightCanvas = Color(0xFF0B1120)
val MidnightSurface = Color(0xFF131D31)
val MidnightBorder = Color(0xFF1E293B)
val NightTeal = Color(0xFF2DD4BF)
val NightTealDeep = Color(0xFF14B8A6)
val NightTextPrimary = Color(0xFFFFFFFF)
val NightTextSecondary = Color(0xFFE2E8F0)
val NightTextMuted = Color(0xFF94A3B8)

// Pastel bubble backgrounds for specialties:
val PastelHeart = Color(0xFFF0F9FF) // Soft Sky Blue
val PastelHeartIcon = Color(0xFF0284C7)
val PastelDental = Color(0xFFFFF1F2) // Soft Rose
val PastelDentalIcon = Color(0xFFE11D48)
val PastelOrthopedic = Color(0xFFFAF5FF) // Soft Lavender
val PastelOrthopedicIcon = Color(0xFF7C3AED)
val PastelPediatrics = Color(0xFFFFFBEB) // Soft Amber
val PastelPediatricsIcon = Color(0xFFD97706)
val PastelGeneral = Color(0xFFF0FDFA) // Soft Mint
val PastelGeneralIcon = Color(0xFF0D9488)
val PastelEyes = Color(0xFFEEF2FF) // Soft Indigo
val PastelEyesIcon = Color(0xFF4F46E5)

data class AuraPalette(
    val navy: Color = SilkWhite,
    val canvasBackground: Color = SilkWhite,
    val canvasBorder: Color = CanvasBorder,
    val cardBackground: Color = CardWhite,
    val emerald: Color = SereneEmerald,
    val purple: Color = SereneEmerald,
    val teal: Color = SereneEmerald,
    val tealDeep: Color = SereneEmeraldDark,
    val violet: Color = SereneEmerald,
    val textPrimary: Color = RichCharcoal,
    val textSecondary: Color = MutedCharcoal,
    val textMuted: Color = SoftGray,
    val danger: Color = Color(0xFFEF4444),   // matches @color/brand_danger
    val success: Color = Color(0xFF10B981),  // matches @color/brand_success
    val gold: Color = Color(0xFFF59E0B),     // matches @color/gold_star
    val glass: Color = CardWhite,
    val isNight: Boolean = false
)

val HealingCanvasPalette = AuraPalette()
val LightMedicalPalette = HealingCanvasPalette

val NightCanvasPalette = AuraPalette(
    navy = MidnightCanvas,
    canvasBackground = MidnightCanvas,
    canvasBorder = MidnightBorder,
    cardBackground = MidnightSurface,
    emerald = NightTeal,
    purple = NightTeal,
    teal = NightTeal,
    tealDeep = NightTealDeep,
    violet = NightTeal,
    textPrimary = NightTextPrimary,
    textSecondary = NightTextSecondary,
    textMuted = NightTextMuted,
    danger = Color(0xFFF87171),   // matches @color/brand_danger in values-night
    success = Color(0xFF34D399),  // matches @color/brand_success in values-night
    gold = Color(0xFFFBBF24),     // matches @color/gold_star in values-night
    glass = MidnightSurface,
    isNight = true
)

/** Automatic day/night palette: dusk (18:00) through dawn (06:00) uses the night canvas. */
fun paletteForHour(hour: Int): AuraPalette =
    if (hour >= 18 || hour < 6) NightCanvasPalette else HealingCanvasPalette

val LocalAuraPalette = staticCompositionLocalOf { HealingCanvasPalette }

// Compatibility aliases
val MedicalTeal = SereneEmerald
val MedicalTealDark = SereneEmeraldDark
val MedicalTealLight = SereneEmeraldLight
val MedicalBackground = SilkWhite
val MedicalCardWhite = CardWhite
val MedicalTextPrimary = RichCharcoal
val MedicalTextSecondary = MutedCharcoal
val MedicalDivider = CanvasBorder
