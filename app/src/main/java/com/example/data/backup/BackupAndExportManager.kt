package com.example.data.backup

import com.example.data.local.*
import com.example.domain.model.AttendanceStatus
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class FullBackupSnapshot(
    val schemaVersion: Int = 1,
    val exportedAtMillis: Long,
    val studentProfile: StudentProfileEntity?,
    val subjects: List<SubjectEntity>,
    val teachers: List<TeacherEntity>,
    val subjectTeachers: List<SubjectTeacherCrossRef>,
    val classTemplates: List<ClassTemplateEntity>,
    val classTemplateTeachers: List<ClassTemplateTeacherCrossRef>,
    val classOccurrences: List<ClassOccurrenceEntity>,
    val classOccurrenceTeachers: List<ClassOccurrenceTeacherCrossRef>,
    val dayRecords: List<DayRecordEntity>,
    val attendanceRecords: List<AttendanceEntity>,
    val attendanceHistory: List<AttendanceHistoryEntity>,
    val assignments: List<AssignmentEntity>,
    val exams: List<ExamEntity>,
    val examTopics: List<ExamTopicEntity>,
    val notes: List<NoteEntity>,
    val reminders: List<ReminderEntity>
)

@Singleton
class BackupAndExportManager @Inject constructor(
    private val dao: BeiDao
) {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val nepalFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
        .withZone(ZoneId.of("Asia/Kathmandu"))

    suspend fun exportFullJson(): String {
        val snapshot = FullBackupSnapshot(
            schemaVersion = 1,
            exportedAtMillis = System.currentTimeMillis(),
            studentProfile = dao.getStudentProfile(),
            subjects = dao.getSubjectsOnce(),
            teachers = dao.getTeachersOnce(),
            subjectTeachers = dao.getSubjectTeacherCrossRefsOnce(),
            classTemplates = dao.getClassTemplatesOnce(),
            classTemplateTeachers = dao.getClassTemplateTeacherCrossRefsOnce(),
            classOccurrences = dao.getOccurrencesOnce(),
            classOccurrenceTeachers = dao.getOccurrenceTeacherCrossRefsOnce(),
            dayRecords = dao.getDayRecordsOnce(),
            attendanceRecords = dao.getAllAttendanceOnce(),
            attendanceHistory = dao.getAttendanceHistoryOnce(),
            assignments = dao.getAssignmentsOnce(),
            exams = dao.getExamsOnce(),
            examTopics = dao.getExamTopicsOnce(),
            notes = dao.getNotesOnce(),
            reminders = dao.getRemindersOnce()
        )
        return json.encodeToString(snapshot)
    }

    suspend fun importFullJson(rawJson: String): Result<Int> = runCatching {
        val snapshot = json.decodeFromString<FullBackupSnapshot>(rawJson)
        dao.restoreFullSnapshot(
            profile = snapshot.studentProfile,
            subjects = snapshot.subjects,
            teachers = snapshot.teachers,
            subjectTeachers = snapshot.subjectTeachers,
            templates = snapshot.classTemplates,
            templateTeachers = snapshot.classTemplateTeachers,
            occurrences = snapshot.classOccurrences,
            occurrenceTeachers = snapshot.classOccurrenceTeachers,
            dayRecords = snapshot.dayRecords,
            attendances = snapshot.attendanceRecords,
            attendanceHistory = snapshot.attendanceHistory,
            assignments = snapshot.assignments,
            exams = snapshot.exams,
            examTopics = snapshot.examTopics,
            notes = snapshot.notes,
            reminders = snapshot.reminders
        )
        snapshot.classOccurrences.size + snapshot.assignments.size + snapshot.exams.size
    }

    suspend fun exportAttendanceCsv(): String {
        val subjects = dao.getSubjectsOnce().associateBy { it.id }
        val teachers = dao.getTeachersOnce().associateBy { it.id }
        val occTeachers = dao.getOccurrenceTeacherCrossRefsOnce().groupBy { it.occurrenceId }
        val attendances = dao.getAllAttendanceOnce().associateBy { it.occurrenceId }
        val dayRecords = dao.getDayRecordsOnce().associateBy { it.date }
        val occurrences = dao.getOccurrencesOnce().sortedWith(compareBy({ it.date }, { it.startTime }))

        val sb = StringBuilder()
        sb.appendLine("Date,StartTime,EndTime,Subject,ClassType,Teachers,Room,Additional,NoClassDay,ClassCancelled,AttendanceStatus,ClassNotes")
        for (occ in occurrences) {
            val subjName = subjects[occ.subjectId]?.name ?: occ.subjectId
            val teacherNames = occTeachers[occ.id].orEmpty()
                .mapNotNull { teachers[it.teacherId]?.canonicalName }
                .joinToString(" & ")
            val dayRecord = dayRecords[occ.date]
            val isNoClassDay = dayRecord?.isNoClassDay == true
            val attStatus = when {
                isNoClassDay || occ.isCancelled -> "Excluded (${if (isNoClassDay) "No-Class Day" else "Cancelled"})"
                else -> (attendances[occ.id]?.status ?: AttendanceStatus.UNMARKED).label
            }
            sb.appendLine(
                listOf(
                    occ.date,
                    occ.startTime,
                    occ.endTime,
                    subjName,
                    occ.classType.label,
                    teacherNames,
                    occ.room,
                    if (occ.isAdditional) "Yes" else "No",
                    if (isNoClassDay) "Yes" else "No",
                    if (occ.isCancelled) "Yes" else "No",
                    attStatus,
                    occ.notes
                ).joinToString(",") { csvEscape(it) }
            )
        }
        return sb.toString()
    }

    suspend fun exportAssignmentsCsv(): String {
        val subjects = dao.getSubjectsOnce().associateBy { it.id }
        val teachers = dao.getTeachersOnce().associateBy { it.id }
        val assignments = dao.getAssignmentsOnce().sortedBy { it.dueDate }

        val sb = StringBuilder()
        sb.appendLine("Title,Subject,Teacher,Priority,Status,AssignedDate,DueDate,SubmittedAt,Description,Remarks")
        for (asg in assignments) {
            val subjName = subjects[asg.subjectId]?.name ?: asg.subjectId
            val teacherName = asg.teacherId?.let { teachers[it]?.canonicalName }.orEmpty()
            val submittedStr = asg.submittedAt?.let { nepalFormatter.format(Instant.ofEpochMilli(it)) }.orEmpty()
            sb.appendLine(
                listOf(
                    asg.title,
                    subjName,
                    teacherName,
                    asg.priority.label,
                    asg.status.label,
                    asg.assignedDate,
                    asg.dueDate,
                    submittedStr,
                    asg.description,
                    asg.remarks
                ).joinToString(",") { csvEscape(it) }
            )
        }
        return sb.toString()
    }

    private fun csvEscape(value: String): String {
        val clean = value.replace("\r", " ").replace("\n", " ")
        return if (clean.contains(',') || clean.contains('"')) {
            "\"${clean.replace("\"", "\"\"")}\""
        } else {
            clean
        }
    }
}
