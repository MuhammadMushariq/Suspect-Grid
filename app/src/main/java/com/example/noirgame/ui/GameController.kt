package com.noirgame.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.noirgame.engine.game.Action
import com.noirgame.engine.game.ActionResult
import com.noirgame.engine.game.GameState
import com.noirgame.engine.game.PlayerView
import com.noirgame.engine.game.viewFor
import com.noirgame.engine.model.Role
import com.noirgame.engine.model.Seat
import com.noirgame.engine.modes.KillerVsInspector
import kotlin.random.Random

/**
 * Holds the game for the UI. Every accepted action pushes a new immutable state,
 * so undo is just dropping the last one.
 * (Phase 3 moves this into a ViewModel so it survives screen rotation.)
 */
class GameController(val mode: KillerVsInspector = KillerVsInspector()) {

    private var history by mutableStateOf(listOf(freshState()))

    /** Last error from the engine, e.g. "Illegal action". Cleared on the next good move. */
    var message by mutableStateOf<String?>(null)

    val state: GameState get() = history.last()

    /** What the player whose turn it is may see. */
    val view: PlayerView get() = state.viewFor(state.currentPlayer, mode)

    val canUndo: Boolean get() = history.size > 1

    fun submit(action: Action) {
        when (val result = mode.apply(state, state.currentPlayer, action)) {
            is ActionResult.Ok -> {
                history = history + result.state
                message = null
            }
            is ActionResult.Rejected -> message = result.reason
        }
    }

    fun undo() {
        if (canUndo) history = history.dropLast(1)
        message = null
    }

    fun newGame() {
        history = listOf(freshState())
        message = null
    }

    private fun freshState(): GameState = mode.setup(
        listOf(Seat("Killer", Role.KILLER), Seat("Inspector", Role.INSPECTOR)),
        Random(System.nanoTime()),
    )
}
