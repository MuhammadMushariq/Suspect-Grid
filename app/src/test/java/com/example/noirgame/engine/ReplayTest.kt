package com.noirgame.engine

import com.noirgame.engine.game.Action
import com.noirgame.engine.game.ActionCodec
import com.noirgame.engine.game.ActionResult
import com.noirgame.engine.game.replay
import com.noirgame.engine.model.Role
import com.noirgame.engine.model.Seat
import com.noirgame.engine.modes.KillerVsInspector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ReplayTest {

    private val mode = KillerVsInspector()
    private val seats = listOf(Seat("Ali", Role.KILLER), Seat("Sara", Role.INSPECTOR))

    @Test fun `every action survives encode and decode`() {
        repeat(200) { seed ->
            var state = mode.setup(seats, Random(seed.toLong()))
            val rng = Random(seed)
            while (!state.isOver) {
                mode.legalActions(state, state.currentPlayer).forEach { a ->
                    assertEquals(a, ActionCodec.decode(ActionCodec.encode(a)))
                }
                val a = mode.legalActions(state, state.currentPlayer).random(rng)
                state = (mode.apply(state, state.currentPlayer, a) as ActionResult.Ok).state
            }
        }
    }

    @Test fun `a saved game replays to the identical state`() {
        repeat(200) { seed ->
            val rng = Random(seed + 1000)
            var state = mode.setup(seats, Random(seed.toLong()))
            val saved = mutableListOf<String>()
            var steps = 0
            while (!state.isOver && steps++ < 60) { // stop mid-game too
                val a = mode.legalActions(state, state.currentPlayer).random(rng)
                saved += ActionCodec.encode(a)
                state = (mode.apply(state, state.currentPlayer, a) as ActionResult.Ok).state
            }
            val rebuilt = replay(mode, seats, seed.toLong(), saved.map(ActionCodec::decode))
            assertTrue(rebuilt != null)
            assertEquals(state, rebuilt!!.last())
            assertEquals(saved.size + 1, rebuilt.size)
        }
    }

    @Test fun `a broken save returns null instead of crashing`() {
        assertNull(replay(mode, seats, 1L, listOf(Action.Disguise))) // killer must kill on turn 1
    }
}
