package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.ClassOccurrenceWithDetails
import com.example.data.local.SubjectEntity
import com.example.data.local.TeacherEntity
import com.example.domain.model.AssignmentStatus
import com.example.domain.model.AttendanceStatus
import com.example.domain.model.ClassType
import com.example.ui.components.*
import com.example.ui.theme.AbsentRed
import com.example.ui.theme.PresentGreen
import com.example.ui.viewmodel.TodayClassUiModel
import com.example.ui.viewmodel.TodayViewModel
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(
    viewModel: TodayViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var showNoClassDialog by remember { mutableStateOf(false) }
    var showRemarkDialog by remember { mutableStateOf(false) }
    var showAddOccurrenceDialog by remember { mutableStateOf(false) }
    var editingOccurrence by remember { mutableStateOf<ClassOccurrenceWithDetails?>(null) }
    var detailOccurrenceId by remember { mutableStateOf<String?>(null) }
    var pendingCancelConfirm by remember { mutableStateOf<ClassOccurrenceWithDetails?>(null) }

    LaunchedEffect(state.statusMessage) {
        state.statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    val detailItem = remember(state.classes, detailOccurrenceId) {
        state.classes.firstOrNull { it.detail.occurrence.id == detailOccurrenceId }
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("BEI Class Register", style = MaterialTheme.typography.titleLarge)
                        state.profile?.let {
                            Text(
                                "Batch ${it.batch} • Sec ${it.section} • Grp ${it.groupName} (NPT)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    TextButton(
                        onClick = { viewModel.jumpToToday() },
                        modifier = Modifier.testTag("today_jump_button")
                    ) {
                        Text("Today")
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    editingOccurrence = null
                    showAddOccurrenceDialog = true
                },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Add Class") },
                modifier = Modifier.testTag("add_additional_class_fab")
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Date Switcher Card
            item {
                DateNavigatorCard(
                    date = state.selectedDate,
                    onPrevious = { viewModel.shiftDate(-1) },
                    onNext = { viewModel.shiftDate(1) }
                )
            }

            // Day Status & Daily Remark Card
            item {
                val isNoClass = state.dayRecord?.isNoClassDay == true
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (isNoClass) {
                            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        }
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isNoClass) "No-Class Day Declared" else "Regular Schedule Day",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                if (isNoClass && !state.dayRecord?.noClassReason.isNullOrBlank()) {
                                    Text(
                                        text = "Reason: ${state.dayRecord?.noClassReason}",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                            }
                            if (isNoClass) {
                                OutlinedButton(
                                    onClick = { viewModel.setNoClassDay(false, "") },
                                    modifier = Modifier.testTag("undo_no_class_day_button")
                                ) {
                                    Text("Undo")
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { showNoClassDialog = true },
                                    modifier = Modifier.testTag("declare_no_class_day_button")
                                ) {
                                    Text("No-Class Day")
                                }
                            }
                        }
                        HorizontalDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showRemarkDialog = true }
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Daily Remark", style = MaterialTheme.typography.labelMedium)
                                Text(
                                    text = state.dayRecord?.remark?.ifBlank { "Tap to add a note for this date" }
                                        ?: "Tap to add a note for this date",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(Icons.Default.Edit, contentDescription = "Edit daily remark")
                        }
                    }
                }
            }

            // Due tasks & upcoming exams alerts
            if (state.dueSoonAssignments.isNotEmpty() || state.upcomingExams.isNotEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("Due & Upcoming", style = MaterialTheme.typography.titleMedium)
                            if (state.dueSoonAssignments.isNotEmpty()) {
                                Text(
                                    "${state.dueSoonAssignments.size} assignment(s) due or overdue",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            if (state.upcomingExams.isNotEmpty()) {
                                val nextExam = state.upcomingExams.first()
                                Text(
                                    "Next ${nextExam.exam.type.label}: ${nextExam.exam.title} on ${nextExam.exam.date}",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                }
            }

            // Classes list
            if (state.classes.isEmpty()) {
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.EventAvailable,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(36.dp)
                            )
                            Text("No classes scheduled for this date", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Use Add Class to schedule an additional class on any day, including weekends.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(state.classes, key = { it.detail.occurrence.id }) { item ->
                    TodayClassCard(
                        item = item,
                        isNoClassDay = state.dayRecord?.isNoClassDay == true,
                        onMarkAttendance = { status ->
                            viewModel.markAttendance(item.detail.occurrence.id, status)
                        },
                        onOpenDetail = { detailOccurrenceId = item.detail.occurrence.id }
                    )
                }
            }
        }
    }

    if (showNoClassDialog) {
        NoClassDayDialog(
            onConfirm = { reason ->
                viewModel.setNoClassDay(true, reason)
                showNoClassDialog = false
            },
            onDismiss = { showNoClassDialog = false }
        )
    }

    if (showRemarkDialog) {
        DailyRemarkDialog(
            initialRemark = state.dayRecord?.remark.orEmpty(),
            onSave = { remark ->
                viewModel.saveDailyRemark(remark)
                showRemarkDialog = false
            },
            onDismiss = { showRemarkDialog = false }
        )
    }

    if (showAddOccurrenceDialog) {
        OccurrenceEditorDialog(
            existing = editingOccurrence,
            defaultDate = state.selectedDate,
            subjects = state.subjects,
            teachers = state.activeTeachers,
            onSave = { subjectId, classType, date, start, end, room, teacherIds, notes ->
                viewModel.saveOccurrence(
                    occurrenceId = editingOccurrence?.occurrence?.id,
                    subjectId = subjectId,
                    classType = classType,
                    date = date,
                    startTime = start,
                    endTime = end,
                    room = room,
                    teacherIds = teacherIds,
                    isAdditional = editingOccurrence?.occurrence?.isAdditional ?: true,
                    notes = notes
                )
                showAddOccurrenceDialog = false
                editingOccurrence = null
            },
            onDismiss = {
                showAddOccurrenceDialog = false
                editingOccurrence = null
            }
        )
    }

    if (detailItem != null) {
        val history by viewModel.observeAttendanceHistory(detailItem.detail.occurrence.id)
            .collectAsStateWithLifecycle(initialValue = emptyList())
        ClassOccurrenceDetailDialog(
            item = detailItem,
            isNoClassDay = state.dayRecord?.isNoClassDay == true,
            history = history,
            onMarkAttendance = { status ->
                viewModel.markAttendance(detailItem.detail.occurrence.id, status, "Updated from detail view")
            },
            onSaveNotes = { notes ->
                viewModel.updateOccurrenceNotes(detailItem.detail.occurrence.id, notes)
            },
            onToggleAssignmentStatus = { asgId, newStatus ->
                viewModel.updateAssignmentStatus(asgId, newStatus)
            },
            onEditOccurrence = {
                editingOccurrence = detailItem.detail
                detailOccurrenceId = null
                showAddOccurrenceDialog = true
            },
            onRequestCancelToggle = {
                val occ = detailItem.detail.occurrence
                if (!occ.isCancelled &&
                    detailItem.detail.attendance != null &&
                    detailItem.detail.attendance.status != AttendanceStatus.UNMARKED
                ) {
                    pendingCancelConfirm = detailItem.detail
                } else {
                    viewModel.setClassCancelled(occ.id, !occ.isCancelled, "Cancelled manually")
                }
            },
            onDeleteOccurrence = {
                viewModel.deleteOccurrence(detailItem.detail.occurrence.id)
                detailOccurrenceId = null
            },
            onDismiss = { detailOccurrenceId = null }
        )
    }

    pendingCancelConfirm?.let { occDetail ->
        ConfirmationDialog(
            title = "Confirm Class Cancellation",
            message = "This class already has attendance marked (${occDetail.detailOrStatus()}). Cancelling it will exclude it from attendance calculations.",
            confirmText = "Cancel Class",
            onConfirm = {
                viewModel.setClassCancelled(occDetail.occurrence.id, true, "Cancelled after attendance")
                pendingCancelConfirm = null
            },
            onDismiss = { pendingCancelConfirm = null }
        )
    }
}

