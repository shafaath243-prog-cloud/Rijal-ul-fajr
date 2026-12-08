package com.example.ui.screens.admin

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PersonOff
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AccountStatus
import com.example.data.model.AttendanceRecord
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.VerificationStatus
import com.example.domain.export.DailyAttendanceSummary
import com.example.domain.export.ReportCalculator
import com.example.domain.time.FajrTimeEngine
import com.example.ui.components.AccountStatusBadge
import com.example.ui.components.AttendanceDonutChart
import com.example.ui.components.Base64PhotoAvatar
import com.example.ui.components.ConfirmDangerDialog
import com.example.ui.components.DailyTrendBarChart
import com.example.ui.components.RijalEmblemBanner
import com.example.ui.components.UserIdBadge
import com.example.ui.components.VerificationBadge
import com.example.ui.theme.AbsentRed
import com.example.ui.theme.DawnGold
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.PendingAmber
import com.example.ui.theme.VerifiedGreen
import com.example.ui.viewmodel.AdminAuthState
import com.example.ui.viewmodel.AdminViewModel

sealed interface AdminSubScreen {
    data object MainTabs : AdminSubScreen
    data class UserProfileDetail(val user: UserProfile) : AdminSubScreen
    data object VerificationQueue : AdminSubScreen
    data object AbsentPeople : AdminSubScreen
    data object Calendar : AdminSubScreen
    data object DataExport : AdminSubScreen
    data object MosqueSettings : AdminSubScreen
    data object BackupAndAudit : AdminSubScreen
}

