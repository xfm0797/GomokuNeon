package com.neon.gomoku.model

/**
 * 棋子类型。棋盘内部用 Int 表示：0=空，1=黑，2=白
 */
enum class Stone(val id: Int) {
    EMPTY(0), BLACK(1), WHITE(2);

    val opponent: Stone
        get() = when (this) {
            BLACK -> WHITE
            WHITE -> BLACK
            EMPTY -> EMPTY
        }

    val displayName: String
        get() = when (this) {
            BLACK -> "黑"
            WHITE -> "白"
            EMPTY -> "空"
        }

    companion object {
        fun fromId(id: Int): Stone = entries.first { it.id == id }
    }
}

/**
 * AI 难度
 */
enum class Difficulty(val label: String, val desc: String) {
    EASY("简单", "随机 + 基础评分"),
    NORMAL("普通", "启发式评分选点"),
    HARD("困难", "Minimax + Alpha-Beta 剪枝"),
}
