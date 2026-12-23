package com.noirgame.engine.game

import com.noirgame.engine.model.PlayerId
import com.noirgame.engine.model.Seat
import kotlin.random.Random

/**
 * Small mutable wrapper for the UI layer: holds the current state and the history of states
 * (for undo or replays). In Phase 2 a ViewModel will expose [state] as a StateFlow.
 */
class Game(val mode: GameMode, initial: GameState) {

    private val _history = mutableListOf(initial)
    val history: List<GameState> get() = _history
    val state: GameState get() = _history.last()

    fun submit(player: PlayerId, action: Action): ActionResult {
        val result = mode.apply(state, player, action)
        if (result is ActionResult.Ok) _history += result.state
        return result
    }

    fun viewFor(player: PlayerId): PlayerView = state.viewFor(player, mode)

    companion object {
        fun start(mode: GameMode, seats: List<Seat>, seed: Long = Random.nextLong()): Game =
            Game(mode, mode.setup(seats, Random(seed)))
    }
}
