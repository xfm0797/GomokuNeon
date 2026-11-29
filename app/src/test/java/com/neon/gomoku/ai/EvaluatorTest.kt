package com.neon.gomoku.ai

import com.neon.gomoku.model.Stone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 评估器分段语义回归测试（v1.1 整线 + 双空位分段 + 模式表消歧）。
 * 线字符串编码：'1'=己方, '2'=对方/边界, '0'=空位；首尾 '2' 为边界补位。
 */
class EvaluatorTest {

    @Test
    fun `两端皆堵的假活三降级为眠三`() {
        assertEquals(Evaluator.SCORE_SLEEP_THREE, Evaluator.scoreSegmentedLine("2011102"))
    }

    @Test
    fun `右侧两格空以上是真活三 不被误降级`() {
        // 2 0 111 00|2 —— 右侧有两格空，可一手成活四，应为活三
        assertEquals(Evaluator.SCORE_LIVE_THREE, Evaluator.scoreSegmentedLine("20111002"))
    }

    @Test
    fun `假活三嵌在更长线段中仍正确降级`() {
        // 00 2 0 111 0 2 00 —— 整段无更高棋型，按两端皆堵的眠三计
        assertEquals(Evaluator.SCORE_SLEEP_THREE, Evaluator.scoreSegmentedLine("00201110200"))
    }

    @Test
    fun `活四识别`() {
        assertEquals(Evaluator.SCORE_LIVE_FOUR, Evaluator.scoreSegmentedLine("2011110"))
    }

    @Test
    fun `跨单空位的冲四仍可跨段识别`() {
        // 111 0 11 —— 中间填一格即成五，应为冲四
        assertEquals(Evaluator.SCORE_RUSH_FOUR, Evaluator.scoreSegmentedLine("20111011002"))
    }

    @Test
    fun `双空位分隔的棋团不互相串扰计分`() {
        // 11 000 11：左团活二(2000)，中段无子(0)，右团眠二(400)，总计 2400
        assertEquals(
            Evaluator.SCORE_LIVE_TWO + Evaluator.SCORE_SLEEP_TWO,
            Evaluator.scoreSegmentedLine("20110001102"),
        )
    }

    @Test
    fun `共享边界空位的两团各自完整计分`() {
        // 11 00 11：左团 "201100"→活二(2000)，右团 "001102"→眠二(400)（不能误判为活二）
        assertEquals(
            Evaluator.SCORE_LIVE_TWO + Evaluator.SCORE_SLEEP_TWO,
            Evaluator.scoreSegmentedLine("2011001102"),
        )
    }

    @Test
    fun `空段与纯空段不计分`() {
        assertEquals(0L, Evaluator.scoreSegmentedLine("20000000000000002"))
    }

    @Test
    fun `孤立子为活一`() {
        assertEquals(Evaluator.SCORE_LIVE_ONE, Evaluator.scoreSegmentedLine("20010000000000002"))
    }

    @Test
    fun `全局评估正负号与对称性`() {
        val size = 15
        val board = IntArray(size * size)
        board[size * size / 2] = Stone.BLACK.id // 天元一子

        val forBlack = Evaluator.evaluateFor(board, size, Stone.BLACK)
        val forWhite = Evaluator.evaluateFor(board, size, Stone.WHITE)
        assertTrue("黑方视角应为正: $forBlack", forBlack > 0)
        assertTrue("白方视角应为负: $forWhite", forWhite < 0)
    }

    @Test
    fun `成五点检测限定在候选集内仍然正确`() {
        val size = 15
        // 黑棋横向四连 3..6，成五点为 (2,7) 或 (7,7)
        val board = IntArray(size * size)
        for (x in 3..6) board[7 * size + x] = Stone.BLACK.id

        val win = Evaluator.findWinningPoint(board, size, Stone.BLACK)
        assertTrue("应找到成五点", win == 7 * size + 7 || win == 7 * size + 2)

        // 无威胁时返回 null
        val empty = IntArray(size * size).also { it[size * size / 2] = Stone.WHITE.id }
        assertNull(Evaluator.findWinningPoint(empty, size, Stone.BLACK))
    }
}
