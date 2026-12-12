package com.example.ui

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.PulseCareRepository
import com.example.model.BloodPressureReading
import com.example.model.BpReminder
import com.example.model.HouseholdProfile
import com.example.model.MeasurementArm
import com.example.model.MeasurementPosture
import com.example.reminders.ReminderScheduler
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

class ActiveProfileStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        "pulsecare_profile_prefs",
        Context.MODE_PRIVATE
    )

    fun getSelectedProfileId(userId: String): String? =
        prefs.getString("selected_profile_$userId", null)

    fun setSelectedProfileId(userId: String, profileId: String) {
        prefs.edit().putString("selected_profile_$userId", profileId).apply()
    }
}

class PulseCareViewModel(
    private val repository: PulseCareRepository,
    private val currentUserId: String,
    private val reminderScheduler: ReminderScheduler,
    private val activeProfileStore: ActiveProfileStore,
) : ViewModel() {

    val profilesState: StateFlow<UiState<List<HouseholdProfile>>> =
        repository.observeProfiles(currentUserId)
            .map<List<HouseholdProfile>, UiState<List<HouseholdProfile>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing profiles", rootError)
                emit(UiState.Error(rootError.message ?: "Failed to load household profiles"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val readingsState: StateFlow<UiState<List<BloodPressureReading>>> =
        repository.observeReadings(currentUserId)
            .map<List<BloodPressureReading>, UiState<List<BloodPressureReading>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing readings", rootError)
                emit(UiState.Error(rootError.message ?: "Failed to load blood pressure readings"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val remindersState: StateFlow<UiState<List<BpReminder>>> =
        repository.observeReminders(currentUserId)
            .map<List<BpReminder>, UiState<List<BpReminder>>> { reminders ->
                withContext(Dispatchers.IO) {
                    reminderScheduler.syncReminders(reminders)
                }
                UiState.Success(reminders)
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing reminders", rootError)
                emit(UiState.Error(rootError.message ?: "Failed to load reminders"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    private val _selectedProfileId = MutableStateFlow(
        activeProfileStore.getSelectedProfileId(currentUserId)
    )

    val activeProfile: StateFlow<HouseholdProfile?> =
        combine(profilesState, _selectedProfileId) { state, selectedId ->
            val profiles = (state as? UiState.Success)?.data ?: return@combine null
            profiles.firstOrNull { it.id == selectedId } ?: profiles.firstOrNull()
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = null
        )

    private val _isMutating = MutableStateFlow(false)
    val isMutating: StateFlow<Boolean> = _isMutating.asStateFlow()

    private val _events = MutableSharedFlow<String>()
    val events = _events.asSharedFlow()

    fun selectProfile(profileId: String) {
        _selectedProfileId.value = profileId
        activeProfileStore.setSelectedProfileId(currentUserId, profileId)
    }

    fun addProfile(
        name: String,
        relation: String,
        ageYears: Int,
        colorIndex: Int,
        targetSystolic: Int,
        targetDiastolic: Int,
        notes: String,
        onComplete: (Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.addProfile(
                userId = currentUserId,
                name = name,
                relation = relation,
                ageYears = ageYears,
                colorIndex = colorIndex,
                targetSystolic = targetSystolic,
                targetDiastolic = targetDiastolic,
                notes = notes
            )
            _isMutating.value = false
            result.onSuccess { newId ->
                selectProfile(newId)
                _events.emit("Added ${name.trim()} to household")
                onComplete(true)
            }.onFailure { err ->
                _events.emit(err.message ?: "Could not add profile")
                onComplete(false)
            }
        }
    }

    fun updateProfile(
        profileId: String,
        name: String,
        relation: String,
        ageYears: Int,
        colorIndex: Int,
        targetSystolic: Int,
        targetDiastolic: Int,
        notes: String,
        onComplete: (Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.updateProfile(
                userId = currentUserId,
                profileId = profileId,
                name = name,
                relation = relation,
                ageYears = ageYears,
                colorIndex = colorIndex,
                targetSystolic = targetSystolic,
                targetDiastolic = targetDiastolic,
                notes = notes
            )
            _isMutating.value = false
            result.onSuccess {
                _events.emit("Updated ${name.trim()}")
                onComplete(true)
            }.onFailure { err ->
                _events.emit(err.message ?: "Could not update profile")
                onComplete(false)
            }
        }
    }

    fun deleteProfile(profile: HouseholdProfile, onComplete: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            _isMutating.value = true
            val allReadings = (readingsState.value as? UiState.Success)?.data.orEmpty()
            val allReminders = (remindersState.value as? UiState.Success)?.data.orEmpty()
            val readingIds = allReadings.filter { it.profileId == profile.id }.map { it.id }
            val reminderIds = allReminders.filter { it.profileId == profile.id }.map { it.id }

            val result = repository.deleteProfileWithData(
                userId = currentUserId,
                profileId = profile.id,
                readingIds = readingIds,
                reminderIds = reminderIds
            )
            _isMutating.value = false
            result.onSuccess {
                _events.emit("Removed ${profile.name}")
                onComplete(true)
            }.onFailure { err ->
                _events.emit(err.message ?: "Could not delete profile")
                onComplete(false)
            }
        }
    }

    fun addReading(
        profileId: String,
        systolic: Int,
        diastolic: Int,
        pulse: Int?,
        arm: MeasurementArm,
        posture: MeasurementPosture,
        note: String,
        recordedAtMillis: Long,
        onComplete: (Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.addReading(
                userId = currentUserId,
                profileId = profileId,
                systolic = systolic,
                diastolic = diastolic,
                pulse = pulse,
                arm = arm,
                posture = posture,
                note = note,
                recordedAtMillis = recordedAtMillis
            )
            _isMutating.value = false
            result.onSuccess {
                _events.emit("Reading logged ($systolic/$diastolic mmHg)")
                onComplete(true)
            }.onFailure { err ->
                _events.emit(err.message ?: "Could not save reading")
                onComplete(false)
            }
        }
    }

    fun updateReading(
        readingId: String,
        systolic: Int,
        diastolic: Int,
        pulse: Int?,
        arm: MeasurementArm,
        posture: MeasurementPosture,
        note: String,
        recordedAtMillis: Long,
        onComplete: (Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.updateReading(
                userId = currentUserId,
                readingId = readingId,
                systolic = systolic,
                diastolic = diastolic,
                pulse = pulse,
                arm = arm,
                posture = posture,
                note = note,
                recordedAtMillis = recordedAtMillis
            )
            _isMutating.value = false
            result.onSuccess {
                _events.emit("Reading updated")
                onComplete(true)
            }.onFailure { err ->
                _events.emit(err.message ?: "Could not update reading")
                onComplete(false)
            }
        }
    }

    fun deleteReading(readingId: String) {
        viewModelScope.launch {
            val result = repository.deleteReading(currentUserId, readingId)
            result.onSuccess {
                _events.emit("Reading deleted")
            }.onFailure { err ->
                _events.emit(err.message ?: "Could not delete reading")
            }
        }
    }

    fun addReminder(
        profileId: String,
        profileName: String,
        label: String,
        hour: Int,
        minute: Int,
        onComplete: (Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val result = repository.addReminder(
                userId = currentUserId,
                profileId = profileId,
                profileName = profileName,
                label = label,
                hour = hour,
                minute = minute
            )
            _isMutating.value = false
            result.onSuccess {
                _events.emit("Daily reminder scheduled")
                onComplete(true)
            }.onFailure { err ->
                _events.emit(err.message ?: "Could not save reminder")
                onComplete(false)
            }
        }
    }

    fun toggleReminder(reminder: BpReminder, enabled: Boolean) {
        viewModelScope.launch {
            val result = repository.toggleReminder(currentUserId, reminder.id, enabled)
            result.onFailure { err ->
                _events.emit(err.message ?: "Could not update reminder")
            }
        }
    }

    fun deleteReminder(reminderId: String) {
        viewModelScope.launch {
            val result = repository.deleteReminder(currentUserId, reminderId)
            result.onSuccess {
                _events.emit("Reminder deleted")
            }.onFailure { err ->
                _events.emit(err.message ?: "Could not delete reminder")
            }
        }
    }

    fun sendTestNotification(profileName: String, label: String) {
        val sent = reminderScheduler.sendTestNotification(profileName, label)
        viewModelScope.launch {
            if (sent) {
                _events.emit("Test reminder notification sent")
            } else {
                _events.emit("Enable notification permission to receive reminders")
            }
        }
    }

    private companion object {
        const val TAG = "PulseCareVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
