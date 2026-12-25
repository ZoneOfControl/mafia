package ua.mafia.game

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.imageResource
import org.jetbrains.compose.resources.painterResource
import ua.mafia.game.res.*
import kotlin.math.max
import kotlin.math.min

// Макети тем намальовані на екрані 390×844; s — у скільки разів реальний екран більший.
// На широкому екрані (Mac, планшет) фони просто заповнюють вікно, а рамки мають сталі відступи.
class StageGeom(val w: Dp, val h: Dp, val s: Float, val wide: Boolean)

val LocalStage = staticCompositionLocalOf { StageGeom(390.dp, 844.dp, 1f, false) }

private fun Color.a(v: Float) = copy(alpha = v)

/** Фон усього вікна для теми й часу доби (під рядком стану теж). */
@Composable
fun LookBackground(look: Look, night: Boolean, content: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF070504))) {
        val wide = maxWidth > 600.dp && maxWidth > maxHeight * .75f
        val s = if (wide) 1f else max(maxWidth.value / 390f, maxHeight.value / 844f)
        val geom = StageGeom(maxWidth, maxHeight, s, wide)
        Crossfade(night, animationSpec = tween(900)) { n ->
            Box(Modifier.fillMaxSize()) {
                when (look) {
                    Look.CASE -> FullImage(if (n || LookState.dark) Res.drawable.bg_case_night else Res.drawable.bg_case_day, wide)
                    Look.CINEMA -> FullImage(if (n) Res.drawable.bg_cinema_night else Res.drawable.bg_cinema_day, wide)
                    Look.NEON -> {
                        FullImage(if (n) Res.drawable.bg_neon_night else Res.drawable.bg_neon_day, wide)
                        if (n) Flicker { FullImage(Res.drawable.neon_flicker, wide) }
                    }
                    Look.CHICAGO -> {
                        // Зала з диваном — смуга над столом, такої ж висоти, як шапки інших тем
                        Image(
                            painterResource(if (n) Res.drawable.chi_top_night else Res.drawable.chi_top_day), null,
                            Modifier.fillMaxWidth().height(if (wide) 220.dp else 128.dp * s),
                            contentScale = ContentScale.Crop, alignment = BiasAlignment(0f, .35f),
                        )
                        Box(Modifier.fillMaxWidth().height(if (wide) 120.dp else 80.dp * s).background(
                            Brush.verticalGradient(listOf(Color.Black.a(.8f), Color.Black.a(0f)))))
                        val lw = if (wide) 130.dp else 80.dp * s
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                            Box(Modifier.width(2.dp).height(6.dp).background(Color(0xFF0A0A0A)))
                            Image(painterResource(Res.drawable.chi_lamp), null, Modifier.padding(top = 2.dp).width(lw).height(lw / 2f).alpha(if (n) .8f else 1f))
                        }
                    }
                }
            }
        }
        CompositionLocalProvider(LocalStage provides geom) { content() }
    }
}

@Composable
private fun FullImage(res: DrawableResource, wide: Boolean) = Image(
    painterResource(res), null, Modifier.fillMaxSize(),
    contentScale = ContentScale.Crop, alignment = if (wide) Alignment.Center else Alignment.TopCenter,
)

/** Перегоріла неонова літера: нерівне мигання. */
@Composable
private fun Flicker(content: @Composable () -> Unit) {
    val t = rememberInfiniteTransition()
    val a by t.animateFloat(.35f, .35f, infiniteRepeatable(keyframes {
        durationMillis = 3700
        .35f at 0; .05f at 110; .95f at 185; .1f at 222; .8f at 296; 0f at 333; .4f at 814; .02f at 851
        .9f at 888; .3f at 962; 0f at 1776; .85f at 2035; .1f at 2072; .6f at 2109; .25f at 2590; 0f at 2627; .9f at 2738; .35f at 2775
    }, RepeatMode.Restart))
    Box(Modifier.fillMaxSize().alpha(a)) { content() }
}

/**
 * Рамка екрана кімнати: шапка (назва фази, таймер) і вміст — на «сцені» теми:
 * аркуші справи, панелі кінотеатру, покерному столі чи неоновому склі.
 */
