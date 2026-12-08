package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AccountStatus
import com.example.data.model.AdminRole
import com.example.data.model.AdminUser
import com.example.data.model.AttendanceRecord
import com.example.data.model.AuditLogEntry
import com.example.data.model.MosqueSettings
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.VerificationStatus
import com.example.data.remote.RijalRepository
import com.example.domain.export.DailyAttendanceSummary
import com.example.domain.export.PeriodReportSummary
import com.example.domain.export.ReportCalculator
import com.example.domain.time.FajrTimeEngine
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar

sealed interface AdminAuthState {
    data object Checking : AdminAuthState
    data class Authorized(val isOwner: Boolean) : AdminAuthState
    data object Denied : AdminAuthState
}

class AdminViewModel(
    private val repository: RijalRepository,
    val currentUserId: String,
    val currentUserEmail: String?,
    val isEmailVerified: Boolean
) : ViewModel() {

    private val _adminAuthState = MutableStateFlow<AdminAuthState>(AdminAuthState.Checking)
    val adminAuthState: StateFlow<AdminAuthState> = _adminAuthState.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    private val _selectedDateKey = MutableStateFlow(
        FajrTimeEngine.formatPktDateKey(System.currentTimeMillis())
    )
    val selectedDateKey: StateFlow<String> = _selectedDateKey.asStateFlow()

    private val _compareDateKey = MutableStateFlow<String?>(null)
    val compareDateKey: StateFlow<String?> = _compareDateKey.asStateFlow()

    private val initialCal = Calendar.getInstance(FajrTimeEngine.PKT_ZONE)
    private val _selectedYear = MutableStateFlow(initialCal.get(Calendar.YEAR))
    val selectedYear: StateFlow<Int> = _selectedYear.asStateFlow()

    private val _selectedMonth = MutableStateFlow(initialCal.get(Calendar.MONTH) + 1)
    val selectedMonth: StateFlow<Int> = _selectedMonth.asStateFlow()

    val usersState: StateFlow<UiState<List<UserProfile>>> =
        repository.observeAllUsers()
            .map<List<UserProfile>, UiState<List<UserProfile>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                emit(UiState.Error((firestoreError ?: error).message ?: "Unable to load users"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val attendanceState: StateFlow<UiState<List<AttendanceRecord>>> =
        repository.observeAllAttendance()
            .map<List<AttendanceRecord>, UiState<List<AttendanceRecord>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                emit(UiState.Error((firestoreError ?: error).message ?: "Unable to load attendance"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val auditLogsState: StateFlow<UiState<List<AuditLogEntry>>> =
        repository.observeAuditLogs()
            .map<List<AuditLogEntry>, UiState<List<AuditLogEntry>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                emit(UiState.Error((firestoreError ?: error).message ?: "Unable to load audit logs"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val adminsState: StateFlow<UiState<List<AdminUser>>> =
        repository.observeAdmins()
            .map<List<AdminUser>, UiState<List<AdminUser>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                emit(UiState.Error((firestoreError ?: error).message ?: "Unable to load admins"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val mosqueSettings: StateFlow<MosqueSettings> =
        repository.observeMosqueSettings()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), MosqueSettings())

    val todaySummary: StateFlow<DailyAttendanceSummary> = combine(
        usersState,
        attendanceState
    ) { uState, aState ->
        val users = (uState as? UiState.Success)?.data ?: emptyList()
        val att = (aState as? UiState.Success)?.data ?: emptyList()
        val today = FajrTimeEngine.formatPktDateKey(System.currentTimeMillis())
        ReportCalculator.buildDailySummary(today, users, att)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000L),
        ReportCalculator.buildDailySummary(
            FajrTimeEngine.formatPktDateKey(System.currentTimeMillis()),
            emptyList(),
            emptyList()
        )
    )

    val selectedDateSummary: StateFlow<DailyAttendanceSummary> = combine(
        _selectedDateKey,
        usersState,
        attendanceState
    ) { dateKey, uState, aState ->
        val users = (uState as? UiState.Success)?.data ?: emptyList()
        val att = (aState as? UiState.Success)?.data ?: emptyList()
        ReportCalculator.buildDailySummary(dateKey, users, att)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000L),
        ReportCalculator.buildDailySummary(
            _selectedDateKey.value,
            emptyList(),
            emptyList()
        )
    )

    val compareDateSummary: StateFlow<DailyAttendanceSummary?> = combine(
        _compareDateKey,
        usersState,
        attendanceState
    ) { cmpKey, uState, aState ->
        if (cmpKey == null) return@combine null
        val users = (uState as? UiState.Success)?.data ?: emptyList()
        val att = (aState as? UiState.Success)?.data ?: emptyList()
        ReportCalculator.buildDailySummary(cmpKey, users, att)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val monthlyReport: StateFlow<PeriodReportSummary> = combine(
        _selectedYear,
        _selectedMonth,
        usersState,
        attendanceState
    ) { y, m, uState, aState ->
        val users = (uState as? UiState.Success)?.data ?: emptyList()
        val att = (aState as? UiState.Success)?.data ?: emptyList()
        val today = FajrTimeEngine.formatPktDateKey(System.currentTimeMillis())
        ReportCalculator.buildMonthlyReport(y, m, users, att, today)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000L),
        ReportCalculator.buildMonthlyReport(
            _selectedYear.value,
            _selectedMonth.value,
            emptyList(),
            emptyList(),
            FajrTimeEngine.formatPktDateKey(System.currentTimeMillis())
        )
    )

    val yearlyReport: StateFlow<PeriodReportSummary> = combine(
        _selectedYear,
        usersState,
        attendanceState
    ) { y, uState, aState ->
        val users = (uState as? UiState.Success)?.data ?: emptyList()
        val att = (aState as? UiState.Success)?.data ?: emptyList()
        val today = FajrTimeEngine.formatPktDateKey(System.currentTimeMillis())
        ReportCalculator.buildYearlyReport(y, users, att, today)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000L),
        ReportCalculator.buildYearlyReport(
            _selectedYear.value,
            emptyList(),
            emptyList(),
            FajrTimeEngine.formatPktDateKey(System.currentTimeMillis())
        )
    )

    init {
        verifyAdminAccess()
    }

    fun verifyAdminAccess() {
        viewModelScope.launch {
            _adminAuthState.value = AdminAuthState.Checking
            val isAdmin = repository.checkIsAdmin(currentUserId, currentUserEmail, isEmailVerified)
            if (isAdmin) {
                val isOwner = repository.checkIsOwner(currentUserId, currentUserEmail, isEmailVerified)
                _adminAuthState.value = AdminAuthState.Authorized(isOwner)
            } else {
                _adminAuthState.value = AdminAuthState.Denied
            }
        }
    }

    fun clearFeedback() {
        _feedbackMessage.value = null
    }

    fun selectDate(dateKey: String) {
        _selectedDateKey.value = dateKey
    }

    fun selectCompareDate(dateKey: String?) {
        _compareDateKey.value = dateKey
    }

    fun setMonthYear(year: Int, month1Based: Int) {
        _selectedYear.value = year
        _selectedMonth.value = month1Based.coerceIn(1, 12)
    }

    fun updateUserStatus(user: UserProfile, newStatus: AccountStatus) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.updateUserAccountStatus(user, newStatus)
            _isBusy.value = false
            res.onSuccess {
                _feedbackMessage.value = "${user.fullName} (${user.userId}) set to ${newStatus.name}."
            }.onFailure {
                _feedbackMessage.value = it.localizedMessage ?: "Failed to update status."
            }
        }
    }

    fun deleteUserAccount(user: UserProfile) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.deleteUserAccountPreservingHistory(user)
            _isBusy.value = false
            res.onSuccess {
                _feedbackMessage.value = "Account ${user.userId} deleted. Historical attendance preserved."
            }.onFailure {
                _feedbackMessage.value = it.localizedMessage ?: "Failed to delete user account."
            }
        }
    }

    fun reviewAttendance(record: AttendanceRecord, newStatus: VerificationStatus, notes: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.reviewAttendance(record, newStatus, notes)
            _isBusy.value = false
            res.onSuccess {
                _feedbackMessage.value = "${record.userId} (${record.attendanceDate}) marked ${newStatus.name}."
            }.onFailure {
                _feedbackMessage.value = it.localizedMessage ?: "Failed to review attendance."
            }
        }
    }

    fun saveMosqueSettings(settings: MosqueSettings) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.saveMosqueSettings(settings)
            _isBusy.value = false
            res.onSuccess {
                _feedbackMessage.value = "Mosque location settings saved."
            }.onFailure {
                _feedbackMessage.value = it.localizedMessage ?: "Failed to save settings."
            }
        }
    }

    fun addAdmin(targetUid: String, name: String, email: String, role: AdminRole) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.addAdminAccount(targetUid, name, email, role)
            _isBusy.value = false
            res.onSuccess {
                _feedbackMessage.value = "Administrator $email added."
            }.onFailure {
                _feedbackMessage.value = it.localizedMessage ?: "Failed to add administrator."
            }
        }
    }

    fun toggleAdminStatus(admin: AdminUser) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.toggleAdminStatus(admin)
            _isBusy.value = false
            res.onSuccess {
                _feedbackMessage.value = "Updated status for ${admin.email}."
            }.onFailure {
                _feedbackMessage.value = it.localizedMessage ?: "Failed to update admin."
            }
        }
    }

    fun restoreFromBackup(jsonText: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.restoreFromBackupJson(jsonText)
            _isBusy.value = false
            res.onSuccess { (attCount, settingsCount) ->
                _feedbackMessage.value =
                    "Restore complete: $attCount attendance records and $settingsCount settings restored."
            }.onFailure {
                _feedbackMessage.value = it.localizedMessage ?: "Restore failed."
            }
        }
    }
}
