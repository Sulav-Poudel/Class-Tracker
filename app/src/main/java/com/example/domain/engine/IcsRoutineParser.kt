package com.example.domain.engine

import com.example.domain.model.ClassType
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

data class ParsedIcsEvent(
    val uid: String,
    val summary: String,
    val dayOfWeek: DayOfWeek,
    val startTime: String,
    val endTime: String,
    val room: String,
    val teacherNames: List<String>,
    val description: String,
    val classType: ClassType,
    val startDate: LocalDate,
    val endDate: LocalDate,
    val isRecurringWeekly: Boolean
)

data class IcsImportMatch(
    val event: ParsedIcsEvent,
    val matchedTemplateId: String?,
    val discrepancyNote: String?
)

object IcsRoutineParser {

    private val nepalZone: ZoneId = ZoneId.of("Asia/Kathmandu")
    private val basicDateTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")
    private val basicDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd")
    private val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    fun parse(icsContent: String, defaultEndDate: LocalDate = LocalDate.of(2027, 3, 21)): List<ParsedIcsEvent> {
        val unfolded = unfoldLines(icsContent)
        val events = mutableListOf<ParsedIcsEvent>()

        var inEvent = false
        val props = mutableMapOf<String, MutableList<Pair<String, String>>>()

        for (line in unfolded) {
            when (line.trim()) {
                "BEGIN:VEVENT" -> {
                    inEvent = true
                    props.clear()
                }
                "END:VEVENT" -> {
                    if (inEvent) {
                        buildEvent(props, defaultEndDate)?.let { events += it }
                    }
                    inEvent = false
                    props.clear()
                }
                else -> if (inEvent) {
                    val colonIdx = line.indexOf(':')
                    if (colonIdx > 0) {
                        val keyPart = line.substring(0, colonIdx)
                        val valuePart = unescapeIcsText(line.substring(colonIdx + 1))
                        val semiIdx = keyPart.indexOf(';')
                        val name = (if (semiIdx >= 0) keyPart.substring(0, semiIdx) else keyPart).uppercase()
                        val params = if (semiIdx >= 0) keyPart.substring(semiIdx + 1) else ""
                        props.getOrPut(name) { mutableListOf() }.add(params to valuePart)
                    }
                }
            }
        }
        return events
    }

    fun matchAgainstExistingTemplates(
        events: List<ParsedIcsEvent>,
        existingTemplates: List<ExistingSlotSnapshot>
    ): List<IcsImportMatch> {
        return events.map { event ->
            val match = existingTemplates.firstOrNull { slot ->
                slot.dayOfWeek == event.dayOfWeek &&
                    slot.startTime == event.startTime &&
                    slot.endTime == event.endTime &&
                    subjectMatches(slot.subjectName, event.summary)
            }
            val discrepancy = if (match != null) {
                val diffs = mutableListOf<String>()
                if (!match.room.equals(event.room, ignoreCase = true) && event.room.isNotBlank()) {
                    diffs += "Room: existing '${match.room}' vs ICS '${event.room}'"
                }
                if (event.teacherNames.isNotEmpty() &&
                    match.teacherDisplay.isNotBlank() &&
                    !match.teacherDisplay.equals(event.teacherNames.joinToString(", "), ignoreCase = true)
                ) {
                    diffs += "Teachers: existing '${match.teacherDisplay}' vs ICS '${event.teacherNames.joinToString(", ")}'"
                }
                diffs.takeIf { it.isNotEmpty() }?.joinToString("; ")
            } else {
                null
            }
            IcsImportMatch(
                event = event,
                matchedTemplateId = match?.templateId,
                discrepancyNote = discrepancy
            )
        }
    }

    private fun subjectMatches(existingSubject: String, icsSummary: String): Boolean {
        val normExisting = existingSubject.lowercase().replace("lecture", "").replace("lab", "").replace("practical", "").trim()
        val normIcs = icsSummary.lowercase().replace("lecture", "").replace("lab", "").replace("practical", "").trim()
        return normIcs.contains(normExisting) || normExisting.contains(normIcs) ||
            (normExisting.contains("drawing") && normIcs.contains("drawing")) ||
            (normExisting.contains("workshop") && normIcs.contains("workshop"))
    }

