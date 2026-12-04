package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.ClassTemplateWithDetails
import com.example.data.local.SubjectEntity
import com.example.data.local.TeacherEntity
import com.example.domain.model.ClassType
import com.example.ui.components.ScrollableDialogContent
import com.example.ui.components.SubjectDropdownField
import com.example.ui.components.TeacherMultiSelectSection
import com.example.ui.viewmodel.TimetableViewModel
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimetableScreen(
    viewModel: TimetableViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    var showTemplateDialog by remember { mutableStateOf(false) }
    var editingTemplate by remember { mutableStateOf<ClassTemplateWithDetails?>(null) }
    var pendingIcsText by remember { mutableStateOf<String?>(null) }

    val icsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val content = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
            if (!content.isNullOrBlank()) {
                pendingIcsText = content
                viewModel.previewIcs(content)
            }
        }
    }

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    val dayTemplates = remember(state.templates, state.selectedDayOfWeek) {
        state.templates
            .filter { DayOfWeek.of(it.template.dayOfWeek) == state.selectedDayOfWeek }
            .sortedBy { it.template.startTime }
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Weekly Routine", style = MaterialTheme.typography.titleLarge)
                        state.profile?.let {
                            Text(
                                "${it.semesterStartDate} to ${it.semesterEndDate} (16 Weeks)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    TextButton(
                        onClick = { icsLauncher.launch(arrayOf("text/calendar", "text/plain", "*/*")) },
                        modifier = Modifier.testTag("import_ics_button")
                    ) {
                        Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Import ICS")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingTemplate = null
                    showTemplateDialog = true
                },
                modifier = Modifier.testTag("add_recurring_class_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add recurring class")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            ScrollableTabRow(
                selectedTabIndex = state.selectedDayOfWeek.value - 1,
                edgePadding = 12.dp
            ) {
                DayOfWeek.entries.forEach { day ->
                    Tab(
                        selected = state.selectedDayOfWeek == day,
                        onClick = { viewModel.selectDay(day) },
                        text = { Text(day.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)) },
                        modifier = Modifier.testTag("timetable_day_${day.name.lowercase()}")
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (dayTemplates.isEmpty()) {
                    item {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("No recurring classes on ${state.selectedDayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)}")
                                Text(
                                    "Tap + to add a recurring weekly class, or add a one-time class on Today.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(dayTemplates, key = { it.template.id }) { item ->
                        TemplateCard(
                            item = item,
                            onEdit = {
                                editingTemplate = item
                                showTemplateDialog = true
                            },
                            onDeleteFuture = {
                                val today = LocalDate.now(ZoneId.of("Asia/Kathmandu"))
                                viewModel.deleteTemplateFutureOnly(item.template.id, today)
                            }
                        )
                    }
                }
            }
        }
    }

    if (showTemplateDialog) {
        RecurringTemplateDialog(
            existing = editingTemplate,
            defaultDay = state.selectedDayOfWeek,
            subjects = state.subjects,
            teachers = state.activeTeachers,
            onSave = { subjId, type, day, start, end, room, applyFrom, teacherIds, notes ->
                viewModel.saveRecurringTemplate(
                    templateId = editingTemplate?.template?.id,
                    subjectId = subjId,
                    classType = type,
                    dayOfWeek = day,
                    startTime = start,
                    endTime = end,
                    room = room,
                    applyFromDate = applyFrom,
                    teacherIds = teacherIds,
                    notes = notes
                )
                showTemplateDialog = false
                editingTemplate = null
            },
            onDismiss = {
                showTemplateDialog = false
                editingTemplate = null
            }
        )
    }

    val preview = state.icsPreviewMatches
    if (preview != null && pendingIcsText != null) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissIcsPreview() },
            title = { Text("ICS Routine Import Preview") },
            text = {
                ScrollableDialogContent {
                    Text("${preview.size} event(s) detected. Matched slots are deduplicated automatically:")
                    preview.forEach { match ->
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    "${match.event.dayOfWeek.name.take(3)} ${match.event.startTime}–${match.event.endTime} • ${match.event.summary}",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    if (match.matchedTemplateId != null) {
                                        "Matched existing class (no duplicate created)"
                                    } else {
                                        "New class slot will be added"
                                    },
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                if (!match.discrepancyNote.isNullOrBlank()) {
                                    Text(
                                        "Discrepancy preserved: ${match.discrepancyNote}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.tertiary
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { viewModel.confirmImportIcs(pendingIcsText!!, updateMatched = true) }) {
                    Text("Import & Deduplicate")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissIcsPreview() }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun TemplateCard(
    item: ClassTemplateWithDetails,
    onEdit: () -> Unit,
    onDeleteFuture: () -> Unit
) {
    val tpl = item.template
    val teachersLabel = item.teachers.joinToString(", ") { t ->
        if (t.aliases.isNotBlank() && t.aliases != t.canonicalName) "${t.canonicalName} (${t.aliases})"
        else t.canonicalName
    }.ifBlank { "No teacher" }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "${tpl.startTime} – ${tpl.endTime}  •  Room ${tpl.room}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Row {
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit recurring class")
                    }
                    IconButton(onClick = onDeleteFuture) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete future classes")
                    }
                }
            }
            Text(
                "${item.subject.name} (${tpl.classType.label})",
                style = MaterialTheme.typography.titleMedium
            )
            Text(teachersLabel, style = MaterialTheme.typography.bodyMedium)
            if (tpl.sourceOrigin.isNotBlank()) {
                Text(
                    "Source: ${tpl.sourceOrigin}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecurringTemplateDialog(
    existing: ClassTemplateWithDetails?,
    defaultDay: DayOfWeek,
    subjects: List<SubjectEntity>,
    teachers: List<TeacherEntity>,
    onSave: (String, ClassType, DayOfWeek, String, String, String, LocalDate, List<String>, String) -> Unit,
    onDismiss: () -> Unit
) {
    var subjectId by remember { mutableStateOf(existing?.template?.subjectId ?: subjects.firstOrNull()?.id.orEmpty()) }
    var classType by remember { mutableStateOf(existing?.template?.classType ?: ClassType.LECTURE) }
    var dayOfWeek by remember { mutableStateOf(existing?.let { DayOfWeek.of(it.template.dayOfWeek) } ?: defaultDay) }
    var startTime by remember { mutableStateOf(existing?.template?.startTime ?: "09:15") }
    var endTime by remember { mutableStateOf(existing?.template?.endTime ?: "10:45") }
    var room by remember { mutableStateOf(existing?.template?.room ?: "E-303") }
    var applyFromStr by remember {
        mutableStateOf(LocalDate.now(ZoneId.of("Asia/Kathmandu")).toString())
    }
    var selectedTeacherIds by remember { mutableStateOf(existing?.teachers?.map { it.id }?.toSet() ?: emptySet()) }
    var notes by remember { mutableStateOf(existing?.template?.notes.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Recurring Class" else "Edit Recurring Routine") },
        text = {
            ScrollableDialogContent {
                SubjectDropdownField(
                    subjects = subjects,
                    selectedSubjectId = subjectId,
                    onSelect = { subjectId = it.id }
                )
                Text("Day of Week", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DayOfWeek.entries.forEach { d ->
                        FilterChip(
                            selected = dayOfWeek == d,
                            onClick = { dayOfWeek = d },
                            label = { Text(d.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)) }
                        )
                    }
                }
                Text("Class Type", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ClassType.entries.forEach { t ->
                        FilterChip(
                            selected = classType == t,
                            onClick = { classType = t },
                            label = { Text(t.label) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = startTime,
                        onValueChange = { startTime = it },
                        label = { Text("Start (HH:mm)") },
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = endTime,
                        onValueChange = { endTime = it },
                        label = { Text("End (HH:mm)") },
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = room,
                    onValueChange = { room = it },
                    label = { Text("Classroom") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = applyFromStr,
                    onValueChange = { applyFromStr = it },
                    label = { Text("Apply From Date (YYYY-MM-DD)") },
                    supportingText = { Text("Preserves attendance marked before this date") },
                    modifier = Modifier.fillMaxWidth()
                )
                TeacherMultiSelectSection(
                    teachers = teachers,
                    selectedTeacherIds = selectedTeacherIds,
                    onToggleTeacher = { tid ->
                        selectedTeacherIds = if (tid in selectedTeacherIds) selectedTeacherIds - tid else selectedTeacherIds + tid
                    }
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Routine Notes") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            val applyDate = runCatching { LocalDate.parse(applyFromStr.trim()) }.getOrNull()
            Button(
                enabled = subjectId.isNotBlank() && applyDate != null && startTime.isNotBlank() && endTime.isNotBlank(),
                onClick = {
                    if (applyDate != null) {
                        onSave(subjectId, classType, dayOfWeek, startTime.trim(), endTime.trim(), room, applyDate, selectedTeacherIds.toList(), notes)
                    }
                }
            ) { Text("Save Routine") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
