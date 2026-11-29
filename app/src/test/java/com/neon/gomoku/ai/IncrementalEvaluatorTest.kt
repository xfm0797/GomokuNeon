package com.neon.gomoku.ai

import com.neon.gomoku.model.Stone
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Random

/**
 * 增量评估回归：锁定 SearchContext 的 O(1) 叶子评估与 Evaluator 全盘评估严格等价，
 * 以及 make/unmake 的完全可逆性——这是置换表命中正确性的前提。
 */
class IncrementalEvaluatorTest {

    private val size = 15

    @Test
    fun `随机对局中增量评估与全量评估始终一致`() {
        val rng = Random(20240501)
        val board = IntArray(size * size)
        val ctx = SearchContext(board, size)
        val history = mutableListOf<Pair<Int, Stone>>()

        repeat(60) {
            val empties = board.indices.filter { board[it] == 0 }
            if (empties.isEmpty()) return@repeat
            val index = empties[rng.nextInt(empties.size)]
            val stone = if (history.size % 2 == 0) Stone.BLACK else Stone.WHITE
            ctx.makeMove(index, stone)
            board[index] = stone.id
            history.add(index to stone)

            assertEquals(
                "第 ${history.size} 手后黑方评估",
                Evaluator.evaluateFor(board, size, Stone.BLACK),
                ctx.evaluateFor(Stone.BLACK),
            )
            assertEquals(
                "第 ${history.size} 手后白方评估",
                Evaluator.evaluateFor(board, size, Stone.WHITE),
                ctx.evaluateFor(Stone.WHITE),
            )
            assertEquals(
                "第 ${history.size} 手后哈希",
                Zobrist.hash(board, size),
                ctx.hash,
            )
        }
    }

    @Test
    fun `make 与 unmake 完全可逆`() {
        val board = IntArray(size * size)
        val ctx = SearchContext(board, size)
        val moves = listOf(
            112 to Stone.BLACK,
            113 to Stone.WHITE,
            127 to Stone.BLACK,
            98 to Stone.WHITE,
        )
        for ((index, stone) in moves) ctx.makeMove(index, stone)

        val hash = ctx.hash
        val black = ctx.evaluateFor(Stone.BLACK)
        val white = ctx.evaluateFor(Stone.WHITE)

        for ((index, stone) in moves.asReversed()) ctx.unmakeMove(index, stone)
        assertEquals(0L, ctx.hash)
        assertEquals(0L, ctx.evaluateFor(Stone.BLACK))
        assertEquals(0L, ctx.evaluateFor(Stone.WHITE))

        for ((index, stone) in moves) ctx.makeMove(index, stone)
        assertEquals(hash, ctx.hash)
        assertEquals(black, ctx.evaluateFor(Stone.BLACK))
        assertEquals(white, ctx.evaluateFor(Stone.WHITE))
    }
}
