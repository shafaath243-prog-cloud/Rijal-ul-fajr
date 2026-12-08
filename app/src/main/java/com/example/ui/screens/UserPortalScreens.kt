package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.LocalAttendanceEntity
import com.example.data.local.SessionConfig
import com.example.data.model.AccountStatus
import com.example.data.model.AttendanceRecord
import com.example.data.model.SyncStatus
import com.example.data.model.UserProfile
import com.example.data.model.VerificationStatus
import com.example.domain.export.ImageUtils
import com.example.domain.export.ReportCalculator
import com.example.domain.time.FajrTimeEngine
import com.example.domain.time.FajrWindowPhase
import com.example.domain.time.FajrWindowState
import com.example.ui.components.AccountStatusBadge
import com.example.ui.components.AttendanceDonutChart
import com.example.ui.components.Base64PhotoAvatar
import com.example.ui.components.DailyTrendBarChart
import com.example.ui.components.RijalEmblemBanner
import com.example.ui.components.StatusPill
import com.example.ui.components.SyncStatusBadge
import com.example.ui.components.UserIdBadge
import com.example.ui.components.VerificationBadge
import com.example.ui.theme.AbsentRed
import com.example.ui.theme.DawnGold
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldLight
import com.example.ui.theme.PendingAmber
import com.example.ui.theme.PendingAmberBg
import com.example.ui.theme.PureWhite
import com.example.ui.theme.VerifiedGreen
import com.example.ui.theme.VerifiedGreenBg
import java.util.Calendar
import java.util.Locale

@Composable
fun UserPortalHost(
    user: UserProfile,
    attendanceRecords: List<AttendanceRecord>,
    localEntities: List<LocalAttendanceEntity>,
    windowState: FajrWindowState,
    sessionConfig: SessionConfig,
    isOnline: Boolean,
    isAdminAccount: Boolean,
    actionMessage: String?,
    onClearMessage: () -> Unit,
    onMarkAttendanceClick: () -> Unit,
    onManualSync: () -> Unit,
    onUpdateProfile: (String, String, String?, String?) -> Unit,
    onToggleRememberMe: (Boolean) -> Unit,
    onToggleLocalPin: (Boolean) -> Unit,
    onLockApp: () -> Unit,
    onSwitchToAdmin: () -> Unit,
    onSignOut: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(actionMessage) {
        if (actionMessage != null) {
            snackbarHostState.showSnackbar(actionMessage)
            onClearMessage()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Home, contentDescription = null) },
                    label = { Text("Dashboard") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.History, contentDescription = null) },
                    label = { Text("History") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.BarChart, contentDescription = null) },
                    label = { Text("Stats") }
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Default.Person, contentDescription = null) },
                    label = { Text("Profile") }
                )
            }
        }
    ) { innerPadding ->
        when (selectedTab) {
            0 -> UserDashboardTab(
                user = user,
                attendanceRecords = attendanceRecords,
                localEntities = localEntities,
                windowState = windowState,
                isOnline = isOnline,
                onMarkAttendanceClick = onMarkAttendanceClick,
                onManualSync = onManualSync,
                onViewHistory = { selectedTab = 1 },
                modifier = Modifier.padding(innerPadding)
            )
            1 -> UserHistoryTab(
                attendanceRecords = attendanceRecords,
                modifier = Modifier.padding(innerPadding)
            )
            2 -> UserMonthlyStatsTab(
                user = user,
                attendanceRecords = attendanceRecords,
                todayDateKey = windowState.pktDateKey,
                modifier = Modifier.padding(innerPadding)
            )
            3 -> UserProfileAndSettingsTab(
                user = user,
                localEntities = localEntities,
                sessionConfig = sessionConfig,
                isOnline = isOnline,
                isAdminAccount = isAdminAccount,
                onManualSync = onManualSync,
                onUpdateProfile = onUpdateProfile,
                onToggleRememberMe = onToggleRememberMe,
                onToggleLocalPin = onToggleLocalPin,
                onLockApp = onLockApp,
                onSwitchToAdmin = onSwitchToAdmin,
                onSignOut = onSignOut,
                modifier = Modifier.padding(innerPadding)
            )
        }
    }
}

