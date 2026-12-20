package ua.mafia.game

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private fun Color.a(v: Float) = copy(alpha = v)

/** Перемикач-вкладка (канали чату тощо) у стилі теми. */
@Composable
fun ThemedTab(selected: Boolean, text: String, color: Color, onClick: () -> Unit) {
    val look = LookState.look
    val f = LocalFonts.current
    val base = Modifier.heightIn(min = 40.dp).clickable(role = Role.Tab, onClick = onClick)
    val style = TextStyle(fontFamily = f.label, fontSize = 13.sp, letterSpacing = 1.sp, fontWeight = FontWeight.SemiBold)
    val m = when (look) {
        Look.CASE -> base.drawBehind { if (selected) pencilLine(color, size.height - 6.dp.toPx(), false, 2f) }.padding(horizontal = 6.dp)
        Look.CINEMA -> if (selected) base.background(Color(0xFFEFE2C4)).border(1.dp, Look.CINEMA.colors.accent).padding(horizontal = 12.dp)
            else base.border(1.dp, Look.CINEMA.colors.accent.a(.35f)).padding(horizontal = 12.dp)
        Look.CHICAGO -> base.border(if (selected) 1.5.dp else 1.dp, color.a(if (selected) 1f else .35f), RoundedCornerShape(50))
            .background(if (selected) Color.Black.a(.3f) else Color.Transparent, RoundedCornerShape(50)).padding(horizontal = 14.dp)
        Look.NEON -> if (selected) base.neonGlass(RoundedCornerShape(20.dp), color, if (LookState.night) .5f else .85f, Color.Black.a(.35f)).padding(horizontal = 14.dp)
            else base.border(1.dp, Color(0xFF3A2A40), RoundedCornerShape(20.dp)).padding(horizontal = 14.dp)
    }
    val ink = when {
        look == Look.CINEMA && selected -> Color(0xFF1B0A0C)
        selected -> if (look == Look.NEON) Color.White else color
        else -> look.colors.muted
    }
    Box(m, contentAlignment = Alignment.Center) {
        Text(text.uppercase(), color = ink, style = style.copy(shadow = if (look == Look.NEON && selected) neonText(color) else null))
    }
}

/** Оформлення «бульбашки» повідомлення в чаті. */
fun Modifier.bubble(mine: Boolean, mafia: Boolean, narrator: Boolean): Modifier {
    val look = LookState.look
    val c = look.colors
    val accent = when { narrator -> c.accent; mafia -> c.red; else -> c.accent }
    return when (look) {
        Look.CASE -> this.shadow(2.dp).background(if (LookState.dark) when {
            narrator -> Color(0xFF3A3020); mafia -> Color(0xFF3D211D); mine -> Color(0xFF332B20); else -> Color(0xFF27221B)
        } else when {
            narrator -> Color(0xFFF3E3B0); mafia -> Color(0xFFEBCFC4); mine -> Color(0xFFE2D5B4); else -> Color(0xFFF4ECD8)
        }).padding(horizontal = 10.dp, vertical = 7.dp)
        Look.CINEMA -> this.background(if (mine) Color(0xFF4A0E13) else Color.Black.a(.55f))
            .border(1.dp, if (narrator || mafia) accent else c.accent.a(.3f)).padding(horizontal = 10.dp, vertical = 6.dp)
        Look.CHICAGO -> this.background(if (mine) Color(0xFF3A2A12).a(.85f) else Color.Black.a(.35f), RoundedCornerShape(14.dp))
            .border(1.dp, accent.a(if (narrator || mafia) .8f else .3f), RoundedCornerShape(14.dp)).padding(horizontal = 11.dp, vertical = 7.dp)
        Look.NEON -> this.neonGlass(RoundedCornerShape(14.dp), when { narrator -> c.accent; mafia -> c.red; mine -> c.accent; else -> c.blue },
            if (LookState.night) .3f else if (mine || narrator || mafia) .55f else .35f, Color.Black.a(.55f)).padding(horizontal = 11.dp, vertical = 7.dp)
    }
}

/** Ім'я автора над повідомленням. */
@Composable
fun BubbleName(text: String, color: Color) {
    val f = LocalFonts.current
    val look = LookState.look
    when (look) {
        Look.CASE -> Text(text, color = color, fontFamily = f.hand, fontSize = 17.sp, lineHeight = 18.sp)
        else -> Text(text.uppercase(), color = color, fontFamily = f.label, fontSize = 11.sp, letterSpacing = 1.2.sp, fontWeight = FontWeight.SemiBold,
            style = TextStyle(shadow = if (look == Look.NEON) neonText(color, .6f) else null))
    }
}

/** Системне повідомлення: у Кіно — титр німого кіно, у Справі — рядок протоколу. */
@Composable
fun SystemLine(text: String) {
    val look = LookState.look
    val c = look.colors
    val f = LocalFonts.current
    Box(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
        when (look) {
            Look.CASE -> Text("— $text —", color = c.accent, fontFamily = f.body, fontSize = 13.sp, textAlign = TextAlign.Center)
            Look.CINEMA -> Text(text, Modifier.background(Color.Black).border(3.dp, Color.Black).border(1.dp, c.accent).padding(horizontal = 14.dp, vertical = 8.dp),
                color = c.text, fontFamily = f.display, fontSize = 15.sp, textAlign = TextAlign.Center)
            Look.CHICAGO -> Text("♠  $text  ♠", color = c.accent, fontFamily = f.body, fontStyle = FontStyle.Italic, fontSize = 14.sp, textAlign = TextAlign.Center)
            Look.NEON -> Text(text, color = Color.White, fontFamily = f.body, fontWeight = FontWeight.Bold, fontSize = 14.sp, textAlign = TextAlign.Center,
                style = TextStyle(shadow = neonText(c.blue, if (LookState.night) .5f else 1f)))
        }
    }
}

