package com.example.data.repository

import com.example.data.local.*
import com.example.domain.engine.ExistingSlotSnapshot
import com.example.domain.engine.IcsImportMatch
import com.example.domain.engine.IcsRoutineParser
import com.example.domain.engine.RecurringTemplateSpec
import com.example.domain.engine.TimetableGenerator
import com.example.domain.model.*
import kotlinx.coroutines.flow.Flow
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AcademicRepository @Inject constructor(
    private val dao: BeiDao
) {
    suspend fun ensureSeeded() {
        SeedDataInitializer.populateIfEmpty(dao)
    }

    // --- Flows ---
    fun observeStudentProfile(): Flow<StudentProfileEntity?> = dao.observeStudentProfile()
    fun observeSubjects(): Flow<List<SubjectEntity>> = dao.observeSubjects()
    fun observeAllTeachers(): Flow<List<TeacherEntity>> = dao.observeAllTeachers()
    fun observeActiveTeachers(): Flow<List<TeacherEntity>> = dao.observeActiveTeachers()
    fun observeSubjectTeacherCrossRefs(): Flow<List<SubjectTeacherCrossRef>> = dao.observeSubjectTeacherCrossRefs()
    fun observeActiveTemplates(): Flow<List<ClassTemplateWithDetails>> = dao.observeActiveTemplatesWithDetails()
    fun observeAllTemplates(): Flow<List<ClassTemplateWithDetails>> = dao.observeAllTemplatesWithDetails()
    fun observeOccurrencesForDate(date: String): Flow<List<ClassOccurrenceWithDetails>> = dao.observeOccurrencesForDate(date)
    fun observeOccurrencesInRange(startDate: String, endDate: String): Flow<List<ClassOccurrenceWithDetails>> =
        dao.observeOccurrencesInRange(startDate, endDate)
    fun observeAllOccurrences(): Flow<List<ClassOccurrenceWithDetails>> = dao.observeAllOccurrencesWithDetails()
    fun observeOccurrenceById(id: String): Flow<ClassOccurrenceWithDetails?> = dao.observeOccurrenceById(id)
    fun observeDayRecord(date: String): Flow<DayRecordEntity?> = dao.observeDayRecord(date)
    fun observeAllDayRecords(): Flow<List<DayRecordEntity>> = dao.observeAllDayRecords()
    fun observeAttendanceHistory(occurrenceId: String): Flow<List<AttendanceHistoryEntity>> =
        dao.observeAttendanceHistory(occurrenceId)
    fun observeAllAssignments(): Flow<List<AssignmentWithDetails>> = dao.observeAllAssignments()
    fun observeAllExams(): Flow<List<ExamWithDetails>> = dao.observeAllExamsWithDetails()
    fun observeExam(examId: String): Flow<ExamWithDetails?> = dao.observeExamWithDetails(examId)
    fun observeAllNotes(): Flow<List<NoteEntity>> = dao.observeAllNotes()
    fun observeNotesForTarget(targetType: NoteTargetType, targetId: String): Flow<List<NoteEntity>> =
        dao.observeNotesForTarget(targetType.name, targetId)
    fun searchNotes(query: String): Flow<List<NoteEntity>> = dao.searchNotes(query)
    fun observeAllReminders(): Flow<List<ReminderEntity>> = dao.observeAllReminders()

    // --- Profile ---
    suspend fun updateStudentProfile(profile: StudentProfileEntity) {
        dao.upsertStudentProfile(profile.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun updateAttendanceTarget(targetPercent: Double) {
        val current = dao.getStudentProfile() ?: SeedDataInitializer.createInitialStudentProfile(System.currentTimeMillis())
        dao.upsertStudentProfile(
            current.copy(
                attendanceTargetPercent = targetPercent.coerceIn(1.0, 100.0),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    // --- Subjects & Teachers ---
    suspend fun saveSubject(
        id: String?,
        code: String,
        name: String,
        shortName: String,
        hasLecture: Boolean,
        hasLab: Boolean,
        notes: String
    ): SubjectEntity {
        val now = System.currentTimeMillis()
        val entity = SubjectEntity(
            id = id ?: "subj_${UUID.randomUUID()}",
            code = code.trim(),
            name = name.trim(),
            shortName = shortName.trim().ifBlank { name.trim() },
            hasLecture = hasLecture,
            hasLab = hasLab,
            notes = notes.trim(),
            updatedAt = now
        )
        dao.upsertSubject(entity)
        return entity
    }

    suspend fun saveTeacher(
        id: String?,
        canonicalName: String,
        aliases: String,
        sourceNote: String,
        subjectLinks: List<Pair<String, TeacherRoleType>> = emptyList()
    ): TeacherEntity {
        val now = System.currentTimeMillis()
        val existing = id?.let { tid -> dao.getTeachersOnce().firstOrNull { it.id == tid } }
        val entity = TeacherEntity(
            id = id ?: "t_${UUID.randomUUID()}",
            canonicalName = canonicalName.trim(),
            aliases = aliases.trim(),
            sourceNote = sourceNote.trim(),
            isArchived = existing?.isArchived ?: false,
            updatedAt = now
        )
        dao.upsertTeacher(entity)
        if (subjectLinks.isNotEmpty()) {
            dao.upsertSubjectTeacherCrossRefs(
                subjectLinks.map { (subjId, role) ->
                    SubjectTeacherCrossRef(subjectId = subjId, teacherId = entity.id, roleType = role)
                }
            )
        }
        return entity
    }

    suspend fun setTeacherArchived(teacher: TeacherEntity, archived: Boolean) {
        dao.upsertTeacher(teacher.copy(isArchived = archived, updatedAt = System.currentTimeMillis()))
    }

    // --- Recurring Class Templates (never silently corrupts historical attendance) ---
    suspend fun saveRecurringTemplate(
        templateId: String?,
        subjectId: String,
        classType: ClassType,
        dayOfWeek: DayOfWeek,
        startTime: String,
        endTime: String,
        room: String,
        effectiveStartDate: LocalDate,
        effectiveEndDate: LocalDate,
        applyChangesFromDate: LocalDate,
        teacherIds: List<String>,
        notes: String,
        sourceOrigin: String = "Manual"
    ): String {
        val now = System.currentTimeMillis()
        val id = templateId ?: "tpl_${UUID.randomUUID()}"
        val template = ClassTemplateEntity(
            id = id,
            subjectId = subjectId,
            classType = classType,
            dayOfWeek = dayOfWeek.value,
            startTime = startTime,
            endTime = endTime,
            room = room.trim(),
            effectiveStartDate = effectiveStartDate.toString(),
            effectiveEndDate = effectiveEndDate.toString(),
            isActive = true,
            sourceOrigin = sourceOrigin,
            notes = notes.trim(),
            updatedAt = now
        )
        dao.saveTemplateWithTeachers(template, teacherIds)

        // Remove only unmarked, non-cancelled, non-additional occurrences from applyChangesFromDate onward
        dao.deleteUnmarkedFutureOccurrencesForTemplate(id, applyChangesFromDate.toString())

        val existingKeys = dao.getExistingTemplateDateKeys()
            .filter { it.templateId == id }
            .map { it.templateId to LocalDate.parse(it.date) }
            .toSet()

        val specs = listOf(
            RecurringTemplateSpec(
                templateId = id,
                subjectId = subjectId,
                classType = classType,
                dayOfWeek = dayOfWeek,
                startTime = startTime,
                endTime = endTime,
                room = room.trim(),
                effectiveStartDate = effectiveStartDate,
                effectiveEndDate = effectiveEndDate,
                isActive = true,
                teacherIds = teacherIds,
                notes = notes.trim()
            )
        )
        val generated = TimetableGenerator.generateOccurrences(
            templates = specs,
            rangeStart = applyChangesFromDate,
            rangeEnd = effectiveEndDate,
            existingTemplateDateKeys = existingKeys,
            deterministicIds = false
        )
        if (generated.isNotEmpty()) {
            val occs = generated.map { gen ->
                ClassOccurrenceEntity(
                    id = gen.id,
                    templateId = gen.templateId,
                    subjectId = gen.subjectId,
                    classType = gen.classType,
                    date = gen.date.toString(),
                    startTime = gen.startTime,
                    endTime = gen.endTime,
                    room = gen.room,
                    isAdditional = false,
                    isCancelled = false,
                    cancellationReason = "",
                    notes = gen.notes,
                    updatedAt = now
                )
            }
            val refs = generated.flatMap { gen ->
                gen.teacherIds.map { tid -> ClassOccurrenceTeacherCrossRef(gen.id, tid) }
            }
            dao.upsertOccurrences(occs)
            dao.insertOccurrenceTeacherRefs(refs)
        }
        return id
    }

    suspend fun deleteRecurringTemplateFutureOnly(templateId: String, fromDate: LocalDate) {
        val existing = dao.getClassTemplatesOnce().firstOrNull { it.id == templateId } ?: return
        dao.deleteUnmarkedFutureOccurrencesForTemplate(templateId, fromDate.toString())
        dao.upsertClassTemplate(existing.copy(isActive = false, updatedAt = System.currentTimeMillis()))
    }

    // --- Occurrences (Individual & Additional Classes) ---
    suspend fun saveOccurrence(
        occurrenceId: String?,
        templateId: String?,
        subjectId: String,
        classType: ClassType,
        date: LocalDate,
        startTime: String,
        endTime: String,
        room: String,
        teacherIds: List<String>,
        isAdditional: Boolean,
        notes: String
    ): String {
        val now = System.currentTimeMillis()
        val existing = occurrenceId?.let { dao.getOccurrenceByIdOnce(it)?.occurrence }
        val id = occurrenceId ?: "occ_${UUID.randomUUID()}"
        val entity = ClassOccurrenceEntity(
            id = id,
            templateId = existing?.templateId ?: templateId,
            subjectId = subjectId,
            classType = classType,
            date = date.toString(),
            startTime = startTime,
            endTime = endTime,
            room = room.trim(),
            isAdditional = existing?.isAdditional ?: isAdditional,
            isCancelled = existing?.isCancelled ?: false,
            cancellationReason = existing?.cancellationReason ?: "",
            notes = notes.trim(),
            updatedAt = now
        )
        dao.saveOccurrenceWithTeachers(entity, teacherIds)
        return id
    }

    suspend fun deleteOccurrence(occurrenceId: String) {
        dao.deleteOccurrenceById(occurrenceId)
    }

    suspend fun setOccurrenceCancelled(occurrenceId: String, cancelled: Boolean, reason: String) {
        val existing = dao.getOccurrenceByIdOnce(occurrenceId)?.occurrence ?: return
        val now = System.currentTimeMillis()
        dao.upsertOccurrence(
            existing.copy(
                isCancelled = cancelled,
                cancellationReason = if (cancelled) reason.trim() else "",
                updatedAt = now
            )
        )
        if (cancelled) {
            val att = dao.getAttendanceForOccurrence(occurrenceId)
            if (att != null && att.status != AttendanceStatus.NO_CLASS && att.status != AttendanceStatus.UNMARKED) {
                dao.insertAttendanceHistory(
                    AttendanceHistoryEntity(
                        id = "ah_${UUID.randomUUID()}",
                        occurrenceId = occurrenceId,
                        previousStatus = att.status,
                        newStatus = AttendanceStatus.NO_CLASS,
                        reason = "Class cancelled: ${reason.trim()}".trim(),
                        changedAt = now
                    )
                )
            }
        }
    }

    suspend fun updateOccurrenceNotes(occurrenceId: String, notes: String) {
        val existing = dao.getOccurrenceByIdOnce(occurrenceId)?.occurrence ?: return
        dao.upsertOccurrence(existing.copy(notes = notes.trim(), updatedAt = System.currentTimeMillis()))
    }

    // --- Day Records (No-Class Days & Daily Remarks) ---
    suspend fun setNoClassDay(date: LocalDate, isNoClass: Boolean, reason: String) {
        val key = date.toString()
        val existing = dao.getDayRecordOnce(key)
        dao.upsertDayRecord(
            DayRecordEntity(
                date = key,
                isNoClassDay = isNoClass,
                noClassReason = if (isNoClass) reason.trim() else "",
                remark = existing?.remark.orEmpty(),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun saveDailyRemark(date: LocalDate, remark: String) {
        val key = date.toString()
        val existing = dao.getDayRecordOnce(key)
        dao.upsertDayRecord(
            DayRecordEntity(
                date = key,
                isNoClassDay = existing?.isNoClassDay ?: false,
                noClassReason = existing?.noClassReason.orEmpty(),
                remark = remark.trim(),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    // --- Attendance ---
    suspend fun markAttendance(
        occurrenceId: String,
        status: AttendanceStatus,
        reason: String = ""
    ) {
        val now = System.currentTimeMillis()
        dao.markAttendanceWithHistory(
            occurrenceId = occurrenceId,
            newStatus = status,
            reason = reason.trim(),
            nowMillis = now,
            attendanceId = "att_${occurrenceId}",
            historyId = "ah_${UUID.randomUUID()}"
        )
    }

    // --- Assignments ---
    suspend fun saveAssignment(
        id: String?,
        title: String,
        subjectId: String,
        teacherId: String?,
        description: String,
        assignedDate: LocalDate,
        dueDate: LocalDate,
        priority: AssignmentPriority,
        remarks: String
    ): AssignmentEntity {
        val now = System.currentTimeMillis()
        val existing = id?.let { dao.getAssignmentById(it) }
        val entity = AssignmentEntity(
            id = id ?: "asg_${UUID.randomUUID()}",
            title = title.trim(),
            subjectId = subjectId,
            teacherId = teacherId,
            description = description.trim(),
            assignedDate = assignedDate.toString(),
            dueDate = dueDate.toString(),
            priority = priority,
            status = existing?.status ?: AssignmentStatus.TO_DO,
            submittedAt = existing?.submittedAt,
            remarks = remarks.trim(),
            updatedAt = now
        )
        dao.upsertAssignment(entity)
        return entity
    }

    suspend fun updateAssignmentStatus(assignmentId: String, newStatus: AssignmentStatus) {
        val existing = dao.getAssignmentById(assignmentId) ?: return
        val now = System.currentTimeMillis()
        val submittedAt = when (newStatus) {
            AssignmentStatus.SUBMITTED -> existing.submittedAt ?: now
            AssignmentStatus.TO_DO, AssignmentStatus.DONE -> null
        }
        dao.upsertAssignment(
            existing.copy(
                status = newStatus,
                submittedAt = submittedAt,
                updatedAt = now
            )
        )
    }

    suspend fun deleteAssignmentIfAllowed(assignmentId: String): Boolean {
        return dao.deleteUnsubmittedAssignment(assignmentId) > 0
    }

    // --- Exams & Preparation Topics ---
    suspend fun saveExam(
        id: String?,
        title: String,
        type: ExamType,
        subjectId: String,
        teacherId: String?,
        date: LocalDate,
        time: String,
        venue: String,
        syllabus: String,
        remarks: String
    ): String {
        val now = System.currentTimeMillis()
        val examId = id ?: "exam_${UUID.randomUUID()}"
        dao.upsertExam(
            ExamEntity(
                id = examId,
                title = title.trim(),
                type = type,
                subjectId = subjectId,
                teacherId = teacherId,
                date = date.toString(),
                time = time.trim(),
                venue = venue.trim(),
                syllabus = syllabus.trim(),
                remarks = remarks.trim(),
                updatedAt = now
            )
        )
        return examId
    }

    suspend fun deleteExam(examId: String) {
        dao.deleteExamById(examId)
    }

    suspend fun saveExamTopic(
        id: String?,
        examId: String,
        title: String,
        status: TopicStatus,
        revisionNotes: String
    ) {
        dao.upsertExamTopic(
            ExamTopicEntity(
                id = id ?: "topic_${UUID.randomUUID()}",
                examId = examId,
                title = title.trim(),
                status = status,
                revisionNotes = revisionNotes.trim(),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteExamTopic(topicId: String) {
        dao.deleteExamTopicById(topicId)
    }

    // --- Notes ---
    suspend fun saveNote(
        id: String?,
        targetType: NoteTargetType,
        targetId: String,
        title: String,
        content: String
    ) {
        val now = System.currentTimeMillis()
        val existing = id?.let { nid -> dao.getNotesOnce().firstOrNull { it.id == nid } }
        dao.upsertNote(
            NoteEntity(
                id = id ?: "note_${UUID.randomUUID()}",
                targetType = targetType,
                targetId = targetId,
                title = title.trim(),
                content = content.trim(),
                createdAt = existing?.createdAt ?: now,
                updatedAt = now
            )
        )
    }

    suspend fun deleteNote(noteId: String) {
        dao.deleteNoteById(noteId)
    }

    // --- ICS Import & Deduplication ---
    suspend fun previewIcsImport(icsContent: String): List<IcsImportMatch> {
        val events = IcsRoutineParser.parse(icsContent)
        val templates = dao.getAllTemplatesWithDetailsOnce()
        val snapshots = templates.map { detail ->
            ExistingSlotSnapshot(
                templateId = detail.template.id,
                dayOfWeek = DayOfWeek.of(detail.template.dayOfWeek),
                startTime = detail.template.startTime,
                endTime = detail.template.endTime,
                subjectName = detail.subject.name,
                room = detail.template.room,
                teacherDisplay = detail.teachers.joinToString(", ") { it.canonicalName }
            )
        }
        return IcsRoutineParser.matchAgainstExistingTemplates(events, snapshots)
    }

    suspend fun importIcsRoutine(icsContent: String, updateMatchedMetadata: Boolean = true): Int {
        val matches = previewIcsImport(icsContent)
        if (matches.isEmpty()) return 0
        val now = System.currentTimeMillis()
        val subjects = dao.getSubjectsOnce().toMutableList()
        val teachers = dao.getTeachersOnce().toMutableList()
        var importedOrUpdated = 0

        for (match in matches) {
            val event = match.event
            val resolvedTeacherIds = event.teacherNames.map { rawName ->
                val existingTeacher = teachers.firstOrNull { t ->
                    t.canonicalName.equals(rawName, ignoreCase = true) ||
                        t.aliases.split(',').any { alias -> alias.trim().equals(rawName, ignoreCase = true) }
                }
                if (existingTeacher != null) {
                    existingTeacher.id
                } else {
                    val created = TeacherEntity(
                        id = "t_${UUID.randomUUID()}",
                        canonicalName = rawName,
                        aliases = rawName,
                        sourceNote = "Imported from ICS",
                        updatedAt = now
                    )
                    dao.upsertTeacher(created)
                    teachers += created
                    created.id
                }
            }

            if (match.matchedTemplateId != null) {
                if (updateMatchedMetadata) {
                    val existingTpl = dao.getClassTemplatesOnce().firstOrNull { it.id == match.matchedTemplateId }
                    if (existingTpl != null) {
                        val updatedOrigin = if (existingTpl.sourceOrigin.contains("ICS")) {
                            existingTpl.sourceOrigin
                        } else {
                            "${existingTpl.sourceOrigin} + ICS"
                        }
                        val noteAppend = listOfNotNull(
                            existingTpl.notes.takeIf { it.isNotBlank() },
                            match.discrepancyNote?.let { "ICS Note: $it" }
                        ).joinToString("\n")
                        dao.saveTemplateWithTeachers(
                            existingTpl.copy(
                                room = event.room.ifBlank { existingTpl.room },
                                sourceOrigin = updatedOrigin,
                                notes = noteAppend,
                                updatedAt = now
                            ),
                            resolvedTeacherIds.ifEmpty {
                                dao.getClassTemplateTeacherCrossRefsOnce()
                                    .filter { it.templateId == existingTpl.id }
                                    .map { it.teacherId }
                            }
                        )
                        importedOrUpdated++
                    }
                }
            } else {
                // New class slot not in existing timetable
                val matchedSubject = subjects.firstOrNull { s ->
                    event.summary.contains(s.name, ignoreCase = true) ||
                        event.summary.contains(s.shortName, ignoreCase = true)
                } ?: saveSubject(
                    id = null,
                    code = event.summary.take(6).uppercase(),
                    name = event.summary,
                    shortName = event.summary,
                    hasLecture = event.classType == ClassType.LECTURE,
                    hasLab = event.classType != ClassType.LECTURE,
                    notes = "Imported from ICS"
                ).also { subjects += it }

                if (event.isRecurringWeekly) {
                    saveRecurringTemplate(
                        templateId = null,
                        subjectId = matchedSubject.id,
                        classType = event.classType,
                        dayOfWeek = event.dayOfWeek,
                        startTime = event.startTime,
                        endTime = event.endTime,
                        room = event.room,
                        effectiveStartDate = event.startDate,
                        effectiveEndDate = event.endDate,
                        applyChangesFromDate = event.startDate,
                        teacherIds = resolvedTeacherIds,
                        notes = event.description,
                        sourceOrigin = "ICS Import"
                    )
                } else {
                    saveOccurrence(
                        occurrenceId = null,
                        templateId = null,
                        subjectId = matchedSubject.id,
                        classType = event.classType,
                        date = event.startDate,
                        startTime = event.startTime,
                        endTime = event.endTime,
                        room = event.room,
                        teacherIds = resolvedTeacherIds,
                        isAdditional = true,
                        notes = event.description
                    )
                }
                importedOrUpdated++
            }
        }
        return importedOrUpdated
    }
}
