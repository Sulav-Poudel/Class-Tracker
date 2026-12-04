package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.BackupAndExportManager
import com.example.data.local.BeiDatabase
import com.example.data.local.SeedDataInitializer
import com.example.data.repository.AcademicRepository
import com.example.domain.engine.AttendanceMathEngine
import com.example.domain.engine.AttendanceRecordInput
import com.example.domain.model.AssignmentPriority
import com.example.domain.model.AssignmentStatus
import com.example.domain.model.AttendanceStatus
import com.example.domain.model.ClassType
import com.example.domain.model.ExamType
import com.example.domain.model.NoteTargetType
import com.example.domain.model.TopicStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.DayOfWeek
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AcademicRepositoryRobolectricTest {

    private lateinit var db: BeiDatabase
    private lateinit var repository: AcademicRepository
    private lateinit var backupManager: BackupAndExportManager

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, BeiDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = AcademicRepository(db.beiDao())
        backupManager = BackupAndExportManager(db.beiDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun summarizeForDate(date: LocalDate) = run {
        val occs = repository.observeOccurrencesForDate(date.toString()).first()
        val dayRecord = repository.observeDayRecord(date.toString()).first()
        val isNoClass = dayRecord?.isNoClassDay == true
        AttendanceMathEngine.summarize(
            occs.map { detail ->
                AttendanceRecordInput(
                    status = detail.attendance?.status ?: AttendanceStatus.UNMARKED,
                    isCancelled = detail.occurrence.isCancelled,
                    isNoClassDay = isNoClass
                )
            }
        )
    }

    // Test 7: No-class day handling and undo
    @Test
    fun noClassDay_excludesClassesFromHeldCountAndUndoRestoresThem() = runBlocking {
        repository.ensureSeeded()
        val monday = LocalDate.of(2026, 12, 7)
        val occs = repository.observeOccurrencesForDate(monday.toString()).first()
        assertEquals(4, occs.size)

        repository.markAttendance(occs[0].occurrence.id, AttendanceStatus.PRESENT)
        repository.markAttendance(occs[1].occurrence.id, AttendanceStatus.ABSENT)
        assertEquals(2, summarizeForDate(monday).held)

        // Mark Monday as a No-Class Day (e.g. Strike / Holiday)
        repository.setNoClassDay(monday, true, "Public Holiday")
        val onNoClassDay = summarizeForDate(monday)
        assertEquals(0, onNoClassDay.held)
        assertEquals(4, onNoClassDay.cancelled)

        // Undo No-Class Day -> previous attendance records remain intact and count again
        repository.setNoClassDay(monday, false, "")
        val restored = summarizeForDate(monday)
        assertEquals(2, restored.held)
        assertEquals(1, restored.present)
        assertEquals(1, restored.absent)
        assertEquals(50.0, restored.percentage!!, 1e-6)
    }

    // Test 8: Individual class cancellation handling
    @Test
    fun individualCancellation_excludesCancelledClassAndLogsHistory() = runBlocking {
        repository.ensureSeeded()
        val tuesday = LocalDate.of(2026, 12, 8)
        val occs = repository.observeOccurrencesForDate(tuesday.toString()).first()
        val targetOccId = occs[0].occurrence.id

        repository.markAttendance(targetOccId, AttendanceStatus.PRESENT)
        repository.markAttendance(occs[1].occurrence.id, AttendanceStatus.ABSENT)
        assertEquals(2, summarizeForDate(tuesday).held)

        repository.setOccurrenceCancelled(targetOccId, true, "Teacher out of valley")
        val afterCancel = summarizeForDate(tuesday)
        assertEquals(1, afterCancel.held)
        assertEquals(0, afterCancel.present)
        assertEquals(1, afterCancel.absent)
        assertEquals(1, afterCancel.cancelled)

        val history = repository.observeAttendanceHistory(targetOccId).first()
        assertTrue(history.any { it.newStatus == AttendanceStatus.NO_CLASS && it.reason.contains("Teacher out of valley") })

        // Undo cancellation
        repository.setOccurrenceCancelled(targetOccId, false, "")
        assertEquals(2, summarizeForDate(tuesday).held)
    }

    // Test 9: Additional class inclusion (e.g. Saturday makeup class)
    @Test
    fun additionalClassOnSaturday_appearsInScheduleAndCountsInAttendance() = runBlocking {
        repository.ensureSeeded()
        val saturday = LocalDate.of(2026, 12, 12)
        assertEquals(0, repository.observeOccurrencesForDate(saturday.toString()).first().size)

        val addedId = repository.saveOccurrence(
            occurrenceId = null,
            templateId = null,
            subjectId = "subj_physics",
            classType = ClassType.LECTURE,
            date = saturday,
            startTime = "10:00",
            endTime = "11:30",
            room = "E-303",
            teacherIds = listOf("t_bed"),
            isAdditional = true,
            notes = "Makeup class"
        )
        repository.markAttendance(addedId, AttendanceStatus.PRESENT)

        val saturdayOccs = repository.observeOccurrencesForDate(saturday.toString()).first()
        assertEquals(1, saturdayOccs.size)
        assertTrue(saturdayOccs[0].occurrence.isAdditional)
        assertEquals(AttendanceStatus.PRESENT, saturdayOccs[0].attendance?.status)
        assertEquals(100.0, summarizeForDate(saturday).percentage!!, 1e-6)
    }

    // Test 10: Assignment status transitions (To Do -> Done -> Submitted, undo, delete protection)
    @Test
    fun assignmentStatusTransitions_enforceSubmittedTimestampAndDeleteProtection() = runBlocking {
        repository.ensureSeeded()
        val created = repository.saveAssignment(
            id = null,
            title = "EE101 Lab Report 2",
            subjectId = "subj_fee",
            teacherId = "t_pradip",
            description = "Thevenin verification",
            assignedDate = LocalDate.of(2026, 12, 4),
            dueDate = LocalDate.of(2026, 12, 11),
            priority = AssignmentPriority.HIGH,
            remarks = ""
        )
        assertEquals(AssignmentStatus.TO_DO, created.status)
        assertNull(created.submittedAt)

        // Transition To Do -> Done
        repository.updateAssignmentStatus(created.id, AssignmentStatus.DONE)
        var loaded = db.beiDao().getAssignmentById(created.id)!!
        assertEquals(AssignmentStatus.DONE, loaded.status)
        assertNull(loaded.submittedAt)

        // Transition Done -> Submitted
        repository.updateAssignmentStatus(created.id, AssignmentStatus.SUBMITTED)
        loaded = db.beiDao().getAssignmentById(created.id)!!
        assertEquals(AssignmentStatus.SUBMITTED, loaded.status)
        assertNotNull(loaded.submittedAt)

        // Submitted assignment cannot be deleted
        assertFalse(repository.deleteAssignmentIfAllowed(created.id))
        assertNotNull(db.beiDao().getAssignmentById(created.id))

        // Undo Submitted -> Done clears submittedAt and re-allows deletion
        repository.updateAssignmentStatus(created.id, AssignmentStatus.DONE)
        loaded = db.beiDao().getAssignmentById(created.id)!!
        assertEquals(AssignmentStatus.DONE, loaded.status)
        assertNull(loaded.submittedAt)

        assertTrue(repository.deleteAssignmentIfAllowed(created.id))
        assertNull(db.beiDao().getAssignmentById(created.id))
    }

    // Test 16: Timetable template changes for future weeks without corrupting past attendance
    @Test
    fun recurringTemplateEdit_updatesFutureUnmarkedOnlyAndPreservesHistoricalAttendance() = runBlocking {
        repository.ensureSeeded()
        val pastMonday = LocalDate.of(2026, 11, 30)
        val futureMonday = LocalDate.of(2026, 12, 14)

        val pastMonOcc = repository.observeOccurrencesForDate(pastMonday.toString()).first()
            .first { it.occurrence.templateId == "tpl_mon_0915" }
        repository.markAttendance(pastMonOcc.occurrence.id, AttendanceStatus.PRESENT, "First day")

        // Change Engineering Workshop Monday slot from 09:15-10:00 E-303 to 09:00-09:45 E-305 starting Dec 14
        repository.saveRecurringTemplate(
            templateId = "tpl_mon_0915",
            subjectId = "subj_workshop",
            classType = ClassType.LECTURE,
            dayOfWeek = DayOfWeek.MONDAY,
            startTime = "09:00",
            endTime = "09:45",
            room = "E-305",
            effectiveStartDate = SeedDataInitializer.SEMESTER_START,
            effectiveEndDate = SeedDataInitializer.SEMESTER_END,
            applyChangesFromDate = futureMonday,
            teacherIds = listOf("t_samundra"),
            notes = "Updated time from week 3"
        )

        // Past marked occurrence remains 09:15 E-303 PRESENT
        val pastAfter = repository.observeOccurrenceById(pastMonOcc.occurrence.id).first()!!
        assertEquals("09:15", pastAfter.occurrence.startTime)
        assertEquals("E-303", pastAfter.occurrence.room)
        assertEquals(AttendanceStatus.PRESENT, pastAfter.attendance?.status)

        // Future occurrence updated to 09:00 E-305
        val futureAfter = repository.observeOccurrencesForDate(futureMonday.toString()).first()
            .first { it.occurrence.templateId == "tpl_mon_0915" }
        assertEquals("09:00", futureAfter.occurrence.startTime)
        assertEquals("09:45", futureAfter.occurrence.endTime)
        assertEquals("E-305", futureAfter.occurrence.room)
    }

    // Test 17: Room database persistence, initial seed verification (Dec 2-4 unmarked), and JSON backup/restore
    @Test
    fun roomSeedAndBackupRestore_preservesAllUserRecordsAndMetadata() = runBlocking {
        repository.ensureSeeded()

        val profile = repository.observeStudentProfile().first()!!
        assertEquals("2083", profile.batch)
        assertEquals("AB", profile.section)
        assertEquals("B", profile.groupName)
        assertEquals("Asia/Kathmandu", profile.timezoneId)

        val subjects = repository.observeSubjects().first()
        assertEquals(7, subjects.size)
        val teachers = repository.observeAllTeachers().first()
        assertEquals(17, teachers.size)
        val laxman = teachers.first { it.id == "t_laxman" }
        assertTrue(laxman.aliases.contains("L. Palikhel"))

        // Dec 2 to Dec 4 classes are seeded and left UNMARKED for manual entry
        val dec4Occs = repository.observeOccurrencesForDate("2026-12-04").first()
        assertEquals(3, dec4Occs.size) // Friday has 3 classes
        assertTrue(dec4Occs.all { it.attendance == null || it.attendance.status == AttendanceStatus.UNMARKED })

        // Create user data across all modules
        repository.markAttendance(dec4Occs[0].occurrence.id, AttendanceStatus.PRESENT)
        val examId = repository.saveExam(
            id = null,
            title = "Physics Assessment 1",
            type = ExamType.INTERNAL_ASSESSMENT,
            subjectId = "subj_physics",
            teacherId = "t_bed",
            date = LocalDate.of(2027, 1, 10),
            time = "09:15",
            venue = "E-303",
            syllabus = "Mechanics & Optics",
            remarks = "Bring calculator"
        )
        repository.saveExamTopic(null, examId, "Wave Optics", TopicStatus.COMPLETED, "Revised formulas")
        repository.saveNote(null, NoteTargetType.SUBJECT, "subj_physics", "Formula Sheet", "f = 1/T")

        val jsonBackup = backupManager.exportFullJson()
        db.beiDao().clearAllTablesForRestore()
        assertEquals(0, db.beiDao().countSubjects())

        val restoreResult = backupManager.importFullJson(jsonBackup)
        assertTrue(restoreResult.isSuccess)

        val restoredDec4 = repository.observeOccurrencesForDate("2026-12-04").first()
        assertEquals(AttendanceStatus.PRESENT, restoredDec4[0].attendance?.status)
        val restoredExams = repository.observeAllExams().first()
        assertEquals(1, restoredExams.size)
        assertEquals(TopicStatus.COMPLETED, restoredExams[0].topics.first().status)
        assertEquals(1, repository.observeAllNotes().first().size)
    }

    // Test 18: Full offline operation (CRUD + CSV exports without Firebase/network)
    @Test
    fun offlineMode_executesAllAcademicWorkflowsAndCsvExportsLocally() = runBlocking {
        repository.ensureSeeded()
        val dec3Occs = repository.observeOccurrencesForDate("2026-12-03").first() // Thursday: 4 classes
        assertEquals(4, dec3Occs.size)
        repository.markAttendance(dec3Occs[0].occurrence.id, AttendanceStatus.PRESENT)
        repository.markAttendance(dec3Occs[1].occurrence.id, AttendanceStatus.ABSENT)
        repository.saveDailyRemark(LocalDate.of(2026, 12, 3), "Workshop orientation")

        val asg = repository.saveAssignment(
            id = null,
            title = "Drawing Sheet 1",
            subjectId = "subj_drawing",
            teacherId = "t_laxman",
            description = "Orthographic projection",
            assignedDate = LocalDate.of(2026, 12, 2),
            dueDate = LocalDate.of(2026, 12, 9),
            priority = AssignmentPriority.MEDIUM,
            remarks = "A2 sheet"
        )
        repository.updateAssignmentStatus(asg.id, AssignmentStatus.SUBMITTED)

        val attendanceCsv = backupManager.exportAttendanceCsv()
        val assignmentsCsv = backupManager.exportAssignmentsCsv()

        assertTrue(attendanceCsv.contains("2026-12-03,09:15,11:30,Workshop Lab"))
        assertTrue(attendanceCsv.contains("Present"))
        assertTrue(attendanceCsv.contains("Absent"))
        assertTrue(assignmentsCsv.contains("Drawing Sheet 1,Engineering Drawing,Laxman Palikhel,Medium,Submitted"))
    }
}
