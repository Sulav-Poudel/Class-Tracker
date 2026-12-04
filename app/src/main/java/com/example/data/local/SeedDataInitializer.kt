package com.example.data.local

import com.example.domain.engine.RecurringTemplateSpec
import com.example.domain.engine.TimetableGenerator
import com.example.domain.model.ClassType
import com.example.domain.model.TeacherRoleType
import java.time.DayOfWeek
import java.time.LocalDate

object SeedDataInitializer {

    const val SEMESTER_START_STR = "2026-11-30"
    const val SEMESTER_END_STR = "2027-03-21"
    val SEMESTER_START: LocalDate = LocalDate.parse(SEMESTER_START_STR)
    val SEMESTER_END: LocalDate = LocalDate.parse(SEMESTER_END_STR)

    fun createInitialStudentProfile(now: Long): StudentProfileEntity = StudentProfileEntity(
        id = "primary_student",
        program = "Bachelor of Electronics, Communication and Information Engineering",
        batch = "2083",
        section = "AB",
        groupName = "B",
        timezoneId = "Asia/Kathmandu",
        semesterStartDate = SEMESTER_START_STR,
        semesterEndDate = SEMESTER_END_STR,
        attendanceTargetPercent = 75.0,
        updatedAt = now
    )

    fun createInitialSubjects(now: Long): List<SubjectEntity> = listOf(
        SubjectEntity("subj_workshop", "EW101", "Engineering Workshop", "Workshop", hasLecture = true, hasLab = false, updatedAt = now),
        SubjectEntity("subj_workshop_lab", "EW101L", "Workshop Lab", "Workshop Lab", hasLecture = false, hasLab = true, updatedAt = now),
        SubjectEntity("subj_fee", "EE101", "FEE", "FEE", hasLecture = true, hasLab = true, updatedAt = now),
        SubjectEntity("subj_computer", "CT101", "Computer", "Computer", hasLecture = true, hasLab = true, updatedAt = now),
        SubjectEntity("subj_maths", "SH101", "Maths", "Maths", hasLecture = true, hasLab = false, updatedAt = now),
        SubjectEntity("subj_physics", "SH102", "Physics", "Physics", hasLecture = true, hasLab = true, updatedAt = now),
        SubjectEntity("subj_drawing", "ME101", "Engineering Drawing", "Drawing", hasLecture = true, hasLab = true, updatedAt = now)
    )

