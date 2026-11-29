package com.neon.gomoku.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.neon.gomoku.audio.SoundManager
import com.neon.gomoku.haptics.Haptics
import com.neon.gomoku.model.Difficulty
import com.neon.gomoku.model.GameUiState
import com.neon.gomoku.model.Stone
import com.neon.gomoku.ui.board.GomokuBoard
import com.neon.gomoku.ui.components.StatusBar
import com.neon.gomoku.ui.theme.NeonCyan
import com.neon.gomoku.ui.theme.NeonPurple
import com.neon.gomoku.ui.theme.TextDim
import com.neon.gomoku.viewmodel.GameViewModel

/**
 * 主界面：竖屏（标题/状态/棋盘/设置/操作）与横屏（左棋盘 + 右面板）自适应。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GameScreen(viewModel: GameViewModel = viewModel()) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val sound = remember { SoundManager(context) }
    val haptics = remember { Haptics(context) }
    DisposableEffect(Unit) { onDispose { sound.release() } }

    // 落子反馈（跳过终局那手，由胜利反馈接管）
    LaunchedEffect(state.moveCount) {
        if (state.moveCount > 0 && !state.isGameOver) {
            if (state.soundEnabled) sound.playStone()
            if (state.hapticsEnabled) haptics.stoneTap()
        }
    }
    // 终局反馈
    LaunchedEffect(state.isGameOver) {
        if (state.isGameOver) {
            if (state.soundEnabled) sound.playWin()
            if (state.hapticsEnabled) haptics.win()
        }
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF05060F), Color(0xFF0A1030), Color(0xFF150A2E))
                )
            )
    ) {
        val landscape = maxWidth > maxHeight
        if (landscape) {
            // 横屏：左棋盘 + 右面板
            Row(
                Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .weight(1.15f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.Center,
                ) {
                    GomokuBoard(state, viewModel::onCellTapped, Modifier.aspectRatio(1f))
                }
                Spacer(Modifier.width(16.dp))
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    TitleHeader(state)
                    Spacer(Modifier.height(14.dp))
                    StatusBar(state)
                    Spacer(Modifier.height(14.dp))
                    SettingsPanel(state, viewModel)
                    Spacer(Modifier.height(18.dp))
                    ActionBar(state, viewModel)
                }
            }
        } else {
            // 竖屏：纵向布局
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                TitleHeader(state)
                Spacer(Modifier.height(6.dp))
                StatusBar(state)
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    GomokuBoard(state, viewModel::onCellTapped, Modifier.aspectRatio(1f))
                }
                SettingsPanel(state, viewModel)
                Spacer(Modifier.height(8.dp))
                ActionBar(state, viewModel)
            }
        }

        if (state.isGameOver) ResultDialog(state, viewModel)
    }
}

@Composable
private fun TitleHeader(state: GameUiState) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            "⚡ 霓虹五子棋",
            color = NeonCyan,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        Text(
            "NEON GOMOKU · 人机对战",
            color = TextDim,
            style = MaterialTheme.typography.labelSmall,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "战绩  你 ${state.humanWins} : ${state.aiWins} AI" +
                if (state.draws > 0) "（平 ${state.draws}）" else "",
            color = TextDim,
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsPanel(state: GameUiState, viewModel: GameViewModel) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // 难度
        Difficulty.entries.forEach { d ->
            FilterChip(
                selected = state.difficulty == d,
                onClick = { viewModel.setDifficulty(d) },
                label = { Text(d.label) },
                colors = chipColors(),
            )
        }
        // 先后手（切换即重开）
        FilterChip(
            selected = state.humanStone == Stone.BLACK,
            onClick = { viewModel.setHumanFirst(true) },
            label = { Text("执黑先行") },
            colors = chipColors(),
        )
        FilterChip(
            selected = state.humanStone == Stone.WHITE,
            onClick = { viewModel.setHumanFirst(false) },
            label = { Text("执白后行") },
            colors = chipColors(),
        )
        // 音效 / 震动开关
        FilterChip(
            selected = state.soundEnabled,
            onClick = viewModel::toggleSound,
            label = { Text(if (state.soundEnabled) "🔊 音效开" else "🔇 音效关") },
            colors = chipColors(),
        )
        FilterChip(
            selected = state.hapticsEnabled,
            onClick = viewModel::toggleHaptics,
            label = { Text(if (state.hapticsEnabled) "📳 震动开" else "📳 震动关") },
            colors = chipColors(),
        )
    }
}

// FilterChipDefaults.filterChipColors 在 material3 1.2.x 没有 borderColor 参数，
// 边框保持组件默认样式（此前误写 borderColor 会直接编译失败）
@Composable
private fun chipColors() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = NeonCyan.copy(alpha = 0.18f),
    selectedLabelColor = NeonCyan,
    labelColor = TextDim,
)

@Composable
private fun ActionBar(state: GameUiState, viewModel: GameViewModel) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(
            onClick = viewModel::undo,
            enabled = state.canUndo,
            colors = ButtonDefaults.buttonColors(
                containerColor = NeonPurple.copy(alpha = 0.85f),
                contentColor = Color.White,
                disabledContainerColor = Color(0xFF232845),
                disabledContentColor = Color(0xFF6B7299),
            ),
        ) { Text("悔棋") }

        OutlinedButton(
            onClick = viewModel::restart,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonCyan),
        ) { Text("重新开始") }
    }
}

@Composable
private fun ResultDialog(state: GameUiState, viewModel: GameViewModel) {
    val humanWon = state.winner == state.humanStone
    AlertDialog(
        onDismissRequest = { /* 必须点按钮，防误触关闭 */ },
        title = {
            Text(
                when {
                    state.isDraw -> "⚖️ 平局"
                    humanWon -> "🏆 你赢了！"
                    else -> "🤖 AI 获胜"
                },
                color = if (humanWon) Color(0xFFFFD54F) else NeonCyan,
            )
        },
        text = {
            Text(
                when {
                    state.isDraw -> "棋盘已满，势均力敌。"
                    humanWon -> "漂亮的五连！要不要换个难度挑战一下？"
                    else -> "AI 率先连成五子，再接再厉！"
                }
            )
        },
        confirmButton = {
            TextButton(onClick = viewModel::restart) { Text("再来一局") }
        },
        dismissButton = {
            TextButton(
                onClick = { viewModel.setHumanFirst(state.humanStone == Stone.WHITE) }
            ) { Text("交换先后手重开") }
        },
        containerColor = Color(0xFF10162E),
    )
}
