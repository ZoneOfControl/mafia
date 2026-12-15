package ua.mafia.game

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Dangerous
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocalPolice
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.TheaterComedy
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import ua.mafia.game.res.Res

/** Кольори активної теми (див. [Look]). Значення залежать від теми, тому це геттери. */
object Palette {
    val gold get() = LookState.look.colors.accent
    val red get() = LookState.look.colors.red
    val blue get() = LookState.look.colors.blue
    val purple get() = LookState.look.colors.purple
    val muted get() = LookState.look.colors.muted
    val green get() = LookState.look.colors.green
    val text get() = LookState.look.colors.text
    val civilian get() = LookState.look.colors.civ
}

val Role.icon: ImageVector get() = when (this) {
    Role.CIVILIAN -> Icons.Filled.Person
    Role.MAFIA -> Icons.Filled.TheaterComedy
    Role.DON -> Icons.Filled.WorkspacePremium
    Role.SHERIFF -> Icons.Filled.LocalPolice
    Role.DOCTOR -> Icons.Filled.MedicalServices
    Role.LOVER -> Icons.Filled.Favorite
    Role.MANIAC -> Icons.Filled.Dangerous
    Role.JOURNALIST -> Icons.Filled.Newspaper
    Role.LAWYER -> Icons.Filled.Gavel
    Role.SERGEANT -> Icons.Filled.Badge
    Role.IMMORTAL -> Icons.Filled.Shield
    Role.KAMIKAZE -> Icons.Filled.LocalFireDepartment
    Role.WITNESS -> Icons.Filled.Visibility
    Role.WEREWOLF -> Icons.Filled.Pets
}

val Role.color: Color get() = when (team) {
    Team.MAFIA -> Palette.red
    Team.MANIAC -> Palette.purple
    Team.TOWN -> if (this == Role.CIVILIAN) Palette.civilian else Palette.blue
}

/** Колір аватарки за іменем. */
fun avatarColor(seed: String): Color {
    val colors = listOf(0xFFE57373, 0xFFF06292, 0xFFBA68C8, 0xFF9575CD, 0xFF7986CB, 0xFF64B5F6, 0xFF4DD0E1,
        0xFF4DB6AC, 0xFF81C784, 0xFFAED581, 0xFFFFD54F, 0xFFFFB74D, 0xFFFF8A65, 0xFFA1887F)
    return Color(colors[(seed.hashCode() and 0x7fffffff) % colors.size])
}

@Composable
fun MafiaTheme(look: Look, content: @Composable () -> Unit) {
    val f = lookFonts(look)
    val c = look.colors
    val base = Typography()
    val glow = when (look) {
        Look.NEON -> Shadow(c.accent.copy(alpha = .85f), Offset.Zero, 14f)
        Look.CHICAGO, Look.CINEMA -> Shadow(Color.Black.copy(alpha = .7f), Offset(0f, 2f), 6f)
        else -> null
    }
    fun TextStyle.d() = copy(fontFamily = f.display, shadow = glow)
    fun TextStyle.b() = copy(fontFamily = f.body)
    fun TextStyle.l() = copy(fontFamily = f.label, letterSpacing = if (look == Look.CASE) letterSpacing else 1.2.sp)
    val typo = Typography(
        displayLarge = base.displayLarge.d(), displayMedium = base.displayMedium.d(), displaySmall = base.displaySmall.d(),
        headlineLarge = base.headlineLarge.d(), headlineMedium = base.headlineMedium.d(), headlineSmall = base.headlineSmall.d(),
        titleLarge = base.titleLarge.d(), titleMedium = base.titleMedium.d(), titleSmall = base.titleSmall.l(),
        bodyLarge = base.bodyLarge.b(), bodyMedium = base.bodyMedium.b(), bodySmall = base.bodySmall.b(),
        labelLarge = base.labelLarge.l(), labelMedium = base.labelMedium.l(), labelSmall = base.labelSmall.l(),
    )
    val scheme = if (look.lightPanel) lightColorScheme(
        primary = c.accent, onPrimary = c.onAccent, secondary = c.red,
        background = c.surface, onBackground = c.text, surface = c.surface, onSurface = c.text,
        surfaceVariant = c.surface2, onSurfaceVariant = c.muted, surfaceContainer = c.surface,
        surfaceContainerHigh = c.surface2, surfaceContainerHighest = c.surface2, outline = c.muted, error = c.red,
    ) else darkColorScheme(
        primary = c.accent, onPrimary = c.onAccent, secondary = c.red,
        background = c.surface, onBackground = c.text, surface = c.surface, onSurface = c.text,
        surfaceVariant = c.surface2, onSurfaceVariant = c.muted, surfaceContainer = c.surface,
        surfaceContainerHigh = c.surface2, surfaceContainerHighest = c.surface2, outline = c.muted, error = c.red,
    )
    CompositionLocalProvider(LocalFonts provides f) {
        MaterialTheme(colorScheme = scheme, typography = typo, content = content)
    }
}
