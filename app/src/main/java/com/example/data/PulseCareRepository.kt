package com.example.data

import android.content.Context
import com.example.R
import com.example.model.BloodPressureReading
import com.example.model.BpReminder
import com.example.model.HouseholdProfile
import com.example.model.MeasurementArm
import com.example.model.MeasurementPosture
import com.example.model.classifyBloodPressure
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.math.abs

class PulseCareRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    // --- Real-time Streams ---

    fun observeProfiles(userId: String): Flow<List<HouseholdProfile>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "users/$userId/profiles"
        emitAll(
            db.collection("users").document(userId).collection("profiles")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        HouseholdProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, userId)
                }
        )
    }

    fun observeReadings(userId: String): Flow<List<BloodPressureReading>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "users/$userId/readings"
        emitAll(
            db.collection("users").document(userId).collection("readings")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        BloodPressureReading::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.effectiveTimestampMillis }
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, userId)
                }
        )
    }

    fun observeReminders(userId: String): Flow<List<BpReminder>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "users/$userId/reminders"
        emitAll(
            db.collection("users").document(userId).collection("reminders")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        BpReminder::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(compareBy({ it.hour }, { it.minute }))
                }
                .catch { error ->
                    handleFlowError(error, OperationType.LIST, path, userId)
                }
        )
    }

    private fun handleFlowError(
        error: Throwable,
        op: OperationType,
        path: String,
        expectedUid: String,
    ): Nothing {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
        throw error
    }

    // --- Household Profiles CRUD ---

    suspend fun addProfile(
        userId: String,
        name: String,
        relation: String,
        ageYears: Int,
        colorIndex: Int,
        targetSystolic: Int,
        targetDiastolic: Int,
        notes: String,
    ): Result<String> {
        val trimmedName = name.trim().take(40)
        val trimmedRelation = relation.trim().ifEmpty { "Family" }.take(30)
        val trimmedNotes = notes.trim().take(300)
        var docPath = "users/$userId/profiles"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }
            require(trimmedName.isNotEmpty()) { "Profile name cannot be empty" }
            require(ageYears in 0..130) { "Age must be between 0 and 130" }
            require(targetSystolic in 80..200) { "Target systolic must be 80–200 mmHg" }
            require(targetDiastolic in 40..130) { "Target diastolic must be 40–130 mmHg" }

            val docRef = db.collection("users").document(uid).collection("profiles").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "name" to trimmedName,
                "relation" to trimmedRelation,
                "ageYears" to ageYears.toLong(),
                "colorIndex" to colorIndex.coerceIn(0, 5).toLong(),
                "targetSystolic" to targetSystolic.toLong(),
                "targetDiastolic" to targetDiastolic.toLong(),
                "notes" to trimmedNotes,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateProfile(
        userId: String,
        profileId: String,
        name: String,
        relation: String,
        ageYears: Int,
        colorIndex: Int,
        targetSystolic: Int,
        targetDiastolic: Int,
        notes: String,
    ): Result<Unit> {
        val trimmedName = name.trim().take(40)
        val trimmedRelation = relation.trim().ifEmpty { "Family" }.take(30)
        val trimmedNotes = notes.trim().take(300)
        val docPath = "users/$userId/profiles/$profileId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }
            require(profileId.isNotBlank()) { "Profile ID required" }
            require(trimmedName.isNotEmpty()) { "Profile name cannot be empty" }
            require(ageYears in 0..130) { "Age must be between 0 and 130" }
            require(targetSystolic in 80..200) { "Target systolic must be 80–200 mmHg" }
            require(targetDiastolic in 40..130) { "Target diastolic must be 40–130 mmHg" }

            db.collection("users").document(uid)
                .collection("profiles").document(profileId)
                .update(
                    mapOf(
                        "name" to trimmedName,
                        "relation" to trimmedRelation,
                        "ageYears" to ageYears.toLong(),
                        "colorIndex" to colorIndex.coerceIn(0, 5).toLong(),
                        "targetSystolic" to targetSystolic.toLong(),
                        "targetDiastolic" to targetDiastolic.toLong(),
                        "notes" to trimmedNotes,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteProfileWithData(
        userId: String,
        profileId: String,
        readingIds: List<String>,
        reminderIds: List<String>,
    ): Result<Unit> {
        val docPath = "users/$userId/profiles/$profileId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }
            require(profileId.isNotBlank()) { "Profile ID required" }

            val userRef = db.collection("users").document(uid)
            val batch = db.batch()
            readingIds.forEach { rid ->
                if (rid.isNotBlank()) {
                    batch.delete(userRef.collection("readings").document(rid))
                }
            }
            reminderIds.forEach { remId ->
                if (remId.isNotBlank()) {
                    batch.delete(userRef.collection("reminders").document(remId))
                }
            }
            batch.delete(userRef.collection("profiles").document(profileId))
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- Blood Pressure Readings CRUD ---

    suspend fun addReading(
        userId: String,
        profileId: String,
        systolic: Int,
        diastolic: Int,
        pulse: Int?,
        arm: MeasurementArm,
        posture: MeasurementPosture,
        note: String,
        recordedAtMillis: Long = System.currentTimeMillis(),
    ): Result<Unit> {
        var docPath = "users/$userId/readings"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }
            require(profileId.isNotBlank()) { "Select a household profile first" }
            require(systolic in 40..300) { "Systolic must be 40–300 mmHg" }
            require(diastolic in 20..200) { "Diastolic must be 20–200 mmHg" }
            val normalizedPulse = pulse ?: 0
            require(normalizedPulse == 0 || normalizedPulse in 25..250) {
                "Pulse must be 25–250 bpm or left blank"
            }
            val safeMillis = recordedAtMillis.coerceIn(946684800000L, 4102444800000L)
            val status = classifyBloodPressure(systolic, diastolic)

            val docRef = db.collection("users").document(uid).collection("readings").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "profileId" to profileId,
                "systolic" to systolic.toLong(),
                "diastolic" to diastolic.toLong(),
                "pulse" to normalizedPulse.toLong(),
                "status" to status.name,
                "arm" to arm.name,
                "posture" to posture.name,
                "note" to note.trim().take(300),
                "recordedAtMillis" to safeMillis,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateReading(
        userId: String,
        readingId: String,
        systolic: Int,
        diastolic: Int,
        pulse: Int?,
        arm: MeasurementArm,
        posture: MeasurementPosture,
        note: String,
        recordedAtMillis: Long,
    ): Result<Unit> {
        val docPath = "users/$userId/readings/$readingId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }
            require(readingId.isNotBlank()) { "Reading ID required" }
            require(systolic in 40..300) { "Systolic must be 40–300 mmHg" }
            require(diastolic in 20..200) { "Diastolic must be 20–200 mmHg" }
            val normalizedPulse = pulse ?: 0
            require(normalizedPulse == 0 || normalizedPulse in 25..250) {
                "Pulse must be 25–250 bpm or left blank"
            }
            val safeMillis = recordedAtMillis.coerceIn(946684800000L, 4102444800000L)
            val status = classifyBloodPressure(systolic, diastolic)

            db.collection("users").document(uid)
                .collection("readings").document(readingId)
                .update(
                    mapOf(
                        "systolic" to systolic.toLong(),
                        "diastolic" to diastolic.toLong(),
                        "pulse" to normalizedPulse.toLong(),
                        "status" to status.name,
                        "arm" to arm.name,
                        "posture" to posture.name,
                        "note" to note.trim().take(300),
                        "recordedAtMillis" to safeMillis,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteReading(userId: String, readingId: String): Result<Unit> {
        val docPath = "users/$userId/readings/$readingId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }
            require(readingId.isNotBlank()) { "Reading ID required" }
            db.collection("users").document(uid)
                .collection("readings").document(readingId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- Daily Reminders CRUD ---

    suspend fun addReminder(
        userId: String,
        profileId: String,
        profileName: String,
        label: String,
        hour: Int,
        minute: Int,
    ): Result<BpReminder> {
        var docPath = "users/$userId/reminders"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }
            val trimmedLabel = label.trim().ifEmpty { "Blood Pressure Check" }.take(60)
            val trimmedProfileName = profileName.trim().ifEmpty { "All Household" }.take(40)
            require(hour in 0..23 && minute in 0..59) { "Invalid reminder time" }

            val docRef = db.collection("users").document(uid).collection("reminders").document()
            docPath = docRef.path
            val requestCode = (abs(docRef.id.hashCode()) % 900_000) + 1000
            val payload = mapOf(
                "userId" to uid,
                "profileId" to profileId,
                "profileName" to trimmedProfileName,
                "label" to trimmedLabel,
                "hour" to hour.toLong(),
                "minute" to minute.toLong(),
                "enabled" to true,
                "requestCode" to requestCode.toLong(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(
                BpReminder(
                    id = docRef.id,
                    userId = uid,
                    profileId = profileId,
                    profileName = trimmedProfileName,
                    label = trimmedLabel,
                    hour = hour.toLong(),
                    minute = minute.toLong(),
                    enabled = true,
                    requestCode = requestCode.toLong(),
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleReminder(
        userId: String,
        reminderId: String,
        enabled: Boolean,
    ): Result<Unit> {
        val docPath = "users/$userId/reminders/$reminderId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }
            require(reminderId.isNotBlank()) { "Reminder ID required" }
            db.collection("users").document(uid)
                .collection("reminders").document(reminderId)
                .update(
                    mapOf(
                        "enabled" to enabled,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteReminder(userId: String, reminderId: String): Result<Unit> {
        val docPath = "users/$userId/reminders/$reminderId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }
            require(reminderId.isNotBlank()) { "Reminder ID required" }
            db.collection("users").document(uid)
                .collection("reminders").document(reminderId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
