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
import com.noirgame.engine.model.SuspectId
import com.noirgame.engine.model.Team
import kotlin.random.Random

data class ThiefVsChiefConfig(
    val rows: Int = 5,
    val cols: Int = 5,
    val thiefHandSize: Int = 3,
    val uniformedOfficers: Int = 2,
    val suspects: List<Suspect> = Roster.default,
)

/**
 * Master Thief vs. Chief of Police, 2 players. Nobody dies, so there is no Collapse.
 *
 * Every suspect starts with a treasure token.
 * Thief: holds 3 identities, one active. Shift / Steal (from an adjacent suspect or your active identity) /
 * Quick Change (pick any of your 3 identities as the active one, even the same).
 * Chief: a secret plain-clothes identity plus 2 public uniformed officers.
 * Shift / Accuse a suspect next to the plain-clothes identity or any officer /
 * Deputize (draw a new officer, then dismiss one; the Thief then grabs any one treasure for free).
 * Thief wins by stealing all 25 treasures; Chief wins by accusing her active identity.
 */
class ThiefVsChief(val config: ThiefVsChiefConfig = ThiefVsChiefConfig()) : GameMode {

    override val id = "thief_vs_chief"
    override val displayName = "Master Thief vs. Chief of Police"
    override val playerCount = 2..2

    override fun setup(seats: List<Seat>, random: Random): GameState {
        require(seats.size == 2) { "Thief vs. Chief needs exactly 2 players" }
        require(seats.count { it.role == Role.THIEF } == 1 && seats.count { it.role == Role.CHIEF } == 1) {
            "Need one Thief and one Chief"
        }
        val cellCount = config.rows * config.cols
        require(config.suspects.size >= cellCount)

        val players = seats.sortedBy { if (it.role == Role.THIEF) 0 else 1 }.mapIndexed { i, s ->
            Player(PlayerId(i), s.name, s.role, s.role.team)
        }
        val thief = players[0]
        val chief = players[1]

        val suspects = config.suspects.take(cellCount)
        val board = Board.create(suspects.shuffled(random), config.rows, config.cols)
        val (thiefHand, d1) = EvidenceDeck(suspects.map { it.id }.shuffled(random)).draw(config.thiefHandSize)
        val (plainClothes, d2) = d1.draw()
        val (officers, deck) = d2.draw(config.uniformedOfficers)

        return GameState(
            modeId = id,
            board = board,
            deck = deck,
            discards = emptyList(),
            players = players,
            identities = mapOf(chief.id to plainClothes),
            hands = mapOf(thief.id to thiefHand),
            currentPlayer = thief.id,
            turn = 1,
            killCount = 0,
            lastShift = null,
            pending = PendingDecision.ChooseIdentity(thief.id, then = thief.id),
            outcome = null,
            log = buildList {
                add(LoggedEvent(1, null, GameEvent.GameStarted))
                officers.forEach { add(LoggedEvent(1, null, GameEvent.Deputized(it))) }
                add(LoggedEvent(1, null, GameEvent.NewIdentity(plainClothes), setOf(chief.id)))
            },
            treasure = suspects.map { it.id }.toSet(),
            officers = officers,
        )
    }

    override fun legalActions(state: GameState, player: PlayerId): List<Action> {
        if (state.isOver || state.currentPlayer != player) return emptyList()
        when (val p = state.pending) {
            is PendingDecision.ChooseIdentity -> return state.handOf(p.player).map { Action.ChooseIdentity(it) }
            is PendingDecision.ChooseDeputyDiscard -> return state.officers.map { Action.DismissOfficer(it) }
            is PendingDecision.ClaimTreasure -> return state.treasure.sorted().map { Action.ClaimTreasure(it) }
            null -> Unit
            else -> return emptyList()
        }
        val identity = state.identities[player] ?: return emptyList()
        val board = state.board
        return buildList {
            addAll(BoardMoves.shifts(state))
            when (state.player(player).role) {
                Role.THIEF -> {
                    (board.neighboursOf(identity).map { it.id } + identity)
                        .filter { it in state.treasure }
                        .forEach { add(Action.Steal(it)) }
                    (state.handOf(player) + identity).forEach { add(Action.QuickChange(it)) }
                }
                Role.CHIEF -> {
                    accusable(state, identity).forEach { add(Action.Arrest(it)) }
                    if (!state.deck.isEmpty) add(Action.Deputize)
                }
                else -> Unit
            }
        }
    }

