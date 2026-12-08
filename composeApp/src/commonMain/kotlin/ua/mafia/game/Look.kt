package ua.mafia.game

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import org.jetbrains.compose.resources.Font
import ua.mafia.game.res.*

/** Кольори теми. */
class LookColors(
    val text: Color, val muted: Color, val accent: Color, val onAccent: Color,
    val red: Color, val blue: Color, val purple: Color, val green: Color, val civ: Color,
    val surface: Color, val surface2: Color,
)

/** Оформлення кімнати: обирає власник. «Справа» безкоштовна, решта — набір у Google Play ([THEMES_PRODUCT]). */
enum class Look(val key: String, val title: String, val lightPanel: Boolean, val colors: LookColors, val paid: Boolean = true) {
    CASE("case", "Справа №", true, LookColors(
        text = Color(0xFF1F1B16), muted = Color(0xFF5C5240), accent = Color(0xFFA3201C), onAccent = Color.White,
        red = Color(0xFF9A1B15), blue = Color(0xFF1F4B8A), purple = Color(0xFF5B2A86), green = Color(0xFF2E6B3A), civ = Color(0xFF3B342A),
        surface = Color(0xFFE9DFC5), surface2 = Color(0xFFDDD0B2),
    ), paid = false),
    CINEMA("cinema", "Кіно", false, LookColors(
        text = Color(0xFFF1E4C6), muted = Color(0xFFB9A582), accent = Color(0xFFD9AD55), onAccent = Color(0xFF1B0A0C),
        red = Color(0xFFFF6A6A), blue = Color(0xFF8FB8FF), purple = Color(0xFFC9A0FF), green = Color(0xFF7FD39A), civ = Color(0xFFD8CCB0),
        surface = Color(0xFF1A0A0C), surface2 = Color(0xFF2A1215),
    )),
    CHICAGO("chicago", "Чикаго 1930", false, LookColors(
        text = Color(0xFFF3E7C8), muted = Color(0xFFC9BFA6), accent = Color(0xFFDCB560), onAccent = Color(0xFF1A1206),
        red = Color(0xFFFF8A7A), blue = Color(0xFF9CC2FF), purple = Color(0xFFC9A0FF), green = Color(0xFF8FE0A8), civ = Color(0xFFE0D8C0),
        surface = Color(0xFF10281A), surface2 = Color(0xFF173522),
    )),
    NEON("neon", "Неонуар", false, LookColors(
        text = Color(0xFFFFF0F6), muted = Color(0xFFB9A8C9), accent = Color(0xFFFF5C93), onAccent = Color(0xFF16040B),
        red = Color(0xFFFF4D6D), blue = Color(0xFF2EE6FF), purple = Color(0xFFC77DFF), green = Color(0xFF5FF2A0), civ = Color(0xFFD9CFE0),
        surface = Color(0xFF120C1C), surface2 = Color(0xFF1E1530),
    ));

    companion object {
        /** Тема кімнати: збережена власником, інакше — безкоштовна «Справа». */
        @Suppress("UNUSED_PARAMETER")
        fun of(key: String, seed: String = ""): Look = entries.firstOrNull { it.key == key } ?: CASE
        /** Випадкова тема з доступних гравцеві: без покупки — лише безкоштовні. */
        fun random(owned: Boolean): Look = entries.filter { owned || !it.paid }.random()
    }
}

/** Поточна тема. Звичайні змінні: MafiaApp оновлює їх на початку кожної композиції. */
object LookState {
    var look: Look = Look.CASE
    var night: Boolean = false
}

class LookFonts(val display: FontFamily, val body: FontFamily, val label: FontFamily, val hand: FontFamily)

val LocalFonts = staticCompositionLocalOf<LookFonts> { error("no fonts") }

@Composable
fun lookFonts(look: Look): LookFonts {
    val ptmono = FontFamily(Font(Res.font.ptmono, FontWeight.Normal))
    val caveat = FontFamily(Font(Res.font.caveat, FontWeight.Normal))
    return when (look) {
        Look.CASE -> LookFonts(ptmono, ptmono, ptmono, caveat)
        Look.CINEMA -> {
            val serif = FontFamily(Font(Res.font.ptserif, FontWeight.Normal), Font(Res.font.ptserif_italic, FontWeight.Normal, FontStyle.Italic))
            LookFonts(FontFamily(Font(Res.font.yeseva, FontWeight.Normal)), serif,
                FontFamily(Font(Res.font.oswald, FontWeight.Normal), Font(Res.font.oswald_semibold, FontWeight.SemiBold)), caveat)
        }
        Look.CHICAGO -> {
            val serif = FontFamily(Font(Res.font.ptserif, FontWeight.Normal), Font(Res.font.ptserif_italic, FontWeight.Normal, FontStyle.Italic))
            LookFonts(FontFamily(Font(Res.font.playfair_bold_italic, FontWeight.Bold), Font(Res.font.playfair_italic, FontWeight.Normal)), serif,
                FontFamily(Font(Res.font.oswald, FontWeight.Normal), Font(Res.font.oswald_semibold, FontWeight.SemiBold)), caveat)
        }
        Look.NEON -> {
            val c = FontFamily(Font(Res.font.comfortaa, FontWeight.Normal), Font(Res.font.comfortaa_bold, FontWeight.Bold))
            LookFonts(FontFamily(Font(Res.font.comfortaa_bold, FontWeight.Bold)), c, c, FontFamily(Font(Res.font.marck, FontWeight.Normal)))
        }
    }
}
