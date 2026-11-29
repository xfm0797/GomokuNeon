package com.neon.gomoku.audio

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.util.Log

/**
 * 音效管理器：使用 ToneGenerator 生成系统提示音，零资源依赖、开箱即用。
 * 如需自定义音效，可替换为 SoundPool + res/raw 目录下的 .ogg 资源（接口保持不变）。
 */
class SoundManager(@Suppress("unused") private val context: Context) {

    private var toneGenerator: ToneGenerator? = try {
        ToneGenerator(AudioManager.STREAM_MUSIC, VOLUME)
    } catch (e: Exception) {
        Log.w(TAG, "ToneGenerator 初始化失败", e)
        null
    }

    /** 落子：短促“嗒”声 */
    fun playStone() = beep(ToneGenerator.TONE_PROP_BEEP, STONE_MS)

    /** 胜利/终局：上行双音 */
    fun playWin() = beep(ToneGenerator.TONE_PROP_ACK, WIN_MS)

    /** 按钮点击 */
    fun playButton() = beep(ToneGenerator.TONE_PROP_BEEP, BUTTON_MS)

    private fun beep(tone: Int, durationMs: Int) {
        try {
            toneGenerator?.startTone(tone, durationMs)
        } catch (e: Exception) {
            Log.w(TAG, "播放提示音失败", e)
        }
    }

    fun release() {
        try {
            toneGenerator?.release()
        } catch (_: Exception) {
        }
        toneGenerator = null
    }

    private companion object {
        const val TAG = "SoundManager"
        const val VOLUME = 80
        const val STONE_MS = 80
        const val WIN_MS = 400
        const val BUTTON_MS = 60
    }
}
