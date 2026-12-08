package com.example.domain.time

import com.example.data.local.TimeAnchor
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

enum class FajrWindowPhase {
    BEFORE_OPEN,
    OPEN,
    CLOSED
}

data class FajrWindowState(
    val phase: FajrWindowPhase,
    val statusMessage: String,
    val countdownLabel: String,
    val countdownFormatted: String,
    val pktDateKey: String,
    val pktDisplayDate: String,
    val pktTime24: String,
    val pktTime12: String,
    val evaluatedEpochMs: Long,
    val usingServerAnchor: Boolean,
    val clockTampered: Boolean,
    val suspiciousReason: String?
)

object FajrTimeEngine {
    val PKT_ZONE: TimeZone = TimeZone.getTimeZone("Asia/Karachi")
    const val OPEN_HOUR = 6
    const val OPEN_MINUTE = 10
    const val CLOSE_HOUR = 6
    const val CLOSE_MINUTE = 30
    private const val MAX_ALLOWED_DRIFT_MS = 120_000L // 2 minutes

    fun formatPktDateKey(epochMs: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        sdf.timeZone = PKT_ZONE
        return sdf.format(Date(epochMs))
    }

    fun formatPktDisplayDate(epochMs: Long): String {
        val sdf = SimpleDateFormat("dd MMMM yyyy", Locale.US)
        sdf.timeZone = PKT_ZONE
        return sdf.format(Date(epochMs))
    }

    fun formatPktTime24(epochMs: Long): String {
        val sdf = SimpleDateFormat("HH:mm:ss", Locale.US)
        sdf.timeZone = PKT_ZONE
        return sdf.format(Date(epochMs))
    }

    fun formatPktTime12(epochMs: Long): String {
        val sdf = SimpleDateFormat("hh:mm:ss a", Locale.US)
        sdf.timeZone = PKT_ZONE
        return sdf.format(Date(epochMs))
    }

    fun evaluateWindow(
        deviceWallMs: Long,
        deviceElapsedMs: Long,
        anchor: TimeAnchor,
        isOnlineWithFreshServerTime: Boolean
    ): FajrWindowState {
        var clockTampered = false
        var suspiciousReason: String? = null

        val hasValidAnchor = anchor.lastTrustedServerMs > 0L && anchor.lastTrustedElapsedMs > 0L
        val elapsedDelta = deviceElapsedMs - anchor.lastTrustedElapsedMs
        val monotonicEstimateMs = if (hasValidAnchor && elapsedDelta >= 0L) {
            anchor.lastTrustedServerMs + elapsedDelta
        } else {
            deviceWallMs
        }

        // Clock-change and rollback detection
        if (anchor.lastKnownWallMs > 0L && deviceWallMs < anchor.lastKnownWallMs - 30_000L) {
            clockTampered = true
            suspiciousReason = "Device clock moved backwards relative to previous watermark."
        } else if (hasValidAnchor && elapsedDelta >= 0L && abs(deviceWallMs - monotonicEstimateMs) > MAX_ALLOWED_DRIFT_MS) {
            clockTampered = true
            val driftMin = abs(deviceWallMs - monotonicEstimateMs) / 60_000L
            suspiciousReason = "Device clock differs from trusted server reference by ${driftMin}m."
        }

        val effectiveMs = if (isOnlineWithFreshServerTime && hasValidAnchor) {
            monotonicEstimateMs
        } else if (hasValidAnchor && elapsedDelta >= 0L && !clockTampered) {
            monotonicEstimateMs
        } else {
            deviceWallMs
        }

        val cal = Calendar.getInstance(PKT_ZONE).apply {
            timeInMillis = effectiveMs
        }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        val second = cal.get(Calendar.SECOND)
        val secondsOfDay = hour * 3600 + minute * 60 + second

        val openSeconds = OPEN_HOUR * 3600 + OPEN_MINUTE * 60 // 06:10:00
        val closeSeconds = CLOSE_HOUR * 3600 + CLOSE_MINUTE * 60 // 06:30:00

        val phase: FajrWindowPhase
        val statusMessage: String
        val countdownLabel: String
        val remainingSeconds: Long

        when {
            secondsOfDay < openSeconds -> {
                phase = FajrWindowPhase.BEFORE_OPEN
                statusMessage = "Fajr attendance will open at 6:10 AM."
                countdownLabel = "Opens in"
                remainingSeconds = (openSeconds - secondsOfDay).toLong()
            }
            secondsOfDay < closeSeconds -> {
                phase = FajrWindowPhase.OPEN
                statusMessage = "Fajr attendance is OPEN. Mark your attendance now!"
                countdownLabel = "Closes in"
                remainingSeconds = (closeSeconds - secondsOfDay).toLong()
            }
            else -> {
                phase = FajrWindowPhase.CLOSED
                statusMessage = "Today's Fajr attendance is CLOSED."
                countdownLabel = "Next Fajr opens in"
                remainingSeconds = ((24 * 3600) - secondsOfDay + openSeconds).toLong()
            }
        }

        return FajrWindowState(
            phase = phase,
            statusMessage = statusMessage,
            countdownLabel = countdownLabel,
            countdownFormatted = formatDuration(remainingSeconds),
            pktDateKey = formatPktDateKey(effectiveMs),
            pktDisplayDate = formatPktDisplayDate(effectiveMs),
            pktTime24 = formatPktTime24(effectiveMs),
            pktTime12 = formatPktTime12(effectiveMs),
            evaluatedEpochMs = effectiveMs,
            usingServerAnchor = isOnlineWithFreshServerTime || (hasValidAnchor && elapsedDelta >= 0L),
            clockTampered = clockTampered,
            suspiciousReason = suspiciousReason
        )
    }

    fun formatDuration(totalSeconds: Long): String {
        val clamped = totalSeconds.coerceAtLeast(0L)
        val h = clamped / 3600
        val m = (clamped % 3600) / 60
        val s = clamped % 60
        return String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
    }
}
