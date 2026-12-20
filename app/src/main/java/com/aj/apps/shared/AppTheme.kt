package com.aj.apps.shared

import android.app.UiModeManager
import android.graphics.Color
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aj.apps.shared.LoadingState
import com.aj.apps.shared.*
import kotlinx.coroutines.flow.catch

@Composable
fun AppTheme(content: @Composable (Appearance) -> Unit) {
    val context = LocalContext.current
    val view = androidx.compose.ui.platform.LocalView.current
    val activity = context as? ComponentActivity
    var attempt by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    var applied by remember { mutableStateOf<Appearance?>(null) }
    val appearanceFlow = remember(attempt) {
        AppearanceStore(context).appearance.catch { error = "Your appearance preference could not be loaded." }
    }
    val appearance by appearanceFlow.collectAsStateWithLifecycle<Appearance?>(initialValue = null)
    val mode = appearance ?: Appearance.System
    val dark = mode.isDark(isSystemInDarkTheme())
    SideEffect {
        if (appearance != null && applied != mode && Build.VERSION.SDK_INT >= 31) {
            context.getSystemService(UiModeManager::class.java).setApplicationNightMode(when (mode) {
                Appearance.System -> UiModeManager.MODE_NIGHT_AUTO
                Appearance.Light -> UiModeManager.MODE_NIGHT_NO
                Appearance.Dark -> UiModeManager.MODE_NIGHT_YES
            })
            applied = mode
        }
        activity?.enableEdgeToEdge(statusBarStyle = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT))
    }
    AJTheme(mode) {
        Surface(Modifier.fillMaxSize().appActionHaptics(view)) {
            when {
                error != null -> Column(Modifier.safeDrawingPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(error!!)
                    Button(onClick = { error = null; attempt++ }) { Text("Retry") }
                }
                appearance == null -> Box(Modifier.safeDrawingPadding(), contentAlignment = Alignment.Center) { LoadingState("Opening apps…") }
                else -> content(mode)
            }
        }
    }
}
