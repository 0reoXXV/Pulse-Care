package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.BloodPressureReading
import com.example.model.BpStatus
import com.example.model.HouseholdProfile
import com.example.model.classifyBloodPressure
import com.example.ui.components.BpStatusBadge
import com.example.ui.components.ProfileAvatar
import com.example.ui.components.ReadingRowCard
import com.example.ui.components.formatReadingDateTime
import com.example.ui.theme.TabularReadingStyle
import kotlin.math.roundToInt

@Composable
fun DashboardScreen(
    profiles: List<HouseholdProfile>,
    activeProfile: HouseholdProfile?,
    profileReadings: List<BloodPressureReading>,
    onSelectProfile: (String) -> Unit,
    onOpenProfileSwitcher: () -> Unit,
    onLogReading: () -> Unit,
    onEditReading: (BloodPressureReading) -> Unit,
    onDeleteReading: (BloodPressureReading) -> Unit,
    onOpenStatusGuide: () -> Unit,
    onOpenTrends: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. One-tap Household Quick Switcher Bar
        item {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(profiles, key = { it.id }) { profile ->
                    val isSelected = profile.id == activeProfile?.id
                    Surface(
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        shape = RoundedCornerShape(999.dp),
                        tonalElevation = if (isSelected) 3.dp else 1.dp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .then(
                                if (!isSelected) {
                                    Modifier.border(
                                        1.dp,
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                                        RoundedCornerShape(999.dp)
                                    )
                                } else Modifier
                            )
                            .clickable { onSelectProfile(profile.id) }
                            .testTag("quick_profile_chip_${profile.id}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(start = 6.dp, end = 14.dp, top = 6.dp, bottom = 6.dp)
                        ) {
                            ProfileAvatar(
                                name = profile.name,
                                colorIndex = profile.colorIndex,
                                size = 26.dp
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = profile.name,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                        }
                    }
                }
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(onClick = onOpenProfileSwitcher)
                            .testTag("manage_profiles_chip")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (profiles.isEmpty()) "Add Member" else "Household",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }
        }

        // 2. Onboarding when no profiles exist yet
        if (activeProfile == null) {
            item {
                EmptyHouseholdCard(onAddMember = onOpenProfileSwitcher)
            }
            return@LazyColumn
        }

        // 3. Latest Reading & Clinical Examination Hero Card
        item {
            val latest = profileReadings.firstOrNull()
            if (latest == null) {
                EmptyReadingsHeroCard(
                    profile = activeProfile,
                    onLogReading = onLogReading,
                    onOpenStatusGuide = onOpenStatusGuide
                )
            } else {
                LatestReadingHeroCard(
                    profile = activeProfile,
                    latest = latest,
                    onOpenStatusGuide = onOpenStatusGuide
                )
            }
        }

        // 4. 7-Day Snapshot Strip
        if (profileReadings.isNotEmpty()) {
            item {
                val weekCutoff = System.currentTimeMillis() - 7L * 24L * 60L * 60L * 1000L
                val weekReadings = profileReadings.filter { it.effectiveTimestampMillis >= weekCutoff }
                val avgSys = if (weekReadings.isNotEmpty()) {
                    weekReadings.map { it.systolic }.average().roundToInt()
                } else null
                val avgDia = if (weekReadings.isNotEmpty()) {
                    weekReadings.map { it.diastolic }.average().roundToInt()
                } else null
                val weekStatus = if (avgSys != null && avgDia != null) {
                    classifyBloodPressure(avgSys, avgDia)
                } else null

                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(20.dp),
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "7-Day Snapshot",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            TextButton(onClick = onOpenTrends) {
                                Text("Weekly Chart")
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SnapshotMiniCard(
                                label = "7-DAY AVG",
                                value = if (avgSys != null && avgDia != null) "$avgSys/$avgDia" else "—",
                                subtext = weekStatus?.label ?: "No logs this week",
                                modifier = Modifier.weight(1f)
                            )
                            SnapshotMiniCard(
                                label = "LOGS (7D)",
                                value = "${weekReadings.size}",
                                subtext = "Total: ${profileReadings.size}",
                                modifier = Modifier.weight(0.8f)
                            )
                            SnapshotMiniCard(
                                label = "TARGET",
                                value = "${activeProfile.targetSystolic}/${activeProfile.targetDiastolic}",
                                subtext = "mmHg goal",
                                modifier = Modifier.weight(0.95f)
                            )
                        }
                    }
                }
            }

            // 5. History Header
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${activeProfile.name}'s History",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "${profileReadings.size} auto-dated",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            items(profileReadings, key = { it.id }) { reading ->
                ReadingRowCard(
                    reading = reading,
                    onClick = { onEditReading(reading) },
                    onDelete = { onDeleteReading(reading) }
                )
            }
        }
    }
}