private fun ClassOccurrenceWithDetails.detailOrStatus(): String =
    attendance?.status?.label ?: "Unmarked"

@Composable
private fun DateNavigatorCard(
    date: LocalDate,
    onPrevious: () -> Unit,
    onNext: () -> Unit
) {
    val formatter = remember { DateTimeFormatter.ofPattern("EEE, dd MMM yyyy") }
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onPrevious,
                modifier = Modifier.testTag("prev_day_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous day")
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(date.format(formatter), style = MaterialTheme.typography.titleMedium)
                Text(
                    "Asia/Kathmandu",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = onNext,
                modifier = Modifier.testTag("next_day_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next day")
            }
        }
    }
}

@Composable
private fun TodayClassCard(
    item: TodayClassUiModel,
    isNoClassDay: Boolean,
    onMarkAttendance: (AttendanceStatus) -> Unit,
    onOpenDetail: () -> Unit
) {
    val occ = item.detail.occurrence
    val status = item.detail.attendance?.status ?: AttendanceStatus.UNMARKED
    val teachersText = item.detail.teachers.joinToString(", ") { it.canonicalName }.ifBlank { "No teacher assigned" }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenDetail)
            .testTag("class_card_${occ.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${occ.startTime} – ${occ.endTime}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (occ.isAdditional) {
                        AssistChip(onClick = onOpenDetail, label = { Text("Additional") })
                    }
                    AttendanceStatusChip(
                        status = status,
                        isCancelled = occ.isCancelled,
                        isNoClassDay = isNoClassDay
                    )
                }
            }

            Text(
                text = "${item.detail.subject.name} • ${occ.classType.label}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "$teachersText  •  Room ${occ.room.ifBlank { "TBD" }}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (item.linkedAssignments.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = "${item.linkedAssignments.size} outstanding assignment(s) linked",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            if (!isNoClassDay && !occ.isCancelled) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val isPresent = status == AttendanceStatus.PRESENT
                    val isAbsent = status == AttendanceStatus.ABSENT
                    val isNoClass = status == AttendanceStatus.NO_CLASS

                    FilterChip(
                        selected = isPresent,
                        onClick = { onMarkAttendance(AttendanceStatus.PRESENT) },
                        label = { Text("Present") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PresentGreen.copy(alpha = 0.16f),
                            selectedLabelColor = PresentGreen
                        ),
                        modifier = Modifier.weight(1f).testTag("mark_present_${occ.id}")
                    )
                    FilterChip(
                        selected = isAbsent,
                        onClick = { onMarkAttendance(AttendanceStatus.ABSENT) },
                        label = { Text("Absent") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AbsentRed.copy(alpha = 0.16f),
                            selectedLabelColor = AbsentRed
                        ),
                        modifier = Modifier.weight(1f).testTag("mark_absent_${occ.id}")
                    )
                    FilterChip(
                        selected = isNoClass,
                        onClick = { onMarkAttendance(AttendanceStatus.NO_CLASS) },
                        label = { Text("No Class") },
                        modifier = Modifier.weight(1f).testTag("mark_noclass_${occ.id}")
                    )
                }
            }
        }
    }
}

