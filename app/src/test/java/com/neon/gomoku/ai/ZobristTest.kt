package com.neon.gomoku.ai

import com.neon.gomoku.model.Stone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** Zobrist 哈希：增量 XOR 必须与全盘重算严格一致 */
class ZobristTest {

    private val size = 15

    @Test
    fun `逐步落子的增量哈希等于全盘重算`() {
        val board = IntArray(size * size)
        var hash = Zobrist.hash(board, size)
        val moves = listOf(
            0 to Stone.BLACK,
            112 to Stone.WHITE,
            224 to Stone.BLACK,
            15 to Stone.WHITE,
        )
        for ((index, stone) in moves) {
            board[index] = stone.id
            hash = Zobrist.xor(hash, size, index, stone.id)
            assertEquals(
                "落子 $index 后增量哈希应等于全盘哈希",
                Zobrist.hash(board, size),
                hash,
            )
        }
    }

    @Test
    fun `同一格异或两次回到原哈希`() {
        val base = Zobrist.hash(IntArray(size * size), size)
        var hash = Zobrist.xor(base, size, 112, Stone.BLACK.id)
        hash = Zobrist.xor(hash, size, 112, Stone.BLACK.id)
        assertEquals(base, hash)
    }

    @Test
    fun `同一格不同棋子哈希不同`() {
        val base = Zobrist.hash(IntArray(size * size), size)
        val black = Zobrist.xor(base, size, 112, Stone.BLACK.id)
        val white = Zobrist.xor(base, size, 112, Stone.WHITE.id)
        assertNotEquals(black, white)
    }
}
