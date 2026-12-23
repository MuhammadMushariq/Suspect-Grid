package com.noirgame.ui

import com.noirgame.engine.board.Axis
import com.noirgame.engine.board.LineRef
import com.noirgame.engine.game.GameEvent
import com.noirgame.engine.game.GameState
import com.noirgame.engine.game.LoggedEvent
import com.noirgame.engine.game.WinReason
import com.noirgame.engine.model.Role
import com.noirgame.engine.model.Roster
import com.noirgame.engine.model.SuspectId

fun suspectName(id: SuspectId): String = Roster.default[id].name

val Role.label: String
    get() = when (this) {
        Role.KILLER -> "Killer"
        Role.INSPECTOR -> "Inspector"
        Role.HITMAN -> "Hitman"
        Role.SLEUTH -> "Sleuth"
        Role.THIEF -> "Thief"
        Role.CHIEF -> "Chief"
    }

/** What this role calls its "is it you?" action. */
val Role.arrestVerb: String
    get() = when (this) {
        Role.SLEUTH -> "Investigate"
        Role.CHIEF -> "Accuse"
        else -> "Arrest"
    }

/** What this role calls its disguise action. */
val Role.disguiseVerb: String
    get() = if (this == Role.HITMAN) "Evade" else "Disguise"

fun LineRef.label(): String = if (axis == Axis.ROW) "row ${index + 1}" else "column ${index + 1}"

fun WinReason.label(): String = when (this) {
    WinReason.KILLER_ARRESTED -> "The Inspector arrested the Killer!"
    WinReason.INSPECTOR_KILLED -> "The Killer murdered the Inspector!"
    WinReason.KILL_QUOTA_REACHED -> "The Killer reached the kill quota!"
    WinReason.HITMAN_INVESTIGATED -> "The Sleuth unmasked the Hitman!"
    WinReason.HIT_LIST_COMPLETED -> "The Hitman finished the hit list!"
    WinReason.SLEUTH_ELIMINATED -> "The Hitman eliminated the Sleuth!"
    WinReason.THIEF_CAUGHT -> "The Chief caught the Thief red-handed!"
    WinReason.ALL_TREASURE_STOLEN -> "The Thief stole every last treasure!"
}

/** One log line in plain English. Secret entries get a lock. */
fun describe(entry: LoggedEvent, state: GameState): String {
    val actorRole = entry.actor?.let { state.player(it).role }
    val who = actorRole?.label ?: ""
    val text = when (val e = entry.event) {
        GameEvent.GameStarted -> "Case opened."
        is GameEvent.Shifted -> {
            val line = LineRef(e.direction.axis, e.index).label()
            "$who shifted $line ${e.direction.name.lowercase()}"
        }
        is GameEvent.Collapsed -> "$who collapsed ${e.line.label()}"
        is GameEvent.Killed -> "${suspectName(e.suspect)} was killed (${e.totalKills})"
        is GameEvent.DisguiseSucceeded ->
            if (actorRole == Role.HITMAN) "Hitman evaded! ${suspectName(e.formerIdentity)} was the old identity and is now cleared"
            else "Killer changed disguise! ${suspectName(e.formerIdentity)} was the old identity and is now cleared"
        is GameEvent.NewIdentity -> "Secret identity: ${suspectName(e.suspect)}"
        is GameEvent.DisguiseFailed -> "${actorRole?.disguiseVerb ?: "Disguise"} failed: ${suspectName(e.drawn)} is already dead"
        is GameEvent.IdentityChosen ->
            if (e.suspect == null) "$who chose a secret identity"
            else "Your identity: ${suspectName(e.suspect)}"
        is GameEvent.ArrestFailed -> when (actorRole) {
            Role.SLEUTH -> "Investigated ${suspectName(e.target)}: not the Hitman"
            Role.CHIEF -> "Accused ${suspectName(e.target)}: not the Thief"
            else -> "Arrested ${suspectName(e.target)}: not the Killer"
        }
        is GameEvent.EvidenceDrawn -> "$who drew ${suspectName(e.suspect)}"
        is GameEvent.EvidenceDiscarded ->
            if (e.wasAlive) "${suspectName(e.suspect)} exonerated"
            else "${suspectName(e.suspect)} exonerated (already dead)"
        is GameEvent.CanvassResult -> {
            val role = state.player(e.player).role.label
            val answer = if (e.adjacent) "IS" else "is NOT"
            "Canvass: the $role $answer next to ${suspectName(e.suspect)}"
        }
        is GameEvent.GameOver -> e.outcome.reason.label()
        is GameEvent.TargetRevealed -> "New target: ${suspectName(e.suspect)} (${e.remaining} on the hit list)"
        is GameEvent.HitListShortened -> "A name was struck from the hit list (${e.remaining} left)"
        is GameEvent.HitListExtended -> "Evading cost a name: the hit list grows to ${e.remaining}"
        is GameEvent.EvidenceLost -> "${suspectName(e.suspect)} was the Sleuth's evidence: card discarded"
        is GameEvent.IdentityKilled -> "${suspectName(e.suspect)} was the Sleuth! He goes undercover as someone new"
        is GameEvent.Stole -> "Treasure stolen from ${suspectName(e.suspect)} (${e.total}/25)"
        GameEvent.QuickChanged -> "The Thief changed disguise"
        is GameEvent.Deputized -> "${suspectName(e.officer)} is now a uniformed officer"
        is GameEvent.OfficerDismissed -> "${suspectName(e.officer)} was dismissed from the force"
        is GameEvent.TreasureClaimed -> "In the confusion, the Thief grabbed ${suspectName(e.suspect)}'s treasure (${e.total}/25)"
    }
    return if (entry.visibleTo != null) "🔒 $text" else text
}