@Composable
private fun NoClassDayDialog(
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var reason by remember { mutableStateOf("Public Holiday") }
    val presets = listOf("Public Holiday", "College Holiday", "Strike", "Vacation", "Departmental Cancellation")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Declare No-Class Day") },
        text = {
            ScrollableDialogContent {
                Text("Scheduled classes on this date will be excluded from attendance calculations.")
                presets.forEach { preset ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { reason = preset }
                    ) {
                        RadioButton(selected = reason == preset, onClick = { reason = preset })
                        Text(preset, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Reason / Remark") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(reason.ifBlank { "No-Class Day" }) }) { Text("Confirm") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun DailyRemarkDialog(
    initialRemark: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var remark by remember { mutableStateOf(initialRemark) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Daily Remark") },
        text = {
            OutlinedTextField(
                value = remark,
                onValueChange = { remark = it },
                label = { Text("Note for this date") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = { Button(onClick = { onSave(remark) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OccurrenceEditorDialog(
    existing: ClassOccurrenceWithDetails?,
    defaultDate: LocalDate,
    subjects: List<SubjectEntity>,
    teachers: List<TeacherEntity>,
    onSave: (String, ClassType, LocalDate, String, String, String, List<String>, String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedSubjectId by remember { mutableStateOf(existing?.occurrence?.subjectId ?: subjects.firstOrNull()?.id.orEmpty()) }
    var classType by remember { mutableStateOf(existing?.occurrence?.classType ?: ClassType.LECTURE) }
    var dateStr by remember { mutableStateOf(existing?.occurrence?.date ?: defaultDate.toString()) }
    var startTime by remember { mutableStateOf(existing?.occurrence?.startTime ?: "09:15") }
    var endTime by remember { mutableStateOf(existing?.occurrence?.endTime ?: "10:45") }
    var room by remember { mutableStateOf(existing?.occurrence?.room ?: "E-303") }
    var selectedTeacherIds by remember { mutableStateOf(existing?.teachers?.map { it.id }?.toSet() ?: emptySet()) }
    var notes by remember { mutableStateOf(existing?.occurrence?.notes.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Additional Class" else "Edit Class Occurrence") },
        text = {
            ScrollableDialogContent {
                SubjectDropdownField(
                    subjects = subjects,
                    selectedSubjectId = selectedSubjectId,
                    onSelect = { selectedSubjectId = it.id }
                )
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
                OutlinedTextField(
                    value = dateStr,
                    onValueChange = { dateStr = it },
                    label = { Text("Date (YYYY-MM-DD)") },
                    modifier = Modifier.fillMaxWidth()
                )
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
                    label = { Text("Remarks / Notes (Optional)") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            val parsedDate = runCatching { LocalDate.parse(dateStr.trim()) }.getOrNull()
            Button(
                enabled = selectedSubjectId.isNotBlank() && parsedDate != null && startTime.isNotBlank() && endTime.isNotBlank(),
                onClick = {
                    if (parsedDate != null) {
                        onSave(selectedSubjectId, classType, parsedDate, startTime.trim(), endTime.trim(), room, selectedTeacherIds.toList(), notes)
                    }
                }
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun ClassOccurrenceDetailDialog(
    item: TodayClassUiModel,
    isNoClassDay: Boolean,
    history: List<com.example.data.local.AttendanceHistoryEntity>,
    onMarkAttendance: (AttendanceStatus) -> Unit,
    onSaveNotes: (String) -> Unit,
    onToggleAssignmentStatus: (String, AssignmentStatus) -> Unit,
    onEditOccurrence: () -> Unit,
    onRequestCancelToggle: () -> Unit,
    onDeleteOccurrence: () -> Unit,
    onDismiss: () -> Unit
) {
    val occ = item.detail.occurrence
    var notesDraft by remember(occ.id, occ.notes) { mutableStateOf(occ.notes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${item.detail.subject.name} (${occ.classType.label})") },
        text = {
            ScrollableDialogContent {
                Text("${occ.date} • ${occ.startTime}–${occ.endTime} • Room ${occ.room.ifBlank { "TBD" }}")
                if (item.detail.teachers.isNotEmpty()) {
                    Text(
                        "Teachers: " + item.detail.teachers.joinToString(", ") { t ->
                            if (t.aliases.isNotBlank() && t.aliases != t.canonicalName) "${t.canonicalName} [${t.aliases}]"
                            else t.canonicalName
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                AttendanceStatusChip(
                    status = item.detail.attendance?.status ?: AttendanceStatus.UNMARKED,
                    isCancelled = occ.isCancelled,
                    isNoClassDay = isNoClassDay
                )

                if (!isNoClassDay && !occ.isCancelled) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AttendanceStatus.entries.forEach { st ->
                            OutlinedButton(
                                onClick = { onMarkAttendance(st) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(st.label, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }

                HorizontalDivider()
                Text("Linked Outstanding Assignments", style = MaterialTheme.typography.titleMedium)
                if (item.linkedAssignments.isEmpty()) {
                    Text(
                        "No pending or unsubmitted assignments for this class.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    item.linkedAssignments.forEach { asg ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(asg.assignment.title, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Due ${asg.assignment.dueDate} • ${asg.assignment.status.label}",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (asg.assignment.status == AssignmentStatus.TO_DO) {
                                        TextButton(onClick = { onToggleAssignmentStatus(asg.assignment.id, AssignmentStatus.DONE) }) {
                                            Text("Mark Done")
                                        }
                                    } else if (asg.assignment.status == AssignmentStatus.DONE) {
                                        TextButton(onClick = { onToggleAssignmentStatus(asg.assignment.id, AssignmentStatus.SUBMITTED) }) {
                                            Text("Submit")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()
                OutlinedTextField(
                    value = notesDraft,
                    onValueChange = { notesDraft = it },
                    label = { Text("Class Remarks / Notes") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                TextButton(onClick = { onSaveNotes(notesDraft) }) { Text("Save Class Note") }

                if (history.isNotEmpty()) {
                    HorizontalDivider()
                    Text("Attendance Change History", style = MaterialTheme.typography.labelMedium)
                    history.take(5).forEach { h ->
                        Text(
                            "${h.previousStatus.label} → ${h.newStatus.label}" +
                                if (h.reason.isNotBlank()) " (${h.reason})" else "",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }

                HorizontalDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(onClick = onEditOccurrence, modifier = Modifier.weight(1f)) {
                        Text("Edit")
                    }
                    OutlinedButton(onClick = onRequestCancelToggle, modifier = Modifier.weight(1f)) {
                        Text(if (occ.isCancelled) "Restore" else "Cancel")
                    }
                }
                TextButton(
                    onClick = onDeleteOccurrence,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete This Class Occurrence")
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
