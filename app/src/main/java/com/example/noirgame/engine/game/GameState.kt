package com.noirgame.engine.game

import com.noirgame.engine.board.Board
import com.noirgame.engine.model.EvidenceDeck
import com.noirgame.engine.model.Player
import com.noirgame.engine.model.PlayerId
import com.noirgame.engine.model.Role
import com.noirgame.engine.model.SuspectId
import com.noirgame.engine.model.Team

enum class WinReason {
    KILLER_ARRESTED, INSPECTOR_KILLED, KILL_QUOTA_REACHED,
    // Hitman vs. Sleuth
    HITMAN_INVESTIGATED, HIT_LIST_COMPLETED, SLEUTH_ELIMINATED,
    // Master Thief vs. Chief of Police
    THIEF_CAUGHT, ALL_TREASURE_STOLEN,
}

data class Outcome(val winningTeam: Team, val winners: List<PlayerId>, val reason: WinReason)

/** A decision that must be made before the current turn can end. */
sealed interface PendingDecision {
    val player: PlayerId

    /** After drawing for Exonerate, the Inspector must discard one hand card. */
    data class ChooseExonerateDiscard(override val player: PlayerId) : PendingDecision

    /**
     * Pick an identity from your hand. Does not use up a turn: the game continues with
     * [then] to move (a Sleuth or Thief at setup, or a Sleuth whose identity was just killed).
     */
    data class ChooseIdentity(override val player: PlayerId, val then: PlayerId) : PendingDecision

    /** After Deputize, the Chief discards one uniformed officer. */
    data class ChooseDeputyDiscard(override val player: PlayerId) : PendingDecision

    /** After a Deputize, the Thief immediately takes any one treasure, outside her normal turn. */
    data class ClaimTreasure(override val player: PlayerId) : PendingDecision
}

/**
 * Complete, authoritative game state, including hidden information.
 * Never show this directly to a player; use [viewFor] instead.
 */
data class GameState(
    val modeId: String,
    val board: Board,
    val deck: EvidenceDeck,
    val discards: List<SuspectId>,
    val players: List<Player>,
    /** Secret identities. A player is missing until they have one (e.g. Inspector before turn 2). */
    val identities: Map<PlayerId, SuspectId>,
    /** Secret evidence hands. */
    val hands: Map<PlayerId, List<SuspectId>>,
    val currentPlayer: PlayerId,
    /** 1-based turn counter. */
    val turn: Int,
    val killCount: Int,
    /** The shift made on the immediately previous turn, if that turn was a shift. */
    val lastShift: Action.Shift?,
    val pending: PendingDecision?,
    val outcome: Outcome?,
    val log: List<LoggedEvent>,
    // ---- mode-specific (unused fields stay empty)
    /** Hitman vs. Sleuth: the hit list. The first entry is the current, public target; the rest are face-down. */
    val hitList: List<SuspectId> = emptyList(),
    /** Thief vs. Chief: suspects that still carry a treasure token. */
    val treasure: Set<SuspectId> = emptySet(),
    /** Thief vs. Chief: treasures the Thief has taken. */
    val stolen: Int = 0,
    /** Thief vs. Chief: the Chief's uniformed officers (public). */
    val officers: List<SuspectId> = emptyList(),
) {
    val isOver: Boolean get() = outcome != null

    fun player(id: PlayerId): Player = players.first { it.id == id }

    fun playerWith(role: Role): Player = players.first { it.role == role }

    fun handOf(id: PlayerId): List<SuspectId> = hands[id].orEmpty()
}
