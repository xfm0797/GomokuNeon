package com.neon.gomoku.haptics

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log

/**
 * 震动反馈：API 26+ 使用 VibrationEffect，与本项目 minSdk 匹配，无需运行时判断。
 */
class Haptics(context: Context) {

    private val vibrator: Vibrator? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? android.os.VibratorManager)
                ?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Vibrator::class.java)
        }
    } catch (e: Exception) {
        Log.w(TAG, "Vibrator 获取失败", e)
        null
    }

    /** 落子：轻点一下 */
    fun stoneTap() = vibrate(VibrationEffect.createOneShot(18, 120))

    /** 胜利：三段渐强波形 */
    fun win() = vibrate(VibrationEffect.createWaveform(longArrayOf(0, 50, 60, 50, 60, 140), -1))

    private fun vibrate(effect: VibrationEffect) {
        try {
            vibrator?.vibrate(effect)
        } catch (e: Exception) {
            Log.w(TAG, "震动执行失败", e)
        }
    }

    private companion object {
        const val TAG = "Haptics"
    }
}
