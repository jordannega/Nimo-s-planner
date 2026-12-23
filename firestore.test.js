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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated user: denied on all collections including subjects", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/topicProgress`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/subjects`).get());
  await assertFails(
    unauthDb.doc(`users/${ALICE_UID}/subjects/physics_1`).set({
      userId: ALICE_UID,
      name: "Physics",
      subtitle: "Ch. 1–6",
      accentHex: "#7DCFFF",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Built-in Calculus TopicProgress, CustomTopic, ErrorLog rules still pass", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/topicProgress/t_2_1`).set({
      userId: ALICE_UID,
      completed: true,
      confidence: "MASTERED",
      note: "Four ways",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/customTopics/ct_1`).set({
      userId: ALICE_UID,
      sectionId: "sec-4",
      title: "Chain rule drill",
      completed: false,
      confidence: "PRACTICING",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/errorLogs/err_1`).set({
      userId: ALICE_UID,
      chapter: "Ch 3 · Differentiation Rules",
      problem: "§3.4 #42",
      mistakeType: "Concept Gap",
      dueDate: "2026-12-26",
      notes: "Inner derivative",
      resolved: false,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(bobDb.doc(`users/${ALICE_UID}/topicProgress/t_2_1`).get());
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/topicProgress/t_2_1`).update({
      createdAt: updated,
      updatedAt: updated,
    })
  );
});

test("Custom Subject: valid create/list/sections/progress/errorLog and security bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/subjects/sub_physics`).set({
      userId: ALICE_UID,
      name: "Physics",
      subtitle: "Mechanics",
      accentHex: "#7DCFFF",
      sourceLabel: "Mind Map Image",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/subjects`).get());

  // Invalid hex rejected
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/subjects/sub_bad`).set({
      userId: ALICE_UID,
      name: "Bad",
      subtitle: "Test",
      accentHex: "blue",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Valid section with parallel topicIds/topicTitles
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/subjects/sub_physics/sections/sec-1`).set({
      userId: ALICE_UID,
      order: 0,
      title: "Ch 1 · Kinematics",
      tag: "#Week 1",
      colorHex: "#7DCFFF",
      side: "RIGHT",
      note: "Motion in 1D and 2D",
      topicIds: ["t_1_1", "t_1_2"],
      topicTitles: ["1.1 Position & Velocity", "1.2 Projectile Motion"],
      createdAt: created,
      updatedAt: created,
    })
  );

  // Mismatched topicIds/topicTitles rejected
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/subjects/sub_physics/sections/sec-2`).set({
      userId: ALICE_UID,
      order: 1,
      title: "Ch 2 · Forces",
      tag: "#Week 2",
      colorHex: "#BB9AF7",
      side: "LEFT",
      topicIds: ["t_2_1"],
      topicTitles: ["2.1 First Law", "2.2 Second Law"],
      createdAt: created,
      updatedAt: created,
    })
  );

  // Progress & custom topic & error log inside subject
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/subjects/sub_physics/topicProgress/t_1_1`).set({
      userId: ALICE_UID,
      completed: true,
      confidence: "MASTERED",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/subjects/sub_physics/customTopics/ct_1`).set({
      userId: ALICE_UID,
      sectionId: "sec-1",
      title: "Free fall practice set",
      completed: false,
      confidence: "PRACTICING",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/subjects/sub_physics/errorLogs/err_1`).set({
      userId: ALICE_UID,
      chapter: "Ch 1 · Kinematics",
      problem: "§1.2 #18",
      mistakeType: "Algebra / Sign Error",
      dueDate: "2026-12-26",
      notes: "Sign of g in upward launch",
      resolved: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Cross-user isolation
  await assertFails(bobDb.collection(`users/${ALICE_UID}/subjects`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/subjects/sub_physics`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/subjects/sub_physics/sections`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/subjects/sub_physics`).delete());

  // Owner delete succeeds
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/subjects/sub_physics/errorLogs/err_1`).delete());
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/subjects/sub_physics/sections/sec-1`).delete());
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/subjects/sub_physics`).delete());
});
