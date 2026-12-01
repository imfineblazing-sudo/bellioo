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

function validSettingsPayload(uid, created) {
  return {
    userId: uid,
    lang: "uk",
    theme: "orange",
    bells: [
      { start: "08:15", end: "09:00" },
      { start: "09:10", end: "09:55" },
    ],
    subjects: {
      "Укр. літ.": "📖",
      "Фізика": "⚛️",
    },
    slots: [
      { dayIndex: 0, periodIndex: 0, subject: "Укр. літ.", room: "фізики" },
      { dayIndex: 0, periodIndex: 1, subject: "Фізика", room: "фізики" },
    ],
    createdAt: created,
    updatedAt: created,
  };
}

function validReminderPayload(uid, created) {
  return {
    userId: uid,
    title: "Приїжджає автобус",
    emoji: "🚌",
    time: "07:45",
    days: [1, 2, 3, 4, 5],
    enabled: true,
    createdAt: created,
    updatedAt: created,
  };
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

test("Unauthenticated user: cannot read or write settings or reminders", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const created = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("settings").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("settings").doc("bellio").set(validSettingsPayload(ALICE_UID, created))
  );
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("reminders").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("reminders").doc("bus-morning").set(validReminderPayload(ALICE_UID, created))
  );
});

test("Authenticated owner: valid settings create, partial update, and get/list succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("settings").doc("bellio").set(validSettingsPayload(ALICE_UID, created))
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("settings").doc("bellio").get()
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("settings").get()
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("settings").doc("bellio").update({
      theme: "forest",
      lang: "en",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("settings").doc("bellio").update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("settings").doc("bellio").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject invalid theme enum
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("settings").doc("bellio").update({
      theme: "neon_pink",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Authenticated owner: valid reminder create, partial update, delete, and schema bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("reminders").doc("bus-morning").set(validReminderPayload(ALICE_UID, created))
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("reminders").get()
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("reminders").doc("bus-morning").update({
      enabled: false,
      time: "08:05",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject invalid time format
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("reminders").doc("bus-morning").update({
      time: "25:99",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject @DocumentId "id" leakage in document payload
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("reminders").doc("rem_2").set({
      id: "rem_2",
      ...validReminderPayload(ALICE_UID, created),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("reminders").doc("rem_future").set(
      validReminderPayload(ALICE_UID, new Date(Date.now() + 60000))
    )
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("reminders").doc("bus-morning").delete()
  );
});

test("Cross-user isolation: Alice cannot read or modify Bob's settings or reminders", async () => {
  const created = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const bobDb = context.firestore();
    await bobDb.collection("users").doc(BOB_UID).collection("settings").doc("bellio").set(validSettingsPayload(BOB_UID, created));
    await bobDb.collection("users").doc(BOB_UID).collection("reminders").doc("bob_rem").set(validReminderPayload(BOB_UID, created));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("settings").doc("bellio").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("settings").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("settings").doc("bellio").update({ theme: "forest", updatedAt: new Date(Date.now() - 500) }));
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("reminders").doc("bob_rem").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("reminders").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("reminders").doc("bob_rem").delete());
});
