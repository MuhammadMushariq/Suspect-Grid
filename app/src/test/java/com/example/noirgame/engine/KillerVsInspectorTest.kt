package com.noirgame.engine

import com.noirgame.engine.board.Board
import com.noirgame.engine.board.Direction
import com.noirgame.engine.game.Action
import com.noirgame.engine.game.ActionResult
import com.noirgame.engine.game.GameEvent
import com.noirgame.engine.game.GameState
import com.noirgame.engine.game.PendingDecision
import com.noirgame.engine.game.WinReason
import com.noirgame.engine.game.viewFor
import com.noirgame.engine.model.EvidenceDeck
import com.noirgame.engine.model.PlayerId
import com.noirgame.engine.model.Role
import com.noirgame.engine.model.Roster
import com.noirgame.engine.model.Seat
import com.noirgame.engine.model.Team
import com.noirgame.engine.modes.KillerVsInspector
import com.noirgame.engine.modes.KillerVsInspectorConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import kotlin.random.Random

class KillerVsInspectorTest {

    private val mode = KillerVsInspector()
    private val seats = listOf(Seat("Ana", Role.INSPECTOR), Seat("Bo", Role.KILLER))
    private val K = PlayerId(0)
    private val I = PlayerId(1)

    /**
     * Mid-game fixture on a fixed board where suspect id == row * 5 + col:
     *
     *   0  1  2  3  4
     *   5  6  7  8  9
     *  10 11 12 13 14
     *  15 16 17 18 19
     *  20 21 22 23 24
     */
    private fun fixture(
        killer: Int = 12,
        inspector: Int? = 0,
        hand: List<Int> = listOf(20, 21, 22),
        deck: List<Int> = listOf(3, 4, 24),
        current: PlayerId = K,
        turn: Int = 3,
        config: KillerVsInspectorConfig = KillerVsInspectorConfig(),
    ): Pair<KillerVsInspector, GameState> {
        val m = KillerVsInspector(config)
        val base = m.setup(seats, Random(1))
        val state = base.copy(
            board = Board.create(Roster.default, 5, 5),
            deck = EvidenceDeck(deck),
            identities = buildMap {
                put(K, killer)
                if (inspector != null) put(I, inspector)
            },
            hands = mapOf(I to hand),
            currentPlayer = current,
            turn = turn,
            log = emptyList(),
        )
        return m to state
    }

    private fun KillerVsInspector.act(state: GameState, p: PlayerId, a: Action): GameState =
        when (val r = apply(state, p, a)) {
            is ActionResult.Ok -> r.state
            is ActionResult.Rejected -> { fail("Rejected: ${r.reason}"); error("unreachable") }
        }

    // ---------------------------------------------------------------- setup

    @Test fun `setup deals identities and seats the killer first`() {
        val s = mode.setup(seats, Random(42))
        assertEquals(25, s.board.allCards().size)
        assertEquals(20, s.deck.size)
        assertEquals(Role.KILLER, s.player(s.currentPlayer).role)
        assertEquals(K, s.playerWith(Role.KILLER).id)
        assertTrue(s.identities.containsKey(K))
        assertFalse(s.identities.containsKey(I))
        assertEquals(4, s.handOf(I).size)
        val dealt = s.handOf(I) + s.identities.getValue(K) + s.deck.cards
        assertEquals(25, dealt.toSet().size)
    }

    @Test fun `same seed gives the same game`() {
        assertEquals(mode.setup(seats, Random(7)), mode.setup(seats, Random(7)))
    }

    // -------------------------------------------------------- opening turns

    @Test fun `killer's first turn may only kill an adjacent suspect`() {
        val (m, s) = fixture(inspector = null, hand = listOf(0, 1, 2, 3), turn = 1)
        val actions = m.legalActions(s, K)
        assertTrue(actions.all { it is Action.Kill })
        assertEquals(setOf(6, 7, 8, 11, 13, 16, 17, 18), actions.map { (it as Action.Kill).target }.toSet())
    }

    @Test fun `inspector's first turn picks an identity and keeps the rest as evidence`() {
        val (m, s0) = fixture(inspector = null, hand = listOf(0, 1, 2, 3), current = I, turn = 2)
        assertTrue(m.legalActions(s0, I).all { it is Action.ChooseIdentity })
        val s = m.act(s0, I, Action.ChooseIdentity(1))
        assertEquals(1, s.identities[I])
        assertEquals(listOf(0, 2, 3), s.handOf(I))
        assertEquals(K, s.currentPlayer)
    }

