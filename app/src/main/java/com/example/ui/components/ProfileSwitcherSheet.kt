package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.model.BloodPressureReading
import com.example.model.HouseholdProfile
import com.example.ui.theme.MemberAvatarColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileSwitcherSheet(
    profiles: List<HouseholdProfile>,
    activeProfileId: String?,
    allReadings: List<BloodPressureReading>,
    isMutating: Boolean,
    onSelectProfile: (String) -> Unit,
    onAddProfile: (
        name: String,
        relation: String,
        ageYears: Int,
        colorIndex: Int,
        targetSys: Int,
        targetDia: Int,
        notes: String,
    ) -> Unit,
    onUpdateProfile: (
        profileId: String,
        name: String,
        relation: String,
        ageYears: Int,
        colorIndex: Int,
        targetSys: Int,
        targetDia: Int,
        notes: String,
    ) -> Unit,
    onDeleteProfile: (HouseholdProfile) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showForm by remember(profiles.isEmpty()) { mutableStateOf(profiles.isEmpty()) }
    var editingProfile by remember { mutableStateOf<HouseholdProfile?>(null) }
    var profileToDelete by remember { mutableStateOf<HouseholdProfile?>(null) }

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
                Column {
                    Text(
                        text = if (showForm) {
                            if (editingProfile == null) "Add Household Member" else "Edit Member"
                        } else {
                            "Household Profiles"
                        },
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Switch profiles in one tap on this shared device",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close profile switcher")
                }
            }

            Spacer(Modifier.height(14.dp))

            if (showForm) {
                ProfileEditorForm(
                    existing = editingProfile,
                    defaultColorIndex = profiles.size % MemberAvatarColors.size,
                    isSaving = isMutating,
                    showCancel = profiles.isNotEmpty(),
                    onCancel = {
                        editingProfile = null
                        showForm = false
                    },
                    onSubmit = { name, relation, age, colorIdx, targetSys, targetDia, notes ->
                        val editing = editingProfile
                        if (editing == null) {
                            onAddProfile(name, relation, age, colorIdx, targetSys, targetDia, notes)
                        } else {
                            onUpdateProfile(editing.id, name, relation, age, colorIdx, targetSys, targetDia, notes)
                        }
                        editingProfile = null
                        showForm = false
                    }
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    profiles.forEach { profile ->
                        val isActive = profile.id == activeProfileId
                        val latest = allReadings.firstOrNull { it.profileId == profile.id }
                        Surface(
                            color = if (isActive) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            },
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .then(
                                    if (isActive) {
                                        Modifier.border(
                                            1.5.dp,
                                            MaterialTheme.colorScheme.primary,
                                            RoundedCornerShape(18.dp)
                                        )
                                    } else Modifier
                                )
                                .clickable {
                                    onSelectProfile(profile.id)
                                    onDismiss()
                                }
                                .testTag("profile_row_${profile.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ProfileAvatar(
                                    name = profile.name,
                                    colorIndex = profile.colorIndex,
                                    size = 44.dp
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = profile.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = "· ${profile.relation}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    if (latest != null) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = "Last: ${latest.systolic}/${latest.diastolic}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            BpStatusBadge(status = latest.bpStatus, compact = true)
                                        }
                                    } else {
                                        Text(
                                            text = "No readings yet · Target ${profile.targetSystolic}/${profile.targetDiastolic}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                if (isActive) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = "Active profile",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        editingProfile = profile
                                        showForm = true
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Edit,
                                        contentDescription = "Edit ${profile.name}",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                if (profiles.size > 1) {
                                    IconButton(onClick = { profileToDelete = profile }) {
                                        Icon(
                                            imageVector = Icons.Outlined.Delete,
                                            contentDescription = "Delete ${profile.name}",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                OutlinedButton(
                    onClick = {
                        editingProfile = null
                        showForm = true
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("add_household_member_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Add Family Member (Mom, Dad, etc.)")
                }
            }

            Spacer(Modifier.height(18.dp))
        }
    }

    val toDelete = profileToDelete
    if (toDelete != null) {
        AlertDialog(
            onDismissRequest = { profileToDelete = null },
            title = { Text("Remove ${toDelete.name}?") },
            text = {
                Text("This permanently removes ${toDelete.name}'s profile and their blood pressure logs from this household.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteProfile(toDelete)
                        profileToDelete = null
                    }
                ) {
                    Text("Remove", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { profileToDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfileEditorForm(
    existing: HouseholdProfile?,
    defaultColorIndex: Int,
    isSaving: Boolean,
    showCancel: Boolean,
    onCancel: () -> Unit,
    onSubmit: (
        name: String,
        relation: String,
        ageYears: Int,
        colorIndex: Int,
        targetSys: Int,
        targetDia: Int,
        notes: String,
    ) -> Unit,
) {
    var name by remember(existing) { mutableStateOf(existing?.name ?: "") }
    var relation by remember(existing) { mutableStateOf(existing?.relation ?: "Mother") }
    var ageText by remember(existing) {
        mutableStateOf(if (existing != null && existing.ageYears > 0L) existing.ageYears.toString() else "")
    }
    var colorIndex by remember(existing) {
        mutableIntStateOf(existing?.colorIndex?.toInt() ?: defaultColorIndex)
    }
    var targetSysText by remember(existing) {
        mutableStateOf((existing?.targetSystolic ?: 120L).toString())
    }
    var targetDiaText by remember(existing) {
        mutableStateOf((existing?.targetDiastolic ?: 80L).toString())
    }
    var notes by remember(existing) { mutableStateOf(existing?.notes ?: "") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (existing == null) {
            Text(
                text = "Quick presets",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "Mom" to "Mother",
                    "Dad" to "Father",
                    "Me" to "Self",
                    "Spouse" to "Spouse",
                    "Grandma" to "Grandparent"
                ).forEach { (presetName, presetRel) ->
                    AssistChip(
                        onClick = {
                            name = presetName
                            relation = presetRel
                            errorMsg = null
                        },
                        label = { Text(presetName) }
                    )
                }
            }
        }

        OutlinedTextField(
            value = name,
            onValueChange = { if (it.length <= 40) { name = it; errorMsg = null } },
            label = { Text("Name (e.g., Mom, Dad)") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("profile_name_input")
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = relation,
                onValueChange = { if (it.length <= 30) relation = it },
                label = { Text("Relation") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = ageText,
                onValueChange = { if (it.length <= 3 && it.all(Char::isDigit)) ageText = it },
                label = { Text("Age (optional)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(0.75f)
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = targetSysText,
                onValueChange = { if (it.length <= 3 && it.all(Char::isDigit)) targetSysText = it },
                label = { Text("Target Systolic") },
                suffix = { Text("mmHg") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = targetDiaText,
                onValueChange = { if (it.length <= 3 && it.all(Char::isDigit)) targetDiaText = it },
                label = { Text("Target Diastolic") },
                suffix = { Text("mmHg") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f)
            )
        }

        Text(
            text = "Profile color",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MemberAvatarColors.forEachIndexed { idx, color ->
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(color)
                        .then(
                            if (colorIndex == idx) {
                                Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                            } else Modifier
                        )
                        .clickable { colorIndex = idx }
                )
            }
        }

        OutlinedTextField(
            value = notes,
            onValueChange = { if (it.length <= 300) notes = it },
            label = { Text("Medical / Medication Notes (optional)") },
            placeholder = { Text("e.g. Amlodipine 5mg every morning") },
            maxLines = 2,
            modifier = Modifier.fillMaxWidth()
        )

        if (errorMsg != null) {
            Text(
                text = errorMsg ?: "",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (showCancel) {
                OutlinedButton(
                    onClick = onCancel,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text("Back")
                }
            }
            Button(
                onClick = {
                    val trimmed = name.trim()
                    val age = ageText.toIntOrNull() ?: 0
                    val tSys = targetSysText.toIntOrNull() ?: 120
                    val tDia = targetDiaText.toIntOrNull() ?: 80
                    when {
                        trimmed.isEmpty() -> errorMsg = "Enter a name for this profile."
                        age !in 0..130 -> errorMsg = "Age must be between 0 and 130."
                        tSys !in 80..200 -> errorMsg = "Target systolic must be 80–200 mmHg."
                        tDia !in 40..130 -> errorMsg = "Target diastolic must be 40–130 mmHg."
                        else -> onSubmit(trimmed, relation.ifBlank { "Family" }, age, colorIndex, tSys, tDia, notes)
                    }
                },
                enabled = !isSaving,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1.4f)
                    .height(48.dp)
                    .testTag("save_profile_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = Color.White,
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(if (existing == null) "Create Profile" else "Save Changes")
                }
            }
        }
    }
}
