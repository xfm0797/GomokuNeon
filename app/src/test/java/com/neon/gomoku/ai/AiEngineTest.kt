package com.neon.gomoku.ai

import com.neon.gomoku.model.Stone
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AiEngineTest {

    private val size = GameTestBoard.SIZE
    private val center = size * size / 2

    private fun idx(x: Int, y: Int) = y * size + x

    @Test
    fun `empty board plays center`() = runBlocking {
        val board = IntArray(size * size)
        for (ai in listOf(EasyAi(), NormalAi(), HardAi())) {
            assertEquals(center, ai.selectMove(board, size, Stone.BLACK))
        }
    }

    @Test
    fun `ai takes immediate five`() = runBlocking {
        // AI 黑棋横向已有四连 3..6，第 7 个点成五
        val board = IntArray(size * size)
        for (x in 3..6) board[idx(x, 7)] = Stone.BLACK.id
        for (ai in listOf(EasyAi(), NormalAi(), HardAi())) {
            val move = ai.selectMove(board.copyOf(), size, Stone.BLACK)
            assertTrue(
                "AI($ai) 应下在 (7,7) 或 (2,7) 完成/延续五连，实际=$move",
                move == idx(7, 7) || move == idx(2, 7),
            )
        }
    }

    @Test
    fun `ai blocks opponent five`() = runBlocking {
        // 白棋四连 3..6，黑棋必须堵 (7,7) 或 (2,7)
        val board = IntArray(size * size)
        for (x in 3..6) board[idx(x, 7)] = Stone.WHITE.id
        board[center] = Stone.BLACK.id
        for (ai in listOf(NormalAi(), HardAi())) {
            val move = ai.selectMove(board.copyOf(), size, Stone.BLACK)
            assertTrue(
                "AI($ai) 必须堵白棋成五点，实际=$move",
                move == idx(7, 7) || move == idx(2, 7),
            )
        }
    }

    @Test
    fun `hard ai takes live four when no immediate threat`() = runBlocking {
        // 黑棋三连 x=4..6 (y=7)，两端 x=3/x=7 皆空：落任一即成活四（双端成五，必胜）
        val board = IntArray(size * size)
        for (x in 4..6) board[idx(x, 7)] = Stone.BLACK.id
        board[idx(1, 1)] = Stone.WHITE.id // 远处白子，不构成威胁
        val move = HardAi(maxDepth = 4).selectMove(board.copyOf(), size, Stone.BLACK)
        assertTrue("应下成活四点，实际=$move", move == idx(3, 7) || move == idx(7, 7))
    }

    @Test
    fun `hard ai blocks one of double four threats`() = runBlocking {
        // 白棋两条四连（横 y=7 x=3..6、竖 x=10 y=3..6），黑棋必败但仍须堵其中一个成五点
        val board = IntArray(size * size)
        for (x in 3..6) board[idx(x, 7)] = Stone.WHITE.id
        for (y in 3..6) board[idx(10, y)] = Stone.WHITE.id
        board[idx(12, 1)] = Stone.BLACK.id
        board[idx(13, 2)] = Stone.BLACK.id
        val move = HardAi(maxDepth = 4).selectMove(board.copyOf(), size, Stone.BLACK)
        val winningSquares = setOf(idx(2, 7), idx(7, 7), idx(10, 2), idx(10, 7))
        assertTrue("双四局面应堵其中一个成五点，实际=$move", move in winningSquares)
    }

    @Test
    fun `hard ai finds own four in search`() = runBlocking {
        // 黑棋两处分散子力，评估函数应识别活四价值（不抛异常且下在合法空点）
        val board = IntArray(size * size)
        board[idx(4, 7)] = Stone.BLACK.id
        board[idx(5, 7)] = Stone.BLACK.id
        board[idx(6, 8)] = Stone.WHITE.id
        val move = HardAi(maxDepth = 4).selectMove(board, size, Stone.BLACK)
        assertTrue(move in board.indices)
        assertEquals(0, board[move])
    }
}

/** 避免与 core 包 GameEngine 常量冲突的本地棋盘尺寸 */
private object GameTestBoard {
    const val SIZE = 15
}
