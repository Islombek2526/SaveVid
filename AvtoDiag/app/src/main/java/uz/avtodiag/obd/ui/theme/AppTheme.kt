package uz.avtodiag.obd.ui.theme

import androidx.appcompat.app.AppCompatDelegate
import uz.avtodiag.obd.care.data.ThemeMode

/** Ilova mavzusi: AppCompat tun rejimi orqali — tizim panellari va dialoglar ham shu mavzuda chiqadi. */
object AppTheme {
    fun nightMode(t: ThemeMode): Int = when (t) {
        ThemeMode.SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        ThemeMode.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
        ThemeMode.DARK -> AppCompatDelegate.MODE_NIGHT_YES
    }

    /** Faqat asosiy oqimda chaqiriladi; qiymat o'zgarmasa hech narsa qilmaydi. */
    fun apply(t: ThemeMode) {
        val mode = nightMode(t)
        if (AppCompatDelegate.getDefaultNightMode() != mode) AppCompatDelegate.setDefaultNightMode(mode)
    }
}
