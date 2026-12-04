package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.StudentProfileEntity
import com.example.data.local.SubjectEntity
import com.example.data.local.TeacherEntity
import com.example.data.remote.onGoogleSignInClicked
import com.example.data.remote.signOutFromGoogle
import com.example.domain.model.TeacherRoleType
import com.example.ui.components.ScrollableDialogContent
import com.example.ui.viewmodel.SettingsViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val credentialManager = remember { CredentialManager.create(context) }

    var isSigningIn by remember { mutableStateOf(false) }
    var showProfileDialog by remember { mutableStateOf(false) }
    var showSubjectsDialog by remember { mutableStateOf(false) }
    var showTeachersDialog by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.showMessage(
            if (granted) "Notification permission granted"
            else "Notifications disabled by system permission"
        )
    }

    val jsonExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val json = viewModel.buildJsonBackup()
                    context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(json) }
                }.onSuccess {
                    viewModel.showMessage("Full JSON backup exported")
                }.onFailure {
                    viewModel.showMessage("Export failed: ${it.localizedMessage}")
                }
            }
        }
    }

    val jsonImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val raw = runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }.getOrNull()
                if (!raw.isNullOrBlank()) {
                    viewModel.restoreFromJson(raw)
                }
            }
        }
    }

    val attendanceCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val csv = viewModel.buildAttendanceCsv()
                    context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(csv) }
                }.onSuccess {
                    viewModel.showMessage("Attendance CSV exported")
                }.onFailure {
                    viewModel.showMessage("CSV export failed: ${it.localizedMessage}")
                }
            }
        }
    }

    val assignmentsCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val csv = viewModel.buildAssignmentsCsv()
                    context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(csv) }
                }.onSuccess {
                    viewModel.showMessage("Assignments CSV exported")
                }.onFailure {
                    viewModel.showMessage("CSV export failed: ${it.localizedMessage}")
                }
            }
        }
    }

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Settings, Directory & Sync", style = MaterialTheme.typography.titleLarge) }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Academic Profile & Target
            item {
                val profile = state.profile
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Academic Profile", style = MaterialTheme.typography.titleMedium)
                        if (profile != null) {
                            Text(profile.program, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "Batch ${profile.batch} • Section ${profile.section} • Group ${profile.groupName}",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                "Semester: ${profile.semesterStartDate} to ${profile.semesterEndDate} (${profile.timezoneId})",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "Attendance Target: ${profile.attendanceTargetPercent.toInt()}%",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        OutlinedButton(
                            onClick = { showProfileDialog = true },
                            modifier = Modifier.testTag("edit_profile_button")
                        ) {
                            Text("Edit Profile & Target %")
                        }
                    }
                }
            }

            // Subjects & Teachers Directory
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Subjects & Teachers", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${state.subjects.size} subjects • ${state.teachers.count { !it.isArchived }} active teachers (${state.teachers.count { it.isArchived }} archived)",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { showSubjectsDialog = true },
                                modifier = Modifier.weight(1f).testTag("manage_subjects_button")
                            ) { Text("Subjects") }
                            OutlinedButton(
                                onClick = { showTeachersDialog = true },
                                modifier = Modifier.weight(1f).testTag("manage_teachers_button")
                            ) { Text("Teachers") }
                        }
                    }
                }
            }

            // Reminders & Notifications
            item {
                val rem = state.reminderSettings
                var classMin by remember(rem.classLeadMinutes) { mutableStateOf(rem.classLeadMinutes.toString()) }
                var asgHours by remember(rem.assignmentLeadHours) { mutableStateOf(rem.assignmentLeadHours.toString()) }
                var examDays by remember(rem.examLeadDays) { mutableStateOf(rem.examLeadDays.toString()) }

                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("WorkManager Reminders", style = MaterialTheme.typography.titleMedium)
                            Switch(
                                checked = rem.remindersEnabled,
                                onCheckedChange = { enabled ->
                                    if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        val granted = ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.POST_NOTIFICATIONS
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (!granted) {
                                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                    }
                                    viewModel.updateReminderSettings(rem.copy(remindersEnabled = enabled))
                                }
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = classMin,
                                onValueChange = { classMin = it },
                                label = { Text("Class (min)") },
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = asgHours,
                                onValueChange = { asgHours = it },
                                label = { Text("Task (hrs)") },
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = examDays,
                                onValueChange = { examDays = it },
                                label = { Text("Exam (days)") },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    viewModel.updateReminderSettings(
                                        rem.copy(
                                            classLeadMinutes = classMin.toIntOrNull() ?: 15,
                                            assignmentLeadHours = asgHours.toIntOrNull() ?: 24,
                                            examLeadDays = examDays.toIntOrNull() ?: 3
                                        )
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text("Save Lead Times") }
                            OutlinedButton(
                                onClick = { viewModel.testReminderCheckNow() },
                                modifier = Modifier.weight(1f)
                            ) { Text("Check Now") }
                        }
                    }
                }
            }

            // Local Backup & CSV Exports
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Offline Backup & CSV Export", style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { jsonExportLauncher.launch("bei_class_register_backup.json") },
                                modifier = Modifier.weight(1f).testTag("export_json_button")
                            ) { Text("Export JSON") }
                            OutlinedButton(
                                onClick = { jsonImportLauncher.launch(arrayOf("application/json", "*/*")) },
                                modifier = Modifier.weight(1f).testTag("import_json_button")
                            ) { Text("Restore JSON") }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { attendanceCsvLauncher.launch("bei_attendance.csv") },
                                modifier = Modifier.weight(1f)
                            ) { Text("Attendance CSV") }
                            OutlinedButton(
                                onClick = { assignmentsCsvLauncher.launch("bei_assignments.csv") },
                                modifier = Modifier.weight(1f)
                            ) { Text("Assignments CSV") }
                        }
                    }
                }
            }

            // Optional Cloud Sync (Google Sign-In + Firestore)
            item {
                val user = state.currentUser
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Optional Firestore Cloud Sync", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Offline Room storage always works without an account. Sign in with Google only if you want multi-device backup sync.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (user == null) {
                            Button(
                                enabled = !isSigningIn,
                                onClick = {
                                    isSigningIn = true
                                    onGoogleSignInClicked(
                                        context = context,
                                        credentialManager = credentialManager,
                                        scope = scope,
                                        onAuthSuccess = {
                                            isSigningIn = false
                                            viewModel.onGoogleSignedIn()
                                        },
                                        onAuthError = { err ->
                                            isSigningIn = false
                                            viewModel.showMessage(err)
                                        },
                                        onAuthCancelled = {
                                            isSigningIn = false
                                        }
                                    )
                                },
                                modifier = Modifier.fillMaxWidth().testTag("google_sign_in_button")
                            ) {
                                if (isSigningIn) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Text("Sign in with Google")
                                }
                            }
                        } else {
                            Text("Signed in: ${user.email ?: user.uid}", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "Status: ${state.cloudSyncSettings.lastSyncStatus}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Automatic Background Sync", style = MaterialTheme.typography.bodyMedium)
                                Switch(
                                    checked = state.cloudSyncSettings.autoSyncEnabled,
                                    onCheckedChange = { viewModel.setAutoSyncEnabled(it) }
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    enabled = !state.isSyncing,
                                    onClick = { viewModel.syncNow() },
                                    modifier = Modifier.weight(1f).testTag("sync_now_button")
                                ) {
                                    Text(if (state.isSyncing) "Syncing..." else "Sync Now")
                                }
                                OutlinedButton(
                                    onClick = {
                                        signOutFromGoogle(credentialManager, scope) {
                                            viewModel.showMessage("Signed out (local offline data preserved)")
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) { Text("Sign Out") }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showProfileDialog && state.profile != null) {
        ProfileEditorDialog(
            profile = state.profile!!,
            onSave = { updated ->
                viewModel.updateProfile(updated)
                showProfileDialog = false
            },
            onDismiss = { showProfileDialog = false }
        )
    }

    if (showSubjectsDialog) {
        SubjectsDirectoryDialog(
            subjects = state.subjects,
            onSaveSubject = { id, code, name, shortName, hasLec, hasLab ->
                viewModel.saveSubject(id, code, name, shortName, hasLec, hasLab, "")
            },
            onDismiss = { showSubjectsDialog = false }
        )
    }

    if (showTeachersDialog) {
        TeachersDirectoryDialog(
            teachers = state.teachers,
            subjects = state.subjects,
            onSaveTeacher = { id, name, aliases, note, links ->
                viewModel.saveTeacher(id, name, aliases, note, links)
            },
            onToggleArchived = { viewModel.toggleTeacherArchived(it) },
            onDismiss = { showTeachersDialog = false }
        )
    }
}

@Composable
private fun ProfileEditorDialog(
    profile: StudentProfileEntity,
    onSave: (StudentProfileEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var program by remember { mutableStateOf(profile.program) }
    var batch by remember { mutableStateOf(profile.batch) }
    var section by remember { mutableStateOf(profile.section) }
    var groupName by remember { mutableStateOf(profile.groupName) }
    var startDate by remember { mutableStateOf(profile.semesterStartDate) }
    var endDate by remember { mutableStateOf(profile.semesterEndDate) }
    var target by remember { mutableStateOf(profile.attendanceTargetPercent.toInt().toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Academic Profile") },
        text = {
            ScrollableDialogContent {
                OutlinedTextField(value = program, onValueChange = { program = it }, label = { Text("Program") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = batch, onValueChange = { batch = it }, label = { Text("Batch") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = section, onValueChange = { section = it }, label = { Text("Section") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = groupName, onValueChange = { groupName = it }, label = { Text("Group") }, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = startDate, onValueChange = { startDate = it }, label = { Text("Start Date") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = endDate, onValueChange = { endDate = it }, label = { Text("End Date") }, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(
                    value = target,
                    onValueChange = { target = it },
                    label = { Text("Attendance Target % (1–100)") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val pct = (target.toDoubleOrNull() ?: 75.0).coerceIn(1.0, 100.0)
                    onSave(
                        profile.copy(
                            program = program,
                            batch = batch,
                            section = section,
                            groupName = groupName,
                            semesterStartDate = startDate,
                            semesterEndDate = endDate,
                            attendanceTargetPercent = pct
                        )
                    )
                }
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun SubjectsDirectoryDialog(
    subjects: List<SubjectEntity>,
    onSaveSubject: (String?, String, String, String, Boolean, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var code by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var shortName by remember { mutableStateOf("") }
    var hasLecture by remember { mutableStateOf(true) }
    var hasLab by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Subjects Directory") },
        text = {
            ScrollableDialogContent {
                subjects.forEach { subj ->
                    Text("${subj.name} (${subj.code})", style = MaterialTheme.typography.bodyMedium)
                }
                HorizontalDivider()
                Text("Add New Subject", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("Code") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Subject Name") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = shortName, onValueChange = { shortName = it }, label = { Text("Short Name") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = hasLecture, onClick = { hasLecture = !hasLecture }, label = { Text("Lecture") })
                    FilterChip(selected = hasLab, onClick = { hasLab = !hasLab }, label = { Text("Lab") })
                }
                Button(
                    enabled = name.isNotBlank(),
                    onClick = {
                        onSaveSubject(null, code, name, shortName, hasLecture, hasLab)
                        code = ""
                        name = ""
                        shortName = ""
                    }
                ) { Text("Add Subject") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
private fun TeachersDirectoryDialog(
    teachers: List<TeacherEntity>,
    subjects: List<SubjectEntity>,
    onSaveTeacher: (String?, String, String, String, List<Pair<String, TeacherRoleType>>) -> Unit,
    onToggleArchived: (TeacherEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var aliases by remember { mutableStateOf("") }
    var sourceNote by remember { mutableStateOf("") }
    var editingId by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Teachers & Preserved Aliases") },
        text = {
            ScrollableDialogContent {
                teachers.forEach { t ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                t.canonicalName + if (t.isArchived) " (Archived)" else "",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            if (t.aliases.isNotBlank() && t.aliases != t.canonicalName) {
                                Text("Aliases: ${t.aliases}", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        TextButton(onClick = {
                            editingId = t.id
                            name = t.canonicalName
                            aliases = t.aliases
                            sourceNote = t.sourceNote
                        }) { Text("Edit") }
                        TextButton(onClick = { onToggleArchived(t) }) {
                            Text(if (t.isArchived) "Restore" else "Archive")
                        }
                    }
                }
                HorizontalDivider()
                Text(if (editingId == null) "Add Teacher" else "Edit Teacher", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Canonical Name") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = aliases, onValueChange = { aliases = it }, label = { Text("Aliases (comma separated)") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = sourceNote, onValueChange = { sourceNote = it }, label = { Text("Source Note") }, modifier = Modifier.fillMaxWidth())
                Button(
                    enabled = name.isNotBlank(),
                    onClick = {
                        val defaultLinks = subjects.firstOrNull()?.let { listOf(it.id to TeacherRoleType.LECTURE) }.orEmpty()
                        onSaveTeacher(editingId, name, aliases, sourceNote, if (editingId == null) defaultLinks else emptyList())
                        editingId = null
                        name = ""
                        aliases = ""
                        sourceNote = ""
                    }
                ) { Text(if (editingId == null) "Add Teacher" else "Save Teacher") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
