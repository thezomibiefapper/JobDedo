const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_aspirant_123";
const BOB_UID = "bob_aspirant_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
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

test("Unauthenticated user: denied all reads and writes on watches", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("watches").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("watches")
      .doc("watch_1")
      .set({
        userId: ALICE_UID,
        familyId: "gate",
        noticeTitle: "GATE 2027",
        notifyNew: true,
        daysBefore: 10,
        active: true,
        createdAt: now,
        updatedAt: now,
      })
  );
});

test("Authenticated owner: valid Kotlin create, list, partial update, and delete succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const watchRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("watches")
    .doc("watch_gate_2027");

  await assertSucceeds(
    watchRef.set({
      userId: ALICE_UID,
      familyId: "gate",
      noticeId: "01940001-0000-7000-8000-000000000001",
      noticeTitle: "GATE 2027 Examination & Result Schedule (IIT Madras)",
      targetDateIso: "2027-02-06",
      stageLabel: "Exam date",
      notifyNew: true,
      daysBefore: 14,
      active: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // List subcollection (matches Kotlin observeWatches)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("watches").get()
  );

  // Partial update (matches Kotlin updateWatch)
  await assertSucceeds(
    watchRef.update({
      daysBefore: 7,
      active: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Delete (matches Kotlin deleteWatch)
  await assertSucceeds(watchRef.delete());
});

test("Security invariants: reject cross-user access, extra fields, immutable mutations, and out-of-range values", async () => {
  const created = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx
      .firestore()
      .collection("users")
      .doc(BOB_UID)
      .collection("watches")
      .doc("bob_watch_1")
      .set({
        userId: BOB_UID,
        familyId: "upsc-cse",
        noticeTitle: "UPSC CSE 2027",
        notifyNew: true,
        daysBefore: 10,
        active: true,
        createdAt: created,
        updatedAt: created,
      });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  // Cross-user read/write blocked
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("watches").get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("watches")
      .doc("bob_watch_1")
      .update({ active: false, updatedAt: new Date(Date.now() - 1000) })
  );

  // Reject extra @DocumentId 'id' or ghost field
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("watches")
      .doc("watch_extra")
      .set({
        id: "watch_extra",
        userId: ALICE_UID,
        familyId: "gate",
        noticeTitle: "GATE 2027",
        notifyNew: true,
        daysBefore: 10,
        active: true,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Reject daysBefore > 90
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("watches")
      .doc("watch_bad_days")
      .set({
        userId: ALICE_UID,
        familyId: "gate",
        noticeTitle: "GATE 2027",
        notifyNew: true,
        daysBefore: 120,
        active: true,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("watches")
      .doc("watch_future")
      .set({
        userId: ALICE_UID,
        familyId: "gate",
        noticeTitle: "GATE 2027",
        notifyNew: true,
        daysBefore: 10,
        active: true,
        createdAt: new Date(Date.now() + 60000),
        updatedAt: new Date(Date.now() + 60000),
      })
  );

  // Reject mutating immutable createdAt on update
  const aliceWatch = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("watches")
    .doc("watch_immut");
  await assertSucceeds(
    aliceWatch.set({
      userId: ALICE_UID,
      familyId: "ugc-net",
      noticeTitle: "UGC NET",
      notifyNew: true,
      daysBefore: 10,
      active: true,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    aliceWatch.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("User profiles (/users/{uid}): owner self-upsert works, cross-user access denied, verified admin can list", async () => {
  const now = new Date(Date.now() - 5000);
  const aliceDb = testEnv
    .authenticatedContext(ALICE_UID, {
      email: "alice@gmail.com",
      email_verified: true,
    })
    .firestore();
  const bobDb = testEnv
    .authenticatedContext(BOB_UID, {
      email: "bob@gmail.com",
      email_verified: true,
    })
    .firestore();
  const adminDb = testEnv
    .authenticatedContext("owner_admin_uid", {
      email: "prabhatsingh1020@gmail.com",
      email_verified: true,
    })
    .firestore();

  const aliceDoc = aliceDb.collection("users").doc(ALICE_UID);
  await assertSucceeds(
    aliceDoc.set({
      uid: ALICE_UID,
      email: "alice@gmail.com",
      displayName: "Alice Sharma",
      photoUrl: "https://lh3.googleusercontent.com/a/alice",
      qualification: "Graduate",
      category: "General",
      homeState: "DL",
      dobIso: "2001-05-14",
      signInCount: 1,
      firstSignInAt: now,
      lastSignInAt: now,
    })
  );

  // Owner partial update succeeds
  await assertSucceeds(
    aliceDoc.update({
      signInCount: 2,
      lastSignInAt: new Date(Date.now() - 1000),
    })
  );

  // Spoofing another email fails
  await assertFails(
    aliceDoc.update({
      email: "fake@gmail.com",
      lastSignInAt: new Date(Date.now() - 500),
    })
  );

  // Bob cannot read Alice or list all users
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").get());

  // Verified owner admin can list all registered users
  await assertSucceeds(adminDb.collection("users").get());
});

test("Sheet sync config (/app_config/sheets_sync): signed-in read allowed, only verified admin can write valid Apps Script URL", async () => {
  const now = new Date(Date.now() - 2000);
  const aliceDb = testEnv
    .authenticatedContext(ALICE_UID, {
      email: "alice@gmail.com",
      email_verified: true,
    })
    .firestore();
  const adminDb = testEnv
    .authenticatedContext("owner_admin_uid", {
      email: "prabhatsingh1020@gmail.com",
      email_verified: true,
    })
    .firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  const validUrl =
    "https://script.google.com/macros/s/AKfycbx1234567890_test-script/exec";

  // Non-admin write fails
  await assertFails(
    aliceDb.collection("app_config").doc("sheets_sync").set({
      webhookUrl: validUrl,
      enabled: true,
      updatedBy: "alice@gmail.com",
      updatedAt: now,
    })
  );

  // Admin write with arbitrary non-Apps-Script URL fails (prevents arbitrary endpoint exfiltration)
  await assertFails(
    adminDb.collection("app_config").doc("sheets_sync").set({
      webhookUrl: "https://evil.example.com/steal",
      enabled: true,
      updatedBy: "prabhatsingh1020@gmail.com",
      updatedAt: now,
    })
  );

  // Admin write with valid script.google.com Apps Script URL succeeds
  await assertSucceeds(
    adminDb.collection("app_config").doc("sheets_sync").set({
      webhookUrl: validUrl,
      enabled: true,
      updatedBy: "prabhatsingh1020@gmail.com",
      updatedAt: now,
    })
  );

  // Signed-in user can read sheets_sync config; unauthenticated user cannot
  await assertSucceeds(
    aliceDb.collection("app_config").doc("sheets_sync").get()
  );
  await assertFails(
    unauthDb.collection("app_config").doc("sheets_sync").get()
  );
});