@Composable
fun RoomFrame(header: @Composable () -> Unit, body: @Composable () -> Unit) {
    val look = LookState.look
    val night = LookState.night
    val g = LocalStage.current
    val d = LocalDensity.current
    var frameTop by remember { mutableStateOf(0f) }
    var frameLeft by remember { mutableStateOf(0f) }
    val topDp = with(d) { frameTop.toDp() }
    fun inset(designY: Float, min: Dp = 8.dp): Dp = if (g.wide) 16.dp else (designY.dp * g.s - topDp).coerceAtLeast(min)
    fun side(design: Float, wideV: Dp = 24.dp): Dp = if (g.wide) wideV else design.dp * g.s
    Box(Modifier.fillMaxSize().onGloballyPositioned { val p = it.positionInRoot(); frameTop = p.y; frameLeft = p.x }) {
        when (look) {
            Look.CASE -> {
                val pad = Modifier.padding(start = side(14f), end = side(14f), top = inset(92f), bottom = if (g.wide) 16.dp else 14.dp)
                Box(pad.fillMaxSize().shadow(10.dp, RoundedCornerShape(2.dp)).paper(night, LookState.dark))
                // Олівці й лупа (вночі — чашка, олівець і лампа) лежать по кутах аркуша.
                // Невеликі й частково за краєм екрана, щоб не залазити на текст і не займати смугу знизу.
                if (!g.wide) RootAligned(frameLeft, frameTop) { CaseProps(night || LookState.dark) }
                Column(pad.fillMaxSize().padding(start = 30.dp, end = 4.dp, top = 6.dp)) {
                    header()
                    Box(Modifier.weight(1f).padding(bottom = if (g.wide) 0.dp else 40.dp * g.s)) { body() }
                }
            }
            Look.CINEMA -> {
                val pad = Modifier.padding(start = side(24f), end = side(24f), top = inset(132f), bottom = if (g.wide) 16.dp else 46.dp * g.s)
                Box(pad.fillMaxSize().decoPanel(night))
                Column(pad.fillMaxSize().padding(10.dp)) { header(); Box(Modifier.weight(1f)) { body() } }
            }
            Look.NEON -> {
                val pad = Modifier.padding(start = side(18f), end = side(18f), top = inset(150f), bottom = if (g.wide) 16.dp else 84.dp * g.s)
                Box(pad.fillMaxSize().neonGlass(RoundedCornerShape(18.dp), Look.NEON.colors.accent, if (night) .45f else 1f))
                Column(pad.fillMaxSize().padding(8.dp)) { header(); Box(Modifier.weight(1f)) { body() } }
            }
            Look.CHICAGO -> Column(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxWidth().height(if (g.wide) 110.dp else inset(100f, 64.dp)), contentAlignment = Alignment.BottomStart) { header() }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    FeltTable(night)
                    Box(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 22.dp, bottom = if (g.wide) 0.dp else 50.dp * g.s)) { body() }
                }
            }
        }
    }
}

@Composable
private fun CaseProps(night: Boolean) {
    val w = LocalStage.current.w
    Box(Modifier.fillMaxSize()) {
        if (night) {
            CaseProp(Res.drawable.case_lamp_night, w * .44f, Alignment.TopEnd)
            CaseProp(Res.drawable.case_cup_night, w * .26f, Alignment.BottomStart, y = 6.dp)
            CaseProp(Res.drawable.case_lens_night, w * .30f, Alignment.BottomEnd, y = 4.dp)
        } else {
            CaseProp(Res.drawable.case_pencils_day, w * .27f, Alignment.BottomStart, y = 14.dp)
            CaseProp(Res.drawable.case_lens_day, w * .11f, Alignment.BottomEnd, x = 6.dp, y = 8.dp)
        }
    }
}

@Composable
private fun CaseProp(res: DrawableResource, width: Dp, align: Alignment, x: Dp = 0.dp, y: Dp = 0.dp) =
    Box(Modifier.fillMaxSize(), contentAlignment = align) {
        Image(painterResource(res), null, Modifier.offset(x, y).width(width), contentScale = ContentScale.FillWidth)
    }

