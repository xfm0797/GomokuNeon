package com.neon.gomoku.model

import com.neon.gomoku.core.GameEngine

/**
 * UI 层唯一观察的状态对象（单向数据流：UI -> ViewModel 事件，ViewModel -> UI 状态）。
 * board 使用 List<Int> 以便正确参与 data class 相等性比较，驱动 Compose 刷新。
 */
data class GameUiState(
    /** 长度 225 的一维棋盘，index = y * 15 + x */
    val board: List<Int> = List(GameEngine.BOARD_SIZE * GameEngine.BOARD_SIZE) { 0 },
    val currentTurn: Stone = Stone.BLACK,
    val humanStone: Stone = Stone.BLACK,
    val difficulty: Difficulty = Difficulty.NORMAL,
    val isGameOver: Boolean = false,
    /** null 表示平局 */
    val winner: Stone? = null,
    /** 获胜五连的棋盘下标，用于高亮与粒子特效 */
    val winningLine: List<Int> = emptyList(),
    val lastMove: Int? = null,
    val moveCount: Int = 0,
    val isAiThinking: Boolean = false,
    val canUndo: Boolean = false,
    val humanWins: Int = 0,
    val aiWins: Int = 0,
    val draws: Int = 0,
    val soundEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
) {
    /** 当前是否轮到玩家操作 */
    val isHumanTurn: Boolean
        get() = !isGameOver && !isAiThinking && currentTurn == humanStone

    val isDraw: Boolean
        get() = isGameOver && winner == null
}
