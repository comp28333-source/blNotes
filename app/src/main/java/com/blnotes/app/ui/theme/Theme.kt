package com.blnotes.app.ui.theme
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

@Immutable
data class BlColors(
    val bg: Color, val surface: Color, val surfaceAlt: Color,
    val accent: Color, val accentContrast: Color, val border: Color,
    val text: Color, val textMuted: Color, val danger: Color, val isDark: Boolean
)
val DarkPalette = BlColors(
    Color(0xFF141821), Color(0xFF1C222E), Color(0xFF252D3D),
    Color(0xFF4F8EF7), Color(0xFFFFFFFF), Color(0xFF2E384D),
    Color(0xFFF3F4F6), Color(0xFF9CA3AF), Color(0xFFEF4444), true
)
val AmoledPalette = BlColors(
    Color(0xFF000000), Color(0xFF0B0D12), Color(0xFF151922),
    Color(0xFF4F8EF7), Color(0xFFFFFFFF), Color(0xFF222836),
    Color(0xFFF9FAFB), Color(0xFF9CA3AF), Color(0xFFEF4444), true
)
val LightPalette = BlColors(
    Color(0xFFF3F5F9), Color(0xFFFFFFFF), Color(0xFFE7ECF3),
    Color(0xFF2563EB), Color(0xFFFFFFFF), Color(0xFFD1D9E6),
    Color(0xFF111827), Color(0xFF6B7280), Color(0xFFDC2626), false
)
val NoteBgPresets = listOf("theme", "transparent", "#000000", "#243040", "#2E263D", "#1F362C", "#3B2A23", "#3A331E", "#3B222D")
val FolderColorPresets = listOf("#4F8EF7", "#10B981", "#F59E0B", "#EF4444", "#8B5CF6", "#EC4899", "#06B6D4")
fun parseHexColor(hex: String, fallback: Color = Color(0xFF4F8EF7)): Color = runCatching {
    val clean = hex.trim().removePrefix("#"); val v = clean.toLong(16)
    when (clean.length) { 6 -> Color(0xFF000000L or v); 8 -> Color(v); else -> fallback }
}.getOrDefault(fallback)
fun colorToHex(c: Color, withAlpha: Boolean = false): String {
    val a = (c.alpha * 255).toInt().coerceIn(0, 255); val r = (c.red * 255).toInt().coerceIn(0, 255)
    val g = (c.green * 255).toInt().coerceIn(0, 255); val b = (c.blue * 255).toInt().coerceIn(0, 255)
    return if (withAlpha && a < 255) "#%02X%02X%02X%02X".format(a, r, g, b) else "#%02X%02X%02X".format(r, g, b)
}
fun noteSurfaceColor(bg: String, c: BlColors): Color = when {
    bg == "transparent" -> Color.Transparent; bg == "theme" || bg.isBlank() -> c.surface; else -> parseHexColor(bg, c.surface)
}
fun noteTextColor(bgColor: Color, c: BlColors): Color =
    if (bgColor.alpha < 0.45f) c.text else if (bgColor.luminance() > 0.48f) Color(0xFF111827) else Color(0xFFF3F4F6)

fun inverseContrastColor(bg: Color): Color { val c = if (bg.alpha < 0.4f) Color(0xFF141821) else bg; val l = c.luminance(); return if (kotlin.math.abs(l - 0.5f) < 0.14f) Color(0xFF00E5FF) else if (l > 0.48f) Color(0xFF000000) else Color(0xFFFFFFFF) }
val LocalBlColors = staticCompositionLocalOf { DarkPalette }
@Composable
fun BlNotesTheme(themeName: String, content: @Composable () -> Unit) {
    val sysDark = isSystemInDarkTheme()
    val c = when (themeName) { "dark" -> DarkPalette; "amoled" -> AmoledPalette; "light" -> LightPalette; else -> if (sysDark) DarkPalette else LightPalette }
    val m3 = if (c.isDark) darkColorScheme(primary = c.accent, onPrimary = c.accentContrast, primaryContainer = c.surfaceAlt,
        onPrimaryContainer = c.text, secondary = c.accent, onSecondary = c.accentContrast, background = c.bg, onBackground = c.text,
        surface = c.surface, onSurface = c.text, surfaceVariant = c.surfaceAlt, onSurfaceVariant = c.textMuted,
        surfaceContainer = c.surface, surfaceContainerHigh = c.surface, surfaceContainerHighest = c.surfaceAlt,
        outline = c.border, outlineVariant = c.border, error = c.danger)
    else lightColorScheme(primary = c.accent, onPrimary = c.accentContrast, primaryContainer = c.surfaceAlt,
        onPrimaryContainer = c.text, secondary = c.accent, onSecondary = c.accentContrast, background = c.bg, onBackground = c.text,
        surface = c.surface, onSurface = c.text, surfaceVariant = c.surfaceAlt, onSurfaceVariant = c.textMuted,
        surfaceContainer = c.surface, surfaceContainerHigh = c.surface, surfaceContainerHighest = c.surfaceAlt,
        outline = c.border, outlineVariant = c.border, error = c.danger)
    CompositionLocalProvider(LocalBlColors provides c) { MaterialTheme(colorScheme = m3, content = content) }
}
