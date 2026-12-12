const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_caregiver_123";
const BOB_UID = "bob_other_456";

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

function validProfilePayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    name: "Mom",
    relation: "Mother",
    ageYears: 62,
    colorIndex: 0,
    targetSystolic: 120,
    targetDiastolic: 80,
    notes: "Takes morning medication",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validReadingPayload(uid, profileId, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    profileId,
    systolic: 118,
    diastolic: 76,
    pulse: 72,
    status: "NORMAL",
    arm: "LEFT",
    posture: "SITTING",
    note: "Morning reading",
    recordedAtMillis: Date.now() - 2000,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validReminderPayload(uid, profileId, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    profileId,
    profileName: profileId === "ALL" ? "All Household" : "Mom",
    label: "Morning BP Check",
    hour: 8,
    minute: 30,
    enabled: true,
    requestCode: 1001,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

// --- 1. Unauthenticated & Cross-User Isolation ---

test("Unauthenticated user: denied on profiles, readings, and reminders", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/profiles`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/readings`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/reminders`).get());
  await assertFails(
    unauthDb.collection(`users/${ALICE_UID}/profiles`).doc("mom_1").set(validProfilePayload(ALICE_UID))
  );
});

test("Cross-user isolation: Bob cannot read, list, create, update, or delete Alice's data", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.doc(`users/${ALICE_UID}/profiles/mom_1`).set(validProfilePayload(ALICE_UID));
    await db.doc(`users/${ALICE_UID}/readings/read_1`).set(validReadingPayload(ALICE_UID, "mom_1"));
    await db.doc(`users/${ALICE_UID}/reminders/rem_1`).set(validReminderPayload(ALICE_UID, "mom_1"));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection(`users/${ALICE_UID}/profiles`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/profiles/mom_1`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/profiles/mom_1`).update({ name: "Hijacked", updatedAt: new Date(Date.now() - 500) }));
  await assertFails(bobDb.doc(`users/${ALICE_UID}/profiles/mom_1`).delete());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/readings`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/readings/read_1`).delete());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/reminders`).get());
});

// --- 2. Household Profiles CRUD & Validation ---

test("Owner: can create, list, partially update, and delete household profiles", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  // Empty list query succeeds (no existing() inspection in allow list)
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/profiles`).get());

  // Create Mom and Dad profiles
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/profiles/mom_1`).set(validProfilePayload(ALICE_UID))
  );
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/profiles/dad_1`).set(
      validProfilePayload(ALICE_UID, { name: "Dad", relation: "Father", colorIndex: 1 })
    )
  );

  // Partial update succeeds
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/profiles/mom_1`).update({
      targetSystolic: 125,
      notes: "Updated doctor target",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject Ghost Field / @DocumentId 'id' / immutable createdAt mutation
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/profiles/ghost_1`).set(
      validProfilePayload(ALICE_UID, { id: "ghost_1" })
    )
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/profiles/mom_1`).update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/profiles/bad_name`).set(
      validProfilePayload(ALICE_UID, { name: "" })
    )
  );

  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/profiles/dad_1`).delete());
});

// --- 3. Blood Pressure Readings CRUD & Validation ---

test("Owner: can log all 6 BP statuses, query readings, update, and reject orphaned or invalid readings", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/profiles/mom_1`).set(validProfilePayload(ALICE_UID))
  );

  const statuses = ["LOW", "LOWER_THAN_NORMAL", "NORMAL", "HIGHER_THAN_NORMAL", "HIGH", "VERY_HIGH"];
  for (let i = 0; i < statuses.length; i++) {
    await assertSucceeds(
      aliceDb.doc(`users/${ALICE_UID}/readings/read_${i}`).set(
        validReadingPayload(ALICE_UID, "mom_1", { status: statuses[i] })
      )
    );
  }

  // Matches Kotlin repository query
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/readings`).get());

  // Partial update succeeds
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/readings/read_0`).update({
      systolic: 132,
      diastolic: 84,
      status: "HIGHER_THAN_NORMAL",
      note: "Re-checked after 5 min rest",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject orphaned reading referencing non-existent profileId
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/readings/orphan_1`).set(
      validReadingPayload(ALICE_UID, "nonexistent_profile")
    )
  );

  // Reject invalid status enum, out-of-range systolic, future server timestamp, and immutable profileId change
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/readings/bad_status`).set(
      validReadingPayload(ALICE_UID, "mom_1", { status: "ELEVATED" })
    )
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/readings/bad_sys`).set(
      validReadingPayload(ALICE_UID, "mom_1", { systolic: 450 })
    )
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/readings/future_ts`).set(
      validReadingPayload(ALICE_UID, "mom_1", { createdAt: new Date(Date.now() + 60000) })
    )
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/readings/read_0`).update({
      profileId: "dad_1",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

// --- 4. Reminders CRUD & Validation ---

test("Owner: can create profile and ALL reminders, toggle enabled, and reject invalid hours", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/profiles/mom_1`).set(validProfilePayload(ALICE_UID))
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/reminders/rem_mom`).set(validReminderPayload(ALICE_UID, "mom_1"))
  );
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/reminders/rem_all`).set(validReminderPayload(ALICE_UID, "ALL", { hour: 20, minute: 0, requestCode: 1002 }))
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/reminders/rem_mom`).update({
      enabled: false,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject invalid hour or missing profile
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/reminders/rem_bad_hour`).set(
      validReminderPayload(ALICE_UID, "ALL", { hour: 25 })
    )
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/reminders/rem_orphan`).set(
      validReminderPayload(ALICE_UID, "missing_profile")
    )
  );
});
