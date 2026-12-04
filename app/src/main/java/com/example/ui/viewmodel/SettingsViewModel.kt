package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.backup.BackupAndExportManager
import com.example.data.local.*
import com.example.data.preferences.CloudSyncSettings
import com.example.data.preferences.ReminderSettings
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.remote.FirestoreSyncManager
import com.example.data.remote.authStateFlow
import com.example.data.repository.AcademicRepository
import com.example.data.work.WorkScheduler
import com.example.domain.model.TeacherRoleType
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val profile: StudentProfileEntity? = null,
    val subjects: List<SubjectEntity> = emptyList(),
    val teachers: List<TeacherEntity> = emptyList(),
    val reminderSettings: ReminderSettings = ReminderSettings(),
    val cloudSyncSettings: CloudSyncSettings = CloudSyncSettings(),
    val currentUser: FirebaseUser? = null,
    val isSyncing: Boolean = false,
    val message: String? = null
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repository: AcademicRepository,
    private val prefs: UserPreferencesRepository,
    private val backupManager: BackupAndExportManager,
    private val syncManager: FirestoreSyncManager,
    private val workScheduler: WorkScheduler,
    private val auth: FirebaseAuth
) : ViewModel() {

    private val _isSyncing = MutableStateFlow(false)
    private val _message = MutableStateFlow<String?>(null)

    val uiState: StateFlow<SettingsUiState> = combine(
        repository.observeStudentProfile(),
        repository.observeSubjects(),
        repository.observeAllTeachers(),
        prefs.reminderSettings,
        prefs.cloudSyncSettings,
        auth.authStateFlow(),
        _isSyncing,
        _message
    ) { values ->
        SettingsUiState(
            profile = values[0] as StudentProfileEntity?,
            subjects = values[1] as List<SubjectEntity>,
            teachers = values[2] as List<TeacherEntity>,
            reminderSettings = values[3] as ReminderSettings,
            cloudSyncSettings = values[4] as CloudSyncSettings,
            currentUser = values[5] as FirebaseUser?,
            isSyncing = values[6] as Boolean,
            message = values[7] as String?
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = SettingsUiState(currentUser = auth.currentUser)
    )

    fun updateProfile(profile: StudentProfileEntity) {
        viewModelScope.launch {
            repository.updateStudentProfile(profile)
            _message.value = "Academic profile updated"
        }
    }

    fun updateAttendanceTarget(targetPercent: Double) {
        viewModelScope.launch {
            repository.updateAttendanceTarget(targetPercent)
            _message.value = "Attendance target updated to ${targetPercent.toInt()}%"
        }
    }

    fun saveSubject(id: String?, code: String, name: String, shortName: String, hasLecture: Boolean, hasLab: Boolean, notes: String) {
        viewModelScope.launch {
            repository.saveSubject(id, code, name, shortName, hasLecture, hasLab, notes)
            _message.value = "Subject saved"
        }
    }

    fun saveTeacher(
        id: String?,
        canonicalName: String,
        aliases: String,
        sourceNote: String,
        subjectLinks: List<Pair<String, TeacherRoleType>>
    ) {
        viewModelScope.launch {
            repository.saveTeacher(id, canonicalName, aliases, sourceNote, subjectLinks)
            _message.value = "Teacher saved"
        }
    }

    fun toggleTeacherArchived(teacher: TeacherEntity) {
        viewModelScope.launch {
            repository.setTeacherArchived(teacher, !teacher.isArchived)
        }
    }

    fun updateReminderSettings(settings: ReminderSettings) {
        viewModelScope.launch {
            prefs.updateReminderSettings(settings)
            workScheduler.schedulePeriodicReminders()
            _message.value = "Reminder settings updated"
        }
    }

    fun testReminderCheckNow() {
        workScheduler.triggerImmediateReminderCheck()
        _message.value = "Checking upcoming classes, assignments, and exams"
    }

    suspend fun buildJsonBackup(): String = backupManager.exportFullJson()
    suspend fun buildAttendanceCsv(): String = backupManager.exportAttendanceCsv()
    suspend fun buildAssignmentsCsv(): String = backupManager.exportAssignmentsCsv()

    fun restoreFromJson(rawJson: String) {
        viewModelScope.launch {
            val result = backupManager.importFullJson(rawJson)
            _message.value = result.fold(
                onSuccess = { count -> "Restored backup ($count records)" },
                onFailure = { err -> "Restore failed: ${err.localizedMessage ?: "Invalid JSON"}" }
            )
        }
    }

    fun syncNow() {
        viewModelScope.launch {
            _isSyncing.value = true
            val result = syncManager.syncAll()
            _isSyncing.value = false
            _message.value = result.fold(
                onSuccess = { it.message },
                onFailure = { "Sync failed: ${it.localizedMessage ?: "Check connection"}" }
            )
        }
    }

    fun setAutoSyncEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setAutoSyncEnabled(enabled)
            workScheduler.schedulePeriodicCloudSync(enabled && auth.currentUser != null)
        }
    }

    fun onGoogleSignedIn() {
        viewModelScope.launch {
            workScheduler.schedulePeriodicCloudSync(uiState.value.cloudSyncSettings.autoSyncEnabled)
            syncNow()
        }
    }

    fun showMessage(msg: String) {
        _message.value = msg
    }

    fun clearMessage() {
        _message.value = null
    }
}
