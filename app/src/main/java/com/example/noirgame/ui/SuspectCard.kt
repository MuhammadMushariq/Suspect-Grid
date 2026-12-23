package com.noirgame.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.noirgame.engine.model.BoardCard
import com.noirgame.engine.model.Role

enum class CardBadge { TARGET, OFFICER }

/**
 * The suspect card from DESIGN.md.
 * Board size is designed at 54 dp wide and detail size at 176 dp wide;
 * everything scales with [width]. The height is always width × 4/3.
 *
 * Animations: flips to its dead side when killed, stamps CLEARED when exonerated,
 * and target brackets pulse.
 */
@Composable
fun SuspectCard(
    card: BoardCard,
    width: Dp,
    modifier: Modifier = Modifier,
    detail: Boolean = false,
    /** Set when this card is the viewer's own identity. */
    mine: Role? = null,
    /** Brass brackets: a suspect you can act on right now. */
    target: Boolean = false,
    /** Thief vs. Chief: this suspect still has a treasure token. */
    treasure: Boolean = false,
    /** A public role marker: the Hitman's current target, or a uniformed officer. */
    badge: CardBadge? = null,
) {
    val s = width.value / (if (detail) 176f else 54f)
    val height = width * (4f / 3f)
    val shape = RoundedCornerShape((if (detail) 10f else 5f).dp * s)
    val density = LocalDensity.current

    // 0 = alive face up, 180 = dead face up. Starts at its current value, so only a kill animates.
    val flip by animateFloatAsState(
        targetValue = if (card.isAlive) 0f else 180f,
        animationSpec = tween(350, easing = FastOutSlowInEasing),
        label = "flip",
    )
    val showDeadFace = flip > 90f

    Box(
        modifier
            .size(width, height)
            .graphicsLayer {
                rotationY = flip
                cameraDistance = 12f * density.density
            },
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { if (showDeadFace) rotationY = 180f } // keep the back face readable
                .shadow(if (showDeadFace) 0.dp else 3.dp * s, shape)
                .clip(shape)
                .background(if (showDeadFace) NoirPalette.Charcoal else NoirPalette.Paper)
                .border(
                    width = if (mine != null) (if (detail) 3.dp else 2.dp) * s else 1.dp,
                    color = when {
                        mine != null -> NoirPalette.Brass
                        showDeadFace -> NoirPalette.Line
                        else -> NoirPalette.PaperRule
                    },
                    shape = shape,
                ),
        ) {
            // Case number (detail only)
            if (detail) {
                Text(
                    "No. %02d".format(card.id + 1),
                    fontFamily = NoirFonts.Typewriter,
                    fontSize = (12f * s).sp,
                    color = if (showDeadFace) Color(0xFF77736C) else NoirPalette.Sepia,
                    modifier = Modifier.padding(10.dp * s),
                )
            }

            // Portrait
            val portrait = (if (detail) 128f else 40f).dp * s
            val portraitTop = (if (detail) 34f else 6f).dp * s
            val cleared = card.exonerated
            Canvas(
                Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = portraitTop)
                    .size(portrait),
            ) {
                silhouette(
                    ink = if (cleared) NoirPalette.SepiaFaded else NoirPalette.Sepia,
                    halo = if (cleared) NoirPalette.HaloFaded else NoirPalette.Halo,
                    dead = showDeadFace,
                )
            }

            // Name plate
            val parts = card.suspect.name.split(" ")
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(if (showDeadFace) NoirPalette.CharcoalPlate else NoirPalette.Plate)
                    .drawBehind {
                        drawLine(
                            if (showDeadFace) NoirPalette.Line else NoirPalette.PaperRule,
                            Offset(0f, 0f), Offset(size.width, 0f), strokeWidth = 1.dp.toPx(),
                        )
                    }
                    .padding(horizontal = 2.dp * s, vertical = (if (detail) 10f else 3.5f).dp * s),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val textColor = if (showDeadFace) NoirPalette.Chalk else NoirPalette.Ink
                if (detail) {
                    Text(parts.first(), fontFamily = NoirFonts.Display, fontSize = (14f * s).sp, color = textColor, maxLines = 1)
                }
                Text(
                    parts.drop(1).joinToString(" ").uppercase(),
                    fontFamily = NoirFonts.Display,
                    fontWeight = FontWeight.Bold,
                    fontSize = ((if (detail) 17f else 8f) * s).sp,
                    lineHeight = ((if (detail) 20f else 9.5f) * s).sp,
                    letterSpacing = 0.05.em,
                    color = textColor,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                    textDecoration = if (showDeadFace) TextDecoration.LineThrough else null,
                )
            }

            // Status marks
            if (detail) {
                AnimatedVisibility(
                    visible = cleared && !showDeadFace,
                    enter = scaleIn(initialScale = 1.4f, animationSpec = tween(150)) + fadeIn(tween(150)),
                    exit = fadeOut(),
                    modifier = Modifier.align(Alignment.TopCenter).offset(y = 82.dp * s),
                ) { Stamp("CLEARED", NoirPalette.InkBlue, s) }
                if (showDeadFace) {
                    Box(Modifier.align(Alignment.TopCenter).offset(y = 82.dp * s)) { Stamp("DECEASED", NoirPalette.BloodBright, s) }
                }
            } else {
                val markModifier = Modifier.align(Alignment.TopEnd).padding(3.dp * s).size(9.dp * s)
                AnimatedVisibility(
                    visible = cleared && !showDeadFace,
                    enter = scaleIn(initialScale = 1.6f, animationSpec = tween(150)) + fadeIn(tween(150)),
                    exit = fadeOut(),
                    modifier = markModifier,
                ) { Canvas(Modifier.fillMaxSize()) { tick(NoirPalette.InkBlue) } }
                if (showDeadFace) Canvas(markModifier) { cross(NoirPalette.BloodBright) }
            }

            // Target brackets (pulsing)
            if (target && !showDeadFace) {
                val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
                    initialValue = 0.55f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(tween(800), RepeatMode.Reverse),
                    label = "bracketAlpha",
                )
                Canvas(Modifier.fillMaxSize()) {
                    brackets(
                        color = NoirPalette.Brass.copy(alpha = pulse),
                        inset = (if (detail) 5f else 2f) * s * density.density,
                        arm = (if (detail) 18f else 9f) * s * density.density,
                        stroke = (if (detail) 3f else 2f) * density.density,
                    )
                }
            }

            // Treasure token
            if (treasure) {
                Canvas(
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(3.dp * s)
                        .size((if (detail) 18f else 9f).dp * s),
                ) {
                    drawCircle(NoirPalette.Brass)
                    drawCircle(NoirPalette.OnBrass, radius = size.minDimension * 0.3f, style = Stroke(width = size.minDimension * 0.1f))
                }
            }

            // Public badges
            when (badge) {
                CardBadge.TARGET -> if (!showDeadFace) {
                    Canvas(
                        Modifier
                            .align(Alignment.TopStart)
                            .padding(3.dp * s)
                            .size((if (detail) 20f else 11f).dp * s),
                    ) { crosshair(NoirPalette.BloodBright) }
                }
                CardBadge.OFFICER -> Text(
                    "OFFICER",
                    fontFamily = NoirFonts.Body,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = ((if (detail) 11f else 6.5f) * s).sp,
                    lineHeight = ((if (detail) 13f else 8.5f) * s).sp,
                    letterSpacing = 0.08.em,
                    color = Color.White,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .background(NoirPalette.InkBlue)
                        .padding(vertical = 1.dp * s),
                )
                null -> Unit
            }

            // "YOU" marker for your own identity
            if (mine != null && !showDeadFace) {
                val color = roleColor(mine.team == com.noirgame.engine.model.Team.CRIMINALS)
                if (detail) {
                    Text(
                        "YOU · ${mine.label.uppercase()}",
                        fontFamily = NoirFonts.Body,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = (11f * s).sp,
                        letterSpacing = 0.08.em,
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .background(color, RoundedCornerShape(bottomStart = 6.dp))
                            .padding(horizontal = 8.dp * s, vertical = 4.dp * s),
                    )
                } else {
                    Text(
                        "YOU",
                        fontFamily = NoirFonts.Body,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = (8f * s).sp,
                        lineHeight = (10f * s).sp,
                        letterSpacing = 0.1.em,
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .background(color)
                            .padding(vertical = 1.dp * s),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun Stamp(text: String, color: Color, s: Float) {
    Text(
        text,
        fontFamily = NoirFonts.Typewriter,
        fontSize = (17f * s).sp,
        letterSpacing = 0.12.em,
        color = color,
        modifier = Modifier
            .rotate(-14f)
            .border(2.dp, color, RoundedCornerShape(3.dp))
            .background(NoirPalette.Paper.copy(alpha = 0.55f))
            .padding(horizontal = 8.dp * s, vertical = 2.dp * s),
    )
}

/** Fedora silhouette on a 60×60 grid, scaled to the canvas. */
private fun DrawScope.silhouette(ink: Color, halo: Color, dead: Boolean) {
    val u = size.minDimension / 60f
    val shoulders = Path().apply {
        moveTo(10 * u, 60 * u)
        quadraticBezierTo(12 * u, 41 * u, 30 * u, 40 * u)
        quadraticBezierTo(48 * u, 41 * u, 50 * u, 60 * u)
        if (!dead) close()
    }
    val crown = Path().apply {
        moveTo(21 * u, 22 * u)
        lineTo(23 * u, 11 * u)
        quadraticBezierTo(30 * u, 8 * u, 37 * u, 11 * u)
        lineTo(39 * u, 22 * u)
        if (!dead) close()
    }
    if (dead) {
        val stroke = Stroke(width = 1.6f * u, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3 * u, 2 * u)))
        drawPath(shoulders, NoirPalette.Chalk, style = stroke)
        drawCircle(NoirPalette.Chalk, 8.5f * u, Offset(30 * u, 27 * u), style = stroke)
        drawPath(crown, NoirPalette.Chalk, style = stroke)
    } else {
        drawCircle(halo, 29 * u, Offset(30 * u, 30 * u))
        drawPath(shoulders, ink)
        drawRect(ink, Offset(26 * u, 33 * u), Size(8 * u, 8 * u))
        drawCircle(ink, 8.5f * u, Offset(30 * u, 27 * u))
        drawPath(crown, ink)
        drawOval(ink, Offset(14 * u, 18.8f * u), Size(32 * u, 6.4f * u))
    }
}

private fun DrawScope.crosshair(color: Color) {
    val r = size.minDimension / 2f
    val c = Offset(r, r)
    val w = size.minDimension * 0.12f
    drawCircle(color, radius = r * 0.62f, center = c, style = Stroke(width = w))
    drawLine(color, Offset(c.x, 0f), Offset(c.x, size.height), strokeWidth = w)
    drawLine(color, Offset(0f, c.y), Offset(size.width, c.y), strokeWidth = w)
}

private fun DrawScope.tick(color: Color) {
    val u = size.minDimension / 10f
    val p = Path().apply {
        moveTo(1.5f * u, 5.5f * u); lineTo(4f * u, 8f * u); lineTo(8.5f * u, 2f * u)
    }
    drawPath(p, color, style = Stroke(width = 2f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun DrawScope.cross(color: Color) {
    val u = size.minDimension / 10f
    drawLine(color, Offset(u, u), Offset(9 * u, 9 * u), strokeWidth = 2f * u)
    drawLine(color, Offset(9 * u, u), Offset(u, 9 * u), strokeWidth = 2f * u)
}

private fun DrawScope.brackets(color: Color, inset: Float, arm: Float, stroke: Float) {
    val w = size.width
    val h = size.height
    val st = Stroke(width = stroke)
    fun corner(x: Float, y: Float, dx: Float, dy: Float) {
        val p = Path().apply {
            moveTo(x, y + dy * arm); lineTo(x, y); lineTo(x + dx * arm, y)
        }
        drawPath(p, color, style = st)
    }
    corner(inset, inset, 1f, 1f)
    corner(w - inset, inset, -1f, 1f)
    corner(inset, h - inset, 1f, -1f)
    corner(w - inset, h - inset, -1f, -1f)
}