    /** Everyone next to the plain-clothes identity or any uniformed officer. */
    fun accusable(state: GameState, plainClothes: SuspectId): List<SuspectId> =
        (listOf(plainClothes) + state.officers)
            .flatMap { state.board.neighboursOf(it) }
            .map { it.id }
            .distinct()
            .sorted()

    override fun apply(state: GameState, player: PlayerId, action: Action): ActionResult {
        if (state.isOver) return ActionResult.Rejected("The game is over")
        if (state.currentPlayer != player) return ActionResult.Rejected("It is not your turn")
        if (action !in legalActions(state, player)) return ActionResult.Rejected("Illegal action: $action")

        val tx = Transition(state, player)
        val thief = state.playerWith(Role.THIEF).id

        when (action) {
            is Action.ChooseIdentity -> {
                val p = state.pending as PendingDecision.ChooseIdentity
                tx.chooseIdentity(action, then = p.then)
            }
            is Action.Shift -> tx.shift(action)
            is Action.Steal -> {
                takeTreasure(tx, action.target) { s, total -> GameEvent.Stole(s, total) }
                tx.endTurn()
            }
            is Action.QuickChange -> {
                val current = tx.state.identities.getValue(player)
                tx.state = tx.state.copy(
                    identities = tx.state.identities + (player to action.suspect),
                    hands = tx.state.hands + (player to (tx.state.handOf(player) + current - action.suspect).sorted()),
                )
                tx.log(GameEvent.QuickChanged)
                tx.log(GameEvent.NewIdentity(action.suspect), visibleTo = setOf(player))
                tx.endTurn()
            }
            is Action.Arrest -> {
                if (action.target == tx.state.identities[thief]) {
                    tx.win(Team.LAW, WinReason.THIEF_CAUGHT)
                } else {
                    tx.log(GameEvent.ArrestFailed(action.target))
                    tx.endTurn()
                }
            }
            Action.Deputize -> {
                val (drawn, deck) = tx.state.deck.draw()
                tx.state = tx.state.copy(
                    deck = deck,
                    officers = tx.state.officers + drawn,
                    pending = PendingDecision.ChooseDeputyDiscard(player),
                )
                tx.log(GameEvent.Deputized(drawn))
            }
            is Action.DismissOfficer -> {
                tx.state = tx.state.copy(
                    officers = tx.state.officers - action.officer,
                    discards = tx.state.discards + action.officer,
                    pending = null,
                )
                tx.log(GameEvent.OfficerDismissed(action.officer))
                // The Thief's free grab comes first on her turn.
                tx.endTurn { next -> if (tx.state.treasure.isNotEmpty()) PendingDecision.ClaimTreasure(next) else null }
            }
            is Action.ClaimTreasure -> {
                takeTreasure(tx, action.target) { s, total -> GameEvent.TreasureClaimed(s, total) }
                if (!tx.state.isOver) tx.state = tx.state.copy(pending = null) // her normal turn continues
            }
            else -> return ActionResult.Rejected("Not part of this mode: $action")
        }
        return ActionResult.Ok(tx.state)
    }

    private fun takeTreasure(tx: Transition, target: SuspectId, event: (SuspectId, Int) -> GameEvent) {
        val total = tx.state.stolen + 1
        tx.state = tx.state.copy(treasure = tx.state.treasure - target, stolen = total)
        tx.log(event(target, total))
        if (tx.state.treasure.isEmpty()) tx.win(Team.CRIMINALS, WinReason.ALL_TREASURE_STOLEN)
    }
}