    fun createInitialTeachers(now: Long): List<TeacherEntity> = listOf(
        TeacherEntity("t_samundra", "Samundra K.C.", aliases = "Samundra K.C.", sourceNote = "HTML & ICS: Samundra K.C.", updatedAt = now),
        TeacherEntity("t_pradip", "Pradip Prasad Sah", aliases = "P.P. Sah", sourceNote = "HTML: Pradip Prasad Sah (Lec), P.P. Sah (Lab)", updatedAt = now),
        TeacherEntity("t_ganesh", "Ganesh Kumal", aliases = "Ganesh Kumal", sourceNote = "HTML: Ganesh Kumal", updatedAt = now),
        TeacherEntity("t_sanjaya", "Sanjaya Parajuli", aliases = "Sanjaya Parajuli", sourceNote = "HTML: Sanjaya Parajuli (Lab)", updatedAt = now),
        TeacherEntity("t_bed", "Bed Prasad Pandey", aliases = "Bed Prasad Pandey", sourceNote = "HTML: Bed Prasad Pandey", updatedAt = now),
        TeacherEntity("t_manoj", "Dr. Manoj Kumar Thapa", aliases = "Dr. M.K. Thapa", sourceNote = "HTML: Dr. Manoj Kumar Thapa (Lec), Dr. M.K. Thapa (Lab)", updatedAt = now),
        TeacherEntity("t_bhupak", "Bhupak Lal Joshi", aliases = "B.L. Joshi", sourceNote = "HTML: Bhupak Lal Joshi (Lec), B.L. Joshi (Lab)", updatedAt = now),
        TeacherEntity("t_yubraj", "Yubraj Thapa", aliases = "Yubraj Thapa", sourceNote = "HTML: Yubraj Thapa", updatedAt = now),
        TeacherEntity("t_anup", "Anup Shrestha", aliases = "Anup Shrestha", sourceNote = "HTML: Anup Shrestha", updatedAt = now),
        TeacherEntity("t_pgajurel", "P. Gajurel", aliases = "P. Gajurel", sourceNote = "HTML: P. Gajurel (Lab)", updatedAt = now),
        TeacherEntity("t_hemanta", "Hemanta Raj Khanal", aliases = "Hemanta Raj Khanal", sourceNote = "HTML: Hemanta Raj Khanal", updatedAt = now),
        TeacherEntity("t_sabita", "Sabita Basyal", aliases = "Sabita Basyal", sourceNote = "HTML: Sabita Basyal", updatedAt = now),
        TeacherEntity("t_laxman", "Laxman Palikhel", aliases = "L. Palikhel", sourceNote = "HTML: L. Palikhel (Lab) / Laxman Palikhel (Lec) | ICS: Laxman Palikhel", updatedAt = now),
        TeacherEntity("t_manish", "Manish Upreti", aliases = "M. Upreti", sourceNote = "HTML: M. Upreti | ICS: Manish Upreti", updatedAt = now),
        TeacherEntity("t_gd_tuladhar", "G.D. Tuladhar", aliases = "G.D. Tuladhar", sourceNote = "HTML: G.D. Tuladhar (Lab)", updatedAt = now),
        TeacherEntity("t_sk_mastaran", "S.K. Mastaran", aliases = "S.K. Mastaran", sourceNote = "HTML: S.K. Mastaran (Lab)", updatedAt = now),
        TeacherEntity("t_rk_joshi", "R.K. Joshi", aliases = "R.K. Joshi", sourceNote = "HTML: R.K. Joshi (Lab)", updatedAt = now)
    )

    fun createInitialSubjectTeachers(): List<SubjectTeacherCrossRef> = listOf(
        SubjectTeacherCrossRef("subj_workshop", "t_samundra", TeacherRoleType.LECTURE),
        SubjectTeacherCrossRef("subj_workshop_lab", "t_gd_tuladhar", TeacherRoleType.LAB),
        SubjectTeacherCrossRef("subj_workshop_lab", "t_sk_mastaran", TeacherRoleType.LAB),
        SubjectTeacherCrossRef("subj_workshop_lab", "t_rk_joshi", TeacherRoleType.LAB),
        SubjectTeacherCrossRef("subj_fee", "t_pradip", TeacherRoleType.BOTH),
        SubjectTeacherCrossRef("subj_fee", "t_ganesh", TeacherRoleType.LECTURE),
        SubjectTeacherCrossRef("subj_fee", "t_sanjaya", TeacherRoleType.LAB),
        SubjectTeacherCrossRef("subj_computer", "t_anup", TeacherRoleType.BOTH),
        SubjectTeacherCrossRef("subj_computer", "t_pgajurel", TeacherRoleType.LAB),
        SubjectTeacherCrossRef("subj_maths", "t_hemanta", TeacherRoleType.LECTURE),
        SubjectTeacherCrossRef("subj_maths", "t_sabita", TeacherRoleType.LECTURE),
        SubjectTeacherCrossRef("subj_physics", "t_bed", TeacherRoleType.LECTURE),
        SubjectTeacherCrossRef("subj_physics", "t_manoj", TeacherRoleType.BOTH),
        SubjectTeacherCrossRef("subj_physics", "t_bhupak", TeacherRoleType.BOTH),
        SubjectTeacherCrossRef("subj_physics", "t_yubraj", TeacherRoleType.LECTURE),
        SubjectTeacherCrossRef("subj_drawing", "t_laxman", TeacherRoleType.BOTH),
        SubjectTeacherCrossRef("subj_drawing", "t_manish", TeacherRoleType.LAB)
    )

    data class TemplateSeed(
        val entity: ClassTemplateEntity,
        val teacherIds: List<String>
    )

