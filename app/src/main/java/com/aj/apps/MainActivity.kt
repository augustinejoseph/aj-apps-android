package com.aj.apps

import android.os.Bundle
import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.activity.viewModels
import androidx.compose.runtime.*
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import com.aj.apps.shared.*
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val model: PreviewModel by viewModels()
    private var restored by mutableStateOf<Appearance?>(null)
    private var error by mutableStateOf<String?>(null)
    private var appliedAppearance: Appearance? = null
    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        val store = AppearanceStore(this)
        splash.setKeepOnScreenCondition { restored == null && error == null }
        // The first OS splash follows system; recolor the held splash before revealing content.
        splash.setOnExitAnimationListener { view ->
            val systemDark = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
            view.view.setBackgroundColor(if ((restored ?: Appearance.System).isDark(systemDark)) 0xFF20241F.toInt() else 0xFFFAF8F3.toInt())
            view.remove()
        }
        fun restore() { lifecycleScope.launch {
            error = null
            try { store.appearance.collect { value ->
                if (android.os.Build.VERSION.SDK_INT >= 31 && appliedAppearance != value) {
                    // AUTO clears the app override; the system owns the effective mode.
                    getSystemService(android.app.UiModeManager::class.java).setApplicationNightMode(when (value) {
                        Appearance.Light -> android.app.UiModeManager.MODE_NIGHT_NO
                        Appearance.Dark -> android.app.UiModeManager.MODE_NIGHT_YES
                        Appearance.System -> android.app.UiModeManager.MODE_NIGHT_AUTO
                    })
                    appliedAppearance = value
                }
                val systemDark = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
                window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(
                    if (value.isDark(systemDark)) 0xFF20241F.toInt() else 0xFFFAF8F3.toInt()
                ))
                restored = value
            } }
            catch (_: java.io.IOException) { error = "Appearance could not be restored. Retry to protect your saved preference." }
        } }
        restore()
        enableEdgeToEdge()
        setContent {
            val appearance = restored
            AJTheme(appearance ?: Appearance.System) {
                val dark = (appearance ?: Appearance.System).isDark(androidx.compose.foundation.isSystemInDarkTheme())
                SideEffect {
                    val style = if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                        else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                    enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                    window.decorView.setBackgroundColor(if (dark) 0xFF20241F.toInt() else 0xFFFAF8F3.toInt())
                }
                if (error != null) {
                    androidx.compose.material3.Surface { androidx.compose.foundation.layout.Column {
                        androidx.compose.material3.Text(error!!)
                        androidx.compose.material3.Button(onClick = { restore() }) { androidx.compose.material3.Text("Retry") }
                    } }
                } else if (appearance != null) {
                    AJApp(model, appearance, onAppearance = { value -> lifecycleScope.launch {
                        try { store.set(value) } catch (_: java.io.IOException) { error = "Could not save appearance. Retry." }
                    } })
                }
            }
        }
    }
}
