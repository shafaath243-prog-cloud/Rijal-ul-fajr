package com.example.ui.screens.admin

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.model.AdminRole
import com.example.data.model.AdminUser
import com.example.data.model.AttendanceRecord
import com.example.data.model.AuditLogEntry
import com.example.data.model.MosqueSettings
import com.example.data.model.UserProfile
import com.example.data.model.VerificationStatus
import com.example.domain.export.DailyAttendanceSummary
import com.example.domain.export.DataExporter
import com.example.domain.export.PeriodReportSummary
import com.example.domain.export.ReportCalculator
import com.example.domain.location.LocationVerifier
import com.example.ui.components.Base64PhotoAvatar
import com.example.ui.components.DailyTrendBarChart
import com.example.ui.components.UserIdBadge
import com.example.ui.theme.AbsentRed
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.PendingAmber
import com.example.ui.theme.VerifiedGreen
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun AdminReportsTab(
    todaySummary: DailyAttendanceSummary,
    selectedDateSummary: DailyAttendanceSummary,
    monthlyReport: PeriodReportSummary,
    yearlyReport: PeriodReportSummary,
    users: List<UserProfile>,
    attendance: List<AttendanceRecord>,
    selectedYear: Int,
    selectedMonth: Int,
    onChangeMonthYear: (Int, Int) -> Unit,
    onSelectDate: (String) -> Unit,
    onOpenExport: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var tabIdx by remember { mutableIntStateOf(0) }

    Column(modifier = modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = tabIdx) {
            Tab(selected = tabIdx == 0, onClick = { tabIdx = 0 }, text = { Text("Daily") })
            Tab(selected = tabIdx == 1, onClick = { tabIdx = 1 }, text = { Text("Monthly") })
            Tab(selected = tabIdx == 2, onClick = { tabIdx = 2 }, text = { Text("Yearly") })
            Tab(selected = tabIdx == 3, onClick = { tabIdx = 3 }, text = { Text("Users") })
        }

        when (tabIdx) {
            0 -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showDatePicker(context, selectedDateSummary.dateKey) { onSelectDate(it) } },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.CalendarToday, null, Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(selectedDateSummary.dateKey)
                            }
                            Button(onClick = onOpenExport) {
                                Icon(Icons.Default.Download, null, Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Export")
                            }
                        }
                    }

                    item {
                        Card(shape = RoundedCornerShape(18.dp)) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("RIJAL-UL-FAJAR", style = MaterialTheme.typography.titleLarge, color = EmeraldPrimary)
                                Text("DAILY ATTENDANCE REPORT", style = MaterialTheme.typography.labelLarge)
                                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                                Text("Date: ${selectedDateSummary.dateKey}")
                                Text("Total Registered People: ${selectedDateSummary.totalRegistered}")
                                Text("Active Eligible Users: ${selectedDateSummary.activeEligibleCount}")
                                Text("Present Today (Verified): ${selectedDateSummary.presentCount}", color = VerifiedGreen, fontWeight = FontWeight.SemiBold)
                                Text("Absent Today: ${selectedDateSummary.absentCount}", color = AbsentRed)
                                Text("Pending Verification: ${selectedDateSummary.pendingCount}", color = PendingAmber)
                                Text("Attendance Percentage: ${selectedDateSummary.formattedPercentage}", fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    item { Text("Present People (${selectedDateSummary.presentCount})", style = MaterialTheme.typography.titleMedium) }
                    items(selectedDateSummary.presentVerifiedRecords, key = { "p_${it.userId}" }) { rec ->
                        Card(shape = RoundedCornerShape(12.dp)) {
                            Row(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Base64PhotoAvatar(rec.selfiePhotoData, rec.fullName, size = 44.dp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text("${rec.userId} — ${rec.fullName}", style = MaterialTheme.typography.titleMedium)
                                    Text("Time: ${rec.attendanceTime} PKT", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }

                    item { Text("Pending Verification (${selectedDateSummary.pendingCount})", style = MaterialTheme.typography.titleMedium) }
                    items(selectedDateSummary.pendingOrFlaggedRecords, key = { "pv_${it.userId}" }) { rec ->
                        Card(shape = RoundedCornerShape(12.dp)) {
                            Row(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Base64PhotoAvatar(rec.selfiePhotoData, rec.fullName, size = 44.dp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text("${rec.userId} — ${rec.fullName}", style = MaterialTheme.typography.titleMedium)
                                    Text("${rec.verificationStatus} (${rec.attendanceTime})", color = PendingAmber)
                                }
                            }
                        }
                    }

                    item { Text("Absent People (${selectedDateSummary.absentCount})", style = MaterialTheme.typography.titleMedium) }
                    items(selectedDateSummary.absentUsers, key = { "a_${it.authUid}" }) { u ->
                        Card(shape = RoundedCornerShape(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("${u.userId} — ${u.fullName}")
                                Text(u.mobileNumber, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
            1 -> PeriodReportView(
                title = "Monthly Report (${monthlyReport.label})",
                report = monthlyReport,
                headerControls = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(onClick = {
                            if (selectedMonth == 1) onChangeMonthYear(selectedYear - 1, 12)
                            else onChangeMonthYear(selectedYear, selectedMonth - 1)
                        }) { Text("Prev Month") }
                        Text(monthlyReport.label, style = MaterialTheme.typography.titleLarge)
                        OutlinedButton(onClick = {
                            if (selectedMonth == 12) onChangeMonthYear(selectedYear + 1, 1)
                            else onChangeMonthYear(selectedYear, selectedMonth + 1)
                        }) { Text("Next Month") }
                    }
                },
                onOpenExport = onOpenExport
            )
            2 -> PeriodReportView(
                title = "Yearly Report (${yearlyReport.label})",
                report = yearlyReport,
                headerControls = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(onClick = { onChangeMonthYear(selectedYear - 1, selectedMonth) }) { Text("Prev Year") }
                        Text(yearlyReport.label, style = MaterialTheme.typography.titleLarge)
                        OutlinedButton(onClick = { onChangeMonthYear(selectedYear + 1, selectedMonth) }) { Text("Next Year") }
                    }
                },
                onOpenExport = onOpenExport
            )
            3 -> {
                val stats = remember(users, attendance, todaySummary.dateKey) {
                    users.map { u ->
                        val attended = attendance.count {
                            it.userId == u.userId && it.verificationEnum() == VerificationStatus.VERIFIED
                        }
                        val eligible = ReportCalculator.calculateUserEligibleDaysToDate(u, todaySummary.dateKey)
                        Triple(u, attended to eligible, ReportCalculator.calculatePercentage(attended, eligible))
                    }.sortedByDescending { it.third }
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item { Text("Individual Attendance Reports", style = MaterialTheme.typography.titleLarge) }
                    items(stats, key = { it.first.authUid }) { (u, counts, pct) ->
                        Card(shape = RoundedCornerShape(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    UserIdBadge(u.userId)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(u.fullName, style = MaterialTheme.typography.titleMedium)
                                    Text("Attended ${counts.first} / ${counts.second} eligible days", style = MaterialTheme.typography.bodyMedium)
                                }
                                Text(
                                    ReportCalculator.formatPercent(pct),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = EmeraldPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PeriodReportView(
    title: String,
    report: PeriodReportSummary,
    headerControls: @Composable () -> Unit,
    onOpenExport: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            headerControls()
            Spacer(modifier = Modifier.height(8.dp))
            Card(shape = RoundedCornerShape(18.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(title, style = MaterialTheme.typography.titleLarge)
                        OutlinedButton(onClick = onOpenExport) { Text("Export") }
                    }
                    Text("Total Registered: ${report.totalRegistered}")
                    Text("Active Users: ${report.activeUsers}")
                    Text("Total Verified Attendance: ${report.totalAttendanceRecords}")
                    Text("Average Daily Attendance: ${String.format(Locale.US, "%.2f", report.averageDailyAttendance)}")
                    Text("Highest Day: ${report.highestDay?.let { "${it.first} (${it.second})" } ?: "—"}")
                    Text("Lowest Day: ${report.lowestDay?.let { "${it.first} (${it.second})" } ?: "—"}")
                }
            }
        }
        item {
            Card(shape = RoundedCornerShape(18.dp)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Daily Attendance Trend", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    DailyTrendBarChart(points = report.dailyTrend)
                }
            }
        }
        item { Text("Individual Percentages", style = MaterialTheme.typography.titleMedium) }
        items(report.individualStats, key = { it.user.authUid }) { stat ->
            Card(shape = RoundedCornerShape(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("${stat.user.userId} • ${stat.user.fullName}", style = MaterialTheme.typography.titleMedium)
                        Text("${stat.attendedDays} / ${stat.eligibleDays} days", style = MaterialTheme.typography.bodyMedium)
                    }
                    Text(ReportCalculator.formatPercent(stat.percentage), fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DataExportScreen(
    users: List<UserProfile>,
    attendance: List<AttendanceRecord>,
    selectedDate: String,
    selectedYear: Int,
    selectedMonth: Int,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var reportScope by remember { mutableStateOf("DAILY") } // DAILY, MONTHLY, YEARLY, INDIVIDUAL, ABSENT
    var statusFilter by remember { mutableStateOf("ALL") }
    var targetDate by remember { mutableStateOf(selectedDate) }
    var selectedUserId by remember { mutableStateOf(users.firstOrNull()?.userId ?: "") }
    var exportFeedback by remember { mutableStateOf<String?>(null) }

    val usersById = remember(users) { users.associateBy { it.userId } }

    val filteredRecords = remember(attendance, reportScope, statusFilter, targetDate, selectedYear, selectedMonth, selectedUserId) {
        val monthPrefix = String.format(Locale.US, "%04d-%02d-", selectedYear, selectedMonth)
        val yearPrefix = String.format(Locale.US, "%04d-", selectedYear)
        attendance.filter { rec ->
            val scopeMatch = when (reportScope) {
                "DAILY" -> rec.attendanceDate == targetDate
                "MONTHLY" -> rec.attendanceDate.startsWith(monthPrefix)
                "YEARLY" -> rec.attendanceDate.startsWith(yearPrefix)
                "INDIVIDUAL" -> rec.userId == selectedUserId
                else -> false
            }
            val statusMatch = statusFilter == "ALL" || rec.verificationStatus == statusFilter
            scopeMatch && statusMatch
        }
    }

    val exportRows = remember(reportScope, filteredRecords, users, attendance, targetDate, usersById) {
        if (reportScope == "ABSENT") {
            val summary = ReportCalculator.buildDailySummary(targetDate, users, attendance)
            DataExporter.buildAbsentRows(summary.absentUsers, targetDate)
        } else {
            DataExporter.buildAttendanceRows(filteredRecords, usersById)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Export & Download Data") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Report Scope", style = MaterialTheme.typography.titleMedium)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("DAILY", "MONTHLY", "YEARLY", "INDIVIDUAL", "ABSENT").forEach { scope ->
                    FilterChip(
                        selected = reportScope == scope,
                        onClick = { reportScope = scope },
                        label = { Text(scope) }
                    )
                }
            }

            if (reportScope == "DAILY" || reportScope == "ABSENT") {
                OutlinedButton(onClick = { showDatePicker(context, targetDate) { targetDate = it } }) {
                    Text("Target Date: $targetDate")
                }
            }
            if (reportScope == "INDIVIDUAL" && users.isNotEmpty()) {
                OutlinedTextField(
                    value = selectedUserId,
                    onValueChange = { selectedUserId = it },
                    label = { Text("User ID (e.g. FA-00001)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (reportScope != "ABSENT") {
                Text("Verification Filter", style = MaterialTheme.typography.titleMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("ALL", "VERIFIED", "PENDING_VERIFICATION", "FLAGGED", "REJECTED").forEach { st ->
                        FilterChip(selected = statusFilter == st, onClick = { statusFilter = st }, label = { Text(st) })
                    }
                }
            }

            Card(shape = RoundedCornerShape(16.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Rows Ready to Export: ${exportRows.size}", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Columns: Serial Number, User ID, Full Name, Father's Name, Mobile Number, Registration Date, Attendance Date, Attendance Time, Verification Status",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Button(
                onClick = {
                    val fileName = "rijal_${reportScope.lowercase()}_${targetDate}.xlsx"
                    val file = DataExporter.writeXlsxFile(context, fileName, reportScope, exportRows)
                    exportFeedback = "Generated $fileName (${file.length()} bytes)"
                    DataExporter.shareFile(
                        context,
                        file,
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                        "Share Excel Report"
                    )
                },
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) {
                Icon(Icons.Default.Download, null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Download & Share Excel (.xlsx)")
            }

            OutlinedButton(
                onClick = {
                    val fileName = "rijal_${reportScope.lowercase()}_${targetDate}.csv"
                    val file = DataExporter.writeCsvFile(context, fileName, exportRows)
                    exportFeedback = "Generated $fileName (${file.length()} bytes)"
                    DataExporter.shareFile(context, file, "text/csv", "Share CSV Report")
                },
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) {
                Text("Download & Share CSV (.csv)")
            }

            if (reportScope != "ABSENT") {
                OutlinedButton(
                    onClick = {
                        val fileName = "rijal_photos_${reportScope.lowercase()}_${targetDate}.zip"
                        val file = DataExporter.writePhotoBundleZip(context, fileName, filteredRecords)
                        exportFeedback = "Bundled ${filteredRecords.size} photo records into $fileName"
                        DataExporter.shareFile(context, file, "application/zip", "Share Selfie Photo Archive")
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp)
                ) {
                    Icon(Icons.Default.PhotoLibrary, null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Export Organized Selfie Photos (.zip)")
                }
            }

            if (exportFeedback != null) {
                Text(exportFeedback!!, color = VerifiedGreen, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MosqueLocationSettingsScreen(
    currentSettings: MosqueSettings,
    onSave: (MosqueSettings) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var mosqueName by remember(currentSettings) { mutableStateOf(currentSettings.mosqueName) }
    var mosqueAddress by remember(currentSettings) { mutableStateOf(currentSettings.mosqueAddress) }
    var latText by remember(currentSettings) { mutableStateOf(currentSettings.latitude.toString()) }
    var lonText by remember(currentSettings) { mutableStateOf(currentSettings.longitude.toString()) }
    var radiusText by remember(currentSettings) { mutableStateOf(currentSettings.permittedRadiusMeters.toInt().toString()) }
    var enabled by remember(currentSettings) { mutableStateOf(currentSettings.locationVerificationEnabled) }
    var msg by remember { mutableStateOf<String?>(null) }

    val locLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        if (perms.values.any { it }) {
            scope.launch {
                val coords = LocationVerifier.getCurrentCoordinates(context)
                if (coords != null) {
                    latText = coords.first.toString()
                    lonText = coords.second.toString()
                    msg = "Captured current mosque coordinates."
                } else {
                    msg = "Unable to obtain GPS fix."
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("MOSQUE LOCATION SETTINGS") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Card(shape = RoundedCornerShape(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Enable Location Verification", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Optional geofence check. Users outside radius are flagged for review rather than trusted solely by GPS.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = enabled, onCheckedChange = { enabled = it })
                }
            }

            OutlinedTextField(
                value = mosqueName,
                onValueChange = { mosqueName = it },
                label = { Text("Mosque Name") },
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = mosqueAddress,
                onValueChange = { mosqueAddress = it },
                label = { Text("Mosque Address") },
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = latText,
                    onValueChange = { latText = it },
                    label = { Text("Latitude") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = lonText,
                    onValueChange = { lonText = it },
                    label = { Text("Longitude") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f)
                )
            }
            OutlinedButton(
                onClick = {
                    val granted = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.ACCESS_FINE_LOCATION
                    ) == PackageManager.PERMISSION_GRANTED
                    if (granted) {
                        scope.launch {
                            val coords = LocationVerifier.getCurrentCoordinates(context)
                            if (coords != null) {
                                latText = coords.first.toString()
                                lonText = coords.second.toString()
                                msg = "Updated from current GPS."
                            } else {
                                msg = "GPS fix unavailable."
                            }
                        }
                    } else {
                        locLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.MyLocation, null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Use Current GPS Coordinates")
            }

            OutlinedTextField(
                value = radiusText,
                onValueChange = { radiusText = it },
                label = { Text("Permitted Radius (Meters, 10–5000)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )

            if (msg != null) {
                Text(msg!!, color = MaterialTheme.colorScheme.primary)
            }

            Button(
                onClick = {
                    val lat = latText.toDoubleOrNull()
                    val lon = lonText.toDoubleOrNull()
                    val radius = radiusText.toDoubleOrNull()
                    if (mosqueName.trim().length < 2 || lat == null || lon == null || radius == null) {
                        msg = "Please provide valid mosque name, coordinates, and radius."
                    } else {
                        onSave(
                            currentSettings.copy(
                                mosqueName = mosqueName.trim(),
                                mosqueAddress = mosqueAddress.trim(),
                                latitude = lat.coerceIn(-90.0, 90.0),
                                longitude = lon.coerceIn(-180.0, 180.0),
                                permittedRadiusMeters = radius.coerceIn(10.0, 5000.0),
                                locationVerificationEnabled = enabled
                            )
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) {
                Text("Save Mosque Location Settings")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminBackupAdminsAndAuditScreen(
    isOwner: Boolean,
    users: List<UserProfile>,
    attendance: List<AttendanceRecord>,
    mosqueSettings: MosqueSettings,
    admins: List<AdminUser>,
    auditLogs: List<AuditLogEntry>,
    onAddAdmin: (String, String, String, AdminRole) -> Unit,
    onToggleAdminStatus: (AdminUser) -> Unit,
    onRestoreBackupJson: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    var targetUid by remember { mutableStateOf("") }
    var adminName by remember { mutableStateOf("") }
    var adminEmail by remember { mutableStateOf("") }

    val restoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            if (!text.isNullOrBlank()) {
                onRestoreBackupJson(text)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Backup, Admins & Audit Logs") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Backup/Restore") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Audit Logs") })
                if (isOwner) {
                    Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("Admins") })
                }
            }

            when (tab) {
                0 -> Column(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Card(shape = RoundedCornerShape(18.dp)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Database Backup & Retention", style = MaterialTheme.typography.titleLarge)
                            Text("Users: ${users.size} | Attendance Records: ${attendance.size}")
                            Text(
                                "Attendance records are immutable and retained even if accounts are deactivated or deleted.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Button(
                        onClick = {
                            val file = DataExporter.writeBackupJsonFile(
                                context,
                                "rijal_backup_${System.currentTimeMillis()}.json",
                                users,
                                attendance,
                                mosqueSettings
                            )
                            DataExporter.shareFile(context, file, "application/json", "Save Rijal-ul-Fajar Backup")
                        },
                        modifier = Modifier.fillMaxWidth().height(52.dp)
                    ) {
                        Icon(Icons.Default.Backup, null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Download Full JSON Backup")
                    }
                    OutlinedButton(
                        onClick = { restoreLauncher.launch(arrayOf("application/json", "text/plain")) },
                        modifier = Modifier.fillMaxWidth().height(52.dp)
                    ) {
                        Icon(Icons.Default.Restore, null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Restore Missing Records from Backup")
                    }
                }
                1 -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(auditLogs, key = { it.id.ifBlank { "${it.action}_${it.affectedUserId}_${it.timestamp}" } }) { log ->
                        Card(shape = RoundedCornerShape(14.dp)) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("${log.action} • Target: ${log.affectedUserId}", style = MaterialTheme.typography.titleMedium)
                                Text("Admin: ${log.adminEmail}", style = MaterialTheme.typography.bodyMedium)
                                Text("${log.previousValue} -> ${log.newValue}", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
                2 -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Card(shape = RoundedCornerShape(18.dp)) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Authorize New Admin (Owner Only)", style = MaterialTheme.typography.titleMedium)
                                OutlinedTextField(value = targetUid, onValueChange = { targetUid = it }, label = { Text("Google Auth UID") }, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(value = adminName, onValueChange = { adminName = it }, label = { Text("Admin Name") }, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(value = adminEmail, onValueChange = { adminEmail = it }, label = { Text("Admin Email") }, modifier = Modifier.fillMaxWidth())
                                Button(
                                    onClick = {
                                        onAddAdmin(targetUid, adminName, adminEmail, AdminRole.ADMIN)
                                        targetUid = ""; adminName = ""; adminEmail = ""
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Grant Admin Access")
                                }
                            }
                        }
                    }
                    items(admins, key = { it.authUid }) { adm ->
                        Card(shape = RoundedCornerShape(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${adm.name} (${adm.role})", style = MaterialTheme.typography.titleMedium)
                                    Text(adm.email, style = MaterialTheme.typography.bodyMedium)
                                    Text("Status: ${adm.accountStatus}", style = MaterialTheme.typography.labelSmall)
                                }
                                OutlinedButton(onClick = { onToggleAdminStatus(adm) }) {
                                    Text(if (adm.accountStatus == "ACTIVE") "Disable" else "Enable")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
