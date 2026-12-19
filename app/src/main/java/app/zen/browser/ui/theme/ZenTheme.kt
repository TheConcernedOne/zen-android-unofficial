/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */

package app.zen.browser.ui.theme

import android.app.Activity
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zen.browser.ZenBrowserApp
import app.zen.browser.prefs.PrefKeys

// ---------------------------------------------------------------------------------------------------------------
// Tokens. Every screen takes spacing, radii, sizes, elevation and motion from here; colours and type come from
// MaterialTheme, which ZenTheme fills with the Zen roles below.
// ---------------------------------------------------------------------------------------------------------------

object ZenSpacing {
    val xxs = 2.dp
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
    val xxxl = 48.dp
}

object ZenRadius {
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 24.dp
    val pill = 100.dp
}

object ZenElevation {
    val flat = 0.dp
    val raised = 1.dp
    val overlay = 3.dp
    val modal = 6.dp
}

object ZenSize {
    /** Minimum touch target (WCAG 2.5.8 / Material). */
    val touchTarget = 48.dp
    val toolbar = 56.dp
    val addressBar = 44.dp
    val icon = 24.dp
    val iconSmall = 18.dp
    val favicon = 28.dp
    val tabRow = 56.dp
    val progress = 2.dp
}

/** Motion: short, ease-out, no overshoot. All durations collapse to 0 when motion is reduced. */
@Immutable
data class ZenMotionSpec(val reduced: Boolean) {
    val shortMs = if (reduced) 0 else 120
    val mediumMs = if (reduced) 0 else 220
    val longMs = if (reduced) 0 else 300

    fun <T> fast(): FiniteAnimationSpec<T> = if (reduced) snap() else tween(shortMs, easing = Standard)
    fun <T> standard(): FiniteAnimationSpec<T> = if (reduced) snap() else tween(mediumMs, easing = Standard)
    fun <T> emphasized(): FiniteAnimationSpec<T> = if (reduced) snap() else tween(longMs, easing = Emphasized)
    fun <T> exit(): FiniteAnimationSpec<T> = if (reduced) snap() else tween(shortMs, easing = Exit)

    companion object {
        /** Quick start, long soft settle. */
        val Emphasized = CubicBezierEasing(0.1f, 0.9f, 0.2f, 1f)
        val Standard = CubicBezierEasing(0.2f, 0f, 0f, 1f)
        val Exit = CubicBezierEasing(0.3f, 0f, 1f, 1f)
    }
}

val LocalZenMotion = staticCompositionLocalOf { ZenMotionSpec(reduced = false) }
val LocalZenChrome = staticCompositionLocalOf { ZenDarkChrome }

/** The app's light or dark chrome, never the private one: for screens that sit beside a private page but are not part of it. */
val LocalZenBaseChrome = staticCompositionLocalOf { ZenDarkChrome }

/** Read motion tokens in composables: `ZenTheme.motion.standard()`. */
object ZenTheme {
    val motion: ZenMotionSpec
        @Composable get() = LocalZenMotion.current
    val chrome: ZenChromeColors
        @Composable get() = LocalZenChrome.current
}

// ---------------------------------------------------------------------------------------------------------------
// Colour. A nod to Zen desktop: the chrome sits on a calm tinted gradient "ground" (graphite at night, warm stone
// by day), the page floats on it as a rounded card, and controls are translucent layers of the text colour on
// that ground. One accent (peach unless the user picks another) marks only what is live or can be pressed.
// ---------------------------------------------------------------------------------------------------------------

/** Zen is dark by default; light colours are opt-in (Settings > Miscellaneous > Light colours). */
enum class ThemeMode(val pref: String, val label: String) {
    DARK("dark", "Off"),
    SYSTEM("system", "Follow system"),
    LIGHT("light", "Always");

    companion object {
        val DEFAULT = DARK
        fun fromPref(value: String?) = entries.firstOrNull { it.pref == value } ?: DEFAULT
    }
}

/**
 * The chrome around the page: the gradient ground (top to bottom of the window) and the translucent layers
 * controls are drawn with. Read through [ZenTheme.chrome].
 */
@Immutable
data class ZenChromeColors(
    val ground: List<Color>,
    /** Resting control fill on the ground (address field, ring button). */
    val layer: Color,
    /** Pressed, focused or selected fill on the ground. */
    val layerStrong: Color,
    /** Hairline around the floating page card. */
    val cardEdge: Color,
    /** Opaque equivalents of the layers, for things that move over other content (tab cards being dragged). */
    val tile: Color,
    val tileStrong: Color,
    val isPrivate: Boolean = false,
) {
    /** The ground for a box whose top sits [offsetY] px below the top of a window [height] px tall. */
    fun groundBrush(height: Float, offsetY: Float = 0f): Brush =
        Brush.verticalGradient(ground, startY = -offsetY, endY = height - offsetY)
}