@Composable
private fun UserDashboardTab(
    user: UserProfile,
    attendanceRecords: List<AttendanceRecord>,
    localEntities: List<LocalAttendanceEntity>,
    windowState: FajrWindowState,
    isOnline: Boolean,
    onMarkAttendanceClick: () -> Unit,
    onManualSync: () -> Unit,
    onViewHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val todayRecord = attendanceRecords.firstOrNull { it.attendanceDate == windowState.pktDateKey }
    val pendingQueueCount = localEntities.count {
        it.synchronizationStatus == SyncStatus.PENDING_SYNC.name ||
            it.synchronizationStatus == SyncStatus.SYNC_FAILED.name
    }
    val totalDaysAttended = attendanceRecords.count {
        it.verificationEnum() == VerificationStatus.VERIFIED
    }
    val currentMonthPrefix = windowState.pktDateKey.take(7) // yyyy-MM
    val cal = Calendar.getInstance(FajrTimeEngine.PKT_ZONE)
    val dayOfMonth = cal.get(Calendar.DAY_OF_MONTH).coerceAtLeast(1)
    val monthAttended = attendanceRecords.count {
        it.attendanceDate.startsWith(currentMonthPrefix) &&
            it.verificationEnum() == VerificationStatus.VERIFIED
    }
    val monthlyPct = ReportCalculator.calculatePercentage(monthAttended, dayOfMonth)
    val isAccountActive = user.statusEnum() == AccountStatus.ACTIVE

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            RijalEmblemBanner(
                title = "RIJAL-UL-FAJAR",
                subtitle = "Welcome, ${user.fullName}",
                trailing = { UserIdBadge(user.userId) }
            )
        }

        if (!isAccountActive) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                ) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = AbsentRed)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            "Your account has been deactivated by an administrator. Contact the mosque admin to reactivate.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }
        }

        // Live PKT Clock & Attendance Window Card
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = windowState.pktDisplayDate,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${windowState.pktTime12} PKT",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isOnline) VerifiedGreenBg else PendingAmberBg
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (isOnline) Icons.Default.CloudDone else Icons.Default.CloudOff,
                                    contentDescription = null,
                                    tint = if (isOnline) VerifiedGreen else PendingAmber,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = if (isOnline) "Online" else "Offline",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isOnline) VerifiedGreen else PendingAmber
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider()
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(18.dp), tint = DawnGold)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Opens: 6:10 AM PKT", style = MaterialTheme.typography.labelLarge)
                        }
                        Text("Closes: 6:30 AM PKT", style = MaterialTheme.typography.labelLarge)
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    val bannerBg = when (windowState.phase) {
                        FajrWindowPhase.OPEN -> VerifiedGreenBg
                        FajrWindowPhase.BEFORE_OPEN -> GoldLight
                        FajrWindowPhase.CLOSED -> MaterialTheme.colorScheme.surfaceVariant
                    }
                    val bannerFg = when (windowState.phase) {
                        FajrWindowPhase.OPEN -> VerifiedGreen
                        FajrWindowPhase.BEFORE_OPEN -> EmeraldDeep
                        FajrWindowPhase.CLOSED -> MaterialTheme.colorScheme.onSurfaceVariant
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = bannerBg,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = windowState.statusMessage,
                                style = MaterialTheme.typography.titleMedium,
                                color = bannerFg,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "${windowState.countdownLabel}: ${windowState.countdownFormatted}",
                                style = MaterialTheme.typography.labelSmall,
                                color = bannerFg
                            )
                        }
                    }

                    if (windowState.clockTampered) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            color = PendingAmberBg,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Clock notice: ${windowState.suspiciousReason ?: "Device time differs from server."} Offline submissions will be flagged for admin review.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = PendingAmber,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Today's Status & Main CTA
                    if (todayRecord != null) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        "Today's Fajr Attendance",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        "Marked at ${todayRecord.attendanceTime} PKT",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                                VerificationBadge(todayRecord.verificationEnum())
                            }
                        }
                    } else {
                        val canMarkNow = isAccountActive && windowState.phase == FajrWindowPhase.OPEN
                        Button(
                            onClick = onMarkAttendanceClick,
                            enabled = canMarkNow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(60.dp)
                                .testTag("mark_attendance_button"),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldPrimary,
                                disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                        ) {
                            Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(24.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "MARK FAJR ATTENDANCE",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        // KPI Summary Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Card(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Total Days Attended", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = totalDaysAttended.toString(),
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Card(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Monthly Attendance", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = ReportCalculator.formatPercent(monthlyPct),
                            style = MaterialTheme.typography.headlineMedium,
                            color = DawnGold,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Sync Status Strip
        item {
            Card(shape = RoundedCornerShape(18.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            Icons.Default.CloudSync,
                            contentDescription = null,
                            tint = if (pendingQueueCount > 0) PendingAmber else VerifiedGreen
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text("Synchronization Status", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = if (pendingQueueCount > 0) {
                                    "$pendingQueueCount record(s) pending upload"
                                } else {
                                    "All records synchronized"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    TextButton(onClick = onManualSync) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Sync")
                    }
                }
            }
        }

        // Recent Attendance History
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Recent Attendance", style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = onViewHistory) { Text("View All") }
            }
        }

        if (attendanceRecords.isEmpty()) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(24.dp).fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("No Fajr attendance records yet.", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "Return between 6:10 AM and 6:30 AM PKT to mark your first prayer attendance.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(attendanceRecords.take(5), key = { it.id.ifBlank { it.attendanceDate } }) { record ->
                AttendanceHistoryRowCard(record)
            }
        }
    }
}

