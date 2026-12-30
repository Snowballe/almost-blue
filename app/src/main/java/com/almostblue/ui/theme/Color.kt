package com.almostblue.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Tokens de couleur — port 1:1 de spec/src/theme/colors.ts (v1.3).
 * Palette « dark crépusculaire » (référence : Chet Baker, "Almost Blue").
 */
@Immutable
data class AppColors(
    val background: Color,
    val surface: Color,
    val surfaceHigh: Color,
    /** Séparateurs et cadres décoratifs. */
    val border: Color,
    /** Contours d'éléments interactifs (champs, chips, cases, interrupteur éteint). */
    val outline: Color,
    /** Liens, chips, bordures actives. */
    val accent: Color,
    /** Fond des boutons pleins, texte blanc dessus (contraste AA). */
    val accentContainer: Color,
    val accentDim: Color,
    val textPrimary: Color,
    val textMuted: Color,
    /** Icônes inactives seulement, jamais un texte porteur de sens. */
    val textDisabled: Color,
    val good: Color,
    /** Texte et bordures d'avertissement. */
    val warning: Color,
    /** Étoile des favoris, remplie. */
    val favorite: Color,
    val danger: Color,
    val white: Color = Color(0xFFFFFFFF),
    val black: Color = Color(0xFF000000),
)

val DarkColors = AppColors(
    background   = Color(0xFF0D0F14),
    surface      = Color(0xFF161B26),
    surfaceHigh  = Color(0xFF1E2535),
    border       = Color(0xFF2A3347),
    outline      = Color(0xFF4A5670),
    accent       = Color(0xFF4D7EFF),
    accentContainer = Color(0xFF3D6AE6),
    accentDim    = Color(0xFF1E3080),
    textPrimary  = Color(0xFFE8EAF0),
    textMuted    = Color(0xFF7B85A0),
    textDisabled = Color(0xFF3D4A63),
    good         = Color(0xFF5EEAD4),
    warning      = Color(0xFFF59E0B),
    favorite     = Color(0xFFF59E0B),
    danger       = Color(0xFFEF4444),
)

val LightColors = AppColors(
    background   = Color(0xFFF4F5F8),
    surface      = Color(0xFFFFFFFF),
    surfaceHigh  = Color(0xFFECEEF3),
    border       = Color(0xFFCDD2DF),
    outline      = Color(0xFF858EA2),
    accent       = Color(0xFF3A5EBF),
    accentContainer = Color(0xFF3A5EBF),
    accentDim    = Color(0xFFC5D2FF),
    textPrimary  = Color(0xFF1A1F2E),
    textMuted    = Color(0xFF56607A),
    textDisabled = Color(0xFF858EA2),
    // Versions plus sombres pour garder le contraste du texte sur fond clair
    good         = Color(0xFF0A736A),
    warning      = Color(0xFF9C5604),
    favorite     = Color(0xFFB87100),
    danger       = Color(0xFFC62222),
)
