package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.*
import com.example.data.repository.AcademicRepository
import com.example.domain.model.AssignmentPriority
import com.example.domain.model.AssignmentStatus
import com.example.domain.model.ExamType
import com.example.domain.model.TopicStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

enum class AssignmentSortOrder(val label: String) {
    DUE_DATE("Deadline"),
    PRIORITY("Priority"),
    STATUS("Status")
}

data class TasksExamsUiState(
    val assignments: List<AssignmentWithDetails> = emptyList(),
    val exams: List<ExamWithDetails> = emptyList(),
    val subjects: List<SubjectEntity> = emptyList(),
    val teachers: List<TeacherEntity> = emptyList(),
    val selectedSubjectFilter: String? = null,
    val selectedTeacherFilter: String? = null,
    val selectedStatusFilter: AssignmentStatus? = null,
    val showOverdueOnly: Boolean = false,
    val sortOrder: AssignmentSortOrder = AssignmentSortOrder.DUE_DATE,
    val todayDate: String = LocalDate.now(ZoneId.of("Asia/Kathmandu")).toString(),
    val message: String? = null
)

@HiltViewModel
class TasksExamsViewModel @Inject constructor(
    private val repository: AcademicRepository
) : ViewModel() {

    private val nepalZone = ZoneId.of("Asia/Kathmandu")
    private val _subjectFilter = MutableStateFlow<String?>(null)
    private val _teacherFilter = MutableStateFlow<String?>(null)
    private val _statusFilter = MutableStateFlow<AssignmentStatus?>(null)
    private val _overdueOnly = MutableStateFlow(false)
    private val _sortOrder = MutableStateFlow(AssignmentSortOrder.DUE_DATE)
    private val _message = MutableStateFlow<String?>(null)

    val uiState: StateFlow<TasksExamsUiState> = combine(
        repository.observeAllAssignments(),
        repository.observeAllExams(),
        repository.observeSubjects(),
        repository.observeActiveTeachers(),
        _subjectFilter,
        _teacherFilter,
        _statusFilter,
        _overdueOnly,
        _sortOrder,
        _message
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val allAssignments = values[0] as List<AssignmentWithDetails>
        @Suppress("UNCHECKED_CAST")
        val allExams = values[1] as List<ExamWithDetails>
        @Suppress("UNCHECKED_CAST")
        val subjects = values[2] as List<SubjectEntity>
        @Suppress("UNCHECKED_CAST")
        val teachers = values[3] as List<TeacherEntity>
        val subjFilter = values[4] as String?
        val teachFilter = values[5] as String?
        val statusFilter = values[6] as AssignmentStatus?
        val overdueOnly = values[7] as Boolean
        val sort = values[8] as AssignmentSortOrder
        val message = values[9] as String?
        val todayStr = LocalDate.now(nepalZone).toString()

        val filtered = allAssignments.filter { item ->
            val a = item.assignment
            (subjFilter == null || a.subjectId == subjFilter) &&
                (teachFilter == null || a.teacherId == teachFilter) &&
                (statusFilter == null || a.status == statusFilter) &&
                (!overdueOnly || (a.status != AssignmentStatus.SUBMITTED && a.dueDate < todayStr))
        }.let { list ->
            when (sort) {
                AssignmentSortOrder.DUE_DATE -> list.sortedWith(compareBy({ it.assignment.dueDate }, { -it.assignment.priority.weight }))
                AssignmentSortOrder.PRIORITY -> list.sortedWith(compareBy({ -it.assignment.priority.weight }, { it.assignment.dueDate }))
                AssignmentSortOrder.STATUS -> list.sortedWith(compareBy({ it.assignment.status.ordinal }, { it.assignment.dueDate }))
            }
        }

        TasksExamsUiState(
            assignments = filtered,
            exams = allExams,
            subjects = subjects,
            teachers = teachers,
            selectedSubjectFilter = subjFilter,
            selectedTeacherFilter = teachFilter,
            selectedStatusFilter = statusFilter,
            showOverdueOnly = overdueOnly,
            sortOrder = sort,
            todayDate = todayStr,
            message = message
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = TasksExamsUiState()
    )

    fun setSubjectFilter(subjectId: String?) { _subjectFilter.value = subjectId }
    fun setTeacherFilter(teacherId: String?) { _teacherFilter.value = teacherId }
    fun setStatusFilter(status: AssignmentStatus?) { _statusFilter.value = status }
    fun setOverdueOnly(overdue: Boolean) { _overdueOnly.value = overdue }
    fun setSortOrder(order: AssignmentSortOrder) { _sortOrder.value = order }

    fun saveAssignment(
        id: String?,
        title: String,
        subjectId: String,
        teacherId: String?,
        description: String,
        assignedDate: LocalDate,
        dueDate: LocalDate,
        priority: AssignmentPriority,
        remarks: String
    ) {
        viewModelScope.launch {
            repository.saveAssignment(
                id = id,
                title = title,
                subjectId = subjectId,
                teacherId = teacherId,
                description = description,
                assignedDate = assignedDate,
                dueDate = dueDate,
                priority = priority,
                remarks = remarks
            )
            _message.value = if (id == null) "Assignment added" else "Assignment updated"
        }
    }

    fun setAssignmentStatus(assignmentId: String, newStatus: AssignmentStatus) {
        viewModelScope.launch {
            repository.updateAssignmentStatus(assignmentId, newStatus)
        }
    }

    fun deleteAssignment(assignmentId: String) {
        viewModelScope.launch {
            val deleted = repository.deleteAssignmentIfAllowed(assignmentId)
            _message.value = if (deleted) {
                "Assignment deleted"
            } else {
                "Submitted assignments are preserved and cannot be deleted"
            }
        }
    }

    fun saveExam(
        id: String?,
        title: String,
        type: ExamType,
        subjectId: String,
        teacherId: String?,
        date: LocalDate,
        time: String,
        venue: String,
        syllabus: String,
        remarks: String
    ) {
        viewModelScope.launch {
            repository.saveExam(id, title, type, subjectId, teacherId, date, time, venue, syllabus, remarks)
            _message.value = if (id == null) "Exam scheduled" else "Exam updated"
        }
    }

    fun deleteExam(examId: String) {
        viewModelScope.launch {
            repository.deleteExam(examId)
            _message.value = "Exam removed"
        }
    }

    fun saveExamTopic(id: String?, examId: String, title: String, status: TopicStatus, notes: String) {
        viewModelScope.launch {
            repository.saveExamTopic(id, examId, title, status, notes)
        }
    }

    fun deleteExamTopic(topicId: String) {
        viewModelScope.launch {
            repository.deleteExamTopic(topicId)
        }
    }

    fun clearMessage() {
        _message.value = null
    }
}
