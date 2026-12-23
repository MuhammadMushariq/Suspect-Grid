package com.noirgame.engine.game

import com.noirgame.engine.board.Board
import com.noirgame.engine.model.Player
import com.noirgame.engine.model.PlayerId
import com.noirgame.engine.model.SuspectId

/**
 * What one player is allowed to know. The UI (and later the bot and the server)
 * should only ever work from this, never from the raw [GameState].
 */
data class PlayerView(
    val me: Player,
    val players: List<Player>,
    val board: Board,
    val myIdentity: SuspectId?,
    val myHand: List<SuspectId>,
    val deckSize: Int,
    val discards: List<SuspectId>,
    val killCount: Int,
    val currentPlayer: PlayerId,
    val isMyTurn: Boolean,
    val turn: Int,
    val myPendingDecision: PendingDecision?,
    val legalActions: List<Action>,
    val log: List<LoggedEvent>,
    val outcome: Outcome?,
    /** Everyone's identities, only filled in once the game is over. */
    val revealedIdentities: Map<PlayerId, SuspectId>?,
    // ---- mode-specific public info
    /** Hitman vs. Sleuth: the face-up target, if any. */
    val currentTarget: SuspectId? = null,
    /** Hitman vs. Sleuth: hit-list cards left, target included (the rest are face-down to everyone). */
    val hitListRemaining: Int = 0,
    /** Thief vs. Chief: suspects still holding treasure. */
    val treasure: Set<SuspectId> = emptySet(),
    val stolen: Int = 0,
    /** Thief vs. Chief: uniformed officers (public). */
    val officers: List<SuspectId> = emptyList(),
)

fun GameState.viewFor(player: PlayerId, mode: GameMode): PlayerView = PlayerView(
    me = player(player),
    players = players,
    board = board,
    myIdentity = identities[player],
    myHand = handOf(player),
    deckSize = deck.size,
    discards = discards,
    killCount = killCount,
    currentPlayer = currentPlayer,
    isMyTurn = !isOver && currentPlayer == player,
    turn = turn,
    myPendingDecision = pending?.takeIf { it.player == player },
    legalActions = mode.legalActions(this, player),
    log = log.filter { it.isVisibleTo(player) },
    outcome = outcome,
    revealedIdentities = if (isOver) identities else null,
    currentTarget = hitList.firstOrNull(),
    hitListRemaining = hitList.size,
    treasure = treasure,
    stolen = stolen,
    officers = officers,
)
