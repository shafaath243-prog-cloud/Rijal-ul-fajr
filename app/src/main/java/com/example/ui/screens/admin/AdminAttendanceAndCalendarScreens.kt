package com.example.ui.screens.admin

import android.app.DatePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.AttendanceRecord
import com.example.data.model.UserProfile
import com.example.data.model.VerificationStatus
import com.example.domain.export.CalendarDayIndicator
import com.example.domain.export.DailyAttendanceSummary
import com.example.domain.export.DataExporter
import com.example.domain.export.ReportCalculator
import com.example.domain.time.FajrTimeEngine
import com.example.ui.components.AccountStatusBadge
import com.example.ui.components.Base64PhotoAvatar
import com.example.ui.components.UserIdBadge
import com.example.ui.components.VerificationBadge
import com.example.ui.theme.AbsentRed
import com.example.ui.theme.AbsentRedBg
import com.example.ui.theme.DawnGold
import com.example.ui.theme.NeutralGrey
import com.example.ui.theme.NeutralGreyBg
import com.example.ui.theme.PendingAmber
import com.example.ui.theme.PendingAmberBg
import com.example.ui.theme.VerifiedGreen
import com.example.ui.theme.VerifiedGreenBg
import java.util.Calendar
import java.util.Locale

@Composable
fun DailyAttendanceRecordsTab(
    summary: DailyAttendanceSummary,
    onSelectDate: (String) -> Unit,
    onReviewAttendance: (AttendanceRecord, VerificationStatus, String) -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenAbsent: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var search by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("ALL") }
    var reviewTarget by remember { mutableStateOf<AttendanceRecord?>(null) }

    val allDayRecords = remember(summary) {
        (summary.presentVerifiedRecords + summary.pendingOrFlaggedRecords + summary.rejectedRecords)
            .sortedBy { it.attendanceTime }
    }

    val filtered = remember(allDayRecords, search, statusFilter) {
        allDayRecords.filter { r ->
            val matchStatus = statusFilter == "ALL" || r.verificationStatus == statusFilter
            val matchSearch = search.isBlank() ||
                r.fullName.contains(search, ignoreCase = true) ||
                r.userId.contains(search, ignoreCase = true)
            matchStatus && matchSearch
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("DAILY ATTENDANCE RECORDS", style = MaterialTheme.typography.headlineMedium)
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = {
                        showDatePicker(context, summary.dateKey) { onSelectDate(it) }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.CalendarToday, null, Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(summary.dateKey)
                }
                OutlinedButton(onClick = onOpenCalendar) { Text("Calendar") }
                OutlinedButton(onClick = onOpenAbsent) { Text("Absent (${summary.absentCount})") }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Verified Present: ${summary.presentCount} / ${summary.activeEligibleCount} (${summary.formattedPercentage}) • Pending: ${summary.pendingCount}",
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(12.dp)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                label = { Text("Search name or User ID") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(selected = statusFilter == "ALL", onClick = { statusFilter = "ALL" }, label = { Text("All (${allDayRecords.size})") })
                FilterChip(selected = statusFilter == "VERIFIED", onClick = { statusFilter = "VERIFIED" }, label = { Text("Verified") })
                FilterChip(selected = statusFilter == "PENDING_VERIFICATION", onClick = { statusFilter = "PENDING_VERIFICATION" }, label = { Text("Pending") })
                FilterChip(selected = statusFilter == "FLAGGED", onClick = { statusFilter = "FLAGGED" }, label = { Text("Flagged") })
                FilterChip(selected = statusFilter == "REJECTED", onClick = { statusFilter = "REJECTED" }, label = { Text("Rejected") })
            }
        }

        if (filtered.isEmpty()) {
            item {
                Text(
                    "No attendance records match the selected date and filter.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            itemsIndexed(filtered, key = { _, r -> r.id.ifBlank { "${r.userId}_${r.attendanceDate}" } }) { idx, rec ->
                Card(shape = RoundedCornerShape(16.dp)) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("#${idx + 1}", style = MaterialTheme.typography.labelSmall)
                            Spacer(modifier = Modifier.width(8.dp))
                            Base64PhotoAvatar(rec.selfiePhotoData, "${rec.fullName} selfie", size = 56.dp)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rec.fullName, style = MaterialTheme.typography.titleMedium)
                                Text("S/O ${rec.fatherName} • ${rec.mobileNumber}", style = MaterialTheme.typography.bodyMedium)
                                Text("Time: ${rec.attendanceTime} PKT", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                UserIdBadge(rec.userId)
                                VerificationBadge(rec.verificationEnum())
                            }
                            TextButton(onClick = { reviewTarget = rec }) {
                                Text("Review")
                            }
                        }
                    }
                }
            }
        }
    }

    if (reviewTarget != null) {
        AttendanceReviewDialog(
            record = reviewTarget!!,
            onSubmit = { status, notes ->
                onReviewAttendance(reviewTarget!!, status, notes)
                reviewTarget = null
            },
            onDismiss = { reviewTarget = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateWiseCalendarScreen(
    users: List<UserProfile>,
    attendance: List<AttendanceRecord>,
    selectedDateSummary: DailyAttendanceSummary,
    compareSummary: DailyAttendanceSummary?,
    onSelectDate: (String) -> Unit,
    onSelectCompareDate: (String?) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val todayKey = FajrTimeEngine.formatPktDateKey(System.currentTimeMillis())
    val cal = Calendar.getInstance(FajrTimeEngine.PKT_ZONE)
    var year by remember { mutableIntStateOf(cal.get(Calendar.YEAR)) }
    var month by remember { mutableIntStateOf(cal.get(Calendar.MONTH) + 1) }

    val monthCal = remember(year, month) {
        Calendar.getInstance(FajrTimeEngine.PKT_ZONE).apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, 1)
        }
    }
    val daysInMonth = monthCal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val firstDayOfWeekOffset = monthCal.get(Calendar.DAY_OF_WEEK) - 1 // Sunday = 0

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Date-Wise Attendance Calendar") },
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(onClick = {
                        if (month == 1) { month = 12; year-- } else month--
                    }) { Text("Prev") }
                    Text(
                        String.format(Locale.US, "%04d - %02d", year, month),
                        style = MaterialTheme.typography.titleLarge
                    )
                    OutlinedButton(onClick = {
                        if (month == 12) { month = 1; year++ } else month++
                    }) { Text("Next") }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Legend
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    LegendDot("Recorded", VerifiedGreen)
                    LegendDot("Absent", AbsentRed)
                    LegendDot("Pending", PendingAmber)
                    LegendDot("No Record", NeutralGrey)
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Weekday headers
                Row(modifier = Modifier.fillMaxWidth()) {
                    listOf("Su", "Mo", "Tu", "We", "Th", "Fr", "Sa").forEach { d ->
                        Text(
                            text = d,
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Calendar Grid Rows
                val totalCells = firstDayOfWeekOffset + daysInMonth
                val rows = (totalCells + 6) / 7
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (r in 0 until rows) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            for (c in 0 until 7) {
                                val cellIndex = r * 7 + c
                                val dayNum = cellIndex - firstDayOfWeekOffset + 1
                                if (dayNum in 1..daysInMonth) {
                                    val dateKey = String.format(Locale.US, "%04d-%02d-%02d", year, month, dayNum)
                                    val indicator = ReportCalculator.calendarIndicatorForDate(
                                        dateKey, todayKey, users, attendance
                                    )
                                    val (bg, fg) = when (indicator) {
                                        CalendarDayIndicator.GREEN_RECORDED -> VerifiedGreenBg to VerifiedGreen
                                        CalendarDayIndicator.RED_ABSENT -> AbsentRedBg to AbsentRed
                                        CalendarDayIndicator.YELLOW_PENDING -> PendingAmberBg to PendingAmber
                                        CalendarDayIndicator.GREY_NO_RECORD -> NeutralGreyBg to NeutralGrey
                                    }
                                    val isSelected = selectedDateSummary.dateKey == dateKey
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(bg)
                                            .border(
                                                width = if (isSelected) 2.dp else 0.dp,
                                                color = if (isSelected) DawnGold else bg,
                                                shape = RoundedCornerShape(10.dp)
                                            )
                                            .clickable { onSelectDate(dateKey) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = dayNum.toString(),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            color = fg
                                        )
                                    }
                                } else {
                                    Spacer(modifier = Modifier.weight(1f).aspectRatio(1f))
                                }
                            }
                        }
                    }
                }
            }

            // Selected Date Detailed Report
            item {
                Card(shape = RoundedCornerShape(18.dp)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Report: ${selectedDateSummary.dateKey}", style = MaterialTheme.typography.titleLarge)
                            TextButton(onClick = {
                                showDatePicker(context, selectedDateSummary.dateKey) { onSelectCompareDate(it) }
                            }) {
                                Icon(Icons.AutoMirrored.Filled.CompareArrows, null, Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Compare")
                            }
                        }
                        Text("Eligible Active: ${selectedDateSummary.activeEligibleCount} | Present: ${selectedDateSummary.presentCount} | Absent: ${selectedDateSummary.absentCount} | Pending: ${selectedDateSummary.pendingCount}")
                        Text("Attendance Rate: ${selectedDateSummary.formattedPercentage}", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)

                        if (compareSummary != null) {
                            HorizontalDivider()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Comparison: ${compareSummary.dateKey}", style = MaterialTheme.typography.titleMedium)
                                TextButton(onClick = { onSelectCompareDate(null) }) { Text("Clear") }
                            }
                            Text("Present: ${compareSummary.presentCount} vs ${selectedDateSummary.presentCount} (${compareSummary.formattedPercentage} vs ${selectedDateSummary.formattedPercentage})")
                        }
                    }
                }
            }

            item {
                Text("Present (${selectedDateSummary.presentVerifiedRecords.size})", style = MaterialTheme.typography.titleMedium)
            }
            items(selectedDateSummary.presentVerifiedRecords, key = { it.id.ifBlank { it.userId } }) { rec ->
                Card(shape = RoundedCornerShape(14.dp)) {
                    Row(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Base64PhotoAvatar(rec.selfiePhotoData, rec.fullName, size = 44.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${rec.userId} • ${rec.fullName}", style = MaterialTheme.typography.titleMedium)
                            Text("Time: ${rec.attendanceTime} PKT", style = MaterialTheme.typography.labelSmall)
                        }
                        VerificationBadge(rec.verificationEnum())
                    }
                }
            }

            item {
                Text("Absent (${selectedDateSummary.absentUsers.size})", style = MaterialTheme.typography.titleMedium)
            }
            items(selectedDateSummary.absentUsers, key = { "abs_${it.authUid}" }) { u ->
                Card(shape = RoundedCornerShape(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("${u.userId} • ${u.fullName}", style = MaterialTheme.typography.titleMedium)
                            Text("S/O ${u.fatherName} • ${u.mobileNumber}", style = MaterialTheme.typography.bodyMedium)
                        }
                        Text("ABSENT", color = AbsentRed, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendDot(label: String, color: androidx.compose.ui.graphics.Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(modifier = Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AbsentPeopleScreen(
    summary: DailyAttendanceSummary,
    onSelectDate: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var search by remember { mutableStateOf("") }
    val filtered = remember(summary.absentUsers, search) {
        if (search.isBlank()) summary.absentUsers
        else summary.absentUsers.filter {
            it.fullName.contains(search, ignoreCase = true) ||
                it.userId.contains(search, ignoreCase = true) ||
                it.mobileNumber.contains(search, ignoreCase = true)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("ABSENT PEOPLE (${filtered.size})") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = {
                        val rows = DataExporter.buildAbsentRows(filtered, summary.dateKey)
                        val file = DataExporter.writeCsvFile(context, "absent_${summary.dateKey}.csv", rows)
                        DataExporter.shareFile(context, file, "text/csv", "Export Absent List")
                    }) {
                        Icon(Icons.Default.Download, contentDescription = "Export Absent CSV")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { showDatePicker(context, summary.dateKey) { onSelectDate(it) } },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.CalendarToday, null, Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Date: ${summary.dateKey}")
                    }
                    Button(onClick = {
                        val rows = DataExporter.buildAbsentRows(filtered, summary.dateKey)
                        val file = DataExporter.writeXlsxFile(
                            context,
                            "absent_${summary.dateKey}.xlsx",
                            "Absent_${summary.dateKey}",
                            rows
                        )
                        DataExporter.shareFile(
                            context,
                            file,
                            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                            "Export Absent Excel"
                        )
                    }) {
                        Text("Export .xlsx")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    label = { Text("Search absent people") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (filtered.isEmpty()) {
                item {
                    Text(
                        "No absent eligible users for ${summary.dateKey}.",
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            } else {
                items(filtered, key = { it.authUid }) { u ->
                    Card(shape = RoundedCornerShape(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                UserIdBadge(u.userId)
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(u.fullName, style = MaterialTheme.typography.titleMedium)
                                Text("S/O ${u.fatherName}", style = MaterialTheme.typography.bodyMedium)
                                Text("Mobile: ${u.mobileNumber}", style = MaterialTheme.typography.bodyMedium)
                            }
                            AccountStatusBadge(u.statusEnum())
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttendanceVerificationQueueScreen(
    records: List<AttendanceRecord>,
    onReview: (AttendanceRecord, VerificationStatus, String) -> Unit,
    onBack: () -> Unit
) {
    val queue = remember(records) {
        records.filter {
            val v = it.verificationEnum()
            v == VerificationStatus.PENDING_VERIFICATION || v == VerificationStatus.FLAGGED
        }
    }
    var activeRecord by remember { mutableStateOf<AttendanceRecord?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Verification Queue (${queue.size})") },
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
            if (queue.isEmpty()) {
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(24.dp).fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("All attendance submissions verified!", style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            } else {
                items(queue, key = { it.id.ifBlank { "${it.userId}_${it.attendanceDate}" } }) { rec ->
                    Card(shape = RoundedCornerShape(18.dp)) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Base64PhotoAvatar(rec.selfiePhotoData, "${rec.fullName} selfie", size = 64.dp)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${rec.userId} • ${rec.fullName}", style = MaterialTheme.typography.titleMedium)
                                    Text("${rec.attendanceDate} at ${rec.attendanceTime} PKT", style = MaterialTheme.typography.labelSmall)
                                    Text("Submitted Offline: ${rec.submittedOffline} | Clock Tamper: ${rec.clockTampered}", style = MaterialTheme.typography.bodyMedium)
                                    Text("GPS: ${rec.locationEnum().label}", style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                            if (!rec.suspiciousReason.isNullOrBlank()) {
                                Surface(color = PendingAmberBg, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                    Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Warning, null, tint = PendingAmber, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(rec.suspiciousReason, style = MaterialTheme.typography.bodyMedium, color = PendingAmber)
                                    }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { onReview(rec, VerificationStatus.VERIFIED, "Verified by Admin") },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = VerifiedGreen)
                                ) {
                                    Icon(Icons.Default.Check, null, Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Approve")
                                }
                                OutlinedButton(
                                    onClick = { activeRecord = rec },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Close, null, Modifier.size(16.dp), tint = AbsentRed)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Reject / Notes", color = AbsentRed)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (activeRecord != null) {
        AttendanceReviewDialog(
            record = activeRecord!!,
            onSubmit = { status, notes ->
                onReview(activeRecord!!, status, notes)
                activeRecord = null
            },
            onDismiss = { activeRecord = null }
        )
    }
}

@Composable
private fun AttendanceReviewDialog(
    record: AttendanceRecord,
    onSubmit: (VerificationStatus, String) -> Unit,
    onDismiss: () -> Unit
) {
    var notes by remember { mutableStateOf(record.adminNotes ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Review ${record.userId} (${record.attendanceDate})") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${record.fullName} • ${record.attendanceTime} PKT")
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Admin Notes") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSubmit(VerificationStatus.VERIFIED, notes.ifBlank { "Approved" }) }) {
                Text("Verify")
            }
        },
        dismissButton = {
            TextButton(onClick = { onSubmit(VerificationStatus.REJECTED, notes.ifBlank { "Rejected by Admin" }) }) {
                Text("Reject", color = AbsentRed)
            }
        }
    )
}

fun showDatePicker(
    context: android.content.Context,
    currentDateKey: String,
    onDateChosen: (String) -> Unit
) {
    val parts = currentDateKey.split("-").mapNotNull { it.toIntOrNull() }
    val cal = Calendar.getInstance(FajrTimeEngine.PKT_ZONE)
    val y = parts.getOrNull(0) ?: cal.get(Calendar.YEAR)
    val m = (parts.getOrNull(1) ?: (cal.get(Calendar.MONTH) + 1)) - 1
    val d = parts.getOrNull(2) ?: cal.get(Calendar.DAY_OF_MONTH)

    DatePickerDialog(context, { _, year, month0, day ->
        onDateChosen(String.format(Locale.US, "%04d-%02d-%02d", year, month0 + 1, day))
    }, y, m, d).show()
}
