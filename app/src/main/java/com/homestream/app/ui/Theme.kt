package com.homestream.app.ui

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.homestream.app.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

private val Manrope = FontFamily(
    Font(R.font.manrope_regular, FontWeight.Normal),
    Font(R.font.manrope_medium, FontWeight.Medium),
    Font(R.font.manrope_semibold, FontWeight.SemiBold),
    Font(R.font.manrope_bold, FontWeight.Bold),
    Font(R.font.manrope_extrabold, FontWeight.ExtraBold),
)

/** One complete palette for the whole app. */
@Immutable
data class AppTheme(
    val id: String,
    val name: String,
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val accent: Color,
    val onAccent: Color,
    val light: Boolean = false,
)

object AppThemes {
    val all: List<AppTheme> = listOf(
        AppTheme(
            id = "midnight", name = "Midnight Blue",
            background = Color(0xFF0C0C0E), surface = Color(0xFF161619), surfaceVariant = Color(0xFF242429),
            accent = Color(0xFF6EA1FF), onAccent = Color(0xFF04132E),
        ),
        AppTheme(
            id = "obsidian", name = "Obsidian Dark",
            background = Color(0xFF121212), surface = Color(0xFF1B1B20), surfaceVariant = Color(0xFF2A2A31),
            accent = Color(0xFF7AA2FF), onAccent = Color(0xFF0B1226),
        ),
        AppTheme("daylight", "Daylight", Color(0xFFF7F8FB), Color.White, Color(0xFFE6E9F2), Color(0xFF2952CC), Color.White, light = true),
        AppTheme("system", "Match phone", Color(0xFF121212), Color(0xFF1B1B20), Color(0xFF2A2A31), Color(0xFF7AA2FF), Color(0xFF0B1226)),
        AppTheme(
            id = "amoled", name = "AMOLED Pure Black",
            background = Color(0xFF000000), surface = Color(0xFF0B0B0B), surfaceVariant = Color(0xFF1A1A1A),
            accent = Color(0xFFEDEDED), onAccent = Color(0xFF000000),
        ),
        AppTheme(
            id = "emerald", name = "Emerald Night",
            background = Color(0xFF07130E), surface = Color(0xFF0E1F17), surfaceVariant = Color(0xFF183226),
            accent = Color(0xFF34D399), onAccent = Color(0xFF032016),
        ),
        AppTheme(
            id = "sunset", name = "Sunset Pulse",
            background = Color(0xFF190E13), surface = Color(0xFF24141B), surfaceVariant = Color(0xFF38202B),
            accent = Color(0xFFFF8A5B), onAccent = Color(0xFF2A0F04),
        ),
        AppTheme(
            id = "crimson", name = "Crimson Studio",
            background = Color(0xFF130A0C), surface = Color(0xFF1E0F12), surfaceVariant = Color(0xFF301820),
            accent = Color(0xFFFF4D6D), onAccent = Color(0xFF2A0610),
        ),
        AppTheme(
            id = "ocean", name = "Deep Ocean",
            background = Color(0xFF06121C), surface = Color(0xFF0C1D2C), surfaceVariant = Color(0xFF163048),
            accent = Color(0xFF38BDF8), onAccent = Color(0xFF031825),
        ),
        AppTheme(
            id = "violet", name = "Violet Haze",
            background = Color(0xFF110C1C), surface = Color(0xFF1B142B), surfaceVariant = Color(0xFF2C2145),
            accent = Color(0xFFB794F6), onAccent = Color(0xFF1C0B36),
        ),
    )

    /** Unknown or unset ids (including the old "default") fall back to the first theme. */
    fun byId(id: String): AppTheme = all.firstOrNull { it.id == id } ?: all.first()
}

@Composable
fun HomeStreamTheme(theme: AppTheme = AppThemes.all.first(), content: @Composable () -> Unit) {
    val t = if (theme.id != "system" || isSystemInDarkTheme()) theme else AppThemes.byId("daylight")
    val ink = if (t.light) Color(0xFF14161C) else Color.White
    val scheme = (if (t.light) lightColorScheme() else darkColorScheme()).copy(
        primary = t.accent, onPrimary = t.onAccent,
        background = t.background, onBackground = ink,
        surface = t.surface, onSurface = ink,
        surfaceVariant = t.surfaceVariant,
        onSurfaceVariant = if (t.light) Color(0xFF50545F) else Color(0xFFB3B3B3),
        surfaceContainer = t.surface, surfaceContainerHigh = t.surfaceVariant,
    )
    val view = LocalView.current
    DisposableEffect(t.light) {
        val bars = (view.context as? Activity)?.window?.let { WindowCompat.getInsetsController(it, view) }
        val before = bars?.isAppearanceLightStatusBars ?: false
        bars?.isAppearanceLightStatusBars = t.light
        bars?.isAppearanceLightNavigationBars = t.light
        onDispose {
            bars?.isAppearanceLightStatusBars = before
            bars?.isAppearanceLightNavigationBars = before
        }
    }
    val base = Typography()
    fun TextStyle.manrope(weight: FontWeight? = null) =
        copy(fontFamily = Manrope, fontWeight = weight ?: fontWeight)
    val type = Typography(
        displayLarge = base.displayLarge.manrope(FontWeight.ExtraBold),
        displayMedium = base.displayMedium.manrope(FontWeight.ExtraBold),
        displaySmall = base.displaySmall.manrope(FontWeight.ExtraBold),
        headlineLarge = base.headlineLarge.manrope(FontWeight.ExtraBold),
        headlineMedium = base.headlineMedium.manrope(FontWeight.ExtraBold).copy(letterSpacing = (-0.8).sp),
        headlineSmall = base.headlineSmall.manrope(FontWeight.ExtraBold).copy(letterSpacing = (-0.5).sp),
        titleLarge = base.titleLarge.manrope(FontWeight.Bold).copy(letterSpacing = (-0.3).sp),
        titleMedium = base.titleMedium.manrope(FontWeight.Bold),
        titleSmall = base.titleSmall.manrope(FontWeight.SemiBold),
        bodyLarge = base.bodyLarge.manrope(FontWeight.Medium),
        bodyMedium = base.bodyMedium.manrope(),
        bodySmall = base.bodySmall.manrope(),
        labelLarge = base.labelLarge.manrope(FontWeight.SemiBold),
        labelMedium = base.labelMedium.manrope(FontWeight.SemiBold),
        labelSmall = base.labelSmall.manrope(FontWeight.SemiBold),
    )
    val shapes = Shapes(
        extraSmall = RoundedCornerShape(6.dp),
        small = RoundedCornerShape(8.dp),
        medium = RoundedCornerShape(10.dp),
        large = RoundedCornerShape(14.dp),
        extraLarge = RoundedCornerShape(20.dp),
    )
    MaterialTheme(colorScheme = scheme, typography = type, shapes = shapes, content = content)
}
