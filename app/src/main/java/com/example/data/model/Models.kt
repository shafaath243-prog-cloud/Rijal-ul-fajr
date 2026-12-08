package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class AccountStatus {
    ACTIVE,
    INACTIVE,
    DELETED;

    companion object {
        fun safeValueOf(raw: String?): AccountStatus =
            entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}

enum class VerificationStatus {
    VERIFIED,
    PENDING_VERIFICATION,
    FLAGGED,
    REJECTED;

    companion object {
        fun safeValueOf(raw: String?): VerificationStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING_VERIFICATION
    }
}

enum class SyncStatus(val label: String) {
    SYNCED("Successfully Synced"),
    PENDING_SYNC("Pending Synchronization"),
    SYNC_FAILED("Synchronization Failed"),
    PENDING_ADMIN_VERIFICATION("Pending Admin Verification");

    companion object {
        fun safeValueOf(raw: String?): SyncStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING_SYNC
    }
}

enum class LocationVerificationStatus(val label: String) {
    NOT_REQUIRED("Not Required"),
    WITHIN_RADIUS("Within Mosque Radius"),
    OUTSIDE_RADIUS("Outside Mosque Radius"),
    LOCATION_UNAVAILABLE("GPS Unavailable"),
    PERMISSION_DENIED("Location Permission Denied");

    companion object {
        fun safeValueOf(raw: String?): LocationVerificationStatus =
            entries.firstOrNull { it.name == raw } ?: NOT_REQUIRED
    }
}

enum class AdminRole {
    OWNER,
    ADMIN;

    companion object {
        fun safeValueOf(raw: String?): AdminRole =
            entries.firstOrNull { it.name == raw } ?: ADMIN
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val authUid: String = "",
    val userId: String = "",
    val fullName: String = "",
    val fatherName: String = "",
    val mobileNumber: String = "",
    val email: String? = null,
    val profilePhotoData: String? = null,
    val registrationDate: String = "",
    val accountStatus: String = AccountStatus.ACTIVE.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun statusEnum(): AccountStatus = AccountStatus.safeValueOf(accountStatus)
}

@Keep
@IgnoreExtraProperties
data class AttendanceRecord(
    @DocumentId val id: String = "",
    val authUid: String = "",
    val userId: String = "",
    val fullName: String = "",
    val fatherName: String = "",
    val mobileNumber: String = "",
    val attendanceDate: String = "",
    val attendanceTime: String = "",
    val selfiePhotoData: String = "",
    val deviceTimestamp: Long = 0L,
    val lastTrustedServerTimestampMs: Long = 0L,
    @ServerTimestamp val serverTimestamp: Timestamp? = null,
    val synchronizationStatus: String = SyncStatus.PENDING_SYNC.name,
    val verificationStatus: String = VerificationStatus.PENDING_VERIFICATION.name,
    val locationVerificationStatus: String = LocationVerificationStatus.NOT_REQUIRED.name,
    val distanceMeters: Double? = null,
    val clockTampered: Boolean = false,
    val submittedOffline: Boolean = false,
    val suspiciousReason: String? = null,
    val adminNotes: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun verificationEnum(): VerificationStatus = VerificationStatus.safeValueOf(verificationStatus)
    fun syncEnum(): SyncStatus = SyncStatus.safeValueOf(synchronizationStatus)
    fun locationEnum(): LocationVerificationStatus =
        LocationVerificationStatus.safeValueOf(locationVerificationStatus)
}

@Keep
@IgnoreExtraProperties
data class AdminUser(
    @DocumentId val id: String = "",
    val adminId: String = "",
    val authUid: String = "",
    val name: String = "",
    val email: String = "",
    val role: String = AdminRole.ADMIN.name,
    val accountStatus: String = AccountStatus.ACTIVE.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun roleEnum(): AdminRole = AdminRole.safeValueOf(role)
}

@Keep
@IgnoreExtraProperties
data class AuditLogEntry(
    @DocumentId val id: String = "",
    val adminId: String = "",
    val adminEmail: String = "",
    val action: String = "",
    val affectedUserId: String = "",
    val affectedDocId: String? = null,
    val previousValue: String = "",
    val newValue: String = "",
    @ServerTimestamp val timestamp: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MosqueSettings(
    @DocumentId val id: String = "",
    val mosqueName: String = "Jamia Masjid Al-Fajar",
    val mosqueAddress: String = "Configure Mosque Address",
    val latitude: Double = 33.6844,
    val longitude: Double = 73.0479,
    val permittedRadiusMeters: Double = 150.0,
    val locationVerificationEnabled: Boolean = false,
    val updatedBy: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)
