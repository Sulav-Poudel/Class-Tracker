package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.*
import com.example.data.repository.AcademicRepository
import com.example.domain.engine.AttendanceMathEngine
import com.example.domain.engine.AttendanceRecordInput
import com.example.domain.engine.AttendanceSummary
import com.example.domain.model.AssignmentStatus
import com.example.domain.model.AttendanceStatus
import com.example.domain.model.NoteTargetType
import com.example.domain.model.TopicStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

enum class AnalyticsRangeFilter(val label: String) {
    ALL_SEMESTER("Full Semester"),
    UP_TO_TODAY("Up to Today"),
    LAST_30_DAYS("Last 30 Days"),
    LAST_7_DAYS("Last 7 Days")
}

data class SubjectAttendanceStat(
    val subject: SubjectEntity,
    val summary: AttendanceSummary
)

data class TeacherAttendanceStat(
    val teacher: TeacherEntity,
    val summary: AttendanceSummary
)

data class AnalyticsUiState(
    val rangeFilter: AnalyticsRangeFilter = AnalyticsRangeFilter.UP_TO_TODAY,
    val targetPercent: Double = 75.0,
    val overallSummary: AttendanceSummary = AttendanceSummary(),
    val subjectStats: List<SubjectAttendanceStat> = emptyList(),
    val teacherStats: List<TeacherAttendanceStat> = emptyList(),
    val pendingAssignments: Int = 0,
    val doneUnsubmittedAssignments: Int = 0,
    val submittedAssignments: Int = 0,
    val overdueAssignments: Int = 0,
    val upcomingExamsCount: Int = 0,
    val overallExamPrepPercent: Double = 0.0,
    val notes: List<NoteEntity> = emptyList(),
    val noteSearchQuery: String = "",
    val subjects: List<SubjectEntity> = emptyList(),
    val message: String? = null
)

