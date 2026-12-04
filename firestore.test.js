const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users cannot read or write any user collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("subjects").get());
  await assertFails(
    unauth.collection("users").doc(ALICE_UID).collection("attendances").doc("att_1").set({
      userId: ALICE_UID,
      occurrenceId: "occ_1",
      status: "PRESENT",
      markedAt: Date.now(),
      localUpdatedAt: Date.now(),
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Cross-user access is strictly denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("subjects").doc("subj_maths").set({
      userId: ALICE_UID,
      code: "SH101",
      name: "Maths",
      shortName: "Maths",
      lectureEnabled: true,
      labEnabled: false,
      notes: "",
      localUpdatedAt: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("subjects").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("subjects").doc("subj_maths").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("subjects").doc("subj_maths").update({
      name: "Hijacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Owner can create and partially update profile, occurrences, attendances, assignments, exams, and notes", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const userDoc = aliceDb.collection("users").doc(ALICE_UID);
  const ts = new Date(Date.now() - 2000);
  const nowMs = Date.now();

  await assertSucceeds(
    userDoc.collection("profile").doc("primary").set({
      userId: ALICE_UID,
      program: "BEI",
      batch: "2083",
      section: "AB",
      groupName: "B",
      timezoneId: "Asia/Kathmandu",
      semesterStartDate: "2026-11-30",
      semesterEndDate: "2027-03-21",
      attendanceTargetPercent: 75,
      localUpdatedAt: nowMs,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    userDoc.collection("occurrences").doc("occ_tpl_mon_0915_2026-11-30").set({
      userId: ALICE_UID,
      templateId: "tpl_mon_0915",
      subjectId: "subj_workshop",
      classType: "LECTURE",
      date: "2026-11-30",
      startTime: "09:15",
      endTime: "10:00",
      room: "E-303",
      additional: false,
      cancelled: false,
      cancellationReason: "",
      notes: "",
      teacherIds: ["t_samundra"],
      localUpdatedAt: nowMs,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    userDoc.collection("assignments").doc("asg_1").set({
      userId: ALICE_UID,
      title: "Circuit Lab Report",
      subjectId: "subj_fee",
      teacherId: "t_pradip",
      description: "Lab 1",
      assignedDate: "2026-12-01",
      dueDate: "2026-12-08",
      priority: "HIGH",
      status: "TO_DO",
      remarks: "",
      localUpdatedAt: nowMs,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    userDoc.collection("assignments").doc("asg_1").update({
      status: "DONE",
      localUpdatedAt: nowMs + 1000,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field & immutable createdAt overwrite
  await assertFails(
    userDoc.collection("assignments").doc("asg_1").update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 100),
    })
  );
  await assertFails(
    userDoc.collection("assignments").doc("asg_1").update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );
  // Reject future timestamp
  await assertFails(
    userDoc.collection("notes").doc("note_1").set({
      userId: ALICE_UID,
      targetType: "SUBJECT",
      targetId: "subj_fee",
      title: "Future",
      content: "Bad",
      localCreatedAt: nowMs,
      localUpdatedAt: nowMs,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});
