package com.neon.gomoku.core

import com.neon.gomoku.model.Stone

/**
 * 棋局引擎：只负责规则（落子、连五判定、悔棋），不感知 UI 与 AI。
 */
class GameEngine(private val size: Int = BOARD_SIZE) {

    var cells = IntArray(size * size)
        private set

    /** 落子历史（棋盘下标），悔棋/重建局面的事实来源 */
    val moveHistory = mutableListOf<Int>()
    val stoneHistory = mutableListOf<Stone>()

    fun reset() {
        cells = IntArray(size * size)
        moveHistory.clear()
        stoneHistory.clear()
    }

    /** 在指定下标落子，返回是否成功 */
    fun place(index: Int, stone: Stone): Boolean {
        if (index !in cells.indices || cells[index] != Stone.EMPTY.id) return false
        cells[index] = stone.id
        moveHistory.add(index)
        stoneHistory.add(stone)
        return true
    }

    /** 撤销最后一手，返回被撤销的下标 */
    fun undoLast(): Int? {
        val index = moveHistory.removeLastOrNull() ?: return null
        cells[index] = Stone.EMPTY.id
        stoneHistory.removeLastOrNull()
        return index
    }

    /**
     * 以 [index] 为中心检测 [stone] 是否连成五子。
     * @return 获胜棋子下标列表（>= 5 个），未成五返回 null
     */
    fun winningLineFrom(index: Int, stone: Stone): List<Int>? {
        val x = index % size
        val y = index / size
        for (d in DIRECTIONS) {
            val line = mutableListOf(index)
            for (sign in listOf(1, -1)) {
                var nx = x + d.first * sign
                var ny = y + d.second * sign
                while (nx in 0 until size && ny in 0 until size && cells[ny * size + nx] == stone.id) {
                    line.add(ny * size + nx)
                    nx += d.first * sign
                    ny += d.second * sign
                }
            }
            if (line.size >= 5) return line.sorted()
        }
        return null
    }

    fun isFull(): Boolean = cells.none { it == Stone.EMPTY.id }

    companion object {
        const val BOARD_SIZE = 15
        val DIRECTIONS = listOf(1 to 0, 0 to 1, 1 to 1, 1 to -1)
    }
}
