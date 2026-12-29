package io.github.aarongunasingh.renewleaf

import android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_WEAK
import android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import android.hardware.biometrics.BiometricPrompt
import android.app.KeyguardManager
import android.os.Bundle
import android.os.CancellationSignal
import android.view.ViewTreeObserver
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import io.github.aarongunasingh.renewleaf.data.Appearance
import io.github.aarongunasingh.renewleaf.notify.Reminders
import io.github.aarongunasingh.renewleaf.ui.AppRoot
import io.github.aarongunasingh.renewleaf.ui.RenewleafTheme
import io.github.aarongunasingh.renewleaf.ui.GlyphIcon
import io.github.aarongunasingh.renewleaf.ui.Glyphs
import io.github.aarongunasingh.renewleaf.ui.LocalBrands
import io.github.aarongunasingh.renewleaf.ui.LocalPalette
import io.github.aarongunasingh.renewleaf.ui.LocalSecure
import io.github.aarongunasingh.renewleaf.ui.PrimaryButton
import io.github.aarongunasingh.renewleaf.ui.Type
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val model: MainViewModel by viewModels()
    private var locked by mutableStateOf(false)
    private var asking = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as App
        locked = app.prefs.settings.value.appLock
        if (savedInstanceState == null) debugLaunch(intent, model)
        Reminders.restore(this, app.prefs.settings.value.reminders)
        // Midnight, or a new time zone, can pass while the app is on screen.
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { model.refreshToday(); delay(60_000) } } }
        // Keeps the splash up until there is something to show, so no blank screen comes between them. One second at most.
        val giveUp = System.nanoTime() + 1_000_000_000
        window.decorView.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (!locked && model.data.value == Data.Loading && System.nanoTime() < giveUp) return false
                window.decorView.viewTreeObserver.removeOnPreDrawListener(this)
                return true
            }
        })
        setContent {
            val settings by model.settings.collectAsStateWithLifecycle()
            val dark = when (settings.appearance) {
                Appearance.SYSTEM -> isSystemInDarkTheme()
                Appearance.LIGHT -> false
                Appearance.DARK -> true
            }
            LaunchedEffect(dark) {
                val style = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) { dark }
                enableEdgeToEdge(style, style)
                window.isNavigationBarContrastEnforced = false
            }
            // A locked app must not leak its totals through the recent-apps preview.
            LaunchedEffect(settings.appLock) {
                if (settings.appLock) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
            // Holds the open form, tab and month while the lock screen stands in for the app.
            val kept = rememberSaveableStateHolder()
            RenewleafTheme(dark, settings.symbol) {
                CompositionLocalProvider(LocalBrands provides app.brands, LocalSecure provides settings.appLock) {
                    if (locked) LockScreen { unlock() } else kept.SaveableStateProvider("app") { AppRoot(model, onAppLock = ::setAppLock) }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (locked) unlock()
    }

    override fun onStop() {
        super.onStop()
        if (model.settings.value.appLock && !isChangingConfigurations) locked = true
    }

    private fun unlock() = authenticate("Unlock Renewleaf") { locked = false }

    /** Turning the lock on or off both need proof that it is the owner. */
    private fun setAppLock(on: Boolean) = authenticate(if (on) "Turn on app lock" else "Turn off app lock") { locked = false; model.update { it.copy(appLock = on) } }

    private fun authenticate(title: String, onSuccess: () -> Unit) {
        if (asking) return
        if (!getSystemService(KeyguardManager::class.java).isDeviceSecure) {
            // Removing the phone's screen lock already needed its PIN, and there is nothing left to check against.
            if (locked) { model.update { it.copy(appLock = false) }; locked = false } else model.notify("Set a screen lock on your phone first.")
            return
        }
        asking = true
        BiometricPrompt.Builder(this).setTitle(title).setAllowedAuthenticators(BIOMETRIC_WEAK or DEVICE_CREDENTIAL).build()
            .authenticate(CancellationSignal(), mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { asking = false; onSuccess() }
                override fun onAuthenticationError(code: Int, message: CharSequence) { asking = false }
            })
    }
}

@androidx.compose.runtime.Composable
private fun LockScreen(onUnlock: () -> Unit) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxSize().background(p.background).padding(32.dp), Arrangement.spacedBy(18.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        GlyphIcon(Glyphs.Lock, p.ink, 44.dp)
        Text("Renewleaf is locked", style = Type.section, color = p.ink)
        PrimaryButton("Unlock", Modifier.widthIn(max = 220.dp), onClick = onUnlock)
    }
}
