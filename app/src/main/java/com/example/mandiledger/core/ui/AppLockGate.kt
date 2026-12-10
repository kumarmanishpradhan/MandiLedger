package com.example.mandiledger.core.ui

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.mandiledger.R
import com.example.mandiledger.settings.AppLockAuthenticator

@Composable
fun AppLockGate(
    enabled: Boolean,
    onAuthenticate: ((Boolean) -> Unit) -> Unit,
    onAuthenticateWithPin: ((Boolean) -> Unit) -> Unit,
    content: @Composable () -> Unit
) {
    var unlocked by remember(enabled) { mutableStateOf(!enabled) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current

    DisposableEffect(enabled, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (enabled && event == Lifecycle.Event.ON_STOP) unlocked = false
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (!enabled || unlocked) {
        content()
    } else {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                stringResource(R.string.unlock_app),
                style = MaterialTheme.typography.headlineMedium
            )
            Button(
                onClick = {
                    onAuthenticate { succeeded ->
                        if (succeeded) unlocked = true
                    }
                },
                modifier = Modifier.padding(top = 20.dp)
            ) {
                Text(stringResource(R.string.unlock_with_biometric))
            }
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R &&
                AppLockAuthenticator.isDeviceCredentialConfigured(context)
            ) {
                Button(
                    onClick = {
                        onAuthenticateWithPin { succeeded ->
                            if (succeeded) unlocked = true
                        }
                    },
                    modifier = Modifier.padding(top = 12.dp)
                ) {
                    Text(stringResource(R.string.unlock_with_device_pin))
                }
            }
        }
    }
}
