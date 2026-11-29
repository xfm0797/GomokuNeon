package com.neon.gomoku.ai

import com.neon.gomoku.model.Difficulty
import com.neon.gomoku.model.Stone

/**
 * AI 引擎统一接口。所有实现均为纯计算、无 UI 依赖，
 * 由 ViewModel 在后台协程（Dispatchers.Default）中调用。
 */
interface AiEngine {
    /**
     * @param board 长度 size*size 的一维棋盘（0 空 / 1 黑 / 2 白），实现内部不应修改调用方的数组
     * @param size  棋盘边长
     * @param me    AI 执子
     * @return 落子的棋盘下标；棋盘已满时返回 -1
     */
    suspend fun selectMove(board: IntArray, size: Int, me: Stone): Int

    companion object {
        fun forDifficulty(difficulty: Difficulty): AiEngine = when (difficulty) {
            Difficulty.EASY -> EasyAi()
            Difficulty.NORMAL -> NormalAi()
            Difficulty.HARD -> HardAi()
        }
    }
}