/** Розміщує вміст на весь екран (як фон), навіть якщо рамка менша — щоб збігалися малюнки. */
@Composable
private fun RootAligned(left: Float, top: Float, content: @Composable () -> Unit) {
    val g = LocalStage.current
    Box(Modifier.layout { m, c ->
        val w = g.w.roundToPx(); val h = g.h.roundToPx()
        val p = m.measure(Constraints.fixed(w, h))
        layout(c.maxWidth, c.maxHeight) { p.place(IntOffset(-left.toInt(), -top.toInt())) }
    }) { content() }
}

// ---------- Справа: аркуш паперу ----------

@Composable
private fun Modifier.paper(night: Boolean, dark: Boolean): Modifier {
    val tile = imageResource(Res.drawable.paper_tile)
    val brush = remember(tile) { ShaderBrush(ImageShader(tile, TileMode.Repeated, TileMode.Repeated)) }
    return this.background(brush).drawBehind {
        // Темна тема: аркуш у тіні, світлий текст. Фактура паперу ледь проступає.
        if (dark) drawRect(Color(0xFF15110C).a(.86f))
        // поля, дірки від дироколу, старіння країв
        drawLine(Color(0xFFB8442F).a(.35f), Offset(24.dp.toPx(), 0f), Offset(24.dp.toPx(), size.height), 1.dp.toPx())
        listOf(.22f, .5f, .78f).forEach { drawCircle(Color(0xFF2A180C), 5.dp.toPx(), Offset(11.dp.toPx(), size.height * it)) }
        drawRect(Brush.radialGradient(listOf(Color.Transparent, Color(0xFF7A5A2A).a(.3f)),
            Offset(size.width / 2, size.height * .45f), max(size.width, size.height) * .75f))
        if (night) drawRect(Brush.radialGradient(
            listOf(Color(0xFFFFCF7A).a(.10f), Color.Black.a(.25f), Color.Black.a(.72f)),
            Offset(size.width * .62f, size.height * .22f), max(size.width, size.height) * .85f))
    }
}

/** Підкреслення олівцем під кнопкою чи вкладкою. */
fun DrawScope.pencilLine(color: Color, y: Float, double: Boolean, w: Float = 2.4f) {
    val p = Path().apply {
        moveTo(0f, y); cubicTo(size.width * .2f, y - 4f, size.width * .45f, y + 3f, size.width * .62f, y - 1f)
        cubicTo(size.width * .8f, y - 3f, size.width * .92f, y + 2f, size.width, y - 2f)
    }
    drawPath(p, color, style = Stroke(w * density, cap = StrokeCap.Round))
    if (double) {
        val q = Path().apply { moveTo(size.width * .04f, y + 5 * density); cubicTo(size.width * .3f, y + 3 * density, size.width * .7f, y + 8 * density, size.width * .97f, y + 4 * density) }
        drawPath(q, color.a(.8f), style = Stroke(w * .8f * density, cap = StrokeCap.Round))
    }
}

/** Обведено червоним олівцем. */
fun DrawScope.pencilCircle(color: Color) {
    val w = size.width; val h = size.height
    val p = Path().apply {
        moveTo(w * .12f, h * .1f)
        cubicTo(w * .45f, -h * .08f, w * .92f, -h * .02f, w * .99f, h * .35f)
        cubicTo(w * 1.03f, h * .75f, w * .8f, h * .98f, w * .5f, h * 1.0f)
        cubicTo(w * .15f, h * 1.02f, -w * .01f, h * .78f, w * .01f, h * .45f)
        cubicTo(w * .02f, h * .2f, w * .12f, h * .05f, w * .3f, -h * .02f)
    }
    drawPath(p, color, style = Stroke(2.2f * density, cap = StrokeCap.Round))
}

// ---------- Кіно: панель-програмка ----------

