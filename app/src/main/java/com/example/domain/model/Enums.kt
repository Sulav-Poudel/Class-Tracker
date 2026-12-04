package com.example.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class ClassType(val label: String) {
    LECTURE("Lecture"),
    LAB("Lab"),
    PRACTICAL("Practical"),
    TUTORIAL("Tutorial"),
    OTHER("Other");

    companion object {
        fun fromRaw(raw: String?): ClassType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: LECTURE
    }
}

@Serializable
enum class AttendanceStatus(val label: String) {
    PRESENT("Present"),
    ABSENT("Absent"),
    NO_CLASS("No Class"),
    UNMARKED("Unmarked");

    companion object {
        fun fromRaw(raw: String?): AttendanceStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: UNMARKED
    }
}

@Serializable
enum class AssignmentPriority(val label: String, val weight: Int) {
    LOW("Low", 1),
    MEDIUM("Medium", 2),
    HIGH("High", 3),
    URGENT("Urgent", 4);

    companion object {
        fun fromRaw(raw: String?): AssignmentPriority =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MEDIUM
    }
}

@Serializable
enum class AssignmentStatus(val label: String) {
    TO_DO("To Do"),
    DONE("Done"),
    SUBMITTED("Submitted");

    companion object {
        fun fromRaw(raw: String?): AssignmentStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: TO_DO
    }
}

@Serializable
enum class ExamType(val label: String) {
    EXAM("Exam"),
    TEST("Test"),
    QUIZ("Quiz"),
    VIVA("Viva"),
    PRACTICAL("Practical"),
    INTERNAL_ASSESSMENT("Internal Assessment"),
    OTHER("Other");

    companion object {
        fun fromRaw(raw: String?): ExamType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: EXAM
    }
}

@Serializable
enum class TopicStatus(val label: String) {
    NOT_STARTED("Not Started"),
    IN_PROGRESS("In Progress"),
    COMPLETED("Completed");

    companion object {
        fun fromRaw(raw: String?): TopicStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NOT_STARTED
    }
}

@Serializable
enum class NoteTargetType(val label: String) {
    SUBJECT("Subject"),
    OCCURRENCE("Class"),
    DATE("Date"),
    ASSIGNMENT("Assignment"),
    EXAM("Exam");

    companion object {
        fun fromRaw(raw: String?): NoteTargetType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SUBJECT
    }
}

@Serializable
enum class ReminderTargetType(val label: String) {
    CLASS("Class"),
    ASSIGNMENT("Assignment"),
    EXAM("Exam");

    companion object {
        fun fromRaw(raw: String?): ReminderTargetType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: CLASS
    }
}

@Serializable
enum class TeacherRoleType(val label: String) {
    LECTURE("Lecture"),
    LAB("Lab"),
    BOTH("Lecture & Lab");

    companion object {
        fun fromRaw(raw: String?): TeacherRoleType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: LECTURE
    }
}