/** Поле введення в стилі теми. */
@Composable
fun themedFieldColors(): TextFieldColors {
    val c = LookState.look.colors
    return OutlinedTextFieldDefaults.colors(
        focusedBorderColor = c.accent, unfocusedBorderColor = c.muted.a(.6f), disabledBorderColor = c.muted.a(.3f),
        focusedContainerColor = if (LookState.look.lightPanel) Color.White.a(.25f) else Color.Black.a(.35f),
        unfocusedContainerColor = if (LookState.look.lightPanel) Color.White.a(.18f) else Color.Black.a(.3f),
        disabledContainerColor = Color.Transparent, cursorColor = c.accent,
        focusedTextColor = c.text, unfocusedTextColor = c.text, focusedPlaceholderColor = c.muted, unfocusedPlaceholderColor = c.muted,
        focusedLabelColor = c.accent, unfocusedLabelColor = c.muted,
    )
}

/** Печатка (Справа) / табличка — заголовок спеціального блоку. */
@Composable
fun ThemedBadge(text: String, color: Color = LookState.look.colors.accent) {
    val look = LookState.look
    val f = LocalFonts.current
    when (look) {
        Look.CASE -> Text(text.uppercase(), Modifier.rotate(-3f).border(2.dp, color, RoundedCornerShape(3.dp)).padding(2.dp)
            .border(1.dp, color.a(.7f), RoundedCornerShape(2.dp)).padding(horizontal = 8.dp, vertical = 2.dp),
            color = color, fontFamily = f.label, fontWeight = FontWeight.Bold, fontSize = 13.sp, letterSpacing = 2.sp)
        Look.CINEMA -> Text("★ ${text.uppercase()} ★", color = color, fontFamily = f.label, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, letterSpacing = 2.sp)
        Look.CHICAGO -> Text(text.uppercase(), Modifier.border(1.dp, color, RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 3.dp),
            color = color, fontFamily = f.label, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, letterSpacing = 2.sp)
        Look.NEON -> Text(text.uppercase(), color = Color.White, fontFamily = f.label, fontWeight = FontWeight.Bold, fontSize = 12.sp, letterSpacing = 2.sp,
            style = TextStyle(shadow = neonText(color)))
    }
}

/** Великий фінальний напис: «СПРАВУ ЗАКРИТО», «КІНЕЦЬ», «ГРУ ЗАКІНЧЕНО», неонова вивіска. */
@Composable
fun FinaleTitle(color: Color) {
    val look = LookState.look
    val c = look.colors
    val f = LocalFonts.current
    when (look) {
        Look.CASE -> Text("СПРАВУ ЗАКРИТО", Modifier.padding(vertical = 10.dp).rotate(-6f).border(3.dp, c.accent, RoundedCornerShape(4.dp)).padding(3.dp)
            .border(1.dp, c.accent, RoundedCornerShape(3.dp)).padding(horizontal = 14.dp, vertical = 6.dp),
            color = c.accent, fontFamily = f.label, fontWeight = FontWeight.Bold, fontSize = 24.sp, letterSpacing = 3.sp)
        Look.CINEMA -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Ornament(c.accent)
            Text("Кінець", color = c.accent, fontFamily = f.display, fontSize = 46.sp, style = TextStyle(shadow = Shadow(Color.Black, Offset(0f, 3f), 8f)))
            Ornament(c.accent)
        }
        Look.CHICAGO -> Text("Гру закінчено", color = c.accent, fontFamily = f.display, fontWeight = FontWeight.Bold, fontSize = 32.sp,
            style = TextStyle(shadow = Shadow(Color.Black, Offset(0f, 2f), 8f)))
        Look.NEON -> Text("Кінець гри", Modifier.padding(vertical = 6.dp), color = Color.White, fontFamily = f.hand, fontSize = 46.sp,
            style = TextStyle(shadow = neonText(color)))
    }
}

@Composable
private fun Ornament(color: Color) = Box(Modifier.width(180.dp).height(12.dp).drawBehind {
    val y = size.height / 2
    drawLine(color, Offset(0f, y), Offset(size.width * .42f, y), 1.dp.toPx())
    drawLine(color, Offset(size.width * .58f, y), Offset(size.width, y), 1.dp.toPx())
    val s = 4.dp.toPx(); val cx = size.width / 2
    drawRect(color, Offset(cx - s, y - s), Size(2 * s, 2 * s))
})

/** Список учасників у фіналі — як титри фільму / рапорт. */
@Composable
fun CreditLine(team: String, names: String, color: Color) {
    val look = LookState.look
    val f = LocalFonts.current
    Column(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(team.uppercase(), color = color, fontFamily = f.label, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, letterSpacing = 2.sp,
            style = TextStyle(shadow = if (look == Look.NEON) neonText(color, .7f) else null))
        Text(names, color = look.colors.text, fontFamily = if (look == Look.CASE) f.body else f.display, fontSize = 16.sp, textAlign = TextAlign.Center)
    }
}

/** Другорядна кнопка (текстова) у стилі теми. */
@Composable
fun ThemedLink(text: String, onClick: () -> Unit) {
    val look = LookState.look
    val f = LocalFonts.current
    Box(Modifier.heightIn(min = 44.dp).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
        Text(text, color = look.colors.muted, fontFamily = f.label, fontSize = 14.sp, letterSpacing = 1.sp,
            textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline)
    }
}