private fun Modifier.decoPanel(night: Boolean): Modifier {
    val gold = Look.CINEMA.colors.accent.let { if (night) it.a(.7f) else it }
    return this.background(Color(0xFF0E0507).a(if (night) .93f else .88f)).border(1.dp, gold).drawBehind {
        val o = 4.dp.toPx()
        drawRect(gold.a(.45f), Offset(-o, -o), Size(size.width + 2 * o, size.height + 2 * o), style = Stroke(1.dp.toPx()))
        val c = 26.dp.toPx(); val st = 6.dp.toPx(); val sw = 1.5.dp.toPx()
        fun corner(x: Float, y: Float, sx: Float, sy: Float) {
            for (i in 0..2) {
                val k = i * st
                drawLine(gold, Offset(x + sx * k, y + sy * (c - k)), Offset(x + sx * k, y + sy * k), sw)
                drawLine(gold, Offset(x + sx * k, y + sy * k), Offset(x + sx * (c - k), y + sy * k), sw)
            }
        }
        corner(o, o, 1f, 1f); corner(size.width - o, o, -1f, 1f); corner(o, size.height - o, 1f, -1f); corner(size.width - o, size.height - o, -1f, -1f)
    }
}

// ---------- Неон: скло з трубкою ----------

/** Неонова трубка: кілька шарів сяйва та біле розпечене ядро. */
fun Modifier.neonGlass(shape: RoundedCornerShape, color: Color, power: Float, fill: Color = Color(0xFF090612).a(.86f)): Modifier =
    this.drawBehind {
        val r = shape.topStart.toPx(size, this)
        drawRoundRect(fill, cornerRadius = CornerRadius(r))
        neonStroke(color, r, power)
    }

fun DrawScope.neonStroke(color: Color, r: Float, power: Float) {
    val layers = listOf(18f to .06f, 12f to .10f, 7f to .2f, 4f to .45f, 2f to 1f)
    layers.forEach { (w, a) -> drawRoundRect(color.a(a * power), cornerRadius = CornerRadius(r), style = Stroke(w * density)) }
    drawRoundRect(Color.White.a(.85f * power), cornerRadius = CornerRadius(r), style = Stroke(.8f * density))
}

fun neonText(color: Color, power: Float = 1f) = Shadow(color.a(.9f * power), Offset.Zero, 16f)

// ---------- Чикаго: покерний стіл ----------

@Composable
private fun FeltTable(night: Boolean) {
    val felt = imageResource(Res.drawable.felt_tile)
    val leather = imageResource(Res.drawable.leather_tile)
    val feltBrush = remember(felt) { ShaderBrush(ImageShader(felt, TileMode.Repeated, TileMode.Repeated)) }
    val leatherBrush = remember(leather) { ShaderBrush(ImageShader(leather, TileMode.Repeated, TileMode.Repeated)) }
    val g = LocalStage.current
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            val rail = 16.dp.toPx(); val r = 64.dp.toPx()
            fun table(inset: Float) = Path().apply {
                addRoundRect(androidx.compose.ui.geometry.RoundRect(inset, inset, size.width - inset, size.height + r * 2,
                    CornerRadius(r - inset)))
            }
            drawPath(table(0f), Color.Black.a(.5f))
            drawPath(table(2f), leatherBrush)
            drawPath(table(2f), Brush.verticalGradient(listOf(Color(0xFFA0602E).a(.35f), Color.Black.a(.35f)), 0f, rail * 2))
            drawPath(table(rail * .5f), Color(0xFFD9A070).a(.35f), style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))))
            drawPath(table(rail - 2f), Brush.horizontalGradient(listOf(Color(0xFF6B4F1D), Color(0xFFE2C171), Color(0xFF5A4216))))
            drawPath(table(rail), feltBrush)
            drawPath(table(rail), Brush.radialGradient(
                listOf(Color(0xFF6FD08E).a(if (night) .05f else .22f), Color.Transparent, Color.Black.a(if (night) .7f else .45f)),
                Offset(size.width / 2, 0f), max(size.width, size.height) * .95f))
            drawPath(table(rail), Brush.verticalGradient(listOf(Color.Black.a(.45f), Color.Transparent), rail, rail + 18.dp.toPx()))
        }
        // Речі на столі — по краях, щоб не заважати
        val k = g.s
        // Невисокі й частково за нижнім краєм — уміщуються в смугу під вмістом (50 dp) і не залазять на текст
        if (g.wide) Unit else if (night) {
            Prop(Res.drawable.chi_chips_pile, 92.dp * k, Alignment.BottomStart, x = 2.dp, y = 6.dp)
            Prop(Res.drawable.chi_cards_mixed, 130.dp * k, Alignment.BottomCenter, x = (-10).dp, y = (-8).dp * k, rot = -7f)
            Prop(Res.drawable.chi_ashtray, 62.dp * k, Alignment.BottomEnd, x = (-66).dp * k, y = (-4).dp, rot = -6f)
            Prop(Res.drawable.chi_glass, 56.dp * k, Alignment.BottomEnd, x = 2.dp, y = 10.dp)
        } else {
            Prop(Res.drawable.chi_stacks_group, 130.dp * k, Alignment.BottomStart, x = (-10).dp, y = 8.dp)
            Prop(Res.drawable.chi_cards_faceup, 108.dp * k, Alignment.BottomCenter, x = 14.dp, y = (-4).dp, rot = 5f)
            Prop(Res.drawable.chi_glass, 58.dp * k, Alignment.BottomEnd, x = 2.dp, y = 10.dp)
        }
    }
}

