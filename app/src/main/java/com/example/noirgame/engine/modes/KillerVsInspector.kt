package com.noirgame.engine.modes

import com.noirgame.engine.board.Board
import com.noirgame.engine.game.Action
import com.noirgame.engine.game.ActionResult
import com.noirgame.engine.game.GameEvent
import com.noirgame.engine.game.GameMode
import com.noirgame.engine.game.GameState
import com.noirgame.engine.game.LoggedEvent
import com.noirgame.engine.game.Outcome
import com.noirgame.engine.game.PendingDecision
import com.noirgame.engine.game.WinReason
import com.noirgame.engine.model.EvidenceDeck
import com.noirgame.engine.model.Player
import com.noirgame.engine.model.PlayerId
import com.noirgame.engine.model.Role
import com.noirgame.engine.model.Roster
import com.noirgame.engine.model.Seat
import com.noirgame.engine.model.Suspect
import com.noirgame.engine.model.Team
import kotlin.random.Random

data class KillerVsInspectorConfig(
    val rows: Int = 5,
    val cols: Int = 5,
    /**
     * Total kills that win for the Killer. Reviews of the Black Box Edition say 14;
     * Board Game Arena's classic rules say 16. Check your rulebook and adjust.
     */
    val killsToWin: Int = 14,
    val inspectorHandSize: Int = 4,
    /** Standard mode: exonerating, or killing an exonerated suspect, forces an adjacency answer. */
    val canvassing: Boolean = true,
    val suspects: List<Suspect> = Roster.default,
)

/**
 * Killer vs. Inspector, 2 players.
 *
 * Killer: turn 1 must Kill. Afterwards Shift / Collapse / Kill / Disguise.
 * Inspector: turn 1 chooses an identity from a 4-card hand (keeps 3 as evidence).
 * Afterwards Shift / Collapse / Arrest / Exonerate.
 * Killer wins by killing the Inspector or reaching [KillerVsInspectorConfig.killsToWin].
 * Inspector wins by arresting the Killer.
 */
