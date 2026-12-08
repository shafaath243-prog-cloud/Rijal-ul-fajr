package com.example.domain.export

import com.example.data.model.AccountStatus
import com.example.data.model.AttendanceRecord
import com.example.data.model.UserProfile
import com.example.data.model.VerificationStatus
import com.example.domain.time.FajrTimeEngine
import java.util.Calendar
import java.util.Locale

enum class CalendarDayIndicator {
    GREEN_RECORDED,
    RED_ABSENT,
    YELLOW_PENDING,
    GREY_NO_RECORD
}

data class DailyAttendanceSummary(
    val dateKey: String,
    val totalRegistered: Int,
    val activeEligibleUsers: List<UserProfile>,
    val presentVerifiedRecords: List<AttendanceRecord>,
    val pendingOrFlaggedRecords: List<AttendanceRecord>,
    val rejectedRecords: List<AttendanceRecord>,
    val absentUsers: List<UserProfile>,
    val attendancePercentage: Double
) {
    val activeEligibleCount: Int get() = activeEligibleUsers.size
    val presentCount: Int get() = presentVerifiedRecords.size
    val absentCount: Int get() = absentUsers.size
    val pendingCount: Int get() = pendingOrFlaggedRecords.size
    val formattedPercentage: String get() = String.format(Locale.US, "%.2f%%", attendancePercentage)
}

data class UserPeriodStats(
    val user: UserProfile,
    val attendedDays: Int,
    val eligibleDays: Int,
    val percentage: Double
)

data class PeriodReportSummary(
    val label: String,
    val totalRegistered: Int,
    val activeUsers: Int,
    val totalAttendanceRecords: Int,
    val averageDailyAttendance: Double,
    val highestDay: Pair<String, Int>?,
    val lowestDay: Pair<String, Int>?,
    val dailyTrend: List<Pair<String, Int>>,
    val individualStats: List<UserPeriodStats>
)

object ReportCalculator {

    fun calculatePercentage(presentCount: Int, activeEligibleCount: Int): Double {
        if (activeEligibleCount <= 0) return 0.0
        return (presentCount.toDouble() / activeEligibleCount.toDouble()) * 100.0
    }

    fun formatPercent(value: Double): String = String.format(Locale.US, "%.2f%%", value)

    fun eligibleUsersForDate(users: List<UserProfile>, dateKey: String): List<UserProfile> {
        return users.filter { user ->
            user.statusEnum() == AccountStatus.ACTIVE &&
                user.registrationDate.isNotBlank() &&
                user.registrationDate <= dateKey
        }
    }

    fun buildDailySummary(
        dateKey: String,
        allUsers: List<UserProfile>,
        allAttendance: List<AttendanceRecord>
    ): DailyAttendanceSummary {
        val eligibleUsers = eligibleUsersForDate(allUsers, dateKey)
        val dayRecords = allAttendance
            .filter { it.attendanceDate == dateKey }
            .sortedBy { it.attendanceTime }

        val verified = dayRecords.filter { it.verificationEnum() == VerificationStatus.VERIFIED }
        val pendingOrFlagged = dayRecords.filter {
            val v = it.verificationEnum()
            v == VerificationStatus.PENDING_VERIFICATION || v == VerificationStatus.FLAGGED
        }
        val rejected = dayRecords.filter { it.verificationEnum() == VerificationStatus.REJECTED }

        val submittedUserIds = dayRecords
            .filter { it.verificationEnum() != VerificationStatus.REJECTED }
            .map { it.userId }
            .toSet()

        val absentUsers = eligibleUsers
            .filter { it.userId !in submittedUserIds }
            .sortedBy { it.userId }

        val pct = calculatePercentage(verified.size, eligibleUsers.size)

        return DailyAttendanceSummary(
            dateKey = dateKey,
            totalRegistered = allUsers.size,
            activeEligibleUsers = eligibleUsers.sortedBy { it.userId },
            presentVerifiedRecords = verified,
            pendingOrFlaggedRecords = pendingOrFlagged,
            rejectedRecords = rejected,
            absentUsers = absentUsers,
            attendancePercentage = pct
        )
    }

    fun calendarIndicatorForDate(
        dateKey: String,
        todayDateKey: String,
        allUsers: List<UserProfile>,
        allAttendance: List<AttendanceRecord>
    ): CalendarDayIndicator {
        if (dateKey > todayDateKey) return CalendarDayIndicator.GREY_NO_RECORD
        val eligible = eligibleUsersForDate(allUsers, dateKey)
        if (eligible.isEmpty()) return CalendarDayIndicator.GREY_NO_RECORD

        val dayRecords = allAttendance.filter { it.attendanceDate == dateKey }
        val hasPending = dayRecords.any {
            val v = it.verificationEnum()
            v == VerificationStatus.PENDING_VERIFICATION || v == VerificationStatus.FLAGGED
        }
        val hasVerified = dayRecords.any { it.verificationEnum() == VerificationStatus.VERIFIED }

        return when {
            hasPending -> CalendarDayIndicator.YELLOW_PENDING
            hasVerified -> CalendarDayIndicator.GREEN_RECORDED
            else -> CalendarDayIndicator.RED_ABSENT
        }
    }

