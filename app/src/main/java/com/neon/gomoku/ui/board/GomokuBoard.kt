package com.neon.gomoku.ui.board

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.IntSize
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import com.neon.gomoku.core.GameEngine
import com.neon.gomoku.model.GameUiState
import com.neon.gomoku.model.Stone
import com.neon.gomoku.ui.effects.ParticleLayer
import com.neon.gomoku.ui.theme.NeonCyan
import com.neon.gomoku.ui.theme.NeonPink
import com.neon.gomoku.ui.theme.NeonPurple
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * 发光棋盘 Canvas：
 * - 深色径向渐变底 + 霓虹边框 + 三层描边模拟辉光网格
 * - 棋子径向渐变高光；最新一手带「缩放落下 + 光晕扩散」动画与呼吸环
 * - 胜利五连：金色高亮 + 发光连线 + 粒子特效
 * - 点击吸附最近交叉点（0.48 * 格距以内），仅在玩家回合响应
 */
@Composable
fun GomokuBoard(
    state: GameUiState,
    onCellTap: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val boardSize = GameEngine.BOARD_SIZE

    // 呼吸脉冲（最后一手光圈 & 胜利棋子光环）
    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing)),
        label = "pulseValue",
    )

    // 最新一手的落下动画：0 -> 1（缩放 + 光晕扩散共用该进度）
    val dropAnim = remember { Animatable(1f) }
    LaunchedEffect(state.moveCount) {
        if (state.lastMove != null) {
            dropAnim.snapTo(0f)
            dropAnim.animateTo(1f, tween(300, easing = FastOutSlowInEasing))
        }
    }

    // 避免闭包捕获过期状态
    val currentState by rememberUpdatedState(state)
    val tapCallback by rememberUpdatedState(onCellTap)
    var boxSize by remember { mutableStateOf(IntSize.Zero) }

    Box(
        modifier = modifier
            .onSizeChanged { boxSize = it }
            .clip(RoundedCornerShape(24.dp))
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    if (!currentState.isHumanTurn) return@detectTapGestures
                    val w = size.width.toFloat()
                    val cell = w / boardSize
                    val margin = cell / 2f
                    val gx = ((offset.x - margin) / cell).roundToInt()
                    val gy = ((offset.y - margin) / cell).roundToInt()
                    if (gx !in 0 until boardSize || gy !in 0 until boardSize) {
                        return@detectTapGestures
                    }
                    val px = margin + gx * cell
                    val py = margin + gy * cell
                    if (hypot(offset.x - px, offset.y - py) <= cell * 0.48f) {
                        tapCallback(gy * boardSize + gx)
                    }
                }
            }
    ) {
        Canvas(Modifier.matchParentSize()) {
            val cell = size.width / boardSize
            val margin = cell / 2f
            fun px(i: Int) = margin + (i % boardSize) * cell
            fun py(i: Int) = margin + (i / boardSize) * cell
            val corner = CornerRadius(24.dp.toPx())

            // 1) 棋盘底：径向渐变
            drawRoundRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF16203F), Color(0xFF0A0E22), Color(0xFF060814)),
                    center = Offset(size.width / 2f, size.height / 2f),
                    radius = size.width * 0.75f,
                ),
                cornerRadius = corner,
            )

            // 2) 霓虹边框（宽晕 + 亮线双层）
            val borderBrush = Brush.linearGradient(listOf(NeonCyan, NeonPurple, NeonPink))
            drawRoundRect(
                brush = borderBrush, style = Stroke(width = 8f),
                cornerRadius = corner, alpha = 0.15f,
            )
            drawRoundRect(
                brush = borderBrush, style = Stroke(width = 2.5f),
                cornerRadius = corner, alpha = 0.9f,
            )

            // 3) 发光网格线：粗淡 / 中半透 / 细亮三层叠加模拟辉光
            val edge = margin + (boardSize - 1) * cell
            for (i in 0 until boardSize) {
                val p = margin + i * cell
                listOf(6f to 0.05f, 2.5f to 0.10f, 1.2f to 0.35f).forEach { (width, alpha) ->
                    drawLine(
                        NeonCyan.copy(alpha = alpha),
                        Offset(p, margin), Offset(p, edge), strokeWidth = width,
                    )
                    drawLine(
                        NeonCyan.copy(alpha = alpha),
                        Offset(margin, p), Offset(edge, p), strokeWidth = width,
                    )
                }
            }

            // 4) 星位（四个星 + 天元）
            listOf(3 to 3, 11 to 3, 3 to 11, 11 to 11, 7 to 7).forEach { (sx, sy) ->
                drawCircle(
                    NeonCyan.copy(alpha = 0.65f),
                    radius = cell * 0.08f,
                    center = Offset(px(sx), py(sy)),
                )
            }

            // 5) 棋子
            state.board.forEachIndexed { idx, value ->
                if (value == Stone.EMPTY.id) return@forEachIndexed
                val center = Offset(px(idx), py(idx))
                val isLast = idx == state.lastMove
                val isNew = isLast && dropAnim.value < 1f
                val grow = if (isNew) 0.35f + 0.65f * dropAnim.value else 1f
                val r = cell * 0.42f * grow

                // 投影
                drawCircle(
                    Color.Black.copy(alpha = 0.45f), radius = r,
                    center = Offset(center.x + 2f, center.y + 3f),
                )
                // 主体（径向渐变高光）
                drawCircle(brush = stoneBrush(value, center, r), radius = r, center = center)
                // 描边
                drawCircle(
                    color = if (value == Stone.BLACK.id) {
                        Color.White.copy(alpha = 0.18f)
                    } else {
                        Color.Black.copy(alpha = 0.25f)
                    },
                    radius = r, center = center, style = Stroke(width = 1.5f),
                )
                if (isLast) {
                    // 落子光晕扩散：半径变大、透明度衰减
                    val t = dropAnim.value
                    drawCircle(
                        NeonCyan.copy(alpha = (1f - t) * 0.6f),
                        radius = r * (1f + 1.6f * (1f - t)),
                        center = center,
                    )
                    // 呼吸环
                    drawCircle(
                        NeonCyan.copy(alpha = 0.35f + 0.35f * (1f - pulse)),
                        radius = r * (1.12f + 0.18f * pulse),
                        center = center, style = Stroke(width = 2f),
                    )
                }
            }

            // 6) 胜利五连：高亮棋子 + 发光连线
            if (state.winningLine.isNotEmpty()) {
                val sorted = state.winningLine.sorted()
                val start = Offset(px(sorted.first()), py(sorted.first()))
                val end = Offset(px(sorted.last()), py(sorted.last()))
                val winBrush = Brush.linearGradient(listOf(NeonCyan, NeonPink))

                listOf(14f to 0.15f, 7f to 0.35f, 3f to 0.95f).forEach { (width, alpha) ->
                    drawLine(
                        brush = winBrush, start = start, end = end,
                        strokeWidth = width, cap = StrokeCap.Round, alpha = alpha,
                    )
                }
                state.winningLine.forEach { idx ->
                    val center = Offset(px(idx), py(idx))
                    val r = cell * 0.42f
                    drawCircle(
                        Color.Black.copy(alpha = 0.4f), radius = r,
                        center = Offset(center.x + 2f, center.y + 3f),
                    )
                    drawCircle(
                        brush = stoneBrush(state.board[idx], center, r),
                        radius = r, center = center,
                    )
                    drawCircle(
                        brush = winBrush,
                        radius = r * (1.05f + 0.12f * pulse),
                        center = center, style = Stroke(width = 3f),
                    )
                }
            }
        }

        // 7) 胜利粒子特效层
        if (state.winningLine.isNotEmpty()) {
            ParticleLayer(
                boardPx = boxSize,
                winningLine = state.winningLine,
                trigger = state.moveCount,
                modifier = Modifier.matchParentSize(),
            )
        }
    }
}

/** 黑子/白子的径向渐变（左上高光） */
private fun stoneBrush(stoneValue: Int, center: Offset, radius: Float): Brush {
    val highlight = Offset(center.x - radius * 0.3f, center.y - radius * 0.35f)
    return if (stoneValue == Stone.BLACK.id) {
        Brush.radialGradient(
            listOf(Color(0xFF5E7096), Color(0xFF10152B), Color(0xFF04060F)),
            center = highlight, radius = radius * 1.8f,
        )
    } else {
        Brush.radialGradient(
            listOf(Color(0xFFFFFFFF), Color(0xFFD6E6FA), Color(0xFF93B3DC)),
            center = highlight, radius = radius * 1.8f,
        )
    }
}
