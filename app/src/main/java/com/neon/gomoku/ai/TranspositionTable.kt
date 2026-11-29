package com.neon.gomoku.ai

import java.util.concurrent.ConcurrentHashMap

/**
 * 置换表：以 Zobrist 哈希为键缓存已搜索节点，避免同一局面被重复搜索
 * （迭代加深逐层重搜、不同着法顺序到达同一局面时命中率很高）。
 *
 * 三态标记用于 Alpha-Beta 边界复用：
 * - EXACT：精确值，可直接返回；
 * - LOWER：下界（因 Beta 剪枝提前退出），仅当 score >= beta 时可返回；
 * - UPPER：上界（因 Alpha 剪枝提前退出），仅当 score <= alpha 时可返回。
 *
 * v1.4 分代替换：迭代加深每进入新一层推进一代。满表时不再整体清空
 * （那会丢弃上一层的全部 PV 信息），而是优先淘汰「旧代 + 浅层」条目，
 * 保留深层条目与当代结果，稳定深层命中率。
 */
class TranspositionTable(private val maxEntries: Int = 1_000_000) {

    enum class Flag { EXACT, LOWER, UPPER }

    data class Entry(
        val depth: Int,
        val score: Long,
        val flag: Flag,
        val move: Int,
        val generation: Int,
    )

    private val map = ConcurrentHashMap<Long, Entry>()
    private var generation = 0

    /** 迭代加深进入新一层时调用，推进代龄 */
    fun nextGeneration() {
        generation++
    }

    /** 只在缓存深度 >= 本次需要深度时才可复用（浅层结果不足以替代深层搜索） */
    fun get(hash: Long, depth: Int): Entry? = map[hash]?.takeIf { it.depth >= depth }

    /** 取任意深度的条目：迭代加深用它拿到上一层的最佳着法作为优先分支 */
    fun peek(hash: Long): Entry? = map[hash]

    fun put(hash: Long, depth: Int, score: Long, flag: Flag, move: Int) {
        val old = map[hash]
        if (old == null) {
            if (map.size >= maxEntries) evict()
            map[hash] = Entry(depth, score, flag, move, generation)
            return
        }
        // 同哈希替换策略：深层结果优先；同深度则新代覆盖旧代
        if (depth > old.depth || (depth == old.depth && generation >= old.generation)) {
            map[hash] = Entry(depth, score, flag, move, generation)
        }
    }

    /**
     * 满表淘汰：优先淘汰「旧代且浅层(depth<=2)」条目；
     * 仍超容量时淘汰「最旧代的最浅条目」，直到空出约 10% 空间。
     */
    private fun evict() {
        val target = maxOf(1, maxEntries * 9 / 10)
        // 第一轮：旧代浅层条目
        val oldShallow = map.entries.filter { it.value.generation < generation && it.value.depth <= 2 }
        for (entry in oldShallow) {
            if (map.size <= target) break
            map.remove(entry.key)
        }
        // 第二轮：仍满则按「代龄升序 + 深度升序」淘汰最旧最浅的条目
        if (map.size > target) {
            val victims = map.entries
                .sortedWith(compareBy<MutableMap.MutableEntry<Long, Entry>> { it.value.generation }
                    .thenBy { it.value.depth })
                .take(map.size - target)
            for (entry in victims) map.remove(entry.key)
        }
    }

    fun clear() = map.clear()

    val size: Int get() = map.size
}
