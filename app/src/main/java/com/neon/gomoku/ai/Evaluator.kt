package com.neon.gomoku.ai

import com.neon.gomoku.model.Stone
import kotlin.math.abs
import java.util.concurrent.ConcurrentHashMap

/**
 * 评估器：棋型识别 + 选点打分 + 候选生成。
 *
 * 核心思路：把一条完整的线（行/列/对角）编码成字符串后做模式匹配——
 *   '1' = 当前评估方棋子, '2' = 对方棋子或边界(视为堵), '0' = 空位
 *
 * v1.1 优化（取代旧的“逐连线头部扫描”）：
 * 1. 整线一次构建：预先缓存全部 88 条线（15 行 + 15 列 + 两方向对角）的下标序列，
 *    避免每颗棋子每方向重复做边界运算；
 * 2. 双空位分段：一条线上以连续两个空位 "00" 为界切段（相邻段共享这两个空位），
 *    相距超过 2 格的棋团在棋理上不可能共同成五，不再互相串扰计分——
 *    解决旧实现“远处的同色棋子并入当前棋型导致高估/重复计分”的问题；
 * 3. 每段仍按分值从高到低取第一条命中的棋型，段内棋型互不重复计分；
 * 4. 模式表同步修订：所有模式单侧连续空位 ≤ 2（与分段边界上下文匹配），
 *    假活三降级模式（"2011102"、"011102"）排在对应的活三模式之前。
 */
object Evaluator {

    const val SCORE_FIVE = 10_000_000L        // 成五
    const val SCORE_LIVE_FOUR = 1_000_000L    // 活四 011110
    const val SCORE_RUSH_FOUR = 120_000L      // 冲四 XXXX0 / X0XXX 等
    const val SCORE_LIVE_THREE = 60_000L      // 活三 011100 / 001110 / 跳活三
    const val SCORE_SLEEP_THREE = 6_000L      // 眠三
    const val SCORE_LIVE_TWO = 2_000L         // 活二
    const val SCORE_SLEEP_TWO = 400L          // 眠二
    const val SCORE_LIVE_ONE = 60L            // 活一

    const val INF = 10_000_000_000L

    private val DIRECTIONS = arrayOf(
        intArrayOf(1, 0), intArrayOf(0, 1), intArrayOf(1, 1), intArrayOf(1, -1)
    )

    /**
     * 棋型模式表（按匹配优先级从高到低排列）。
     * 注意：个别条目按“先降级、后计分”的消歧需要，排列顺序与分值顺序不完全一致（见注释）。
     */
    private val PATTERNS: List<Pair<String, Long>> = listOf(
        "11111" to SCORE_FIVE,
        "011110" to SCORE_LIVE_FOUR,
        "211110" to SCORE_RUSH_FOUR, "011112" to SCORE_RUSH_FOUR,
        "11011" to SCORE_RUSH_FOUR, "10111" to SCORE_RUSH_FOUR, "11101" to SCORE_RUSH_FOUR,
        // —— 降级/消歧模式 ——
        // 两端皆堵的“假活三”：不包含任何更高分模式，可安全排在活三之前
        "2011102" to SCORE_SLEEP_THREE,
        // —— 活三 ——
        // 注意："201110"/"011102"（单侧被堵）必须排在活三“之后”——
        // 否则 "2011100"（右侧有两格空，实为真活三）会被误降级为眠三
        "011100" to SCORE_LIVE_THREE, "001110" to SCORE_LIVE_THREE,
        "010110" to SCORE_LIVE_THREE, "011010" to SCORE_LIVE_THREE,
        "201110" to SCORE_SLEEP_THREE,    // 堵|0 111 0x：右探无更高形态时按眠三计（选点窗口可达）
        "011102" to SCORE_SLEEP_THREE,    // 0 111 0|堵：同上
        // —— 眠三 ——
        "11100" to SCORE_SLEEP_THREE, "00111" to SCORE_SLEEP_THREE,
        "010112" to SCORE_SLEEP_THREE, "211010" to SCORE_SLEEP_THREE,
        // 含 "00" 的跨双空位模式：全局分段评估不可达，仅选点窗口（±4 格）可达
        "10011" to SCORE_SLEEP_THREE, "11001" to SCORE_SLEEP_THREE, "10101" to SCORE_SLEEP_THREE,
        // —— 眠二 / 活二（"001102" 含 "00110"，必须先于其出现，避免“00 11 0|堵”被误判为活二）——
        "001102" to SCORE_SLEEP_TWO,
        "001100" to SCORE_LIVE_TWO,
        "01100" to SCORE_LIVE_TWO, "00110" to SCORE_LIVE_TWO,
        "010100" to SCORE_LIVE_TWO, "001010" to SCORE_LIVE_TWO,
        "00112" to SCORE_SLEEP_TWO, "21100" to SCORE_SLEEP_TWO,
        "00100" to SCORE_LIVE_ONE,
    )

