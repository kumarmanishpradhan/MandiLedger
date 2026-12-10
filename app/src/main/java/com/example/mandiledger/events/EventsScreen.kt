package com.example.mandiledger.events

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.mandiledger.R
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.mandiledger.core.db.EventEntity
import com.example.mandiledger.core.db.EventType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
fun EventsScreen(viewModel: EventsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var editingEvent by remember { mutableStateOf<EventEntity?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    LaunchedEffect(state.saveSucceeded) {
        if (state.saveSucceeded) {
            showEditor = false
            editingEvent = null
            viewModel.consumeSaveSuccess()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(stringResource(R.string.events), style = MaterialTheme.typography.headlineMedium)
        Text(
            stringResource(R.string.expense_description),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Button(
            onClick = {
                editingEvent = null
                showEditor = true
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.add_event))
        }
        state.error?.let {
            Text(it, color = MaterialTheme.colorScheme.error)
            TextButton(onClick = viewModel::dismissError) {
                Text(stringResource(R.string.dismiss))
            }
        }
        if (state.events.isEmpty()) {
            Text(stringResource(R.string.no_events))
        }
        state.events.forEach { event ->
            EventCard(
                event = event,
                onEdit = {
                    editingEvent = event
                    showEditor = true
                },
                onDelete = { viewModel.delete(event.id) }
            )
        }
    }

    if (showEditor) {
        EventEditorDialog(
            event = editingEvent,
            saving = state.isSaving,
            error = state.error,
            onDismiss = {
                showEditor = false
                editingEvent = null
                viewModel.dismissError()
            },
            onSave = {
                viewModel.save(it)
            }
        )
    }
}

@Composable
private fun EventCard(
    event: EventEntity,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(event.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    "${LocalDate.ofEpochDay(event.date.toLong())} · ${event.type.label()}" +
                        if (event.repeatsYearly) " · Repeats yearly" else "",
                    style = MaterialTheme.typography.bodyMedium
                )
                event.impactNote?.takeIf(String::isNotBlank)?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall)
                }
            }
            IconButton(onClick = onEdit) {
                Icon(Icons.Default.Edit, contentDescription = "Edit ${event.name}")
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = "Delete ${event.name}")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EventEditorDialog(
    event: EventEntity?,
    saving: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onSave: (EventEntity) -> Unit
) {
    var name by remember(event?.id) { mutableStateOf(event?.name.orEmpty()) }
    var selectedType by remember(event?.id) { mutableStateOf(event?.type ?: EventType.FESTIVAL) }
    var impactNote by remember(event?.id) { mutableStateOf(event?.impactNote.orEmpty()) }
    var repeatsYearly by remember(event?.id) { mutableStateOf(event?.repeatsYearly ?: false) }
    var epochDay by remember(event?.id) {
        mutableStateOf(event?.date ?: LocalDate.now().toEpochDay().toInt())
    }
    var showDatePicker by remember { mutableStateOf(false) }
    var typeMenuExpanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(if (event == null) R.string.add_event else R.string.edit_event))
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.event_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        stringResource(
                            R.string.event_date,
                            LocalDate.ofEpochDay(epochDay.toLong()).toString()
                        )
                    )
                }
                Text(stringResource(R.string.event_type), style = MaterialTheme.typography.labelLarge)
                androidx.compose.foundation.layout.Box {
                    OutlinedButton(
                        onClick = { typeMenuExpanded = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(selectedType.label())
                    }
                    DropdownMenu(
                        expanded = typeMenuExpanded,
                        onDismissRequest = { typeMenuExpanded = false }
                    ) {
                        EventType.entries.forEach { type ->
                            DropdownMenuItem(
                                text = { Text(type.label()) },
                                onClick = {
                                    selectedType = type
                                    typeMenuExpanded = false
                                }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = impactNote,
                    onValueChange = { impactNote = it },
                    label = { Text(stringResource(R.string.event_note_optional)) },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    maxLines = 3
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.repeat_yearly))
                    Switch(
                        checked = repeatsYearly,
                        onCheckedChange = { repeatsYearly = it }
                    )
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        EventEntity(
                            id = event?.id ?: 0L,
                            date = epochDay,
                            name = name,
                            type = selectedType,
                            impactNote = impactNote,
                            repeatsYearly = repeatsYearly
                        )
                    )
                },
                enabled = name.isNotBlank() && !saving
            ) {
                Text(stringResource(if (saving) R.string.saving else R.string.save_event))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )

    if (showDatePicker) {
        val selectedMillis = LocalDate.ofEpochDay(epochDay.toLong())
            .atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = selectedMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            epochDay = Instant.ofEpochMilli(millis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                                .toEpochDay()
                                .toInt()
                        }
                        showDatePicker = false
                    }
                ) { Text(stringResource(R.string.select)) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Composable
private fun EventType.label(): String = when (this) {
    EventType.FESTIVAL -> stringResource(R.string.event_festival)
    EventType.WEATHER -> stringResource(R.string.event_weather)
    EventType.STRIKE -> stringResource(R.string.event_strike)
    EventType.WEDDING_SEASON -> stringResource(R.string.event_wedding_season)
    EventType.OTHER -> stringResource(R.string.other)
}
