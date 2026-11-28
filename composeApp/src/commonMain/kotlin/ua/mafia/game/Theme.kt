package ua.mafia.game

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dangerous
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
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import org.jetbrains.compose.resources.Font
import ua.mafia.game.res.Res
import ua.mafia.game.res.roboto_bold
import ua.mafia.game.res.roboto_regular

object Palette {
    val night = Color(0xFF0B0E1A)
    val day = Color(0xFF1B1411)
    val nightCard = Color(0xFF171C2E)
    val dayCard = Color(0xFF2A201A)
    val gold = Color(0xFFE3B65B)
    val red = Color(0xFFE25555)
    val blue = Color(0xFF79B8FF)
    val purple = Color(0xFFB98AF0)
    val muted = Color(0xFF9A9AA8)
    val green = Color(0xFF6CCB8A)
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
}

val Role.color: Color get() = when (team) {
    Team.MAFIA -> Palette.red
    Team.MANIAC -> Palette.purple
    Team.TOWN -> if (this == Role.CIVILIAN) Color(0xFFC9CDD8) else Palette.blue
}

/** Колір аватарки за іменем. */
fun avatarColor(seed: String): Color {
    val colors = listOf(0xFFE57373, 0xFFF06292, 0xFFBA68C8, 0xFF9575CD, 0xFF7986CB, 0xFF64B5F6, 0xFF4DD0E1,
        0xFF4DB6AC, 0xFF81C784, 0xFFAED581, 0xFFFFD54F, 0xFFFFB74D, 0xFFFF8A65, 0xFFA1887F)
    return Color(colors[(seed.hashCode() and 0x7fffffff) % colors.size])
}

@Composable
fun MafiaTheme(content: @Composable () -> Unit) {
    val roboto = FontFamily(
        Font(Res.font.roboto_regular, FontWeight.Normal),
        Font(Res.font.roboto_bold, FontWeight.Bold),
    )
    val base = Typography()
    fun TextStyle.f() = copy(fontFamily = roboto)
    val typo = Typography(
        displayLarge = base.displayLarge.f(), displayMedium = base.displayMedium.f(), displaySmall = base.displaySmall.f(),
        headlineLarge = base.headlineLarge.f(), headlineMedium = base.headlineMedium.f(), headlineSmall = base.headlineSmall.f(),
        titleLarge = base.titleLarge.f(), titleMedium = base.titleMedium.f(), titleSmall = base.titleSmall.f(),
        bodyLarge = base.bodyLarge.f(), bodyMedium = base.bodyMedium.f(), bodySmall = base.bodySmall.f(),
        labelLarge = base.labelLarge.f(), labelMedium = base.labelMedium.f(), labelSmall = base.labelSmall.f(),
    )
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Palette.gold,
            onPrimary = Color(0xFF231A05),
            secondary = Palette.red,
            background = Palette.night,
            surface = Palette.nightCard,
            surfaceVariant = Color(0xFF22283D),
            surfaceContainer = Palette.nightCard,
            surfaceContainerHigh = Color(0xFF1F2538),
            surfaceContainerHighest = Color(0xFF262C42),
            error = Palette.red,
        ),
        typography = typo,
        content = content,
    )
}
