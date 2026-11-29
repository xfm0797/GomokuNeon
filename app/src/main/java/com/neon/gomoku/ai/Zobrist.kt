package com.neon.gomoku.ai

import java.util.concurrent.ConcurrentHashMap

/**
 * Zobrist 哈希：为每个 (格子, 棋子) 分配一对 64 位随机键，
 * 局面哈希 = 所有已落子键的 XOR。落子 / 悔棋只需一次 XOR，O(1) 增量更新。
 *
 * - 固定种子：同一版本内哈希可复现，便于单元测试；
 * - 按棋盘尺寸分别缓存随机表，避免不同 size 互相干扰。
 */
object Zobrist {
    private const val SEED = 0x5DEECE66DL
    private val tables = ConcurrentHashMap<Int, Array<LongArray>>()

    /** 取 size×size 棋盘的随机键表，下标为 [cell][stoneId - 1] */
    private fun tableFor(size: Int): Array<LongArray> =
        tables.computeIfAbsent(size) { s ->
            val rnd = java.util.Random(SEED xor s.toLong())
            Array(s * s) { LongArray(2) { rnd.nextLong() } }
        }

    /** 全盘计算（仅在搜索初始化时调用一次） */
    fun hash(board: IntArray, size: Int): Long {
        val table = tableFor(size)
        var h = 0L
        for (i in board.indices) {
            val id = board[i]
            if (id != 0) h = h xor table[i][id - 1]
        }
        return h
    }

    /** 增量 XOR：落子与撤销调用同一个函数（异或两次自动抵消） */
    fun xor(hash: Long, size: Int, index: Int, stoneId: Int): Long =
        hash xor tableFor(size)[index][stoneId - 1]
}
