package com.example.data.local

import androidx.room.TypeConverter
import com.example.domain.model.AssignmentPriority
import com.example.domain.model.AssignmentStatus
import com.example.domain.model.AttendanceStatus
import com.example.domain.model.ClassType
import com.example.domain.model.ExamType
import com.example.domain.model.NoteTargetType
import com.example.domain.model.ReminderTargetType
import com.example.domain.model.TeacherRoleType
import com.example.domain.model.TopicStatus

class Converters {
    @TypeConverter fun fromClassType(v: ClassType): String = v.name
    @TypeConverter fun toClassType(v: String?): ClassType = ClassType.fromRaw(v)

    @TypeConverter fun fromAttendanceStatus(v: AttendanceStatus): String = v.name
    @TypeConverter fun toAttendanceStatus(v: String?): AttendanceStatus = AttendanceStatus.fromRaw(v)

    @TypeConverter fun fromAssignmentPriority(v: AssignmentPriority): String = v.name
    @TypeConverter fun toAssignmentPriority(v: String?): AssignmentPriority = AssignmentPriority.fromRaw(v)

    @TypeConverter fun fromAssignmentStatus(v: AssignmentStatus): String = v.name
    @TypeConverter fun toAssignmentStatus(v: String?): AssignmentStatus = AssignmentStatus.fromRaw(v)

    @TypeConverter fun fromExamType(v: ExamType): String = v.name
    @TypeConverter fun toExamType(v: String?): ExamType = ExamType.fromRaw(v)

    @TypeConverter fun fromTopicStatus(v: TopicStatus): String = v.name
    @TypeConverter fun toTopicStatus(v: String?): TopicStatus = TopicStatus.fromRaw(v)

    @TypeConverter fun fromNoteTargetType(v: NoteTargetType): String = v.name
    @TypeConverter fun toNoteTargetType(v: String?): NoteTargetType = NoteTargetType.fromRaw(v)

    @TypeConverter fun fromReminderTargetType(v: ReminderTargetType): String = v.name
    @TypeConverter fun toReminderTargetType(v: String?): ReminderTargetType = ReminderTargetType.fromRaw(v)

    @TypeConverter fun fromTeacherRoleType(v: TeacherRoleType): String = v.name
    @TypeConverter fun toTeacherRoleType(v: String?): TeacherRoleType = TeacherRoleType.fromRaw(v)
}