@Composable
fun AdminPortalHost(
    viewModel: AdminViewModel,
    onSwitchToUserPortal: () -> Unit,
    onSignOut: () -> Unit
) {
    val authState by viewModel.adminAuthState.collectAsStateWithLifecycle()
    val feedback by viewModel.feedbackMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(feedback) {
        if (feedback != null) {
            snackbarHostState.showSnackbar(feedback!!)
            viewModel.clearFeedback()
        }
    }

    when (val state = authState) {
        AdminAuthState.Checking -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Verifying Administrator Credentials...")
                }
            }
        }
        AdminAuthState.Denied -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    "Administrator Access Restricted",
                    style = MaterialTheme.typography.headlineMedium,
                    color = AbsentRed
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "Signed in as ${viewModel.currentUserEmail ?: viewModel.currentUserId}. This account is not authorized as an administrator or owner.",
                    style = MaterialTheme.typography.bodyLarge
                )
                Spacer(modifier = Modifier.height(20.dp))
                Button(onClick = onSwitchToUserPortal) {
                    Text("Go to User Portal")
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(onClick = onSignOut) {
                    Text("Sign Out")
                }
            }
        }
        is AdminAuthState.Authorized -> {
            val usersState by viewModel.usersState.collectAsStateWithLifecycle()
            val attendanceState by viewModel.attendanceState.collectAsStateWithLifecycle()
            val todaySummary by viewModel.todaySummary.collectAsStateWithLifecycle()
            val selectedDateSummary by viewModel.selectedDateSummary.collectAsStateWithLifecycle()
            val compareSummary by viewModel.compareDateSummary.collectAsStateWithLifecycle()
            val monthlyReport by viewModel.monthlyReport.collectAsStateWithLifecycle()
            val yearlyReport by viewModel.yearlyReport.collectAsStateWithLifecycle()
            val mosqueSettings by viewModel.mosqueSettings.collectAsStateWithLifecycle()
            val auditLogsState by viewModel.auditLogsState.collectAsStateWithLifecycle()
            val adminsState by viewModel.adminsState.collectAsStateWithLifecycle()

            val users = (usersState as? UiState.Success)?.data ?: emptyList()
            val attendance = (attendanceState as? UiState.Success)?.data ?: emptyList()
            val auditLogs = (auditLogsState as? UiState.Success)?.data ?: emptyList()
            val admins = (adminsState as? UiState.Success)?.data ?: emptyList()

            var selectedTab by remember { mutableIntStateOf(0) }
            var subScreen by remember { mutableStateOf<AdminSubScreen>(AdminSubScreen.MainTabs) }

            if (subScreen != AdminSubScreen.MainTabs) {
                BackHandler { subScreen = AdminSubScreen.MainTabs }
            }

            when (val sub = subScreen) {
                AdminSubScreen.MainTabs -> {
                    Scaffold(
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        bottomBar = {
                            NavigationBar {
                                NavigationBarItem(
                                    selected = selectedTab == 0,
                                    onClick = { selectedTab = 0 },
                                    icon = { Icon(Icons.Default.Dashboard, contentDescription = null) },
                                    label = { Text("Dashboard") }
                                )
                                NavigationBarItem(
                                    selected = selectedTab == 1,
                                    onClick = { selectedTab = 1 },
                                    icon = { Icon(Icons.Default.Group, contentDescription = null) },
                                    label = { Text("People") }
                                )
                                NavigationBarItem(
                                    selected = selectedTab == 2,
                                    onClick = { selectedTab = 2 },
                                    icon = { Icon(Icons.AutoMirrored.Filled.FactCheck, contentDescription = null) },
                                    label = { Text("Daily") }
                                )
                                NavigationBarItem(
                                    selected = selectedTab == 3,
                                    onClick = { selectedTab = 3 },
                                    icon = { Icon(Icons.Default.Assessment, contentDescription = null) },
                                    label = { Text("Reports") }
                                )
                                NavigationBarItem(
                                    selected = selectedTab == 4,
                                    onClick = { selectedTab = 4 },
                                    icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                                    label = { Text("Admin") }
                                )
                            }
                        }
                    ) { innerPadding ->
                        when (selectedTab) {
                            0 -> AdminDashboardTab(
                                todaySummary = todaySummary,
                                users = users,
                                attendance = attendance,
                                monthlyTrend = monthlyReport.dailyTrend,
                                onOpenVerification = { subScreen = AdminSubScreen.VerificationQueue },
                                onOpenAbsent = { subScreen = AdminSubScreen.AbsentPeople },
                                onOpenCalendar = { subScreen = AdminSubScreen.Calendar },
                                onOpenExport = { subScreen = AdminSubScreen.DataExport },
                                onOpenMosque = { subScreen = AdminSubScreen.MosqueSettings },
                                onOpenBackupAudit = { subScreen = AdminSubScreen.BackupAndAudit },
                                modifier = Modifier.padding(innerPadding)
                            )
                            1 -> RegisteredPeopleTab(
                                users = users,
                                attendance = attendance,
                                onSelectUser = { subScreen = AdminSubScreen.UserProfileDetail(it) },
                                onToggleStatus = { u, next -> viewModel.updateUserStatus(u, next) },
                                onDeleteUser = { viewModel.deleteUserAccount(it) },
                                modifier = Modifier.padding(innerPadding)
                            )
                            2 -> DailyAttendanceRecordsTab(
                                summary = selectedDateSummary,
                                onSelectDate = { viewModel.selectDate(it) },
                                onReviewAttendance = { rec, status, notes ->
                                    viewModel.reviewAttendance(rec, status, notes)
                                },
                                onOpenCalendar = { subScreen = AdminSubScreen.Calendar },
                                onOpenAbsent = { subScreen = AdminSubScreen.AbsentPeople },
                                modifier = Modifier.padding(innerPadding)
                            )
                            3 -> AdminReportsTab(
                                todaySummary = todaySummary,
                                selectedDateSummary = selectedDateSummary,
                                monthlyReport = monthlyReport,
                                yearlyReport = yearlyReport,
                                users = users,
                                attendance = attendance,
                                selectedYear = viewModel.selectedYear.collectAsStateWithLifecycle().value,
                                selectedMonth = viewModel.selectedMonth.collectAsStateWithLifecycle().value,
                                onChangeMonthYear = { y, m -> viewModel.setMonthYear(y, m) },
                                onSelectDate = { viewModel.selectDate(it) },
                                onOpenExport = { subScreen = AdminSubScreen.DataExport },
                                modifier = Modifier.padding(innerPadding)
                            )
                            4 -> AdminMoreMenuTab(
                                isOwner = state.isOwner,
                                adminEmail = viewModel.currentUserEmail ?: "",
                                onOpenMosqueSettings = { subScreen = AdminSubScreen.MosqueSettings },
                                onOpenVerification = { subScreen = AdminSubScreen.VerificationQueue },
                                onOpenExport = { subScreen = AdminSubScreen.DataExport },
                                onOpenBackupAudit = { subScreen = AdminSubScreen.BackupAndAudit },
                                onSwitchToUserPortal = onSwitchToUserPortal,
                                onSignOut = onSignOut,
                                modifier = Modifier.padding(innerPadding)
                            )
                        }
                    }
                }
                is AdminSubScreen.UserProfileDetail -> {
                    AdminIndividualUserProfileScreen(
                        user = users.firstOrNull { it.authUid == sub.user.authUid } ?: sub.user,
                        userAttendance = attendance.filter { it.userId == sub.user.userId },
                        onToggleStatus = { u, next -> viewModel.updateUserStatus(u, next) },
                        onDeleteUser = {
                            viewModel.deleteUserAccount(it)
                            subScreen = AdminSubScreen.MainTabs
                        },
                        onBack = { subScreen = AdminSubScreen.MainTabs }
                    )
                }
                AdminSubScreen.VerificationQueue -> {
                    AttendanceVerificationQueueScreen(
                        records = attendance,
                        onReview = { rec, st, notes -> viewModel.reviewAttendance(rec, st, notes) },
                        onBack = { subScreen = AdminSubScreen.MainTabs }
                    )
                }
                AdminSubScreen.AbsentPeople -> {
                    AbsentPeopleScreen(
                        summary = selectedDateSummary,
                        onSelectDate = { viewModel.selectDate(it) },
                        onBack = { subScreen = AdminSubScreen.MainTabs }
                    )
                }
                AdminSubScreen.Calendar -> {
                    DateWiseCalendarScreen(
                        users = users,
                        attendance = attendance,
                        selectedDateSummary = selectedDateSummary,
                        compareSummary = compareSummary,
                        onSelectDate = { viewModel.selectDate(it) },
                        onSelectCompareDate = { viewModel.selectCompareDate(it) },
                        onBack = { subScreen = AdminSubScreen.MainTabs }
                    )
                }
                AdminSubScreen.DataExport -> {
                    DataExportScreen(
                        users = users,
                        attendance = attendance,
                        selectedDate = viewModel.selectedDateKey.collectAsStateWithLifecycle().value,
                        selectedYear = viewModel.selectedYear.collectAsStateWithLifecycle().value,
                        selectedMonth = viewModel.selectedMonth.collectAsStateWithLifecycle().value,
                        onBack = { subScreen = AdminSubScreen.MainTabs }
                    )
                }
                AdminSubScreen.MosqueSettings -> {
                    MosqueLocationSettingsScreen(
                        currentSettings = mosqueSettings,
                        onSave = { viewModel.saveMosqueSettings(it) },
                        onBack = { subScreen = AdminSubScreen.MainTabs }
                    )
                }
                AdminSubScreen.BackupAndAudit -> {
                    AdminBackupAdminsAndAuditScreen(
                        isOwner = state.isOwner,
                        users = users,
                        attendance = attendance,
                        mosqueSettings = mosqueSettings,
                        admins = admins,
                        auditLogs = auditLogs,
                        onAddAdmin = { uid, name, email, role -> viewModel.addAdmin(uid, name, email, role) },
                        onToggleAdminStatus = { viewModel.toggleAdminStatus(it) },
                        onRestoreBackupJson = { viewModel.restoreFromBackup(it) },
                        onBack = { subScreen = AdminSubScreen.MainTabs }
                    )
                }
            }
        }
    }
}

