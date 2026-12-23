package com.noirgame.engine

import com.noirgame.engine.board.Axis
import com.noirgame.engine.board.Board
import com.noirgame.engine.board.Direction
import com.noirgame.engine.board.LineRef
import com.noirgame.engine.board.Position
import com.noirgame.engine.model.Roster
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fixed 5x5 board where suspect id == row * 5 + col. */
class BoardTest {

    private val board = Board.create(Roster.default, 5, 5)
    private fun ids(b: Board, row: Int) = b.cells[row].map { it.id }
    private fun colIds(b: Board, col: Int) = b.cells.map { it[col].id }

    @Test fun `shifting a row right wraps the last card to the front`() {
        assertEquals(listOf(9, 5, 6, 7, 8), ids(board.shift(1, Direction.RIGHT), 1))
    }

    @Test fun `shifting a row left wraps the first card to the end`() {
        assertEquals(listOf(6, 7, 8, 9, 5), ids(board.shift(1, Direction.LEFT), 1))
    }

    @Test fun `shifting a column up and down wraps`() {
        assertEquals(listOf(7, 12, 17, 22, 2), colIds(board.shift(2, Direction.UP), 2))
        assertEquals(listOf(22, 2, 7, 12, 17), colIds(board.shift(2, Direction.DOWN), 2))
    }

    @Test fun `shift only touches its own line`() {
        val shifted = board.shift(0, Direction.RIGHT)
        for (r in 1..4) assertEquals(ids(board, r), ids(shifted, r))
    }

    @Test fun `adjacency includes diagonals but not self`() {
        assertTrue(Position(2, 2).isAdjacentTo(Position(1, 1)))
        assertTrue(Position(2, 2).isAdjacentTo(Position(3, 2)))
        assertFalse(Position(2, 2).isAdjacentTo(Position(2, 2)))
        assertFalse(Position(2, 2).isAdjacentTo(Position(0, 2)))
        assertEquals(8, board.neighboursOf(12).size)
        assertEquals(3, board.neighboursOf(0).size)
        assertTrue(board.areAdjacent(12, 18))
        assertFalse(board.areAdjacent(0, 24))
    }

    @Test fun `adjacency does not wrap around edges`() {
        assertFalse(board.areAdjacent(0, 4))
        assertFalse(board.areAdjacent(0, 20))
    }

    @Test fun `only fully deceased lines can collapse`() {
        var b = board
        listOf(5, 6, 7, 8).forEach { b = b.kill(it) }
        assertTrue(b.collapsibleLines().isEmpty())
        b = b.kill(9)
        assertEquals(listOf(LineRef(Axis.ROW, 1)), b.collapsibleLines())
    }

    @Test fun `collapsing a row shrinks the board and removes those suspects`() {
        var b = board
        (5..9).forEach { b = b.kill(it) }
        val collapsed = b.collapse(LineRef(Axis.ROW, 1))
        assertEquals(4, collapsed.rows)
        assertEquals(5, collapsed.cols)
        assertNull(collapsed.positionOf(7))
        assertEquals(listOf(10, 11, 12, 13, 14), ids(collapsed, 1))
        // 2 and 12 were two rows apart, now they touch
        assertTrue(collapsed.areAdjacent(2, 12))
    }

    @Test fun `collapsing a column shrinks the width`() {
        var b = board
        listOf(0, 5, 10, 15, 20).forEach { b = b.kill(it) }
        val collapsed = b.collapse(LineRef(Axis.COLUMN, 0))
        assertEquals(4, collapsed.cols)
        assertEquals(listOf(1, 2, 3, 4), ids(collapsed, 0))
    }
}