    fun buildMonthlyReport(
        year: Int,
        month1Based: Int,
        allUsers: List<UserProfile>,
        allAttendance: List<AttendanceRecord>,
        todayDateKey: String
    ): PeriodReportSummary {
        val monthPrefix = String.format(Locale.US, "%04d-%02d-", year, month1Based)
        val cal = Calendar.getInstance(FajrTimeEngine.PKT_ZONE).apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month1Based - 1)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val monthEndKey = String.format(Locale.US, "%04d-%02d-%02d", year, month1Based, maxDay)
        val effectiveEndKey = if (monthEndKey > todayDateKey) todayDateKey else monthEndKey

        val dateKeys = (1..maxDay)
            .map { d -> String.format(Locale.US, "%04d-%02d-%02d", year, month1Based, d) }
            .filter { it <= effectiveEndKey }

        return buildPeriodReport(
            label = String.format(Locale.US, "%04d-%02d", year, month1Based),
            dateKeys = dateKeys,
            recordsFilterPrefix = monthPrefix,
            allUsers = allUsers,
            allAttendance = allAttendance
        )
    }

    fun buildYearlyReport(
        year: Int,
        allUsers: List<UserProfile>,
        allAttendance: List<AttendanceRecord>,
        todayDateKey: String
    ): PeriodReportSummary {
        val yearPrefix = String.format(Locale.US, "%04d-", year)
        val allDates = mutableListOf<String>()
        for (m in 1..12) {
            val cal = Calendar.getInstance(FajrTimeEngine.PKT_ZONE).apply {
                set(Calendar.YEAR, year)
                set(Calendar.MONTH, m - 1)
                set(Calendar.DAY_OF_MONTH, 1)
            }
            val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
            for (d in 1..maxDay) {
                val key = String.format(Locale.US, "%04d-%02d-%02d", year, m, d)
                if (key <= todayDateKey) allDates.add(key)
            }
        }
        return buildPeriodReport(
            label = year.toString(),
            dateKeys = allDates,
            recordsFilterPrefix = yearPrefix,
            allUsers = allUsers,
            allAttendance = allAttendance
        )
    }

    private fun buildPeriodReport(
        label: String,
        dateKeys: List<String>,
        recordsFilterPrefix: String,
        allUsers: List<UserProfile>,
        allAttendance: List<AttendanceRecord>
    ): PeriodReportSummary {
        val verifiedRecords = allAttendance.filter {
            it.attendanceDate.startsWith(recordsFilterPrefix) &&
                it.verificationEnum() == VerificationStatus.VERIFIED
        }

        val countsByDate = dateKeys.map { d ->
            d to verifiedRecords.count { it.attendanceDate == d }
        }

        val activeDatesWithEligibleUsers = dateKeys.filter { d ->
            eligibleUsersForDate(allUsers, d).isNotEmpty()
        }
        val activeDayCounts = countsByDate.filter { (d, _) -> d in activeDatesWithEligibleUsers }

        val avgDaily = if (activeDayCounts.isEmpty()) 0.0 else {
            activeDayCounts.sumOf { it.second }.toDouble() / activeDayCounts.size.toDouble()
        }
        val highest = activeDayCounts.maxByOrNull { it.second }
        val lowest = activeDayCounts.minByOrNull { it.second }

        val activeUsers = allUsers.filter { it.statusEnum() == AccountStatus.ACTIVE }
        val individualStats = allUsers.map { user ->
            val eligibleDays = dateKeys.count { d ->
                user.statusEnum() == AccountStatus.ACTIVE &&
                    user.registrationDate.isNotBlank() &&
                    user.registrationDate <= d
            }
            val attended = verifiedRecords.count { it.userId == user.userId }
            UserPeriodStats(
                user = user,
                attendedDays = attended,
                eligibleDays = eligibleDays,
                percentage = calculatePercentage(attended, eligibleDays)
            )
        }.sortedByDescending { it.percentage }

        return PeriodReportSummary(
            label = label,
            totalRegistered = allUsers.size,
            activeUsers = activeUsers.size,
            totalAttendanceRecords = verifiedRecords.size,
            averageDailyAttendance = avgDaily,
            highestDay = highest,
            lowestDay = lowest,
            dailyTrend = countsByDate,
            individualStats = individualStats
        )
    }

    fun calculateUserEligibleDaysToDate(user: UserProfile, todayDateKey: String): Int {
        if (user.registrationDate.isBlank() || user.registrationDate > todayDateKey) return 0
        val startParts = user.registrationDate.split("-").mapNotNull { it.toIntOrNull() }
        val endParts = todayDateKey.split("-").mapNotNull { it.toIntOrNull() }
        if (startParts.size != 3 || endParts.size != 3) return 1

        val startCal = Calendar.getInstance(FajrTimeEngine.PKT_ZONE).apply {
            set(startParts[0], startParts[1] - 1, startParts[2], 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val endCal = Calendar.getInstance(FajrTimeEngine.PKT_ZONE).apply {
            set(endParts[0], endParts[1] - 1, endParts[2], 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val diffDays = ((endCal.timeInMillis - startCal.timeInMillis) / 86_400_000L).toInt() + 1
        return diffDays.coerceAtLeast(1)
    }
}
