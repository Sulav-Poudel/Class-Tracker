package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.*
import com.example.data.repository.AcademicRepository
import com.example.domain.engine.IcsImportMatch
import com.example.domain.model.ClassType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

data class TimetableUiState(
    val selectedDayOfWeek: DayOfWeek = DayOfWeek.MONDAY,
    val templates: List<ClassTemplateWithDetails> = emptyList(),
    val subjects: List<SubjectEntity> = emptyList(),
    val activeTeachers: List<TeacherEntity> = emptyList(),
    val profile: StudentProfileEntity? = null,
    val icsPreviewMatches: List<IcsImportMatch>? = null,
    val message: String? = null
)

@HiltViewModel
class TimetableViewModel @Inject constructor(
    private val repository: AcademicRepository
) : ViewModel() {

    private val nepalZone = ZoneId.of("Asia/Kathmandu")
    private val _selectedDay = MutableStateFlow(
        LocalDate.now(nepalZone).dayOfWeek
    )
    private val _icsPreview = MutableStateFlow<List<IcsImportMatch>?>(null)
    private val _message = MutableStateFlow<String?>(null)

    val uiState: StateFlow<TimetableUiState> = combine(
        _selectedDay,
        repository.observeActiveTemplates(),
        repository.observeSubjects(),
        repository.observeActiveTeachers(),
        repository.observeStudentProfile(),
        _icsPreview,
        _message
    ) { values ->
        val day = values[0] as DayOfWeek
        @Suppress("UNCHECKED_CAST")
        val templates = values[1] as List<ClassTemplateWithDetails>
        @Suppress("UNCHECKED_CAST")
        val subjects = values[2] as List<SubjectEntity>
        @Suppress("UNCHECKED_CAST")
        val teachers = values[3] as List<TeacherEntity>
        val profile = values[4] as StudentProfileEntity?
        @Suppress("UNCHECKED_CAST")
        val icsPreview = values[5] as List<IcsImportMatch>?
        val message = values[6] as String?

        TimetableUiState(
            selectedDayOfWeek = day,
            templates = templates,
            subjects = subjects,
            activeTeachers = teachers,
            profile = profile,
            icsPreviewMatches = icsPreview,
            message = message
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = TimetableUiState()
    )

    fun selectDay(dayOfWeek: DayOfWeek) {
        _selectedDay.value = dayOfWeek
    }

    fun saveRecurringTemplate(
        templateId: String?,
        subjectId: String,
        classType: ClassType,
        dayOfWeek: DayOfWeek,
        startTime: String,
        endTime: String,
        room: String,
        applyFromDate: LocalDate,
        teacherIds: List<String>,
        notes: String
    ) {
        viewModelScope.launch {
            val profile = uiState.value.profile
            val semStart = runCatching { LocalDate.parse(profile?.semesterStartDate ?: SeedDataInitializer.SEMESTER_START_STR) }
                .getOrDefault(SeedDataInitializer.SEMESTER_START)
            val semEnd = runCatching { LocalDate.parse(profile?.semesterEndDate ?: SeedDataInitializer.SEMESTER_END_STR) }
                .getOrDefault(SeedDataInitializer.SEMESTER_END)
            repository.saveRecurringTemplate(
                templateId = templateId,
                subjectId = subjectId,
                classType = classType,
                dayOfWeek = dayOfWeek,
                startTime = startTime,
                endTime = endTime,
                room = room,
                effectiveStartDate = semStart,
                effectiveEndDate = semEnd,
                applyChangesFromDate = applyFromDate,
                teacherIds = teacherIds,
                notes = notes
            )
            _message.value = "Routine updated from $applyFromDate (past records preserved)"
        }
    }

    fun deleteTemplateFutureOnly(templateId: String, fromDate: LocalDate) {
        viewModelScope.launch {
            repository.deleteRecurringTemplateFutureOnly(templateId, fromDate)
            _message.value = "Removed future classes from $fromDate onward"
        }
    }

    fun previewIcs(icsContent: String) {
        viewModelScope.launch {
            val matches = repository.previewIcsImport(icsContent)
            _icsPreview.value = matches
            if (matches.isEmpty()) {
                _message.value = "No VEVENT entries found in ICS file"
            }
        }
    }

    fun confirmImportIcs(icsContent: String, updateMatched: Boolean) {
        viewModelScope.launch {
            val count = repository.importIcsRoutine(icsContent, updateMatched)
            _icsPreview.value = null
            _message.value = "Processed $count routine event(s) with deduplication"
        }
    }

    fun dismissIcsPreview() {
        _icsPreview.value = null
    }

    fun clearMessage() {
        _message.value = null
    }
}