    @Test fun `inspector cannot pick an identity that was already killed`() {
        val (m, s0) = fixture(inspector = null, hand = listOf(0, 1, 2, 3), current = I, turn = 2)
        val s = s0.copy(board = s0.board.kill(1))
        assertFalse(Action.ChooseIdentity(1) in m.legalActions(s, I))
    }

    // ------------------------------------------------------------ turn order

    @Test fun `acting out of turn is rejected`() {
        val (m, s) = fixture()
        assertTrue(m.apply(s, I, Action.Exonerate) is ActionResult.Rejected)
        assertTrue(m.legalActions(s, I).isEmpty())
    }

    @Test fun `non-adjacent kill is rejected`() {
        val (m, s) = fixture()
        assertTrue(m.apply(s, K, Action.Kill(0)) is ActionResult.Rejected)
    }

    @Test fun `you cannot undo the previous player's shift`() {
        val (m, s0) = fixture()
        val s = m.act(s0, K, Action.Shift(1, Direction.RIGHT))
        val legal = m.legalActions(s, I)
        assertFalse(Action.Shift(1, Direction.LEFT) in legal)
        assertTrue(Action.Shift(1, Direction.RIGHT) in legal)
        assertTrue(Action.Shift(2, Direction.LEFT) in legal)
    }

    @Test fun `the undo restriction only lasts one turn`() {
        val (m, s0) = fixture()
        var s = m.act(s0, K, Action.Shift(1, Direction.RIGHT))
        s = m.act(s, I, Action.Shift(3, Direction.UP))
        assertTrue(Action.Shift(1, Direction.LEFT) in m.legalActions(s, K))
        assertFalse(Action.Shift(3, Direction.DOWN) in m.legalActions(s, K))
    }

    // ------------------------------------------------------------------ kill

    @Test fun `killing the inspector wins for the killer`() {
        val (m, s0) = fixture(inspector = 6)
        val s = m.act(s0, K, Action.Kill(6))
        assertEquals(Team.CRIMINALS, s.outcome?.winningTeam)
        assertEquals(WinReason.INSPECTOR_KILLED, s.outcome?.reason)
        assertTrue(m.legalActions(s, I).isEmpty())
    }

    @Test fun `reaching the kill quota wins for the killer`() {
        val (m, s0) = fixture(config = KillerVsInspectorConfig(killsToWin = 3))
        val s1 = s0.copy(killCount = 2)
        val s = m.act(s1, K, Action.Kill(7))
        assertEquals(WinReason.KILL_QUOTA_REACHED, s.outcome?.reason)
    }

    @Test fun `killing an exonerated suspect forces the inspector to answer truthfully`() {
        val (m, s0) = fixture(inspector = 1)
        val s1 = s0.copy(board = s0.board.exonerate(7)) // 7 is next to inspector at 1
        val s = m.act(s1, K, Action.Kill(7))
        val canvass = s.log.map { it.event }.filterIsInstance<GameEvent.CanvassResult>().single()
        assertEquals(GameEvent.CanvassResult(7, I, adjacent = true), canvass)
    }

    @Test fun `killing an unexonerated suspect reveals nothing`() {
        val (m, s0) = fixture(inspector = 1)
        val s = m.act(s0, K, Action.Kill(7))
        assertTrue(s.log.none { it.event is GameEvent.CanvassResult })
    }

    // -------------------------------------------------------------- disguise

    @Test fun `successful disguise reveals the old identity and hides the new one`() {
        val (m, s0) = fixture(deck = listOf(3, 4))
        val s = m.act(s0, K, Action.Disguise)
        assertEquals(3, s.identities[K])
        assertTrue(s.board.card(12)!!.exonerated)
        assertTrue(s.board.card(12)!!.isAlive)
        assertEquals(listOf(4), s.deck.cards)
        val inspectorLog = s.viewFor(I, m).log.map { it.event }
        assertTrue(GameEvent.DisguiseSucceeded(12) in inspectorLog)
        assertTrue(inspectorLog.none { it is GameEvent.NewIdentity })
        assertTrue(GameEvent.NewIdentity(3) in s.viewFor(K, m).log.map { it.event })
    }