@Composable
private fun Prop(res: DrawableResource, w: Dp, align: Alignment, x: Dp, y: Dp, rot: Float = 0f) {
    Box(Modifier.fillMaxSize(), contentAlignment = align) {
        Image(painterResource(res), null, Modifier.offset(x, y).width(w).rotate(rot).alpha(.95f), contentScale = ContentScale.FillWidth)
    }
}

// ---------- Спільні тематичні елементи ----------

/** Кнопка головної дії у стилі теми. */
@Composable
fun ThemedButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) {
    val look = LookState.look
    val c = look.colors
    val f = LocalFonts.current
    val night = LookState.night
    val click = Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick)
    val alpha = if (enabled) 1f else .45f
    val row: @Composable (Modifier, TextStyle, Color) -> Unit = { m, style, color ->
        Row(m.alpha(alpha), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            CompositionLocalProvider(LocalContentColor provides color) { ProvideTextStyle(style) { content() } }
        }
    }
    when (look) {
        Look.CASE -> row(modifier.heightIn(min = 52.dp).clip(RoundedCornerShape(4.dp)).then(click)
            .drawBehind { pencilLine(c.accent, size.height - 8.dp.toPx(), true, 2.6f) }.padding(horizontal = 12.dp, vertical = 12.dp),
            TextStyle(fontFamily = f.display, fontWeight = FontWeight.Bold, fontSize = 19.sp, letterSpacing = 1.5.sp), c.accent)
        Look.CINEMA -> row(modifier.heightIn(min = 52.dp).drawBehind {
                val o = 3.dp.toPx()
                drawRect(c.accent, Offset(-o, -o), Size(size.width + 2 * o, size.height + 2 * o), style = Stroke(1.dp.toPx()))
            }.background(Color(0xFF9A1C22)).border(2.dp, c.accent).then(click).padding(horizontal = 14.dp),
            TextStyle(fontFamily = f.display, fontSize = 18.sp, letterSpacing = .5.sp), Color(0xFFF1E4C6))
        Look.CHICAGO -> row(modifier.heightIn(min = 52.dp).drawBehind {
                val o = 4.dp.toPx()
                drawRoundRect(c.accent.a(.5f), Offset(-o, -o), Size(size.width + 2 * o, size.height + 2 * o), CornerRadius(size.height / 2 + o), style = Stroke(1.dp.toPx()))
            }.border(2.dp, c.accent, RoundedCornerShape(50)).clip(RoundedCornerShape(50)).then(click).padding(horizontal = 16.dp),
            TextStyle(fontFamily = f.display, fontWeight = FontWeight.Bold, fontSize = 18.sp, shadow = Shadow(Color.Black, Offset(0f, 2f), 6f)), c.accent)
        Look.NEON -> row(modifier.heightIn(min = 52.dp)
            .neonGlass(RoundedCornerShape(26.dp), c.accent, if (night) .55f else 1.15f, c.accent.a(.14f))
            .clip(RoundedCornerShape(26.dp)).then(click).padding(horizontal = 16.dp),
            TextStyle(fontFamily = f.display, fontWeight = FontWeight.Bold, fontSize = 16.sp, letterSpacing = 1.sp,
                shadow = neonText(c.accent, if (night) .6f else 1f)), Color(0xFFFFF4F8))
    }
}

