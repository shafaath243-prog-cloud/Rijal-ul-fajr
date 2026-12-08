package com.example

import com.example.data.local.SessionPreferences
import com.example.data.local.TimeAnchor
import com.example.data.model.AccountStatus
import com.example.data.model.AttendanceRecord
import com.example.data.model.UserProfile
import com.example.data.model.VerificationStatus
import com.example.domain.export.CalendarDayIndicator
import com.example.domain.export.DataExporter
import com.example.domain.export.ReportCalculator
import com.example.domain.location.LocationVerifier
import com.example.domain.time.FajrTimeEngine
import com.example.domain.time.FajrWindowPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.zip.ZipInputStream
import java.io.ByteArrayInputStream

class RijalCoreTests {

    private fun pktMillis(year: Int, month: Int, day: Int, hour: Int, minute: Int, second: Int): Long {
        val cal = Calendar.getInstance(FajrTimeEngine.PKT_ZONE).apply {
            set(year, month - 1, day, hour, minute, second)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    @Test
    fun `fajr window opens at 6_10 AM PKT and closes at 6_30 AM PKT`() {
        val before = pktMillis(2026, 12, 7, 6, 9, 59)
        val openStart = pktMillis(2026, 12, 7, 6, 10, 0)
        val openMid = pktMillis(2026, 12, 7, 6, 20, 15)
        val closeExact = pktMillis(2026, 12, 7, 6, 30, 0)

        val sBefore = FajrTimeEngine.evaluateWindow(before, 1000L, TimeAnchor(), false)
        assertEquals(FajrWindowPhase.BEFORE_OPEN, sBefore.phase)
        assertEquals("Fajr attendance will open at 6:10 AM.", sBefore.statusMessage)

        val sOpenStart = FajrTimeEngine.evaluateWindow(openStart, 2000L, TimeAnchor(), false)
        assertEquals(FajrWindowPhase.OPEN, sOpenStart.phase)
        assertEquals("Fajr attendance is OPEN. Mark your attendance now!", sOpenStart.statusMessage)

        val sOpenMid = FajrTimeEngine.evaluateWindow(openMid, 3000L, TimeAnchor(), false)
        assertEquals(FajrWindowPhase.OPEN, sOpenMid.phase)

        val sClose = FajrTimeEngine.evaluateWindow(closeExact, 4000L, TimeAnchor(), false)
        assertEquals(FajrWindowPhase.CLOSED, sClose.phase)
        assertEquals("Today's Fajr attendance is CLOSED.", sClose.statusMessage)
    }

    @Test
    fun `clock tamper detection triggers when device clock moves backward or drifts`() {
        val serverNow = pktMillis(2026, 12, 7, 7, 0, 0)
        val anchor = TimeAnchor(
            lastTrustedServerMs = serverNow,
            lastTrustedElapsedMs = 10_000L,
            lastKnownWallMs = serverNow
        )

        // Device clock rolled back to 6:15 AM (45 minutes earlier)
        val rolledBackWall = pktMillis(2026, 12, 7, 6, 15, 0)
        val state = FajrTimeEngine.evaluateWindow(
            deviceWallMs = rolledBackWall,
            deviceElapsedMs = 20_000L,
            anchor = anchor,
            isOnlineWithFreshServerTime = false
        )
        assertTrue(state.clockTampered)
        assertTrue(!state.suspiciousReason.isNullOrBlank())
    }

    @Test
    fun `attendance percentage and absent eligibility exclude inactive and later-registered users`() {
        val users = listOf(
            UserProfile(authUid = "u1", userId = "FA-00001", fullName = "Ali", fatherName = "Ahmed", mobileNumber = "03001111111", registrationDate = "2026-12-01", accountStatus = AccountStatus.ACTIVE.name),
            UserProfile(authUid = "u2", userId = "FA-00002", fullName = "Bilal", fatherName = "Omar", mobileNumber = "03002222222", registrationDate = "2026-12-05", accountStatus = AccountStatus.ACTIVE.name),
            UserProfile(authUid = "u3", userId = "FA-00003", fullName = "Usman", fatherName = "Zaid", mobileNumber = "03003333333", registrationDate = "2026-12-01", accountStatus = AccountStatus.INACTIVE.name),
            UserProfile(authUid = "u4", userId = "FA-00004", fullName = "Hamza", fatherName = "Tariq", mobileNumber = "03004444444", registrationDate = "2026-12-10", accountStatus = AccountStatus.ACTIVE.name)
        )
        val attendance = listOf(
            AttendanceRecord(
                id = "FA-00001_2026-12-07",
                authUid = "u1",
                userId = "FA-00001",
                fullName = "Ali",
                fatherName = "Ahmed",
                mobileNumber = "03001111111",
                attendanceDate = "2026-12-07",
                attendanceTime = "06:14:00",
                selfiePhotoData = "SAMPLE_B64",
                verificationStatus = VerificationStatus.VERIFIED.name
            )
        )

        val summary = ReportCalculator.buildDailySummary("2026-12-07", users, attendance)
        assertEquals(4, summary.totalRegistered)
        assertEquals(2, summary.activeEligibleCount) // u1 and u2 only; u3 is INACTIVE, u4 registered 12-10
        assertEquals(1, summary.presentCount)
        assertEquals(1, summary.absentCount)
        assertEquals("FA-00002", summary.absentUsers.first().userId)
        assertEquals("50.00%", summary.formattedPercentage)

        // Example check: 112 / 145 = 77.24%
        val pctExample = ReportCalculator.calculatePercentage(112, 145)
        assertEquals("77.24%", ReportCalculator.formatPercent(pctExample))

        val calIndicator = ReportCalculator.calendarIndicatorForDate("2026-12-07", "2026-12-07", users, attendance)
        assertEquals(CalendarDayIndicator.GREEN_RECORDED, calIndicator)
    }

    @Test
    fun `haversine distance calculation is accurate`() {
        val dSame = LocationVerifier.haversineMeters(33.7294, 73.0931, 33.7294, 73.0931)
        assertEquals(0.0, dSame, 0.1)
        val dNearby = LocationVerifier.haversineMeters(33.7294, 73.0931, 33.7303, 73.0931)
        assertTrue(dNearby in 90.0..115.0)
    }

    @Test
    fun `csv and xlsx exports produce valid output with required columns`() {
        val users = mapOf(
            "FA-00001" to UserProfile(
                authUid = "u1", userId = "FA-00001", fullName = "Ali", fatherName = "Ahmed",
                mobileNumber = "03001111111", registrationDate = "2026-12-01"
            )
        )
        val records = listOf(
            AttendanceRecord(
                id = "FA-00001_2026-12-07", authUid = "u1", userId = "FA-00001", fullName = "Ali",
                fatherName = "Ahmed", mobileNumber = "03001111111", attendanceDate = "2026-12-07",
                attendanceTime = "06:15:10", verificationStatus = VerificationStatus.VERIFIED.name
            )
        )
        val rows = DataExporter.buildAttendanceRows(records, users)
        val csv = DataExporter.generateCsvString(rows)
        assertTrue(csv.contains("Serial Number,User ID,Full Name,Father's Name,Mobile Number,Registration Date,Attendance Date,Attendance Time,Verification Status"))
        assertTrue(csv.contains("1,FA-00001,Ali,Ahmed,03001111111,2026-12-01,2026-12-07,06:15:10,VERIFIED"))

        val xlsxBytes = DataExporter.generateXlsxBytes("Daily", rows)
        val zipEntries = mutableListOf<String>()
        ZipInputStream(ByteArrayInputStream(xlsxBytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                zipEntries.add(entry.name)
                entry = zis.nextEntry
            }
        }
        assertTrue(zipEntries.contains("xl/worksheets/sheet1.xml"))
        assertTrue(zipEntries.contains("xl/workbook.xml"))
    }

    @Test
    fun `salted passcode hashing matches deterministically`() {
        val h1 = SessionPreferences.hashPasscode("0300-1234567", "7860")
        val h2 = SessionPreferences.hashPasscode("03001234567", "7860")
        val hWrong = SessionPreferences.hashPasscode("03001234567", "1234")
        assertEquals(h1, h2)
        assertFalse(h1 == hWrong)
    }
}
