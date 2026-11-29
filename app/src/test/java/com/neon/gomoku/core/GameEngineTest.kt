package com.neon.gomoku.core

import com.neon.gomoku.model.Stone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameEngineTest {

    private val engine = GameEngine()
    private val size = GameEngine.BOARD_SIZE
    private val center = size * size / 2

    private fun place(index: Int, stone: Stone) {
        assertTrue(engine.place(index, stone))
    }

    private fun idx(x: Int, y: Int) = y * size + x

    @Test
    fun `place and cell state`() {
        place(center, Stone.BLACK)
        assertEquals(Stone.BLACK.id, engine.cells[center])
        // 重复落子应失败
        assertFalse(engine.place(center, Stone.WHITE))
    }

    @Test
    fun `five in row horizontal wins`() {
        val y = 7
        for (x in 3..7) place(idx(x, y), Stone.BLACK)
        val line = engine.winningLineFrom(idx(7, y), Stone.BLACK)
        assertNotNull(line)
        assertEquals(5, line!!.size)
        assertNull(engine.winningLineFrom(idx(7, y), Stone.WHITE))
    }

    @Test
    fun `five in diagonal wins`() {
        for (i in 0 until 5) place(idx(3 + i, 3 + i), Stone.WHITE)
        val line = engine.winningLineFrom(idx(7, 7), Stone.WHITE)
        assertNotNull(line)
    }

    @Test
    fun `four in row is not win`() {
        for (x in 3..6) place(idx(x, 7), Stone.BLACK)
        assertNull(engine.winningLineFrom(idx(6, 7), Stone.BLACK))
    }

    @Test
    fun `undo restores empty cell`() {
        place(center, Stone.BLACK)
        assertEquals(center, engine.undoLast())
        assertEquals(Stone.EMPTY.id, engine.cells[center])
        assertEquals(0, engine.moveHistory.size)
    }

    @Test
    fun `reset clears board`() {
        place(center, Stone.BLACK)
        engine.reset()
        assertFalse(engine.isFull())
        assertEquals(0, engine.moveHistory.size)
        assertEquals(Stone.EMPTY.id, engine.cells[center])
    }
}
