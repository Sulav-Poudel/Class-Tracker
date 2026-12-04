package com.example.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Junction
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.example.domain.model.AssignmentPriority
import com.example.domain.model.AssignmentStatus
import com.example.domain.model.AttendanceStatus
import com.example.domain.model.ClassType
import com.example.domain.model.ExamType
import com.example.domain.model.NoteTargetType
import com.example.domain.model.ReminderTargetType
import com.example.domain.model.TeacherRoleType
import com.example.domain.model.TopicStatus
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "student_profile")
data class StudentProfileEntity(
    @PrimaryKey val id: String = "primary_student",
    val program: String,
    val batch: String,
    val section: String,
    val groupName: String,
    val timezoneId: String,
    val semesterStartDate: String,
    val semesterEndDate: String,
    val attendanceTargetPercent: Double,
    val updatedAt: Long
)

@Serializable
@Entity(tableName = "subjects")
data class SubjectEntity(
    @PrimaryKey val id: String,
    val code: String,
    val name: String,
    val shortName: String,
    val hasLecture: Boolean,
    val hasLab: Boolean,
    val notes: String = "",
    val updatedAt: Long
)

@Serializable
@Entity(tableName = "teachers")
data class TeacherEntity(
    @PrimaryKey val id: String,
    val canonicalName: String,
    val aliases: String = "",
    val sourceNote: String = "",
    val isArchived: Boolean = false,
    val updatedAt: Long
)

