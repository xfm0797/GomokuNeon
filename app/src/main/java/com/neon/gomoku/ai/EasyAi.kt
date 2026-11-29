package com.neon.gomoku.ai

import com.neon.gomoku.model.Stone
import kotlin.random.Random

/**
 * 简单难度：随机 + 基础评分。
 * - 自己能成五会下（避免“AI 漏赢”显得弱智）
 * - 以一定概率才去堵玩家的成五点（保留翻盘机会）
 * - 其余走法在基础分 + 大随机扰动下选择，失误较多
 */
class EasyAi(
    private val blockProbability: Float = 0.6f,
) : AiEngine {

    override suspend fun selectMove(board: IntArray, size: Int, me: Stone): Int {
        if (board.none { it != 0 }) return size * size / 2

        val opp = me.opponent
        Evaluator.findWinningPoint(board, size, me)?.let { return it }
        if (Random.nextFloat() < blockProbability) {
            Evaluator.findWinningPoint(board, size, opp)?.let { return it }
        }

        val candidates = Evaluator.candidates(board, size, radius = 1)
        if (candidates.isEmpty()) return board.indices.firstOrNull { board[it] == 0 } ?: -1

        // 基础评分：截断到眠三级别 + 较大随机扰动 => 棋感差、爱走闲棋
        val cap = Evaluator.SCORE_SLEEP_THREE.toDouble()
        val scored = candidates.map { idx ->
            val attack = Evaluator.scorePoint(board, size, idx, me).toDouble().coerceAtMost(cap)
            val defense = Evaluator.scorePoint(board, size, idx, opp).toDouble().coerceAtMost(cap)
            idx to (attack * 0.6 + defense * 0.4 + Random.nextDouble(0.0, 600.0))
        }.sortedByDescending { it.second }

        return if (Random.nextFloat() < 0.6f && scored.isNotEmpty()) {
            scored.take(3).random().first
        } else {
            candidates.random()
        }
    }
}
