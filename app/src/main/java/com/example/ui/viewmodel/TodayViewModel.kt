package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.*
import com.example.data.repository.AcademicRepository
import com.example.data.work.WorkScheduler
import com.example.domain.engine.AssignmentMatchCandidate
import com.example.domain.engine.AssignmentVisibilityMatcher
import com.example.domain.model.AssignmentStatus
import com.example.domain.model.AttendanceStatus
import com.example.domain.model.ClassType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

data class TodayClassUiModel(
    val detail: ClassOccurrenceWithDetails,
    val linkedAssignments: List<AssignmentWithDetails>
)

data class TodayUiState(
    val isLoading: Boolean = true,
    val selectedDate: LocalDate = LocalDate.now(ZoneId.of("Asia/Kathmandu")),
    val profile: StudentProfileEntity? = null,
    val dayRecord: DayRecordEntity? = null,
    val classes: List<TodayClassUiModel> = emptyList(),
    val dueSoonAssignments: List<AssignmentWithDetails> = emptyList(),
    val upcomingExams: List<ExamWithDetails> = emptyList(),
    val subjects: List<SubjectEntity> = emptyList(),
    val activeTeachers: List<TeacherEntity> = emptyList(),
    val statusMessage: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TodayViewModel @Inject constructor(
    private val repository: AcademicRepository,
    private val workScheduler: WorkScheduler
) : ViewModel() {

    private val nepalZone = ZoneId.of("Asia/Kathmandu")
    private val _selectedDate = MutableStateFlow(LocalDate.now(nepalZone))
    private val _statusMessage = MutableStateFlow<String?>(null)

    init {
        viewModelScope.launch {
            repository.ensureSeeded()
            workScheduler.schedulePeriodicReminders()
        }
    }

    private val dateOccurrencesFlow = _selectedDate.flatMapLatest { date ->
        repository.observeOccurrencesForDate(date.toString())
    }

    private val dateRecordFlow = _selectedDate.flatMapLatest { date ->
        repository.observeDayRecord(date.toString())
    }

    val uiState: StateFlow<TodayUiState> = combine(
        _selectedDate,
        repository.observeStudentProfile(),
        dateRecordFlow,
        dateOccurrencesFlow,
        repository.observeAllAssignments(),
        repository.observeAllExams(),
        repository.observeSubjects(),
        repository.observeActiveTeachers(),
        _statusMessage
    ) { values ->
        val date = values[0] as LocalDate
        val profile = values[1] as StudentProfileEntity?
        val dayRecord = values[2] as DayRecordEntity?
        @Suppress("UNCHECKED_CAST")
        val occurrences = values[3] as List<ClassOccurrenceWithDetails>
        @Suppress("UNCHECKED_CAST")
        val allAssignments = values[4] as List<AssignmentWithDetails>
        @Suppress("UNCHECKED_CAST")
        val allExams = values[5] as List<ExamWithDetails>
        @Suppress("UNCHECKED_CAST")
        val subjects = values[6] as List<SubjectEntity>
        @Suppress("UNCHECKED_CAST")
        val teachers = values[7] as List<TeacherEntity>
        val message = values[8] as String?

        val assignmentMap = allAssignments.associateBy { it.assignment.id }
        val candidates = allAssignments.map {
            AssignmentMatchCandidate(
                id = it.assignment.id,
                subjectId = it.assignment.subjectId,
                teacherId = it.assignment.teacherId,
                status = it.assignment.status
            )
        }

        val classModels = occurrences.map { occDetail ->
            val occTeacherIds = occDetail.teachers.map { it.id }.toSet()
            val visibleIds = AssignmentVisibilityMatcher.filterForClassOccurrence(
                assignments = candidates,
                occurrenceSubjectId = occDetail.occurrence.subjectId,
                occurrenceTeacherIds = occTeacherIds
            ).map { it.id }
            TodayClassUiModel(
                detail = occDetail,
                linkedAssignments = visibleIds.mapNotNull { assignmentMap[it] }
            )
        }

        val dueWindowEnd = date.plusDays(3).toString()
        val dueSoon = allAssignments.filter {
            it.assignment.status != AssignmentStatus.SUBMITTED &&
                it.assignment.dueDate <= dueWindowEnd
        }

        val examWindowEnd = date.plusDays(7).toString()
        val upcomingExams = allExams.filter {
            it.exam.date >= date.toString() && it.exam.date <= examWindowEnd
        }

        TodayUiState(
            isLoading = false,
            selectedDate = date,
            profile = profile,
            dayRecord = dayRecord,
            classes = classModels,
            dueSoonAssignments = dueSoon,
            upcomingExams = upcomingExams,
            subjects = subjects,
            activeTeachers = teachers,
            statusMessage = message
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = TodayUiState()
    )

    fun selectDate(date: LocalDate) {
        _selectedDate.value = date
    }

    fun shiftDate(days: Long) {
        _selectedDate.value = _selectedDate.value.plusDays(days)
    }

    fun jumpToToday() {
        _selectedDate.value = LocalDate.now(nepalZone)
    }

    fun observeAttendanceHistory(occurrenceId: String): Flow<List<AttendanceHistoryEntity>> =
        repository.observeAttendanceHistory(occurrenceId)

    fun markAttendance(occurrenceId: String, status: AttendanceStatus, reason: String = "") {
        viewModelScope.launch {
            repository.markAttendance(occurrenceId, status, reason)
        }
    }

    fun setNoClassDay(isNoClass: Boolean, reason: String) {
        viewModelScope.launch {
            repository.setNoClassDay(_selectedDate.value, isNoClass, reason)
            _statusMessage.value = if (isNoClass) "Declared No-Class Day" else "Restored scheduled day"
        }
    }

    fun saveDailyRemark(remark: String) {
        viewModelScope.launch {
            repository.saveDailyRemark(_selectedDate.value, remark)
            _statusMessage.value = "Daily remark saved"
        }
    }

    fun setClassCancelled(occurrenceId: String, cancelled: Boolean, reason: String) {
        viewModelScope.launch {
            repository.setOccurrenceCancelled(occurrenceId, cancelled, reason)
            _statusMessage.value = if (cancelled) "Class cancelled" else "Class restored"
        }
    }

    fun updateOccurrenceNotes(occurrenceId: String, notes: String) {
        viewModelScope.launch {
            repository.updateOccurrenceNotes(occurrenceId, notes)
            _statusMessage.value = "Class note saved"
        }
    }

    fun saveOccurrence(
        occurrenceId: String?,
        subjectId: String,
        classType: ClassType,
        date: LocalDate,
        startTime: String,
        endTime: String,
        room: String,
        teacherIds: List<String>,
        isAdditional: Boolean,
        notes: String
    ) {
        viewModelScope.launch {
            repository.saveOccurrence(
                occurrenceId = occurrenceId,
                templateId = null,
                subjectId = subjectId,
                classType = classType,
                date = date,
                startTime = startTime,
                endTime = endTime,
                room = room,
                teacherIds = teacherIds,
                isAdditional = isAdditional,
                notes = notes
            )
            _statusMessage.value = if (occurrenceId == null) "Additional class added" else "Class updated"
        }
    }

    fun deleteOccurrence(occurrenceId: String) {
        viewModelScope.launch {
            repository.deleteOccurrence(occurrenceId)
            _statusMessage.value = "Class occurrence removed"
        }
    }

    fun updateAssignmentStatus(assignmentId: String, status: AssignmentStatus) {
        viewModelScope.launch {
            repository.updateAssignmentStatus(assignmentId, status)
        }
    }

    fun clearMessage() {
        _statusMessage.value = null
    }
}
