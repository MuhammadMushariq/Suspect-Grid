package com.noirgame.engine.game

import com.noirgame.engine.board.Axis
import com.noirgame.engine.board.Direction
import com.noirgame.engine.board.LineRef
import com.noirgame.engine.model.Seat
import kotlin.random.Random

/**
 * Turns actions into short strings and back, e.g. "S:2:LEFT", "K:14", "D".
 * A saved game is just its seats, seed and these strings: replaying them rebuilds the exact state.
 */
object ActionCodec {

    fun encode(action: Action): String = when (action) {
        is Action.Shift -> "S:${action.index}:${action.direction.name}"
        is Action.Collapse -> "C:${action.line.axis.name}:${action.line.index}"
        is Action.Kill -> "K:${action.target}"
        Action.Disguise -> "D"
        is Action.ChooseIdentity -> "I:${action.suspect}"
        is Action.Arrest -> "A:${action.target}"
        Action.Exonerate -> "E"
        is Action.ExonerateDiscard -> "X:${action.suspect}"
        is Action.Steal -> "T:${action.target}"
        is Action.QuickChange -> "Q:${action.suspect}"
        Action.Deputize -> "P"
        is Action.DismissOfficer -> "O:${action.officer}"
        is Action.ClaimTreasure -> "L:${action.target}"
    }

    fun decode(text: String): Action {
        val p = text.split(":")
        return when (p[0]) {
            "S" -> Action.Shift(p[1].toInt(), Direction.valueOf(p[2]))
            "C" -> Action.Collapse(LineRef(Axis.valueOf(p[1]), p[2].toInt()))
            "K" -> Action.Kill(p[1].toInt())
            "D" -> Action.Disguise
            "I" -> Action.ChooseIdentity(p[1].toInt())
            "A" -> Action.Arrest(p[1].toInt())
            "E" -> Action.Exonerate
            "X" -> Action.ExonerateDiscard(p[1].toInt())
            "T" -> Action.Steal(p[1].toInt())
            "Q" -> Action.QuickChange(p[1].toInt())
            "P" -> Action.Deputize
            "O" -> Action.DismissOfficer(p[1].toInt())
            "L" -> Action.ClaimTreasure(p[1].toInt())
            else -> throw IllegalArgumentException("Unknown action code: $text")
        }
    }
}

/**
 * Rebuilds a game from its seed and action list. Returns every state along the way
 * (the first is the starting state), or null if any action no longer applies,
 * e.g. a save from an older rules version.
 */
fun replay(mode: GameMode, seats: List<Seat>, seed: Long, actions: List<Action>): List<GameState>? {
    var state = mode.setup(seats, Random(seed))
    val states = mutableListOf(state)
    for (action in actions) {
        when (val r = mode.apply(state, state.currentPlayer, action)) {
            is ActionResult.Ok -> state = r.state
            is ActionResult.Rejected -> return null
        }
        states += state
    }
    return states
}