@Composable
fun AttendanceHistoryRowCard(record: AttendanceRecord) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Base64PhotoAvatar(
                base64 = record.selfiePhotoData,
                contentDescription = "Selfie ${record.attendanceDate}",
                size = 56.dp
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = record.attendanceDate,
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "Time: ${record.attendanceTime} PKT",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    VerificationBadge(record.verificationEnum())
                    SyncStatusBadge(record.syncEnum())
                }
            }
        }
    }
}

@Composable
private fun UserHistoryTab(
    attendanceRecords: List<AttendanceRecord>,
    modifier: Modifier = Modifier
) {
    var filterQuery by remember { mutableStateOf("") }
    val filtered = remember(attendanceRecords, filterQuery) {
        if (filterQuery.isBlank()) attendanceRecords
        else attendanceRecords.filter {
            it.attendanceDate.contains(filterQuery, ignoreCase = true) ||
                it.verificationStatus.contains(filterQuery, ignoreCase = true)
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Attendance History", style = MaterialTheme.typography.headlineMedium)
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = filterQuery,
                onValueChange = { filterQuery = it },
                label = { Text("Filter by date (YYYY-MM-DD) or status") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (filtered.isEmpty()) {
            item {
                Text(
                    "No matching attendance records found.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(filtered, key = { it.id.ifBlank { it.attendanceDate } }) { record ->
                AttendanceHistoryRowCard(record)
            }
        }
    }
}

@Composable
private fun UserMonthlyStatsTab(
    user: UserProfile,
    attendanceRecords: List<AttendanceRecord>,
    todayDateKey: String,
    modifier: Modifier = Modifier
) {
    val cal = Calendar.getInstance(FajrTimeEngine.PKT_ZONE)
    var selectedYear by remember { mutableIntStateOf(cal.get(Calendar.YEAR)) }
    var selectedMonth by remember { mutableIntStateOf(cal.get(Calendar.MONTH) + 1) }

    val monthPrefix = String.format(Locale.US, "%04d-%02d-", selectedYear, selectedMonth)
    val monthRecords = attendanceRecords.filter {
        it.attendanceDate.startsWith(monthPrefix) &&
            it.verificationEnum() == VerificationStatus.VERIFIED
    }
    val eligibleDays = ReportCalculator.calculateUserEligibleDaysToDate(user, todayDateKey)
        .coerceAtLeast(1)
    val totalVerified = attendanceRecords.count { it.verificationEnum() == VerificationStatus.VERIFIED }
    val monthPct = ReportCalculator.calculatePercentage(
        monthRecords.size,
        if (monthPrefix == todayDateKey.take(7) + "-") cal.get(Calendar.DAY_OF_MONTH) else 30
    )

    val dailyPoints = monthRecords
        .groupBy { it.attendanceDate }
        .toSortedMap()
        .map { (date, list) -> date to list.size }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Monthly Statistics", style = MaterialTheme.typography.headlineMedium)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(onClick = {
                if (selectedMonth == 1) { selectedMonth = 12; selectedYear-- } else selectedMonth--
            }) { Text("Prev Month") }
            Text(
                text = String.format(Locale.US, "%04d-%02d", selectedYear, selectedMonth),
                style = MaterialTheme.typography.titleLarge
            )
            OutlinedButton(onClick = {
                if (selectedMonth == 12) { selectedMonth = 1; selectedYear++ } else selectedMonth++
            }) { Text("Next Month") }
        }

        Card(shape = RoundedCornerShape(20.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                AttendanceDonutChart(percentage = monthPct, centerLabel = "Month")
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Month Verified: ${monthRecords.size}", style = MaterialTheme.typography.titleMedium)
                    Text("Lifetime Verified: $totalVerified", style = MaterialTheme.typography.bodyLarge)
                    Text("Eligible Days Since Reg: $eligibleDays", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        Card(shape = RoundedCornerShape(20.dp)) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Daily Attendance Trend", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                DailyTrendBarChart(points = dailyPoints)
            }
        }
    }
}

