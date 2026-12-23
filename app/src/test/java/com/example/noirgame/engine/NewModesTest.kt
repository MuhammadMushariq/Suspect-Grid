package com.noirgame.engine

import com.noirgame.engine.board.Board
import com.noirgame.engine.bot.Bot
import com.noirgame.engine.bot.DeductionBot
import com.noirgame.engine.bot.RandomBot
import com.noirgame.engine.game.Action
import com.noirgame.engine.game.ActionCodec
import com.noirgame.engine.game.ActionResult
import com.noirgame.engine.game.Game
import com.noirgame.engine.game.GameEvent
import com.noirgame.engine.game.GameMode
import com.noirgame.engine.game.GameState
import com.noirgame.engine.game.PendingDecision
import com.noirgame.engine.game.WinReason
import com.noirgame.engine.game.replay
import com.noirgame.engine.game.viewFor
import com.noirgame.engine.model.EvidenceDeck
import com.noirgame.engine.model.PlayerId
import com.noirgame.engine.model.Role
import com.noirgame.engine.model.Roster
import com.noirgame.engine.model.Seat
import com.noirgame.engine.model.Team
import com.noirgame.engine.modes.HitmanVsSleuth
import com.noirgame.engine.modes.ThiefVsChief
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import kotlin.random.Random

class NewModesTest {

    private val hvs = HitmanVsSleuth()
    private val tvc = ThiefVsChief()
    private val hvsSeats = listOf(Seat("H", Role.HITMAN), Seat("S", Role.SLEUTH))
    private val tvcSeats = listOf(Seat("T", Role.THIEF), Seat("C", Role.CHIEF))
    private val P0 = PlayerId(0)
    private val P1 = PlayerId(1)

    private fun GameMode.act(s: GameState, a: Action): GameState =
        when (val r = apply(s, s.currentPlayer, a)) {
            is ActionResult.Ok -> r.state
            is ActionResult.Rejected -> { fail("Rejected ${r.reason}"); error("") }
        }

    /** Fixed board (id == row*5+col), Sleuth already holding [sleuthId]. Hitman to move. */
    private fun hitmanFixture(hitman: Int = 12, sleuthId: Int = 0, hand: List<Int> = listOf(20, 21), hitList: List<Int> = listOf(7, 3, 4, 24)): GameState {
        val base = hvs.setup(hvsSeats, Random(1))
        return base.copy(
            board = Board.create(Roster.default, 5, 5),
            identities = mapOf(P0 to hitman, P1 to sleuthId),
            hands = mapOf(P1 to hand),
            hitList = hitList,
            deck = EvidenceDeck(listOf(10, 11, 14, 15)),
            currentPlayer = P0, pending = null, log = emptyList(),
        )
    }

    // ------------------------------------------------------------ hitman vs sleuth

    @Test fun `hitman setup reveals the first target and the sleuth picks first`() {
        val s = hvs.setup(hvsSeats, Random(3))
        assertEquals(4, s.hitList.size)
        assertEquals(3, s.handOf(P1).size)
        assertEquals(P1, s.currentPlayer)
        assertTrue(s.pending is PendingDecision.ChooseIdentity)
        assertTrue(s.log.any { it.event == GameEvent.TargetRevealed(s.hitList.first(), 4) && it.visibleTo == null })
        val after = hvs.act(s, Action.ChooseIdentity(s.handOf(P1).first()))
        assertEquals(P0, after.currentPlayer) // free choice: Hitman now takes turn 1
        assertEquals(1, after.turn)
    }

    @Test fun `killing the target turns up the next living one`() {
        var s = hitmanFixture()
        s = s.copy(board = s.board.kill(3)) // second target already dead
        s = hvs.act(s, Action.Kill(7))
        assertEquals(listOf(4, 24), s.hitList)
        assertTrue(s.log.any { it.event == GameEvent.TargetRevealed(4, 2) })
    }

    @Test fun `finishing the hit list wins for the hitman`() {
        val s = hvs.act(hitmanFixture(hitList = listOf(7)), Action.Kill(7))
        assertEquals(WinReason.HIT_LIST_COMPLETED, s.outcome?.reason)
    }

