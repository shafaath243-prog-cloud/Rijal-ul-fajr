package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.data.model.AttendanceRecord
import com.example.data.model.MosqueSettings
import com.example.data.model.UserProfile

@Entity(tableName = "cached_users")
data class CachedUserEntity(
    @PrimaryKey val authUid: String,
    val userId: String,
    val fullName: String,
    val fatherName: String,
    val mobileNumber: String,
    val email: String?,
    val profilePhotoData: String?,
    val registrationDate: String,
    val accountStatus: String,
    val updatedAtMs: Long
) {
    fun toDomain(): UserProfile = UserProfile(
        id = authUid,
        authUid = authUid,
        userId = userId,
        fullName = fullName,
        fatherName = fatherName,
        mobileNumber = mobileNumber,
        email = email,
        profilePhotoData = profilePhotoData,
        registrationDate = registrationDate,
        accountStatus = accountStatus
    )

    companion object {
        fun fromDomain(profile: UserProfile): CachedUserEntity = CachedUserEntity(
            authUid = profile.authUid,
            userId = profile.userId,
            fullName = profile.fullName,
            fatherName = profile.fatherName,
            mobileNumber = profile.mobileNumber,
            email = profile.email,
            profilePhotoData = profile.profilePhotoData,
            registrationDate = profile.registrationDate,
            accountStatus = profile.accountStatus,
            updatedAtMs = System.currentTimeMillis()
        )
    }
}

@Entity(tableName = "local_attendance")
data class LocalAttendanceEntity(
    @PrimaryKey val attendanceDocId: String,
    val authUid: String,
    val userId: String,
    val fullName: String,
    val fatherName: String,
    val mobileNumber: String,
    val attendanceDate: String,
    val attendanceTime: String,
    val localSelfiePath: String?,
    val selfiePhotoData: String,
    val deviceTimestamp: Long,
    val lastTrustedServerTimestampMs: Long,
    val synchronizationStatus: String,
    val verificationStatus: String,
    val locationVerificationStatus: String,
    val distanceMeters: Double?,
    val clockTampered: Boolean,
    val submittedOffline: Boolean,
    val suspiciousReason: String?,
    val adminNotes: String?,
    val retryCount: Int = 0,
    val lastSyncError: String? = null
) {
    fun toDomain(): AttendanceRecord = AttendanceRecord(
        id = attendanceDocId,
        authUid = authUid,
        userId = userId,
        fullName = fullName,
        fatherName = fatherName,
        mobileNumber = mobileNumber,
        attendanceDate = attendanceDate,
        attendanceTime = attendanceTime,
        selfiePhotoData = selfiePhotoData,
        deviceTimestamp = deviceTimestamp,
        lastTrustedServerTimestampMs = lastTrustedServerTimestampMs,
        synchronizationStatus = synchronizationStatus,
        verificationStatus = verificationStatus,
        locationVerificationStatus = locationVerificationStatus,
        distanceMeters = distanceMeters,
        clockTampered = clockTampered,
        submittedOffline = submittedOffline,
        suspiciousReason = suspiciousReason,
        adminNotes = adminNotes
    )

    companion object {
        fun fromDomain(
            record: AttendanceRecord,
            localSelfiePath: String? = null,
            retryCount: Int = 0,
            lastSyncError: String? = null
        ): LocalAttendanceEntity {
            val docId = record.id.ifBlank { "${record.userId}_${record.attendanceDate}" }
            return LocalAttendanceEntity(
                attendanceDocId = docId,
                authUid = record.authUid,
                userId = record.userId,
                fullName = record.fullName,
                fatherName = record.fatherName,
                mobileNumber = record.mobileNumber,
                attendanceDate = record.attendanceDate,
                attendanceTime = record.attendanceTime,
                localSelfiePath = localSelfiePath,
                selfiePhotoData = record.selfiePhotoData,
                deviceTimestamp = record.deviceTimestamp,
                lastTrustedServerTimestampMs = record.lastTrustedServerTimestampMs,
                synchronizationStatus = record.synchronizationStatus,
                verificationStatus = record.verificationStatus,
                locationVerificationStatus = record.locationVerificationStatus,
                distanceMeters = record.distanceMeters,
                clockTampered = record.clockTampered,
                submittedOffline = record.submittedOffline,
                suspiciousReason = record.suspiciousReason,
                adminNotes = record.adminNotes,
                retryCount = retryCount,
                lastSyncError = lastSyncError
            )
        }
    }
}

@Entity(tableName = "local_mosque_settings")
data class LocalMosqueSettingsEntity(
    @PrimaryKey val id: String = "mosque_location",
    val mosqueName: String,
    val mosqueAddress: String,
    val latitude: Double,
    val longitude: Double,
    val permittedRadiusMeters: Double,
    val locationVerificationEnabled: Boolean
) {
    fun toDomain(): MosqueSettings = MosqueSettings(
        id = id,
        mosqueName = mosqueName,
        mosqueAddress = mosqueAddress,
        latitude = latitude,
        longitude = longitude,
        permittedRadiusMeters = permittedRadiusMeters,
        locationVerificationEnabled = locationVerificationEnabled
    )

    companion object {
        fun fromDomain(settings: MosqueSettings): LocalMosqueSettingsEntity =
            LocalMosqueSettingsEntity(
                id = "mosque_location",
                mosqueName = settings.mosqueName,
                mosqueAddress = settings.mosqueAddress,
                latitude = settings.latitude,
                longitude = settings.longitude,
                permittedRadiusMeters = settings.permittedRadiusMeters,
                locationVerificationEnabled = settings.locationVerificationEnabled
            )
    }
}
