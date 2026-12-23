package com.noirgame.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.noirgame.engine.board.Axis
import com.noirgame.engine.board.Board
import com.noirgame.engine.board.Direction
import com.noirgame.engine.board.LineRef
import com.noirgame.engine.board.Position
import com.noirgame.engine.game.Action
import com.noirgame.engine.model.Role
import com.noirgame.engine.model.SuspectId
import kotlin.math.abs

/** A shift to animate. [key] changes for every new shift so the animation replays. */
data class ShiftAnimation(val key: Int, val index: Int, val direction: Direction)

private val Strip = 24.dp
private val Gap = 4.dp

/**
 * The suspect grid with chevron arrows on all four sides.
 * Swipe a row sideways or a column up/down to shift it, or tap an arrow.
 * Tap a suspect to act on them.
 */
@Composable
fun BoardView(
    board: Board,
    /** Suspects drawn with brass target brackets. */
    highlighted: Set<SuspectId>,
    legalShifts: Set<Action.Shift>,
    /** Identities to mark with the "YOU" style (your own, or everyone's at game over). */
    identities: Map<SuspectId, Role>,
    onShift: (Action.Shift) -> Unit,
    onCardTap: (SuspectId) -> Unit,
    modifier: Modifier = Modifier,
    shiftAnimation: ShiftAnimation? = null,
    treasure: Set<SuspectId> = emptySet(),
    badges: Map<SuspectId, CardBadge> = emptyMap(),
) {
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val available = maxWidth - Strip * 2 - Gap * 2 - Gap * (board.cols - 1)
        val cardW: Dp = minOf(available / board.cols, 64.dp)
        val cardH: Dp = cardW * (4f / 3f)

        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Gap)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Gap)) {
                Spacer(Modifier.width(Strip))
                for (c in 0 until board.cols) Chevron(Action.Shift(c, Direction.UP), cardW, Strip, legalShifts, onShift)
                Spacer(Modifier.width(Strip))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Gap)) {
                Column(verticalArrangement = Arrangement.spacedBy(Gap)) {
                    for (r in 0 until board.rows) Chevron(Action.Shift(r, Direction.LEFT), Strip, cardH, legalShifts, onShift)
                }
                SuspectGrid(board, cardW, cardH, highlighted, identities, onShift, onCardTap, shiftAnimation, treasure, badges)
                Column(verticalArrangement = Arrangement.spacedBy(Gap)) {
                    for (r in 0 until board.rows) Chevron(Action.Shift(r, Direction.RIGHT), Strip, cardH, legalShifts, onShift)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Gap)) {
                Spacer(Modifier.width(Strip))
                for (c in 0 until board.cols) Chevron(Action.Shift(c, Direction.DOWN), cardW, Strip, legalShifts, onShift)
                Spacer(Modifier.width(Strip))
            }
        }
    }
}