    private fun buildEvent(
        props: Map<String, List<Pair<String, String>>>,
        defaultEndDate: LocalDate
    ): ParsedIcsEvent? {
        val summary = props["SUMMARY"]?.firstOrNull()?.second?.trim() ?: return null
        val dtStartPair = props["DTSTART"]?.firstOrNull() ?: return null
        val dtEndPair = props["DTEND"]?.firstOrNull()
        val startZoned = parseDateTime(dtStartPair.first, dtStartPair.second) ?: return null
        val endZoned = dtEndPair?.let { parseDateTime(it.first, it.second) } ?: startZoned.plusMinutes(45)

        val uid = props["UID"]?.firstOrNull()?.second ?: "${summary}_${startZoned.toLocalDate()}_${startZoned.toLocalTime()}"
        val location = props["LOCATION"]?.firstOrNull()?.second?.trim().orEmpty()
        val description = props["DESCRIPTION"]?.firstOrNull()?.second?.trim().orEmpty()
        val rrule = props["RRULE"]?.firstOrNull()?.second.orEmpty()

        val isWeekly = rrule.contains("FREQ=WEEKLY", ignoreCase = true)
        val dayOfWeek = parseByDay(rrule) ?: startZoned.dayOfWeek
        val endDate = parseUntil(rrule)
            ?: parseCountEnd(startZoned.toLocalDate(), rrule)
            ?: if (isWeekly) defaultEndDate else startZoned.toLocalDate()

        val teachers = extractTeachers(description)
        val inferredType = inferClassType(summary, description)

        return ParsedIcsEvent(
            uid = uid,
            summary = summary,
            dayOfWeek = dayOfWeek,
            startTime = startZoned.toLocalTime().format(timeFormatter),
            endTime = endZoned.toLocalTime().format(timeFormatter),
            room = location,
            teacherNames = teachers,
            description = description,
            classType = inferredType,
            startDate = startZoned.toLocalDate(),
            endDate = endDate,
            isRecurringWeekly = isWeekly
        )
    }

    private fun parseDateTime(params: String, raw: String): ZonedDateTime? {
        val value = raw.trim()
        return runCatching {
            when {
                value.endsWith("Z") -> {
                    val clean = value.removeSuffix("Z")
                    LocalDateTime.parse(clean, basicDateTimeFormatter)
                        .atZone(ZoneId.of("UTC"))
                        .withZoneSameInstant(nepalZone)
                }
                value.length == 8 -> {
                    LocalDate.parse(value, basicDateFormatter).atTime(LocalTime.of(9, 15)).atZone(nepalZone)
                }
                else -> {
                    val zone = extractTzId(params)?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: nepalZone
                    LocalDateTime.parse(value, basicDateTimeFormatter)
                        .atZone(zone)
                        .withZoneSameInstant(nepalZone)
                }
            }
        }.getOrNull()
    }

    private fun extractTzId(params: String): String? {
        val part = params.split(';').firstOrNull { it.startsWith("TZID=", ignoreCase = true) } ?: return null
        return part.substringAfter('=').trim()
    }

    private fun parseByDay(rrule: String): DayOfWeek? {
        val token = rrule.split(';').firstOrNull { it.startsWith("BYDAY=", ignoreCase = true) }
            ?.substringAfter('=')?.trim()?.uppercase() ?: return null
        return when (token.take(2)) {
            "MO" -> DayOfWeek.MONDAY
            "TU" -> DayOfWeek.TUESDAY
            "WE" -> DayOfWeek.WEDNESDAY
            "TH" -> DayOfWeek.THURSDAY
            "FR" -> DayOfWeek.FRIDAY
            "SA" -> DayOfWeek.SATURDAY
            "SU" -> DayOfWeek.SUNDAY
            else -> null
        }
    }

    private fun parseUntil(rrule: String): LocalDate? {
        val token = rrule.split(';').firstOrNull { it.startsWith("UNTIL=", ignoreCase = true) }
            ?.substringAfter('=')?.trim() ?: return null
        return parseDateTime("", token)?.toLocalDate()
    }

    private fun parseCountEnd(startDate: LocalDate, rrule: String): LocalDate? {
        val count = rrule.split(';').firstOrNull { it.startsWith("COUNT=", ignoreCase = true) }
            ?.substringAfter('=')?.trim()?.toLongOrNull() ?: return null
        return startDate.plusWeeks((count - 1).coerceAtLeast(0))
    }

    private fun extractTeachers(description: String): List<String> {
        if (description.isBlank()) return emptyList()
        val line = description.lines().firstOrNull {
            it.contains("teacher", ignoreCase = true) || it.contains("instructor", ignoreCase = true)
        } ?: description
        val cleaned = line.substringAfter(':', line).trim()
        return cleaned.split(',', '&', '/')
            .map { it.trim() }
            .filter { it.isNotBlank() && !it.startsWith("room", ignoreCase = true) }
    }

    private fun inferClassType(summary: String, description: String): ClassType {
        val text = "$summary $description".lowercase()
        return when {
            "practical" in text -> ClassType.PRACTICAL
            "lab" in text -> ClassType.LAB
            "tutorial" in text -> ClassType.TUTORIAL
            else -> ClassType.LECTURE
        }
    }

    private fun unfoldLines(content: String): List<String> {
        val rawLines = content.replace("\r\n", "\n").split('\n')
        val out = mutableListOf<String>()
        for (line in rawLines) {
            if ((line.startsWith(" ") || line.startsWith("\t")) && out.isNotEmpty()) {
                out[out.lastIndex] = out.last() + line.drop(1)
            } else if (line.isNotBlank()) {
                out += line
            }
        }
        return out
    }

    private fun unescapeIcsText(text: String): String =
        text.replace("\\n", "\n")
            .replace("\\,", ",")
            .replace("\\;", ";")
            .replace("\\\\", "\\")
}

data class ExistingSlotSnapshot(
    val templateId: String,
    val dayOfWeek: DayOfWeek,
    val startTime: String,
    val endTime: String,
    val subjectName: String,
    val room: String,
    val teacherDisplay: String
)
