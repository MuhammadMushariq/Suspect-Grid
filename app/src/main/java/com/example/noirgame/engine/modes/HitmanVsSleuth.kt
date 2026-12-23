package com.noirgame.engine.modes

import com.noirgame.engine.board.Board
import com.noirgame.engine.game.Action
import com.noirgame.engine.game.ActionResult
import com.noirgame.engine.game.GameEvent
import com.noirgame.engine.game.GameMode
import com.noirgame.engine.game.GameState
import com.noirgame.engine.game.LoggedEvent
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

data class HitmanVsSleuthConfig(
    val rows: Int = 5,
    val cols: Int = 5,
    val hitListSize: Int = 4,
    val sleuthHandSize: Int = 3,
    val suspects: List<Suspect> = Roster.default,
)

/**
 * Hitman vs. Sleuth, 2 players.
 *
 * The Hitman works through a hit list of 4 face-down cards; the current target is face up for both players.
 * Hitman: Shift / Collapse / Kill an adjacent suspect / Evade (a disguise that adds a target to the list).
 * Sleuth: Shift / Collapse / Investigate an adjacent suspect or yourself / Exonerate.
 * A wrong investigation removes a face-down card from the hit list. Exonerating forces the Hitman to say
 * whether she is next to that suspect; killing a cleared suspect does NOT canvass in this mode.
 * Killing a card in the Sleuth's hand discards it; killing the Sleuth makes him take a new identity
 * from hand, and with an empty hand he loses.
 * Hitman wins by finishing the hit list or eliminating the Sleuth; Sleuth wins by investigating the Hitman.
 */
class HitmanVsSleuth(val config: HitmanVsSleuthConfig = HitmanVsSleuthConfig()) : GameMode {

    override val id = "hitman_vs_sleuth"
    override val displayName = "Hitman vs. Sleuth"
    override val playerCount = 2..2

    override fun setup(seats: List<Seat>, random: Random): GameState {
        require(seats.size == 2) { "Hitman vs. Sleuth needs exactly 2 players" }
        require(seats.count { it.role == Role.HITMAN } == 1 && seats.count { it.role == Role.SLEUTH } == 1) {
            "Need one Hitman and one Sleuth"
        }
        val cellCount = config.rows * config.cols
        require(config.suspects.size >= cellCount)

        val players = seats.sortedBy { if (it.role == Role.HITMAN) 0 else 1 }.mapIndexed { i, s ->
            Player(PlayerId(i), s.name, s.role, s.role.team)
        }
        val hitman = players[0]
        val sleuth = players[1]

        val suspects = config.suspects.take(cellCount)
        val board = Board.create(suspects.shuffled(random), config.rows, config.cols)
        val (hitList, d1) = EvidenceDeck(suspects.map { it.id }.shuffled(random)).draw(config.hitListSize)
        val (hitmanId, d2) = d1.draw()
        val (sleuthHand, deck) = d2.draw(config.sleuthHandSize)

        return GameState(
            modeId = id,
            board = board,
            deck = deck,
            discards = emptyList(),
            players = players,
            identities = mapOf(hitman.id to hitmanId),
            hands = mapOf(sleuth.id to sleuthHand),
            // The Sleuth picks an identity at setup, before the Hitman's first turn.
            currentPlayer = sleuth.id,
            turn = 1,
            killCount = 0,
            lastShift = null,
            pending = PendingDecision.ChooseIdentity(sleuth.id, then = hitman.id),
            outcome = null,
            log = listOf(
                LoggedEvent(1, null, GameEvent.GameStarted),
                LoggedEvent(1, null, GameEvent.TargetRevealed(hitList.first(), hitList.size)),
                LoggedEvent(1, null, GameEvent.NewIdentity(hitmanId), setOf(hitman.id)),
            ),
            hitList = hitList,
        )
    }

    override fun legalActions(state: GameState, player: PlayerId): List<Action> {
        if (state.isOver || state.currentPlayer != player) return emptyList()
        when (val p = state.pending) {
            is PendingDecision.ChooseIdentity ->
                return state.handOf(p.player).filter { state.board.isAlive(it) }.map { Action.ChooseIdentity(it) }
            is PendingDecision.ChooseExonerateDiscard ->
                return state.handOf(p.player).map { Action.ExonerateDiscard(it) }
            null -> Unit
            else -> return emptyList()
        }
        val identity = state.identities[player] ?: return emptyList()
        val board = state.board
        return buildList {
            addAll(BoardMoves.shifts(state))
            addAll(BoardMoves.collapses(state))
            when (state.player(player).role) {
                Role.HITMAN -> {
                    board.neighboursOf(identity).filter { it.isAlive }.forEach { add(Action.Kill(it.id)) }
                    if (state.deck.size >= 2) add(Action.Disguise)
                }
                Role.SLEUTH -> {
                    board.neighboursOf(identity).filter { it.isAlive }.forEach { add(Action.Arrest(it.id)) }
                    add(Action.Arrest(identity))
                    if (state.handOf(player).isNotEmpty() || !state.deck.isEmpty) add(Action.Exonerate)
                }
                else -> Unit
            }
        }
    }

