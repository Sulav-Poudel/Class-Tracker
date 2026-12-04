package com.example.domain.engine

import com.example.domain.model.ClassType
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.UUID

data class RecurringTemplateSpec(
    val templateId: String,
    val subjectId: String,
    val classType: ClassType,
    val dayOfWeek: DayOfWeek,
    val startTime: String,
    val endTime: String,
    val room: String,
    val effectiveStartDate: LocalDate,
    val effectiveEndDate: LocalDate,
    val isActive: Boolean,
    val teacherIds: List<String>,
    val notes: String = ""
)

data class GeneratedOccurrence(
    val id: String,
    val templateId: String,
    val subjectId: String,
    val classType: ClassType,
    val date: LocalDate,
    val startTime: String,
    val endTime: String,
    val room: String,
    val teacherIds: List<String>,
    val notes: String
)

object TimetableGenerator {

    fun generateOccurrences(
        templates: List<RecurringTemplateSpec>,
        rangeStart: LocalDate,
        rangeEnd: LocalDate,
        existingTemplateDateKeys: Set<Pair<String, LocalDate>> = emptySet(),
        deterministicIds: Boolean = true
    ): List<GeneratedOccurrence> {
        if (rangeEnd.isBefore(rangeStart)) return emptyList()
        val results = mutableListOf<GeneratedOccurrence>()

        for (template in templates) {
            if (!template.isActive) continue
            val start = maxOf(rangeStart, template.effectiveStartDate)
            val end = minOf(rangeEnd, template.effectiveEndDate)
            if (end.isBefore(start)) continue

            var cursor = nextOrSameDayOfWeek(start, template.dayOfWeek)
            while (!cursor.isAfter(end)) {
                val key = template.templateId to cursor
                if (key !in existingTemplateDateKeys) {
                    val id = if (deterministicIds) {
                        "occ_${template.templateId}_$cursor"
                    } else {
                        UUID.randomUUID().toString()
                    }
                    results += GeneratedOccurrence(
                        id = id,
                        templateId = template.templateId,
                        subjectId = template.subjectId,
                        classType = template.classType,
                        date = cursor,
                        startTime = template.startTime,
                        endTime = template.endTime,
                        room = template.room,
                        teacherIds = template.teacherIds,
                        notes = template.notes
                    )
                }
                cursor = cursor.plusWeeks(1)
            }
        }

        return results.sortedWith(compareBy({ it.date }, { it.startTime }))
    }

    private fun nextOrSameDayOfWeek(from: LocalDate, target: DayOfWeek): LocalDate {
        val diff = (target.value - from.dayOfWeek.value + 7) % 7
        return from.plusDays(diff.toLong())
    }
}
