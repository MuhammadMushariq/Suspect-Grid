package com.noirgame.engine.modes

import com.noirgame.engine.game.Action
import com.noirgame.engine.game.GameEvent
import com.noirgame.engine.game.GameState
import com.noirgame.engine.game.LoggedEvent
import com.noirgame.engine.game.Outcome
import com.noirgame.engine.game.PendingDecision
import com.noirgame.engine.game.WinReason
import com.noirgame.engine.model.PlayerId
import com.noirgame.engine.model.Team

/** Builds the next state for one action. Shared bookkeeping for the newer modes. */
internal class Transition(var state: GameState, val actor: PlayerId) {

    fun log(event: GameEvent, visibleTo: Set<PlayerId>? = null) {
        state = state.copy(log = state.log + LoggedEvent(state.turn, actor, event, visibleTo))
    }

    fun everyoneBut(player: PlayerId): Set<PlayerId> = state.players.map { it.id }.toSet() - player

    fun win(team: Team, reason: WinReason) {
        val outcome = Outcome(team, state.players.filter { it.team == team }.map { it.id }, reason)
        state = state.copy(outcome = outcome, pending = null)
        log(GameEvent.GameOver(outcome))
    }

    /** Hands the turn to the next player, optionally with a decision they must make first. */
    fun endTurn(lastShift: Action.Shift? = null, thenPending: ((PlayerId) -> PendingDecision?)? = null) {
        if (state.isOver) return
        val order = state.players.map { it.id }
        val next = order[(order.indexOf(state.currentPlayer) + 1) % order.size]
        state = state.copy(
            currentPlayer = next,
            turn = state.turn + 1,
            lastShift = lastShift,
            pending = thenPending?.invoke(next),
        )
    }

    fun shift(a: Action.Shift) {
        state = state.copy(board = state.board.shift(a.index, a.direction))
        log(GameEvent.Shifted(a.index, a.direction))
        endTurn(lastShift = a)
    }

    fun collapse(a: Action.Collapse) {
        state = state.copy(board = state.board.collapse(a.line))
        log(GameEvent.Collapsed(a.line))
        endTurn()
    }

    /** A free identity pick from hand (does not use a turn). */
    fun chooseIdentity(a: Action.ChooseIdentity, then: PlayerId) {
        state = state.copy(
            identities = state.identities + (actor to a.suspect),
            hands = state.hands + (actor to state.handOf(actor) - a.suspect),
            currentPlayer = then,
            pending = null,
        )
        log(GameEvent.IdentityChosen(null), visibleTo = everyoneBut(actor))
        log(GameEvent.IdentityChosen(a.suspect), visibleTo = setOf(actor))
    }
}
