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

test("Unauthenticated access is denied across user profile and all subcollections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = validTimestamp();

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("tasks").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("memory_facts").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("ai_conversations").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("exams").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("memory_facts").doc("m1").set({
      category: "GOALS",
      content: "Unauthorized memory write",
      source: "manual",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("UserProfile 3.0: owner create/update with AI & memory prefs succeeds; ghost fields and cross-user reads fail", async () => {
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
      aiDataConsent: true,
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
      autoModelRouting: true,
      manualModelId: "gemini-4-hydrogen",
      defaultModelId: "gemini-4-hydrogen",
      complexModelId: "gemini-4-hydrogen",
      homeworkModelId: "gemini-4-hydrogen",
      visionModelId: "gemini-4-hydrogen",
      memoryEnabled: true,
      activeStudyMode: "TEACHER",
      includeGradesInAi: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update allowed
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      autoModelRouting: false,
      manualModelId: "gemini-3.5-flash-lite",
      memoryEnabled: true,
      activeStudyMode: "SOLVER",
      includeGradesInAi: true,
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

test("NEO LIFE 3.0 subcollections (exams, ai_conversations, ai_messages, memory_facts, memory_logs, linked notes) enforce owner isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = validTimestamp();

  // Exam
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("exams").doc("exam_1").set({
      subject: "Физика",
      title: "Контрольная по механике",
      examType: "TEST",
      dateEpochMillis: Date.now() + 172800000,
      room: "214",
      notes: "Повторить законы Ньютона",
      prepCompleted: false,
      reminderEnabled: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("exams").get());

  // AI Conversation
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("ai_conversations").doc("conv_1").set({
      title: "Разбор задачи по физике",
      studyMode: "SOLVER",
      linkedHomeworkId: "hw_1",
      lastModelId: "gemini-4-hydrogen",
      preview: "Помоги решить задачу №14",
      messageCount: 2,
      lastActivityMillis: Date.now(),
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("ai_conversations").get());

  // AI Message
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("ai_messages").doc("msg_1").set({
      conversationId: "conv_1",
      role: "user",
      text: "Объясни второй закон Ньютона",
      modelId: "gemini-4-hydrogen",
      studyMode: "TEACHER",
      attachmentSummary: "1 фото",
      clientTimestampMillis: Date.now(),
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("ai_messages").doc("msg_1").get());

  // NEO Memory Fact
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("memory_facts").doc("fact_1").set({
      category: "LEARNING_PREFS",
      content: "Предпочитает объяснения с наглядными примерами и пошаговыми формулами",
      source: "dialog",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("memory_facts").doc("fact_1").update({
      content: "Любит краткие объяснения по шагам",
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("memory_facts").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("memory_facts").doc("fact_1").delete()
  );

  // NEO Memory Log (immutable after create)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("memory_logs").doc("log_1").set({
      action: "added",
      summary: "Сохранён факт в категорию Стиль обучения",
      timestampMillis: Date.now(),
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("memory_logs").doc("log_1").update({
      summary: "Tampered log",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Note with Homework link
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("notes").doc("note_hw").set({
      title: "Решение ДЗ: Физика",
      content: "Шаг 1: F = m * a",
      category: "Школа",
      colorTag: "CYAN",
      pinned: false,
      checklistLines: [],
      linkedHomeworkId: "hw_1",
      linkedSubject: "Физика",
      createdAt: now,
      updatedAt: now,
    })
  );
});
