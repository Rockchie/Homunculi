// Forge design tokens for Jetpack Compose. Generated from tokens.json; edit the tokens, not this file.
package design.forge

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

@Immutable
data class ForgeColors(
    val surfacePage: Color,
    val surface: Color,
    val surfaceRaised: Color,
    val surfaceSunken: Color,
    val text: Color,
    val textMuted: Color,
    val textSubtle: Color,
    val border: Color,
    val borderStrong: Color,
    val primary: Color,
    val primaryHover: Color,
    val onPrimary: Color,
    val primarySoft: Color,
    val primaryText: Color,
    val accent: Color,
    val accentHover: Color,
    val onAccent: Color,
    val success: Color,
    val successText: Color,
    val successSoft: Color,
    val onSuccess: Color,
    val info: Color,
    val infoText: Color,
    val infoSoft: Color,
    val onInfo: Color,
    val danger: Color,
    val dangerText: Color,
    val dangerSoft: Color,
    val onDanger: Color,
    val warning: Color,
    val warningText: Color,
    val warningSoft: Color,
    val onWarning: Color,
    val focusRing: Color,
    val scrim: Color,
)

val ForgeDarkColors = ForgeColors(
    surfacePage = Color(0xFF0B0B0B),
    surface = Color(0xFF161616),
    surfaceRaised = Color(0xFF1C1C1C),
    surfaceSunken = Color(0xFF000000),
    text = Color(0xFFF2F2F2),
    textMuted = Color(0xFF9A9A9A),
    textSubtle = Color(0xFF8A8A8A),
    border = Color(0xFF2A2A2A),
    borderStrong = Color(0xFF6B6B6B),
    primary = Color(0xFFFFFFFF),
    primaryHover = Color(0xFFE6E6E6),
    onPrimary = Color(0xFF000000),
    primarySoft = Color(0xFF2A2A2A),
    primaryText = Color(0xFFFFFFFF),
    accent = Color(0xFF2E2E2E),
    accentHover = Color(0xFF3A3A3A),
    onAccent = Color(0xFFFFFFFF),
    success = Color(0xFFFFFFFF),
    successText = Color(0xFFF2F2F2),
    successSoft = Color(0xFF2A2A2A),
    onSuccess = Color(0xFF000000),
    info = Color(0xFF9A9A9A),
    infoText = Color(0xFFF2F2F2),
    infoSoft = Color(0xFF2A2A2A),
    onInfo = Color(0xFF000000),
    danger = Color(0xFFF87171),
    dangerText = Color(0xFFFCA5A5),
    dangerSoft = Color(0xFF2A1010),
    onDanger = Color(0xFF000000),
    warning = Color(0xFFFBBF24),
    warningText = Color(0xFFFCD34D),
    warningSoft = Color(0xFF2A2006),
    onWarning = Color(0xFF000000),
    focusRing = Color(0xFFFFFFFF),
    scrim = Color(red = 0, green = 0, blue = 0, alpha = 184),
)

val ForgeLightColors = ForgeColors(
    surfacePage = Color(0xFFF7F7F7),
    surface = Color(0xFFFFFFFF),
    surfaceRaised = Color(0xFFFFFFFF),
    surfaceSunken = Color(0xFFEDEDED),
    text = Color(0xFF0B0B0B),
    textMuted = Color(0xFF555555),
    textSubtle = Color(0xFF6B6B6B),
    border = Color(0xFFE3E3E3),
    borderStrong = Color(0xFF6B6B6B),
    primary = Color(0xFF0B0B0B),
    primaryHover = Color(0xFF2A2A2A),
    onPrimary = Color(0xFFFFFFFF),
    primarySoft = Color(0xFFEDEDED),
    primaryText = Color(0xFF000000),
    accent = Color(0xFFE3E3E3),
    accentHover = Color(0xFFD4D4D4),
    onAccent = Color(0xFF0B0B0B),
    success = Color(0xFF0B0B0B),
    successText = Color(0xFF0B0B0B),
    successSoft = Color(0xFFEDEDED),
    onSuccess = Color(0xFFFFFFFF),
    info = Color(0xFF555555),
    infoText = Color(0xFF0B0B0B),
    infoSoft = Color(0xFFEDEDED),
    onInfo = Color(0xFFFFFFFF),
    danger = Color(0xFFB91C1C),
    dangerText = Color(0xFF991B1B),
    dangerSoft = Color(0xFFFEF2F2),
    onDanger = Color(0xFFFFFFFF),
    warning = Color(0xFFA16207),
    warningText = Color(0xFF854D0E),
    warningSoft = Color(0xFFFEFCE8),
    onWarning = Color(0xFFFFFFFF),
    focusRing = Color(0xFF000000),
    scrim = Color(red = 11, green = 11, blue = 11, alpha = 122),
)

fun ForgeColors.toDarkMaterial(): ColorScheme = darkColorScheme(
    primary = primary,
    onPrimary = onPrimary,
    primaryContainer = primarySoft,
    onPrimaryContainer = text,
    secondary = accent,
    onSecondary = onAccent,
    secondaryContainer = accent,
    onSecondaryContainer = onAccent,
    background = surfacePage,
    onBackground = text,
    surface = surfacePage,
    onSurface = text,
    surfaceVariant = surfaceSunken,
    onSurfaceVariant = textMuted,
    surfaceContainer = surface,
    surfaceContainerHigh = surfaceRaised,
    outline = borderStrong,
    outlineVariant = border,
    error = danger,
    onError = onDanger,
    errorContainer = dangerSoft,
    onErrorContainer = dangerText,
    scrim = scrim,
)