    override fun apply(state: GameState, player: PlayerId, action: Action): ActionResult {
        if (state.isOver) return ActionResult.Rejected("The game is over")
        if (state.currentPlayer != player) return ActionResult.Rejected("It is not your turn")
        if (action !in legalActions(state, player)) return ActionResult.Rejected("Illegal action: $action")

        val tx = Transition(state, player)
        val hitman = state.playerWith(Role.HITMAN).id
        val sleuth = state.playerWith(Role.SLEUTH).id

        when (action) {
            is Action.ChooseIdentity -> {
                val p = state.pending as PendingDecision.ChooseIdentity
                tx.chooseIdentity(action, then = p.then)
            }
            is Action.Shift -> tx.shift(action)
            is Action.Collapse -> tx.collapse(action)
            is Action.Kill -> kill(tx, action.target, sleuth)
            Action.Disguise -> evade(tx)
            is Action.Arrest -> investigate(tx, action.target, hitman)
            Action.Exonerate -> {
                var s = tx.state
                if (!s.deck.isEmpty) {
                    val (drawn, deck) = s.deck.draw()
                    s = s.copy(deck = deck, hands = s.hands + (player to s.handOf(player) + drawn))
                    tx.state = s
                    tx.log(GameEvent.EvidenceDrawn(drawn), visibleTo = setOf(player))
                }
                tx.state = tx.state.copy(pending = PendingDecision.ChooseExonerateDiscard(player))
            }
            is Action.ExonerateDiscard -> {
                val s = tx.state
                val wasAlive = s.board.isAlive(action.suspect)
                tx.state = s.copy(
                    hands = s.hands + (player to s.handOf(player) - action.suspect),
                    discards = s.discards + action.suspect,
                    board = if (wasAlive) s.board.exonerate(action.suspect) else s.board,
                    pending = null,
                )
                tx.log(GameEvent.EvidenceDiscarded(action.suspect, wasAlive))
                val hitmanIdentity = tx.state.identities.getValue(hitman)
                tx.log(GameEvent.CanvassResult(action.suspect, hitman, tx.state.board.areAdjacent(hitmanIdentity, action.suspect)))
                tx.endTurn()
            }
            else -> return ActionResult.Rejected("Not part of this mode: $action")
        }
        return ActionResult.Ok(tx.state)
    }

    private fun kill(tx: Transition, target: Int, sleuth: PlayerId) {
        val kills = tx.state.killCount + 1
        tx.state = tx.state.copy(board = tx.state.board.kill(target), killCount = kills)
        tx.log(GameEvent.Killed(target, kills))

        // Hit list: strike off the target, then turn up the next living one.
        if (tx.state.hitList.firstOrNull() == target) {
            var list = tx.state.hitList.drop(1)
            while (list.isNotEmpty() && !tx.state.board.isAlive(list.first())) list = list.drop(1)
            tx.state = tx.state.copy(hitList = list)
            if (list.isEmpty()) {
                tx.win(Team.CRIMINALS, WinReason.HIT_LIST_COMPLETED)
                return
            }
            tx.log(GameEvent.TargetRevealed(list.first(), list.size))
        }

        // A card in the Sleuth's hand is discarded face up.
        if (target in tx.state.handOf(sleuth)) {
            tx.state = tx.state.copy(
                hands = tx.state.hands + (sleuth to tx.state.handOf(sleuth) - target),
                discards = tx.state.discards + target,
            )
            tx.log(GameEvent.EvidenceLost(sleuth, target))
        }

        // The Sleuth himself: take a new identity from hand, or lose.
        if (tx.state.identities[sleuth] == target) {
            tx.state = tx.state.copy(identities = tx.state.identities - sleuth)
            tx.log(GameEvent.IdentityKilled(sleuth, target))
            if (tx.state.handOf(sleuth).none { tx.state.board.isAlive(it) }) {
                tx.win(Team.CRIMINALS, WinReason.SLEUTH_ELIMINATED)
                return
            }
            tx.endTurn { next -> PendingDecision.ChooseIdentity(next, then = next) }
            return
        }
        tx.endTurn()
    }

    private fun evade(tx: Transition) {
        val actor = tx.actor
        val (drawn, deck) = tx.state.deck.draw()
        tx.state = tx.state.copy(deck = deck)
        if (tx.state.board.isAlive(drawn)) {
            val former = tx.state.identities.getValue(actor)
            tx.state = tx.state.copy(
                board = tx.state.board.exonerate(former),
                identities = tx.state.identities + (actor to drawn),
                discards = tx.state.discards + former,
            )
            tx.log(GameEvent.DisguiseSucceeded(former))
            tx.log(GameEvent.NewIdentity(drawn), visibleTo = setOf(actor))
            // The price of a new face: another name goes on the list.
            val (extra, rest) = tx.state.deck.draw()
            tx.state = tx.state.copy(deck = rest, hitList = tx.state.hitList + extra)
            tx.log(GameEvent.HitListExtended(tx.state.hitList.size))
        } else {
            tx.state = tx.state.copy(discards = tx.state.discards + drawn)
            tx.log(GameEvent.DisguiseFailed(drawn))
        }
        tx.endTurn()
    }

    private fun investigate(tx: Transition, target: Int, hitman: PlayerId) {
        if (target == tx.state.identities[hitman]) {
            tx.win(Team.LAW, WinReason.HITMAN_INVESTIGATED)
            return
        }
        tx.log(GameEvent.ArrestFailed(target))
        // A wrong guess costs a face-down card from the hit list (the face-up target stays).
        if (tx.state.hitList.size > 1) {
            val removed = tx.state.hitList.last()
            tx.state = tx.state.copy(
                hitList = tx.state.hitList.dropLast(1),
                deck = com.noirgame.engine.model.EvidenceDeck(tx.state.deck.cards + removed),
            )
            tx.log(GameEvent.HitListShortened(tx.state.hitList.size))
        }
        tx.endTurn()
    }
}