val ZenDarkChrome = ZenChromeColors(
    ground = listOf(Color(0xFF221E25), Color(0xFF1B191D), Color(0xFF251F24)),
    layer = Color(0x14FFFFFF),
    layerStrong = Color(0x26FFFFFF),
    cardEdge = Color(0x14FFFFFF),
    tile = Color(0xFF2B282D),
    tileStrong = Color(0xFF38353A),
)

val ZenLightChrome = ZenChromeColors(
    ground = listOf(Color(0xFFF2ECE8), Color(0xFFEDE6E2), Color(0xFFE6DDD9)),
    layer = Color(0x0F231E22),
    layerStrong = Color(0x1F231E22),
    cardEdge = Color(0x17231E22),
    tile = Color(0xFFE3DCD8),
    tileStrong = Color(0xFFD8D0CC),
)

/** Fixed private colours: the same Zen grammar in deep plum, never the regular palette. */
object ZenPrivateColors {
    val Surface = Color(0xFF21132F)
    val Toolbar = Color(0xFF30203F)
    val Address = Color(0xFF483258)
    val AddressFocused = Color(0xFF59416B)
    val OnSurface = Color(0xFFF5EDFF)
    val OnSurfaceVariant = Color(0xFFDDCBEA)
    val Accent = Color(0xFFDDB8FF)
}

val ZenPrivateChrome = ZenChromeColors(
    ground = listOf(Color(0xFF34204A), Color(0xFF261636), Color(0xFF2E1B40)),
    layer = Color(0x1AF5EDFF),
    layerStrong = Color(0x30F5EDFF),
    cardEdge = Color(0x24DDB8FF),
    tile = Color(0xFF3A2B49),
    tileStrong = Color(0xFF4D3F5B),
    isPrivate = true,
)

val ZenPrivateColorScheme: ColorScheme = darkColorScheme(
    primary = ZenPrivateColors.Accent,
    onPrimary = Color(0xFF3D1B58),
    primaryContainer = Color(0xFF55346E),
    onPrimaryContainer = ZenPrivateColors.OnSurface,
    secondaryContainer = ZenPrivateColors.AddressFocused,
    onSecondaryContainer = ZenPrivateColors.OnSurface,
    tertiaryContainer = ZenPrivateColors.Address,
    onTertiaryContainer = ZenPrivateColors.OnSurface,
    background = ZenPrivateColors.Surface,
    onBackground = ZenPrivateColors.OnSurface,
    surface = ZenPrivateColors.Surface,
    onSurface = ZenPrivateColors.OnSurface,
    onSurfaceVariant = ZenPrivateColors.OnSurfaceVariant,
    surfaceContainerLowest = ZenPrivateColors.Surface,
    surfaceContainerLow = ZenPrivateColors.Toolbar,
    surfaceContainer = ZenPrivateColors.Toolbar,
    surfaceContainerHigh = ZenPrivateColors.Address,
    surfaceContainerHighest = ZenPrivateColors.AddressFocused,
    outline = Color(0xFF9A88A8),
    outlineVariant = Color(0xFF4A3760),
)

/** Warm stone by day. The page card is the brightest surface; containers step down towards the ground. */
val ZenLightColors: ColorScheme = lightColorScheme(
    primary = Color(0xFF9A4F28),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDCC6),
    onPrimaryContainer = Color(0xFF3A1906),
    secondary = Color(0xFF6E5B54),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF1DED6),
    onSecondaryContainer = Color(0xFF271914),
    tertiary = Color(0xFF5E5791),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFE5DEFF),
    onTertiaryContainer = Color(0xFF1A1349),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFEDE6E2),
    onBackground = Color(0xFF231E22),
    surface = Color(0xFFFCFAF8),
    onSurface = Color(0xFF231E22),
    surfaceVariant = Color(0xFFEAE1DD),
    onSurfaceVariant = Color(0xFF5A5156),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF4EFEC),
    surfaceContainer = Color(0xFFEDE6E2),
    surfaceContainerHigh = Color(0xFFE5DDD9),
    surfaceContainerHighest = Color(0xFFDCD3CF),
    surfaceDim = Color(0xFFDCD3CF),
    surfaceBright = Color(0xFFFCFAF8),
    outline = Color(0xFF857A80),
    outlineVariant = Color(0xFFD3C8C4),
    inverseSurface = Color(0xFF38322F),
    inverseOnSurface = Color(0xFFF8EFEB),
    inversePrimary = Color(0xFFF4B48A),
    scrim = Color(0xFF000000),
)

