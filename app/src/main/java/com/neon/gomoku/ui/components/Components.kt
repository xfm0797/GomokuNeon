package com.neon.gomoku.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.neon.gomoku.model.GameUiState
import com.neon.gomoku.model.Stone
import com.neon.gomoku.ui.theme.NeonCyan
import com.neon.gomoku.ui.theme.TextDim

/** 棋子小圆点（状态栏用） */
@Composable
fun StoneDot(stone: Stone, size: Int = 12) {
    if (stone == Stone.EMPTY) return
    Box(
        Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(
                if (stone == Stone.BLACK) {
                    Brush.radialGradient(listOf(Color(0xFF5E7096), Color(0xFF0A0E1C)))
                } else {
                    Brush.radialGradient(listOf(Color(0xFFFFFFFF), Color(0xFF9FB8D8)))
                }
            )
    )
}

/** 当前回合 / 结果 / AI 思考动效 */
@Composable
fun StatusBar(state: GameUiState) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        StoneDot(state.humanStone)
        Text("你", color = TextDim, style = MaterialTheme.typography.bodySmall)
        Text("VS", color = TextDim, style = MaterialTheme.typography.labelSmall)
        StoneDot(state.humanStone.opponent)
        Text("AI", color = TextDim, style = MaterialTheme.typography.bodySmall)

        Spacer(Modifier.width(8.dp))
        when {
            state.isGameOver -> Text(
                text = when {
                    state.isDraw -> "平局 · 棋盘已满"
                    state.winner == state.humanStone -> "🏆 你赢了！"
                    else -> "🤖 AI 获胜"
                },
                color = NeonCyan,
                style = MaterialTheme.typography.bodyMedium,
            )
            state.isAiThinking -> ThinkingIndicator()
            else -> Text(
                text = "轮到你了（${state.humanStone.displayName}子）",
                color = NeonCyan,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

/** AI 思考中：三个相位错开的呼吸圆点 */
@Composable
fun ThinkingIndicator() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        val transition = rememberInfiniteTransition(label = "thinking")
        repeat(3) { i ->
            val alpha by transition.animateFloat(
                initialValue = 0.15f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    tween(600, delayMillis = i * 200, easing = LinearEasing),
                    RepeatMode.Reverse,
                ),
                label = "dot$i",
            )
            Box(
                Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(NeonCyan.copy(alpha = alpha))
            )
            Spacer(Modifier.width(5.dp))
        }
        Spacer(Modifier.width(6.dp))
        Text("AI 思考中…", color = NeonCyan, style = MaterialTheme.typography.bodyMedium)
    }
}
