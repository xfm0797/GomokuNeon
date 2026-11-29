package com.neon.gomoku.ai

import com.neon.gomoku.model.Stone

/**
 * 困难难度（v1.3）：迭代加深 Negamax + Alpha-Beta + 置换表 + 增量评估 + 静态搜索。
 *
 * v1.3 新增：
 * 1. 增量候选集：候选生成与成五点检测改为读 SearchContext 的 O(1) 维护集合，
 *    消除每节点「225 格全盘扫描」的热点；
 * 2. 双四必败判定：对方同时存在两个成五点时直接判负，省掉无效防守子树；
 * 3. 静态搜索（Quiescence Search）：叶子处不立即评估，先把成五/防五这类强制手
 *    走到局面安静再评估——消除「水平线效应」，评估不再被截断处的冲四战术欺骗；
 * 4. Killer Move：同一深度导致剪枝的着法在兄弟节点优先尝试，进一步提升剪枝率。
 *
 * 保留：迭代加深（超时回退上一层完整结果）、置换表三态复用、mate 分数 ply 归一化、
 * 一手成五 / 一手防五硬规则、对方成五点强制单分支防守。
 */
class HardAi(
    private val maxDepth: Int = 6,
    private val timeBudgetMs: Long = 3000L,
    private val rootCandidateLimit: Int = 14,
    private val nodeCandidateLimit: Int = 10,
) : AiEngine {

    /** 搜索超时信号：轻量异常快速退回最近一层完整结果 */
    private class SearchTimeout : RuntimeException(null, null, false, false)

    override suspend fun selectMove(board: IntArray, size: Int, me: Stone): Int {
        if (board.none { it != 0 }) return size * size / 2

        // SearchContext 内部复制棋盘，不修改调用方数组
        val ctx = SearchContext(board, size)

        // 硬规则：一手成五必下；对方有成五点必堵（双四虽必败也要堵一手）
        val (myWin, theirWins) = ctx.scanThreats(me)
        myWin?.let { return it }
        if (theirWins.isNotEmpty()) return theirWins[0]

        val rootMoves = ctx.candidatesFor()
            .map { it to Evaluator.combinedScore(ctx.board, size, it, me) }
            .sortedByDescending { it.second }
            .take(rootCandidateLimit)
            .map { it.first }
        if (rootMoves.isEmpty()) return board.indices.firstOrNull { board[it] == 0 } ?: -1

        val deadline = System.currentTimeMillis() + timeBudgetMs
        val searcher = Searcher(ctx, size, deadline, nodeCandidateLimit)

        var bestMove = rootMoves.first()
        for (depth in 1..maxDepth) {
            if (System.currentTimeMillis() > deadline) break
            try {
                bestMove = searcher.searchRoot(me, depth, rootMoves, bestMove)
            } catch (_: SearchTimeout) {
                break // 本层未搜完，沿用上一层完整结果
            }
        }
        return bestMove
    }

    /** 单次搜索的全部可变状态：置换表 / 历史启发 / Killer 着法 */
    private class Searcher(
        private val ctx: SearchContext,
        private val size: Int,
        private val deadline: Long,
        private val nodeCandidateLimit: Int,
    ) {
        private val tt = TranspositionTable()
        private val history = Array(size * size) { LongArray(2) }
        private val killers = Array(MAX_PLY + 1) { IntArray(2) { -1 } }

        private fun checkTime() {
            if (System.currentTimeMillis() > deadline) throw SearchTimeout()
        }

        /**
         * 根节点搜索：返回最佳着法。根节点不能用 TT 直接返回分数（必须选出着法），
         * 但可通过 peek 拿到上一层的最佳着法作为优先分支。
         */
        fun searchRoot(me: Stone, depth: Int, rootMoves: List<Int>, previousBest: Int): Int {
            tt.nextGeneration() // 迭代加深进入新层：推进置换表代龄
            val ttMove = tt.peek(ctx.hash)?.move
            // 排序优先级：上一层最佳 > TT 着法 > 启发式分 + 历史分
            val moves = rootMoves.sortedByDescending { move ->
                when (move) {
                    previousBest -> Long.MAX_VALUE
                    ttMove -> Long.MAX_VALUE - 1
                    else -> Evaluator.scorePoint(ctx.board, size, move, me) + history[move][me.id - 1]
                }
            }

            var bestMove = moves.first()
            var alpha = -Evaluator.INF
            for (move in moves) {
                checkTime()
                ctx.makeMove(move, me)
                val score = try {
                    -negamax(me.opponent, depth - 1, -Evaluator.INF, -alpha, 1)
                } finally {
                    ctx.unmakeMove(move, me)
                }
                if (score > alpha) {
                    alpha = score
                    bestMove = move
                }
            }
            tt.put(ctx.hash, depth, toTt(alpha, 0), TranspositionTable.Flag.EXACT, bestMove)
            return bestMove
        }

        /** Negamax：始终从「当前行棋方」视角返回分数，取负号换视角 */
        private fun negamax(side: Stone, depth: Int, alpha0: Long, beta: Long, ply: Int): Long {
            checkTime()
            if (depth <= 0) return qsearch(side, alpha0, beta, ply)

            // 置换表命中：按三态标记决定是否可直接返回
            val ttEntry = tt.get(ctx.hash, depth)
            if (ttEntry != null) {
                val score = fromTt(ttEntry.score, ply)
                when (ttEntry.flag) {
                    TranspositionTable.Flag.EXACT -> return score
                    TranspositionTable.Flag.LOWER -> if (score >= beta) return score
                    TranspositionTable.Flag.UPPER -> if (score <= alpha0) return score
                }
            }

            // 一次遍历同时检测双方成五点（增量候选集，替代全盘扫描）
            val (myWin, theirWins) = ctx.scanThreats(side)
            myWin?.let { return Evaluator.SCORE_FIVE + (MAX_PLY - ply) }
            if (theirWins.size >= 2) {
                // 对方双四：堵住一个点对方仍可成五另一个，必败
                return -(Evaluator.SCORE_FIVE + (MAX_PLY - ply - 1))
            }
            val moves = if (theirWins.isNotEmpty()) {
                listOf(theirWins[0]) // 强制防守：单分支 ≈ 省一层
            } else {
                orderedMoves(side, ttEntry?.move, ply, nodeCandidateLimit)
            }
            if (moves.isEmpty()) return ctx.evaluateFor(side)

            var best = -Evaluator.INF
            var bestMove = moves.first()
            var a = alpha0
            for (move in moves) {
                checkTime()
                ctx.makeMove(move, side)
                val score = try {
                    -negamax(side.opponent, depth - 1, -beta, -a, ply + 1)
                } finally {
                    ctx.unmakeMove(move, side)
                }
                if (score > best) {
                    best = score
                    bestMove = move
                }
                if (best > a) a = best
                if (a >= beta) {
                    // 历史启发 + Killer：导致剪枝的着法更有价值
                    history[move][side.id - 1] += depth.toLong() * depth
                    if (killers[ply][0] != move) {
                        killers[ply][1] = killers[ply][0]
                        killers[ply][0] = move
                    }
                    break
                }
            }

            val flag = when {
                best <= alpha0 -> TranspositionTable.Flag.UPPER
                best >= beta -> TranspositionTable.Flag.LOWER
                else -> TranspositionTable.Flag.EXACT
            }
            tt.put(ctx.hash, depth, toTt(best, ply), flag, bestMove)
            return best
        }

        /**
         * 静态搜索：深度用尽后不直接评估，而是把成五 / 防五这类强制手走完，
         * 直到局面安静（双方都无成五点）再静态评估——消除水平线效应。
         * ply 上限防止无限延伸；超时由 checkTime 兜底。
         */
        private fun qsearch(side: Stone, alpha: Long, beta: Long, ply: Int): Long {
            checkTime()
            if (ply >= MAX_PLY) return ctx.evaluateFor(side)

            val (myWin, theirWins) = ctx.scanThreats(side)
            myWin?.let { return Evaluator.SCORE_FIVE + (MAX_PLY - ply) }
            if (theirWins.size >= 2) {
                // 对方双四：无论堵哪个点对方都能成五另一个，必败
                return -(Evaluator.SCORE_FIVE + (MAX_PLY - ply - 1))
            }
            if (theirWins.isEmpty()) {
                // 活四必胜（v1.4）：己方一手可成活四（两端皆空），对方只能堵一端，下一手必胜。
                // 单方向冲四最高 120k，四方向叠加也不足 1e6；成五已由 myWin 排除，
                // 因此 scorePoint >= SCORE_LIVE_FOUR 必然意味着一手成活四。
                for (point in ctx.candidatesFor()) {
                    if (Evaluator.scorePoint(ctx.board, size, point, side) >= Evaluator.SCORE_LIVE_FOUR) {
                        return Evaluator.SCORE_LIVE_FOUR + (MAX_PLY - ply)
                    }
                }
                return ctx.evaluateFor(side) // 安静：静态评估
            }

            val forced = theirWins[0]
            ctx.makeMove(forced, side)
            val score = try {
                -qsearch(side.opponent, -beta, -alpha, ply + 1)
            } finally {
                ctx.unmakeMove(forced, side)
            }
            return score
        }

        /** 着法排序：TT 着法 > Killer > 启发式分 + 历史分 */
        private fun orderedMoves(side: Stone, ttMove: Int?, ply: Int, limit: Int): List<Int> =
            ctx.candidatesFor()
                .map { move ->
                    val heuristic = Evaluator.scorePoint(ctx.board, size, move, side) +
                        history[move][side.id - 1]
                    val score = when (move) {
                        ttMove -> Long.MAX_VALUE
                        killers[ply][0] -> heuristic + KILLER_BONUS
                        killers[ply][1] -> heuristic + KILLER_BONUS - 100_000L
                        else -> heuristic
                    }
                    move to score
                }
                .sortedByDescending { it.second }
                .take(limit)
                .map { it.first }
    }

    companion object {
        private const val MAX_PLY = 64
        private const val KILLER_BONUS = 500_000L

        /** 存入 TT 前消除 ply 影响：胜 +ply、负 -ply，得到与搜索路径无关的绝对分 */
        private fun toTt(score: Long, ply: Int): Long = when {
            score >= Evaluator.SCORE_FIVE -> score + ply
            score <= -Evaluator.SCORE_FIVE -> score - ply
            else -> score
        }

        /** 从 TT 读出时还原到当前 ply */
        private fun fromTt(score: Long, ply: Int): Long = when {
            score >= Evaluator.SCORE_FIVE -> score - ply
            score <= -Evaluator.SCORE_FIVE -> score + ply
            else -> score
        }
    }
}
