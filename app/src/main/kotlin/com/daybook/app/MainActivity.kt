package com.daybook.app

import android.app.KeyguardManager
import android.content.Intent
import com.daybook.app.platform.DayWidget
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.os.Bundle
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.daybook.app.ui.Root

class MainActivity : ComponentActivity() {
    private val model: MainViewModel by viewModels()
    private var prompting = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { Root(model, ::unlock) }
        if (savedInstanceState == null) openFromWidget(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openFromWidget(intent)
    }

    private fun openFromWidget(intent: Intent) {
        if (intent.getBooleanExtra(DayWidget.CAPTURE, false) && model.signedIn) model.sheet = Sheet.Capture
    }

    /** On unless switched off, as long as the phone itself has a screen lock. */
    private fun lockWanted() =
        core.setting("app_lock") != "0" && getSystemService(KeyguardManager::class.java).isDeviceSecure

    override fun onStart() {
        super.onStart()
        // A short grace period, so file pickers and permission screens do not lock you out.
        if (lockWanted() && SystemClock.elapsedRealtime() - model.leftAt > 30_000) {
            model.locked = true
            unlock()
        }
    }

    override fun onStop() {
        super.onStop()
        if (!model.locked && !isChangingConfigurations) model.leftAt = SystemClock.elapsedRealtime()
    }

    override fun onResume() {
        super.onResume()
        model.resume()
    }

    private fun unlock() {
        if (prompting) return
        prompting = true
        BiometricPrompt.Builder(this)
            .setTitle("Unlock Daybook")
            .setAllowedAuthenticators(Authenticators.BIOMETRIC_WEAK or Authenticators.DEVICE_CREDENTIAL)
            .build()
            .authenticate(CancellationSignal(), mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    prompting = false
                    model.locked = false
                    model.leftAt = SystemClock.elapsedRealtime()
                }
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    prompting = false
                }
            })
    }
}
