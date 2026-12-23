package com.noirgame.engine.bot

import com.noirgame.engine.board.Board
import com.noirgame.engine.game.Action
import com.noirgame.engine.game.PlayerView
import com.noirgame.engine.model.Role
import com.noirgame.engine.model.SuspectId
import kotlin.random.Random

/**
 * Medium: tracks who the opponent could be ([OpponentTracker]) and plays simple heuristics.
 *
 * Killer: kills the Inspector when the odds are good, otherwise racks up kills.
 * Disguises when it has given away too many clues, and shifts to bring targets next to itself.
 * Inspector: exonerates to narrow the suspects, arrests when the odds are good,
 * and shifts to bring likely Killers next to itself.
 */
class DeductionBot(private val role: Role, private val random: Random = Random.Default) : Bot {

    private val tracker = OpponentTracker(role)

    /** Read-only, for debugging and tests. */
    val candidates: Set<SuspectId> get() = tracker.candidates

    override fun chooseAction(view: PlayerView): Action {
        val legal = view.legalActions
        require(legal.isNotEmpty()) { "Bot asked to move with no legal actions" }
        tracker.update(view)
        val c = tracker.candidates

        legal.filterIsInstance<Action.ExonerateDiscard>().let { if (it.isNotEmpty()) return bestDiscard(it, view.board, c) }
        legal.filterIsInstance<Action.ChooseIdentity>().let {
            if (it.isNotEmpty()) {
                return if (role == Role.THIEF) it.minBy { o -> thiefDanger(view, view.board, o.suspect, c) + random.nextDouble() * 0.1 }
                else safestIdentity(it, view.board, c)
            }
        }
        legal.filterIsInstance<Action.DismissOfficer>().let { if (it.isNotEmpty()) return dismissOfficer(it, view, c) }
        legal.filterIsInstance<Action.ClaimTreasure>().let { if (it.isNotEmpty()) return claimTreasure(it, view) }

        return when (role) {
            Role.KILLER -> killerMove(view, legal, c)
            Role.INSPECTOR, Role.SLEUTH -> inspectorMove(view, legal, c)
            Role.HITMAN -> hitmanMove(view, legal, c)
            Role.THIEF -> thiefMove(view, legal, c)
            Role.CHIEF -> chiefMove(view, legal, c)
        }
    }

    // ------------------------------------------------------------------ hitman

    private fun hitmanMove(view: PlayerView, legal: List<Action>, c: Set<SuspectId>): Action {
        val me = view.myIdentity ?: return legal.random(random)
        val target = view.currentTarget
        if (target != null && Action.Kill(target) in legal) return Action.Kill(target)

        // The Sleuth is cornered: taking him out is worth a turn.
        val onSleuth = legal.filterIsInstance<Action.Kill>().filter { it.target in c }
        if (onSleuth.isNotEmpty() && c.size <= 2) return onSleuth.random(random)

        if (Action.Disguise in legal && tracker.exposure >= 5) return Action.Disguise

        if (target == null) return legal.random(random)
        // Walk the target over: minimise the distance between us.
        return bestBoardMove(view.board, legal) { b ->
            val p = b.positionOf(me)
            val q = b.positionOf(target)
            if (p == null || q == null) -99.0
            else -maxOf(kotlin.math.abs(p.row - q.row), kotlin.math.abs(p.col - q.col)).toDouble()
        }
    }

    // ------------------------------------------------------------------- thief

    /** How exposed an identity is: next to uniformed officers, or to where plain clothes might be. */
    private fun thiefDanger(view: PlayerView, b: Board, id: SuspectId, c: Set<SuspectId>): Double {
        val nearOfficers = view.officers.count { b.areAdjacent(it, id) }
        val nearPlain = c.count { b.areAdjacent(it, id) }.toDouble() / maxOf(1, c.size)
        return 3.0 * nearOfficers + 4.0 * nearPlain
    }

    private fun thiefMove(view: PlayerView, legal: List<Action>, c: Set<SuspectId>): Action {
        val me = view.myIdentity ?: return legal.random(random)
        val b = view.board
        val steals = legal.filterIsInstance<Action.Steal>()
        val changes = legal.filterIsInstance<Action.QuickChange>()
        val here = thiefDanger(view, b, me, c)

        // Too many clues given away, or too close to the law: slip into another identity.
        if (tracker.exposure >= THIEF_EXPOSURE || here >= 3.0) {
            val best = changes.filter { it.suspect != me }.minByOrNull { thiefDanger(view, b, it.suspect, c) }
            if (best != null && (tracker.exposure >= THIEF_EXPOSURE || thiefDanger(view, b, best.suspect, c) < here)) return best
        }
        if (steals.isNotEmpty()) return steals.random(random)

        return bestBoardMove(b, legal) { nb ->
            val loot = nb.neighboursOf(me).count { it.id in view.treasure } + (if (me in view.treasure) 1 else 0)
            loot - thiefDanger(view, nb, me, c)
        }
    }

