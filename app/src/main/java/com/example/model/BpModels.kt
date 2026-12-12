package com.example.model

import androidx.annotation.Keep
import androidx.compose.ui.graphics.Color
import com.example.ui.theme.BpHighAccent
import com.example.ui.theme.BpHighContainer
import com.example.ui.theme.BpHighOnContainer
import com.example.ui.theme.BpHigherNormalAccent
import com.example.ui.theme.BpHigherNormalContainer
import com.example.ui.theme.BpHigherNormalOnContainer
import com.example.ui.theme.BpLowAccent
import com.example.ui.theme.BpLowContainer
import com.example.ui.theme.BpLowOnContainer
import com.example.ui.theme.BpLowerNormalAccent
import com.example.ui.theme.BpLowerNormalContainer
import com.example.ui.theme.BpLowerNormalOnContainer
import com.example.ui.theme.BpNormalAccent
import com.example.ui.theme.BpNormalContainer
import com.example.ui.theme.BpNormalOnContainer
import com.example.ui.theme.BpVeryHighAccent
import com.example.ui.theme.BpVeryHighContainer
import com.example.ui.theme.BpVeryHighOnContainer
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

/**
 * 6-tier blood pressure status indicators covering low through crisis levels.
 */
enum class BpStatus(
    val label: String,
    val clinicalSubtitle: String,
    val thresholdRange: String,
    val guidance: String,
    val accentColor: Color,
    val containerColor: Color,
    val onContainerColor: Color,
    val severityRank: Int,
) {
    LOW(
        label = "Low",
        clinicalSubtitle = "Hypotension",
        thresholdRange = "SYS < 90 or DIA < 60 mmHg",
        guidance = "Below typical resting range. Hydrate, sit or lie down if dizzy, and consult a doctor if symptoms persist.",
        accentColor = BpLowAccent,
        containerColor = BpLowContainer,
        onContainerColor = BpLowOnContainer,
        severityRank = 1
    ),
    LOWER_THAN_NORMAL(
        label = "Lower Than Normal",
        clinicalSubtitle = "Low-Normal Range",
        thresholdRange = "SYS 90–99 or DIA 60–64 mmHg",
        guidance = "Slightly below average resting pressure. Often healthy for fit adults; monitor for lightheadedness.",
        accentColor = BpLowerNormalAccent,
        containerColor = BpLowerNormalContainer,
        onContainerColor = BpLowerNormalOnContainer,
        severityRank = 2
    ),
    NORMAL(
        label = "Normal",
        clinicalSubtitle = "Healthy Optimal",
        thresholdRange = "SYS 100–119 and DIA 65–79 mmHg",
        guidance = "Optimal resting blood pressure. Maintain regular checks, balanced nutrition, and daily activity.",
        accentColor = BpNormalAccent,
        containerColor = BpNormalContainer,
        onContainerColor = BpNormalOnContainer,
        severityRank = 0
    ),
    HIGHER_THAN_NORMAL(
        label = "Higher Than Normal",
        clinicalSubtitle = "Elevated / Stage 1",
        thresholdRange = "SYS 120–139 or DIA 80–89 mmHg",
        guidance = "Above optimal range. Track daily trends, reduce sodium, manage stress, and review with your physician.",
        accentColor = BpHigherNormalAccent,
        containerColor = BpHigherNormalContainer,
        onContainerColor = BpHigherNormalOnContainer,
        severityRank = 3
    ),
    HIGH(
        label = "High",
        clinicalSubtitle = "Stage 2 Hypertension",
        thresholdRange = "SYS 140–179 or DIA 90–119 mmHg",
        guidance = "Consistently high reading. Re-check after 5 minutes of quiet rest and share your report with a doctor.",
        accentColor = BpHighAccent,
        containerColor = BpHighContainer,
        onContainerColor = BpHighOnContainer,
        severityRank = 4
    ),
    VERY_HIGH(
        label = "Very High",
        clinicalSubtitle = "Hypertensive Crisis",
        thresholdRange = "SYS ≥ 180 or DIA ≥ 120 mmHg",
        guidance = "Urgently elevated reading. Rest 5 minutes and re-measure; seek immediate medical care if it stays ≥ 180/120 or you have chest pain/shortness of breath.",
        accentColor = BpVeryHighAccent,
        containerColor = BpVeryHighContainer,
        onContainerColor = BpVeryHighOnContainer,
        severityRank = 5
    );

    companion object {
        fun fromRaw(raw: String?): BpStatus =
            entries.firstOrNull { it.name == raw } ?: NORMAL
    }
}

/**
 * Evaluates systolic & diastolic values into one of the 6 blood pressure status indicators.
 * Clinical precedence prioritizes severe high ranges, then low, then borderline ranges.
 */
fun classifyBloodPressure(systolic: Int, diastolic: Int): BpStatus {
    return when {
        systolic >= 180 || diastolic >= 120 -> BpStatus.VERY_HIGH
        systolic >= 140 || diastolic >= 90 -> BpStatus.HIGH
        systolic < 90 || diastolic < 60 -> BpStatus.LOW
        systolic >= 120 || diastolic >= 80 -> BpStatus.HIGHER_THAN_NORMAL
        systolic < 100 || diastolic < 65 -> BpStatus.LOWER_THAN_NORMAL
        else -> BpStatus.NORMAL
    }
}

enum class MeasurementArm(val displayName: String) {
    LEFT("Left Arm"),
    RIGHT("Right Arm"),
    UNSPECIFIED("Not Noted");

    companion object {
        fun fromRaw(raw: String?): MeasurementArm =
            entries.firstOrNull { it.name == raw } ?: LEFT
    }
}

enum class MeasurementPosture(val displayName: String) {
    SITTING("Sitting"),
    STANDING("Standing"),
    LYING("Lying Down");

    companion object {
        fun fromRaw(raw: String?): MeasurementPosture =
            entries.firstOrNull { it.name == raw } ?: SITTING
    }
}

@Keep
@IgnoreExtraProperties
data class HouseholdProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val relation: String = "Family",
    val ageYears: Long = 0L,
    val colorIndex: Long = 0L,
    val targetSystolic: Long = 120L,
    val targetDiastolic: Long = 80L,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class BloodPressureReading(
    @DocumentId val id: String = "",
    val userId: String = "",
    val profileId: String = "",
    val systolic: Long = 120L,
    val diastolic: Long = 80L,
    val pulse: Long = 0L,
    val status: String = BpStatus.NORMAL.name,
    val arm: String = MeasurementArm.LEFT.name,
    val posture: String = MeasurementPosture.SITTING.name,
    val note: String = "",
    val recordedAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val bpStatus: BpStatus
        get() = BpStatus.fromRaw(status)

    val measurementArm: MeasurementArm
        get() = MeasurementArm.fromRaw(arm)

    val measurementPosture: MeasurementPosture
        get() = MeasurementPosture.fromRaw(posture)

    val effectiveTimestampMillis: Long
        get() = when {
            recordedAtMillis > 0L -> recordedAtMillis
            createdAt != null -> createdAt.toDate().time
            else -> System.currentTimeMillis()
        }
}

@Keep
@IgnoreExtraProperties
data class BpReminder(
    @DocumentId val id: String = "",
    val userId: String = "",
    val profileId: String = "ALL",
    val profileName: String = "All Household",
    val label: String = "Daily Blood Pressure Check",
    val hour: Long = 8L,
    val minute: Long = 0L,
    val enabled: Boolean = true,
    val requestCode: Long = 1001L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)
