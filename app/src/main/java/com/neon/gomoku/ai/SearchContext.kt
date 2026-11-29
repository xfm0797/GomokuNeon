package com.neon.gomoku.ai

import com.neon.gomoku.model.Stone
import kotlin.math.abs

/**
 * 搜索上下文：棋盘 + Zobrist 哈希 + 逐线棋型分缓存 + 增量候选集。
 *
 * v1.2：make/unmake 只重算受影响的 4 条线，叶子评估 O(1)；
 * v1.3：新增「半径 1 / 半径 2 空点集合」的增量维护，消除搜索热点——
 *      旧实现在每个节点调用 candidates() 全盘扫描 225 格 + 每颗棋子填充 25 格，
 *      现在集合随落子/撤销 O(1) 均摊更新，候选生成与成五点检测直接读集合。
 *
 * 等价性：Evaluator.evaluateFor 逐线调用 scoreSegmentedLine 后求和；
 * 分段只在线内部进行，因此「逐线计分后求和」与「逐线段计分后求和」完全等价。
 * 本类复用 Evaluator.linesFor 与 scoreSegmentedLine，保证两种评估结果严格一致。
 */
internal class SearchContext(board0: IntArray, val size: Int) {

    val board = board0.copyOf()

    /** 当前局面 Zobrist 哈希 */
    var hash: Long = Zobrist.hash(board, size)
        private set

    private val lines = Evaluator.linesFor(size)
    private val cellLines: Array<IntArray>

    /** 每条线分别从黑方 / 白方视角计算的棋型分 */
    private val lineScoresBlack = LongArray(lines.size)
    private val lineScoresWhite = LongArray(lines.size)

    /** 黑方 / 白方全盘棋型分总和（增量维护） */
    var blackTotal = 0L
        private set
    var whiteTotal = 0L
        private set

    // ---------- 增量候选集 ----------

    /** 与任意棋子切比雪夫距离 ≤ 1 的空点：任何成五点必然在此集合中 */
    val neighbor1 = HashSet<Int>()

    /** 距离 ≤ 2 的空点：候选生成范围（与 Evaluator.candidates(radius=2) 等价） */
    val neighbor2 = HashSet<Int>()

    /** 各格周围半径 1 / 2 内的棋子计数，集合成员资格由此派生 */
    private val neighborCount1 = IntArray(size * size)
    private val neighborCount2 = IntArray(size * size)

    init {
        // 建立「格子 → 所属线索引」映射：每格最多属于 4 条线（横、竖、两条对角）
        val tmp = Array(size * size) { ArrayList<Int>(4) }
        lines.forEachIndexed { li, line ->
            for (idx in line) tmp[idx].add(li)
        }
        cellLines = Array(size * size) { idx -> tmp[idx].toIntArray() }

        // 初始全盘评估（只在构造时做一次全量扫描）
        for (li in lines.indices) recomputeLine(li)
        for (idx in board.indices) {
            if (board[idx] != Stone.EMPTY.id) addStoneToNeighborhood(idx)
        }
    }

    private fun addStoneToNeighborhood(index: Int) {
        val x = index % size
        val y = index / size
        for (dy in -2..2) {
            for (dx in -2..2) {
                if (dx == 0 && dy == 0) continue
                val nx = x + dx
                val ny = y + dy
                if (nx !in 0 until size || ny !in 0 until size) continue
                val j = ny * size + nx
                val ring = maxOf(abs(dx), abs(dy))
                neighborCount2[j]++
                if (ring == 1) neighborCount1[j]++
                if (board[j] == Stone.EMPTY.id) {
                    neighbor2.add(j)
                    if (ring == 1) neighbor1.add(j)
                }
            }
        }
    }

    private fun removeStoneFromNeighborhood(index: Int) {
        val x = index % size
        val y = index / size
        for (dy in -2..2) {
            for (dx in -2..2) {
                if (dx == 0 && dy == 0) continue
                val nx = x + dx
                val ny = y + dy
                if (nx !in 0 until size || ny !in 0 until size) continue
                val j = ny * size + nx
                val ring = maxOf(abs(dx), abs(dy))
                neighborCount2[j]--
                if (ring == 1) neighborCount1[j]--
                if (board[j] == Stone.EMPTY.id) {
                    if (neighborCount2[j] == 0) neighbor2.remove(j)
                    if (ring == 1 && neighborCount1[j] == 0) neighbor1.remove(j)
                }
            }
        }
    }

