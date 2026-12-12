package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EditCalendar
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.model.BloodPressureReading
import com.example.model.HouseholdProfile
import com.example.model.MeasurementArm
import com.example.model.MeasurementPosture
import com.example.model.classifyBloodPressure
import com.example.ui.theme.TabularReadingStyle
import java.util.Calendar
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LogReadingSheet(
    profiles: List<HouseholdProfile>,
    initialProfileId: String,
    existingReading: BloodPressureReading? = null,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        profileId: String,
        systolic: Int,
        diastolic: Int,
        pulse: Int?,
        arm: MeasurementArm,
        posture: MeasurementPosture,
        note: String,
        recordedAtMillis: Long,
    ) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedProfileId by remember(existingReading, initialProfileId) {
        mutableStateOf(existingReading?.profileId?.ifBlank { initialProfileId } ?: initialProfileId)
    }
    var systolicText by remember(existingReading) {
        mutableStateOf(existingReading?.systolic?.toString() ?: "")
    }
    var diastolicText by remember(existingReading) {
        mutableStateOf(existingReading?.diastolic?.toString() ?: "")
    }
    var pulseText by remember(existingReading) {
        mutableStateOf(
            if (existingReading != null && existingReading.pulse > 0L) existingReading.pulse.toString()
            else ""
        )
    }
    var arm by remember(existingReading) {
        mutableStateOf(existingReading?.measurementArm ?: MeasurementArm.LEFT)
    }
    var posture by remember(existingReading) {
        mutableStateOf(existingReading?.measurementPosture ?: MeasurementPosture.SITTING)
    }
    var note by remember(existingReading) {
        mutableStateOf(existingReading?.note ?: "")
    }
    // Automatically dated at open time whenever creating a new reading!
    var recordedAtMillis by remember(existingReading) {
        mutableLongStateOf(existingReading?.effectiveTimestampMillis ?: System.currentTimeMillis())
    }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val sysInt = systolicText.toIntOrNull()
    val diaInt = diastolicText.toIntOrNull()
    val liveStatus = if (sysInt != null && diaInt != null && sysInt in 40..300 && diaInt in 20..200) {
        classifyBloodPressure(sysInt, diaInt)
    } else null

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (existingReading == null) "Log Blood Pressure" else "Edit Reading",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close log sheet")
                }
            }

            // Profile selector (locked on edit, switchable on create)
            if (existingReading == null && profiles.isNotEmpty()) {
                Text(
                    text = "Household Member",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp, bottom = 6.dp)
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    profiles.forEach { profile ->
                        val selected = profile.id == selectedProfileId
                        FilterChip(
                            selected = selected,
                            onClick = { selectedProfileId = profile.id },
                            label = { Text(profile.name) },
                            leadingIcon = {
                                ProfileAvatar(
                                    name = profile.name,
                                    colorIndex = profile.colorIndex,
                                    size = 20.dp
                                )
                            }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            // Automatically dated banner
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CalendarToday,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = if (existingReading == null) "Auto-dated" else "Recorded date & time",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = formatReadingDateTime(recordedAtMillis),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                    TextButton(
                        onClick = { showDatePicker = true },
                        modifier = Modifier.testTag("adjust_reading_date_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.EditCalendar,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Adjust")
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Systolic & Diastolic & Pulse Inputs
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = systolicText,
                    onValueChange = { input ->
                        if (input.length <= 3 && input.all { it.isDigit() }) {
                            systolicText = input
                            validationError = null
                        }
                    },
                    label = { Text("Systolic") },
                    placeholder = { Text("120") },
                    suffix = { Text("mmHg") },
                    singleLine = true,
                    textStyle = TabularReadingStyle,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("systolic_input")
                )
                OutlinedTextField(
                    value = diastolicText,
                    onValueChange = { input ->
                        if (input.length <= 3 && input.all { it.isDigit() }) {
                            diastolicText = input
                            validationError = null
                        }
                    },
                    label = { Text("Diastolic") },
                    placeholder = { Text("80") },
                    suffix = { Text("mmHg") },
                    singleLine = true,
                    textStyle = TabularReadingStyle,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("diastolic_input")
                )
            }

            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = pulseText,
                onValueChange = { input ->
                    if (input.length <= 3 && input.all { it.isDigit() }) {
                        pulseText = input
                        validationError = null
                    }
                },
                label = { Text("Pulse (optional)") },
                placeholder = { Text("e.g. 72") },
                suffix = { Text("bpm") },
                singleLine = true,
                textStyle = TabularReadingStyle,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pulse_input")
            )

            // Live 6-tier BP Examiner preview
            AnimatedVisibility(visible = liveStatus != null) {
                if (liveStatus != null) {
                    Surface(
                        color = liveStatus.containerColor,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "LIVE BP EXAMINATION",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = liveStatus.onContainerColor,
                                    fontWeight = FontWeight.Bold
                                )
                                BpStatusBadge(status = liveStatus)
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "${liveStatus.clinicalSubtitle}: ${liveStatus.guidance}",
                                style = MaterialTheme.typography.bodySmall,
                                color = liveStatus.onContainerColor
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            Text(
                text = "Measurement Arm & Posture",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(MeasurementArm.LEFT, MeasurementArm.RIGHT).forEach { option ->
                    FilterChip(
                        selected = arm == option,
                        onClick = { arm = option },
                        label = { Text(option.displayName) },
                        leadingIcon = if (arm == option) {
                            { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null
                    )
                }
                MeasurementPosture.entries.forEach { option ->
                    FilterChip(
                        selected = posture == option,
                        onClick = { posture = option },
                        label = { Text(option.displayName) },
                        leadingIcon = if (posture == option) {
                            { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = note,
                onValueChange = { if (it.length <= 300) note = it },
                label = { Text("Note (optional)") },
                placeholder = { Text("Before breakfast, after walking, medication...") },
                maxLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("reading_note_input")
            )

            if (validationError != null) {
                Text(
                    text = validationError ?: "",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }

            Spacer(Modifier.height(16.dp))

            Button(
                onClick = {
                    val sys = systolicText.toIntOrNull()
                    val dia = diastolicText.toIntOrNull()
                    val pul = if (pulseText.isBlank()) null else pulseText.toIntOrNull()

                    when {
                        selectedProfileId.isBlank() -> {
                            validationError = "Please create or select a household member first."
                        }
                        sys == null || sys !in 40..300 -> {
                            validationError = "Enter a valid systolic pressure (40–300 mmHg)."
                        }
                        dia == null || dia !in 20..200 -> {
                            validationError = "Enter a valid diastolic pressure (20–200 mmHg)."
                        }
                        sys <= dia -> {
                            validationError = "Systolic should be higher than diastolic pressure."
                        }
                        pul != null && pul !in 25..250 -> {
                            validationError = "Pulse must be between 25 and 250 bpm, or left blank."
                        }
                        else -> {
                            onSave(
                                selectedProfileId,
                                sys,
                                dia,
                                pul,
                                arm,
                                posture,
                                note.trim(),
                                recordedAtMillis
                            )
                        }
                    }
                },
                enabled = !isSaving,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_reading_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(if (existingReading == null) "Save Auto-Dated Reading" else "Save Changes")
                }
            }

            Spacer(Modifier.height(18.dp))
        }
    }

    if (showDatePicker) {
        val dateState = rememberDatePickerState(initialSelectedDateMillis = recordedAtMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val pickedUtc = dateState.selectedDateMillis
                        if (pickedUtc != null) {
                            val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                                timeInMillis = pickedUtc
                            }
                            val localCal = Calendar.getInstance().apply {
                                timeInMillis = recordedAtMillis
                                set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
                                set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
                                set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
                            }
                            recordedAtMillis = localCal.timeInMillis
                        }
                        showDatePicker = false
                        showTimePicker = true
                    }
                ) { Text("Next: Time") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = dateState)
        }
    }

    if (showTimePicker) {
        val cal = remember(recordedAtMillis) {
            Calendar.getInstance().apply { timeInMillis = recordedAtMillis }
        }
        val timeState = rememberTimePickerState(
            initialHour = cal.get(Calendar.HOUR_OF_DAY),
            initialMinute = cal.get(Calendar.MINUTE),
            is24Hour = false
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val updated = Calendar.getInstance().apply {
                            timeInMillis = recordedAtMillis
                            set(Calendar.HOUR_OF_DAY, timeState.hour)
                            set(Calendar.MINUTE, timeState.minute)
                        }
                        recordedAtMillis = updated.timeInMillis
                        showTimePicker = false
                    }
                ) { Text("Done") }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) { Text("Cancel") }
            },
            title = { Text("Adjust Time") },
            text = { TimePicker(state = timeState) }
        )
    }
}