    /** 全局评估：从 [side] 视角返回 己方分 - 1.05 * 对方分（略偏防守） */
    fun evaluateFor(board: IntArray, size: Int, side: Stone): Long =
        evaluateSide(board, size, side) -
            evaluateSide(board, size, side.opponent) * 105L / 100L

    /**
     * 统计 [stone] 在全部 88 条线上的棋型总分。
     * 每条线整线构建一次字符串（两端补 '2' 边界），再按双空位分段计分。
     */
    private fun evaluateSide(board: IntArray, size: Int, stone: Stone): Long {
        var total = 0L
        for (line in linesFor(size)) {
            val sb = StringBuilder(line.size + 2)
            sb.append('2')
            for (idx in line) {
                when (board[idx]) {
                    0 -> sb.append('0')
                    stone.id -> sb.append('1')
                    else -> sb.append('2')
                }
            }
            sb.append('2')
            total += scoreSegmentedLine(sb.toString())
        }
        return total
    }

    /**
     * 双空位分段计分：以连续两个 '0' 为切段点，相邻段共享这两个空位，
     * 使每段都保有完整的 2 格开放度上下文；段内棋子不可能与段外棋子共同成五。
     * 供单元测试验证分段语义，故设为 internal。
     */
    internal fun scoreSegmentedLine(line: String): Long {
        var total = 0L
        var segStart = 0
        val n = line.length
        var i = 0
        while (i < n - 1) {
            if (line[i] == '0' && line[i + 1] == '0') {
                total += bestPatternScore(line.substring(segStart, i + 2))
                segStart = i // 下一段共享这两个空位
            }
            i++
        }
        total += bestPatternScore(line.substring(segStart))
        return total
    }

    /** 取第一条命中的棋型分；不含己方棋子的段直接跳过 */
    private fun bestPatternScore(line: String): Long {
        if (!line.contains('1')) return 0L
        for ((pattern, score) in PATTERNS) {
            if (line.contains(pattern)) return score
        }
        return 0L
    }

    // ---------- 线缓存：88 条完整线（行/列/两方向对角）的下标序列 ----------

    private val lineCache = ConcurrentHashMap<Int, List<IntArray>>()

    /** internal 供 SearchContext 复用同一套线定义，确保增量评估与全量评估逐线等价 */
    internal fun linesFor(size: Int): List<IntArray> = lineCache.computeIfAbsent(size) { s ->
        val result = mutableListOf<IntArray>()
        // 行
        for (y in 0 until s) result.add(IntArray(s) { x -> y * s + x })
        // 列
        for (x in 0 until s) result.add(IntArray(s) { y -> y * s + x })
        // 对角 ↘（从上边缘 / 左边缘出发）
        for (start in 0 until s) {
            val cells = ArrayList<Int>(s)
            var x = start; var y = 0
            while (x < s && y < s) { cells.add(y * s + x); x++; y++ }
            result.add(cells.toIntArray())
        }
        for (start in 1 until s) {
            val cells = ArrayList<Int>(s)
            var x = 0; var y = start
            while (x < s && y < s) { cells.add(y * s + x); x++; y++ }
            result.add(cells.toIntArray())
        }
        // 对角 ↗（从下边缘 / 左边缘出发）
        for (start in 0 until s) {
            val cells = ArrayList<Int>(s)
            var x = start; var y = s - 1
            while (x < s && y >= 0) { cells.add(y * s + x); x++; y-- }
            result.add(cells.toIntArray())
        }
        for (start in 0 until s - 1) {
            val cells = ArrayList<Int>(s)
            var x = 0; var y = start
            while (x < s && y >= 0) { cells.add(y * s + x); x++; y-- }
            result.add(cells.toIntArray())
        }
        result
    }