    // ---------- 落子 / 撤销 ----------

    /** 落子并同步哈希 / 棋型分 / 候选集；调用方需保证目标格为空 */
    fun makeMove(index: Int, stone: Stone) {
        check(board[index] == Stone.EMPTY.id) { "cell $index already occupied" }
        board[index] = stone.id
        hash = Zobrist.xor(hash, size, index, stone.id)
        neighbor1.remove(index)
        neighbor2.remove(index)
        addStoneToNeighborhood(index)
        for (li in cellLines[index]) recomputeLine(li)
    }

    /** 撤销落子并同步哈希 / 棋型分 / 候选集（异或自逆，无需保存旧哈希） */
    fun unmakeMove(index: Int, stone: Stone) {
        check(board[index] == stone.id) { "cell $index does not hold $stone" }
        board[index] = Stone.EMPTY.id
        hash = Zobrist.xor(hash, size, index, stone.id)
        removeStoneFromNeighborhood(index)
        if (neighborCount1[index] > 0) neighbor1.add(index)
        if (neighborCount2[index] > 0) neighbor2.add(index)
        for (li in cellLines[index]) recomputeLine(li)
    }

    // ---------- 威胁检测与候选 ----------

    /**
     * 一次遍历同时检测双方成五点（取代旧实现每节点 2 次 candidates 全盘扫描）。
     * @return 第一分量 = [side] 的成五点（命中即停：轮到它走可直接取胜）；
     *         第二分量 = 对方成五点，至多收集 2 个（用于「双四必败」判定）
     */
    fun scanThreats(side: Stone): Pair<Int?, List<Int>> {
        val opp = side.opponent
        var mine: Int? = null
        val theirs = ArrayList<Int>(2)
        for (idx in neighbor1) {
            if (mine == null && Evaluator.makesFive(board, size, idx, side)) {
                mine = idx
                break
            }
            if (theirs.size < 2 && Evaluator.makesFive(board, size, idx, opp)) {
                theirs.add(idx)
            }
        }
        return mine to theirs
    }

    /** 半径 2 候选空点，增量维护，O(1) 获取 */
    fun candidatesFor(): Set<Int> = neighbor2

    /** 与 Evaluator.evaluateFor 完全等价的 O(1) 版本 */
    fun evaluateFor(side: Stone): Long = when (side) {
        Stone.BLACK -> blackTotal - whiteTotal * 105L / 100L
        Stone.WHITE -> whiteTotal - blackTotal * 105L / 100L
        Stone.EMPTY -> 0L
    }

    // ---------- 逐线增量评估 ----------

    /** 重建第 [li] 条线在双方视角下的字符串与分数，并同步到总分 */
    private fun recomputeLine(li: Int) {
        val line = lines[li]
        val sbBlack = StringBuilder(line.size + 2)
        val sbWhite = StringBuilder(line.size + 2)
        sbBlack.append('2')
        sbWhite.append('2')
        for (idx in line) {
            when (board[idx]) {
                0 -> {
                    sbBlack.append('0')
                    sbWhite.append('0')
                }
                Stone.BLACK.id -> {
                    sbBlack.append('1')
                    sbWhite.append('2')
                }
                else -> {
                    sbBlack.append('2')
                    sbWhite.append('1')
                }
            }
        }
        sbBlack.append('2')
        sbWhite.append('2')
        val newBlack = Evaluator.scoreSegmentedLine(sbBlack.toString())
        val newWhite = Evaluator.scoreSegmentedLine(sbWhite.toString())
        blackTotal += newBlack - lineScoresBlack[li]
        whiteTotal += newWhite - lineScoresWhite[li]
        lineScoresBlack[li] = newBlack
        lineScoresWhite[li] = newWhite
    }
}
