package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ShowChart
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.auth.signOut
import com.example.model.BloodPressureReading
import com.example.ui.components.BpStatusGuideSheet
import com.example.ui.components.LogReadingSheet
import com.example.ui.components.ProfileAvatar
import com.example.ui.components.ProfileSwitcherSheet
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.RemindersScreen
import com.example.ui.screens.ReportScreen
import com.example.ui.screens.TrendsScreen
import kotlinx.coroutines.launch

enum class PulseCareTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    HOME("Home", Icons.Rounded.Home, Icons.Outlined.Home),
    TRENDS("Weekly", Icons.AutoMirrored.Rounded.ShowChart, Icons.AutoMirrored.Outlined.ShowChart),
    REMINDERS("Reminders", Icons.Rounded.Notifications, Icons.Outlined.Notifications),
    REPORT("PDF Report", Icons.Rounded.PictureAsPdf, Icons.Outlined.PictureAsPdf),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PulseCareApp(
    viewModel: PulseCareViewModel,
    userDisplayName: String?,
    onSignedOut: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    val profilesState by viewModel.profilesState.collectAsStateWithLifecycle()
    val readingsState by viewModel.readingsState.collectAsStateWithLifecycle()
    val remindersState by viewModel.remindersState.collectAsStateWithLifecycle()
    val activeProfile by viewModel.activeProfile.collectAsStateWithLifecycle()
    val isMutating by viewModel.isMutating.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(PulseCareTab.HOME) }
    var showLogSheet by remember { mutableStateOf(false) }
    var editingReading by remember { mutableStateOf<BloodPressureReading?>(null) }
    var showProfileSwitcher by remember { mutableStateOf(false) }
    var showStatusGuide by remember { mutableStateOf(false) }
    var showAccountMenu by remember { mutableStateOf(false) }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    if (currentTab != PulseCareTab.HOME) {
        BackHandler {
            currentTab = PulseCareTab.HOME
        }
    }

    val profiles = (profilesState as? UiState.Success)?.data.orEmpty()
    val allReadings = (readingsState as? UiState.Success)?.data.orEmpty()
    val reminders = (remindersState as? UiState.Success)?.data.orEmpty()
    val profileReadings = remember(allReadings, activeProfile?.id) {
        val pid = activeProfile?.id ?: return@remember emptyList()
        allReadings.filter { it.profileId == pid }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val isWideScreen = maxWidth >= 700.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    ),
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "PulseCare",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            // Interactive Household Switcher Pill
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(999.dp),
                                tonalElevation = 2.dp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { showProfileSwitcher = true }
                                    .testTag("top_profile_switcher")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(start = 6.dp, end = 10.dp, top = 5.dp, bottom = 5.dp)
                                ) {
                                    if (activeProfile != null) {
                                        ProfileAvatar(
                                            name = activeProfile!!.name,
                                            colorIndex = activeProfile!!.colorIndex,
                                            size = 24.dp
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = activeProfile!!.name,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    } else {
                                        Text(
                                            text = "Add Member",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = "Switch household member",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    },
                    actions = {
                        Box {
                            IconButton(
                                onClick = { showAccountMenu = true },
                                modifier = Modifier.testTag("account_menu_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Logout,
                                    contentDescription = "Account options",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            DropdownMenu(
                                expanded = showAccountMenu,
                                onDismissRequest = { showAccountMenu = false }
                            ) {
                                if (!userDisplayName.isNullOrBlank()) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = "Signed in as $userDisplayName",
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        },
                                        onClick = {},
                                        enabled = false
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("Manage Household Profiles") },
                                    onClick = {
                                        showAccountMenu = false
                                        showProfileSwitcher = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("6-Level BP Status Guide") },
                                    onClick = {
                                        showAccountMenu = false
                                        showStatusGuide = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Sign Out", color = MaterialTheme.colorScheme.error) },
                                    onClick = {
                                        showAccountMenu = false
                                        signOut(
                                            credentialManager = credentialManager,
                                            scope = scope,
                                            onSignOutComplete = onSignedOut
                                        )
                                    }
                                )
                            }
                        }
                    }
                )
            },
            bottomBar = {
                if (!isWideScreen) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 3.dp
                    ) {
                        PulseCareTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1) },
                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                if (currentTab == PulseCareTab.HOME || currentTab == PulseCareTab.TRENDS) {
                    ExtendedFloatingActionButton(
                        onClick = {
                            if (profiles.isEmpty()) {
                                showProfileSwitcher = true
                            } else {
                                editingReading = null
                                showLogSheet = true
                            }
                        },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                        text = { Text("Log BP") },
                        modifier = Modifier.testTag("log_bp_fab")
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isWideScreen) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        PulseCareTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) }
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    val contentModifier = Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxSize()

                    when (val pState = profilesState) {
                        is UiState.Loading -> {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator()
                            }
                        }
                        is UiState.Error -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    shape = RoundedCornerShape(18.dp)
                                ) {
                                    Text(
                                        text = pState.message,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.padding(16.dp)
                                    )
                                }
                            }
                        }
                        is UiState.Success -> {
                            when (currentTab) {
                                PulseCareTab.HOME -> DashboardScreen(
                                    profiles = profiles,
                                    activeProfile = activeProfile,
                                    profileReadings = profileReadings,
                                    onSelectProfile = viewModel::selectProfile,
                                    onOpenProfileSwitcher = { showProfileSwitcher = true },
                                    onLogReading = {
                                        editingReading = null
                                        showLogSheet = true
                                    },
                                    onEditReading = { reading ->
                                        editingReading = reading
                                        showLogSheet = true
                                    },
                                    onDeleteReading = { reading ->
                                        viewModel.deleteReading(reading.id)
                                    },
                                    onOpenStatusGuide = { showStatusGuide = true },
                                    onOpenTrends = { currentTab = PulseCareTab.TRENDS },
                                    modifier = contentModifier
                                )
                                PulseCareTab.TRENDS -> TrendsScreen(
                                    activeProfile = activeProfile,
                                    profileReadings = profileReadings,
                                    modifier = contentModifier
                                )
                                PulseCareTab.REMINDERS -> RemindersScreen(
                                    profiles = profiles,
                                    activeProfile = activeProfile,
                                    reminders = reminders,
                                    isMutating = isMutating,
                                    onAddReminder = { pId, pName, label, hour, minute, onDone ->
                                        viewModel.addReminder(pId, pName, label, hour, minute) { ok ->
                                            if (ok) onDone()
                                        }
                                    },
                                    onToggleReminder = viewModel::toggleReminder,
                                    onDeleteReminder = { viewModel.deleteReminder(it.id) },
                                    onSendTestNotification = viewModel::sendTestNotification,
                                    modifier = contentModifier
                                )
                                PulseCareTab.REPORT -> ReportScreen(
                                    profiles = profiles,
                                    activeProfile = activeProfile,
                                    allReadings = allReadings,
                                    onShowMessage = { msg ->
                                        scope.launch { snackbarHostState.showSnackbar(msg) }
                                    },
                                    modifier = contentModifier
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showLogSheet) {
        val initialPid = editingReading?.profileId
            ?: activeProfile?.id
            ?: profiles.firstOrNull()?.id.orEmpty()
        LogReadingSheet(
            profiles = profiles,
            initialProfileId = initialPid,
            existingReading = editingReading,
            isSaving = isMutating,
            onDismiss = {
                showLogSheet = false
                editingReading = null
            },
            onSave = { profileId, systolic, diastolic, pulse, arm, posture, note, recordedAtMillis ->
                val editing = editingReading
                if (editing == null) {
                    viewModel.addReading(
                        profileId = profileId,
                        systolic = systolic,
                        diastolic = diastolic,
                        pulse = pulse,
                        arm = arm,
                        posture = posture,
                        note = note,
                        recordedAtMillis = recordedAtMillis
                    ) { ok ->
                        if (ok) showLogSheet = false
                    }
                } else {
                    viewModel.updateReading(
                        readingId = editing.id,
                        systolic = systolic,
                        diastolic = diastolic,
                        pulse = pulse,
                        arm = arm,
                        posture = posture,
                        note = note,
                        recordedAtMillis = recordedAtMillis
                    ) { ok ->
                        if (ok) {
                            showLogSheet = false
                            editingReading = null
                        }
                    }
                }
            }
        )
    }

    if (showProfileSwitcher) {
        ProfileSwitcherSheet(
            profiles = profiles,
            activeProfileId = activeProfile?.id,
            allReadings = allReadings,
            isMutating = isMutating,
            onSelectProfile = viewModel::selectProfile,
            onAddProfile = { name, relation, age, colorIdx, targetSys, targetDia, notes ->
                viewModel.addProfile(name, relation, age, colorIdx, targetSys, targetDia, notes)
            },
            onUpdateProfile = { pid, name, relation, age, colorIdx, targetSys, targetDia, notes ->
                viewModel.updateProfile(pid, name, relation, age, colorIdx, targetSys, targetDia, notes)
            },
            onDeleteProfile = { profile ->
                viewModel.deleteProfile(profile)
            },
            onDismiss = { showProfileSwitcher = false }
        )
    }

    if (showStatusGuide) {
        BpStatusGuideSheet(onDismiss = { showStatusGuide = false })
    }
}
