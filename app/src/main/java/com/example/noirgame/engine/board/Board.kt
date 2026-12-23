package com.noirgame.engine.board

import com.noirgame.engine.model.BoardCard
import com.noirgame.engine.model.LifeStatus
import com.noirgame.engine.model.Suspect
import com.noirgame.engine.model.SuspectId
import kotlin.math.abs

data class Position(val row: Int, val col: Int) {
    /** Adjacency includes diagonals, never the position itself. */
    fun isAdjacentTo(other: Position): Boolean =
        this != other && abs(row - other.row) <= 1 && abs(col - other.col) <= 1
}

enum class Axis { ROW, COLUMN }

enum class Direction(val axis: Axis, val step: Int) {
    LEFT(Axis.ROW, -1), RIGHT(Axis.ROW, 1), UP(Axis.COLUMN, -1), DOWN(Axis.COLUMN, 1);

    val opposite: Direction
        get() = when (this) {
            LEFT -> RIGHT
            RIGHT -> LEFT
            UP -> DOWN
            DOWN -> UP
        }
}

/** A whole row or column of the board. */
data class LineRef(val axis: Axis, val index: Int)

/**
 * Immutable rectangular grid of suspect cards. Every operation returns a new board.
 * Shifting wraps: the card pushed off one edge re-enters on the opposite edge.
 */
data class Board(val cells: List<List<BoardCard>>) {

    init {
        require(cells.isNotEmpty()) { "Board must have at least one row" }
        val width = cells.first().size
        require(width > 0 && cells.all { it.size == width }) { "Board must be rectangular" }
    }

    val rows: Int get() = cells.size
    val cols: Int get() = cells.first().size

    fun cardAt(p: Position): BoardCard = cells[p.row][p.col]

    fun allCards(): List<BoardCard> = cells.flatten()

    /** Position of a suspect, or null if their card has been collapsed off the board. */
    fun positionOf(id: SuspectId): Position? {
        cells.forEachIndexed { r, row ->
            row.forEachIndexed { c, card -> if (card.id == id) return Position(r, c) }
        }
        return null
    }

    fun card(id: SuspectId): BoardCard? = positionOf(id)?.let(::cardAt)

    fun isAlive(id: SuspectId): Boolean = card(id)?.isAlive == true

    fun neighbours(p: Position): List<Position> = buildList {
        for (dr in -1..1) for (dc in -1..1) {
            if (dr == 0 && dc == 0) continue
            val r = p.row + dr
            val c = p.col + dc
            if (r in 0 until rows && c in 0 until cols) add(Position(r, c))
        }
    }

    /** Suspects adjacent (including diagonally) to [id]. Empty if [id] is off the board. */
    fun neighboursOf(id: SuspectId): List<BoardCard> =
        positionOf(id)?.let { p -> neighbours(p).map(::cardAt) } ?: emptyList()

    fun areAdjacent(a: SuspectId, b: SuspectId): Boolean {
        val pa = positionOf(a) ?: return false
        val pb = positionOf(b) ?: return false
        return pa.isAdjacentTo(pb)
    }

    fun lineLength(axis: Axis): Int = if (axis == Axis.ROW) cols else rows

    fun lineCount(axis: Axis): Int = if (axis == Axis.ROW) rows else cols

    fun shift(index: Int, direction: Direction): Board {
        val n = lineLength(direction.axis)
        require(index in 0 until lineCount(direction.axis)) { "No ${direction.axis} $index" }
        fun src(i: Int) = Math.floorMod(i - direction.step, n)
        return when (direction.axis) {
            Axis.ROW -> Board(cells.mapIndexed { r, row ->
                if (r != index) row else List(n) { c -> row[src(c)] }
            })
            Axis.COLUMN -> Board(List(rows) { r ->
                List(cols) { c -> if (c != index) cells[r][c] else cells[src(r)][c] }
            })
        }
    }

    fun line(ref: LineRef): List<BoardCard> = when (ref.axis) {
        Axis.ROW -> cells[ref.index]
        Axis.COLUMN -> cells.map { it[ref.index] }
    }

    /** Lines made entirely of deceased suspects that can be removed without emptying the board. */
    fun collapsibleLines(): List<LineRef> = buildList {
        if (rows > 1) for (r in 0 until rows) {
            val ref = LineRef(Axis.ROW, r)
            if (line(ref).none { it.isAlive }) add(ref)
        }
        if (cols > 1) for (c in 0 until cols) {
            val ref = LineRef(Axis.COLUMN, c)
            if (line(ref).none { it.isAlive }) add(ref)
        }
    }

    fun collapse(ref: LineRef): Board {
        require(ref in collapsibleLines()) { "$ref cannot be collapsed" }
        return when (ref.axis) {
            Axis.ROW -> Board(cells.filterIndexed { r, _ -> r != ref.index })
            Axis.COLUMN -> Board(cells.map { row -> row.filterIndexed { c, _ -> c != ref.index } })
        }
    }

    fun update(id: SuspectId, transform: (BoardCard) -> BoardCard): Board {
        val p = requireNotNull(positionOf(id)) { "Suspect $id is not on the board" }
        return Board(cells.mapIndexed { r, row ->
            if (r != p.row) row else row.mapIndexed { c, card -> if (c == p.col) transform(card) else card }
        })
    }

    fun kill(id: SuspectId): Board = update(id) { it.copy(status = LifeStatus.DECEASED) }

    fun exonerate(id: SuspectId): Board = update(id) { it.copy(exonerated = true) }

    companion object {
        fun create(suspects: List<Suspect>, rows: Int, cols: Int): Board {
            require(suspects.size == rows * cols) { "Need ${rows * cols} suspects, got ${suspects.size}" }
            return Board(suspects.chunked(cols).map { row -> row.map { BoardCard(it) } })
        }
    }
}
