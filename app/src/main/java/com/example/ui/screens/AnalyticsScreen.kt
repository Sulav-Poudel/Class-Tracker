package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.NoteEntity
import com.example.data.local.SubjectEntity
import com.example.domain.engine.AttendanceSummary
import com.example.domain.model.NoteTargetType
import com.example.ui.components.ScrollableDialogContent
import com.example.ui.components.SubjectDropdownField
import com.example.ui.components.formatPercent
import com.example.ui.components.statusAccentColor
import com.example.ui.viewmodel.AnalyticsRangeFilter
import com.example.ui.viewmodel.AnalyticsViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalyticsScreen(
    viewModel: AnalyticsViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var showNoteDialog by remember { mutableStateOf(false) }
    var editingNote by remember { mutableStateOf<NoteEntity?>(null) }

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
                title = { Text("Analytics & Notes", style = MaterialTheme.typography.titleLarge) }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingNote = null
                    showNoteDialog = true
                },
                modifier = Modifier.testTag("add_note_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add note")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(AnalyticsRangeFilter.entries) { filter ->
                        FilterChip(
                            selected = state.rangeFilter == filter,
                            onClick = { viewModel.setRangeFilter(filter) },
                            label = { Text(filter.label) }
                        )
                    }
                }
            }

            // Overall Attendance Card
            item {
                OverallAttendanceCard(
                    summary = state.overallSummary,
                    targetPercent = state.targetPercent
                )
            }

            // Assignments & Exam Prep Overview
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Academic Overview", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Assignments — Pending: ${state.pendingAssignments} • Done (Unsubmitted): ${state.doneUnsubmittedAssignments} • Submitted: ${state.submittedAssignments} • Overdue: ${state.overdueAssignments}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            "Exams — Upcoming: ${state.upcomingExamsCount} • Topic Prep: ${formatPercent(if (state.upcomingExamsCount == 0) null else state.overallExamPrepPercent)}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }

            // Subject-wise Breakdown
            item {
                Text("Subject-Wise Attendance (Aggregated)", style = MaterialTheme.typography.titleMedium)
            }
            items(state.subjectStats, key = { it.subject.id }) { stat ->
                AttendanceBreakdownCard(
                    title = "${stat.subject.name} (${stat.subject.code})",
                    subtitle = buildString {
                        if (stat.subject.hasLecture) append("Lecture ")
                        if (stat.subject.hasLab) append("Lab")
                    }.trim(),
                    summary = stat.summary,
                    targetPercent = state.targetPercent
                )
            }

            // Teacher-wise Breakdown
            item {
                Text("Teacher-Wise Attendance", style = MaterialTheme.typography.titleMedium)
            }
            items(state.teacherStats, key = { it.teacher.id }) { stat ->
                val aliasLine = if (stat.teacher.aliases.isNotBlank() && stat.teacher.aliases != stat.teacher.canonicalName) {
                    "Alias: ${stat.teacher.aliases}"
                } else ""
                AttendanceBreakdownCard(
                    title = stat.teacher.canonicalName,
                    subtitle = aliasLine,
                    summary = stat.summary,
                    targetPercent = state.targetPercent
                )
            }

            // Searchable Notes Hub
            item {
                Spacer(Modifier.height(4.dp))
                Text("Notes & Remarks Search", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = state.noteSearchQuery,
                    onValueChange = { viewModel.setNoteQuery(it) },
                    label = { Text("Search all notes") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    modifier = Modifier.fillMaxWidth().testTag("notes_search_input")
                )
            }

            if (state.notes.isEmpty()) {
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = if (state.noteSearchQuery.isBlank()) "No standalone notes yet. Tap + to create a subject or study note."
                            else "No notes match \"${state.noteSearchQuery}\".",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(state.notes, key = { it.id }) { note ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "${note.targetType.label} Note",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Row {
                                    IconButton(onClick = {
                                        editingNote = note
                                        showNoteDialog = true
                                    }) {
                                        Icon(Icons.Default.Edit, contentDescription = "Edit note")
                                    }
                                    IconButton(onClick = { viewModel.deleteNote(note.id) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete note")
                                    }
                                }
                            }
                            if (note.title.isNotBlank()) {
                                Text(note.title, style = MaterialTheme.typography.titleMedium)
                            }
                            Text(note.content, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }

    if (showNoteDialog) {
        NoteEditorDialog(
            existing = editingNote,
            subjects = state.subjects,
            onSave = { targetType, targetId, title, content ->
                viewModel.saveNote(editingNote?.id, targetType, targetId, title, content)
                showNoteDialog = false
                editingNote = null
            },
            onDismiss = {
                showNoteDialog = false
                editingNote = null
            }
        )
    }
}

@Composable
private fun OverallAttendanceCard(
    summary: AttendanceSummary,
    targetPercent: Double
) {
    val accent = statusAccentColor(summary.percentage, targetPercent)
    val needed = summary.consecutiveClassesNeeded(targetPercent)
    val skippable = summary.maxAdditionalMisses(targetPercent)

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Overall Attendance", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Target: ${targetPercent.toInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = formatPercent(summary.percentage),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
            }
            Text(
                "Attended ${summary.present} of ${summary.held} held • Absent: ${summary.absent} • Unmarked: ${summary.unmarked} • No-Class/Cancelled: ${summary.noClass + summary.cancelled}",
                style = MaterialTheme.typography.bodyMedium
            )
            val advisory = when {
                summary.held == 0 -> "No held classes recorded in this period yet."
                !summary.isMeetingTarget(targetPercent) -> {
                    if (needed == null) "100% target cannot be recovered with prior absences."
                    else "Attend $needed consecutive class(es) to reach ${targetPercent.toInt()}%."
                }
                else -> "On track — you can miss up to $skippable more class(es) and stay at ${targetPercent.toInt()}%."
            }
            Surface(
                color = accent.copy(alpha = 0.12f),
                shape = MaterialTheme.shapes.small
            ) {
                Text(
                    text = advisory,
                    color = accent,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun AttendanceBreakdownCard(
    title: String,
    subtitle: String,
    summary: AttendanceSummary,
    targetPercent: Double
) {
    val accent = statusAccentColor(summary.percentage, targetPercent)
    val needed = summary.consecutiveClassesNeeded(targetPercent)
    val skippable = summary.maxAdditionalMisses(targetPercent)

    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                if (subtitle.isNotBlank()) {
                    Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(
                    text = if (summary.held == 0) {
                        "0 held (${summary.unmarked} unmarked)"
                    } else if (!summary.isMeetingTarget(targetPercent)) {
                        "${summary.present}/${summary.held} held • Need ${needed ?: "∞"} consecutive"
                    } else {
                        "${summary.present}/${summary.held} held • Can miss $skippable"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = formatPercent(summary.percentage),
                style = MaterialTheme.typography.titleLarge,
                color = accent,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NoteEditorDialog(
    existing: NoteEntity?,
    subjects: List<SubjectEntity>,
    onSave: (NoteTargetType, String, String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var targetType by remember { mutableStateOf(existing?.targetType ?: NoteTargetType.SUBJECT) }
    var targetId by remember { mutableStateOf(existing?.targetId ?: subjects.firstOrNull()?.id.orEmpty()) }
    var title by remember { mutableStateOf(existing?.title.orEmpty()) }
    var content by remember { mutableStateOf(existing?.content.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Note" else "Edit Note") },
        text = {
            ScrollableDialogContent {
                Text("Category", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    NoteTargetType.entries.forEach { t ->
                        FilterChip(
                            selected = targetType == t,
                            onClick = { targetType = t },
                            label = { Text(t.label) }
                        )
                    }
                }
                if (targetType == NoteTargetType.SUBJECT && subjects.isNotEmpty()) {
                    SubjectDropdownField(
                        subjects = subjects,
                        selectedSubjectId = targetId,
                        onSelect = { targetId = it.id }
                    )
                } else {
                    OutlinedTextField(
                        value = targetId,
                        onValueChange = { targetId = it },
                        label = { Text("Reference (Date YYYY-MM-DD / ID)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("Note Content") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = content.isNotBlank() && targetId.isNotBlank(),
                onClick = { onSave(targetType, targetId, title, content) }
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
