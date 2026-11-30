const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_101";
const BOB_UID = "bob_uid_202";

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

test("Unauthenticated user: cannot read or write any user collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 1000);

  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("shiftTypes").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("scheduleRules").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("dayEntries").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("settings")
      .doc("preferences")
      .get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("shiftTypes")
      .doc("1")
      .set({
        userId: ALICE_UID,
        localId: 1,
        name: "День",
        shortCode: "Д",
        colorHex: 0xff3b82f6,
        startTimeMinutes: 480,
        endTimeMinutes: 1200,
        durationHours: 11.5,
        defaultPayRate: 4500,
        workingShift: true,
        sortOrder: 0,
        createdAt: past,
        updatedAt: past,
      })
  );
});

test("ShiftTypes: owner create, partial update, list, and negative bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 5000);
  const col = aliceDb.collection("users").doc(ALICE_UID).collection("shiftTypes");

  await assertSucceeds(
    col.doc("1").set({
      userId: ALICE_UID,
      localId: 1,
      name: "День",
      shortCode: "Д",
      colorHex: 0xff3b82f6,
      startTimeMinutes: 480,
      endTimeMinutes: 1200,
      durationHours: 11.5,
      defaultPayRate: 4500,
      workingShift: true,
      sortOrder: 0,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(col.get());

  await assertSucceeds(
    col.doc("1").update({
      name: "Дневная смена",
      defaultPayRate: 5000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject @DocumentId `id` inside written document fields
  await assertFails(
    col.doc("2").set({
      id: "2",
      userId: ALICE_UID,
      localId: 2,
      name: "Отпуск",
      shortCode: "ОТ",
      colorHex: 0xfff59e0b,
      startTimeMinutes: 0,
      endTimeMinutes: 0,
      durationHours: 0,
      defaultPayRate: 0,
      workingShift: false,
      sortOrder: 1,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Reject immutable createdAt or localId change
  await assertFails(
    col.doc("1").update({
      localId: 99,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    col.doc("1").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject future timestamp
  await assertFails(
    col.doc("3").set({
      userId: ALICE_UID,
      localId: 3,
      name: "Будущее",
      shortCode: "Б",
      colorHex: 0xff10b981,
      startTimeMinutes: 480,
      endTimeMinutes: 1020,
      durationHours: 8,
      defaultPayRate: 3000,
      workingShift: true,
      sortOrder: 2,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("ScheduleRules: owner create, update, delete, and ghost field rejection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 5000);
  const col = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("scheduleRules");

  await assertSucceeds(
    col.doc("1").set({
      userId: ALICE_UID,
      localId: 1,
      name: "График 2/2",
      startDateEpochDay: 20500,
      patternShiftTypeIdsCsv: "1,1,2,2",
      localCreatedAt: 1700000000000,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(col.get());

  await assertSucceeds(
    col.doc("1").update({
      name: "График 4/2",
      patternShiftTypeIdsCsv: "1,1,1,1,2,2",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Ghost field rejected
  await assertFails(
    col.doc("2").set({
      userId: ALICE_UID,
      localId: 2,
      name: "График",
      startDateEpochDay: 20510,
      patternShiftTypeIdsCsv: "1,2",
      localCreatedAt: 1700000000000,
      isAdmin: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(col.doc("1").delete());
});

test("DayEntries: optional fields omitted vs present, updates, and validation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 5000);
  const col = aliceDb.collection("users").doc(ALICE_UID).collection("dayEntries");

  // Optional fields omitted (matches Kotlin .filterValues { it != null })
  await assertSucceeds(
    col.doc("20501").set({
      userId: ALICE_UID,
      epochDay: 20501,
      explicitlyNoShift: false,
      bonusPay: 500,
      note: "Сверхурочные",
      localUpdatedAt: 1700000000000,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Optional fields present (including additionalIncomesJson)
  await assertSucceeds(
    col.doc("20502").set({
      userId: ALICE_UID,
      epochDay: 20502,
      overrideShiftTypeId: 1,
      explicitlyNoShift: false,
      basePay: 4500,
      bonusPay: 1000,
      actualHours: 12,
      note: "Замена коллеги",
      additionalIncomesJson: "[{\"amount\":1500,\"label\":\"Подработка\"}]",
      localUpdatedAt: 1700000001000,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Explicit null must fail because Kotlin strips nulls
  await assertFails(
    col.doc("20503").set({
      userId: ALICE_UID,
      epochDay: 20503,
      overrideShiftTypeId: null,
      explicitlyNoShift: false,
      basePay: null,
      bonusPay: 0,
      actualHours: null,
      note: "",
      localUpdatedAt: 1700000002000,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    col.doc("20502").update({
      bonusPay: 1500,
      note: "Обновлённая заметка",
      additionalIncomesJson: "[{\"amount\":2000,\"label\":\"Чаевые\"}]",
      localUpdatedAt: 1700000003000,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Oversized additionalIncomesJson must fail
  await assertFails(
    col.doc("20502").update({
      additionalIncomesJson: "x".repeat(4001),
      localUpdatedAt: 1700000004000,
      updatedAt: new Date(Date.now() - 400),
    })
  );
});

test("Preferences: valid enum keys succeed, invalid enum fails", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 5000);
  const prefRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("settings")
    .doc("preferences");

  await assertSucceeds(
    prefRef.set({
      userId: ALICE_UID,
      currencyCode: "RUB",
      themeKey: "AMOLED_DARK",
      incomeModeKey: "AUTO_FROM_SHIFT",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    prefRef.update({
      currencyCode: "KZT",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertFails(
    prefRef.update({
      currencyCode: "BTC",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Cross-user isolation: Bob cannot read or write Alice's data", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const past = new Date(Date.now() - 10000);
    await db
      .collection("users")
      .doc(ALICE_UID)
      .collection("shiftTypes")
      .doc("1")
      .set({
        userId: ALICE_UID,
        localId: 1,
        name: "День",
        shortCode: "Д",
        colorHex: 0xff3b82f6,
        startTimeMinutes: 480,
        endTimeMinutes: 1200,
        durationHours: 11.5,
        defaultPayRate: 4500,
        workingShift: true,
        sortOrder: 0,
        createdAt: past,
        updatedAt: past,
      });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("shiftTypes").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("shiftTypes")
      .doc("1")
      .get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("shiftTypes")
      .doc("1")
      .update({ name: "Взломано", updatedAt: new Date(Date.now() - 1000) })
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("shiftTypes")
      .doc("1")
      .delete()
  );
});