@Composable
private fun UserProfileAndSettingsTab(
    user: UserProfile,
    localEntities: List<LocalAttendanceEntity>,
    sessionConfig: SessionConfig,
    isOnline: Boolean,
    isAdminAccount: Boolean,
    onManualSync: () -> Unit,
    onUpdateProfile: (String, String, String?, String?) -> Unit,
    onToggleRememberMe: (Boolean) -> Unit,
    onToggleLocalPin: (Boolean) -> Unit,
    onLockApp: () -> Unit,
    onSwitchToAdmin: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var editMode by remember { mutableStateOf(false) }
    var fullName by remember(user) { mutableStateOf(user.fullName) }
    var fatherName by remember(user) { mutableStateOf(user.fatherName) }
    var email by remember(user) { mutableStateOf(user.email ?: "") }
    var photoBase64 by remember(user) { mutableStateOf(user.profilePhotoData) }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            photoBase64 = ImageUtils.compressUriToBase64(context, uri, 360, 60)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Profile & Settings", style = MaterialTheme.typography.headlineMedium)

        // Profile Identity Card
        Card(shape = RoundedCornerShape(20.dp)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Base64PhotoAvatar(
                        base64 = photoBase64,
                        contentDescription = user.fullName,
                        size = 72.dp
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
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
                Text("Mobile: ${user.mobileNumber}", style = MaterialTheme.typography.bodyLarge)
                Text("Email: ${user.email ?: "Not provided"}", style = MaterialTheme.typography.bodyMedium)
                Text("Registered: ${user.registrationDate}", style = MaterialTheme.typography.bodyMedium)

                if (editMode) {
                    OutlinedTextField(
                        value = fullName,
                        onValueChange = { fullName = it },
                        label = { Text("Full Name") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = fatherName,
                        onValueChange = { fatherName = it },
                        label = { Text("Father's Name") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("Email") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(onClick = {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) {
                        Text("Change Profile Photo")
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { editMode = false }, modifier = Modifier.weight(1f)) {
                            Text("Cancel")
                        }
                        Button(
                            onClick = {
                                onUpdateProfile(fullName, fatherName, email, photoBase64)
                                editMode = false
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Save")
                        }
                    }
                } else {
                    OutlinedButton(onClick = { editMode = true }) {
                        Text("Edit Profile")
                    }
                }
            }
        }

        // Synchronization Status Details
        Card(shape = RoundedCornerShape(20.dp)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Synchronization Queue", style = MaterialTheme.typography.titleMedium)
                    StatusPill(
                        label = if (isOnline) "Network Ready" else "Offline Mode",
                        backgroundColor = if (isOnline) VerifiedGreenBg else PendingAmberBg,
                        textColor = if (isOnline) VerifiedGreen else PendingAmber
                    )
                }
                val synced = localEntities.count { it.synchronizationStatus == SyncStatus.SYNCED.name }
                val pendingSync = localEntities.count { it.synchronizationStatus == SyncStatus.PENDING_SYNC.name }
                val failedSync = localEntities.count { it.synchronizationStatus == SyncStatus.SYNC_FAILED.name }
                val pendingAdmin = localEntities.count { it.synchronizationStatus == SyncStatus.PENDING_ADMIN_VERIFICATION.name }
                Text("• Successfully Synced: $synced", style = MaterialTheme.typography.bodyMedium)
                Text("• Pending Synchronization: $pendingSync", style = MaterialTheme.typography.bodyMedium)
                Text("• Synchronization Failed: $failedSync", style = MaterialTheme.typography.bodyMedium)
                Text("• Pending Admin Verification: $pendingAdmin", style = MaterialTheme.typography.bodyMedium)
                Button(onClick = onManualSync, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Refresh, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Synchronize Now")
                }
            }
        }

        // App & Security Settings
        Card(shape = RoundedCornerShape(20.dp)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Security & Session", style = MaterialTheme.typography.titleMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Remember Me on this device", style = MaterialTheme.typography.bodyLarge)
                    Switch(checked = sessionConfig.rememberMe, onCheckedChange = onToggleRememberMe)
                }
                if (sessionConfig.localPasscodeHash.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Local Passcode Lock", style = MaterialTheme.typography.bodyLarge)
                        Switch(checked = sessionConfig.localPasscodeEnabled, onCheckedChange = onToggleLocalPin)
                    }
                    OutlinedButton(onClick = onLockApp, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Lock, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Lock Session Now")
                    }
                }
                if (isAdminAccount) {
                    Button(
                        onClick = onSwitchToAdmin,
                        modifier = Modifier.fillMaxWidth().testTag("switch_to_admin_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldDeep)
                    ) {
                        Icon(Icons.Default.AdminPanelSettings, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Open Owner / Admin Portal")
                    }
                }
                OutlinedButton(
                    onClick = onSignOut,
                    modifier = Modifier.fillMaxWidth().testTag("user_sign_out_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Logout")
                }
            }
        }
    }
}