class KillerVsInspector(
    val config: KillerVsInspectorConfig = KillerVsInspectorConfig(),
) : GameMode {

    override val id = "killer_vs_inspector"
    override val displayName = "Killer vs. Inspector"
    override val playerCount = 2..2

    // ---------------------------------------------------------------- setup

    override fun setup(seats: List<Seat>, random: Random): GameState {
        require(seats.size == 2) { "Killer vs. Inspector needs exactly 2 players" }
        require(seats.count { it.role == Role.KILLER } == 1) { "Need exactly one Killer" }
        require(seats.count { it.role == Role.INSPECTOR } == 1) { "Need exactly one Inspector" }
        val cellCount = config.rows * config.cols
        require(config.suspects.size >= cellCount) { "Need at least $cellCount suspects" }

        // Killer always goes first, so seat them first.
        val players = seats.sortedBy { if (it.role == Role.KILLER) 0 else 1 }.mapIndexed { i, seat ->
            Player(
                id = PlayerId(i),
                name = seat.name,
                role = seat.role,
                team = if (seat.role == Role.KILLER) Team.CRIMINALS else Team.LAW,
            )
        }
        val killer = players[0]
        val inspector = players[1]

        val suspects = config.suspects.take(cellCount)
        val board = Board.create(suspects.shuffled(random), config.rows, config.cols)
        val fullDeck = EvidenceDeck(suspects.map { it.id }.shuffled(random))
        val (killerIdentity, afterKiller) = fullDeck.draw()
        val (inspectorHand, deck) = afterKiller.draw(config.inspectorHandSize)

        return GameState(
            modeId = id,
            board = board,
            deck = deck,
            discards = emptyList(),
            players = players,
            identities = mapOf(killer.id to killerIdentity),
            hands = mapOf(inspector.id to inspectorHand),
            currentPlayer = killer.id,
            turn = 1,
            killCount = 0,
            lastShift = null,
            pending = null,
            outcome = null,
            log = listOf(
                LoggedEvent(1, null, GameEvent.GameStarted),
                LoggedEvent(1, null, GameEvent.NewIdentity(killerIdentity), setOf(killer.id)),
            ),
        )
    }

    // -------------------------------------------------------- legal actions

    override fun legalActions(state: GameState, player: PlayerId): List<Action> {
        if (state.isOver || state.currentPlayer != player) return emptyList()

        when (val pending = state.pending) {
            is PendingDecision.ChooseExonerateDiscard ->
                return state.handOf(pending.player).map { Action.ExonerateDiscard(it) }
            null -> Unit
            else -> return emptyList()
        }

        return when (state.player(player).role) {
            Role.KILLER -> killerActions(state, player)
            Role.INSPECTOR -> inspectorActions(state, player)
            else -> emptyList()
        }
    }

    private fun killerActions(state: GameState, player: PlayerId): List<Action> {
        val identity = state.identities.getValue(player)
        val kills = state.board.neighboursOf(identity).filter { it.isAlive }.map { Action.Kill(it.id) }
        if (state.turn == 1) return kills // opening turn: must kill
        return buildList {
            addAll(BoardMoves.shifts(state))
            addAll(BoardMoves.collapses(state))
            addAll(kills)
            if (!state.deck.isEmpty) add(Action.Disguise)
        }
    }

    private fun inspectorActions(state: GameState, player: PlayerId): List<Action> {
        val identity = state.identities[player]
            ?: return state.handOf(player).filter { state.board.isAlive(it) }.map { Action.ChooseIdentity(it) }
        return buildList {
            addAll(BoardMoves.shifts(state))
            addAll(BoardMoves.collapses(state))
            state.board.neighboursOf(identity).filter { it.isAlive }.forEach { add(Action.Arrest(it.id)) }
            add(Action.Arrest(identity)) // a bluff "arrest" of yourself is allowed
            if (!state.deck.isEmpty) add(Action.Exonerate)
        }
    }

    // ---------------------------------------------------------------- apply

    override fun apply(state: GameState, player: PlayerId, action: Action): ActionResult {
        if (state.isOver) return ActionResult.Rejected("The game is over")
        if (state.currentPlayer != player) return ActionResult.Rejected("It is not your turn")
        if (action !in legalActions(state, player)) return ActionResult.Rejected("Illegal action: $action")

        val tx = Transition(state, player)
        when (action) {
            is Action.Shift -> tx.shift(action)
            is Action.Collapse -> tx.collapse(action)
            is Action.Kill -> tx.kill(action)
            Action.Disguise -> tx.disguise()
            is Action.ChooseIdentity -> tx.chooseIdentity(action)
            is Action.Arrest -> tx.arrest(action)
            Action.Exonerate -> tx.exonerateDraw()
            is Action.ExonerateDiscard -> tx.exonerateDiscard(action)
            else -> return ActionResult.Rejected("Not part of this mode: $action")
        }
        return ActionResult.Ok(tx.state)
    }

    /** Builds the next state for one submitted action. */
    private inner class Transition(var state: GameState, val actor: PlayerId) {

        private val killer get() = state.playerWith(Role.KILLER)
        private val inspector get() = state.playerWith(Role.INSPECTOR)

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

        fun kill(a: Action.Kill) {
            val wasExonerated = state.board.card(a.target)?.exonerated == true
            val kills = state.killCount + 1
            state = state.copy(board = state.board.kill(a.target), killCount = kills)
            log(GameEvent.Killed(a.target, kills))

            val inspectorIdentity = state.identities[inspector.id]
            when {
                a.target == inspectorIdentity -> win(Team.CRIMINALS, WinReason.INSPECTOR_KILLED)
                else -> {
                    if (config.canvassing && wasExonerated && inspectorIdentity != null) {
                        val adjacent = state.board.areAdjacent(inspectorIdentity, a.target)
                        log(GameEvent.CanvassResult(a.target, inspector.id, adjacent))
                    }
                    if (kills >= config.killsToWin) win(Team.CRIMINALS, WinReason.KILL_QUOTA_REACHED)
                }
            }
            endTurn()
        }

        fun disguise() {
            val (drawn, deck) = state.deck.draw()
            state = state.copy(deck = deck)
            if (state.board.isAlive(drawn)) {
                val former = state.identities.getValue(actor)
                state = state.copy(
                    board = state.board.exonerate(former),
                    identities = state.identities + (actor to drawn),
                    discards = state.discards + former,
                )
                log(GameEvent.DisguiseSucceeded(former))
                log(GameEvent.NewIdentity(drawn), visibleTo = setOf(actor))
            } else {
                state = state.copy(discards = state.discards + drawn)
                log(GameEvent.DisguiseFailed(drawn))
            }
            endTurn()
        }

        fun chooseIdentity(a: Action.ChooseIdentity) {
            state = state.copy(
                identities = state.identities + (actor to a.suspect),
                hands = state.hands + (actor to state.handOf(actor) - a.suspect),
            )
            log(GameEvent.IdentityChosen(null), visibleTo = state.players.map { it.id }.toSet() - actor)
            log(GameEvent.IdentityChosen(a.suspect), visibleTo = setOf(actor))
            endTurn()
        }

        fun arrest(a: Action.Arrest) {
            if (a.target == state.identities[killer.id]) {
                win(Team.LAW, WinReason.KILLER_ARRESTED)
            } else {
                log(GameEvent.ArrestFailed(a.target))
            }
            endTurn()
        }

        fun exonerateDraw() {
            val (drawn, deck) = state.deck.draw()
            state = state.copy(
                deck = deck,
                hands = state.hands + (actor to state.handOf(actor) + drawn),
                pending = PendingDecision.ChooseExonerateDiscard(actor),
            )
            log(GameEvent.EvidenceDrawn(drawn), visibleTo = setOf(actor))
            // Turn continues: the Inspector must now discard.
        }

        fun exonerateDiscard(a: Action.ExonerateDiscard) {
            val wasAlive = state.board.isAlive(a.suspect)
            state = state.copy(
                hands = state.hands + (actor to state.handOf(actor) - a.suspect),
                discards = state.discards + a.suspect,
                board = if (wasAlive) state.board.exonerate(a.suspect) else state.board,
                pending = null,
            )
            log(GameEvent.EvidenceDiscarded(a.suspect, wasAlive))
            if (config.canvassing) {
                val killerIdentity = state.identities.getValue(killer.id)
                val adjacent = state.board.areAdjacent(killerIdentity, a.suspect)
                log(GameEvent.CanvassResult(a.suspect, killer.id, adjacent))
            }
            endTurn()
        }

        // ---------------------------------------------------------- helpers

        private fun log(event: GameEvent, visibleTo: Set<PlayerId>? = null) {
            state = state.copy(log = state.log + LoggedEvent(state.turn, actor, event, visibleTo))
        }

        private fun win(team: Team, reason: WinReason) {
            val outcome = Outcome(team, state.players.filter { it.team == team }.map { it.id }, reason)
            state = state.copy(outcome = outcome)
            log(GameEvent.GameOver(outcome))
        }

        private fun endTurn(lastShift: Action.Shift? = null) {
            if (state.isOver) {
                state = state.copy(pending = null)
                return
            }
            val order = state.players.map { it.id }
            val next = order[(order.indexOf(state.currentPlayer) + 1) % order.size]
            state = state.copy(
                currentPlayer = next,
                turn = state.turn + 1,
                lastShift = lastShift,
                pending = null,
            )
        }
    }
}
