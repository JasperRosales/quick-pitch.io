package io.quickpitch.android

import android.Manifest
import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import io.quickpitch.app.App
import io.quickpitch.app.AppState
import io.quickpitch.app.PermissionGate
import io.quickpitch.app.Screen
import io.quickpitch.app.androidPlatform
import io.quickpitch.core.Theme
import kotlinx.coroutines.MainScope

/** Holds the app's state, so a pitch survives rotation and theme changes. */
class QuickPitchApplication : Application() {
    val permission = PermissionGate()
    val state by lazy { AppState(androidPlatform(this, permission, updater(this)), MainScope()) }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Handed over without a fade, because the app draws the same picture.
        installSplashScreen().setOnExitAnimationListener { it.remove() }
        super.onCreate(savedInstanceState)
        val app = application as QuickPitchApplication
        val request = registerForActivityResult(ActivityResultContracts.RequestPermission(), app.permission::answer)
        app.permission.ask = { request.launch(Manifest.permission.RECORD_AUDIO) }
        setContent {
            val settings by app.state.library.settings.collectAsState()
            val screen = app.state.screen
            val dark = screen is Screen.Stage || screen != Screen.Splash && if (settings.theme == Theme.System) isSystemInDarkTheme() else settings.theme == Theme.Dark
            // Status bar icons must follow the app, not the system. The stage is always dark and the splash always light.
            LaunchedEffect(dark) {
                val clear = android.graphics.Color.TRANSPARENT
                val style = if (dark) SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, clear)
                enableEdgeToEdge(style, style)
            }
            App(app.state)
        }
    }
}
