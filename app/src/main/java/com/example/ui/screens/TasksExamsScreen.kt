package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.*
import com.example.domain.model.*
import com.example.ui.components.OptionalTeacherDropdownField
import com.example.ui.components.ScrollableDialogContent
import com.example.ui.components.SubjectDropdownField
import com.example.ui.viewmodel.AssignmentSortOrder
import com.example.ui.viewmodel.TasksExamsViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TasksExamsScreen(
    viewModel: TasksExamsViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var activeTab by remember { mutableIntStateOf(0) } // 0 = Assignments, 1 = Exams
    var showAssignmentDialog by remember { mutableStateOf(false) }
    var editingAssignment by remember { mutableStateOf<AssignmentWithDetails?>(null) }

    var showExamDialog by remember { mutableStateOf(false) }
    var editingExam by remember { mutableStateOf<ExamWithDetails?>(null) }
    var selectedExamIdForPrep by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    val selectedExamForPrep = remember(state.exams, selectedExamIdForPrep) {
        state.exams.firstOrNull { it.exam.id == selectedExamIdForPrep }
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Assignments & Exams", style = MaterialTheme.typography.titleLarge) }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    if (activeTab == 0) {
                        editingAssignment = null
                        showAssignmentDialog = true
                    } else {
                        editingExam = null
                        showExamDialog = true
                    }
                },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text(if (activeTab == 0) "New Assignment" else "New Exam") },
                modifier = Modifier.testTag("add_task_or_exam_fab")
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                SegmentedButton(
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                    modifier = Modifier.testTag("tab_assignments")
                ) { Text("Assignments (${state.assignments.size})") }
                SegmentedButton(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                    modifier = Modifier.testTag("tab_exams")
                ) { Text("Exams (${state.exams.size})") }
            }

            if (activeTab == 0) {
                // Filters & Sort row
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        FilterChip(
                            selected = state.showOverdueOnly,
                            onClick = { viewModel.setOverdueOnly(!state.showOverdueOnly) },
                            label = { Text("Overdue") }
                        )
                    }
                    items(AssignmentStatus.entries) { st ->
                        FilterChip(
                            selected = state.selectedStatusFilter == st,
                            onClick = {
                                viewModel.setStatusFilter(if (state.selectedStatusFilter == st) null else st)
                            },
                            label = { Text(st.label) }
                        )
                    }
                    items(AssignmentSortOrder.entries) { sort ->
                        AssistChip(
                            onClick = { viewModel.setSortOrder(sort) },
                            label = {
                                Text(
                                    if (state.sortOrder == sort) "Sort: ${sort.label} ✓" else sort.label
                                )
                            }
                        )
                    }
                }
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    item {
                        FilterChip(
                            selected = state.selectedSubjectFilter == null,
                            onClick = { viewModel.setSubjectFilter(null) },
                            label = { Text("All Subjects") }
                        )
                    }
                    items(state.subjects, key = { it.id }) { subj ->
                        FilterChip(
                            selected = state.selectedSubjectFilter == subj.id,
                            onClick = {
                                viewModel.setSubjectFilter(if (state.selectedSubjectFilter == subj.id) null else subj.id)
                            },
                            label = { Text(subj.shortName) }
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (state.assignments.isEmpty()) {
                        item {
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text("No assignments match the active filter", style = MaterialTheme.typography.titleMedium)
                                }
                            }
                        }
                    } else {
                        items(state.assignments, key = { it.assignment.id }) { item ->
                            AssignmentCard(
                                item = item,
                                todayStr = state.todayDate,
                                onChangeStatus = { newStatus ->
                                    viewModel.setAssignmentStatus(item.assignment.id, newStatus)
                                },
                                onEdit = {
                                    editingAssignment = item
                                    showAssignmentDialog = true
                                },
                                onDelete = { viewModel.deleteAssignment(item.assignment.id) }
                            )
                        }
                    }
                }
            } else {
                val upcoming = remember(state.exams, state.todayDate) {
                    state.exams.filter { it.exam.date >= state.todayDate }
                }
                val past = remember(state.exams, state.todayDate) {
                    state.exams.filter { it.exam.date < state.todayDate }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (state.exams.isEmpty()) {
                        item {
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text("No exams or tests scheduled yet", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "Tap New Exam to schedule exams, tests, quizzes, vivas, or practicals.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                    if (upcoming.isNotEmpty()) {
                        item { Text("Upcoming Assessments", style = MaterialTheme.typography.titleMedium) }
                        items(upcoming, key = { it.exam.id }) { examDetail ->
                            ExamCard(
                                detail = examDetail,
                                onOpenPrep = { selectedExamIdForPrep = examDetail.exam.id },
                                onEdit = {
                                    editingExam = examDetail
                                    showExamDialog = true
                                },
                                onDelete = { viewModel.deleteExam(examDetail.exam.id) }
                            )
                        }
                    }
                    if (past.isNotEmpty()) {
                        item { Text("Past Assessments", style = MaterialTheme.typography.titleMedium) }
                        items(past, key = { it.exam.id }) { examDetail ->
                            ExamCard(
                                detail = examDetail,
                                onOpenPrep = { selectedExamIdForPrep = examDetail.exam.id },
                                onEdit = {
                                    editingExam = examDetail
                                    showExamDialog = true
                                },
                                onDelete = { viewModel.deleteExam(examDetail.exam.id) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAssignmentDialog) {
        AssignmentEditorDialog(
            existing = editingAssignment,
            subjects = state.subjects,
            teachers = state.teachers,
            onSave = { title, subjId, teachId, desc, assigned, due, priority, remarks ->
                viewModel.saveAssignment(
                    id = editingAssignment?.assignment?.id,
                    title = title,
                    subjectId = subjId,
                    teacherId = teachId,
                    description = desc,
                    assignedDate = assigned,
                    dueDate = due,
                    priority = priority,
                    remarks = remarks
                )
                showAssignmentDialog = false
                editingAssignment = null
            },
            onDismiss = {
                showAssignmentDialog = false
                editingAssignment = null
            }
        )
    }

    if (showExamDialog) {
        ExamEditorDialog(
            existing = editingExam,
            subjects = state.subjects,
            teachers = state.teachers,
            onSave = { title, type, subjId, teachId, date, time, venue, syllabus, remarks ->
                viewModel.saveExam(
                    id = editingExam?.exam?.id,
                    title = title,
                    type = type,
                    subjectId = subjId,
                    teacherId = teachId,
                    date = date,
                    time = time,
                    venue = venue,
                    syllabus = syllabus,
                    remarks = remarks
                )
                showExamDialog = false
                editingExam = null
            },
            onDismiss = {
                showExamDialog = false
                editingExam = null
            }
        )
    }

    if (selectedExamForPrep != null) {
        ExamPrepDialog(
            examDetail = selectedExamForPrep,
            onSaveTopic = { id, title, status, notes ->
                viewModel.saveExamTopic(id, selectedExamForPrep.exam.id, title, status, notes)
            },
            onDeleteTopic = { viewModel.deleteExamTopic(it) },
            onDismiss = { selectedExamIdForPrep = null }
        )
    }
}

@Composable
private fun AssignmentCard(
    item: AssignmentWithDetails,
    todayStr: String,
    onChangeStatus: (AssignmentStatus) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val asg = item.assignment
    val isOverdue = asg.status != AssignmentStatus.SUBMITTED && asg.dueDate < todayStr
    val submittedFormatter = remember {
        DateTimeFormatter.ofPattern("dd MMM, HH:mm").withZone(ZoneId.of("Asia/Kathmandu"))
    }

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
                    text = "${item.subject.shortName} • ${asg.priority.label}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Row {
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit assignment")
                    }
                    if (asg.status != AssignmentStatus.SUBMITTED) {
                        IconButton(onClick = onDelete) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete assignment")
                        }
                    }
                }
            }
            Text(asg.title, style = MaterialTheme.typography.titleMedium)
            if (item.teacher != null) {
                Text("Teacher: ${item.teacher.canonicalName}", style = MaterialTheme.typography.bodyMedium)
            }
            if (asg.description.isNotBlank()) {
                Text(asg.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                text = "Due: ${asg.dueDate}" + if (isOverdue) " (OVERDUE)" else "",
                style = MaterialTheme.typography.labelMedium,
                color = if (isOverdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (asg.submittedAt != null) {
                Text(
                    "Submitted: ${submittedFormatter.format(Instant.ofEpochMilli(asg.submittedAt))}",
                    style = MaterialTheme.typography.labelMedium
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (asg.status) {
                    AssignmentStatus.TO_DO -> {
                        Button(
                            onClick = { onChangeStatus(AssignmentStatus.DONE) },
                            modifier = Modifier.weight(1f)
                        ) { Text("Mark Done") }
                    }
                    AssignmentStatus.DONE -> {
                        OutlinedButton(
                            onClick = { onChangeStatus(AssignmentStatus.TO_DO) },
                            modifier = Modifier.weight(1f)
                        ) { Text("Undo Done") }
                        Button(
                            onClick = { onChangeStatus(AssignmentStatus.SUBMITTED) },
                            modifier = Modifier.weight(1f)
                        ) { Text("Mark Submitted") }
                    }
                    AssignmentStatus.SUBMITTED -> {
                        OutlinedButton(
                            onClick = { onChangeStatus(AssignmentStatus.DONE) },
                            modifier = Modifier.weight(1f)
                        ) { Text("Undo Submit") }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExamCard(
    detail: ExamWithDetails,
    onOpenPrep: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val total = detail.topics.size
    val completed = detail.topics.count { it.status == TopicStatus.COMPLETED }
    val progress = if (total == 0) 0f else completed.toFloat() / total.toFloat()

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenPrep)
    ) {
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
                    "${detail.exam.type.label} • ${detail.subject.shortName}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Row {
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit exam")
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete exam")
                    }
                }
            }
            Text(detail.exam.title, style = MaterialTheme.typography.titleMedium)
            Text(
                "${detail.exam.date} at ${detail.exam.time}" +
                    if (detail.exam.venue.isNotBlank()) " • ${detail.exam.venue}" else "",
                style = MaterialTheme.typography.bodyMedium
            )
            if (detail.syllabus.isNotBlank()) {
                Text("Syllabus: ${detail.syllabus}", style = MaterialTheme.typography.bodyMedium)
            }
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = if (total == 0) "Tap to add syllabus preparation topics" else "Preparation: $completed / $total topics (${(progress * 100).toInt()}%)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private val ExamWithDetails.syllabus: String get() = exam.syllabus

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AssignmentEditorDialog(
    existing: AssignmentWithDetails?,
    subjects: List<SubjectEntity>,
    teachers: List<TeacherEntity>,
    onSave: (String, String, String?, String, LocalDate, LocalDate, AssignmentPriority, String) -> Unit,
    onDismiss: () -> Unit
) {
    val today = remember { LocalDate.now(ZoneId.of("Asia/Kathmandu")) }
    var title by remember { mutableStateOf(existing?.assignment?.title.orEmpty()) }
    var subjectId by remember { mutableStateOf(existing?.assignment?.subjectId ?: subjects.firstOrNull()?.id.orEmpty()) }
    var teacherId by remember { mutableStateOf(existing?.assignment?.teacherId) }
    var description by remember { mutableStateOf(existing?.assignment?.description.orEmpty()) }
    var assignedDateStr by remember { mutableStateOf(existing?.assignment?.assignedDate ?: today.toString()) }
    var dueDateStr by remember { mutableStateOf(existing?.assignment?.dueDate ?: today.plusDays(7).toString()) }
    var priority by remember { mutableStateOf(existing?.assignment?.priority ?: AssignmentPriority.MEDIUM) }
    var remarks by remember { mutableStateOf(existing?.assignment?.remarks.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "New Assignment" else "Edit Assignment") },
        text = {
            ScrollableDialogContent {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    modifier = Modifier.fillMaxWidth()
                )
                SubjectDropdownField(
                    subjects = subjects,
                    selectedSubjectId = subjectId,
                    onSelect = { subjectId = it.id }
                )
                OptionalTeacherDropdownField(
                    teachers = teachers,
                    selectedTeacherId = teacherId,
                    onSelect = { teacherId = it?.id }
                )
                Text("Priority", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AssignmentPriority.entries.forEach { p ->
                        FilterChip(
                            selected = priority == p,
                            onClick = { priority = p },
                            label = { Text(p.label) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = assignedDateStr,
                        onValueChange = { assignedDateStr = it },
                        label = { Text("Assigned (YYYY-MM-DD)") },
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = dueDateStr,
                        onValueChange = { dueDateStr = it },
                        label = { Text("Due (YYYY-MM-DD)") },
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = remarks,
                    onValueChange = { remarks = it },
                    label = { Text("Remarks / Deadline Notes") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            val assigned = runCatching { LocalDate.parse(assignedDateStr.trim()) }.getOrNull()
            val due = runCatching { LocalDate.parse(dueDateStr.trim()) }.getOrNull()
            Button(
                enabled = title.isNotBlank() && subjectId.isNotBlank() && assigned != null && due != null,
                onClick = {
                    if (assigned != null && due != null) {
                        onSave(title, subjectId, teacherId, description, assigned, due, priority, remarks)
                    }
                }
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExamEditorDialog(
    existing: ExamWithDetails?,
    subjects: List<SubjectEntity>,
    teachers: List<TeacherEntity>,
    onSave: (String, ExamType, String, String?, LocalDate, String, String, String, String) -> Unit,
    onDismiss: () -> Unit
) {
    val today = remember { LocalDate.now(ZoneId.of("Asia/Kathmandu")) }
    var title by remember { mutableStateOf(existing?.exam?.title.orEmpty()) }
    var type by remember { mutableStateOf(existing?.exam?.type ?: ExamType.EXAM) }
    var subjectId by remember { mutableStateOf(existing?.exam?.subjectId ?: subjects.firstOrNull()?.id.orEmpty()) }
    var teacherId by remember { mutableStateOf(existing?.exam?.teacherId) }
    var dateStr by remember { mutableStateOf(existing?.exam?.date ?: today.plusDays(7).toString()) }
    var timeStr by remember { mutableStateOf(existing?.exam?.time ?: "10:00") }
    var venue by remember { mutableStateOf(existing?.exam?.venue.orEmpty()) }
    var syllabus by remember { mutableStateOf(existing?.exam?.syllabus.orEmpty()) }
    var remarks by remember { mutableStateOf(existing?.exam?.remarks.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Schedule Assessment" else "Edit Assessment") },
        text = {
            ScrollableDialogContent {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Type", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ExamType.entries.forEach { t ->
                        FilterChip(
                            selected = type == t,
                            onClick = { type = t },
                            label = { Text(t.label) }
                        )
                    }
                }
                SubjectDropdownField(
                    subjects = subjects,
                    selectedSubjectId = subjectId,
                    onSelect = { subjectId = it.id }
                )
                OptionalTeacherDropdownField(
                    teachers = teachers,
                    selectedTeacherId = teacherId,
                    onSelect = { teacherId = it?.id }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = dateStr,
                        onValueChange = { dateStr = it },
                        label = { Text("Date (YYYY-MM-DD)") },
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = timeStr,
                        onValueChange = { timeStr = it },
                        label = { Text("Time (HH:mm)") },
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = venue,
                    onValueChange = { venue = it },
                    label = { Text("Venue / Hall") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = syllabus,
                    onValueChange = { syllabus = it },
                    label = { Text("Syllabus Scope") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = remarks,
                    onValueChange = { remarks = it },
                    label = { Text("Remarks") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            val date = runCatching { LocalDate.parse(dateStr.trim()) }.getOrNull()
            Button(
                enabled = title.isNotBlank() && subjectId.isNotBlank() && date != null,
                onClick = {
                    if (date != null) {
                        onSave(title, type, subjectId, teacherId, date, timeStr, venue, syllabus, remarks)
                    }
                }
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun ExamPrepDialog(
    examDetail: ExamWithDetails,
    onSaveTopic: (String?, String, TopicStatus, String) -> Unit,
    onDeleteTopic: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var newTopicTitle by remember { mutableStateOf("") }
    var newTopicNotes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${examDetail.exam.title} • Prep") },
        text = {
            ScrollableDialogContent {
                val total = examDetail.topics.size
                val done = examDetail.topics.count { it.status == TopicStatus.COMPLETED }
                Text(
                    if (total == 0) "No syllabus topics added yet."
                    else "Completed $done of $total topics (${(done * 100 / total)}%)",
                    style = MaterialTheme.typography.titleMedium
                )
                examDetail.topics.forEach { topic ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Column(modifier = Modifier.fillMaxWidth().padding(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(topic.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                IconButton(onClick = { onDeleteTopic(topic.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete topic")
                                }
                            }
                            if (topic.revisionNotes.isNotBlank()) {
                                Text(topic.revisionNotes, style = MaterialTheme.typography.bodyMedium)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                TopicStatus.entries.forEach { st ->
                                    FilterChip(
                                        selected = topic.status == st,
                                        onClick = { onSaveTopic(topic.id, topic.title, st, topic.revisionNotes) },
                                        label = { Text(st.label, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                        }
                    }
                }
                HorizontalDivider()
                OutlinedTextField(
                    value = newTopicTitle,
                    onValueChange = { newTopicTitle = it },
                    label = { Text("New Syllabus Topic") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = newTopicNotes,
                    onValueChange = { newTopicNotes = it },
                    label = { Text("Revision Notes (Optional)") },
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    enabled = newTopicTitle.isNotBlank(),
                    onClick = {
                        onSaveTopic(null, newTopicTitle, TopicStatus.NOT_STARTED, newTopicNotes)
                        newTopicTitle = ""
                        newTopicNotes = ""
                    }
                ) { Text("Add Topic") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
