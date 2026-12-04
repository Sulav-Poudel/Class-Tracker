package com.example.domain.engine

import com.example.domain.model.AttendanceStatus
import kotlin.math.ceil
import kotlin.math.floor

data class AttendanceRecordInput(
    val status: AttendanceStatus,
    val isCancelled: Boolean,
    val isNoClassDay: Boolean
)

data class AttendanceSummary(
    val present: Int = 0,
    val absent: Int = 0,
    val noClass: Int = 0,
    val unmarked: Int = 0,
    val cancelled: Int = 0
) {
    val held: Int get() = present + absent

    val percentage: Double?
        get() = if (held == 0) null else (present.toDouble() / held.toDouble()) * 100.0

    fun isMeetingTarget(targetPercent: Double): Boolean {
        val pct = percentage ?: return true
        return pct + EPSILON >= targetPercent
    }

    /**
     * Number of consecutive attended classes needed to reach or exceed [targetPercent].
     * Returns 0 if already meeting target or if held == 0.
     * Returns null if target is >= 100% and at least one absence already exists.
     */
    fun consecutiveClassesNeeded(targetPercent: Double): Int? {
        if (held == 0) return 0
        val clampedTarget = targetPercent.coerceIn(0.0, 100.0)
        if (100.0 * present + EPSILON >= clampedTarget * held) return 0
        if (clampedTarget >= 100.0 - EPSILON) {
            return if (absent > 0) null else 0
        }
        val numerator = clampedTarget * held - 100.0 * present
        val denominator = 100.0 - clampedTarget
        val exact = numerator / denominator
        return ceil(exact - EPSILON).toInt().coerceAtLeast(0)
    }

    /**
     * Maximum number of upcoming classes that can be missed without dropping below [targetPercent].
     * Returns 0 if held == 0 or already below target.
     */
    fun maxAdditionalMisses(targetPercent: Double): Int {
        if (held == 0) return 0
        val clampedTarget = targetPercent.coerceIn(0.0, 100.0)
        if (clampedTarget <= EPSILON) return Int.MAX_VALUE
        if (100.0 * present + EPSILON < clampedTarget * held) return 0
        val numerator = 100.0 * present - clampedTarget * held
        val exact = numerator / clampedTarget
        return floor(exact + EPSILON).toInt().coerceAtLeast(0)
    }

    operator fun plus(other: AttendanceSummary): AttendanceSummary = AttendanceSummary(
        present = present + other.present,
        absent = absent + other.absent,
        noClass = noClass + other.noClass,
        unmarked = unmarked + other.unmarked,
        cancelled = cancelled + other.cancelled
    )

    companion object {
        private const val EPSILON = 1e-9
    }
}

object AttendanceMathEngine {

    fun summarize(records: Iterable<AttendanceRecordInput>): AttendanceSummary {
        var present = 0
        var absent = 0
        var noClass = 0
        var unmarked = 0
        var cancelled = 0

        for (record in records) {
            if (record.isCancelled || record.isNoClassDay) {
                cancelled++
                continue
            }
            when (record.status) {
                AttendanceStatus.PRESENT -> present++
                AttendanceStatus.ABSENT -> absent++
                AttendanceStatus.NO_CLASS -> noClass++
                AttendanceStatus.UNMARKED -> unmarked++
            }
        }

        return AttendanceSummary(
            present = present,
            absent = absent,
            noClass = noClass,
            unmarked = unmarked,
            cancelled = cancelled
        )
    }

    /**
     * Aggregates raw counts across multiple groups (e.g. multiple teachers of the same subject)
     * before dividing, never averaging individual percentages.
     */
    fun aggregateSummaries(summaries: Iterable<AttendanceSummary>): AttendanceSummary {
        var acc = AttendanceSummary()
        for (summary in summaries) {
            acc += summary
        }
        return acc
    }
}
