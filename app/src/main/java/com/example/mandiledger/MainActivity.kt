package com.example.mandiledger

import android.app.KeyguardManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.mandiledger.core.ui.AppLockGate
import dagger.hilt.android.AndroidEntryPoint
import com.example.mandiledger.core.ui.MandiLedgerApp
import com.example.mandiledger.core.ui.theme.MandiLedgerTheme
import com.example.mandiledger.settings.AppPreferencesViewModel
import com.example.mandiledger.settings.AppThemePreference
import com.example.mandiledger.settings.AppLockAuthenticator
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    private var credentialResult: ((Boolean) -> Unit)? = null
    private val credentialLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            credentialResult?.invoke(result.resultCode == RESULT_OK)
            credentialResult = null
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        val splashUntil = SystemClock.elapsedRealtime() + SPLASH_DURATION_MS
        splashScreen.setKeepOnScreenCondition { SystemClock.elapsedRealtime() < splashUntil }

        enableEdgeToEdge()
        setContent {
            val preferencesViewModel: AppPreferencesViewModel = hiltViewModel()
            val preferences by preferencesViewModel.state.collectAsStateWithLifecycle()
            val darkTheme = when (preferences.theme) {
                AppThemePreference.SYSTEM -> androidx.compose.foundation.isSystemInDarkTheme()
                AppThemePreference.LIGHT -> false
                AppThemePreference.DARK -> true
            }
            MandiLedgerTheme(darkTheme = darkTheme) {
                AppLockGate(
                    enabled = preferences.appLockEnabled,
                    onAuthenticate = ::authenticate,
                    onAuthenticateWithPin = ::confirmDeviceCredential
                ) {
                    MandiLedgerApp()
                }
            }
        }
    }

    private fun authenticate(onAuthenticated: (Boolean) -> Unit) {
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
        if (!AppLockAuthenticator.canAuthenticate(this)) {
            onAuthenticated(false)
            return
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R &&
            BiometricManager.from(this).canAuthenticate(
                BiometricManager.Authenticators.BIOMETRIC_STRONG
            ) != BiometricManager.BIOMETRIC_SUCCESS
        ) {
            onAuthenticated(false)
            return
        }

        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(
                    result: BiometricPrompt.AuthenticationResult
                ) {
                    onAuthenticated(true)
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    onAuthenticated(false)
                }
            }
        )
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(getString(R.string.biometric_prompt_title))
            .setSubtitle(getString(R.string.biometric_prompt_subtitle))
            .setAllowedAuthenticators(
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    authenticators
                } else {
                    BiometricManager.Authenticators.BIOMETRIC_STRONG
                }
            )
            .apply {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
                    setNegativeButtonText(getString(R.string.cancel))
                }
            }
            .build()
        prompt.authenticate(promptInfo)
    }

    private fun confirmDeviceCredential(onAuthenticated: (Boolean) -> Unit) {
        val keyguard = getSystemService(KEYGUARD_SERVICE) as KeyguardManager
        val intent = keyguard.createConfirmDeviceCredentialIntent(
            getString(R.string.biometric_prompt_title),
            getString(R.string.biometric_prompt_subtitle)
        )
        if (intent == null) {
            onAuthenticated(false)
            return
        }
        credentialResult = onAuthenticated
        credentialLauncher.launch(intent)
    }

    private companion object {
        const val SPLASH_DURATION_MS = 2_000L
    }
}