fun ForgeColors.toLightMaterial(): ColorScheme = lightColorScheme(
    primary = primary,
    onPrimary = onPrimary,
    primaryContainer = primarySoft,
    onPrimaryContainer = text,
    secondary = accent,
    onSecondary = onAccent,
    secondaryContainer = accent,
    onSecondaryContainer = onAccent,
    background = surfacePage,
    onBackground = text,
    surface = surfacePage,
    onSurface = text,
    surfaceVariant = surfaceSunken,
    onSurfaceVariant = textMuted,
    surfaceContainer = surface,
    surfaceContainerHigh = surfaceRaised,
    outline = borderStrong,
    outlineVariant = border,
    error = danger,
    onError = onDanger,
    errorContainer = dangerSoft,
    onErrorContainer = dangerText,
    scrim = scrim,
)

object ForgeSpace {
    val s0 = 0.dp
    val s1 = 4.dp
    val s2 = 8.dp
    val s3 = 12.dp
    val s4 = 16.dp
    val s5 = 20.dp
    val s6 = 24.dp
    val s8 = 32.dp
    val s10 = 40.dp
    val s12 = 48.dp
    val s16 = 64.dp
}

object ForgeRadius {
    val none = 0.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 20.dp
    val xl = 28.dp
    // radius-full: use CircleShape or RoundedCornerShape(50)
}

object ForgeElevation {
    // Cards stay at 0dp, as in MonoField; use surface tone to separate them.
    val level0 = 0.dp
    val level1 = 0.dp
    val level2 = 3.dp
    val level3 = 6.dp
    val level4 = 12.dp
}

object ForgeMotion {
    const val fastMs = 120
    const val baseMs = 200
    const val slowMs = 320
}

// Bound Sans and Bound Mono (boundtype.dev, SIL OFL 1.1). Put bound_sans.ttf and bound_mono.ttf in res/font
// and ship OFL.txt with the app (assets/licenses/OFL.txt plus an entry on the licenses screen).
// Weights come from the variable wght axis; dark theme thins strokes with GRAD -65, which never changes widths.
// Variation settings need API 26+; older devices get the regular weight.
@OptIn(ExperimentalTextApi::class)
fun boundFamily(resId: Int, grad: Float, opsz: Float = 14f): FontFamily = FontFamily(
    listOf(300, 400, 500, 600, 700).map { w ->
        Font(
            resId = resId,
            weight = FontWeight(w),
            variationSettings = FontVariation.Settings(
                FontVariation.weight(w),
                FontVariation.Setting("GRAD", grad),
                FontVariation.Setting("opsz", opsz),
            ),
        )
    }
)

class ForgeFonts(val sans: FontFamily, val mono: FontFamily, val monoMicro: FontFamily)

/** Call with R.font.bound_sans and R.font.bound_mono. Micro labels (eyebrow) keep GRAD 0 so thin stems hold at 11sp. */
fun forgeFonts(sansRes: Int, monoRes: Int, dark: Boolean): ForgeFonts {
    val grad = if (dark) -65f else 0f
    return ForgeFonts(boundFamily(sansRes, grad), boundFamily(monoRes, grad), boundFamily(monoRes, 0f, opsz = 8f))
}

class ForgeType(f: ForgeFonts) {
    val displayLg = TextStyle(fontFamily = f.sans, fontSize = 48.sp, lineHeight = 52.sp, fontWeight = FontWeight.W600, letterSpacing = (-0.045).em)
    val display = TextStyle(fontFamily = f.sans, fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.W600, letterSpacing = (-0.03).em)
    val headline = TextStyle(fontFamily = f.sans, fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.W600, letterSpacing = (-0.015).em)
    val titleLg = TextStyle(fontFamily = f.sans, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.W600, letterSpacing = (-0.01).em)
    val title = TextStyle(fontFamily = f.sans, fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.W600)
    val bodyLg = TextStyle(fontFamily = f.sans, fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.W400)
    val body = TextStyle(fontFamily = f.sans, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.W400)
    val bodySm = TextStyle(fontFamily = f.sans, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.W400)
    val label = TextStyle(fontFamily = f.sans, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.W500)
    val labelSm = TextStyle(fontFamily = f.sans, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.W500)
    val eyebrow = TextStyle(fontFamily = f.monoMicro, fontSize = 11.sp, lineHeight = 16.sp, fontWeight = FontWeight.W500, letterSpacing = (0.08).em)
    val code = TextStyle(fontFamily = f.mono, fontSize = 13.sp, lineHeight = 20.sp, fontWeight = FontWeight.W400)
    val numeric = TextStyle(fontFamily = f.sans, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.W500)
    val numericLg = TextStyle(fontFamily = f.sans, fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.W600, letterSpacing = (-0.01).em)
}

fun ForgeType.toMaterial(): Typography = Typography(
    displayLarge = displayLg,
    displayMedium = display,
    headlineSmall = headline,
    titleLarge = titleLg,
    titleMedium = title,
    bodyLarge = bodyLg,
    bodyMedium = body,
    bodySmall = bodySm,
    labelLarge = label,
    labelSmall = labelSm,
)
