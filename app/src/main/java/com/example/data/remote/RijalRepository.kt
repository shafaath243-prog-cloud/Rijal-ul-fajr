package com.example.data.remote

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.SystemClock
import com.example.R
import com.example.data.local.CachedUserEntity
import com.example.data.local.LocalAttendanceEntity
import com.example.data.local.LocalMosqueSettingsEntity
import com.example.data.local.RijalDatabase
import com.example.data.local.SessionPreferences
import com.example.data.model.AccountStatus
import com.example.data.model.AdminRole
import com.example.data.model.AdminUser
import com.example.data.model.AttendanceRecord
import com.example.data.model.AuditLogEntry
import com.example.data.model.LocationVerificationStatus
import com.example.data.model.MosqueSettings
import com.example.data.model.SyncStatus
import com.example.data.model.UserProfile
import com.example.data.model.VerificationStatus
import com.example.domain.time.FajrTimeEngine
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

class RijalRepository(
    private val db: FirebaseFirestore,
    private val localDb: RijalDatabase,
    private val sessionPrefs: SessionPreferences,
    private val appContext: Context,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        localDb = RijalDatabase.getInstance(context.applicationContext),
        sessionPrefs = SessionPreferences(context.applicationContext),
        appContext = context.applicationContext
    )

    companion object {
        const val BOOTSTRAP_OWNER_EMAIL = "shafaath243@gmail.com"
    }

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun isNetworkAvailable(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    fun normalizeMobileKey(raw: String): String = raw.filter { it.isDigit() }

    // --- TIME ANCHOR SYNC ---

    suspend fun syncServerTimeAnchor(): Result<Long> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "time_sync/$uid"
        return try {
            val docRef = db.collection("time_sync").document(uid)
            docRef.set(
                mapOf(
                    "authUid" to uid,
                    "serverTime" to FieldValue.serverTimestamp()
                )
            ).await()
            val snap = docRef.get(Source.SERVER).await()
            val serverTs = snap.getTimestamp("serverTime")?.toDate()?.time
                ?: throw IllegalStateException("Server timestamp unavailable")
            val elapsed = SystemClock.elapsedRealtime()
            val wall = System.currentTimeMillis()
            sessionPrefs.saveTimeAnchor(serverTs, elapsed, wall)
            Result.success(serverTs)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- USER PROFILE & REGISTRATION ---

    fun observeUserProfile(uid: String): Flow<UserProfile?> = flow {
        require(uid.isNotBlank()) { "User UID required" }
        val localFlow = localDb.userDao().observeUser(uid).map { it?.toDomain() }
        val remoteFlow = db.collection("users").document(uid)
            .snapshots()
            .map { snap ->
                if (snap.exists()) {
                    val profile = snap.toObject(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    if (profile != null) {
                        localDb.userDao().upsertUser(CachedUserEntity.fromDomain(profile))
                    }
                    profile
                } else {
                    null
                }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) {
                    handleFirestoreError(firestoreError ?: error, OperationType.GET, "users/$uid")
                }
                emit(localDb.userDao().getUser(uid)?.toDomain())
            }
        emitAll(
            combine(localFlow, remoteFlow) { local, remote ->
                remote ?: local
            }
        )
    }

    suspend fun registerUser(
        fullName: String,
        fatherName: String,
        mobileNumber: String,
        email: String?,
        passcode: String,
        rememberMe: Boolean,
        profilePhotoData: String?
    ): Result<UserProfile> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }

        val cleanName = fullName.trim()
        val cleanFather = fatherName.trim()
        val cleanMobile = mobileNumber.trim()
        val mobileKey = normalizeMobileKey(cleanMobile)
        val cleanEmail = email?.trim()?.takeIf { it.isNotBlank() }

        if (cleanName.length !in 2..80) return Result.failure(IllegalArgumentException("Full Name must be 2–80 characters."))
        if (cleanFather.length !in 2..80) return Result.failure(IllegalArgumentException("Father's Name must be 2–80 characters."))
        if (mobileKey.length !in 7..18) return Result.failure(IllegalArgumentException("Enter a valid mobile number (7–18 digits)."))

        val regDatePkt = FajrTimeEngine.formatPktDateKey(System.currentTimeMillis())

        return try {
            val existingUser = db.collection("users").document(uid).get().await()
            if (existingUser.exists()) {
                val profile = existingUser.toObject(
                    UserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                if (profile != null) {
                    localDb.userDao().upsertUser(CachedUserEntity.fromDomain(profile))
                    return Result.success(profile)
                }
            }

            val counterRef = db.collection("system_config").document("user_counter")
            val mobileRef = db.collection("mobile_registry").document(mobileKey)
            val userRef = db.collection("users").document(uid)

            val createdProfile = db.runTransaction { tx ->
                val mobileSnap = tx.get(mobileRef)
                if (mobileSnap.exists()) {
                    throw IllegalStateException("This mobile number is already registered to another account.")
                }

                val counterSnap = tx.get(counterRef)
                val currentSeq = if (counterSnap.exists()) {
                    (counterSnap.getLong("lastSequence") ?: 0L)
                } else {
                    0L
                }
                val nextSeq = currentSeq + 1L
                val generatedUserId = String.format(Locale.US, "FA-%05d", nextSeq)

                val counterPayload = mapOf(
                    "lastSequence" to nextSeq,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (counterSnap.exists()) {
                    tx.update(counterRef, counterPayload)
                } else {
                    tx.set(counterRef, counterPayload)
                }

                tx.set(
                    mobileRef,
                    mapOf(
                        "authUid" to uid,
                        "userId" to generatedUserId,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                val userPayload = mapOf(
                    "authUid" to uid,
                    "userId" to generatedUserId,
                    "fullName" to cleanName,
                    "fatherName" to cleanFather,
                    "mobileNumber" to cleanMobile,
                    "email" to cleanEmail,
                    "profilePhotoData" to profilePhotoData?.takeIf { it.length <= 220000 },
                    "registrationDate" to regDatePkt,
                    "accountStatus" to AccountStatus.ACTIVE.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>

                tx.set(userRef, userPayload)

                UserProfile(
                    id = uid,
                    authUid = uid,
                    userId = generatedUserId,
                    fullName = cleanName,
                    fatherName = cleanFather,
                    mobileNumber = cleanMobile,
                    email = cleanEmail,
                    profilePhotoData = profilePhotoData,
                    registrationDate = regDatePkt,
                    accountStatus = AccountStatus.ACTIVE.name
                )
            }.await()

            localDb.userDao().upsertUser(CachedUserEntity.fromDomain(createdProfile))
            sessionPrefs.saveLocalCredentials(cleanMobile, passcode, rememberMe)
            Result.success(createdProfile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun updateOwnProfile(
        uid: String,
        fullName: String,
        fatherName: String,
        email: String?,
        profilePhotoData: String?
    ): Result<Unit> {
        val path = "users/$uid"
        return try {
            val currentUid = requireUserId()
            check(currentUid == uid) { "Cannot update another user's profile." }
            val cleanName = fullName.trim()
            val cleanFather = fatherName.trim()
            require(cleanName.length in 2..80) { "Full Name must be 2–80 characters." }
            require(cleanFather.length in 2..80) { "Father's Name must be 2–80 characters." }

            val updates = mutableMapOf<String, Any>(
                "fullName" to cleanName,
                "fatherName" to cleanFather,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            email?.trim()?.takeIf { it.isNotBlank() }?.let { updates["email"] = it }
            profilePhotoData?.takeIf { it.length <= 220000 }?.let { updates["profilePhotoData"] = it }

            db.collection("users").document(uid).update(updates).await()
            localDb.userDao().getUser(uid)?.let { cached ->
                localDb.userDao().upsertUser(
                    cached.copy(
                        fullName = cleanName,
                        fatherName = cleanFather,
                        email = email?.trim() ?: cached.email,
                        profilePhotoData = profilePhotoData ?: cached.profilePhotoData,
                        updatedAtMs = System.currentTimeMillis()
                    )
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- ATTENDANCE (OFFLINE-FIRST + SYNC) ---

    fun observeUserAttendance(uid: String): Flow<List<AttendanceRecord>> = flow {
        require(uid.isNotBlank()) { "User UID required" }
        val localFlow = localDb.attendanceDao().observeUserAttendance(uid).map { list ->
            list.map { it.toDomain() }
        }
        val remoteFlow = db.collection("attendance")
            .whereEqualTo("authUid", uid)
            .snapshots()
            .map { snap ->
                val list = snap.toObjects(
                    AttendanceRecord::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                localDb.attendanceDao().upsertAll(list.map { LocalAttendanceEntity.fromDomain(it) })
                list
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) {
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, "attendance")
                }
                emit(emptyList())
            }

        emitAll(
            combine(localFlow, remoteFlow) { local, remote ->
                val merged = LinkedHashMap<String, AttendanceRecord>()
                remote.forEach { r ->
                    val key = r.id.ifBlank { "${r.userId}_${r.attendanceDate}" }
                    merged[key] = r
                }
                local.forEach { l ->
                    val key = l.id.ifBlank { "${l.userId}_${l.attendanceDate}" }
                    if (!merged.containsKey(key) ||
                        l.synchronizationStatus == SyncStatus.PENDING_SYNC.name ||
                        l.synchronizationStatus == SyncStatus.SYNC_FAILED.name
                    ) {
                        merged[key] = l
                    }
                }
                merged.values.sortedWith(
                    compareByDescending<AttendanceRecord> { it.attendanceDate }
                        .thenByDescending { it.attendanceTime }
                )
            }
        )
    }

    fun observeLocalAttendanceEntities(uid: String): Flow<List<LocalAttendanceEntity>> =
        localDb.attendanceDao().observeUserAttendance(uid)

    suspend fun submitAttendance(
        user: UserProfile,
        selfieBase64: String,
        localSelfiePath: String,
        attendanceDate: String,
        attendanceTime: String,
        deviceTimestampMs: Long,
        lastTrustedServerTimestampMs: Long,
        clockTampered: Boolean,
        tamperReason: String?,
        locationStatus: LocationVerificationStatus,
        distanceMeters: Double?,
        locationNote: String?
    ): Result<AttendanceRecord> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }

        if (user.statusEnum() != AccountStatus.ACTIVE) {
            return Result.failure(IllegalStateException("Your account is deactivated. Contact the administrator."))
        }
        if (selfieBase64.length < 10) {
            return Result.failure(IllegalArgumentException("A fresh selfie photo is required."))
        }

        val docId = "${user.userId}_$attendanceDate"
        val existingLocal = localDb.attendanceDao().getAttendanceForDate(uid, attendanceDate)
        if (existingLocal != null) {
            return Result.failure(IllegalStateException("Attendance for $attendanceDate has already been recorded."))
        }

        val online = isNetworkAvailable()
        val suspiciousReasons = listOfNotNull(tamperReason, locationNote)
        val combinedSuspicious = suspiciousReasons.joinToString(" | ").takeIf { it.isNotBlank() }

        val verificationStatus = when {
            !online -> VerificationStatus.PENDING_VERIFICATION
            clockTampered || locationStatus == LocationVerificationStatus.OUTSIDE_RADIUS ||
                locationStatus == LocationVerificationStatus.PERMISSION_DENIED -> VerificationStatus.FLAGGED
            else -> VerificationStatus.VERIFIED
        }

        val initialSyncStatus = when {
            !online -> SyncStatus.PENDING_SYNC
            verificationStatus == VerificationStatus.FLAGGED -> SyncStatus.PENDING_ADMIN_VERIFICATION
            else -> SyncStatus.SYNCED
        }

        val localEntity = LocalAttendanceEntity(
            attendanceDocId = docId,
            authUid = uid,
            userId = user.userId,
            fullName = user.fullName,
            fatherName = user.fatherName,
            mobileNumber = user.mobileNumber,
            attendanceDate = attendanceDate,
            attendanceTime = attendanceTime,
            localSelfiePath = localSelfiePath,
            selfiePhotoData = selfieBase64,
            deviceTimestamp = deviceTimestampMs,
            lastTrustedServerTimestampMs = lastTrustedServerTimestampMs,
            synchronizationStatus = if (online) initialSyncStatus.name else SyncStatus.PENDING_SYNC.name,
            verificationStatus = verificationStatus.name,
            locationVerificationStatus = locationStatus.name,
            distanceMeters = distanceMeters,
            clockTampered = clockTampered,
            submittedOffline = !online,
            suspiciousReason = combinedSuspicious,
            adminNotes = null
        )

        // Save locally first (offline-first durability)
        localDb.attendanceDao().upsert(localEntity)

        if (!online) {
            return Result.success(localEntity.toDomain())
        }

        return try {
            val remoteCheck = db.collection("attendance").document(docId).get(Source.SERVER).await()
            if (remoteCheck.exists()) {
                val serverRec = remoteCheck.toObject(
                    AttendanceRecord::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                if (serverRec != null) {
                    localDb.attendanceDao().upsert(LocalAttendanceEntity.fromDomain(serverRec, localSelfiePath))
                }
                return Result.failure(IllegalStateException("Attendance for $attendanceDate already exists on server."))
            }

            val payload = buildAttendanceMap(localEntity)
            db.collection("attendance").document(docId).set(payload).await()
            Result.success(localEntity.toDomain())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "attendance/$docId")
            // Keep locally queued as PENDING_SYNC / SYNC_FAILED instead of losing the record!
            val updated = localEntity.copy(
                submittedOffline = true,
                verificationStatus = VerificationStatus.PENDING_VERIFICATION.name,
                synchronizationStatus = SyncStatus.PENDING_SYNC.name,
                lastSyncError = e.localizedMessage
            )
            localDb.attendanceDao().upsert(updated)
            Result.success(updated.toDomain())
        }
    }

    suspend fun syncPendingQueue(): Result<Int> {
        if (!isNetworkAvailable()) {
            return Result.failure(IllegalStateException("Internet unavailable. Records remain safely queued offline."))
        }
        val pending = localDb.attendanceDao().getPendingSyncRecords()
        var syncedCount = 0

        for (item in pending) {
            val docId = item.attendanceDocId
            try {
                val existing = db.collection("attendance").document(docId).get(Source.SERVER).await()
                if (existing.exists()) {
                    // Conflict detected: server already has record for this user + date
                    val serverRec = existing.toObject(
                        AttendanceRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    if (serverRec != null) {
                        localDb.attendanceDao().upsert(
                            LocalAttendanceEntity.fromDomain(serverRec, item.localSelfiePath)
                        )
                    }
                    syncedCount++
                    continue
                }

                // Offline submissions NEVER self-mark VERIFIED; always pending admin verification
                val uploadEntity = item.copy(
                    submittedOffline = true,
                    verificationStatus = if (item.clockTampered ||
                        item.locationVerificationStatus == LocationVerificationStatus.OUTSIDE_RADIUS.name
                    ) {
                        VerificationStatus.FLAGGED.name
                    } else {
                        VerificationStatus.PENDING_VERIFICATION.name
                    },
                    synchronizationStatus = SyncStatus.PENDING_ADMIN_VERIFICATION.name
                )

                db.collection("attendance").document(docId).set(buildAttendanceMap(uploadEntity)).await()
                localDb.attendanceDao().upsert(uploadEntity.copy(lastSyncError = null))
                syncedCount++
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.CREATE, "attendance/$docId")
                localDb.attendanceDao().upsert(
                    item.copy(
                        synchronizationStatus = SyncStatus.SYNC_FAILED.name,
                        retryCount = item.retryCount + 1,
                        lastSyncError = e.localizedMessage ?: "Sync error"
                    )
                )
            }
        }
        return Result.success(syncedCount)
    }

    private fun buildAttendanceMap(entity: LocalAttendanceEntity): Map<String, Any> {
        return mapOf(
            "authUid" to entity.authUid,
            "userId" to entity.userId,
            "fullName" to entity.fullName,
            "fatherName" to entity.fatherName,
            "mobileNumber" to entity.mobileNumber,
            "attendanceDate" to entity.attendanceDate,
            "attendanceTime" to entity.attendanceTime,
            "selfiePhotoData" to entity.selfiePhotoData,
            "deviceTimestamp" to entity.deviceTimestamp,
            "lastTrustedServerTimestampMs" to entity.lastTrustedServerTimestampMs,
            "serverTimestamp" to FieldValue.serverTimestamp(),
            "synchronizationStatus" to entity.synchronizationStatus,
            "verificationStatus" to entity.verificationStatus,
            "locationVerificationStatus" to entity.locationVerificationStatus,
            "distanceMeters" to entity.distanceMeters,
            "clockTampered" to entity.clockTampered,
            "submittedOffline" to entity.submittedOffline,
            "suspiciousReason" to entity.suspiciousReason,
            "adminNotes" to entity.adminNotes,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null } as Map<String, Any>
    }

    // --- MOSQUE SETTINGS ---

    fun observeMosqueSettings(): Flow<MosqueSettings> = flow {
        val localFlow = localDb.settingsDao().observeMosqueSettings().map {
            it?.toDomain() ?: MosqueSettings()
        }
        val remoteFlow = db.collection("settings").document("mosque_location")
            .snapshots()
            .map { snap ->
                if (snap.exists()) {
                    val settings = snap.toObject(
                        MosqueSettings::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ) ?: MosqueSettings()
                    localDb.settingsDao().upsertMosqueSettings(LocalMosqueSettingsEntity.fromDomain(settings))
                    settings
                } else {
                    localDb.settingsDao().getMosqueSettings()?.toDomain() ?: MosqueSettings()
                }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser != null) {
                    handleFirestoreError(firestoreError ?: error, OperationType.GET, "settings/mosque_location")
                }
                emit(localDb.settingsDao().getMosqueSettings()?.toDomain() ?: MosqueSettings())
            }
        emitAll(
            combine(localFlow, remoteFlow) { local, remote ->
                remote
            }
        )
    }

    suspend fun getCachedOrRemoteMosqueSettings(): MosqueSettings {
        val local = localDb.settingsDao().getMosqueSettings()?.toDomain()
        if (!isNetworkAvailable()) return local ?: MosqueSettings()
        return try {
            val snap = db.collection("settings").document("mosque_location").get().await()
            if (snap.exists()) {
                val settings = snap.toObject(
                    MosqueSettings::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: MosqueSettings()
                localDb.settingsDao().upsertMosqueSettings(LocalMosqueSettingsEntity.fromDomain(settings))
                settings
            } else {
                local ?: MosqueSettings()
            }
        } catch (_: Exception) {
            local ?: MosqueSettings()
        }
    }

    // --- ADMIN ROLE & DATA STREAMS ---

    suspend fun checkIsAdmin(uid: String, email: String?, emailVerified: Boolean): Boolean {
        if (email == BOOTSTRAP_OWNER_EMAIL && emailVerified) return true
        return try {
            val doc = db.collection("admins").document(uid).get().await()
            doc.exists() && doc.getString("accountStatus") == AccountStatus.ACTIVE.name
        } catch (_: Exception) {
            false
        }
    }

    suspend fun checkIsOwner(uid: String, email: String?, emailVerified: Boolean): Boolean {
        if (email == BOOTSTRAP_OWNER_EMAIL && emailVerified) return true
        return try {
            val doc = db.collection("admins").document(uid).get().await()
            doc.exists() &&
                doc.getString("role") == AdminRole.OWNER.name &&
                doc.getString("accountStatus") == AccountStatus.ACTIVE.name
        } catch (_: Exception) {
            false
        }
    }

    private fun <T> Flow<T>.safeAdminSnapshotCatch(path: String): Flow<T> =
        this.catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            if (auth.currentUser != null) {
                handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
            }
            throw error
        }

    fun observeAllUsers(): Flow<List<UserProfile>> =
        db.collection("users")
            .snapshots()
            .map { snap ->
                snap.toObjects(
                    UserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedBy { it.userId }
            }
            .safeAdminSnapshotCatch("users")

    fun observeAllAttendance(): Flow<List<AttendanceRecord>> =
        db.collection("attendance")
            .snapshots()
            .map { snap ->
                snap.toObjects(
                    AttendanceRecord::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedWith(
                    compareByDescending<AttendanceRecord> { it.attendanceDate }
                        .thenByDescending { it.attendanceTime }
                )
            }
            .safeAdminSnapshotCatch("attendance")

    fun observeAuditLogs(): Flow<List<AuditLogEntry>> =
        db.collection("audit_logs")
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .limit(200)
            .snapshots()
            .map { snap ->
                snap.toObjects(
                    AuditLogEntry::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            .safeAdminSnapshotCatch("audit_logs")

    fun observeAdmins(): Flow<List<AdminUser>> =
        db.collection("admins")
            .snapshots()
            .map { snap ->
                snap.toObjects(
                    AdminUser::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            .safeAdminSnapshotCatch("admins")

    // --- ADMIN MUTATIONS ---

    suspend fun updateUserAccountStatus(
        targetUser: UserProfile,
        newStatus: AccountStatus
    ): Result<Unit> {
        val path = "users/${targetUser.authUid}"
        return try {
            val adminUid = requireUserId()
            val adminEmail = auth.currentUser?.email ?: adminUid
            val prevStatus = targetUser.accountStatus

            db.collection("users").document(targetUser.authUid).update(
                mapOf(
                    "accountStatus" to newStatus.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            writeAuditLog(
                adminUid = adminUid,
                adminEmail = adminEmail,
                action = if (newStatus == AccountStatus.ACTIVE) "REACTIVATE_USER" else "DEACTIVATE_USER",
                affectedUserId = targetUser.userId,
                affectedDocId = targetUser.authUid,
                previousValue = prevStatus,
                newValue = newStatus.name
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Deletes user profile and frees mobile lock while preserving all historical attendance records
     * per the Permanent Data Requirement.
     */
    suspend fun deleteUserAccountPreservingHistory(targetUser: UserProfile): Result<Unit> {
        val path = "users/${targetUser.authUid}"
        return try {
            val adminUid = requireUserId()
            val adminEmail = auth.currentUser?.email ?: adminUid
            val mobileKey = normalizeMobileKey(targetUser.mobileNumber)

            db.collection("users").document(targetUser.authUid).delete().await()
            if (mobileKey.isNotBlank()) {
                runCatching {
                    db.collection("mobile_registry").document(mobileKey).delete().await()
                }
            }

            writeAuditLog(
                adminUid = adminUid,
                adminEmail = adminEmail,
                action = "DELETE_USER_ACCOUNT",
                affectedUserId = targetUser.userId,
                affectedDocId = targetUser.authUid,
                previousValue = "${targetUser.fullName} (${targetUser.accountStatus})",
                newValue = "ACCOUNT_DELETED (ATTENDANCE_PRESERVED)"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun reviewAttendance(
        record: AttendanceRecord,
        newStatus: VerificationStatus,
        adminNotes: String
    ): Result<Unit> {
        val docId = record.id.ifBlank { "${record.userId}_${record.attendanceDate}" }
        val path = "attendance/$docId"
        return try {
            val adminUid = requireUserId()
            val adminEmail = auth.currentUser?.email ?: adminUid
            val syncStatus = if (newStatus == VerificationStatus.VERIFIED || newStatus == VerificationStatus.REJECTED) {
                SyncStatus.SYNCED.name
            } else {
                SyncStatus.PENDING_ADMIN_VERIFICATION.name
            }

            val updates = mutableMapOf<String, Any>(
                "verificationStatus" to newStatus.name,
                "synchronizationStatus" to syncStatus,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (adminNotes.isNotBlank()) {
                updates["adminNotes"] = adminNotes.trim().take(500)
            }

            db.collection("attendance").document(docId).update(updates).await()

            writeAuditLog(
                adminUid = adminUid,
                adminEmail = adminEmail,
                action = "REVIEW_ATTENDANCE",
                affectedUserId = record.userId,
                affectedDocId = docId,
                previousValue = record.verificationStatus,
                newValue = "${newStatus.name} ($adminNotes)".take(280)
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveMosqueSettings(settings: MosqueSettings): Result<Unit> {
        val path = "settings/mosque_location"
        return try {
            val adminUid = requireUserId()
            val adminEmail = auth.currentUser?.email ?: adminUid
            val payload = mapOf(
                "mosqueName" to settings.mosqueName.trim(),
                "mosqueAddress" to settings.mosqueAddress.trim(),
                "latitude" to settings.latitude,
                "longitude" to settings.longitude,
                "permittedRadiusMeters" to settings.permittedRadiusMeters.coerceIn(10.0, 5000.0),
                "locationVerificationEnabled" to settings.locationVerificationEnabled,
                "updatedBy" to adminEmail,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("settings").document("mosque_location").set(payload).await()
            localDb.settingsDao().upsertMosqueSettings(LocalMosqueSettingsEntity.fromDomain(settings))

            writeAuditLog(
                adminUid = adminUid,
                adminEmail = adminEmail,
                action = "UPDATE_MOSQUE_SETTINGS",
                affectedUserId = "SYSTEM",
                affectedDocId = "mosque_location",
                previousValue = "Updated",
                newValue = "${settings.mosqueName} | radius=${settings.permittedRadiusMeters.toInt()}m | enabled=${settings.locationVerificationEnabled}"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun addAdminAccount(
        targetAuthUid: String,
        name: String,
        email: String,
        role: AdminRole
    ): Result<Unit> {
        val cleanUid = targetAuthUid.trim()
        val path = "admins/$cleanUid"
        return try {
            val actorUid = requireUserId()
            val actorEmail = auth.currentUser?.email ?: actorUid
            require(cleanUid.isNotBlank()) { "Target Firebase Auth UID is required." }
            require(name.trim().length >= 2) { "Admin name is required." }
            require(email.trim().length >= 5) { "Valid email is required." }

            val payload = mapOf(
                "adminId" to "ADM-${cleanUid.take(6).uppercase(Locale.US)}",
                "authUid" to cleanUid,
                "name" to name.trim(),
                "email" to email.trim(),
                "role" to role.name,
                "accountStatus" to AccountStatus.ACTIVE.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("admins").document(cleanUid).set(payload).await()

            writeAuditLog(
                adminUid = actorUid,
                adminEmail = actorEmail,
                action = "ADD_ADMIN",
                affectedUserId = cleanUid,
                affectedDocId = cleanUid,
                previousValue = "NONE",
                newValue = "${email.trim()} (${role.name})"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleAdminStatus(admin: AdminUser): Result<Unit> {
        val path = "admins/${admin.authUid}"
        return try {
            val actorUid = requireUserId()
            val actorEmail = auth.currentUser?.email ?: actorUid
            val nextStatus = if (admin.accountStatus == AccountStatus.ACTIVE.name) {
                AccountStatus.INACTIVE.name
            } else {
                AccountStatus.ACTIVE.name
            }
            db.collection("admins").document(admin.authUid).update(
                mapOf(
                    "accountStatus" to nextStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            writeAuditLog(
                adminUid = actorUid,
                adminEmail = actorEmail,
                action = "TOGGLE_ADMIN_STATUS",
                affectedUserId = admin.adminId,
                affectedDocId = admin.authUid,
                previousValue = admin.accountStatus,
                newValue = nextStatus
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun restoreFromBackupJson(jsonText: String): Result<Pair<Int, Int>> {
        return try {
            val adminUid = requireUserId()
            val adminEmail = auth.currentUser?.email ?: adminUid
            val root = JSONObject(jsonText)

            var restoredSettings = 0
            if (root.has("mosqueSettings")) {
                val s = root.getJSONObject("mosqueSettings")
                val settings = MosqueSettings(
                    mosqueName = s.optString("mosqueName", "Jamia Masjid Al-Fajar"),
                    mosqueAddress = s.optString("mosqueAddress", ""),
                    latitude = s.optDouble("latitude", 33.6844),
                    longitude = s.optDouble("longitude", 73.0479),
                    permittedRadiusMeters = s.optDouble("permittedRadiusMeters", 150.0),
                    locationVerificationEnabled = s.optBoolean("locationVerificationEnabled", false)
                )
                saveMosqueSettings(settings)
                restoredSettings = 1
            }

            var restoredAttendance = 0
            if (root.has("attendance")) {
                val attArr = root.getJSONArray("attendance")
                for (i in 0 until attArr.length()) {
                    val obj = attArr.getJSONObject(i)
                    val docId = obj.getString("id")
                    val existing = db.collection("attendance").document(docId).get().await()
                    if (!existing.exists()) {
                        val payload = mutableMapOf<String, Any>(
                            "authUid" to obj.getString("authUid"),
                            "userId" to obj.getString("userId"),
                            "fullName" to obj.getString("fullName"),
                            "fatherName" to obj.getString("fatherName"),
                            "mobileNumber" to obj.getString("mobileNumber"),
                            "attendanceDate" to obj.getString("attendanceDate"),
                            "attendanceTime" to obj.getString("attendanceTime"),
                            "selfiePhotoData" to obj.getString("selfiePhotoData"),
                            "deviceTimestamp" to obj.getLong("deviceTimestamp"),
                            "lastTrustedServerTimestampMs" to obj.optLong("lastTrustedServerTimestampMs", 0L),
                            "serverTimestamp" to FieldValue.serverTimestamp(),
                            "synchronizationStatus" to obj.optString("synchronizationStatus", SyncStatus.SYNCED.name),
                            "verificationStatus" to obj.optString("verificationStatus", VerificationStatus.PENDING_VERIFICATION.name),
                            "locationVerificationStatus" to obj.optString("locationVerificationStatus", LocationVerificationStatus.NOT_REQUIRED.name),
                            "clockTampered" to obj.optBoolean("clockTampered", false),
                            "submittedOffline" to obj.optBoolean("submittedOffline", false),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        if (obj.has("distanceMeters")) {
                            payload["distanceMeters"] = obj.getDouble("distanceMeters")
                        }
                        if (obj.has("suspiciousReason")) {
                            payload["suspiciousReason"] = obj.getString("suspiciousReason")
                        }
                        if (obj.has("adminNotes")) {
                            payload["adminNotes"] = obj.getString("adminNotes")
                        }
                        db.collection("attendance").document(docId).set(payload).await()
                        restoredAttendance++
                    }
                }
            }

            writeAuditLog(
                adminUid = adminUid,
                adminEmail = adminEmail,
                action = "BACKUP_RESTORE",
                affectedUserId = "SYSTEM",
                affectedDocId = "restore",
                previousValue = "Backup import",
                newValue = "Restored $restoredAttendance attendance records, $restoredSettings settings"
            )
            Result.success(restoredAttendance to restoredSettings)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "backup_restore")
            Result.failure(e)
        }
    }

    private suspend fun writeAuditLog(
        adminUid: String,
        adminEmail: String,
        action: String,
        affectedUserId: String,
        affectedDocId: String?,
        previousValue: String,
        newValue: String
    ) {
        val logId = "log_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}"
        val payload = mapOf(
            "adminId" to adminUid,
            "adminEmail" to adminEmail.take(120),
            "action" to action.take(80),
            "affectedUserId" to affectedUserId.take(64),
            "affectedDocId" to affectedDocId?.take(128),
            "previousValue" to previousValue.take(300),
            "newValue" to newValue.take(300),
            "timestamp" to FieldValue.serverTimestamp()
        ).filterValues { it != null } as Map<String, Any>

        runCatching {
            db.collection("audit_logs").document(logId).set(payload).await()
        }.onFailure { e ->
            handleFirestoreError(e, OperationType.CREATE, "audit_logs/$logId")
        }
    }
}
