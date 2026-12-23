package com.noirgame.engine.game

import com.noirgame.engine.board.Direction
import com.noirgame.engine.board.LineRef
import com.noirgame.engine.model.PlayerId
import com.noirgame.engine.model.SuspectId

/** Things that happened. The UI turns these into animations and log lines. */
sealed interface GameEvent {
    data object GameStarted : GameEvent
    data class Shifted(val index: Int, val direction: Direction) : GameEvent
    data class Collapsed(val line: LineRef) : GameEvent
    data class Killed(val suspect: SuspectId, val totalKills: Int) : GameEvent

    /** Public: the Killer's former identity is revealed and marked innocent. */
    data class DisguiseSucceeded(val formerIdentity: SuspectId) : GameEvent

    /** Private to the Killer. */
    data class NewIdentity(val suspect: SuspectId) : GameEvent

    /** Public: the drawn suspect was already dead, so the disguise failed. */
    data class DisguiseFailed(val drawn: SuspectId) : GameEvent

    /** Public announcement; [suspect] is only filled in for the chooser's copy. */
    data class IdentityChosen(val suspect: SuspectId?) : GameEvent

    data class ArrestFailed(val target: SuspectId) : GameEvent

    /** Private to the drawer. */
    data class EvidenceDrawn(val suspect: SuspectId) : GameEvent

    data class EvidenceDiscarded(val suspect: SuspectId, val wasAlive: Boolean) : GameEvent

    /** A forced, truthful answer: is [player]'s identity adjacent to [suspect]? */
    data class CanvassResult(val suspect: SuspectId, val player: PlayerId, val adjacent: Boolean) : GameEvent

    data class GameOver(val outcome: Outcome) : GameEvent

    // ---- Hitman vs. Sleuth
    /** The next hit-list card is turned up. [remaining] counts the whole list, target included. */
    data class TargetRevealed(val suspect: SuspectId, val remaining: Int) : GameEvent
    /** A face-down hit-list card was removed (wrong investigation). */
    data class HitListShortened(val remaining: Int) : GameEvent
    /** A face-down card was added to the hit list (successful evade). */
    data class HitListExtended(val remaining: Int) : GameEvent
    /** A card in [player]'s hand was killed, so it is discarded face up. */
    data class EvidenceLost(val player: PlayerId, val suspect: SuspectId) : GameEvent
    /** [player]'s identity was killed; they must pick a new one from hand. */
    data class IdentityKilled(val player: PlayerId, val suspect: SuspectId) : GameEvent

    // ---- Thief vs. Chief
    data class Stole(val suspect: SuspectId, val total: Int) : GameEvent
    /** Public: the Thief changed (or pretended to change) disguise. */
    data object QuickChanged : GameEvent
    data class Deputized(val officer: SuspectId) : GameEvent
    data class OfficerDismissed(val officer: SuspectId) : GameEvent
    data class TreasureClaimed(val suspect: SuspectId, val total: Int) : GameEvent
}

/** An event plus who may see it. [visibleTo] == null means everyone. */
data class LoggedEvent(
    val turn: Int,
    val actor: PlayerId?,
    val event: GameEvent,
    val visibleTo: Set<PlayerId>? = null,
) {
    fun isVisibleTo(player: PlayerId): Boolean = visibleTo == null || player in visibleTo
}
