package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.example.domain.model.AssignmentStatus
import com.example.domain.model.AttendanceStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface BeiDao {

    // --- Student Profile ---
    @Query("SELECT * FROM student_profile WHERE id = 'primary_student' LIMIT 1")
    fun observeStudentProfile(): Flow<StudentProfileEntity?>

    @Query("SELECT * FROM student_profile WHERE id = 'primary_student' LIMIT 1")
    suspend fun getStudentProfile(): StudentProfileEntity?

    @Upsert
    suspend fun upsertStudentProfile(profile: StudentProfileEntity)

    // --- Subjects & Teachers ---
    @Query("SELECT * FROM subjects ORDER BY name ASC")
    fun observeSubjects(): Flow<List<SubjectEntity>>

    @Query("SELECT * FROM subjects ORDER BY name ASC")
    suspend fun getSubjectsOnce(): List<SubjectEntity>

    @Query("SELECT COUNT(*) FROM subjects")
    suspend fun countSubjects(): Int

    @Upsert
    suspend fun upsertSubjects(subjects: List<SubjectEntity>)

    @Upsert
    suspend fun upsertSubject(subject: SubjectEntity)

    @Query("SELECT * FROM teachers ORDER BY isArchived ASC, canonicalName ASC")
    fun observeAllTeachers(): Flow<List<TeacherEntity>>

    @Query("SELECT * FROM teachers WHERE isArchived = 0 ORDER BY canonicalName ASC")
    fun observeActiveTeachers(): Flow<List<TeacherEntity>>

    @Query("SELECT * FROM teachers ORDER BY canonicalName ASC")
    suspend fun getTeachersOnce(): List<TeacherEntity>

    @Upsert
    suspend fun upsertTeachers(teachers: List<TeacherEntity>)

    @Upsert
    suspend fun upsertTeacher(teacher: TeacherEntity)

    @Upsert
    suspend fun upsertSubjectTeacherCrossRefs(refs: List<SubjectTeacherCrossRef>)

    @Query("SELECT * FROM subject_teacher_cross_ref")
    fun observeSubjectTeacherCrossRefs(): Flow<List<SubjectTeacherCrossRef>>

    @Query("SELECT * FROM subject_teacher_cross_ref")
    suspend fun getSubjectTeacherCrossRefsOnce(): List<SubjectTeacherCrossRef>

    // --- Class Templates ---
    @Transaction
    @Query("SELECT * FROM class_templates WHERE isActive = 1 ORDER BY dayOfWeek ASC, startTime ASC")
    fun observeActiveTemplatesWithDetails(): Flow<List<ClassTemplateWithDetails>>

    @Transaction
    @Query("SELECT * FROM class_templates ORDER BY dayOfWeek ASC, startTime ASC")
    fun observeAllTemplatesWithDetails(): Flow<List<ClassTemplateWithDetails>>

    @Transaction
    @Query("SELECT * FROM class_templates ORDER BY dayOfWeek ASC, startTime ASC")
    suspend fun getAllTemplatesWithDetailsOnce(): List<ClassTemplateWithDetails>

    @Query("SELECT * FROM class_templates")
    suspend fun getClassTemplatesOnce(): List<ClassTemplateEntity>

    @Query("SELECT * FROM class_template_teacher_cross_ref")
    suspend fun getClassTemplateTeacherCrossRefsOnce(): List<ClassTemplateTeacherCrossRef>

    @Upsert
    suspend fun upsertClassTemplates(templates: List<ClassTemplateEntity>)

    @Upsert
    suspend fun upsertClassTemplate(template: ClassTemplateEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTemplateTeacherRefs(refs: List<ClassTemplateTeacherCrossRef>)

    @Query("DELETE FROM class_template_teacher_cross_ref WHERE templateId = :templateId")
    suspend fun deleteTemplateTeacherRefs(templateId: String)

    @Query("DELETE FROM class_templates WHERE id = :templateId")
    suspend fun deleteClassTemplateById(templateId: String)

    // --- Class Occurrences ---
    @Transaction
    @Query("SELECT * FROM class_occurrences WHERE date = :date ORDER BY startTime ASC")
    fun observeOccurrencesForDate(date: String): Flow<List<ClassOccurrenceWithDetails>>

    @Transaction
    @Query("SELECT * FROM class_occurrences WHERE date BETWEEN :startDate AND :endDate ORDER BY date ASC, startTime ASC")
    fun observeOccurrencesInRange(startDate: String, endDate: String): Flow<List<ClassOccurrenceWithDetails>>

    @Transaction
    @Query("SELECT * FROM class_occurrences ORDER BY date ASC, startTime ASC")
    fun observeAllOccurrencesWithDetails(): Flow<List<ClassOccurrenceWithDetails>>

    @Transaction
    @Query("SELECT * FROM class_occurrences WHERE id = :occurrenceId LIMIT 1")
    fun observeOccurrenceById(occurrenceId: String): Flow<ClassOccurrenceWithDetails?>

    @Transaction
    @Query("SELECT * FROM class_occurrences WHERE id = :occurrenceId LIMIT 1")
    suspend fun getOccurrenceByIdOnce(occurrenceId: String): ClassOccurrenceWithDetails?

    @Query("SELECT * FROM class_occurrences")
    suspend fun getOccurrencesOnce(): List<ClassOccurrenceEntity>

    @Query("SELECT * FROM class_occurrence_teacher_cross_ref")
    suspend fun getOccurrenceTeacherCrossRefsOnce(): List<ClassOccurrenceTeacherCrossRef>

    @Upsert
    suspend fun upsertOccurrences(occurrences: List<ClassOccurrenceEntity>)

    @Upsert
    suspend fun upsertOccurrence(occurrence: ClassOccurrenceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOccurrenceTeacherRefs(refs: List<ClassOccurrenceTeacherCrossRef>)

    @Query("DELETE FROM class_occurrence_teacher_cross_ref WHERE occurrenceId = :occurrenceId")
    suspend fun deleteOccurrenceTeacherRefs(occurrenceId: String)

    @Query("DELETE FROM class_occurrences WHERE id = :occurrenceId")
    suspend fun deleteOccurrenceById(occurrenceId: String)

    @Query(
        """
        DELETE FROM class_occurrences
        WHERE templateId = :templateId
          AND date >= :fromDate
          AND isAdditional = 0
          AND isCancelled = 0
          AND id NOT IN (SELECT occurrenceId FROM attendance_records WHERE status != 'UNMARKED')
        """
    )
    suspend fun deleteUnmarkedFutureOccurrencesForTemplate(templateId: String, fromDate: String)

    @Query(
        """
        SELECT templateId, date FROM class_occurrences
        WHERE templateId IS NOT NULL
        """
    )
    suspend fun getExistingTemplateDateKeys(): List<TemplateDateKey>

    // --- Day Records ---
    @Query("SELECT * FROM day_records WHERE date = :date LIMIT 1")
    fun observeDayRecord(date: String): Flow<DayRecordEntity?>

    @Query("SELECT * FROM day_records ORDER BY date ASC")
    fun observeAllDayRecords(): Flow<List<DayRecordEntity>>

    @Query("SELECT * FROM day_records")
    suspend fun getDayRecordsOnce(): List<DayRecordEntity>

    @Query("SELECT * FROM day_records WHERE date = :date LIMIT 1")
    suspend fun getDayRecordOnce(date: String): DayRecordEntity?

    @Upsert
    suspend fun upsertDayRecord(dayRecord: DayRecordEntity)

    @Upsert
    suspend fun upsertDayRecords(dayRecords: List<DayRecordEntity>)

    // --- Attendance & Audit History ---
    @Query("SELECT * FROM attendance_records WHERE occurrenceId = :occurrenceId LIMIT 1")
    suspend fun getAttendanceForOccurrence(occurrenceId: String): AttendanceEntity?

    @Query("SELECT * FROM attendance_records")
    fun observeAllAttendance(): Flow<List<AttendanceEntity>>

    @Query("SELECT * FROM attendance_records")
    suspend fun getAllAttendanceOnce(): List<AttendanceEntity>

    @Upsert
    suspend fun upsertAttendance(attendance: AttendanceEntity)

    @Upsert
    suspend fun upsertAttendances(attendances: List<AttendanceEntity>)

    @Query("SELECT * FROM attendance_history WHERE occurrenceId = :occurrenceId ORDER BY changedAt DESC")
    fun observeAttendanceHistory(occurrenceId: String): Flow<List<AttendanceHistoryEntity>>

    @Query("SELECT * FROM attendance_history ORDER BY changedAt DESC")
    suspend fun getAttendanceHistoryOnce(): List<AttendanceHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAttendanceHistory(history: AttendanceHistoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAttendanceHistories(histories: List<AttendanceHistoryEntity>)

    // --- Assignments ---
    @Transaction
    @Query("SELECT * FROM assignments ORDER BY dueDate ASC, priority DESC")
    fun observeAllAssignments(): Flow<List<AssignmentWithDetails>>

    @Query("SELECT * FROM assignments")
    suspend fun getAssignmentsOnce(): List<AssignmentEntity>

    @Query("SELECT * FROM assignments WHERE id = :id LIMIT 1")
    suspend fun getAssignmentById(id: String): AssignmentEntity?

    @Upsert
    suspend fun upsertAssignment(assignment: AssignmentEntity)

    @Upsert
    suspend fun upsertAssignments(assignments: List<AssignmentEntity>)

    @Query("DELETE FROM assignments WHERE id = :id AND status != 'SUBMITTED'")
    suspend fun deleteUnsubmittedAssignment(id: String): Int

    // --- Exams & Topics ---
    @Transaction
    @Query("SELECT * FROM exams ORDER BY date ASC, time ASC")
    fun observeAllExamsWithDetails(): Flow<List<ExamWithDetails>>

    @Transaction
    @Query("SELECT * FROM exams WHERE id = :examId LIMIT 1")
    fun observeExamWithDetails(examId: String): Flow<ExamWithDetails?>

    @Query("SELECT * FROM exams")
    suspend fun getExamsOnce(): List<ExamEntity>

    @Query("SELECT * FROM exam_topics")
    suspend fun getExamTopicsOnce(): List<ExamTopicEntity>

    @Upsert
    suspend fun upsertExam(exam: ExamEntity)

    @Upsert
    suspend fun upsertExams(exams: List<ExamEntity>)

    @Query("DELETE FROM exams WHERE id = :examId")
    suspend fun deleteExamById(examId: String)

    @Upsert
    suspend fun upsertExamTopic(topic: ExamTopicEntity)

    @Upsert
    suspend fun upsertExamTopics(topics: List<ExamTopicEntity>)

    @Query("DELETE FROM exam_topics WHERE id = :topicId")
    suspend fun deleteExamTopicById(topicId: String)

    // --- Notes ---
    @Query("SELECT * FROM notes ORDER BY updatedAt DESC")
    fun observeAllNotes(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE targetType = :targetType AND targetId = :targetId ORDER BY updatedAt DESC")
    fun observeNotesForTarget(targetType: String, targetId: String): Flow<List<NoteEntity>>

    @Query(
        """
        SELECT * FROM notes
        WHERE title LIKE '%' || :query || '%' OR content LIKE '%' || :query || '%'
        ORDER BY updatedAt DESC
        """
    )
    fun searchNotes(query: String): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes")
    suspend fun getNotesOnce(): List<NoteEntity>

    @Upsert
    suspend fun upsertNote(note: NoteEntity)

    @Upsert
    suspend fun upsertNotes(notes: List<NoteEntity>)

    @Query("DELETE FROM notes WHERE id = :noteId")
    suspend fun deleteNoteById(noteId: String)

    // --- Reminders ---
    @Query("SELECT * FROM reminders ORDER BY triggerAtMillis ASC")
    fun observeAllReminders(): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders")
    suspend fun getRemindersOnce(): List<ReminderEntity>

    @Upsert
    suspend fun upsertReminder(reminder: ReminderEntity)

    @Upsert
    suspend fun upsertReminders(reminders: List<ReminderEntity>)

    @Query("DELETE FROM reminders WHERE id = :reminderId")
    suspend fun deleteReminderById(reminderId: String)

    // --- Transactional Business Operations ---

    @Transaction
    suspend fun saveTemplateWithTeachers(
        template: ClassTemplateEntity,
        teacherIds: List<String>
    ) {
        upsertClassTemplate(template)
        deleteTemplateTeacherRefs(template.id)
        if (teacherIds.isNotEmpty()) {
            insertTemplateTeacherRefs(teacherIds.distinct().map { ClassTemplateTeacherCrossRef(template.id, it) })
        }
    }

    @Transaction
    suspend fun saveOccurrenceWithTeachers(
        occurrence: ClassOccurrenceEntity,
        teacherIds: List<String>
    ) {
        upsertOccurrence(occurrence)
        deleteOccurrenceTeacherRefs(occurrence.id)
        if (teacherIds.isNotEmpty()) {
            insertOccurrenceTeacherRefs(teacherIds.distinct().map { ClassOccurrenceTeacherCrossRef(occurrence.id, it) })
        }
    }

    @Transaction
    suspend fun markAttendanceWithHistory(
        occurrenceId: String,
        newStatus: AttendanceStatus,
        reason: String,
        nowMillis: Long,
        attendanceId: String,
        historyId: String
    ) {
        val existing = getAttendanceForOccurrence(occurrenceId)
        val previousStatus = existing?.status ?: AttendanceStatus.UNMARKED
        val record = AttendanceEntity(
            id = existing?.id ?: attendanceId,
            occurrenceId = occurrenceId,
            status = newStatus,
            markedAt = nowMillis,
            updatedAt = nowMillis
        )
        upsertAttendance(record)
        if (previousStatus != newStatus || reason.isNotBlank()) {
            insertAttendanceHistory(
                AttendanceHistoryEntity(
                    id = historyId,
                    occurrenceId = occurrenceId,
                    previousStatus = previousStatus,
                    newStatus = newStatus,
                    reason = reason,
                    changedAt = nowMillis
                )
            )
        }
    }

    @Transaction
    suspend fun seedAllInitialData(
        profile: StudentProfileEntity,
        subjects: List<SubjectEntity>,
        teachers: List<TeacherEntity>,
        subjectTeachers: List<SubjectTeacherCrossRef>,
        templates: List<ClassTemplateEntity>,
        templateTeachers: List<ClassTemplateTeacherCrossRef>,
        occurrences: List<ClassOccurrenceEntity>,
        occurrenceTeachers: List<ClassOccurrenceTeacherCrossRef>
    ) {
        upsertStudentProfile(profile)
        upsertSubjects(subjects)
        upsertTeachers(teachers)
        upsertSubjectTeacherCrossRefs(subjectTeachers)
        upsertClassTemplates(templates)
        insertTemplateTeacherRefs(templateTeachers)
        upsertOccurrences(occurrences)
        insertOccurrenceTeacherRefs(occurrenceTeachers)
    }

    @Transaction
    suspend fun clearAllTablesForRestore() {
        clearReminders()
        clearNotes()
        clearExamTopics()
        clearExams()
        clearAssignments()
        clearAttendanceHistory()
        clearAttendanceRecords()
        clearDayRecords()
        clearOccurrenceTeachers()
        clearOccurrences()
        clearTemplateTeachers()
        clearTemplates()
        clearSubjectTeachers()
        clearTeachers()
        clearSubjects()
        clearStudentProfile()
    }

    @Query("DELETE FROM reminders") suspend fun clearReminders()
    @Query("DELETE FROM notes") suspend fun clearNotes()
    @Query("DELETE FROM exam_topics") suspend fun clearExamTopics()
    @Query("DELETE FROM exams") suspend fun clearExams()
    @Query("DELETE FROM assignments") suspend fun clearAssignments()
    @Query("DELETE FROM attendance_history") suspend fun clearAttendanceHistory()
    @Query("DELETE FROM attendance_records") suspend fun clearAttendanceRecords()
    @Query("DELETE FROM day_records") suspend fun clearDayRecords()
    @Query("DELETE FROM class_occurrence_teacher_cross_ref") suspend fun clearOccurrenceTeachers()
    @Query("DELETE FROM class_occurrences") suspend fun clearOccurrences()
    @Query("DELETE FROM class_template_teacher_cross_ref") suspend fun clearTemplateTeachers()
    @Query("DELETE FROM class_templates") suspend fun clearTemplates()
    @Query("DELETE FROM subject_teacher_cross_ref") suspend fun clearSubjectTeachers()
    @Query("DELETE FROM teachers") suspend fun clearTeachers()
    @Query("DELETE FROM subjects") suspend fun clearSubjects()
    @Query("DELETE FROM student_profile") suspend fun clearStudentProfile()

    @Transaction
    suspend fun restoreFullSnapshot(
        profile: StudentProfileEntity?,
        subjects: List<SubjectEntity>,
        teachers: List<TeacherEntity>,
        subjectTeachers: List<SubjectTeacherCrossRef>,
        templates: List<ClassTemplateEntity>,
        templateTeachers: List<ClassTemplateTeacherCrossRef>,
        occurrences: List<ClassOccurrenceEntity>,
        occurrenceTeachers: List<ClassOccurrenceTeacherCrossRef>,
        dayRecords: List<DayRecordEntity>,
        attendances: List<AttendanceEntity>,
        attendanceHistory: List<AttendanceHistoryEntity>,
        assignments: List<AssignmentEntity>,
        exams: List<ExamEntity>,
        examTopics: List<ExamTopicEntity>,
        notes: List<NoteEntity>,
        reminders: List<ReminderEntity>
    ) {
        clearAllTablesForRestore()
        if (profile != null) upsertStudentProfile(profile)
        if (subjects.isNotEmpty()) upsertSubjects(subjects)
        if (teachers.isNotEmpty()) upsertTeachers(teachers)
        if (subjectTeachers.isNotEmpty()) upsertSubjectTeacherCrossRefs(subjectTeachers)
        if (templates.isNotEmpty()) upsertClassTemplates(templates)
        if (templateTeachers.isNotEmpty()) insertTemplateTeacherRefs(templateTeachers)
        if (occurrences.isNotEmpty()) upsertOccurrences(occurrences)
        if (occurrenceTeachers.isNotEmpty()) insertOccurrenceTeacherRefs(occurrenceTeachers)
        if (dayRecords.isNotEmpty()) upsertDayRecords(dayRecords)
        if (attendances.isNotEmpty()) upsertAttendances(attendances)
        if (attendanceHistory.isNotEmpty()) insertAttendanceHistories(attendanceHistory)
        if (assignments.isNotEmpty()) upsertAssignments(assignments)
        if (exams.isNotEmpty()) upsertExams(exams)
        if (examTopics.isNotEmpty()) upsertExamTopics(examTopics)
        if (notes.isNotEmpty()) upsertNotes(notes)
        if (reminders.isNotEmpty()) upsertReminders(reminders)
    }
}

data class TemplateDateKey(
    val templateId: String,
    val date: String
)