/** Graphite at night, with a peach accent. */
val ZenDarkColors: ColorScheme = darkColorScheme(
    primary = Color(0xFFF4B48A),
    onPrimary = Color(0xFF4A2612),
    primaryContainer = Color(0xFF6B3B20),
    onPrimaryContainer = Color(0xFFFFDCC6),
    secondary = Color(0xFFD6C2BB),
    onSecondary = Color(0xFF3B2D28),
    secondaryContainer = Color(0xFF463A37),
    onSecondaryContainer = Color(0xFFF3DED6),
    tertiary = Color(0xFFC9C0E8),
    onTertiary = Color(0xFF302A4B),
    tertiaryContainer = Color(0xFF3F3A58),
    onTertiaryContainer = Color(0xFFE5DEFF),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF1B191D),
    onBackground = Color(0xFFEDE7EC),
    surface = Color(0xFF211E24),
    onSurface = Color(0xFFEDE7EC),
    surfaceVariant = Color(0xFF3E383F),
    onSurfaceVariant = Color(0xFFB8AFB6),
    surfaceContainerLowest = Color(0xFF141215),
    surfaceContainerLow = Color(0xFF1B191D),
    surfaceContainer = Color(0xFF1F1C21),
    surfaceContainerHigh = Color(0xFF2A262C),
    surfaceContainerHighest = Color(0xFF353037),
    surfaceDim = Color(0xFF1B191D),
    surfaceBright = Color(0xFF3B363D),
    outline = Color(0xFF8D8389),
    outlineVariant = Color(0xFF3E383F),
    inverseSurface = Color(0xFFEDE7EC),
    inverseOnSurface = Color(0xFF322E33),
    inversePrimary = Color(0xFF9A4F28),
    scrim = Color(0xFF000000),
)

/** Material 3 type scale with slightly tighter titles for dense browser chrome. */
private val ZenTypography = Typography().let { base ->
    base.copy(
        titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = base.labelLarge.copy(fontWeight = FontWeight.SemiBold),
    )
}

private val ZenShapes = Shapes(
    extraSmall = RoundedCornerShape(ZenRadius.s / 2),
    small = RoundedCornerShape(ZenRadius.s),
    medium = RoundedCornerShape(ZenRadius.m),
    large = RoundedCornerShape(ZenRadius.l),
    extraLarge = RoundedCornerShape(ZenRadius.xl),
)

/** Style for the address field; matches bodyLarge but never scales below a readable size. */
val AddressTextStyle = TextStyle(fontSize = 16.sp, lineHeight = 22.sp)

@Composable
fun ZenTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val prefs = remember(context) { (context.applicationContext as ZenBrowserApp).preferencesRepository }
    val modePref by remember(prefs) { prefs.observe(PrefKeys.THEME, ThemeMode.DEFAULT.pref) }.observeAsState()
    val accentPref by remember(prefs) { prefs.observe(PrefKeys.PALETTE, ZenAccent.DEFAULT.pref) }.observeAsState()
    val reduceMotionPref by remember(prefs) { prefs.observe(PrefKeys.REDUCE_MOTION, false) }.observeAsState(false)

    val dark = when (ThemeMode.fromPref(modePref)) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val accent = ZenAccent.fromPref(accentPref)
    val colors = remember(accent, dark) { accent.apply(if (dark) ZenDarkColors else ZenLightColors, dark) }
    val chrome = if (dark) ZenDarkChrome else ZenLightChrome
    val systemAnimationsOff = remember(context) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    val motion = remember(reduceMotionPref, systemAnimationsOff) {
        ZenMotionSpec(reduced = reduceMotionPref || systemAnimationsOff)
    }

    // System bars stay transparent over our own surfaces; only their icon colour follows the theme.
    val activity = context as? Activity
    DisposableEffect(dark, activity) {
        (activity as? ComponentActivity)?.enableEdgeToEdge(
            statusBarStyle = if (dark) SystemBarStyle.dark(Color.Transparent.toArgbInt())
            else SystemBarStyle.light(Color.Transparent.toArgbInt(), Color.Transparent.toArgbInt()),
            navigationBarStyle = if (dark) SystemBarStyle.dark(Color.Transparent.toArgbInt())
            else SystemBarStyle.light(Color.Transparent.toArgbInt(), Color.Transparent.toArgbInt()),
        )
        onDispose { }
    }

    CompositionLocalProvider(LocalZenMotion provides motion, LocalZenChrome provides chrome, LocalZenBaseChrome provides chrome) {
        MaterialTheme(colorScheme = colors, typography = ZenTypography, shapes = ZenShapes, content = content)
    }
}

private fun Color.toArgbInt(): Int = android.graphics.Color.argb(
    (alpha * 255).toInt(), (red * 255).toInt(), (green * 255).toInt(), (blue * 255).toInt()
)