@Composable
private fun AdminDashboardTab(
    todaySummary: DailyAttendanceSummary,
    users: List<UserProfile>,
    attendance: List<AttendanceRecord>,
    monthlyTrend: List<Pair<String, Int>>,
    onOpenVerification: () -> Unit,
    onOpenAbsent: () -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenExport: () -> Unit,
    onOpenMosque: () -> Unit,
    onOpenBackupAudit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeCount = users.count { it.statusEnum() == AccountStatus.ACTIVE }
    val inactiveCount = users.count { it.statusEnum() == AccountStatus.INACTIVE }
    val totalPendingAll = attendance.count {
        val v = it.verificationEnum()
        v == VerificationStatus.PENDING_VERIFICATION || v == VerificationStatus.FLAGGED
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            RijalEmblemBanner(
                title = "OWNER / ADMIN PORTAL",
                subtitle = "Today: ${todaySummary.dateKey} (PKT)"
            )
        }

        // 7 Required Statistical Cards
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AdminKpiCard("TOTAL REGISTERED", users.size.toString(), EmeraldPrimary, Modifier.weight(1f))
                AdminKpiCard("ACTIVE USERS", activeCount.toString(), VerifiedGreen, Modifier.weight(1f))
                AdminKpiCard("INACTIVE USERS", inactiveCount.toString(), MaterialTheme.colorScheme.onSurfaceVariant, Modifier.weight(1f))
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AdminKpiCard("TODAY'S PRESENT", todaySummary.presentCount.toString(), VerifiedGreen, Modifier.weight(1f))
                AdminKpiCard(
                    "TODAY'S ABSENT",
                    todaySummary.absentCount.toString(),
                    AbsentRed,
                    Modifier.weight(1f).clickable { onOpenAbsent() }
                )
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AdminKpiCard(
                    "ATTENDANCE %",
                    todaySummary.formattedPercentage,
                    DawnGold,
                    Modifier.weight(1f)
                )
                AdminKpiCard(
                    "PENDING REVIEW",
                    totalPendingAll.toString(),
                    PendingAmber,
                    Modifier.weight(1f).clickable { onOpenVerification() }
                )
            }
        }

        // Visual Analytics Charts
        item {
            Card(shape = RoundedCornerShape(20.dp)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Today's Fajr Attendance Overview", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AttendanceDonutChart(
                            percentage = todaySummary.attendancePercentage,
                            centerLabel = "Present"
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Eligible Active: ${todaySummary.activeEligibleCount}", style = MaterialTheme.typography.bodyLarge)
                            Text("Verified Present: ${todaySummary.presentCount}", color = VerifiedGreen, style = MaterialTheme.typography.bodyMedium)
                            Text("Absent Today: ${todaySummary.absentCount}", color = AbsentRed, style = MaterialTheme.typography.bodyMedium)
                            Text("Pending / Flagged Today: ${todaySummary.pendingCount}", color = PendingAmber, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Text("14-Day Attendance Trend", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    DailyTrendBarChart(points = monthlyTrend)
                }
            }
        }

        // Quick Module Shortcuts
        item {
            Text("Management Modules", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AssistChip(
                    onClick = onOpenCalendar,
                    label = { Text("Date Calendar") },
                    leadingIcon = { Icon(Icons.Default.CalendarMonth, null, Modifier.size(18.dp)) }
                )
                AssistChip(
                    onClick = onOpenAbsent,
                    label = { Text("Absent People") },
                    leadingIcon = { Icon(Icons.Default.PersonOff, null, Modifier.size(18.dp)) }
                )
                AssistChip(
                    onClick = onOpenVerification,
                    label = { Text("Verification ($totalPendingAll)") },
                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.FactCheck, null, Modifier.size(18.dp)) }
                )
                AssistChip(
                    onClick = onOpenExport,
                    label = { Text("Export Excel/CSV") },
                    leadingIcon = { Icon(Icons.Default.Download, null, Modifier.size(18.dp)) }
                )
                AssistChip(
                    onClick = onOpenMosque,
                    label = { Text("Mosque GPS") },
                    leadingIcon = { Icon(Icons.Default.LocationOn, null, Modifier.size(18.dp)) }
                )
                AssistChip(
                    onClick = onOpenBackupAudit,
                    label = { Text("Backup & Logs") }
                )
            }
        }
    }
}

