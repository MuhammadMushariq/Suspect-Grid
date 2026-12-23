package com.noirgame.engine.modes

import com.noirgame.engine.board.Direction
import com.noirgame.engine.game.Action
import com.noirgame.engine.game.GameState

/** Shift and Collapse, shared by every NOIR-style mode. */
object BoardMoves {

    /** All legal shifts, excluding a move that would undo the previous turn's shift. */
    fun shifts(state: GameState): List<Action.Shift> {
        val board = state.board
        val undo = state.lastShift?.let { Action.Shift(it.index, it.direction.opposite) }
        return buildList {
            for (dir in Direction.entries) {
                if (board.lineLength(dir.axis) < 2) continue
                for (i in 0 until board.lineCount(dir.axis)) add(Action.Shift(i, dir))
            }
        }.filter { it != undo }
    }

    fun collapses(state: GameState): List<Action.Collapse> =
        state.board.collapsibleLines().map { Action.Collapse(it) }
}