    @Test fun `disguising as a dead suspect fails and keeps the old identity`() {
        val (m, s0) = fixture(deck = listOf(3, 4))
        val s = m.act(s0.copy(board = s0.board.kill(3)), K, Action.Disguise)
        assertEquals(12, s.identities[K])
        assertFalse(s.board.card(12)!!.exonerated)
        assertEquals(listOf(3), s.discards)
        assertTrue(s.log.any { it.event == GameEvent.DisguiseFailed(3) })
    }

    // ---------------------------------------------------------------- arrest

    @Test fun `arresting the killer wins for the inspector`() {
        val (m, s0) = fixture(killer = 12, inspector = 6, current = I, turn = 4)
        val s = m.act(s0, I, Action.Arrest(12))
        assertEquals(Team.LAW, s.outcome?.winningTeam)
        assertEquals(WinReason.KILLER_ARRESTED, s.outcome?.reason)
    }

    @Test fun `a wrong arrest is logged and play continues`() {
        val (m, s0) = fixture(killer = 12, inspector = 6, current = I, turn = 4)
        val s = m.act(s0, I, Action.Arrest(7))
        assertNull(s.outcome)
        assertEquals(K, s.currentPlayer)
        assertTrue(s.log.any { it.event == GameEvent.ArrestFailed(7) })
    }

    @Test fun `inspector may only arrest adjacent suspects or themselves`() {
        val (m, s) = fixture(killer = 12, inspector = 0, current = I, turn = 4)
        val targets = m.legalActions(s, I).filterIsInstance<Action.Arrest>().map { it.target }.toSet()
        assertEquals(setOf(0, 1, 5, 6), targets)
    }

    // ------------------------------------------------------------- exonerate

    @Test fun `exonerate draws, then requires a discard before the turn ends`() {
        val (m, s0) = fixture(killer = 12, current = I, turn = 4, deck = listOf(18, 3))
        val s1 = m.act(s0, I, Action.Exonerate)
        assertEquals(I, s1.currentPlayer)
        assertEquals(PendingDecision.ChooseExonerateDiscard(I), s1.pending)
        assertEquals(listOf(20, 21, 22, 18), s1.handOf(I))
        assertTrue(m.legalActions(s1, I).all { it is Action.ExonerateDiscard })

        val s2 = m.act(s1, I, Action.ExonerateDiscard(18))
        assertEquals(K, s2.currentPlayer)
        assertEquals(3, s2.handOf(I).size)
        assertTrue(s2.board.card(18)!!.exonerated)
        // 18 is diagonal to the killer at 12: the canvass must say so
        assertTrue(s2.log.any { it.event == GameEvent.CanvassResult(18, K, adjacent = true) })
    }

    @Test fun `exonerating a suspect far from the killer canvasses negative`() {
        val (m, s0) = fixture(killer = 12, current = I, turn = 4)
        val s = m.act(m.act(s0, I, Action.Exonerate), I, Action.ExonerateDiscard(20))
        assertTrue(s.log.any { it.event == GameEvent.CanvassResult(20, K, adjacent = false) })
    }

    @Test fun `an empty deck disables disguise and exonerate`() {
        val (m, s) = fixture(deck = emptyList())
        assertFalse(Action.Disguise in m.legalActions(s, K))
        val inspectorTurn = s.copy(currentPlayer = I)
        assertFalse(Action.Exonerate in m.legalActions(inspectorTurn, I))
    }

    // -------------------------------------------------------------- collapse

    @Test fun `a fully dead row can be collapsed by either player`() {
        val (m, s0) = fixture(killer = 12, inspector = 0)
        var board = s0.board
        (15..19).forEach { board = board.kill(it) }
        val s = m.act(s0.copy(board = board), K, Action.Collapse(board.collapsibleLines().single()))
        assertEquals(4, s.board.rows)
    }

    // ---------------------------------------------------------- hidden info

    @Test fun `each player only sees their own identity until the game ends`() {
        val (m, s) = fixture()
        val iv = s.viewFor(I, m)
        val kv = s.viewFor(K, m)
        assertEquals(0, iv.myIdentity)
        assertEquals(12, kv.myIdentity)
        assertTrue(kv.myHand.isEmpty())
        assertNull(iv.revealedIdentities)

        val over = m.act(s.copy(identities = s.identities + (I to 6)), K, Action.Kill(6))
        assertEquals(mapOf(K to 12, I to 6), over.viewFor(I, m).revealedIdentities)
    }
}
