package com.neon.gomoku.ui.effects

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.IntSize
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.neon.gomoku.core.GameEngine
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * 胜利粒子特效：从连五的每颗棋子上迸发彩色粒子（重力下坠 + 拖尾淡出）。
 * 通过 [trigger]（moveCount）重放。
 */
data class Particle(
    val x: Float,
    val y: Float,
    val vx: Float,
    val vy: Float,
    val color: Color,
    val radius: Float,
    val decay: Float,
    val life: Float = 1f,
) {
    /** dt 秒后新状态，生命耗尽返回 null */
    fun step(dt: Float): Particle? {
        val newLife = life - decay * dt
        if (newLife <= 0f) return null
        return copy(
            x = x + vx * dt,
            y = y + vy * dt,
            vy = vy + GRAVITY * dt,
            vx = vx * (1f - DRAG * dt),
            life = newLife,
        )
    }

    companion object {
        const val GRAVITY = 520f
        const val DRAG = 0.6f
    }
}

private val PARTICLE_COLORS = listOf(
    Color(0xFF00E5FF), Color(0xFFFF4D9E), Color(0xFFFFFFFF), Color(0xFFFFD54F)
)

@Composable
fun ParticleLayer(
    boardPx: IntSize,
    winningLine: List<Int>,
    trigger: Int,
    modifier: Modifier = Modifier,
) {
    // key 中带上 boardPx：旋转屏幕后（尺寸重置为 0 再变大）粒子会重新生成
    var particles by remember(trigger, boardPx) {
        mutableStateOf(spawnParticles(boardPx, winningLine))
    }

    LaunchedEffect(trigger, boardPx) {
        if (particles.isEmpty()) return@LaunchedEffect
        var lastFrame = withFrameNanos { it }
        var elapsed = 0f
        while (particles.isNotEmpty() && elapsed < MAX_DURATION_S) {
            withFrameNanos { now ->
                val dt = ((now - lastFrame) / 1_000_000_000f).coerceIn(0f, 0.05f)
                lastFrame = now
                elapsed += dt
                particles = particles.mapNotNull { it.step(dt) }
            }
        }
        particles = emptyList()
    }

    Canvas(modifier) {
        particles.forEach { p ->
            drawCircle(
                color = p.color.copy(alpha = p.life.coerceIn(0f, 1f)),
                radius = p.radius,
                center = Offset(p.x, p.y),
            )
        }
    }
}

private fun spawnParticles(boardPx: IntSize, winningLine: List<Int>): List<Particle> {
    if (boardPx == IntSize.Zero || winningLine.isEmpty()) return emptyList()
    val cell = boardPx.width.toFloat() / GameEngine.BOARD_SIZE
    val margin = cell / 2f
    val particles = mutableListOf<Particle>()
    winningLine.forEach { idx ->
        val cx = margin + (idx % GameEngine.BOARD_SIZE) * cell
        val cy = margin + (idx / GameEngine.BOARD_SIZE) * cell
        repeat(PER_CELL_COUNT) {
            val angle = Random.nextFloat() * 2f * PI.toFloat()
            val speed = Random.nextFloat() * 260f + 60f
            particles += Particle(
                x = cx + Random.nextFloat() * 8f - 4f,
                y = cy + Random.nextFloat() * 8f - 4f,
                vx = cos(angle) * speed,
                vy = sin(angle) * speed - 120f, // 略向上抛
                color = PARTICLE_COLORS.random(),
                radius = Random.nextFloat() * 4f + 2f,
                decay = Random.nextFloat() * 0.5f + 0.45f,
            )
        }
    }
    return particles
}

private const val PER_CELL_COUNT = 14
private const val MAX_DURATION_S = 3f