@HiltViewModel
class AnalyticsViewModel @Inject constructor(
    private val repository: AcademicRepository
) : ViewModel() {

    private val nepalZone = ZoneId.of("Asia/Kathmandu")
    private val _rangeFilter = MutableStateFlow(AnalyticsRangeFilter.UP_TO_TODAY)
    private val _noteQuery = MutableStateFlow("")
    private val _message = MutableStateFlow<String?>(null)

    val uiState: StateFlow<AnalyticsUiState> = combine(
        _rangeFilter,
        repository.observeStudentProfile(),
        repository.observeAllOccurrences(),
        repository.observeAllDayRecords(),
        repository.observeSubjects(),
        repository.observeAllTeachers(),
        repository.observeAllAssignments(),
        repository.observeAllExams(),
        repository.observeAllNotes(),
        _noteQuery,
        _message
    ) { values ->
        val range = values[0] as AnalyticsRangeFilter
        val profile = values[1] as StudentProfileEntity?
        @Suppress("UNCHECKED_CAST")
        val allOccs = values[2] as List<ClassOccurrenceWithDetails>
        @Suppress("UNCHECKED_CAST")
        val dayRecords = (values[3] as List<DayRecordEntity>).associateBy { it.date }
        @Suppress("UNCHECKED_CAST")
        val subjects = values[4] as List<SubjectEntity>
        @Suppress("UNCHECKED_CAST")
        val teachers = values[5] as List<TeacherEntity>
        @Suppress("UNCHECKED_CAST")
        val assignments = values[6] as List<AssignmentWithDetails>
        @Suppress("UNCHECKED_CAST")
        val exams = values[7] as List<ExamWithDetails>
        @Suppress("UNCHECKED_CAST")
        val allNotes = values[8] as List<NoteEntity>
        val query = values[9] as String
        val message = values[10] as String?

        val today = LocalDate.now(nepalZone)
        val todayStr = today.toString()

        val filteredOccs = allOccs.filter { detail ->
            val d = detail.occurrence.date
            when (range) {
                AnalyticsRangeFilter.ALL_SEMESTER -> true
                AnalyticsRangeFilter.UP_TO_TODAY -> d <= todayStr
                AnalyticsRangeFilter.LAST_30_DAYS -> d >= today.minusDays(30).toString() && d <= todayStr
                AnalyticsRangeFilter.LAST_7_DAYS -> d >= today.minusDays(7).toString() && d <= todayStr
            }
        }

        fun toInput(detail: ClassOccurrenceWithDetails): AttendanceRecordInput {
            val isNoClassDay = dayRecords[detail.occurrence.date]?.isNoClassDay == true
            val status = detail.attendance?.status ?: AttendanceStatus.UNMARKED
            return AttendanceRecordInput(
                status = status,
                isCancelled = detail.occurrence.isCancelled,
                isNoClassDay = isNoClassDay
            )
        }

        val overallSummary = AttendanceMathEngine.summarize(filteredOccs.map(::toInput))

        val occsBySubject = filteredOccs.groupBy { it.occurrence.subjectId }
        val subjectStats = subjects.map { subj ->
            val list = occsBySubject[subj.id].orEmpty()
            SubjectAttendanceStat(
                subject = subj,
                summary = AttendanceMathEngine.summarize(list.map(::toInput))
            )
        }

        val teacherStats = teachers.mapNotNull { teacher ->
            val list = filteredOccs.filter { detail -> detail.teachers.any { it.id == teacher.id } }
            if (list.isEmpty() && teacher.isArchived) null
            else TeacherAttendanceStat(
                teacher = teacher,
                summary = AttendanceMathEngine.summarize(list.map(::toInput))
            )
        }

        val pending = assignments.count { it.assignment.status == AssignmentStatus.TO_DO }
        val done = assignments.count { it.assignment.status == AssignmentStatus.DONE }
        val submitted = assignments.count { it.assignment.status == AssignmentStatus.SUBMITTED }
        val overdue = assignments.count {
            it.assignment.status != AssignmentStatus.SUBMITTED && it.assignment.dueDate < todayStr
        }

        val upcomingExams = exams.filter { it.exam.date >= todayStr }
        val allTopics = upcomingExams.flatMap { it.topics }
        val examPrepPct = if (allTopics.isEmpty()) 0.0 else {
            allTopics.count { it.status == TopicStatus.COMPLETED }.toDouble() / allTopics.size * 100.0
        }

        val filteredNotes = if (query.isBlank()) allNotes else {
            val q = query.trim().lowercase()
            allNotes.filter {
                it.title.lowercase().contains(q) || it.content.lowercase().contains(q)
            }
        }

        AnalyticsUiState(
            rangeFilter = range,
            targetPercent = profile?.attendanceTargetPercent ?: 75.0,
            overallSummary = overallSummary,
            subjectStats = subjectStats,
            teacherStats = teacherStats,
            pendingAssignments = pending,
            doneUnsubmittedAssignments = done,
            submittedAssignments = submitted,
            overdueAssignments = overdue,
            upcomingExamsCount = upcomingExams.size,
            overallExamPrepPercent = examPrepPct,
            notes = filteredNotes,
            noteSearchQuery = query,
            subjects = subjects,
            message = message
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = AnalyticsUiState()
    )

    fun setRangeFilter(filter: AnalyticsRangeFilter) {
        _rangeFilter.value = filter
    }

    fun setNoteQuery(query: String) {
        _noteQuery.value = query
    }

    fun saveNote(id: String?, targetType: NoteTargetType, targetId: String, title: String, content: String) {
        viewModelScope.launch {
            repository.saveNote(id, targetType, targetId, title, content)
            _message.value = "Note saved"
        }
    }

    fun deleteNote(noteId: String) {
        viewModelScope.launch {
            repository.deleteNote(noteId)
            _message.value = "Note deleted"
        }
    }

    fun clearMessage() {
        _message.value = null
    }
}
