package com.noirgame.engine

import com.noirgame.engine.bot.Bot
import com.noirgame.engine.bot.DeductionBot
import com.noirgame.engine.bot.RandomBot
import com.noirgame.engine.game.ActionResult
import com.noirgame.engine.game.Game
import com.noirgame.engine.game.viewFor
import com.noirgame.engine.model.Role
import com.noirgame.engine.model.Seat
import com.noirgame.engine.model.Team
import com.noirgame.engine.modes.KillerVsInspector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import kotlin.random.Random

class BotTest {

    private val mode = KillerVsInspector()
    private val seats = listOf(Seat("K", Role.KILLER), Seat("I", Role.INSPECTOR))

    /** Plays [games] games and returns the Killer's win rate. */
    private fun killerWinRate(
        games: Int,
        killerBot: (Random) -> Bot,
        inspectorBot: (Random) -> Bot,
        checkTracking: Boolean = false,
    ): Double {
        var killerWins = 0
        repeat(games) { seed ->
            val rng = Random(seed * 31L + 7)
            val game = Game.start(mode, seats, seed.toLong())
            val bots = mapOf(Role.KILLER to killerBot(rng), Role.INSPECTOR to inspectorBot(rng))
            var steps = 0
            while (!game.state.isOver) {
                if (++steps > 5_000) fail("Game $seed did not finish")
                val actor = game.state.player(game.state.currentPlayer)
                val bot = bots.getValue(actor.role)
                val action = bot.chooseAction(game.viewFor(actor.id))
                if (checkTracking && bot is DeductionBot) {
                    // The tracker must never rule out the opponent's real identity.
                    val opponent = game.state.players.first { it.id != actor.id }
                    val truth = game.state.identities[opponent.id]
                    if (truth != null) {
                        assertTrue(
                            "Game $seed turn ${game.state.turn}: ${actor.role} ruled out the truth ($truth not in ${bot.candidates})",
                            truth in bot.candidates,
                        )
                    }
                }
                assertTrue(game.submit(actor.id, action) is ActionResult.Ok)
            }
            if (game.state.outcome!!.winningTeam == Team.CRIMINALS) killerWins++
        }
        return killerWins.toDouble() / games
    }

    @Test fun `deduction tracking never rules out the real opponent`() {
        killerWinRate(300, { DeductionBot(Role.KILLER, it) }, { DeductionBot(Role.INSPECTOR, it) }, checkTracking = true)
    }

    @Test fun `a bot rebuilt from a saved game reaches the same deductions`() {
        repeat(100) { seed ->
            val rng = Random(seed)
            val game = Game.start(mode, seats, seed.toLong())
            val original = DeductionBot(Role.INSPECTOR, Random(1))
            val botId = game.state.playerWith(Role.INSPECTOR).id
            var steps = 0
            while (!game.state.isOver && steps++ < 40) {
                val actor = game.state.currentPlayer
                val action = if (actor == botId) original.chooseAction(game.viewFor(actor))
                else mode.legalActions(game.state, actor).random(rng)
                game.submit(actor, action)
            }
            if (game.state.isOver) return@repeat
            // Same warm-up the app does on resume: show the new bot every past state where it was to move.
            val rebuilt = DeductionBot(Role.INSPECTOR, Random(2))
            game.history.dropLast(1)
                .filter { !it.isOver && it.currentPlayer == botId }
                .forEach { rebuilt.chooseAction(it.viewFor(botId, mode)) }
            // Bring both up to the present with one more look.
            val now = game.state.viewFor(botId, mode)
            if (now.legalActions.isNotEmpty()) {
                original.chooseAction(now)
                rebuilt.chooseAction(now)
                assertEquals("Game $seed", original.candidates, rebuilt.candidates)
            }
        }
    }

    @Test fun `medium bots beat random bots from both seats`() {
        val n = 600
        val baseline = killerWinRate(n, { RandomBot(it) }, { RandomBot(it) })
        val mediumKiller = killerWinRate(n, { DeductionBot(Role.KILLER, it) }, { RandomBot(it) })
        val mediumInspector = killerWinRate(n, { RandomBot(it) }, { DeductionBot(Role.INSPECTOR, it) })
        val mediumVsMedium = killerWinRate(n, { DeductionBot(Role.KILLER, it) }, { DeductionBot(Role.INSPECTOR, it) })
        println("Killer win rate · random vs random: %.2f".format(baseline))
        println("Killer win rate · MEDIUM killer vs random inspector: %.2f".format(mediumKiller))
        println("Killer win rate · random killer vs MEDIUM inspector: %.2f".format(mediumInspector))
        println("Killer win rate · medium vs medium: %.2f".format(mediumVsMedium))
        assertTrue("Medium killer should beat the baseline", mediumKiller > baseline + 0.1)
        assertTrue("Medium inspector should beat the baseline", mediumInspector < baseline - 0.1)
    }
}
