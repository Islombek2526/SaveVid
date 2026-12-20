package uz.avtodiag.obd

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import uz.avtodiag.obd.care.data.CarePrefs
import uz.avtodiag.obd.care.notify.ReminderNotifier
import uz.avtodiag.obd.connection.ConnectionManager
import uz.avtodiag.obd.data.settings.SettingsRepository
import uz.avtodiag.obd.ui.AvtoDiagRoot
import uz.avtodiag.obd.ui.NavRequests
import uz.avtodiag.obd.ui.RootViewModel
import uz.avtodiag.obd.ui.theme.AppTheme
import uz.avtodiag.obd.ui.theme.AvtoDiagTheme
import javax.inject.Inject

/**
 * AppCompatActivity — ilova ichida tilni almashtirish (AppCompatDelegate.setApplicationLocales)
 * Android 8+ da ishlashi uchun.
 */
@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var connection: ConnectionManager
    @Inject lateinit var carePrefs: CarePrefs

    private val rootVm: RootViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        // Ishga tushish ekrani: sozlamalar o'qilguncha (ko'pi bilan 2 soniya) turadi
        val started = SystemClock.elapsedRealtime()
        installSplashScreen().setKeepOnScreenCondition {
            rootVm.onboardingDone.value == null && SystemClock.elapsedRealtime() - started < SPLASH_MAX_MS
        }
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            connection.autoConnectIfEnabled()
            handleIntent(intent)
        }
        // Tanlangan til nusxasi: fon bildirishnomalari ham shu tilda bo'lsin (Android 12 va pastroq)
        lifecycleScope.launch {
            val tag = AppCompatDelegate.getApplicationLocales().toLanguageTags()
            if (carePrefs.current().language != tag) carePrefs.setLanguage(tag)
        }
        // Sozlamalarda yoki zaxiradan tiklashda mavzu o'zgarsa — darhol qo'llanadi
        lifecycleScope.launch {
            carePrefs.settings.map { it.theme }.distinctUntilChanged().collect { AppTheme.apply(it) }
        }
        lifecycleScope.launch {
            settings.settings.collect { s ->
                if (s.keepScreenOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
        setContent {
            AvtoDiagTheme {
                AvtoDiagRoot()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private companion object {
        const val SPLASH_MAX_MS = 2_000L
    }

    /** Bildirishnoma bosilganda: tegishli eslatma sahifasi. */
    private fun handleIntent(intent: Intent?) {
        val route = intent?.getStringExtra(ReminderNotifier.EXTRA_ROUTE)
        if (ReminderNotifier.isAllowedRoute(route)) {
            NavRequests.pending.value = route
            intent?.removeExtra(ReminderNotifier.EXTRA_ROUTE)
        }
    }
}
