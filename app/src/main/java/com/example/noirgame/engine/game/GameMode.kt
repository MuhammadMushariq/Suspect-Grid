package com.noirgame.engine.game

import com.noirgame.engine.model.PlayerId
import com.noirgame.engine.model.Seat
import kotlin.random.Random

sealed interface ActionResult {
    data class Ok(val state: GameState) : ActionResult
    data class Rejected(val reason: String) : ActionResult
}

/**
 * One rule set (Killer vs Inspector, Spy Tag, FBI vs Mafia...).
 * Implementations must be pure: same state + action always gives the same result.
 * All randomness happens in [setup] (shuffling), so a game can be replayed from its seed and actions.
 */
interface GameMode {
    val id: String
    val displayName: String
    val playerCount: IntRange

    fun setup(seats: List<Seat>, random: Random): GameState

    /** Every action [player] may submit right now. Empty if it is not their turn. */
    fun legalActions(state: GameState, player: PlayerId): List<Action>

    fun apply(state: GameState, player: PlayerId, action: Action): ActionResult
}