@Composable
private fun SuspectGrid(
    board: Board,
    cardW: Dp,
    cardH: Dp,
    highlighted: Set<SuspectId>,
    identities: Map<SuspectId, Role>,
    onShift: (Action.Shift) -> Unit,
    onCardTap: (SuspectId) -> Unit,
    shiftAnimation: ShiftAnimation?,
    treasure: Set<SuspectId>,
    badges: Map<SuspectId, CardBadge>,
) {
    val currentBoard by rememberUpdatedState(board)
    val currentOnShift by rememberUpdatedState(onShift)
    val currentOnTap by rememberUpdatedState(onCardTap)

    // Slide the shifted line from its old position into place.
    val progress = remember { Animatable(0f) }
    LaunchedEffect(shiftAnimation?.key) {
        if (shiftAnimation != null) {
            progress.snapTo(1f)
            progress.animateTo(0f, tween(220, easing = FastOutSlowInEasing))
        }
    }
    val density = LocalDensity.current
    val pitchX = with(density) { (cardW + Gap).toPx() }
    val pitchY = with(density) { (cardH + Gap).toPx() }

    Column(
        verticalArrangement = Arrangement.spacedBy(Gap),
        modifier = Modifier
            .clipToBounds()
            .pointerInput(Unit) {
                detectTapGestures { pos ->
                    val p = cellAt(pos, size, currentBoard)
                    if (p != null) currentOnTap(currentBoard.cardAt(p).id)
                }
            }
            .pointerInput(Unit) {
                var start = Offset.Zero
                var total = Offset.Zero
                detectDragGestures(
                    onDragStart = { start = it; total = Offset.Zero },
                    onDragEnd = {
                        val b = currentBoard
                        val p = cellAt(start, size, b)
                        val threshold = size.width / b.cols / 3f
                        val shift = when {
                            p == null -> null
                            abs(total.x) >= abs(total.y) && abs(total.x) > threshold ->
                                Action.Shift(p.row, if (total.x > 0) Direction.RIGHT else Direction.LEFT)
                            abs(total.y) > threshold ->
                                Action.Shift(p.col, if (total.y > 0) Direction.DOWN else Direction.UP)
                            else -> null
                        }
                        if (shift != null) currentOnShift(shift)
                    },
                ) { change, drag ->
                    change.consume()
                    total += drag
                }
            },
    ) {
        for (r in 0 until board.rows) {
            Row(horizontalArrangement = Arrangement.spacedBy(Gap)) {
                for (c in 0 until board.cols) {
                    val card = board.cardAt(Position(r, c))
                    val anim = shiftAnimation
                    val moving = anim != null && LineRef(anim.direction.axis, anim.index).let { line ->
                        if (line.axis == Axis.ROW) line.index == r else line.index == c
                    }
                    // key by suspect, so a card keeps its own animation state when it moves
                    key(card.id) {
                        SuspectCard(
                            card = card,
                            width = cardW,
                            target = card.id in highlighted,
                            mine = identities[card.id],
                            treasure = card.id in treasure,
                            badge = badges[card.id],
                            modifier = if (moving && anim != null) {
                                Modifier.graphicsLayer {
                                    val t = -anim.direction.step * progress.value
                                    if (anim.direction.axis == Axis.ROW) translationX = t * pitchX
                                    else translationY = t * pitchY
                                }
                            } else Modifier,
                        )
                    }
                }
            }
        }
    }
}

private fun cellAt(pos: Offset, size: IntSize, board: Board): Position? {
    if (size.width == 0 || size.height == 0) return null
    val col = (pos.x / (size.width.toFloat() / board.cols)).toInt()
    val row = (pos.y / (size.height.toFloat() / board.rows)).toInt()
    return if (row in 0 until board.rows && col in 0 until board.cols) Position(row, col) else null
}

/** A chevron in a thin touch strip. Greyed out when that shift isn't allowed. */
@Composable
private fun Chevron(
    shift: Action.Shift,
    w: Dp,
    h: Dp,
    legal: Set<Action.Shift>,
    onShift: (Action.Shift) -> Unit,
) {
    val enabled = shift in legal
    val color = if (enabled) NoirPalette.Brass else NoirPalette.Disabled
    val line = if (shift.direction.axis == Axis.ROW) "row" else "column"
    Box(
        Modifier
            .size(w, h)
            .clip(RoundedCornerShape(6.dp))
            .then(if (enabled) Modifier.clickable { onShift(shift) } else Modifier)
            .semantics { contentDescription = "Shift $line ${shift.index + 1} ${shift.direction.name.lowercase()}" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(14.dp)) {
            val u = size.minDimension / 12f
            val path = Path().apply {
                when (shift.direction) {
                    Direction.UP -> { moveTo(2 * u, 8 * u); lineTo(6 * u, 4 * u); lineTo(10 * u, 8 * u) }
                    Direction.DOWN -> { moveTo(2 * u, 4 * u); lineTo(6 * u, 8 * u); lineTo(10 * u, 4 * u) }
                    Direction.LEFT -> { moveTo(8 * u, 2 * u); lineTo(4 * u, 6 * u); lineTo(8 * u, 10 * u) }
                    Direction.RIGHT -> { moveTo(4 * u, 2 * u); lineTo(8 * u, 6 * u); lineTo(4 * u, 10 * u) }
                }
            }
            drawPath(path, color, style = Stroke(width = 1.8f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}
