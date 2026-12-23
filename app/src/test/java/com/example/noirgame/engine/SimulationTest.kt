package com.noirgame.engine

import com.noirgame.engine.game.ActionResult
import com.noirgame.engine.game.Game
import com.noirgame.engine.game.GameState
import com.noirgame.engine.game.WinReason
import com.noirgame.engine.model.Role
import com.noirgame.engine.model.Seat
import com.noirgame.engine.modes.KillerVsInspector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import kotlin.random.Random

/** Plays many complete games with random legal moves and checks invariants on every state. */
class SimulationTest {

    private val mode = KillerVsInspector()
    private val seats = listOf(Seat("Killer", Role.KILLER), Seat("Inspector", Role.INSPECTOR))

    @Test fun `random games always finish and never break invariants`() {
        val reasons = mutableMapOf<WinReason, Int>()
        repeat(GAMES) { seed ->
            val rng = Random(seed)
            val game = Game.start(mode, seats, seed.toLong())
            var steps = 0
            while (!game.state.isOver) {
                if (++steps > MAX_STEPS) fail("Game $seed did not finish in $MAX_STEPS steps")
                val actor = game.state.currentPlayer
                val legal = mode.legalActions(game.state, actor)
                assertTrue("No legal actions in game $seed at turn ${game.state.turn}", legal.isNotEmpty())
                val result = game.submit(actor, legal.random(rng))
                assertTrue("Legal action rejected: $result", result is ActionResult.Ok)
                checkInvariants(game.state, seed)
            }
            val reason = game.state.outcome!!.reason
            reasons[reason] = (reasons[reason] ?: 0) + 1
        }
        println("Outcomes over $GAMES random games: $reasons")
        assertEquals(setOf(WinReason.KILLER_ARRESTED, WinReason.INSPECTOR_KILLED, WinReason.KILL_QUOTA_REACHED), reasons.keys) // every ending is reachable
    }

    private fun checkInvariants(s: GameState, seed: Int) {
        val killer = s.playerWith(Role.KILLER)
        val killerIdentity = s.identities.getValue(killer.id)
        assertTrue("Killer identity must be alive (game $seed)", s.board.isAlive(killerIdentity))

        val removed = 25 - s.board.allCards().size
        val deadOnBoard = s.board.allCards().count { !it.isAlive }
        assertEquals("Kill count mismatch (game $seed)", s.killCount, deadOnBoard + removed)

        val inspector = s.playerWith(Role.INSPECTOR)
        val expectedHand = if (s.pending != null) 4 else 3
        if (s.identities.containsKey(inspector.id) && !s.isOver) {
            assertEquals("Inspector hand size (game $seed)", expectedHand, s.handOf(inspector.id).size)
        }

        // Every suspect id is in exactly one place: deck, discards, a hand, or a current identity.
        val tracked = s.deck.cards + s.discards + s.hands.values.flatten() + s.identities.values
        assertEquals("Card accounting (game $seed)", tracked.size, tracked.toSet().size)
    }

    companion object {
        const val GAMES = 2_000
        const val MAX_STEPS = 5_000
    }
}
