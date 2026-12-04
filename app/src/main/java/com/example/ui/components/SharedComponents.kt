package com.example.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.local.SubjectEntity
import com.example.data.local.TeacherEntity
import com.example.domain.model.AttendanceStatus
import com.example.ui.theme.AbsentRed
import com.example.ui.theme.NoClassSlate
import com.example.ui.theme.PresentGreen
import com.example.ui.theme.UnmarkedAmber

@Composable
fun AttendanceStatusChip(
    status: AttendanceStatus,
    isCancelled: Boolean = false,
    isNoClassDay: Boolean = false,
    modifier: Modifier = Modifier
) {
    val (label, containerColor, contentColor) = when {
        isNoClassDay -> Triple("No-Class Day", NoClassSlate.copy(alpha = 0.15f), NoClassSlate)
        isCancelled -> Triple("Cancelled", NoClassSlate.copy(alpha = 0.15f), NoClassSlate)
        status == AttendanceStatus.PRESENT -> Triple("Present", PresentGreen.copy(alpha = 0.14f), PresentGreen)
        status == AttendanceStatus.ABSENT -> Triple("Absent", AbsentRed.copy(alpha = 0.14f), AbsentRed)
        status == AttendanceStatus.NO_CLASS -> Triple("No Class", NoClassSlate.copy(alpha = 0.15f), NoClassSlate)
        else -> Triple("Unmarked", UnmarkedAmber.copy(alpha = 0.14f), UnmarkedAmber)
    }

    Surface(
        modifier = modifier,
        color = containerColor,
        shape = MaterialTheme.shapes.small
    ) {
        Text(
            text = label,
            color = contentColor,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun SubjectDropdownField(
    subjects: List<SubjectEntity>,
    selectedSubjectId: String,
    onSelect: (SubjectEntity) -> Unit,
    label: String = "Subject",
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val selected = subjects.firstOrNull { it.id == selectedSubjectId }

    Box(modifier = modifier) {
        OutlinedTextField(
            value = selected?.name ?: "Select subject",
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = {
                IconButton(onClick = { expanded = true }) {
                    Icon(Icons.Default.ArrowDropDown, contentDescription = "Select $label")
                }
            },
            modifier = Modifier.fillMaxWidth()
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            subjects.forEach { subj ->
                DropdownMenuItem(
                    text = { Text("${subj.name} (${subj.code})") },
                    onClick = {
                        onSelect(subj)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
fun OptionalTeacherDropdownField(
    teachers: List<TeacherEntity>,
    selectedTeacherId: String?,
    onSelect: (TeacherEntity?) -> Unit,
    label: String = "Teacher (Optional)",
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val selected = teachers.firstOrNull { it.id == selectedTeacherId }

    Box(modifier = modifier) {
        OutlinedTextField(
            value = selected?.canonicalName ?: "All / Subject-level",
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = {
                IconButton(onClick = { expanded = true }) {
                    Icon(Icons.Default.ArrowDropDown, contentDescription = "Select $label")
                }
            },
            modifier = Modifier.fillMaxWidth()
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text("All / Subject-level") },
                onClick = {
                    onSelect(null)
                    expanded = false
                }
            )
            teachers.forEach { teacher ->
                DropdownMenuItem(
                    text = {
                        val aliasSuffix = if (teacher.aliases.isNotBlank() && teacher.aliases != teacher.canonicalName) {
                            " (${teacher.aliases})"
                        } else ""
                        Text("${teacher.canonicalName}$aliasSuffix")
                    },
                    onClick = {
                        onSelect(teacher)
                        expanded = false
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TeacherMultiSelectSection(
    teachers: List<TeacherEntity>,
    selectedTeacherIds: Set<String>,
    onToggleTeacher: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text("Teachers", style = MaterialTheme.typography.labelMedium)
        Spacer(Modifier.height(6.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            teachers.forEach { teacher ->
                val selected = teacher.id in selectedTeacherIds
                FilterChip(
                    selected = selected,
                    onClick = { onToggleTeacher(teacher.id) },
                    label = { Text(teacher.canonicalName) },
                    leadingIcon = if (selected) {
                        { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    } else null
                )
            }
        }
    }
}

@Composable
fun ConfirmationDialog(
    title: String,
    message: String,
    confirmText: String = "Confirm",
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            Button(onClick = onConfirm) { Text(confirmText) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun ScrollableDialogContent(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content
    )
}

fun formatPercent(value: Double?): String =
    if (value == null) "--" else String.format(java.util.Locale.US, "%.1f%%", value)

@Composable
fun statusAccentColor(percentage: Double?, target: Double): Color = when {
    percentage == null -> NoClassSlate
    percentage + 1e-9 >= target -> PresentGreen
    else -> AbsentRed
}