    fun createInitialTemplates(now: Long): List<TemplateSeed> = listOf(
        // Monday
        TemplateSeed(
            ClassTemplateEntity("tpl_mon_0915", "subj_workshop", ClassType.LECTURE, 1, "09:15", "10:00", "E-303", SEMESTER_START_STR, SEMESTER_END_STR, true, "HTML + ICS (Deduplicated)", "", now),
            listOf("t_samundra")
        ),
        TemplateSeed(
            ClassTemplateEntity("tpl_mon_1000", "subj_fee", ClassType.LECTURE, 1, "10:00", "11:30", "E-303", SEMESTER_START_STR, SEMESTER_END_STR, true, "HTML", "", now),
            listOf("t_pradip")
        ),
        TemplateSeed(
            ClassTemplateEntity("tpl_mon_1130", "subj_physics", ClassType.LECTURE, 1, "11:30", "13:00", "E-303", SEMESTER_START_STR, SEMESTER_END_STR, true, "HTML", "", now),
            listOf("t_bed")
        ),
        TemplateSeed(
            ClassTemplateEntity("tpl_mon_1345", "subj_physics", ClassType.LAB, 1, "13:45", "15:15", "B-209", SEMESTER_START_STR, SEMESTER_END_STR, true, "HTML (B.L. Joshi, Dr. M.K. Thapa)", "", now),
            listOf("t_bhupak", "t_manoj")
        ),
        // Tuesday
        TemplateSeed(
            ClassTemplateEntity("tpl_tue_0915", "subj_computer", ClassType.LECTURE, 2, "09:15", "10:45", "E-303", SEMESTER_START_STR, SEMESTER_END_STR, true, "HTML", "", now),
            listOf("t_anup")
        ),
        TemplateSeed(
            ClassTemplateEntity("tpl_tue_1045", "subj_maths", ClassType.LECTURE, 2, "10:45", "12:15", "E-303", SEMESTER_START_STR, SEMESTER_END_STR, true, "HTML", "", now),
            listOf("t_hemanta")
        ),
        TemplateSeed(
            ClassTemplateEntity("tpl_tue_1300", "subj_physics", ClassType.LECTURE, 2, "13:00", "13:45", "E-303", SEMESTER_START_STR, SEMESTER_END_STR, true, "HTML", "", now),
            listOf("t_manoj")
        ),
        TemplateSeed(
            ClassTemplateEntity("tpl_tue_1345", "subj_drawing", ClassType.LECTURE, 2, "13:45", "15:15", "E-303", SEMESTER_START_STR, SEMESTER_END_STR, true, "HTML", "", now),
            listOf("t_laxman")
        ),
        // Wednesday
        TemplateSeed(
            ClassTemplateEntity("tpl_wed_0915", "subj_drawing", ClassType.PRACTICAL, 3, "09:15", "12:15", "F-102", SEMESTER_START_STR, SEMESTER_END_STR, true, "HTML (L. Palikhel, M. Upreti) + ICS (Laxman Palikhel, Manish Upreti)", "", now),
            listOf("t_laxman", "t_manish")
        ),
        TemplateSeed(
            ClassTemplateEntity("tpl_wed_1215", "subj_maths", ClassType.LECTURE, 3, "12:15", "13:45", "E-303", SEMESTER_START_STR, SEMESTER_END_STR, true, "HTML", "", now),
            listOf("t_sabita")
        ),
        TemplateSeed(
            ClassTemplateEntity("tpl_wed_1345", "subj_computer", ClassType.LAB, 3, "13:45", "16:00", "D-104", SEMESTER_START_STR, SEMESTER_END_STR, true, "HTML", "", now),
            listOf("t_anup", "t_pgajurel")
        ),
        // Thursday
        TemplateSeed(
            ClassTemplateEntity("tpl_thu_0915", "subj_workshop_lab", ClassType.LAB, 4, "09:15", "11:30", "A-Block", SEMESTER_START_STR, SEMESTER_END_STR, true, "HTML", "", now),
            listOf("t_gd_tuladhar", "t_sk_mastaran", "t_rk_joshi")
        ),
        TemplateSeed(
            ClassTemplateEntity("tpl_thu_1130", "subj_maths", ClassType.LECTURE, 4, "11:30", "12:15", "E-303", SEMESTER_START_STR, SEMESTER_END_STR, true, "HTML", "", now),
            listOf("t_sabita")
        ),
        TemplateSeed(
            ClassTemplateEntity("tpl_thu_1215", "subj_physics", ClassType.LECTURE, 4, "12:15", "13:00", "E-303", SEMESTER_START_STR, SEMESTER_END_STR, true, "HTML", "", now),
            listOf("t_bhupak")
        ),
        TemplateSeed(
            ClassTemplateEntity("tpl_thu_1345", "subj_fee", ClassType.LAB, 4, "13:45", "16:00", "D-107", SEMESTER_START_STR, SEMESTER_END_STR, true, "HTML (Sanjaya Parajuli, P.P. Sah)", "", now),
            listOf("t_sanjaya", "t_pradip")
        ),
        // Friday
        TemplateSeed(
            ClassTemplateEntity("tpl_fri_1215", "subj_fee", ClassType.LECTURE, 5, "12:15", "13:45", "E-303", SEMESTER_START_STR, SEMESTER_END_STR, true, "HTML", "", now),
            listOf("t_ganesh")
        ),
        TemplateSeed(
            ClassTemplateEntity("tpl_fri_1345", "subj_physics", ClassType.LECTURE, 5, "13:45", "14:30", "E-303", SEMESTER_START_STR, SEMESTER_END_STR, true, "HTML", "", now),
            listOf("t_yubraj")
        ),
        TemplateSeed(
            ClassTemplateEntity("tpl_fri_1430", "subj_computer", ClassType.LECTURE, 5, "14:30", "16:00", "E-303", SEMESTER_START_STR, SEMESTER_END_STR, true, "HTML", "", now),
            listOf("t_anup")
        )
    )

