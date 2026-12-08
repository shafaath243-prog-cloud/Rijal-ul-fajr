package com.example.ui.viewmodel

import android.content.Context
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.LocalAttendanceEntity
import com.example.data.local.SessionConfig
import com.example.data.local.SessionPreferences
import com.example.data.local.TimeAnchor
import com.example.data.model.AttendanceRecord
import com.example.data.model.MosqueSettings
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.remote.RijalRepository
import com.example.domain.location.LocationCheckResult
import com.example.domain.location.LocationVerifier
import com.example.domain.time.FajrTimeEngine
import com.example.domain.time.FajrWindowState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class UserViewModel(
    private val repository: RijalRepository,
    private val sessionPrefs: SessionPreferences,
    val currentUserId: String,
    private val appContext: Context
) : ViewModel() {

    val userProfileState: StateFlow<UiState<UserProfile?>> =
        repository.observeUserProfile(currentUserId)
            .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                emit(UiState.Error((firestoreError ?: error).message ?: "Failed to load profile"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val attendanceState: StateFlow<UiState<List<AttendanceRecord>>> =
        repository.observeUserAttendance(currentUserId)
            .map<List<AttendanceRecord>, UiState<List<AttendanceRecord>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                emit(UiState.Error((firestoreError ?: error).message ?: "Failed to load attendance"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val localAttendanceEntities: StateFlow<List<LocalAttendanceEntity>> =
        repository.observeLocalAttendanceEntities(currentUserId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val mosqueSettings: StateFlow<MosqueSettings> =
        repository.observeMosqueSettings()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), MosqueSettings())

    val sessionConfig: StateFlow<SessionConfig> =
        sessionPrefs.sessionConfigFlow
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), SessionConfig())

    private val _timeAnchor = MutableStateFlow(TimeAnchor())
    private val _isOnlineWithFreshTime = MutableStateFlow(false)
    private val _tickFlow = MutableStateFlow(System.currentTimeMillis())

    val fajrWindowState: StateFlow<FajrWindowState> = combine(
        _tickFlow,
        _timeAnchor,
        _isOnlineWithFreshTime
    ) { wallMs, anchor, freshOnline ->
        FajrTimeEngine.evaluateWindow(
            deviceWallMs = wallMs,
            deviceElapsedMs = SystemClock.elapsedRealtime(),
            anchor = anchor,
            isOnlineWithFreshServerTime = freshOnline
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = FajrTimeEngine.evaluateWindow(
            deviceWallMs = System.currentTimeMillis(),
            deviceElapsedMs = SystemClock.elapsedRealtime(),
            anchor = TimeAnchor(),
            isOnlineWithFreshServerTime = false
        )
    )

    private val _isOnline = MutableStateFlow(repository.isNetworkAvailable())
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _lastRecordedAttendance = MutableStateFlow<AttendanceRecord?>(null)
    val lastRecordedAttendance: StateFlow<AttendanceRecord?> = _lastRecordedAttendance.asStateFlow()

    private val _localUnlocked = MutableStateFlow(true)
    val localUnlocked: StateFlow<Boolean> = _localUnlocked.asStateFlow()

    init {
        viewModelScope.launch {
            sessionPrefs.timeAnchorFlow.collect { _timeAnchor.value = it }
        }
        viewModelScope.launch {
            val cfg = sessionPrefs.getSessionConfig()
            if (cfg.localPasscodeEnabled && cfg.localPasscodeHash.isNotBlank() && !cfg.rememberMe) {
                _localUnlocked.value = false
            }
        }
        viewModelScope.launch {
            while (isActive) {
                val now = System.currentTimeMillis()
                _tickFlow.value = now
                _isOnline.value = repository.isNetworkAvailable()
                delay(1000L)
            }
        }
        refreshServerTimeAndSync()
    }

    fun clearMessage() {
        _actionMessage.value = null
    }

    fun lockLocally() {
        _localUnlocked.value = false
    }

    fun unlockWithPasscode(mobile: String, passcode: String, onError: (String) -> Unit) {
        viewModelScope.launch {
            val ok = sessionPrefs.verifyLocalPasscode(mobile, passcode)
            if (ok) {
                _localUnlocked.value = true
            } else {
                onError("Incorrect mobile number or passcode.")
            }
        }
    }

    fun refreshServerTimeAndSync() {
        viewModelScope.launch {
            if (!repository.isNetworkAvailable()) {
                _isOnlineWithFreshTime.value = false
                return@launch
            }
            val timeRes = repository.syncServerTimeAnchor()
            _isOnlineWithFreshTime.value = timeRes.isSuccess
            sessionPrefs.updateWallClockWatermark(System.currentTimeMillis())

            val syncRes = repository.syncPendingQueue()
            syncRes.onSuccess { count ->
                if (count > 0) {
                    _actionMessage.value = "Synchronized $count offline record(s) with server."
                }
            }
        }
    }

    fun registerUser(
        fullName: String,
        fatherName: String,
        mobileNumber: String,
        email: String?,
        passcode: String,
        confirmPasscode: String,
        rememberMe: Boolean,
        profilePhotoBase64: String?,
        onSuccess: (UserProfile) -> Unit
    ) {
        if (passcode.isNotBlank() && passcode != confirmPasscode) {
            _actionMessage.value = "Passcode and confirmation do not match."
            return
        }
        if (passcode.isNotBlank() && passcode.length < 4) {
            _actionMessage.value = "Passcode must be at least 4 characters."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.registerUser(
                fullName = fullName,
                fatherName = fatherName,
                mobileNumber = mobileNumber,
                email = email,
                passcode = passcode,
                rememberMe = rememberMe,
                profilePhotoData = profilePhotoBase64
            )
            _isBusy.value = false
            result.onSuccess { profile ->
                _actionMessage.value = "Registered successfully! Permanent ID: ${profile.userId}"
                onSuccess(profile)
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Registration failed."
            }
        }
    }

    fun updateProfile(
        fullName: String,
        fatherName: String,
        email: String?,
        profilePhotoBase64: String?,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.updateOwnProfile(
                uid = currentUserId,
                fullName = fullName,
                fatherName = fatherName,
                email = email,
                profilePhotoData = profilePhotoBase64
            )
            _isBusy.value = false
            res.onSuccess {
                _actionMessage.value = "Profile updated."
                onSuccess()
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Failed to update profile."
            }
        }
    }

    fun submitFajrAttendance(
        user: UserProfile,
        selfieBase64: String,
        localSelfiePath: String,
        onSuccess: (AttendanceRecord) -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            // Refresh server time anchor if online just before marking
            if (repository.isNetworkAvailable()) {
                val res = repository.syncServerTimeAnchor()
                _isOnlineWithFreshTime.value = res.isSuccess
            }
            val anchor = sessionPrefs.getTimeAnchor()
            val window = FajrTimeEngine.evaluateWindow(
                deviceWallMs = System.currentTimeMillis(),
                deviceElapsedMs = SystemClock.elapsedRealtime(),
                anchor = anchor,
                isOnlineWithFreshServerTime = _isOnlineWithFreshTime.value
            )

            if (window.phase != com.example.domain.time.FajrWindowPhase.OPEN) {
                _isBusy.value = false
                _actionMessage.value = window.statusMessage
                return@launch
            }

            val settings = repository.getCachedOrRemoteMosqueSettings()
            val locationResult: LocationCheckResult =
                LocationVerifier.verifyAgainstMosque(appContext, settings)

            val res = repository.submitAttendance(
                user = user,
                selfieBase64 = selfieBase64,
                localSelfiePath = localSelfiePath,
                attendanceDate = window.pktDateKey,
                attendanceTime = window.pktTime24,
                deviceTimestampMs = System.currentTimeMillis(),
                lastTrustedServerTimestampMs = anchor.lastTrustedServerMs,
                clockTampered = window.clockTampered,
                tamperReason = window.suspiciousReason,
                locationStatus = locationResult.status,
                distanceMeters = locationResult.distanceMeters,
                locationNote = locationResult.note
            )
            _isBusy.value = false
            res.onSuccess { rec ->
                _lastRecordedAttendance.value = rec
                onSuccess(rec)
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Failed to record attendance."
            }
        }
    }

    fun manualSyncQueue() {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.syncPendingQueue()
            _isBusy.value = false
            res.onSuccess { count ->
                _actionMessage.value = if (count > 0) {
                    "Synchronized $count record(s)."
                } else {
                    "All attendance records are already up to date."
                }
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Synchronization failed."
            }
        }
    }

    fun toggleRememberMe(enabled: Boolean) {
        viewModelScope.launch { sessionPrefs.setRememberMe(enabled) }
    }

    fun toggleLocalPasscode(enabled: Boolean) {
        viewModelScope.launch { sessionPrefs.setLocalPasscodeEnabled(enabled) }
    }
}
