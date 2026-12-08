package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface UserDao {
    @Query("SELECT * FROM cached_users WHERE authUid = :authUid LIMIT 1")
    fun observeUser(authUid: String): Flow<CachedUserEntity?>

    @Query("SELECT * FROM cached_users WHERE authUid = :authUid LIMIT 1")
    suspend fun getUser(authUid: String): CachedUserEntity?

    @Query("SELECT * FROM cached_users WHERE mobileNumber = :mobile LIMIT 1")
    suspend fun findByMobile(mobile: String): CachedUserEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUser(user: CachedUserEntity)

    @Query("DELETE FROM cached_users WHERE authUid = :authUid")
    suspend fun deleteUser(authUid: String)
}

@Dao
interface AttendanceDao {
    @Query("SELECT * FROM local_attendance WHERE authUid = :authUid ORDER BY attendanceDate DESC, attendanceTime DESC")
    fun observeUserAttendance(authUid: String): Flow<List<LocalAttendanceEntity>>

    @Query("SELECT * FROM local_attendance WHERE authUid = :authUid AND attendanceDate = :date LIMIT 1")
    suspend fun getAttendanceForDate(authUid: String, date: String): LocalAttendanceEntity?

    @Query("SELECT * FROM local_attendance WHERE synchronizationStatus IN ('PENDING_SYNC', 'SYNC_FAILED')")
    suspend fun getPendingSyncRecords(): List<LocalAttendanceEntity>

    @Query("SELECT * FROM local_attendance WHERE authUid = :authUid AND synchronizationStatus IN ('PENDING_SYNC', 'SYNC_FAILED')")
    fun observePendingForUser(authUid: String): Flow<List<LocalAttendanceEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: LocalAttendanceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(records: List<LocalAttendanceEntity>)
}

@Dao
interface SettingsDao {
    @Query("SELECT * FROM local_mosque_settings WHERE id = 'mosque_location' LIMIT 1")
    fun observeMosqueSettings(): Flow<LocalMosqueSettingsEntity?>

    @Query("SELECT * FROM local_mosque_settings WHERE id = 'mosque_location' LIMIT 1")
    suspend fun getMosqueSettings(): LocalMosqueSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMosqueSettings(settings: LocalMosqueSettingsEntity)
}
