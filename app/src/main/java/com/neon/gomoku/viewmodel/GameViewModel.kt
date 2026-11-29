package com.neon.gomoku.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.neon.gomoku.ai.AiEngine
import com.neon.gomoku.core.GameEngine
import com.neon.gomoku.model.Difficulty
import com.neon.gomoku.model.GameUiState
import com.neon.gomoku.model.Stone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 游戏 ViewModel：持有棋局引擎与 UI 状态，AI 计算全部在 Dispatchers.Default 后台执行。
 */
class GameViewModel : ViewModel() {

    private val engine = GameEngine()

    private val _uiState = MutableStateFlow(GameUiState())
    val uiState: StateFlow<GameUiState> = _uiState.asStateFlow()

    private var aiJob: Job? = null

    // ---------- 玩家操作 ----------

    /** 玩家点击棋盘交叉点 */
    fun onCellTapped(index: Int) {
        val s = _uiState.value
        if (!s.isHumanTurn) return
        if (index !in s.board.indices || s.board[index] != Stone.EMPTY.id) return

        applyMove(index, s.humanStone)
        maybeStartAi()
    }

    /** 悔棋：撤销「AI 一手 + 玩家一手」；AI 思考中则只撤销玩家刚下的一手并取消计算 */
    fun undo() {
        val s = _uiState.value
        if (s.isGameOver) return
        if (!s.isAiThinking && engine.moveHistory.size < 2) return

        aiJob?.cancel()
        val steps = if (s.isAiThinking) 1 else 2
        repeat(steps) { engine.undoLast() }

        val turn = parityTurn()
        _uiState.update {
            it.copy(
                board = engine.cells.toList(),
                moveCount = engine.moveHistory.size,
                lastMove = engine.moveHistory.lastOrNull(),
                currentTurn = turn,
                isGameOver = false,
                winner = null,
                winningLine = emptyList(),
                isAiThinking = false,
            )
        }
        refreshCanUndo()
        // 若执白且局面只剩 AI 先手，需要让 AI 重新落子
        if (_uiState.value.currentTurn != _uiState.value.humanStone) maybeStartAi()
    }

    /** 重新开始（保留难度、先后手、战绩与开关设置） */
    fun restart() {
        aiJob?.cancel()
        engine.reset()
        _uiState.update {
            it.copy(
                board = engine.cells.toList(),
                moveCount = 0,
                lastMove = null,
                currentTurn = Stone.BLACK,
                isGameOver = false,
                winner = null,
                winningLine = emptyList(),
                isAiThinking = false,
            )
        }
        refreshCanUndo()
        if (_uiState.value.humanStone == Stone.WHITE) maybeStartAi()
    }

    fun setDifficulty(difficulty: Difficulty) {
        _uiState.update { it.copy(difficulty = difficulty) }
    }

    /** 切换先后手并重开一局 */
    fun setHumanFirst(first: Boolean) {
        _uiState.update { it.copy(humanStone = if (first) Stone.BLACK else Stone.WHITE) }
        restart()
    }

    fun toggleSound() = _uiState.update { it.copy(soundEnabled = !it.soundEnabled) }
    fun toggleHaptics() = _uiState.update { it.copy(hapticsEnabled = !it.hapticsEnabled) }

    // ---------- 内部逻辑 ----------

    private fun applyMove(index: Int, stone: Stone) {
        engine.place(index, stone)
        val winLine = engine.winningLineFrom(index, stone)
        val full = engine.isFull()

        _uiState.update {
            it.copy(
                board = engine.cells.toList(),
                moveCount = engine.moveHistory.size,
                lastMove = index,
                currentTurn = stone.opponent,
                isGameOver = winLine != null || full,
                winner = winLine?.let { stone },
                winningLine = winLine ?: emptyList(),
            )
        }

        if (winLine != null || full) {
            _uiState.update {
                val winner = it.winner
                it.copy(
                    isAiThinking = false,
                    humanWins = if (winner == it.humanStone) it.humanWins + 1 else it.humanWins,
                    aiWins = if (winner != null && winner != it.humanStone) it.aiWins + 1 else it.aiWins,
                    draws = if (winner == null) it.draws + 1 else it.draws,
                )
            }
        } else {
            refreshCanUndo()
        }
    }

    /** 当前轮到 AI 时，在后台协程启动 AI 计算，绝不阻塞主线程 */
    private fun maybeStartAi() {
        val s = _uiState.value
        if (s.isGameOver || s.currentTurn == s.humanStone) return

        _uiState.update { it.copy(isAiThinking = true, canUndo = false) }
        aiJob = viewModelScope.launch(Dispatchers.Default) {
            // 稍作延迟：让「AI 思考中」动效可感知，也模拟思考节奏
            delay(400)
            val move = AiEngine.forDifficulty(s.difficulty)
                .selectMove(engine.cells.copyOf(), GameEngine.BOARD_SIZE, s.currentTurn)
            withContext(Dispatchers.Main) { finishAiMove(move) }
        }
    }

    private fun finishAiMove(move: Int) {
        if (move < 0) {
            // 无处可落：判平局
            _uiState.update {
                it.copy(isGameOver = true, isAiThinking = false, draws = it.draws + 1)
            }
            return
        }
        applyMove(move, _uiState.value.currentTurn)
        _uiState.update { it.copy(isAiThinking = false) }
        refreshCanUndo()
    }

    private fun refreshCanUndo() {
        _uiState.update {
            it.copy(
                canUndo = engine.moveHistory.size >= 2 &&
                    !it.isAiThinking && !it.isGameOver
            )
        }
    }

    private fun parityTurn(): Stone =
        if (engine.moveHistory.size % 2 == 0) Stone.BLACK else Stone.WHITE
}