@Composable
private fun AdminKpiCard(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = accent
            )
        }
    }
}

@Composable
private fun RegisteredPeopleTab(
    users: List<UserProfile>,
    attendance: List<AttendanceRecord>,
    onSelectUser: (UserProfile) -> Unit,
    onToggleStatus: (UserProfile, AccountStatus) -> Unit,
    onDeleteUser: (UserProfile) -> Unit,
    modifier: Modifier = Modifier
) {
    var search by remember { mutableStateOf("") }
    var filterStatus by remember { mutableStateOf("ALL") }
    var sortAlpha by remember { mutableStateOf(false) }
    var userPendingDelete by remember { mutableStateOf<UserProfile?>(null) }

    val verifiedCountByUser = remember(attendance) {
        attendance.filter { it.verificationEnum() == VerificationStatus.VERIFIED }
            .groupingBy { it.userId }
            .eachCount()
    }

    val filtered = remember(users, search, filterStatus, sortAlpha) {
        users.filter { u ->
            val matchesFilter = when (filterStatus) {
                "ACTIVE" -> u.statusEnum() == AccountStatus.ACTIVE
                "INACTIVE" -> u.statusEnum() == AccountStatus.INACTIVE
                else -> true
            }
            val matchesSearch = search.isBlank() ||
                u.fullName.contains(search, ignoreCase = true) ||
                u.mobileNumber.contains(search, ignoreCase = true) ||
                u.userId.contains(search, ignoreCase = true)
            matchesFilter && matchesSearch
        }.let { list ->
            if (sortAlpha) list.sortedBy { it.fullName.lowercase() } else list.sortedBy { it.userId }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("REGISTERED PEOPLE (${filtered.size})", style = MaterialTheme.typography.headlineMedium)
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                label = { Text("Search name, mobile, or FA-ID") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("admin_people_search")
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(selected = filterStatus == "ALL", onClick = { filterStatus = "ALL" }, label = { Text("All") })
                FilterChip(selected = filterStatus == "ACTIVE", onClick = { filterStatus = "ACTIVE" }, label = { Text("Active") })
                FilterChip(selected = filterStatus == "INACTIVE", onClick = { filterStatus = "INACTIVE" }, label = { Text("Inactive") })
                FilterChip(selected = sortAlpha, onClick = { sortAlpha = !sortAlpha }, label = { Text("Sort A–Z") })
            }
        }

        itemsIndexed(filtered, key = { _, u -> u.authUid }) { index, user ->
            val totalDays = verifiedCountByUser[user.userId] ?: 0
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectUser(user) },
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "#${index + 1}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Base64PhotoAvatar(user.profilePhotoData, user.fullName, size = 46.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(user.fullName, style = MaterialTheme.typography.titleMedium)
                            Text("S/O ${user.fatherName}", style = MaterialTheme.typography.bodyMedium)
                            Text("${user.mobileNumber} • Reg: ${user.registrationDate}", style = MaterialTheme.typography.labelMedium)
                        }
                        AccountStatusBadge(user.statusEnum())
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        UserIdBadge(user.userId)
                        Text("Attended: $totalDays days", style = MaterialTheme.typography.labelLarge, color = EmeraldPrimary)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val isActive = user.statusEnum() == AccountStatus.ACTIVE
                        OutlinedButton(
                            onClick = {
                                onToggleStatus(
                                    user,
                                    if (isActive) AccountStatus.INACTIVE else AccountStatus.ACTIVE
                                )
                            }
                        ) {
                            Text(if (isActive) "Deactivate" else "Reactivate")
                        }
                        TextButton(onClick = { onSelectUser(user) }) {
                            Text("Profile")
                        }
                        IconButton(onClick = { userPendingDelete = user }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete account", tint = AbsentRed)
                        }
                    }
                }
            }
        }
    }

    if (userPendingDelete != null) {
        val target = userPendingDelete!!
        ConfirmDangerDialog(
            title = "Delete ${target.fullName} (${target.userId})?",
            message = "This removes the user profile and login link. All historical Fajr attendance records are permanently preserved in the database.",
            confirmLabel = "Delete Account",
            onConfirm = {
                onDeleteUser(target)
                userPendingDelete = null
            },
            onDismiss = { userPendingDelete = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminIndividualUserProfileScreen(
    user: UserProfile,
    userAttendance: List<AttendanceRecord>,
    onToggleStatus: (UserProfile, AccountStatus) -> Unit,
    onDeleteUser: (UserProfile) -> Unit,
    onBack: () -> Unit
) {
    val todayKey = FajrTimeEngine.formatPktDateKey(System.currentTimeMillis())
    val verifiedDays = userAttendance.count { it.verificationEnum() == VerificationStatus.VERIFIED }
    val eligibleDays = ReportCalculator.calculateUserEligibleDaysToDate(user, todayKey)
    val pct = ReportCalculator.calculatePercentage(verifiedDays, eligibleDays)
    var showDeleteConfirm by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("${user.userId} Profile") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(shape = RoundedCornerShape(20.dp)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Base64PhotoAvatar(user.profilePhotoData, user.fullName, size = 76.dp)
                            Spacer(modifier = Modifier.width(14.dp))
                            Column {
                                Text(user.fullName, style = MaterialTheme.typography.titleLarge)
                                Text("S/O ${user.fatherName}", style = MaterialTheme.typography.bodyMedium)
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    UserIdBadge(user.userId)
                                    AccountStatusBadge(user.statusEnum())
                                }
                            }
                        }
                        HorizontalDivider()
                        Text("Mobile: ${user.mobileNumber}")
                        Text("Email: ${user.email ?: "—"}")
                        Text("Registration Date: ${user.registrationDate}")
                        Text("Total Attended: $verifiedDays / $eligibleDays eligible days (${ReportCalculator.formatPercent(pct)})", fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val isActive = user.statusEnum() == AccountStatus.ACTIVE
                            Button(onClick = {
                                onToggleStatus(user, if (isActive) AccountStatus.INACTIVE else AccountStatus.ACTIVE)
                            }) {
                                Text(if (isActive) "Deactivate Account" else "Reactivate Account")
                            }
                            OutlinedButton(
                                onClick = { showDeleteConfirm = true },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = AbsentRed)
                            ) {
                                Text("Delete Account")
                            }
                        }
                    }
                }
            }

            item {
                Text("Complete Attendance History (${userAttendance.size})", style = MaterialTheme.typography.titleLarge)
            }

            itemsIndexed(userAttendance, key = { _, r -> r.id.ifBlank { r.attendanceDate } }) { _, rec ->
                Card(shape = RoundedCornerShape(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Base64PhotoAvatar(rec.selfiePhotoData, "${user.userId} ${rec.attendanceDate}", size = 56.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${rec.attendanceDate} at ${rec.attendanceTime} PKT", style = MaterialTheme.typography.titleMedium)
                            Text("Location: ${rec.locationEnum().label}", style = MaterialTheme.typography.bodyMedium)
                            Spacer(modifier = Modifier.height(4.dp))
                            VerificationBadge(rec.verificationEnum())
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        ConfirmDangerDialog(
            title = "Delete Account ${user.userId}?",
            message = "Historical attendance records will remain permanently stored.",
            confirmLabel = "Delete",
            onConfirm = {
                showDeleteConfirm = false
                onDeleteUser(user)
            },
            onDismiss = { showDeleteConfirm = false }
        )
    }
}

@Composable
private fun AdminMoreMenuTab(
    isOwner: Boolean,
    adminEmail: String,
    onOpenMosqueSettings: () -> Unit,
    onOpenVerification: () -> Unit,
    onOpenExport: () -> Unit,
    onOpenBackupAudit: () -> Unit,
    onSwitchToUserPortal: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Admin Settings & Controls", style = MaterialTheme.typography.headlineMedium)
        Text(
            text = "Signed in as $adminEmail (${if (isOwner) "Owner" else "Administrator"})",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Card(shape = RoundedCornerShape(18.dp)) {
            Column(modifier = Modifier.padding(8.dp)) {
                TextButton(onClick = onOpenVerification, modifier = Modifier.fillMaxWidth()) {
                    Text("Attendance Verification Queue", modifier = Modifier.fillMaxWidth())
                }
                HorizontalDivider()
                TextButton(onClick = onOpenMosqueSettings, modifier = Modifier.fillMaxWidth()) {
                    Text("Mosque Location Settings (GPS)", modifier = Modifier.fillMaxWidth())
                }
                HorizontalDivider()
                TextButton(onClick = onOpenExport, modifier = Modifier.fillMaxWidth()) {
                    Text("Download & Export (.xlsx / .csv / Photos)", modifier = Modifier.fillMaxWidth())
                }
                HorizontalDivider()
                TextButton(onClick = onOpenBackupAudit, modifier = Modifier.fillMaxWidth()) {
                    Text("Admins, Database Backup & Audit Logs", modifier = Modifier.fillMaxWidth())
                }
            }
        }

        Button(
            onClick = onSwitchToUserPortal,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = EmeraldDeep)
        ) {
            Text("Switch to User Portal")
        }
        OutlinedButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Sign Out")
        }
    }
}