/** Блок вмісту (картка) у стилі теми. */
@Composable
fun ThemedSection(modifier: Modifier = Modifier, accent: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val look = LookState.look
    val c = look.colors
    val m = when (look) {
        Look.CASE -> modifier.drawBehind {
            drawLine(c.muted.a(.55f), Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f)))
        }.padding(top = 10.dp, bottom = 4.dp)
        Look.CINEMA -> modifier.background(if (accent) c.accent.a(.1f) else Color.White.a(.03f)).border(1.dp, c.accent.a(if (accent) .6f else .3f)).padding(12.dp)
        Look.CHICAGO -> modifier.background(Color.Black.a(if (accent) .3f else .22f), RoundedCornerShape(14.dp))
            .border(1.dp, c.accent.a(if (accent) .55f else .3f), RoundedCornerShape(14.dp)).padding(12.dp)
        Look.NEON -> if (accent) modifier.neonGlass(RoundedCornerShape(12.dp), Look.NEON.colors.blue, if (LookState.night) .35f else .6f, Color.Black.a(.35f)).padding(12.dp)
            else modifier.background(Color.Black.a(.35f), RoundedCornerShape(12.dp)).border(1.dp, Color(0xFF3A2A40), RoundedCornerShape(12.dp)).padding(12.dp)
    }
    Column(m.fillMaxWidth()) { content() }
}

/** Оформлення рядка вибору гравця. */
@Composable
fun Modifier.choiceDecor(selected: Boolean, accent: Color): Modifier {
    val look = LookState.look
    return when (look) {
        Look.CASE -> if (selected) this.drawBehind { pencilCircle(look.colors.accent) } else this
        Look.CINEMA -> if (selected) this.background(Color(0xFFEFE2C4), TicketShape).drawBehind {
            drawLine(Color(0xFF9A1C22), Offset(14.dp.toPx(), 2f), Offset(size.width - 14.dp.toPx(), 2f), 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 4f)))
            drawLine(Color(0xFF9A1C22), Offset(14.dp.toPx(), size.height - 2f), Offset(size.width - 14.dp.toPx(), size.height - 2f), 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 4f)))
        } else this
        Look.CHICAGO -> if (selected) this.background(Color.Black.a(.25f), RoundedCornerShape(24.dp)).border(1.5.dp, accent, RoundedCornerShape(24.dp)) else this
        Look.NEON -> if (selected) this.neonGlass(RoundedCornerShape(22.dp), if (accent == Look.NEON.colors.accent) Look.NEON.colors.blue else accent, if (LookState.night) .5f else .9f, Color.Black.a(.3f)) else this
    }
}

/** Колір тексту в рядку вибору (на квитку кінотеатру — темний). */
fun choiceInk(selected: Boolean): Color = if (selected && LookState.look == Look.CINEMA) Color(0xFF1B0A0C) else LookState.look.colors.text

private val TicketShape = GenericShape { size, _ ->
    val r = size.height * .22f
    moveTo(0f, 0f); lineTo(size.width, 0f)
    lineTo(size.width, size.height / 2 - r)
    arcTo(androidx.compose.ui.geometry.Rect(size.width - r, size.height / 2 - r, size.width + r, size.height / 2 + r), 270f, -180f, false)
    lineTo(size.width, size.height); lineTo(0f, size.height)
    lineTo(0f, size.height / 2 + r)
    arcTo(androidx.compose.ui.geometry.Rect(-r, size.height / 2 - r, r, size.height / 2 + r), 90f, -180f, false)
    close()
}

