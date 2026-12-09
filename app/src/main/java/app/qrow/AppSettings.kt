package app.qrow

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/** Настройки обратной связи при сканировании (хранятся в том же файле, что и язык). */
object AppSettings {
    private const val PREFS = "settings"
    private const val KEY_SOUND = "sound"
    private const val KEY_VIBRATION = "vibration"
    private const val KEY_SKIP_DUP = "skip_duplicates"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun sound(context: Context): Boolean = prefs(context).getBoolean(KEY_SOUND, true)
    fun setSound(context: Context, on: Boolean) = prefs(context).edit().putBoolean(KEY_SOUND, on).apply()

    fun vibration(context: Context): Boolean = prefs(context).getBoolean(KEY_VIBRATION, true)
    fun setVibration(context: Context, on: Boolean) =
        prefs(context).edit().putBoolean(KEY_VIBRATION, on).apply()

    // По умолчанию выключено: повторы нужны тем, кто считает количество
    fun skipDuplicates(context: Context): Boolean = prefs(context).getBoolean(KEY_SKIP_DUP, false)
    fun setSkipDuplicates(context: Context, on: Boolean) =
        prefs(context).edit().putBoolean(KEY_SKIP_DUP, on).apply()

    /** Короткая вибрация при успешном скане. Ничего не делает, если вибромотора нет. */
    fun vibrate(context: Context) {
        val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        if (vibrator == null || !vibrator.hasVibrator()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(60, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(60)
        }
    }
}
