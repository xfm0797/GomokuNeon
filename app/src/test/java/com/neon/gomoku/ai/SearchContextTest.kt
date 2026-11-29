package com.neon.gomoku.ai

import com.neon.gomoku.model.Stone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

/** SearchContext：增量候选集与威胁扫描 */
class SearchContextTest {

    private val size = 15

    @Test
    fun `随机对局中增量候选集与全盘扫描一致`() {
        val rng = Random(20260101)
        val board = IntArray(size * size)
        val ctx = SearchContext(board, size)
        var placed = 0
        repeat(80) {
            val empties = board.indices.filter { board[it] == 0 }
            if (empties.isEmpty()) return@repeat
            val index = empties[rng.nextInt(empties.size)]
            val stone = if (placed % 2 == 0) Stone.BLACK else Stone.WHITE
            ctx.makeMove(index, stone)
            board[index] = stone.id
            placed++
            assertEquals(
                "第 $placed 手后半径1候选集",
                Evaluator.candidates(board, size, radius = 1).toSet(),
                ctx.neighbor1,
            )
            assertEquals(
                "第 $placed 手后半径2候选集",
                Evaluator.candidates(board, size, radius = 2).toSet(),
                ctx.neighbor2,
            )
        }
    }

    @Test
    fun `撤销后候选集与评估恢复原状`() {
        val ctx = SearchContext(IntArray(size * size), size)
        val moves = listOf(
            112 to Stone.BLACK,
            113 to Stone.WHITE,
            127 to Stone.BLACK,
        )
        for ((index, stone) in moves) ctx.makeMove(index, stone)

        val hash = ctx.hash
        val score = ctx.evaluateFor(Stone.BLACK)
        val n1 = HashSet(ctx.neighbor1)
        val n2 = HashSet(ctx.neighbor2)

        // 多落一子再撤销，必须回到快照状态
        ctx.makeMove(98, Stone.WHITE)
        ctx.unmakeMove(98, Stone.WHITE)

        assertEquals(hash, ctx.hash)
        assertEquals(score, ctx.evaluateFor(Stone.BLACK))
        assertEquals(n1, ctx.neighbor1)
        assertEquals(n2, ctx.neighbor2)
    }

    @Test
    fun `scanThreats识别己方成五点`() {
        val ctx = SearchContext(IntArray(size * size), size)
        for (x in 3..6) ctx.makeMove(7 * size + x, Stone.BLACK)
        val (mine, theirs) = ctx.scanThreats(Stone.BLACK)
        assertNotNull(mine)
        assertTrue(mine == 7 * size + 7 || mine == 7 * size + 2)
        assertTrue(theirs.isEmpty())
    }

    @Test
    fun `scanThreats双四局面返回两个对方成五点`() {
        val ctx = SearchContext(IntArray(size * size), size)
        for (x in 3..6) ctx.makeMove(7 * size + x, Stone.WHITE)
        for (y in 3..6) ctx.makeMove(y * size + 10, Stone.WHITE)
        val (mine, theirs) = ctx.scanThreats(Stone.BLACK)
        assertNull(mine)
        assertEquals(2, theirs.size)
        for (point in theirs) {
            assertTrue(Evaluator.makesFive(ctx.board, size, point, Stone.WHITE))
        }
    }
}