    suspend fun populateIfEmpty(dao: BeiDao, now: Long = System.currentTimeMillis()) {
        if (dao.countSubjects() > 0) return

        val profile = createInitialStudentProfile(now)
        val subjects = createInitialSubjects(now)
        val teachers = createInitialTeachers(now)
        val subjectTeachers = createInitialSubjectTeachers()
        val templateSeeds = createInitialTemplates(now)
        val templates = templateSeeds.map { it.entity }
        val templateTeachers = templateSeeds.flatMap { seed ->
            seed.teacherIds.map { tid -> ClassTemplateTeacherCrossRef(seed.entity.id, tid) }
        }

        val specs = templateSeeds.map { seed ->
            RecurringTemplateSpec(
                templateId = seed.entity.id,
                subjectId = seed.entity.subjectId,
                classType = seed.entity.classType,
                dayOfWeek = DayOfWeek.of(seed.entity.dayOfWeek),
                startTime = seed.entity.startTime,
                endTime = seed.entity.endTime,
                room = seed.entity.room,
                effectiveStartDate = LocalDate.parse(seed.entity.effectiveStartDate),
                effectiveEndDate = LocalDate.parse(seed.entity.effectiveEndDate),
                isActive = seed.entity.isActive,
                teacherIds = seed.teacherIds,
                notes = seed.entity.notes
            )
        }

        val generated = TimetableGenerator.generateOccurrences(
            templates = specs,
            rangeStart = SEMESTER_START,
            rangeEnd = SEMESTER_END,
            deterministicIds = true
        )

        val occurrences = generated.map { gen ->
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
        val occurrenceTeachers = generated.flatMap { gen ->
            gen.teacherIds.map { tid -> ClassOccurrenceTeacherCrossRef(gen.id, tid) }
        }

        dao.seedAllInitialData(
            profile = profile,
            subjects = subjects,
            teachers = teachers,
            subjectTeachers = subjectTeachers,
            templates = templates,
            templateTeachers = templateTeachers,
            occurrences = occurrences,
            occurrenceTeachers = occurrenceTeachers
        )
    }
}