    /** Free grab after a Deputize: take treasure that would be risky to steal later (next to officers). */
    private fun claimTreasure(options: List<Action.ClaimTreasure>, view: PlayerView): Action =
        options.maxBy { o -> view.officers.count { view.board.areAdjacent(it, o.target) } + random.nextDouble() * 0.5 }

    // ------------------------------------------------------------------- chief

    private fun chiefMove(view: PlayerView, legal: List<Action>, c: Set<SuspectId>): Action {
        val me = view.myIdentity ?: return legal.random(random)
        // A wrong accusation costs nothing but the turn, so accuse whenever a suspect is in reach.
        val accuse = legal.filterIsInstance<Action.Arrest>().filter { it.target in c }
        if (accuse.isNotEmpty()) return accuse.random(random)

        val watchers = listOf(me) + view.officers
        val best = bestBoardMoveScored(view.board, legal) { b ->
            c.count { cand -> watchers.any { b.areAdjacent(it, cand) } }.toDouble()
        }
        if ((best == null || best.second < 1.0) && Action.Deputize in legal && c.size <= 6) return Action.Deputize
        return best?.first ?: legal.random(random)
    }

    /** Dismiss the officer who watches the fewest possible Thieves. */
    private fun dismissOfficer(options: List<Action.DismissOfficer>, view: PlayerView, c: Set<SuspectId>): Action =
        options.minBy { o -> c.count { view.board.areAdjacent(it, o.officer) } + random.nextDouble() * 0.1 }

    // ------------------------------------------------------------------ killer

    private fun killerMove(view: PlayerView, legal: List<Action>, c: Set<SuspectId>): Action {
        val kills = legal.filterIsInstance<Action.Kill>()
        val onInspector = kills.filter { it.target in c }

        // Good odds of killing the Inspector outright.
        if (onInspector.isNotEmpty() && (c.size <= 3 || onInspector.size * 2 >= c.size)) {
            return onInspector.random(random)
        }
        // Too many clues given away: start over with a new face.
        if (Action.Disguise in legal && tracker.exposure >= 4) return Action.Disguise

        if (onInspector.isNotEmpty() && random.nextDouble() < 0.5) return onInspector.random(random)
        if (kills.isNotEmpty()) {
            // Killing a cleared suspect forces the Inspector to reveal their position.
            val cleared = kills.filter { view.board.card(it.target)?.exonerated == true }
            return cleared.ifEmpty { kills }.random(random)
        }

        val me = view.myIdentity ?: return legal.random(random)
        return bestBoardMove(view.board, legal) { b ->
            val around = b.neighboursOf(me).filter { it.isAlive }
            around.size + 3.0 * around.count { it.id in c }
        }
    }

    // --------------------------------------------------------------- inspector

    private fun inspectorMove(view: PlayerView, legal: List<Action>, c: Set<SuspectId>): Action {
        val me = view.myIdentity ?: return legal.random(random)
        val arrests = legal.filterIsInstance<Action.Arrest>().filter { it.target in c && it.target != me }

        // Good odds: make the arrest.
        if (arrests.isNotEmpty() && (c.size <= 2 || arrests.size * 2 >= c.size)) return arrests.random(random)

        // Still too many suspects: gather evidence.
        if (Action.Exonerate in legal && c.size > 3) return Action.Exonerate

        if (arrests.isNotEmpty() && c.size <= 4) return arrests.random(random)

        val best = bestBoardMoveScored(view.board, legal) { b -> b.neighboursOf(me).count { it.id in c }.toDouble() }
        if (best == null || best.second <= 0.0) {
            if (Action.Exonerate in legal) return Action.Exonerate
            if (arrests.isNotEmpty()) return arrests.random(random)
        }
        return best?.first ?: legal.random(random)
    }

    /** Pick the identity with the fewest possible Killers next to it. */
    private fun safestIdentity(options: List<Action.ChooseIdentity>, board: Board, c: Set<SuspectId>): Action =
        options.minBy { o -> board.neighboursOf(o.suspect).count { it.id in c } + random.nextDouble() * 0.1 }

    /** Discard the card whose canvass answer splits the candidates most evenly. */
    private fun bestDiscard(options: List<Action.ExonerateDiscard>, board: Board, c: Set<SuspectId>): Action =
        options.maxBy { o ->
            val adjacent = c.count { board.areAdjacent(it, o.suspect) }
            minOf(adjacent, c.size - adjacent) + random.nextDouble() * 0.1
        }

    // ------------------------------------------------------------- board moves

    private fun bestBoardMove(board: Board, legal: List<Action>, score: (Board) -> Double): Action =
        bestBoardMoveScored(board, legal, score)?.first ?: legal.random(random)

    private fun bestBoardMoveScored(board: Board, legal: List<Action>, score: (Board) -> Double): Pair<Action, Double>? =
        legal.mapNotNull { a ->
            val after = when (a) {
                is Action.Shift -> board.shift(a.index, a.direction)
                is Action.Collapse -> board.collapse(a.line)
                else -> null
            }
            after?.let { a to score(it) + random.nextDouble() * 0.01 }
        }.maxByOrNull { it.second }

    private companion object {
        /** Steals before the Thief bot slips into another identity. */
        const val THIEF_EXPOSURE = 2
    }
}
