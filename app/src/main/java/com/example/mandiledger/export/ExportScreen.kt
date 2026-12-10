package com.example.mandiledger.export

import android.content.ClipData
import android.content.Intent
import android.os.Process
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import com.example.mandiledger.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportScreen(viewModel: ExportViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showDateRangePicker by remember { mutableStateOf(false) }
    var restoreUri by remember { mutableStateOf<android.net.Uri?>(null) }

    val createBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.sqlite3")
    ) { uri ->
        uri?.let(viewModel::createBackup)
    }
    val restoreBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        restoreUri = uri
    }

    LaunchedEffect(viewModel) {
        viewModel.shareUris.collect { uri ->
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/zip"
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newUri(context.contentResolver, "MandiLedger export", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(sendIntent, "Share MandiLedger export"))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(stringResource(R.string.export_backup), style = MaterialTheme.typography.headlineMedium)

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(stringResource(R.string.csv_export), style = MaterialTheme.typography.titleLarge)
                Text(
                    stringResource(R.string.csv_export_description),
                    style = MaterialTheme.typography.bodyMedium
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExportRangePreset.entries.forEach { preset ->
                        FilterChip(
                            selected = state.preset == preset,
                            onClick = {
                                if (preset == ExportRangePreset.CUSTOM) {
                                    showDateRangePicker = true
                                } else {
                                    viewModel.selectPreset(preset)
                                }
                            },
                            label = { Text(preset.label()) }
                        )
                    }
                }
                OutlinedButton(
                    onClick = { showDateRangePicker = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "${formatDate(state.startEpochDay)} – ${formatDate(state.endEpochDay)}"
                    )
                }
                Text(
                    stringResource(R.string.csv_format_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = viewModel::shareCsvArchive,
                    enabled = !state.isBusy,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.create_share_zip))
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(stringResource(R.string.full_database_backup), style = MaterialTheme.typography.titleLarge)
                Text(
                    stringResource(R.string.database_backup_description),
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedButton(
                    onClick = { createBackupLauncher.launch("mandiledger-backup.db") },
                    enabled = !state.isBusy,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.save_database_backup))
                }
                OutlinedButton(
                    onClick = { restoreBackupLauncher.launch(arrayOf("*/*")) },
                    enabled = !state.isBusy,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.restore_database_backup))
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
        }

        if (state.isBusy) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator()
                Text(state.status.orEmpty(), modifier = Modifier.padding(top = 8.dp))
            }
        } else {
            state.status?.let {
                Text(it, color = MaterialTheme.colorScheme.primary)
            }
        }
        state.error?.let {
            Text(it, color = MaterialTheme.colorScheme.error)
            TextButton(onClick = viewModel::clearMessages) {
                Text(stringResource(R.string.dismiss))
            }
        }
    }

    if (showDateRangePicker) {
        val pickerState = rememberDateRangePickerState(
            initialSelectedStartDateMillis = epochDayToMillis(state.startEpochDay),
            initialSelectedEndDateMillis = epochDayToMillis(state.endEpochDay)
        )
        DatePickerDialog(
            onDismissRequest = { showDateRangePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val start = pickerState.selectedStartDateMillis?.let(::millisToEpochDay)
                        val end = pickerState.selectedEndDateMillis?.let(::millisToEpochDay)
                        if (start != null && end != null) {
                            viewModel.selectCustomRange(start, end)
                            showDateRangePicker = false
                        }
                    },
                    enabled = pickerState.selectedStartDateMillis != null &&
                        pickerState.selectedEndDateMillis != null
                ) {
                    Text(stringResource(R.string.apply))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDateRangePicker = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        ) {
            DateRangePicker(state = pickerState)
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
                        viewModel.restoreBackup(uri)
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

@Composable
private fun ExportRangePreset.label(): String = when (this) {
    ExportRangePreset.DAY -> stringResource(R.string.daily)
    ExportRangePreset.WEEK -> stringResource(R.string.weekly)
    ExportRangePreset.MONTH -> stringResource(R.string.monthly)
    ExportRangePreset.CUSTOM -> stringResource(R.string.custom)
}

private fun formatDate(epochDay: Int): String =
    LocalDate.ofEpochDay(epochDay.toLong()).format(DateTimeFormatter.ofPattern("d MMM yyyy"))

private fun epochDayToMillis(epochDay: Int): Long =
    LocalDate.ofEpochDay(epochDay.toLong())
        .atStartOfDay(ZoneOffset.UTC)
        .toInstant()
        .toEpochMilli()

private fun millisToEpochDay(millis: Long): Int =
    Instant.ofEpochMilli(millis)
        .atZone(ZoneOffset.UTC)
        .toLocalDate()
        .toEpochDay()
        .toInt()
