package com.example.mandiledger.settings

import android.content.Intent
import android.net.Uri
import android.os.Process
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.mandiledger.R
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import com.example.mandiledger.settings.AppPreferencesViewModel
import com.example.mandiledger.settings.AppThemePreference
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun SettingsScreen(
    onExportClick: () -> Unit,
    viewModel: BackupSettingsViewModel = hiltViewModel(),
    preferencesViewModel: AppPreferencesViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val preferences by preferencesViewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var restoreUri by remember { mutableStateOf<Uri?>(null) }
    var lockError by remember { mutableStateOf(false) }
    val restoreBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        restoreUri = uri
    }

    LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
        viewModel.refreshLastBackup()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(stringResource(R.string.settings), style = MaterialTheme.typography.headlineMedium)
        Text(stringResource(R.string.settings_description))
        Text(stringResource(R.string.language), style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                AppPreferencesRepository.LANGUAGE_ENGLISH to R.string.english,
                AppPreferencesRepository.LANGUAGE_HINDI to R.string.hindi,
                AppPreferencesRepository.LANGUAGE_ODIA to R.string.odia
            ).forEach { (language, label) ->
                FilterChip(
                    selected = preferences.language == language,
                    onClick = { preferencesViewModel.setLanguage(language) },
                    label = { Text(stringResource(label)) }
                )
            }
        }
        Text(stringResource(R.string.appearance), style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                AppThemePreference.SYSTEM to R.string.theme_system,
                AppThemePreference.LIGHT to R.string.theme_light,
                AppThemePreference.DARK to R.string.theme_dark
            ).forEach { (theme, label) ->
                FilterChip(
                    selected = preferences.theme == theme,
                    onClick = { preferencesViewModel.setTheme(theme) },
                    label = { Text(stringResource(label)) }
                )
            }
        }
        Text(stringResource(R.string.app_lock), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.app_lock_description))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(stringResource(R.string.app_lock))
            Switch(
                checked = preferences.appLockEnabled,
                onCheckedChange = { enabled ->
                    val available = AppLockAuthenticator.canAuthenticate(context)
                    if (enabled && !available) {
                        lockError = true
                    } else {
                        lockError = false
                        preferencesViewModel.setAppLockEnabled(enabled)
                    }
                }
            )
        }
        if (lockError) {
            Text(
                stringResource(R.string.biometric_unavailable),
                color = MaterialTheme.colorScheme.error
            )
        }
        Text(stringResource(R.string.database_backup), style = MaterialTheme.typography.titleLarge)
        Text(
            stringResource(R.string.automatic_backups_description),
            style = MaterialTheme.typography.bodyMedium
        )
        Text(
            stringResource(
                R.string.last_backup,
                state.lastBackupTimestamp?.let(::formatBackupTimestamp)
                    ?: stringResource(R.string.never)
            ),
            style = MaterialTheme.typography.bodyMedium
        )
        Button(
            onClick = viewModel::backupNow,
            enabled = !state.isBusy,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.backup_now))
        }
        OutlinedButton(
            onClick = { restoreBackupLauncher.launch(arrayOf("*/*")) },
            enabled = !state.isBusy,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.restore_from_file))
        }
        Button(
            onClick = onExportClick,
            enabled = !state.isBusy,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.export_data_csv))
        }
        if (state.isBusy) {
            CircularProgressIndicator()
            state.message?.let { Text(it) }
        } else {
            state.message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        }
        state.error?.let { error ->
            Text(error, color = MaterialTheme.colorScheme.error)
            TextButton(onClick = viewModel::clearMessages) {
                Text(stringResource(R.string.dismiss))
            }
        }
        if (state.restoreComplete) {
            Button(
                onClick = {
                    val launchIntent = context.packageManager
                        .getLaunchIntentForPackage(context.packageName)
                        ?.apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                        }
                    if (launchIntent != null) {
                        context.startActivity(launchIntent)
                        Process.killProcess(Process.myPid())
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.restart_app_to_load_backup))
            }
        }
    }

    restoreUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { restoreUri = null },
            title = { Text(stringResource(R.string.replace_all_data)) },
            text = {
                Text(stringResource(R.string.restore_confirmation))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        restoreUri = null
                        viewModel.restoreFromFile(uri)
                    },
                    enabled = !state.isBusy
                ) {
                    Text(stringResource(R.string.restore))
                }
            },
            dismissButton = {
                TextButton(onClick = { restoreUri = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

private fun formatBackupTimestamp(timestamp: Long): String =
    Instant.ofEpochMilli(timestamp)
        .atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a"))
