package com.example.data.remote

import com.example.data.local.*
import com.example.data.preferences.UserPreferencesRepository
import com.example.domain.model.*
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

data class SyncOutcome(
    val pushedCount: Int,
    val pulledCount: Int,
    val message: String
)

@Singleton
class FirestoreSyncManager @Inject constructor(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth,
    private val dao: BeiDao,
    private val prefs: UserPreferencesRepository
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Google Sign-In is required before cloud sync.")

    suspend fun syncAll(): Result<SyncOutcome> {
        var currentPath = "users"
        return try {
            val uid = requireUserId()
            val userDoc = db.collection("users").document(uid)
            var pushed = 0
            var pulled = 0

            // 1. Profile
            currentPath = "users/$uid/profile/primary"
            val profileRef = userDoc.collection("profile").document("primary")
            val remoteProfileSnap = profileRef.get().await()
            val localProfile = dao.getStudentProfile()
            val remoteProfileUpdatedAt = (remoteProfileSnap.get("localUpdatedAt") as? Number)?.toLong() ?: 0L
            if (localProfile != null && (!remoteProfileSnap.exists() || localProfile.updatedAt > remoteProfileUpdatedAt)) {
                val payload = mapOf(
                    "userId" to uid,
                    "program" to localProfile.program,
                    "batch" to localProfile.batch,
                    "section" to localProfile.section,
                    "groupName" to localProfile.groupName,
                    "timezoneId" to localProfile.timezoneId,
                    "semesterStartDate" to localProfile.semesterStartDate,
                    "semesterEndDate" to localProfile.semesterEndDate,
                    "attendanceTargetPercent" to localProfile.attendanceTargetPercent,
                    "localUpdatedAt" to localProfile.updatedAt,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!remoteProfileSnap.exists()) {
                    profileRef.set(payload + ("createdAt" to FieldValue.serverTimestamp())).await()
                } else {
                    profileRef.update(payload).await()
                }
                pushed++
            } else if (remoteProfileSnap.exists() && (localProfile == null || remoteProfileUpdatedAt > localProfile.updatedAt)) {
                val data = remoteProfileSnap.data.orEmpty()
                dao.upsertStudentProfile(
                    StudentProfileEntity(
                        id = "primary_student",
                        program = (data["program"] as? String).orEmpty().ifBlank { localProfile?.program ?: "BEI" },
                        batch = (data["batch"] as? String).orEmpty().ifBlank { "2083" },
                        section = (data["section"] as? String).orEmpty().ifBlank { "AB" },
                        groupName = (data["groupName"] as? String).orEmpty().ifBlank { "B" },
                        timezoneId = (data["timezoneId"] as? String).orEmpty().ifBlank { "Asia/Kathmandu" },
                        semesterStartDate = (data["semesterStartDate"] as? String).orEmpty().ifBlank { SeedDataInitializer.SEMESTER_START_STR },
                        semesterEndDate = (data["semesterEndDate"] as? String).orEmpty().ifBlank { SeedDataInitializer.SEMESTER_END_STR },
                        attendanceTargetPercent = (data["attendanceTargetPercent"] as? Number)?.toDouble() ?: 75.0,
                        updatedAt = remoteProfileUpdatedAt
                    )
                )
                pulled++
            }

            // 2. Subjects
            currentPath = "users/$uid/subjects"
            val remoteSubjects = userDoc.collection("subjects").get().await().documents.associateBy { it.id }
            val localSubjects = dao.getSubjectsOnce()
            val localSubjMap = localSubjects.associateBy { it.id }
            for (subj in localSubjects) {
                val remote = remoteSubjects[subj.id]
                val remoteTs = (remote?.get("localUpdatedAt") as? Number)?.toLong() ?: 0L
                if (remote == null || subj.updatedAt > remoteTs) {
                    val ref = userDoc.collection("subjects").document(subj.id)
                    val map = mapOf(
                        "userId" to uid,
                        "code" to subj.code,
                        "name" to subj.name,
                        "shortName" to subj.shortName,
                        "lectureEnabled" to subj.hasLecture,
                        "labEnabled" to subj.hasLab,
                        "notes" to subj.notes,
                        "localUpdatedAt" to subj.updatedAt,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (remote == null) ref.set(map + ("createdAt" to FieldValue.serverTimestamp())).await()
                    else ref.update(map).await()
                    pushed++
                }
            }
            for ((id, doc) in remoteSubjects) {
                val remoteTs = (doc.get("localUpdatedAt") as? Number)?.toLong() ?: 0L
                val local = localSubjMap[id]
                if (local == null || remoteTs > local.updatedAt) {
                    val data = doc.data.orEmpty()
                    dao.upsertSubject(
                        SubjectEntity(
                            id = id,
                            code = (data["code"] as? String).orEmpty(),
                            name = (data["name"] as? String).orEmpty(),
                            shortName = (data["shortName"] as? String).orEmpty(),
                            hasLecture = (data["lectureEnabled"] as? Boolean) ?: true,
                            hasLab = (data["labEnabled"] as? Boolean) ?: false,
                            notes = (data["notes"] as? String).orEmpty(),
                            updatedAt = remoteTs
                        )
                    )
                    pulled++
                }
            }

            // 3. Teachers
            currentPath = "users/$uid/teachers"
            val remoteTeachers = userDoc.collection("teachers").get().await().documents.associateBy { it.id }
            val localTeachers = dao.getTeachersOnce()
            val localTeacherMap = localTeachers.associateBy { it.id }
            for (teacher in localTeachers) {
                val remote = remoteTeachers[teacher.id]
                val remoteTs = (remote?.get("localUpdatedAt") as? Number)?.toLong() ?: 0L
                if (remote == null || teacher.updatedAt > remoteTs) {
                    val ref = userDoc.collection("teachers").document(teacher.id)
                    val map = mapOf(
                        "userId" to uid,
                        "canonicalName" to teacher.canonicalName,
                        "aliases" to teacher.aliases,
                        "sourceNote" to teacher.sourceNote,
                        "archived" to teacher.isArchived,
                        "localUpdatedAt" to teacher.updatedAt,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (remote == null) ref.set(map + ("createdAt" to FieldValue.serverTimestamp())).await()
                    else ref.update(map).await()
                    pushed++
                }
            }
            for ((id, doc) in remoteTeachers) {
                val remoteTs = (doc.get("localUpdatedAt") as? Number)?.toLong() ?: 0L
                val local = localTeacherMap[id]
                if (local == null || remoteTs > local.updatedAt) {
                    val data = doc.data.orEmpty()
                    dao.upsertTeacher(
                        TeacherEntity(
                            id = id,
                            canonicalName = (data["canonicalName"] as? String).orEmpty(),
                            aliases = (data["aliases"] as? String).orEmpty(),
                            sourceNote = (data["sourceNote"] as? String).orEmpty(),
                            isArchived = (data["archived"] as? Boolean) ?: false,
                            updatedAt = remoteTs
                        )
                    )
                    pulled++
                }
            }

            // 4. DayRecords
            currentPath = "users/$uid/dayRecords"
            val remoteDays = userDoc.collection("dayRecords").get().await().documents.associateBy { it.id }
            val localDays = dao.getDayRecordsOnce()
            val localDayMap = localDays.associateBy { it.date }
            for (day in localDays) {
                val remote = remoteDays[day.date]
                val remoteTs = (remote?.get("localUpdatedAt") as? Number)?.toLong() ?: 0L
                if (remote == null || day.updatedAt > remoteTs) {
                    val ref = userDoc.collection("dayRecords").document(day.date)
                    val map = mapOf(
                        "userId" to uid,
                        "date" to day.date,
                        "noClassDay" to day.isNoClassDay,
                        "noClassReason" to day.noClassReason,
                        "remark" to day.remark,
                        "localUpdatedAt" to day.updatedAt,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (remote == null) ref.set(map + ("createdAt" to FieldValue.serverTimestamp())).await()
                    else ref.update(map).await()
                    pushed++
                }
            }
            for ((dateKey, doc) in remoteDays) {
                val remoteTs = (doc.get("localUpdatedAt") as? Number)?.toLong() ?: 0L
                val local = localDayMap[dateKey]
                if (local == null || remoteTs > local.updatedAt) {
                    val data = doc.data.orEmpty()
                    dao.upsertDayRecord(
                        DayRecordEntity(
                            date = dateKey,
                            isNoClassDay = (data["noClassDay"] as? Boolean) ?: false,
                            noClassReason = (data["noClassReason"] as? String).orEmpty(),
                            remark = (data["remark"] as? String).orEmpty(),
                            updatedAt = remoteTs
                        )
                    )
                    pulled++
                }
            }

            // 5. ClassOccurrences (sync custom/edited/marked occurrences to keep cloud writes compact)
            currentPath = "users/$uid/occurrences"
            val remoteOccs = userDoc.collection("occurrences").get().await().documents.associateBy { it.id }
            val localOccs = dao.getOccurrencesOnce()
            val occTeachersMap = dao.getOccurrenceTeacherCrossRefsOnce().groupBy { it.occurrenceId }
            val localOccMap = localOccs.associateBy { it.id }
            val attOccIds = dao.getAllAttendanceOnce().map { it.occurrenceId }.toSet()
            for (occ in localOccs) {
                val shouldSync = occ.isAdditional || occ.isCancelled || occ.notes.isNotBlank() ||
                    occ.id in attOccIds || remoteOccs.containsKey(occ.id)
                if (!shouldSync) continue
                val remote = remoteOccs[occ.id]
                val remoteTs = (remote?.get("localUpdatedAt") as? Number)?.toLong() ?: 0L
                if (remote == null || occ.updatedAt > remoteTs) {
                    val ref = userDoc.collection("occurrences").document(occ.id)
                    val teacherIds = occTeachersMap[occ.id].orEmpty().map { it.teacherId }.take(10)
                    val map = mapOf(
                        "userId" to uid,
                        "templateId" to occ.templateId,
                        "subjectId" to occ.subjectId,
                        "classType" to occ.classType.name,
                        "date" to occ.date,
                        "startTime" to occ.startTime,
                        "endTime" to occ.endTime,
                        "room" to occ.room,
                        "additional" to occ.isAdditional,
                        "cancelled" to occ.isCancelled,
                        "cancellationReason" to occ.cancellationReason,
                        "notes" to occ.notes,
                        "teacherIds" to teacherIds,
                        "localUpdatedAt" to occ.updatedAt,
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null }
                    if (remote == null) ref.set(map + ("createdAt" to FieldValue.serverTimestamp())).await()
                    else ref.update(map).await()
                    pushed++
                }
            }
            for ((id, doc) in remoteOccs) {
                val remoteTs = (doc.get("localUpdatedAt") as? Number)?.toLong() ?: 0L
                val local = localOccMap[id]
                if (local == null || remoteTs > local.updatedAt) {
                    val data = doc.data.orEmpty()
                    val teacherIds = (data["teacherIds"] as? List<*>)?.mapNotNull { it as? String }.orEmpty()
                    dao.saveOccurrenceWithTeachers(
                        ClassOccurrenceEntity(
                            id = id,
                            templateId = data["templateId"] as? String,
                            subjectId = (data["subjectId"] as? String).orEmpty(),
                            classType = ClassType.fromRaw(data["classType"] as? String),
                            date = (data["date"] as? String).orEmpty(),
                            startTime = (data["startTime"] as? String).orEmpty(),
                            endTime = (data["endTime"] as? String).orEmpty(),
                            room = (data["room"] as? String).orEmpty(),
                            isAdditional = (data["additional"] as? Boolean) ?: false,
                            isCancelled = (data["cancelled"] as? Boolean) ?: false,
                            cancellationReason = (data["cancellationReason"] as? String).orEmpty(),
                            notes = (data["notes"] as? String).orEmpty(),
                            updatedAt = remoteTs
                        ),
                        teacherIds
                    )
                    pulled++
                }
            }

            // 6. Attendances
            currentPath = "users/$uid/attendances"
            val remoteAtts = userDoc.collection("attendances").get().await().documents.associateBy { it.id }
            val localAtts = dao.getAllAttendanceOnce()
            val localAttMap = localAtts.associateBy { it.id }
            for (att in localAtts) {
                val remote = remoteAtts[att.id]
                val remoteTs = (remote?.get("localUpdatedAt") as? Number)?.toLong() ?: 0L
                if (remote == null || att.updatedAt > remoteTs) {
                    val ref = userDoc.collection("attendances").document(att.id)
                    val map = mapOf(
                        "userId" to uid,
                        "occurrenceId" to att.occurrenceId,
                        "status" to att.status.name,
                        "markedAt" to att.markedAt,
                        "localUpdatedAt" to att.updatedAt,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (remote == null) ref.set(map + ("createdAt" to FieldValue.serverTimestamp())).await()
                    else ref.update(map).await()
                    pushed++
                }
            }
            for ((id, doc) in remoteAtts) {
                val remoteTs = (doc.get("localUpdatedAt") as? Number)?.toLong() ?: 0L
                val local = localAttMap[id]
                if (local == null || remoteTs > local.updatedAt) {
                    val data = doc.data.orEmpty()
                    val occId = (data["occurrenceId"] as? String).orEmpty()
                    if (occId.isNotBlank()) {
                        dao.upsertAttendance(
                            AttendanceEntity(
                                id = id,
                                occurrenceId = occId,
                                status = AttendanceStatus.fromRaw(data["status"] as? String),
                                markedAt = (data["markedAt"] as? Number)?.toLong() ?: remoteTs,
                                updatedAt = remoteTs
                            )
                        )
                        pulled++
                    }
                }
            }

            // 7. Assignments
            currentPath = "users/$uid/assignments"
            val remoteAsgs = userDoc.collection("assignments").get().await().documents.associateBy { it.id }
            val localAsgs = dao.getAssignmentsOnce()
            val localAsgMap = localAsgs.associateBy { it.id }
            for (asg in localAsgs) {
                val remote = remoteAsgs[asg.id]
                val remoteTs = (remote?.get("localUpdatedAt") as? Number)?.toLong() ?: 0L
                if (remote == null || asg.updatedAt > remoteTs) {
                    val ref = userDoc.collection("assignments").document(asg.id)
                    val map = mapOf(
                        "userId" to uid,
                        "title" to asg.title,
                        "subjectId" to asg.subjectId,
                        "teacherId" to asg.teacherId,
                        "description" to asg.description,
                        "assignedDate" to asg.assignedDate,
                        "dueDate" to asg.dueDate,
                        "priority" to asg.priority.name,
                        "status" to asg.status.name,
                        "submittedAt" to asg.submittedAt,
                        "remarks" to asg.remarks,
                        "localUpdatedAt" to asg.updatedAt,
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null }
                    if (remote == null) ref.set(map + ("createdAt" to FieldValue.serverTimestamp())).await()
                    else ref.update(map).await()
                    pushed++
                }
            }
            for ((id, doc) in remoteAsgs) {
                val remoteTs = (doc.get("localUpdatedAt") as? Number)?.toLong() ?: 0L
                val local = localAsgMap[id]
                if (local == null || remoteTs > local.updatedAt) {
                    val data = doc.data.orEmpty()
                    dao.upsertAssignment(
                        AssignmentEntity(
                            id = id,
                            title = (data["title"] as? String).orEmpty(),
                            subjectId = (data["subjectId"] as? String).orEmpty(),
                            teacherId = data["teacherId"] as? String,
                            description = (data["description"] as? String).orEmpty(),
                            assignedDate = (data["assignedDate"] as? String).orEmpty(),
                            dueDate = (data["dueDate"] as? String).orEmpty(),
                            priority = AssignmentPriority.fromRaw(data["priority"] as? String),
                            status = AssignmentStatus.fromRaw(data["status"] as? String),
                            submittedAt = (data["submittedAt"] as? Number)?.toLong(),
                            remarks = (data["remarks"] as? String).orEmpty(),
                            updatedAt = remoteTs
                        )
                    )
                    pulled++
                }
            }

            // 8. Exams & Topics
            currentPath = "users/$uid/exams"
            val remoteExams = userDoc.collection("exams").get().await().documents.associateBy { it.id }
            val localExams = dao.getExamsOnce()
            val localExamMap = localExams.associateBy { it.id }
            for (exam in localExams) {
                val remote = remoteExams[exam.id]
                val remoteTs = (remote?.get("localUpdatedAt") as? Number)?.toLong() ?: 0L
                if (remote == null || exam.updatedAt > remoteTs) {
                    val ref = userDoc.collection("exams").document(exam.id)
                    val map = mapOf(
                        "userId" to uid,
                        "title" to exam.title,
                        "type" to exam.type.name,
                        "subjectId" to exam.subjectId,
                        "teacherId" to exam.teacherId,
                        "date" to exam.date,
                        "time" to exam.time,
                        "venue" to exam.venue,
                        "syllabus" to exam.syllabus,
                        "remarks" to exam.remarks,
                        "localUpdatedAt" to exam.updatedAt,
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null }
                    if (remote == null) ref.set(map + ("createdAt" to FieldValue.serverTimestamp())).await()
                    else ref.update(map).await()
                    pushed++
                }
            }
            for ((id, doc) in remoteExams) {
                val remoteTs = (doc.get("localUpdatedAt") as? Number)?.toLong() ?: 0L
                val local = localExamMap[id]
                if (local == null || remoteTs > local.updatedAt) {
                    val data = doc.data.orEmpty()
                    dao.upsertExam(
                        ExamEntity(
                            id = id,
                            title = (data["title"] as? String).orEmpty(),
                            type = ExamType.fromRaw(data["type"] as? String),
                            subjectId = (data["subjectId"] as? String).orEmpty(),
                            teacherId = data["teacherId"] as? String,
                            date = (data["date"] as? String).orEmpty(),
                            time = (data["time"] as? String).orEmpty(),
                            venue = (data["venue"] as? String).orEmpty(),
                            syllabus = (data["syllabus"] as? String).orEmpty(),
                            remarks = (data["remarks"] as? String).orEmpty(),
                            updatedAt = remoteTs
                        )
                    )
                    pulled++
                }
            }

            currentPath = "users/$uid/examTopics"
            val remoteTopics = userDoc.collection("examTopics").get().await().documents.associateBy { it.id }
            val localTopics = dao.getExamTopicsOnce()
            val localTopicMap = localTopics.associateBy { it.id }
            for (topic in localTopics) {
                val remote = remoteTopics[topic.id]
                val remoteTs = (remote?.get("localUpdatedAt") as? Number)?.toLong() ?: 0L
                if (remote == null || topic.updatedAt > remoteTs) {
                    val ref = userDoc.collection("examTopics").document(topic.id)
                    val map = mapOf(
                        "userId" to uid,
                        "examId" to topic.examId,
                        "title" to topic.title,
                        "status" to topic.status.name,
                        "revisionNotes" to topic.revisionNotes,
                        "localUpdatedAt" to topic.updatedAt,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (remote == null) ref.set(map + ("createdAt" to FieldValue.serverTimestamp())).await()
                    else ref.update(map).await()
                    pushed++
                }
            }
            for ((id, doc) in remoteTopics) {
                val remoteTs = (doc.get("localUpdatedAt") as? Number)?.toLong() ?: 0L
                val local = localTopicMap[id]
                if (local == null || remoteTs > local.updatedAt) {
                    val data = doc.data.orEmpty()
                    dao.upsertExamTopic(
                        ExamTopicEntity(
                            id = id,
                            examId = (data["examId"] as? String).orEmpty(),
                            title = (data["title"] as? String).orEmpty(),
                            status = TopicStatus.fromRaw(data["status"] as? String),
                            revisionNotes = (data["revisionNotes"] as? String).orEmpty(),
                            updatedAt = remoteTs
                        )
                    )
                    pulled++
                }
            }

            // 9. Notes
            currentPath = "users/$uid/notes"
            val remoteNotes = userDoc.collection("notes").get().await().documents.associateBy { it.id }
            val localNotes = dao.getNotesOnce()
            val localNoteMap = localNotes.associateBy { it.id }
            for (note in localNotes) {
                val remote = remoteNotes[note.id]
                val remoteTs = (remote?.get("localUpdatedAt") as? Number)?.toLong() ?: 0L
                if (remote == null || note.updatedAt > remoteTs) {
                    val ref = userDoc.collection("notes").document(note.id)
                    val map = mapOf(
                        "userId" to uid,
                        "targetType" to note.targetType.name,
                        "targetId" to note.targetId,
                        "title" to note.title,
                        "content" to note.content,
                        "localCreatedAt" to note.createdAt,
                        "localUpdatedAt" to note.updatedAt,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (remote == null) ref.set(map + ("createdAt" to FieldValue.serverTimestamp())).await()
                    else ref.update(map).await()
                    pushed++
                }
            }
            for ((id, doc) in remoteNotes) {
                val remoteTs = (doc.get("localUpdatedAt") as? Number)?.toLong() ?: 0L
                val local = localNoteMap[id]
                if (local == null || remoteTs > local.updatedAt) {
                    val data = doc.data.orEmpty()
                    dao.upsertNote(
                        NoteEntity(
                            id = id,
                            targetType = NoteTargetType.fromRaw(data["targetType"] as? String),
                            targetId = (data["targetId"] as? String).orEmpty(),
                            title = (data["title"] as? String).orEmpty(),
                            content = (data["content"] as? String).orEmpty(),
                            createdAt = (data["localCreatedAt"] as? Number)?.toLong() ?: remoteTs,
                            updatedAt = remoteTs
                        )
                    )
                    pulled++
                }
            }

            val now = System.currentTimeMillis()
            val summaryMsg = "Synced: $pushed pushed, $pulled pulled"
            prefs.updateSyncStatus(now, summaryMsg)
            Result.success(SyncOutcome(pushed, pulled, summaryMsg))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, currentPath)
            prefs.updateSyncStatus(System.currentTimeMillis(), "Sync error: ${e.localizedMessage ?: "Failed"}")
            Result.failure(e)
        }
    }
}
