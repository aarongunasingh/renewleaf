package io.github.aarongunasingh.renewleaf.ui

import android.app.UiModeManager
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.aarongunasingh.renewleaf.R

/** Light values are sampled from the reference; dark ones too where a dark screen was shown, otherwise derived. */
@Immutable
data class Palette(
    val background: Color, val card: Color, val sheetUnder: Color, val glass: Color, val glassEdge: Color, val glassRim: Color,
    val title: Color, val ink: Color, val ink2: Color, val ink3: Color, val cents: Color, val subtitle: Color,
    val year: Color, val muted: Color, val faint: Color, val chevron: Color, val hairline: Color,
    val selected: Color, val check: Color, val up: Color, val upBg: Color, val down: Color, val downBg: Color,
    val danger: Color, val shadow: Color, val paper: Color, val paperShade: Color, val isDark: Boolean,
)

private val Light = Palette(
    background = Color(0xFFF0EFEB), card = Color(0xFFFFFEFC), sheetUnder = Color(0xFFF9F8F6), glass = Color(0xFFF7F6F2),
    glassEdge = Color(0x40221E18), glassRim = Color.White,
    title = Color.Black, ink = Color(0xFF443E36), ink2 = Color(0xFF66615A), ink3 = Color(0xFF7F7A74), cents = Color(0xFF7D7971),
    subtitle = Color(0xFF746F68), year = Color(0xFF8F8B85), muted = Color(0xFF7F7A74), faint = Color(0xFFCCCAC6),
    chevron = Color(0xFF78746D), hairline = Color(0xFFDCDAD5), selected = Color(0xFFE3E2DE), check = Color(0xFF3D8B64),
    up = Color(0xFFB4483A), upBg = Color(0xFFF3DFDB), down = Color(0xFF2F7D57), downBg = Color(0xFFDBEBE2),
    danger = Color(0xFFC23B2E), shadow = Color(0xFF3A342B), paper = Color(0xFFF6F5F3), paperShade = Color(0xFFCBC9C6), isDark = false,
)

private val Dark = Palette(
    background = Color(0xFF141210), card = Color(0xFF221F1C), sheetUnder = Color(0xFF1C1A17), glass = Color(0xFF24211E),
    glassEdge = Color(0x33FFFFFF), glassRim = Color(0x1FFFFFFF),
    title = Color.White, ink = Color(0xFFF2EDE7), ink2 = Color(0xFFC9C3BD), ink3 = Color(0xFFA8A39D), cents = Color(0xFFA8A39D),
    subtitle = Color(0xFFB5AFA8), year = Color(0xFF9B958E), muted = Color(0xFFA39D96), faint = Color(0xFF57524C),
    chevron = Color(0xFF9B958E), hairline = Color(0xFF35312D), selected = Color(0xFF3A3632), check = Color(0xFF63BE92),
    up = Color(0xFFF08A7C), upBg = Color(0xFF3B2320), down = Color(0xFF6FC79B), downBg = Color(0xFF1D3227),
    danger = Color(0xFFF08A7C), shadow = Color.Black, paper = Color(0xFF2A2724), paperShade = Color(0xFF171513), isDark = true,
)

val LocalPalette = staticCompositionLocalOf { Light }
val LocalCurrency = staticCompositionLocalOf { "$" }

/** True while app lock is on, so sheets block screenshots along with the main window. */
val LocalSecure = staticCompositionLocalOf { false }

/**
 * Open Runde stands in for SF Pro Rounded and Inter for SF Pro, which may only be used on Apple platforms.
 * Sizes and tracking are fitted so words come out the same width and height as in the reference.
 */
object Type {
    private val runde = FontFamily(
        Font(R.font.runde_regular, FontWeight.Normal), Font(R.font.runde_medium, FontWeight.Medium),
        Font(R.font.runde_semibold, FontWeight.SemiBold), Font(R.font.runde_bold, FontWeight.Bold),
    )
    private fun rounded(size: Double, weight: FontWeight, tracking: Double = 0.0) =
        TextStyle(fontFamily = runde, fontSize = size.sp, fontWeight = weight, letterSpacing = tracking.em)

    val nav = TextStyle(fontFamily = FontFamily(Font(R.font.inter_semibold)), fontWeight = FontWeight.SemiBold, fontSize = 16.4.sp, letterSpacing = (-0.005).em)
    val sheetTitle = rounded(16.4, FontWeight.SemiBold)
    val digits = rounded(70.8, FontWeight.Bold, -0.055)
    val symbol = rounded(37.6, FontWeight.SemiBold)
    val cents = rounded(33.3, FontWeight.SemiBold, -0.035)
    val subtitle = rounded(15.2, FontWeight.SemiBold)
    val month = rounded(20.55, FontWeight.Bold, -0.015)
    val year = rounded(20.1, FontWeight.Medium, -0.015)
    val weekday = rounded(11.65, FontWeight.Medium)
    val day = rounded(14.9, FontWeight.SemiBold, -0.02)
    val badge = rounded(9.6, FontWeight.Bold)
    val section = rounded(20.4, FontWeight.Bold, -0.01)
    val chip = rounded(12.6, FontWeight.SemiBold, -0.01)
    val rowTitle = rounded(15.5, FontWeight.SemiBold, -0.01)
    val rowDetail = rounded(12.45, FontWeight.Medium)
    val price = rounded(17.2, FontWeight.SemiBold)
    val body = rounded(15.4, FontWeight.Medium)
    val note = rounded(12.8, FontWeight.Normal)
    val label = rounded(12.0, FontWeight.Medium, 0.01)
    val button = rounded(16.0, FontWeight.SemiBold)
}

@Composable
fun RenewleafTheme(dark: Boolean = isSystemInDarkTheme(), currency: String = "$", content: @Composable () -> Unit) {
    val context = LocalContext.current
    // Some of the reference's greys are about 3.7:1. Raising the contrast in the phone's settings swaps them for a darker one.
    val raised = remember { Build.VERSION.SDK_INT >= 34 && context.getSystemService(UiModeManager::class.java).contrast > 0f }
    val palette = (if (dark) Dark else Light).run { if (raised) copy(ink3 = ink2, cents = ink2, subtitle = ink2, year = ink2, muted = ink2, chevron = ink2) else this }
    val scheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = palette.ink, onPrimary = palette.card, primaryContainer = palette.selected, onPrimaryContainer = palette.ink,
        surface = palette.background, onSurface = palette.ink, onSurfaceVariant = palette.muted, background = palette.background,
        surfaceContainer = palette.card, surfaceContainerHigh = palette.card, surfaceContainerHighest = palette.selected,
        secondaryContainer = palette.selected, onSecondaryContainer = palette.ink, outline = palette.chevron, outlineVariant = palette.hairline,
        error = palette.danger,
    )
    val density = LocalDensity.current
    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(
            LocalPalette provides palette,
            LocalCurrency provides currency,
            // Text follows the system size up to 1.5x, past which the calendar and totals stop fitting.
            LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.5f)),
            content = content,
        )
    }
}
