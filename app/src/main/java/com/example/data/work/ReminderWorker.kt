package com.example.data.work

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.BeiApplication
import com.example.MainActivity
import com.example.R
import com.example.data.local.BeiDao
import com.example.data.local.ReminderEntity
import com.example.data.preferences.ReminderSettings
import com.example.data.preferences.UserPreferencesRepository
import com.example.domain.model.AssignmentStatus
import com.example.domain.model.ReminderTargetType
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

@HiltWorker
class ReminderWorker @AssistedInject constructor(
    @Assisted private val appContext: Context,
    @Assisted params: WorkerParameters,
    private val dao: BeiDao,
    private val prefs: UserPreferencesRepository
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val settings = prefs.reminderSettings.first()
        if (!settings.remindersEnabled) return Result.success()

        val nepalZone = ZoneId.of("Asia/Kathmandu")
        val nowZoned = Instant.now().atZone(nepalZone)
        val nowMillis = nowZoned.toInstant().toEpochMilli()

        val existingReminders = dao.getRemindersOnce().associateBy { "${it.targetType.name}_${it.targetId}" }
        val subjects = dao.getSubjectsOnce().associateBy { it.id }

        // 1. Class reminders
        val today = nowZoned.toLocalDate()
        val todayStr = today.toString()
        val dayRecord = dao.getDayRecordOnce(todayStr)
        if (dayRecord?.isNoClassDay != true) {
            val todayClasses = dao.getOccurrencesOnce().filter { it.date == todayStr && !it.isCancelled }
            for (occ in todayClasses) {
                val startLocalTime = runCatching { LocalTime.parse(occ.startTime) }.getOrNull() ?: continue
                val classStart = LocalDateTime.of(today, startLocalTime).atZone(nepalZone)
                val minutesUntil = ChronoUnit.MINUTES.between(nowZoned, classStart)
                if (minutesUntil in 0..settings.classLeadMinutes.toLong()) {
                    val key = "CLASS_${occ.id}_$todayStr"
                    val existing = existingReminders["CLASS_${occ.id}"]
                    if (existing?.lastFiredKey != key && (existing?.isEnabled != false)) {
                        val subjectName = subjects[occ.subjectId]?.shortName ?: "Class"
                        val title = "Upcoming $subjectName (${occ.classType.label})"
                        val msg = "Starts at ${occ.startTime} in ${occ.room.ifBlank { "scheduled room" }}"
                        fireNotification(
                            notificationId = occ.id.hashCode(),
                            channelId = BeiApplication.CHANNEL_CLASS_REMINDERS,
                            title = title,
                            message = msg
                        )
                        dao.upsertReminder(
                            ReminderEntity(
                                id = existing?.id ?: "rem_class_${occ.id}",
                                targetType = ReminderTargetType.CLASS,
                                targetId = occ.id,
                                title = title,
                                message = msg,
                                triggerAtMillis = classStart.toInstant().toEpochMilli(),
                                leadMinutes = settings.classLeadMinutes,
                                isEnabled = true,
                                lastFiredKey = key,
                                updatedAt = nowMillis
                            )
                        )
                    }
                }
            }
        }

        // 2. Assignment deadline reminders
        val assignments = dao.getAssignmentsOnce().filter { it.status != AssignmentStatus.SUBMITTED }
        for (asg in assignments) {
            val due = runCatching { LocalDate.parse(asg.dueDate) }.getOrNull() ?: continue
            val dueEnd = LocalDateTime.of(due, LocalTime.of(23, 59)).atZone(nepalZone)
            val hoursUntil = ChronoUnit.HOURS.between(nowZoned, dueEnd)
            if (hoursUntil in 0..settings.assignmentLeadHours.toLong()) {
                val key = "ASG_${asg.id}_${asg.dueDate}"
                val existing = existingReminders["ASSIGNMENT_${asg.id}"]
                if (existing?.lastFiredKey != key && (existing?.isEnabled != false)) {
                    val subjectName = subjects[asg.subjectId]?.shortName ?: "Assignment"
                    val title = "Assignment Due: ${asg.title}"
                    val msg = "$subjectName due on ${asg.dueDate} (${asg.status.label})"
                    fireNotification(
                        notificationId = asg.id.hashCode(),
                        channelId = BeiApplication.CHANNEL_TASK_EXAMS,
                        title = title,
                        message = msg
                    )
                    dao.upsertReminder(
                        ReminderEntity(
                            id = existing?.id ?: "rem_asg_${asg.id}",
                            targetType = ReminderTargetType.ASSIGNMENT,
                            targetId = asg.id,
                            title = title,
                            message = msg,
                            triggerAtMillis = dueEnd.toInstant().toEpochMilli(),
                            leadMinutes = settings.assignmentLeadHours * 60,
                            isEnabled = true,
                            lastFiredKey = key,
                            updatedAt = nowMillis
                        )
                    )
                }
            }
        }

        // 3. Exam / test / quiz reminders
        val exams = dao.getExamsOnce()
        for (exam in exams) {
            val examDate = runCatching { LocalDate.parse(exam.date) }.getOrNull() ?: continue
            val daysUntil = ChronoUnit.DAYS.between(today, examDate)
            if (daysUntil in 0..settings.examLeadDays.toLong()) {
                val key = "EXAM_${exam.id}_${exam.date}_$daysUntil"
                val existing = existingReminders["EXAM_${exam.id}"]
                if (existing?.lastFiredKey != key && (existing?.isEnabled != false)) {
                    val subjectName = subjects[exam.subjectId]?.shortName ?: "Exam"
                    val title = "Upcoming ${exam.type.label}: ${exam.title}"
                    val msg = "$subjectName on ${exam.date} at ${exam.time}" +
                        if (exam.venue.isNotBlank()) " (${exam.venue})" else ""
                    fireNotification(
                        notificationId = exam.id.hashCode(),
                        channelId = BeiApplication.CHANNEL_TASK_EXAMS,
                        title = title,
                        message = msg
                    )
                    dao.upsertReminder(
                        ReminderEntity(
                            id = existing?.id ?: "rem_exam_${exam.id}",
                            targetType = ReminderTargetType.EXAM,
                            targetId = exam.id,
                            title = title,
                            message = msg,
                            triggerAtMillis = examDate.atStartOfDay(nepalZone).toInstant().toEpochMilli(),
                            leadMinutes = settings.examLeadDays * 24 * 60,
                            isEnabled = true,
                            lastFiredKey = key,
                            updatedAt = nowMillis
                        )
                    )
                }
            }
        }

        return Result.success()
    }

    private fun fireNotification(
        notificationId: Int,
        channelId: String,
        title: String,
        message: String
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val intent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            appContext,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(appContext, channelId)
            .setSmallIcon(R.drawable.ic_stat_register)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(appContext).notify(notificationId, notification)
        }
    }
}