    @Test fun `killing the sleuth makes him pick a new identity on his turn`() {
        val s = hvs.act(hitmanFixture(sleuthId = 6), Action.Kill(6))
        assertNull(s.outcome)
        assertEquals(P1, s.currentPlayer)
        assertEquals(PendingDecision.ChooseIdentity(P1, then = P1), s.pending)
        val s2 = hvs.act(s, Action.ChooseIdentity(20))
        assertEquals(P1, s2.currentPlayer) // still his turn
        assertEquals(20, s2.identities[P1])
        assertTrue(hvs.legalActions(s2, P1).any { it is Action.Exonerate })
    }

    @Test fun `killing the sleuth with an empty hand wins for the hitman`() {
        val s = hvs.act(hitmanFixture(sleuthId = 6, hand = emptyList()), Action.Kill(6))
        assertEquals(WinReason.SLEUTH_ELIMINATED, s.outcome?.reason)
    }

    @Test fun `killing a card in the sleuth's hand discards it`() {
        val s = hvs.act(hitmanFixture(hand = listOf(11, 20)), Action.Kill(11))
        assertEquals(listOf(20), s.handOf(P1))
        assertTrue(s.log.any { it.event == GameEvent.EvidenceLost(P1, 11) })
    }

    @Test fun `a wrong investigation returns a face-down hit to the deck`() {
        val s0 = hitmanFixture(hitman = 12, sleuthId = 6).copy(currentPlayer = P1)
        val s = hvs.act(s0, Action.Arrest(7))
        assertEquals(listOf(7, 3, 4), s.hitList)
        assertEquals(24, s.deck.cards.last())
    }

    @Test fun `investigating the hitman wins for the sleuth`() {
        val s0 = hitmanFixture(hitman = 12, sleuthId = 6).copy(currentPlayer = P1)
        assertEquals(WinReason.HITMAN_INVESTIGATED, hvs.act(s0, Action.Arrest(12)).outcome?.reason)
    }

    @Test fun `a successful evade adds a target to the end of the list`() {
        val s = hvs.act(hitmanFixture(), Action.Disguise)
        assertEquals(10, s.identities[P0])
        assertEquals(listOf(7, 3, 4, 24, 11), s.hitList)
        assertTrue(s.board.card(12)!!.exonerated)
    }

    @Test fun `evade needs two cards in the deck`() {
        val s = hitmanFixture().copy(deck = EvidenceDeck(listOf(10)))
        assertFalse(Action.Disguise in hvs.legalActions(s, P0))
    }

    @Test fun `killing a cleared suspect does not canvass in this mode`() {
        var s = hitmanFixture(sleuthId = 0)
        s = s.copy(board = s.board.exonerate(13))
        s = hvs.act(s, Action.Kill(13))
        assertTrue(s.log.none { it.event is GameEvent.CanvassResult })
    }

    // ------------------------------------------------------------ thief vs chief

    @Test fun `thief setup puts treasure everywhere and two officers in public`() {
        val s = tvc.setup(tvcSeats, Random(5))
        assertEquals(25, s.treasure.size)
        assertEquals(2, s.officers.size)
        assertEquals(3, s.handOf(P0).size)
        assertEquals(P0, s.currentPlayer)
        val s2 = tvc.act(s, Action.ChooseIdentity(s.handOf(P0).first()))
        assertEquals(P0, s2.currentPlayer)
        assertEquals(2, s2.handOf(P0).size)
        assertTrue(tvc.legalActions(s2, P0).any { it is Action.Steal })
        assertTrue(tvc.legalActions(s2, P0).none { it is Action.Collapse })
    }

    private fun thiefFixture(): GameState {
        val base = tvc.setup(tvcSeats, Random(1))
        return base.copy(
            board = Board.create(Roster.default, 5, 5),
            identities = mapOf(P0 to 12, P1 to 0),
            hands = mapOf(P0 to listOf(20, 24)),
            officers = listOf(4, 22),
            deck = EvidenceDeck(listOf(9, 10)),
            currentPlayer = P0, pending = null, log = emptyList(),
        )
    }

