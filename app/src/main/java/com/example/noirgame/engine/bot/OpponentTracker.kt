package com.noirgame.engine.bot

import com.noirgame.engine.board.Board
import com.noirgame.engine.game.GameEvent
import com.noirgame.engine.game.PlayerView
import com.noirgame.engine.model.Role
import com.noirgame.engine.model.SuspectId
import com.noirgame.engine.model.Team

/**
 * Works out who the opponent could be, using only what [PlayerView] shows.
 *
 * Clues (kills, canvasses, steals, failed arrests) are about adjacency *at the moment they happened*,
 * and the board moves afterwards. So the tracker keeps the board from its previous call and replays every
 * new log entry on it in order, checking each clue against the board as it was at that point.
 */
class OpponentTracker(private val myRole: Role) {

    private val iAmLaw = myRole.team == Team.LAW

    private var board: Board? = null
    private var processed = 0
    /** Uniformed officers as of the replay point (Thief vs. Chief). */
    private val officers = mutableSetOf<SuspectId>()

    /** Suspects who could still be the opponent's active identity. */
    var candidates: Set<SuspectId> = emptySet()
        private set

    /**
     * Criminal side only: how many clues about my position I've given away since my last
     * change of identity (kills, steals, "yes" canvasses).
     */
    var exposure = 0
        private set

    fun update(view: PlayerView) {
        val opponent = view.players.first { it.id != view.me.id }.id
        var b = board ?: view.board.also { candidates = baseCandidates(view, it) }

        for (entry in view.log.drop(processed)) {
            when (val e = entry.event) {
                is GameEvent.Shifted -> b = b.shift(e.index, e.direction)
                is GameEvent.Collapsed -> b = b.collapse(e.line)
                is GameEvent.Killed -> {
                    if (iAmLaw) {
                        // The killer was next to the victim when it happened.
                        candidates = candidates.filter { b.areAdjacent(it, e.suspect) }.toSet()
                    } else {
                        exposure++
                    }
                    b = b.kill(e.suspect)
                    candidates = candidates - e.suspect
                }
                is GameEvent.Stole -> {
                    if (iAmLaw) {
                        // The Thief steals from her own identity or a neighbour.
                        candidates = candidates.filter { it == e.suspect || b.areAdjacent(it, e.suspect) }.toSet()
                    } else {
                        exposure++
                    }
                }
                GameEvent.QuickChanged -> {
                    if (iAmLaw) candidates = baseCandidates(view, b) else exposure = 0
                }
                is GameEvent.DisguiseSucceeded -> {
                    b = b.exonerate(e.formerIdentity)
                    if (iAmLaw) candidates = baseCandidates(view, b) else exposure = 0
                }
                is GameEvent.IdentityKilled -> {
                    // The opponent takes a new identity from their hand: start over.
                    if (e.player == opponent) candidates = baseCandidates(view, b)
                }
                is GameEvent.EvidenceLost -> candidates = candidates - e.suspect
                is GameEvent.EvidenceDiscarded -> {
                    if (e.wasAlive) b = b.exonerate(e.suspect)
                    candidates = candidates - e.suspect
                }
                is GameEvent.Deputized -> {
                    officers += e.officer
                    candidates = candidates - e.officer
                }
                is GameEvent.OfficerDismissed -> officers -= e.officer
                is GameEvent.ArrestFailed -> {
                    candidates = if (iAmLaw) {
                        candidates - e.target
                    } else if (officers.isEmpty()) {
                        // The accuser is on or next to the suspect they named.
                        candidates.filter { it == e.target || b.areAdjacent(it, e.target) }.toSet()
                    } else if (officers.none { b.areAdjacent(it, e.target) }) {
                        // No uniformed officer could have made it, so plain clothes did (Thief vs. Chief).
                        candidates.filter { b.areAdjacent(it, e.target) }.toSet()
                    } else {
                        candidates
                    }
                }
                is GameEvent.CanvassResult -> {
                    if (e.player == opponent) {
                        candidates = candidates.filter { b.areAdjacent(it, e.suspect) == e.adjacent }.toSet()
                    } else if (e.adjacent) {
                        exposure++
                    }
                }
                else -> Unit
            }
        }

        processed = view.log.size
        board = view.board

        val base = baseCandidates(view, view.board)
        candidates = candidates intersect base
        if (candidates.isEmpty()) candidates = base // safety net: never get stuck believing nobody
    }

    /** Everyone alive who isn't already known to be innocent. */
    private fun baseCandidates(view: PlayerView, b: Board): Set<SuspectId> {
        val known = buildSet {
            addAll(view.myHand)
            addAll(view.discards)
            addAll(view.officers)
            view.myIdentity?.let(::add)
        }
        return b.allCards()
            .filter { it.isAlive && !it.exonerated && it.id !in known }
            .map { it.id }
            .toSet()
    }
}
