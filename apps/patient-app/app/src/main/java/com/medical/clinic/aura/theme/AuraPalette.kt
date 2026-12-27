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
val SereneEmerald = Color(0xFF0F766E)
val SereneEmeraldDark = Color(0xFF115E59)
val SereneEmeraldLight = Color(0xFFCCFBF1) // matches @color/brand_primary_soft
val SoftApricot = Color(0xFFFEF3C7)
val SoftApricotBorder = Color(0xFFD97706)
val RichCharcoal = Color(0xFF0F172A)
val MutedCharcoal = Color(0xFF334155)
val SoftGray = Color(0xFF475569)
val CanvasBorder = Color(0xFFE2E8F0)
val CardWhite = Color(0xFFFFFFFF)

// Night surfaces — Obsidian Royal Emerald (kept in sync with res/values-night/colors.xml)
val MidnightCanvas = Color(0xFF070B14)
val MidnightSurface = Color(0xFF0F172A)
val MidnightBorder = Color(0xFF1F324F)
val NightTeal = Color(0xFF14B8A6)
val NightTealDeep = Color(0xFF0B7A6F)
val NightTextPrimary = Color(0xFFF8FAFC)
val NightTextSecondary = Color(0xFFCBD5E1)
val NightTextMuted = Color(0xFF94A3B8)

// Clinical specialty icon tiles (2-color clinical teal + warm amber, zero purple)
val PastelHeart = Color(0xFFF0FDFA)
val PastelHeartIcon = Color(0xFF0F766E)
val PastelDental = Color(0xFFF0FDFA)
val PastelDentalIcon = Color(0xFF0F766E)
val PastelOrthopedic = Color(0xFFF0FDFA)
val PastelOrthopedicIcon = Color(0xFF0F766E)
val PastelPediatrics = Color(0xFFFEF3C7)
val PastelPediatricsIcon = Color(0xFFD97706)
val PastelGeneral = Color(0xFFCCFBF1)
val PastelGeneralIcon = Color(0xFF0F766E)
val PastelEyes = Color(0xFFF0FDFA)
val PastelEyesIcon = Color(0xFF0F766E)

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

/** Automatic palette defaults to Obsidian Royal Emerald dark identity. */
fun paletteForHour(hour: Int): AuraPalette = NightCanvasPalette

val LocalAuraPalette = staticCompositionLocalOf { NightCanvasPalette }

// Compatibility aliases
val MedicalTeal = SereneEmerald
val MedicalTealDark = SereneEmeraldDark
val MedicalTealLight = SereneEmeraldLight
val MedicalBackground = SilkWhite
val MedicalCardWhite = CardWhite
val MedicalTextPrimary = RichCharcoal
val MedicalTextSecondary = MutedCharcoal
val MedicalDivider = CanvasBorder
