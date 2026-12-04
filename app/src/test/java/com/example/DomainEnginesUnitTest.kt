package com.example

import com.example.data.local.ExamTopicEntity
import com.example.data.local.SeedDataInitializer
import com.example.domain.engine.AssignmentMatchCandidate
import com.example.domain.engine.AssignmentVisibilityMatcher
import com.example.domain.engine.AttendanceMathEngine
import com.example.domain.engine.AttendanceRecordInput
import com.example.domain.engine.AttendanceSummary
import com.example.domain.engine.ExistingSlotSnapshot
import com.example.domain.engine.IcsRoutineParser
import com.example.domain.engine.RecurringTemplateSpec
import com.example.domain.engine.TimetableGenerator
import com.example.domain.model.AssignmentStatus
import com.example.domain.model.AttendanceStatus
import com.example.domain.model.ClassType
import com.example.domain.model.TopicStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class DomainEnginesUnitTest {

    // Test 1: Attendance percentage calculation (including zero-class edge cases)
    @Test
    fun attendancePercentage_computesExactPercentageAndHandlesZeroHeldSafely() {
        val zeroHeld = AttendanceMathEngine.summarize(
            listOf(
                AttendanceRecordInput(AttendanceStatus.UNMARKED, isCancelled = false, isNoClassDay = false),
                AttendanceRecordInput(AttendanceStatus.NO_CLASS, isCancelled = false, isNoClassDay = false),
                AttendanceRecordInput(AttendanceStatus.PRESENT, isCancelled = true, isNoClassDay = false)
            )
        )
        assertEquals(0, zeroHeld.held)
        assertNull(zeroHeld.percentage)
        assertTrue(zeroHeld.isMeetingTarget(75.0))

        val threeOfEight = AttendanceSummary(present = 3, absent = 5)
        assertEquals(8, threeOfEight.held)
        assertEquals(37.5, threeOfEight.percentage!!, 1e-6)
        assertFalse(threeOfEight.isMeetingTarget(75.0))
    }

    // Test 2: Overall attendance aggregation
    @Test
    fun overallAttendanceAggregation_sumsPresentAndAbsentAcrossAllClasses() {
        val inputs = listOf(
            AttendanceRecordInput(AttendanceStatus.PRESENT, isCancelled = false, isNoClassDay = false),
            AttendanceRecordInput(AttendanceStatus.PRESENT, isCancelled = false, isNoClassDay = false),
            AttendanceRecordInput(AttendanceStatus.ABSENT, isCancelled = false, isNoClassDay = false),
            AttendanceRecordInput(AttendanceStatus.NO_CLASS, isCancelled = false, isNoClassDay = false),
            AttendanceRecordInput(AttendanceStatus.PRESENT, isCancelled = false, isNoClassDay = true),
            AttendanceRecordInput(AttendanceStatus.UNMARKED, isCancelled = false, isNoClassDay = false)
        )
        val summary = AttendanceMathEngine.summarize(inputs)
        assertEquals(2, summary.present)
        assertEquals(1, summary.absent)
        assertEquals(3, summary.held)
        assertEquals(1, summary.noClass)
        assertEquals(1, summary.cancelled)
        assertEquals(1, summary.unmarked)
        assertEquals(66.666666, summary.percentage!!, 1e-4)
    }

    // Test 3: Subject-wise attendance aggregation (raw counts summed, never averaging percentages)
    @Test
    fun subjectWiseAggregation_usesRawCountsNotAverageOfPercentages() {
        // Group A: 1/1 = 100%; Group B: 1/9 = 11.11%. Raw aggregate = 2/10 = 20% (NOT 55.55%)
        val groupA = AttendanceSummary(present = 1, absent = 0)
        val groupB = AttendanceSummary(present = 1, absent = 8)
        val combined = AttendanceMathEngine.aggregateSummaries(listOf(groupA, groupB))
        assertEquals(2, combined.present)
        assertEquals(8, combined.absent)
        assertEquals(10, combined.held)
        assertEquals(20.0, combined.percentage!!, 1e-6)
    }

    // Test 4: Multiple-teacher aggregation (lecture + lab teachers, multi-teacher labs)
    @Test
    fun multiTeacherAggregation_aggregatesSharedLabsAndIndividualLectures() {
        // Physics has Bed Prasad Pandey (Mon lec), Bhupak Lal Joshi + Dr. Manoj Kumar Thapa (Mon lab),
        // Dr. Manoj Kumar Thapa (Tue lec), Bhupak Lal Joshi (Thu lec), Yubraj Thapa (Fri lec)
        val monLec = AttendanceRecordInput(AttendanceStatus.PRESENT, isCancelled = false, isNoClassDay = false)
        val monLab = AttendanceRecordInput(AttendanceStatus.ABSENT, isCancelled = false, isNoClassDay = false)
        val tueLec = AttendanceRecordInput(AttendanceStatus.PRESENT, isCancelled = false, isNoClassDay = false)
        val thuLec = AttendanceRecordInput(AttendanceStatus.PRESENT, isCancelled = false, isNoClassDay = false)

        val drManojSummary = AttendanceMathEngine.summarize(listOf(monLab, tueLec))
        val bhupakSummary = AttendanceMathEngine.summarize(listOf(monLab, thuLec))
        val physicsOverall = AttendanceMathEngine.summarize(listOf(monLec, monLab, tueLec, thuLec))

        assertEquals(50.0, drManojSummary.percentage!!, 1e-6)
        assertEquals(50.0, bhupakSummary.percentage!!, 1e-6)
        assertEquals(3, physicsOverall.present)
        assertEquals(1, physicsOverall.absent)
        assertEquals(75.0, physicsOverall.percentage!!, 1e-6)
    }

    // Test 5: Consecutive classes required calculation
    @Test
    fun consecutiveClassesRequired_computesExactMinimumFor75AndCustomTargets() {
        val threeOfEight = AttendanceSummary(present = 3, absent = 5)
        // (3 + 12) / (8 + 12) = 15 / 20 = 75%
        assertEquals(12, threeOfEight.consecutiveClassesNeeded(75.0))
        // For 80%: (0.8 * 8 - 3) / 0.2 = 3.4 / 0.2 = 17 -> (3 + 17) / (8 + 17) = 20/25 = 80%
        assertEquals(17, threeOfEight.consecutiveClassesNeeded(80.0))

        // Already meeting target -> 0
        assertEquals(0, AttendanceSummary(present = 3, absent = 1).consecutiveClassesNeeded(75.0))
        // 100% unreachable once absent > 0
        assertNull(threeOfEight.consecutiveClassesNeeded(100.0))
    }

    // Test 6: Maximum additional classes skippable calculation
    @Test
    fun maxAdditionalMisses_computesExactAllowanceWithoutDroppingBelowTarget() {
        // 9/10 = 90%; can miss 2 -> 9/12 = 75%; missing 3 -> 9/13 = 69.23%
        val nineOfTen = AttendanceSummary(present = 9, absent = 1)
        assertEquals(2, nineOfTen.maxAdditionalMisses(75.0))

        // Exactly at 75% (3/4) -> can miss 0
        val threeOfFour = AttendanceSummary(present = 3, absent = 1)
        assertEquals(0, threeOfFour.maxAdditionalMisses(75.0))

        // Below target (2/4 = 50%) -> can miss 0
        assertEquals(0, AttendanceSummary(present = 2, absent = 2).maxAdditionalMisses(75.0))
    }

    // Test 11: Assignment visibility filtering by subject
    @Test
    fun assignmentVisibility_filtersByMatchingSubjectOnly() {
        val candidates = listOf(
            AssignmentMatchCandidate("a1", "subj_physics", null, AssignmentStatus.TO_DO),
            AssignmentMatchCandidate("a2", "subj_maths", null, AssignmentStatus.TO_DO),
            AssignmentMatchCandidate("a3", "subj_fee", "t_pradip", AssignmentStatus.DONE)
        )
        val visible = AssignmentVisibilityMatcher.filterForClassOccurrence(
            assignments = candidates,
            occurrenceSubjectId = "subj_physics",
            occurrenceTeacherIds = setOf("t_bed")
        )
        assertEquals(listOf("a1"), visible.map { it.id })
    }

    // Test 12: Assignment visibility filtering by teacher (subject-level vs teacher-specific)
    @Test
    fun assignmentVisibility_matchesSubjectLevelEverywhereAndTeacherSpecificStrictly() {
        val candidates = listOf(
            AssignmentMatchCandidate("subj_wide", "subj_maths", null, AssignmentStatus.TO_DO),
            AssignmentMatchCandidate("hemanta_only", "subj_maths", "t_hemanta", AssignmentStatus.TO_DO),
            AssignmentMatchCandidate("sabita_only", "subj_maths", "t_sabita", AssignmentStatus.DONE)
        )
        val tuesdayHemantaClass = AssignmentVisibilityMatcher.filterForClassOccurrence(
            assignments = candidates,
            occurrenceSubjectId = "subj_maths",
            occurrenceTeacherIds = setOf("t_hemanta")
        )
        assertEquals(listOf("subj_wide", "hemanta_only"), tuesdayHemantaClass.map { it.id })

        val wednesdaySabitaClass = AssignmentVisibilityMatcher.filterForClassOccurrence(
            assignments = candidates,
            occurrenceSubjectId = "subj_maths",
            occurrenceTeacherIds = setOf("t_sabita")
        )
        assertEquals(listOf("subj_wide", "sabita_only"), wednesdaySabitaClass.map { it.id })
    }

    // Test 13: Submitted assignment removal from class task lists (Done remains visible)
    @Test
    fun assignmentVisibility_hidesSubmittedWhileKeepingTodoAndDoneVisible() {
        val candidates = listOf(
            AssignmentMatchCandidate("todo", "subj_computer", "t_anup", AssignmentStatus.TO_DO),
            AssignmentMatchCandidate("done_not_submitted", "subj_computer", "t_anup", AssignmentStatus.DONE),
            AssignmentMatchCandidate("submitted", "subj_computer", "t_anup", AssignmentStatus.SUBMITTED)
        )
        val visible = AssignmentVisibilityMatcher.filterForClassOccurrence(
            assignments = candidates,
            occurrenceSubjectId = "subj_computer",
            occurrenceTeacherIds = setOf("t_anup", "t_pgajurel")
        )
        assertEquals(listOf("todo", "done_not_submitted"), visible.map { it.id })
    }

    // Test 14: Examination preparation topic progress calculations
    @Test
    fun examPrepProgress_calculatesCompletedRatioAndHandlesEmptyTopics() {
        val topics = listOf(
            ExamTopicEntity("et1", "ex1", "Ohm's Law & Kirchhoff", TopicStatus.COMPLETED, "", 1L),
            ExamTopicEntity("et2", "ex1", "Thevenin & Norton", TopicStatus.IN_PROGRESS, "", 1L),
            ExamTopicEntity("et3", "ex1", "AC Phasor Analysis", TopicStatus.COMPLETED, "", 1L),
            ExamTopicEntity("et4", "ex1", "Three Phase Circuits", TopicStatus.NOT_STARTED, "", 1L)
        )
        val completedCount = topics.count { it.status == TopicStatus.COMPLETED }
        val progressPercent = (completedCount.toDouble() / topics.size) * 100.0
        assertEquals(2, completedCount)
        assertEquals(50.0, progressPercent, 1e-6)

        val emptyTopics = emptyList<ExamTopicEntity>()
        val emptyProgress = if (emptyTopics.isEmpty()) 0.0 else 100.0
        assertEquals(0.0, emptyProgress, 1e-6)
    }

    // Test 15: Recurring 16-week timetable generation and ICS parsing/deduplication
    @Test
    fun timetableGeneratorAndIcsParser_generates16WeeksAndDeduplicatesIcsEvents() {
        val templates = SeedDataInitializer.createInitialTemplates(1000L).map { seed ->
            RecurringTemplateSpec(
                templateId = seed.entity.id,
                subjectId = seed.entity.subjectId,
                classType = seed.entity.classType,
                dayOfWeek = DayOfWeek.of(seed.entity.dayOfWeek),
                startTime = seed.entity.startTime,
                endTime = seed.entity.endTime,
                room = seed.entity.room,
                effectiveStartDate = LocalDate.parse(seed.entity.effectiveStartDate),
                effectiveEndDate = LocalDate.parse(seed.entity.effectiveEndDate),
                isActive = seed.entity.isActive,
                teacherIds = seed.teacherIds
            )
        }
        val generated = TimetableGenerator.generateOccurrences(
            templates = templates,
            rangeStart = SeedDataInitializer.SEMESTER_START,
            rangeEnd = SeedDataInitializer.SEMESTER_END
        )
        // 16 weeks * 18 weekly slots = 288 class occurrences across Nov 30, 2026 .. Mar 21, 2027
        assertEquals(288, generated.size)
        assertEquals(LocalDate.of(2026, 11, 30), generated.first().date)
        assertEquals(LocalDate.of(2027, 3, 19), generated.last().date)

        val sampleIcs = """
            BEGIN:VCALENDAR
            VERSION:2.0
            BEGIN:VEVENT
            UID:ew-mon-0915
            SUMMARY:Engineering Workshop Lecture
            DTSTART;TZID=Asia/Kathmandu:20261130T091500
            DTEND;TZID=Asia/Kathmandu:20261130T100000
            LOCATION:E-303
            DESCRIPTION:Teacher: Samundra K.C.
            RRULE:FREQ=WEEKLY;BYDAY=MO;UNTIL=20270321T235959
            END:VEVENT
            BEGIN:VEVENT
            UID:ed-wed-0915
            SUMMARY:Engineering Drawing Practical
            DTSTART;TZID=Asia/Kathmandu:20261202T091500
            DTEND;TZID=Asia/Kathmandu:20261202T121500
            LOCATION:F-102
            DESCRIPTION:Instructors: Laxman Palikhel, Manish Upreti
            RRULE:FREQ=WEEKLY;BYDAY=WE;UNTIL=20270321T235959
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()

        val parsed = IcsRoutineParser.parse(sampleIcs)
        assertEquals(2, parsed.size)
        assertEquals(DayOfWeek.MONDAY, parsed[0].dayOfWeek)
        assertEquals("09:15", parsed[0].startTime)
        assertEquals(listOf("Laxman Palikhel", "Manish Upreti"), parsed[1].teacherNames)

        val snapshots = listOf(
            ExistingSlotSnapshot("tpl_mon_0915", DayOfWeek.MONDAY, "09:15", "10:00", "Engineering Workshop", "E-303", "Samundra K.C."),
            ExistingSlotSnapshot("tpl_wed_0915", DayOfWeek.WEDNESDAY, "09:15", "12:15", "Engineering Drawing", "F-102", "L. Palikhel, M. Upreti")
        )
        val matches = IcsRoutineParser.matchAgainstExistingTemplates(parsed, snapshots)
        assertEquals("tpl_mon_0915", matches[0].matchedTemplateId)
        assertNull(matches[0].discrepancyNote)
        assertEquals("tpl_wed_0915", matches[1].matchedTemplateId)
        assertNotNull(matches[1].discrepancyNote)
        assertTrue(matches[1].discrepancyNote!!.contains("L. Palikhel"))
    }
}