    @Test fun `thief steals from neighbours or herself only`() {
        val s = thiefFixture()
        val targets = tvc.legalActions(s, P0).filterIsInstance<Action.Steal>().map { it.target }.toSet()
        assertEquals(setOf(6, 7, 8, 11, 12, 13, 16, 17, 18), targets)
        val after = tvc.act(s, Action.Steal(7))
        assertFalse(7 in after.treasure)
        assertEquals(1, after.stolen)
    }

    @Test fun `quick change swaps the active identity with one in hand`() {
        val s = tvc.act(thiefFixture(), Action.QuickChange(20))
        assertEquals(20, s.identities[P0])
        assertEquals(listOf(12, 24), s.handOf(P0))
        assertTrue(s.log.any { it.event == GameEvent.QuickChanged && it.visibleTo == null })
    }

    @Test fun `chief accuses around plain clothes and officers`() {
        val s = thiefFixture().copy(currentPlayer = P1)
        val targets = tvc.legalActions(s, P1).filterIsInstance<Action.Arrest>().map { it.target }.toSet()
        // around 0: 1,5,6 · around 4: 3,8,9 · around 22: 16,17,18,21,23
        assertEquals(setOf(1, 5, 6, 3, 8, 9, 16, 17, 18, 21, 23), targets)
        assertEquals(WinReason.THIEF_CAUGHT, tvc.act(s.copy(identities = mapOf(P0 to 6, P1 to 0)), Action.Arrest(6)).outcome?.reason)
    }

    @Test fun `accusing a disguise in her hand does not count`() {
        val s = thiefFixture().copy(currentPlayer = P1, hands = mapOf(P0 to listOf(6, 24)))
        assertNull(tvc.act(s, Action.Arrest(6)).outcome)
    }

    @Test fun `deputize swaps an officer and gives the thief a free treasure`() {
        var s = thiefFixture().copy(currentPlayer = P1)
        s = tvc.act(s, Action.Deputize)
        assertEquals(listOf(4, 22, 9), s.officers)
        assertEquals(P1, s.currentPlayer)
        s = tvc.act(s, Action.DismissOfficer(4))
        assertEquals(listOf(22, 9), s.officers)
        assertEquals(P0, s.currentPlayer)
        assertTrue(s.pending is PendingDecision.ClaimTreasure)
        val turn = s.turn
        s = tvc.act(s, Action.ClaimTreasure(24))
        assertEquals(P0, s.currentPlayer) // her normal turn follows
        assertEquals(turn, s.turn)
        assertNull(s.pending)
        assertEquals(1, s.stolen)
    }

    @Test fun `stealing the last treasure wins for the thief`() {
        val s = thiefFixture().copy(treasure = setOf(13), stolen = 24)
        assertEquals(WinReason.ALL_TREASURE_STOLEN, tvc.act(s, Action.Steal(13)).outcome?.reason)
    }

    // ------------------------------------------------------- simulations + bots

