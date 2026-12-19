package dev.noti.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.lifecycleScope
import dev.noti.app.ui.apps.AppsScreen
import dev.noti.app.ui.history.HistoryScreen
import dev.noti.app.ui.keywords.KeywordsScreen
import dev.noti.app.ui.onboarding.OnboardingScreen
import dev.noti.app.ui.settings.SettingsScreen
import dev.noti.app.ui.theme.NotiTheme
import dev.noti.app.util.SystemSetup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            NotiTheme {
                // Hebrew UI, right to left, whatever the phone language is.
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    AppRoot()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (SystemSetup.hasNotificationAccess(this)) SystemSetup.requestRebind(this)
        val retention = notiApp.retention
        lifecycleScope.launch(Dispatchers.IO) { runCatching { retention.runIfDue() } }
    }
}

private enum class Screen { Setup, History, Apps, Keywords, Settings }

@Composable
private fun AppRoot() {
    val prefs = LocalContext.current.notiApp.prefs
    var screen by rememberSaveable { mutableStateOf(if (prefs.onboardingDone) Screen.History else Screen.Setup) }
    val toHistory = { screen = Screen.History }

    when (screen) {
        Screen.Setup -> {
            OnboardingScreen(
                onDone = {
                    prefs.onboardingDone = true
                    screen = Screen.History
                },
            )
            BackHandler(enabled = prefs.onboardingDone, onBack = toHistory)
        }
        Screen.History -> HistoryScreen(
            onOpenSetup = { screen = Screen.Setup },
            onOpenApps = { screen = Screen.Apps },
            onOpenKeywords = { screen = Screen.Keywords },
            onOpenSettings = { screen = Screen.Settings },
        )
        Screen.Apps -> {
            AppsScreen(onBack = toHistory)
            BackHandler(onBack = toHistory)
        }
        Screen.Keywords -> {
            KeywordsScreen(onBack = toHistory)
            BackHandler(onBack = toHistory)
        }
        Screen.Settings -> {
            SettingsScreen(onBack = toHistory, onOpenSetup = { screen = Screen.Setup })
            BackHandler(onBack = toHistory)
        }
    }
}
