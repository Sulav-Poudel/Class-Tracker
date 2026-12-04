package com.example.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [
        StudentProfileEntity::class,
        SubjectEntity::class,
        TeacherEntity::class,
        SubjectTeacherCrossRef::class,
        ClassTemplateEntity::class,
        ClassTemplateTeacherCrossRef::class,
        ClassOccurrenceEntity::class,
        ClassOccurrenceTeacherCrossRef::class,
        DayRecordEntity::class,
        AttendanceEntity::class,
        AttendanceHistoryEntity::class,
        AssignmentEntity::class,
        ExamEntity::class,
        ExamTopicEntity::class,
        NoteEntity::class,
        ReminderEntity::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class BeiDatabase : RoomDatabase() {
    abstract fun beiDao(): BeiDao
}
