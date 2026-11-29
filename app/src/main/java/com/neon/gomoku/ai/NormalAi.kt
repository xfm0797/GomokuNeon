package com.neon.gomoku.ai

import com.neon.gomoku.model.Stone

/**
 * 普通难度：启发式评分 + 简单的前瞻处理。
 * 1. 一手成五必下 / 一手防五必堵（两层硬规则）
 * 2. 其余点用「进攻分 + 0.9 * 防守分」综合打分，取接近最高分的点中随机，增加对局变化
 */
class NormalAi : AiEngine {

    override suspend fun selectMove(board: IntArray, size: Int, me: Stone): Int {
        if (board.none { it != 0 }) return size * size / 2

        val opp = me.opponent
        Evaluator.findWinningPoint(board, size, me)?.let { return it }
        Evaluator.findWinningPoint(board, size, opp)?.let { return it }

        val scored = Evaluator.candidates(board, size, radius = 2)
            .map { it to Evaluator.combinedScore(board, size, it, me) }
            .sortedByDescending { it.second }

        if (scored.isEmpty()) return board.indices.firstOrNull { board[it] == 0 } ?: -1

        // 与最高分相差 8% 以内的前 3 个点随机挑一个，避免每局走法完全一样
        val best = scored.first().second
        val nearBest = scored.takeWhile { it.second >= best * 0.92 }.take(3)
        return nearBest.random().first
    }
}