/** Таймер фази у стилі теми. */
@Composable
fun ThemedTimer(text: String, urgent: Boolean, soft: Boolean) {
    val look = LookState.look
    val c = look.colors
    val f = LocalFonts.current
    val col = if (urgent) c.red else if (soft) c.muted else c.accent
    when (look) {
        Look.CASE -> Row(
            Modifier.padding(end = 8.dp).rotate(3f).shadow(3.dp).background(if (LookState.dark) c.surface2 else Color(0xFFEFE6CF)).padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Timer, null, Modifier.size(16.dp), tint = c.accent)
            Text(" $text", color = if (soft) c.muted else c.accent, fontFamily = f.display, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        }
        Look.CINEMA, Look.CHICAGO -> Box(Modifier.padding(end = 6.dp).size(54.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension / 2
                if (look == Look.CINEMA) {
                    drawCircle(Color(0xFF0B0506)); drawCircle(c.text, r - 1.dp.toPx(), style = Stroke(2.dp.toPx()))
                    drawCircle(c.text.a(.6f), r * .74f, style = Stroke(1.dp.toPx()))
                    drawLine(c.text.a(.4f), Offset(r, 2f), Offset(r, size.height - 2f), 1f)
                    drawLine(c.text.a(.4f), Offset(2f, r), Offset(size.width - 2f, r), 1f)
                } else {
                    drawCircle(Color.Black.a(.5f), r, Offset(r, r + 3.dp.toPx()))
                    drawCircle(Color(0xFF15110E))
                    for (i in 0 until 6) rotate(i * 60f) {
                        drawRect(c.accent, Offset(r - r * .13f, 0f), Size(r * .26f, r * .3f))
                    }
                    drawCircle(c.accent, r * .66f, style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f))))
                    drawCircle(Color(0xFF15110E), r * .58f)
                }
            }
            Text(text, color = col, fontFamily = f.label, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
        }
        Look.NEON -> Box(Modifier.padding(end = 6.dp).height(40.dp)
            .neonGlass(RoundedCornerShape(20.dp), if (urgent) c.red else c.blue, if (LookState.night) .5f else .8f, Color.Black.a(.4f))
            .padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
            Text(text, color = Color(0xFFE6FDFF), fontFamily = f.display, fontWeight = FontWeight.Bold, fontSize = 17.sp,
                style = TextStyle(shadow = neonText(if (urgent) c.red else c.blue)))
        }
    }
}

/** Аватар гравця у стилі теми: у Чикаго — фішка, в інших — медальйон з ініціалом. */
@Composable
fun ThemedAvatar(name: String, id: String, size: Dp, dead: Boolean) {
    val look = LookState.look
    val c = look.colors
    val f = LocalFonts.current
    val letter = name.trim().firstOrNull()?.uppercase() ?: "?"
    val fs = (size.value * .45f).sp
    Box(Modifier.size(size).alpha(if (dead) .4f else 1f), contentAlignment = Alignment.Center) {
        when (look) {
            Look.CHICAGO -> {
                val chips = listOf(Res.drawable.chip_red, Res.drawable.chip_blue, Res.drawable.chip_green, Res.drawable.chip_purple, Res.drawable.chip_black)
                Image(painterResource(chips[(id.hashCode() and 0x7fffffff) % chips.size]), null, Modifier.fillMaxSize())
                Text(letter, color = Color(0xFFF6ECD6), fontFamily = f.display, fontWeight = FontWeight.Bold, fontSize = fs * .95f,
                    style = TextStyle(shadow = Shadow(Color.Black, Offset(0f, 1f), 3f)))
            }
            Look.CASE -> {
                Box(Modifier.fillMaxSize().border(1.5.dp, c.text.a(.8f), CircleShape))
                Text(letter, color = c.text, fontFamily = f.display, fontWeight = FontWeight.Bold, fontSize = fs)
            }
            Look.CINEMA -> {
                Box(Modifier.fillMaxSize().background(Color(0xFF1B0A0C), CircleShape).border(1.5.dp, c.accent, CircleShape))
                Text(letter, color = c.accent, fontFamily = f.display, fontSize = fs)
            }
            Look.NEON -> {
                Box(Modifier.fillMaxSize().neonGlass(RoundedCornerShape(50), avatarColor(id), if (LookState.night) .45f else .75f, Color.Black.a(.5f)))
                Text(letter, color = Color.White, fontFamily = f.display, fontWeight = FontWeight.Bold, fontSize = fs,
                    style = TextStyle(shadow = neonText(avatarColor(id))))
            }
        }
    }
}
