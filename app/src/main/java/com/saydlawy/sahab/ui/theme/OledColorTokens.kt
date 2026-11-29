package com.saydlawy.sahab.ui.theme

import androidx.compose.ui.graphics.Color

data class OledAccentPreset(
    val id: String,
    val nameAr: String,
    val accent: Color,
    val focus: Color,
    val glow: Color,
)

val OledAccentPresets: List<OledAccentPreset> = listOf(
    OledAccentPreset(
        id = "oled_cyan",
        nameAr = "أزرق سماوي",
        accent = Color(0xFF0EA5E9),
        focus = Color(0xFF38BDF8),
        glow = Color(0xFF7DD3FC),
    ),
    OledAccentPreset(
        id = "oled_prime",
        nameAr = "أزرق برايم",
        accent = Color(0xFF00A8E1),
        focus = Color(0xFF00C2FF),
        glow = Color(0xFF38BDF8),
    ),
    OledAccentPreset(
        id = "oled_netflix",
        nameAr = "أحمر سينمائي",
        accent = Color(0xFFE50914),
        focus = Color(0xFFFF3B30),
        glow = Color(0xFFFB7185),
    ),
    OledAccentPreset(
        id = "oled_gold",
        nameAr = "ذهبي فاخر",
        accent = Color(0xFFE0A23B),
        focus = Color(0xFFF59E0B),
        glow = Color(0xFFFBBF24),
    ),
    OledAccentPreset(
        id = "oled_emerald",
        nameAr = "زمردي",
        accent = Color(0xFF10B981),
        focus = Color(0xFF34D399),
        glow = Color(0xFF6EE7B7),
    ),
    OledAccentPreset(
        id = "oled_violet",
        nameAr = "بنفسجي ملكي",
        accent = Color(0xFF8E45FF),
        focus = Color(0xFFA855F7),
        glow = Color(0xFFC084FC),
    ),
)

fun oledAccentPresetFor(id: String): OledAccentPreset =
    OledAccentPresets.firstOrNull { it.id == id } ?: OledAccentPresets.first()

data class OledBackgroundPreset(
    val id: String,
    val nameAr: String,
    val bg: Color,
    val bgSecondary: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val border: Color,
)

val OledBackgroundPresets: List<OledBackgroundPreset> = listOf(
    OledBackgroundPreset(
        id = "bg_oled_black",
        nameAr = "أسود OLED",
        bg = Color.Black,
        bgSecondary = Color(0xFF050507),
        surface = Color(0xFF0A0A0D),
        surfaceElevated = Color(0xFF14141A),
        border = Color(0xFF1F1F29),
    ),
    OledBackgroundPreset(
        id = "bg_midnight_navy",
        nameAr = "كحلي ليلي",
        bg = Color(0xFF070B16),
        bgSecondary = Color(0xFF0B1120),
        surface = Color(0xFF111827),
        surfaceElevated = Color(0xFF1B2436),
        border = Color(0xFF273449),
    ),
    OledBackgroundPreset(
        id = "bg_charcoal",
        nameAr = "فحمي داكن",
        bg = Color(0xFF101216),
        bgSecondary = Color(0xFF15181E),
        surface = Color(0xFF1B1F27),
        surfaceElevated = Color(0xFF242A35),
        border = Color(0xFF323946),
    ),
    OledBackgroundPreset(
        id = "bg_cinema_blue",
        nameAr = "أزرق سينمائي",
        bg = Color(0xFF06111F),
        bgSecondary = Color(0xFF0A192D),
        surface = Color(0xFF0F223A),
        surfaceElevated = Color(0xFF172E4C),
        border = Color(0xFF234166),
    ),
    OledBackgroundPreset(
        id = "bg_dark_violet",
        nameAr = "بنفسجي ليلي",
        bg = Color(0xFF0E0918),
        bgSecondary = Color(0xFF140E24),
        surface = Color(0xFF1B1430),
        surfaceElevated = Color(0xFF261D42),
        border = Color(0xFF382C5C),
    ),
)

fun oledBackgroundPresetFor(id: String): OledBackgroundPreset =
    OledBackgroundPresets.firstOrNull { it.id == id } ?: OledBackgroundPresets.first()

fun applyOledCinemaTokens(
    base: MutableMap<String, Color>,
    accentPresetId: String,
    backgroundPresetId: String = "bg_oled_black",
) {
    val preset = oledAccentPresetFor(accentPresetId)
    val bg = oledBackgroundPresetFor(backgroundPresetId)
    base["DeepBlue"] = bg.bg
    base["CinematicBg"] = bg.bg
    base["CinematicBgSecondary"] = bg.bgSecondary
    base["BgTop"] = bg.bg
    base["CardSurface"] = bg.surface
    base["CardSurfaceElevated"] = bg.surfaceElevated
    base["CardBorderIdle"] = bg.border.copy(alpha = 0.45f)
    base["Royal"] = preset.accent
    base["Blue"] = preset.glow
    base["FocusCyan"] = preset.focus
    base["FocusBlueGlow"] = preset.focus
    base["Glow"] = preset.glow
    base["Glass"] = bg.surface.copy(alpha = 0.90f)
    base["GlassStrong"] = bg.surface.copy(alpha = 0.96f)
    base["GlassBorder"] = bg.border.copy(alpha = 0.45f)
    base["InputBg"] = bg.surface
    base["DialogBg"] = bg.surface.copy(alpha = 0.96f)
    base["ProgressStart"] = preset.focus
    base["OsdSurfaceLowest"] = bg.bg
    base["OsdSurfaceLow"] = bg.surface
    base["OsdSurfaceContainer"] = bg.surface
    base["OsdSurfaceHigh"] = bg.surfaceElevated
    base["OsdSurfaceHighest"] = bg.surfaceElevated
    base["OsdPrimaryContainer"] = preset.accent
    base["OsdCyan"] = preset.focus
}