    /**
     * 选点打分：假设在 [index] 落 [stone] 子，计算四个方向新形成的棋型总分 + 中心位置加成。
     * 使用 ±4 格窗口（不做分段），保留对双空位远距配合的感知，用于候选点排序与启发式选点。
     */
    fun scorePoint(board: IntArray, size: Int, index: Int, stone: Stone): Long {
        val x = index % size
        val y = index / size
        var score = 0L
        for (d in DIRECTIONS) {
            val sb = StringBuilder()
            for (i in 4 downTo 1) sb.append(cellChar(board, size, x - d[0] * i, y - d[1] * i, stone))
            sb.append('1') // 假设落子
            for (i in 1..4) sb.append(cellChar(board, size, x + d[0] * i, y + d[1] * i, stone))
            score += bestPatternScore(sb.toString())
        }
        // 中心加成：越靠天元分越高
        val center = (size - 1) / 2.0
        val dist = maxOf(abs(x - center), abs(y - center)) / center
        score += (30L * (1.0 - dist)).toLong()
        return score
    }

    private fun cellChar(board: IntArray, size: Int, x: Int, y: Int, stone: Stone): Char {
        if (!inBounds(x, y, size)) return '2'
        return when (board[y * size + x]) {
            0 -> '0'
            stone.id -> '1'
            else -> '2'
        }
    }

    /** 攻防综合分 = 进攻分 + 防守分 * 权重 */
    fun combinedScore(
        board: IntArray,
        size: Int,
        index: Int,
        me: Stone,
        defenseWeight: Double = 0.9,
    ): Double = scorePoint(board, size, index, me) +
        scorePoint(board, size, index, me.opponent) * defenseWeight

    /**
     * 候选点生成：所有已有棋子周边 radius 范围内的空点（大幅剪掉无意义搜索空间）。
     * 空盘时返回天元。
     */
    fun candidates(board: IntArray, size: Int, radius: Int = 2): List<Int> {
        val set = sortedSetOf<Int>()
        var hasStone = false
        for (idx in board.indices) {
            if (board[idx] == 0) continue
            hasStone = true
            val x = idx % size
            val y = idx / size
            for (dy in -radius..radius) {
                for (dx in -radius..radius) {
                    val nx = x + dx
                    val ny = y + dy
                    if (!inBounds(nx, ny, size)) continue
                    val j = ny * size + nx
                    if (board[j] == 0) set.add(j)
                }
            }
        }
        if (!hasStone) return listOf(size * size / 2)
        return set.toList()
    }

    /** 按进攻分排序的候选点（搜索内部的着法排序，配合 Alpha-Beta 提升剪枝效率） */
    fun orderedMoves(board: IntArray, size: Int, side: Stone, limit: Int): List<Int> =
        candidates(board, size, radius = 2)
            .map { it to scorePoint(board, size, it, side) }
            .sortedByDescending { it.second }
            .take(limit)
            .map { it.first }

    /**
     * 找到 [stone] 下一手能直接成五的点（用于必胜/必防检测）。
     * 优化：成五点必然与已有棋子相邻，因此只需在相邻候选点中检测
     * （约 225 格 → 实际 ~40 格，该函数是搜索每个节点的热点，提速约 5 倍）。
     */
    fun findWinningPoint(board: IntArray, size: Int, stone: Stone): Int? {
        for (idx in candidates(board, size, radius = 1)) {
            if (makesFive(board, size, idx, stone)) return idx
        }
        return null
    }

    /** 在 [index] 落子后是否立即连五 */
    fun makesFive(board: IntArray, size: Int, index: Int, stone: Stone): Boolean {
        val x = index % size
        val y = index / size
        for (d in DIRECTIONS) {
            var count = 1
            var nx = x + d[0]
            var ny = y + d[1]
            while (inBounds(nx, ny, size) && board[ny * size + nx] == stone.id) {
                count++; nx += d[0]; ny += d[1]
            }
            nx = x - d[0]
            ny = y - d[1]
            while (inBounds(nx, ny, size) && board[ny * size + nx] == stone.id) {
                count++; nx -= d[0]; ny -= d[1]
            }
            if (count >= 5) return true
        }
        return false
    }

    private fun inBounds(x: Int, y: Int, size: Int) = x in 0 until size && y in 0 until size
}