    private fun play(mode: GameMode, seats: List<Seat>, games: Int, botFor: (Role, Random) -> Bot, checkTracking: Boolean = false): Map<WinReason, Int> {
        val reasons = mutableMapOf<WinReason, Int>()
        repeat(games) { seed ->
            val rng = Random(seed * 17L + 3)
            val game = Game.start(mode, seats, seed.toLong())
            val bots = seats.associate { it.role to botFor(it.role, rng) }
            val encoded = mutableListOf<String>()
            var steps = 0
            while (!game.state.isOver) {
                if (++steps > 20_000) fail("${mode.id} game $seed did not finish")
                val actor = game.state.player(game.state.currentPlayer)
                val bot = bots.getValue(actor.role)
                val action = bot.chooseAction(game.viewFor(actor.id))
                if (checkTracking && bot is DeductionBot && game.state.pending == null) {
                    val opp = game.state.players.first { it.id != actor.id }
                    val truth = game.state.identities[opp.id]
                    if (truth != null) assertTrue(
                        "${mode.id} game $seed turn ${game.state.turn}: ${actor.role} ruled out $truth (${bot.candidates})",
                        truth in bot.candidates,
                    )
                }
                encoded += ActionCodec.encode(action)
                assertTrue(game.submit(actor.id, action) is ActionResult.Ok)
                // card accounting: no card in two places
                val s = game.state
                val tracked = s.deck.cards + s.discards + s.hands.values.flatten() + s.identities.values + s.hitList + s.officers
                assertEquals("${mode.id} game $seed accounting", tracked.size, tracked.toSet().size)
            }
            // saves replay exactly
            assertEquals(game.state, replay(mode, seats, seed.toLong(), encoded.map(ActionCodec::decode))!!.last())
            val r = game.state.outcome!!.reason
            reasons[r] = (reasons[r] ?: 0) + 1
        }
        return reasons
    }

    @Test fun `random hitman games finish and reach every ending`() {
        val r = play(hvs, hvsSeats, 1000, { _, rng -> RandomBot(rng) })
        println("Hitman vs Sleuth, random: $r")
        assertEquals(setOf(WinReason.HITMAN_INVESTIGATED, WinReason.HIT_LIST_COMPLETED, WinReason.SLEUTH_ELIMINATED), r.keys)
    }

    @Test fun `random thief games finish and reach every ending`() {
        val r = play(tvc, tvcSeats, 300, { _, rng -> RandomBot(rng) })
        println("Thief vs Chief, random: $r")
        assertEquals(setOf(WinReason.THIEF_CAUGHT, WinReason.ALL_TREASURE_STOLEN), r.keys)
    }

    @Test fun `bot tracking never rules out the truth in the new modes`() {
        play(hvs, hvsSeats, 200, { role, rng -> DeductionBot(role, rng) }, checkTracking = true)
        play(tvc, tvcSeats, 100, { role, rng -> DeductionBot(role, rng) }, checkTracking = true)
    }

    private fun criminalWinRate(mode: GameMode, seats: List<Seat>, n: Int, medium: Set<Role>): Double {
        val r = play(mode, seats, n, { role, rng -> if (role in medium) DeductionBot(role, rng) else RandomBot(rng) })
        val criminal = setOf(WinReason.HIT_LIST_COMPLETED, WinReason.SLEUTH_ELIMINATED, WinReason.ALL_TREASURE_STOLEN)
        return r.filterKeys { it in criminal }.values.sum().toDouble() / n
    }

    @Test fun `medium bots beat random bots in the new modes`() {
        val n = 300
        val rows = listOf(
            Triple(hvs, hvsSeats, Role.HITMAN to Role.SLEUTH),
            Triple(tvc, tvcSeats, Role.THIEF to Role.CHIEF),
        )
        for ((mode, seats, roles) in rows) {
            val base = criminalWinRate(mode, seats, n, emptySet())
            val crim = criminalWinRate(mode, seats, n, setOf(roles.first))
            val law = criminalWinRate(mode, seats, n, setOf(roles.second))
            val both = criminalWinRate(mode, seats, n, setOf(roles.first, roles.second))
            println("%s criminal win rate · random %.2f · MEDIUM %s %.2f · MEDIUM %s %.2f · medium vs medium %.2f"
                .format(mode.id, base, roles.first, crim, roles.second, law, both))
            assertTrue("${mode.id}: medium ${roles.first} should beat random", crim > base + 0.1)
            // The law side is judged against a medium criminal (a random Thief already loses almost always).
            assertTrue("${mode.id}: medium ${roles.second} should beat random", law <= base)
            assertTrue("${mode.id}: medium ${roles.second} should stop a medium ${roles.first}", both < crim - 0.1)
        }
    }

    @Test fun `team helper matches roles`() {
        assertEquals(Team.CRIMINALS, Role.THIEF.team)
        assertEquals(Team.LAW, Role.SLEUTH.team)
    }
}