@Serializable
@Entity(
    tableName = "subject_teacher_cross_ref",
    primaryKeys = ["subjectId", "teacherId"],
    foreignKeys = [
        ForeignKey(
            entity = SubjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["subjectId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = TeacherEntity::class,
            parentColumns = ["id"],
            childColumns = ["teacherId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("teacherId")]
)
data class SubjectTeacherCrossRef(
    val subjectId: String,
    val teacherId: String,
    val roleType: TeacherRoleType = TeacherRoleType.LECTURE
)

@Serializable
@Entity(
    tableName = "class_templates",
    foreignKeys = [
        ForeignKey(
            entity = SubjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["subjectId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index("subjectId"), Index("dayOfWeek")]
)
data class ClassTemplateEntity(
    @PrimaryKey val id: String,
    val subjectId: String,
    val classType: ClassType,
    val dayOfWeek: Int, // ISO-8601: 1 = Monday .. 7 = Sunday
    val startTime: String, // HH:mm
    val endTime: String, // HH:mm
    val room: String,
    val effectiveStartDate: String, // YYYY-MM-DD
    val effectiveEndDate: String, // YYYY-MM-DD
    val isActive: Boolean = true,
    val sourceOrigin: String = "Manual",
    val notes: String = "",
    val updatedAt: Long
)

@Serializable
@Entity(
    tableName = "class_template_teacher_cross_ref",
    primaryKeys = ["templateId", "teacherId"],
    foreignKeys = [
        ForeignKey(
            entity = ClassTemplateEntity::class,
            parentColumns = ["id"],
            childColumns = ["templateId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = TeacherEntity::class,
            parentColumns = ["id"],
            childColumns = ["teacherId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index("teacherId")]
)
data class ClassTemplateTeacherCrossRef(
    val templateId: String,
    val teacherId: String
)

@Serializable
@Entity(
    tableName = "class_occurrences",
    foreignKeys = [
        ForeignKey(
            entity = ClassTemplateEntity::class,
            parentColumns = ["id"],
            childColumns = ["templateId"],
            onDelete = ForeignKey.SET_NULL
        ),
        ForeignKey(
            entity = SubjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["subjectId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index("templateId"),
        Index("subjectId"),
        Index("date"),
        Index(value = ["templateId", "date"], unique = false)
    ]
)
data class ClassOccurrenceEntity(
    @PrimaryKey val id: String,
    val templateId: String?,
    val subjectId: String,
    val classType: ClassType,
    val date: String, // YYYY-MM-DD
    val startTime: String, // HH:mm
    val endTime: String, // HH:mm
    val room: String,
    val isAdditional: Boolean = false,
    val isCancelled: Boolean = false,
    val cancellationReason: String = "",
    val notes: String = "",
    val updatedAt: Long
)

@Serializable
@Entity(
    tableName = "class_occurrence_teacher_cross_ref",
    primaryKeys = ["occurrenceId", "teacherId"],
    foreignKeys = [
        ForeignKey(
            entity = ClassOccurrenceEntity::class,
            parentColumns = ["id"],
            childColumns = ["occurrenceId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = TeacherEntity::class,
            parentColumns = ["id"],
            childColumns = ["teacherId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index("teacherId")]
)
data class ClassOccurrenceTeacherCrossRef(
    val occurrenceId: String,
    val teacherId: String
)

@Serializable
@Entity(tableName = "day_records")
data class DayRecordEntity(
    @PrimaryKey val date: String, // YYYY-MM-DD
    val isNoClassDay: Boolean = false,
    val noClassReason: String = "",
    val remark: String = "",
    val updatedAt: Long
)

@Serializable
@Entity(
    tableName = "attendance_records",
    foreignKeys = [
        ForeignKey(
            entity = ClassOccurrenceEntity::class,
            parentColumns = ["id"],
            childColumns = ["occurrenceId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["occurrenceId"], unique = true)]
)
data class AttendanceEntity(
    @PrimaryKey val id: String,
    val occurrenceId: String,
    val status: AttendanceStatus,
    val markedAt: Long,
    val updatedAt: Long
)

@Serializable
@Entity(
    tableName = "attendance_history",
    foreignKeys = [
        ForeignKey(
            entity = ClassOccurrenceEntity::class,
            parentColumns = ["id"],
            childColumns = ["occurrenceId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("occurrenceId")]
)
data class AttendanceHistoryEntity(
    @PrimaryKey val id: String,
    val occurrenceId: String,
    val previousStatus: AttendanceStatus,
    val newStatus: AttendanceStatus,
    val reason: String = "",
    val changedAt: Long
)

@Serializable
@Entity(
    tableName = "assignments",
    foreignKeys = [
        ForeignKey(
            entity = SubjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["subjectId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = TeacherEntity::class,
            parentColumns = ["id"],
            childColumns = ["teacherId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("subjectId"), Index("teacherId"), Index("dueDate"), Index("status")]
)
data class AssignmentEntity(
    @PrimaryKey val id: String,
    val title: String,
    val subjectId: String,
    val teacherId: String? = null,
    val description: String = "",
    val assignedDate: String, // YYYY-MM-DD
    val dueDate: String, // YYYY-MM-DD
    val priority: AssignmentPriority = AssignmentPriority.MEDIUM,
    val status: AssignmentStatus = AssignmentStatus.TO_DO,
    val submittedAt: Long? = null,
    val remarks: String = "",
    val updatedAt: Long
)

@Serializable
@Entity(
    tableName = "exams",
    foreignKeys = [
        ForeignKey(
            entity = SubjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["subjectId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = TeacherEntity::class,
            parentColumns = ["id"],
            childColumns = ["teacherId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("subjectId"), Index("teacherId"), Index("date")]
)
data class ExamEntity(
    @PrimaryKey val id: String,
    val title: String,
    val type: ExamType = ExamType.EXAM,
    val subjectId: String,
    val teacherId: String? = null,
    val date: String, // YYYY-MM-DD
    val time: String = "09:15", // HH:mm
    val venue: String = "",
    val syllabus: String = "",
    val remarks: String = "",
    val updatedAt: Long
)

@Serializable
@Entity(
    tableName = "exam_topics",
    foreignKeys = [
        ForeignKey(
            entity = ExamEntity::class,
            parentColumns = ["id"],
            childColumns = ["examId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("examId")]
)
data class ExamTopicEntity(
    @PrimaryKey val id: String,
    val examId: String,
    val title: String,
    val status: TopicStatus = TopicStatus.NOT_STARTED,
    val revisionNotes: String = "",
    val updatedAt: Long
)

@Serializable
@Entity(
    tableName = "notes",
    indices = [Index(value = ["targetType", "targetId"])]
)
data class NoteEntity(
    @PrimaryKey val id: String,
    val targetType: NoteTargetType,
    val targetId: String,
    val title: String,
    val content: String,
    val createdAt: Long,
    val updatedAt: Long
)

@Serializable
@Entity(
    tableName = "reminders",
    indices = [Index(value = ["targetType", "targetId"])]
)
data class ReminderEntity(
    @PrimaryKey val id: String,
    val targetType: ReminderTargetType,
    val targetId: String,
    val title: String,
    val message: String,
    val triggerAtMillis: Long,
    val leadMinutes: Int,
    val isEnabled: Boolean = true,
    val lastFiredKey: String? = null,
    val updatedAt: Long
)

// Relational projections

data class ClassTemplateWithDetails(
    @Embedded val template: ClassTemplateEntity,
    @Relation(
        parentColumn = "subjectId",
        entityColumn = "id"
    )
    val subject: SubjectEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(
            value = ClassTemplateTeacherCrossRef::class,
            parentColumn = "templateId",
            entityColumn = "teacherId"
        )
    )
    val teachers: List<TeacherEntity>
)

data class ClassOccurrenceWithDetails(
    @Embedded val occurrence: ClassOccurrenceEntity,
    @Relation(
        parentColumn = "subjectId",
        entityColumn = "id"
    )
    val subject: SubjectEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(
            value = ClassOccurrenceTeacherCrossRef::class,
            parentColumn = "occurrenceId",
            entityColumn = "teacherId"
        )
    )
    val teachers: List<TeacherEntity>,
    @Relation(
        parentColumn = "id",
        entityColumn = "occurrenceId"
    )
    val attendance: AttendanceEntity?
)

data class ExamWithDetails(
    @Embedded val exam: ExamEntity,
    @Relation(
        parentColumn = "subjectId",
        entityColumn = "id"
    )
    val subject: SubjectEntity,
    @Relation(
        parentColumn = "teacherId",
        entityColumn = "id"
    )
    val teacher: TeacherEntity?,
    @Relation(
        parentColumn = "id",
        entityColumn = "examId"
    )
    val topics: List<ExamTopicEntity>
)

data class AssignmentWithDetails(
    @Embedded val assignment: AssignmentEntity,
    @Relation(
        parentColumn = "subjectId",
        entityColumn = "id"
    )
    val subject: SubjectEntity,
    @Relation(
        parentColumn = "teacherId",
        entityColumn = "id"
    )
    val teacher: TeacherEntity?
)
