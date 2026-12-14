const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_neo_123";
const BOB_UID = "bob_neo_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validTimestamp() {
  return new Date(Date.now() - 2000);
}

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

test("Unauthenticated access is denied across user profile and subcollections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = validTimestamp();

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("tasks").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("tasks").doc("t1").set({
      title: "Unauthorized",
      description: "",
      category: "STUDY",
      priority: "HIGH",
      status: "TODO",
      dueEpochMillis: 0,
      reminderEnabled: false,
      recurrence: "NONE",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("UserProfile: owner create/update succeeds; ghost fields, future timestamps, and cross-user reads fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = validTimestamp();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Артём",
      gradeOrRole: "10А класс",
      avatarUri: "",
      onboardingCompleted: true,
      preferredCategories: ["STUDY", "HEALTH"],
      aiDataConsent: false,
      aiStyle: "BALANCED",
      themeMode: "GRAPHITE",
      uiDensity: "COMFORTABLE",
      notifyLessons: true,
      notifyHomework: true,
      notifyDeadlines: true,
      notifyEvents: false,
      notifyHabits: true,
      notifyTasks: true,
      reminderLeadMinutes: 15,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update allowed
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      aiDataConsent: true,
      themeMode: "AMOLED",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user read denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());

  // Ghost field denied
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Immutable createdAt mutation denied
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );
});

test("All user-scoped subcollections: owner CRUD succeeds and cross-user access fails", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = validTimestamp();

  // Lesson
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("lessons").doc("lesson_1").set({
      subject: "Математика",
      dayOfWeek: 1,
      startMinutes: 510,
      endMinutes: 555,
      room: "304",
      teacher: "Иванова Е.С.",
      status: "ACTIVE",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("lessons").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("lessons").get());

  // Homework
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("homework").doc("hw_1").set({
      subject: "Физика",
      title: "Задачи 14-18",
      description: "Параграф 12",
      dueEpochMillis: Date.now() + 86400000,
      completed: false,
      reminderEnabled: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("homework").doc("hw_1").update({
      completed: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Grade
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("grades").doc("grade_1").set({
      subject: "Математика",
      score: 5,
      maxScore: 5,
      weight: 1.5,
      note: "Контрольная работа",
      dateEpochMillis: Date.now(),
      createdAt: now,
      updatedAt: now,
    })
  );

  // Task
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_1").set({
      title: "Подготовить презентацию",
      description: "История XX века",
      category: "STUDY",
      priority: "HIGH",
      status: "TODO",
      dueEpochMillis: Date.now() + 86400000,
      reminderEnabled: true,
      recurrence: "NONE",
      createdAt: now,
      updatedAt: now,
    })
  );
  // Reject extra @DocumentId 'id' field on create
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_bad").set({
      id: "task_bad",
      title: "Invalid with id",
      description: "",
      category: "STUDY",
      priority: "LOW",
      status: "TODO",
      dueEpochMillis: 0,
      reminderEnabled: false,
      recurrence: "NONE",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Habit
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("habits").doc("habit_1").set({
      title: "Читать 20 минут",
      targetDaysPerWeek: 7,
      reminderMinutes: 1260,
      completedDates: ["2026-12-14"],
      currentStreak: 1,
      bestStreak: 1,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Note
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("notes").doc("note_1").set({
      title: "План проекта",
      content: "Собрать источники",
      category: "Учёба",
      colorTag: "EMERALD",
      pinned: true,
      checklistLines: ["0|Найти литературу", "1|Создать структуру"],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Goal
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("goals").doc("goal_1").set({
      title: "Сдать экзамен на 90+",
      description: "Системная подготовка",
      category: "STUDY",
      targetDateEpochMillis: Date.now() + 2592000000,
      milestoneLines: ["1|Пройти пробник", "0|Повторить тригонометрию"],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Calendar Event
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("events").doc("event_1").set({
      title: "Олимпиада по информатике",
      description: "Онлайн-этап",
      startEpochMillis: Date.now() + 3600000,
      endEpochMillis: Date.now() + 7200000,
      category: "STUDY",
      reminderEnabled: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Tampered future timestamp rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("events").doc("event_future").set({
      title: "Future timestamp",
      description: "",
      startEpochMillis: 1000,
      endEpochMillis: 2000,
      category: "OTHER",
      reminderEnabled: false,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Cross-user update denied
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_1").update({
      title: "Hijacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