@Composable
private fun LatestReadingHeroCard(
    profile: HouseholdProfile,
    latest: BloodPressureReading,
    onOpenStatusGuide: () -> Unit,
) {
    val status = latest.bpStatus
    Surface(
        shape = RoundedCornerShape(24.dp),
        tonalElevation = 2.dp,
        shadowElevation = 3.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.linearGradient(
                        listOf(
                            MaterialTheme.colorScheme.surface,
                            status.containerColor.copy(alpha = 0.42f)
                        )
                    )
                )
                .padding(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "${profile.name}'s Latest Reading",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = formatReadingDateTime(latest.effectiveTimestampMillis),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                BpStatusBadge(status = status)
            }

            Spacer(Modifier.height(14.dp))

            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "${latest.systolic}/${latest.diastolic}",
                    style = TabularReadingStyle.copy(fontSize = 44.sp),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Column(modifier = Modifier.padding(bottom = 6.dp)) {
                    Text(
                        text = "mmHg",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (latest.pulse > 0L) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Favorite,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "${latest.pulse} bpm",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // 6-Level Visual Spectrum Meter
            BpSixLevelMeter(activeStatus = status)

            Spacer(Modifier.height(12.dp))

            Surface(
                color = status.containerColor.copy(alpha = 0.72f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = "${status.label} (${status.clinicalSubtitle})",
                        style = MaterialTheme.typography.labelLarge,
                        color = status.onContainerColor,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = status.guidance,
                        style = MaterialTheme.typography.bodySmall,
                        color = status.onContainerColor
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = onOpenStatusGuide,
                    modifier = Modifier.testTag("open_status_guide_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Examine All 6 Levels")
                }
            }
        }
    }
}

@Composable
fun BpSixLevelMeter(activeStatus: BpStatus) {
    val levels = listOf(
        BpStatus.LOW,
        BpStatus.LOWER_THAN_NORMAL,
        BpStatus.NORMAL,
        BpStatus.HIGHER_THAN_NORMAL,
        BpStatus.HIGH,
        BpStatus.VERY_HIGH
    )
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            levels.forEach { level ->
                val isCurrent = level == activeStatus
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(if (isCurrent) 10.dp else 6.dp)
                        .align(Alignment.CenterVertically)
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            if (isCurrent) level.accentColor
                            else level.accentColor.copy(alpha = 0.28f)
                        )
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Low", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Normal", style = MaterialTheme.typography.labelSmall, color = BpStatus.NORMAL.accentColor, fontWeight = FontWeight.SemiBold)
            Text("Very High", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SnapshotMiniCard(
    label: String,
    value: String,
    subtext: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = value,
                style = TabularReadingStyle.copy(fontSize = 18.sp),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtext,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun EmptyHouseholdCard(onAddMember: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(24.dp),
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_heart_hero_1797051490678),
                contentDescription = "Household wellness illustration",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp)
                    .clip(RoundedCornerShape(18.dp))
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = "Set up your household profiles",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Create profiles for Mom, Dad, or yourself so everyone's readings, charts, and doctor reports stay neatly organized.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onAddMember,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("empty_add_member_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Add First Profile (Mom, Dad, Me)")
            }
        }
    }
}

@Composable
private fun EmptyReadingsHeroCard(
    profile: HouseholdProfile,
    onLogReading: () -> Unit,
    onOpenStatusGuide: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(24.dp),
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProfileAvatar(
                    name = profile.name,
                    colorIndex = profile.colorIndex,
                    size = 44.dp
                )
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        text = "Ready to track ${profile.name}",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${profile.relation} · Target ${profile.targetSystolic}/${profile.targetDiastolic} mmHg",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = "Every reading you log is automatically dated and examined across 6 blood pressure levels—from Low to Very High.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onLogReading,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("empty_log_bp_button")
                ) {
                    Icon(Icons.Rounded.MonitorHeart, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Log First Reading")
                }
                OutlinedButton(
                    onClick = onOpenStatusGuide,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("6 Levels")
                }
            }
        }
    }
}
