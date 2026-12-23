const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_freefall";
const BOB_UID = "bob_freefall";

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

function sampleTask(uid, status = "RUNNING") {
  const past = new Date(Date.now() - 5000);
  return {
    userId: uid,
    prompt: "Open Settings and check battery",
    providerId: "gemini_builtin",
    modelName: "gemini-4-hydrogen",
    executionMode: "DRY_RUN",
    status,
    summary: "Planned 2 steps",
    simulated: false,
    totalTokens: 120,
    createdAt: past,
    updatedAt: past,
  };
}

test("Unauthenticated users are denied all task, exclusion, and preference operations", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection(`users/${ALICE_UID}/tasks`).get());
  await assertFails(db.doc(`users/${ALICE_UID}/tasks/t1`).set(sampleTask(ALICE_UID)));
  await assertFails(db.collection(`users/${ALICE_UID}/exclusions`).get());
  await assertFails(db.doc(`users/${ALICE_UID}/preferences/default`).get());
});

test("Authenticated owner can create, list, update non-terminal task, and is blocked after COMPLETED", async () => {
  const db = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ref = db.doc(`users/${ALICE_UID}/tasks/task_1`);
  await assertSucceeds(ref.set(sampleTask(ALICE_UID, "RUNNING")));
  await assertSucceeds(db.collection(`users/${ALICE_UID}/tasks`).get());
  await assertSucceeds(ref.update({
    status: "COMPLETED",
    summary: "Done cleanly",
    totalTokens: 180,
    updatedAt: new Date(Date.now() - 1000),
  }));
  // Terminal state locking
  await assertFails(ref.update({
    status: "RUNNING",
    updatedAt: new Date(Date.now() - 500),
  }));
});

test("Cross-user access and shadow fields are rejected", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(`users/${BOB_UID}/tasks/bob_1`).set(sampleTask(BOB_UID));
  });
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.doc(`users/${BOB_UID}/tasks/bob_1`).get());
  await assertFails(aliceDb.collection(`users/${BOB_UID}/tasks`).get());
  await assertFails(aliceDb.doc(`users/${ALICE_UID}/tasks/t_shadow`).set({
    ...sampleTask(ALICE_UID),
    isAdmin: true,
  }));
  await assertFails(aliceDb.doc(`users/${ALICE_UID}/tasks/t_docid`).set({
    ...sampleTask(ALICE_UID),
    id: "t_docid",
  }));
});

test("Future tampered timestamps and invalid enums fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.doc(`users/${ALICE_UID}/tasks/t_future`).set({
    ...sampleTask(ALICE_UID),
    createdAt: new Date(Date.now() + 60000),
  }));
  await assertFails(aliceDb.doc(`users/${ALICE_UID}/tasks/t_enum`).set({
    ...sampleTask(ALICE_UID),
    executionMode: "ROOT_MODE",
  }));
});

test("Exclusions and preferences enforce owner isolation and schema", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 3000);
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/exclusions/com_bank_app`).set({
    userId: ALICE_UID,
    packageName: "com.bank.app",
    appLabel: "My Bank",
    excludeCapture: true,
    maskContent: true,
    createdAt: past,
    updatedAt: past,
  }));
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/exclusions/com_bank_app`).update({
    maskContent: false,
    updatedAt: new Date(Date.now() - 1000),
  }));
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/preferences/default`).set({
    userId: ALICE_UID,
    executionMode: "DRY_RUN",
    languageCode: "en",
    voiceInputMode: "TAP_TO_TALK",
    ttsEnabled: true,
    privateMode: false,
    retentionDays: 14,
    createdAt: past,
    updatedAt: past,
  }));
  await assertFails(aliceDb.doc(`users/${ALICE_UID}/preferences/default`).update({
    retentionDays: 999,
    updatedAt: new Date(Date.now() - 500),
  }));
});
