package com.example.domain.engine

import com.example.domain.model.AssignmentStatus

data class AssignmentMatchCandidate(
    val id: String,
    val subjectId: String,
    val teacherId: String?,
    val status: AssignmentStatus
)

object AssignmentVisibilityMatcher {

    /**
     * Returns true when an assignment should appear under an opened class occurrence:
     * - Same subjectId
     * - Not yet SUBMITTED (TO_DO and DONE remain visible)
     * - Either subject-level (teacherId == null) or taught by one of the occurrence's teachers
     */
    fun isVisibleForClassOccurrence(
        assignment: AssignmentMatchCandidate,
        occurrenceSubjectId: String,
        occurrenceTeacherIds: Set<String>
    ): Boolean {
        if (assignment.subjectId != occurrenceSubjectId) return false
        if (assignment.status == AssignmentStatus.SUBMITTED) return false
        val assignedTeacherId = assignment.teacherId ?: return true
        return assignedTeacherId in occurrenceTeacherIds
    }

    fun filterForClassOccurrence(
        assignments: Iterable<AssignmentMatchCandidate>,
        occurrenceSubjectId: String,
        occurrenceTeacherIds: Set<String>
    ): List<AssignmentMatchCandidate> =
        assignments.filter {
            isVisibleForClassOccurrence(it, occurrenceSubjectId, occurrenceTeacherIds)
        }
}
