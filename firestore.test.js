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

function validFoodPayload(uid, overrides = {}) {
  const ts = new Date(Date.now() - 2000);
  return {
    userId: uid,
    dateKey: "2026-12-31",
    name: "Avocado toast with eggs",
    servingDescription: "2 slices, 2 poached eggs",
    mealType: "BREAKFAST",
    calories: 520,
    proteinGrams: 22,
    carbsGrams: 38,
    fatGrams: 31,
    aiEstimated: true,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function validWorkoutPayload(uid, overrides = {}) {
  const ts = new Date(Date.now() - 2000);
  return {
    userId: uid,
    dateKey: "2026-12-31",
    workoutType: "Running",
    durationMinutes: 40,
    intensity: "MODERATE",
    caloriesBurned: 410,
    aiEstimated: true,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function validWeightPayload(uid, overrides = {}) {
  const ts = new Date(Date.now() - 2000);
  return {
    userId: uid,
    dateKey: "2027-01-01",
    weightKg: 72.4,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

test("Unauthenticated users cannot read or write any Calora collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("food_entries").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("workouts").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("weight_entries").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("food_entries").doc("food_1").set(validFoodPayload(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("workouts").doc("w_1").set(validWorkoutPayload(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("weight_entries").doc("wt_1").set(validWeightPayload(ALICE_UID))
  );
});

test("UserProfile create and partial update enforce bounds and immutability", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      dailyCalorieGoal: 2100,
      weightKg: 72.5,
      age: 29,
      heightCm: 175.0,
      country: "India",
      displayName: "Alice",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      dailyCalorieGoal: 1950,
      weightKg: 71.0,
      age: 30,
      heightCm: 176.5,
      country: "United States",
      sex: "MALE",
      activityLevel: "MODERATE",
      weightToLoseKg: 5.5,
      weeklyLossPaceKg: 0.5,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject invalid sex / activityLevel / weightToLoseKg / weeklyLossPaceKg
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      sex: "UNKNOWN",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      activityLevel: "EXTREME",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      weightToLoseKg: -1,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      weeklyLossPaceKg: 3.0,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject out-of-range age and heightCm
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      age: 3,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      heightCm: 30,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      country: "x".repeat(81),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject out-of-range goal
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      dailyCalorieGoal: 200,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject createdAt overwrite
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject listing /users collection
  await assertFails(aliceDb.collection("users").get());
});

test("Food entries: owner CRUD succeeds, invalid payloads and cross-user access fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  const aliceFoods = aliceDb.collection("users").doc(ALICE_UID).collection("food_entries");

  // Empty list query succeeds without referencing resource.data
  await assertSucceeds(aliceFoods.get());

  // Valid create (no 'id' field)
  await assertSucceeds(aliceFoods.doc("entry_1").set(validFoodPayload(ALICE_UID)));

  // Valid beverage/drink create
  await assertSucceeds(
    aliceFoods.doc("entry_drink").set(
      validFoodPayload(ALICE_UID, {
        name: "Iced oat latte",
        servingDescription: "350ml",
        mealType: "DRINK",
        calories: 140,
        proteinGrams: 3,
        carbsGrams: 18,
        fatGrams: 5,
      })
    )
  );
  await assertSucceeds(aliceFoods.doc("entry_drink").delete());

  // Valid partial update preserving createdAt
  await assertSucceeds(
    aliceFoods.doc("entry_1").update({
      calories: 560,
      aiEstimated: false,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject @DocumentId 'id' leakage
  await assertFails(
    aliceFoods.doc("entry_bad_id").set(validFoodPayload(ALICE_UID, { id: "entry_bad_id" }))
  );

  // Reject ghost field
  await assertFails(
    aliceFoods.doc("entry_ghost").set(validFoodPayload(ALICE_UID, { isAdmin: true }))
  );

  // Reject invalid mealType enum
  await assertFails(
    aliceFoods.doc("entry_enum").set(validFoodPayload(ALICE_UID, { mealType: "breakfast" }))
  );

  // Reject invalid dateKey
  await assertFails(
    aliceFoods.doc("entry_date").set(validFoodPayload(ALICE_UID, { dateKey: "12/31/2026" }))
  );

  // Reject future timestamp
  await assertFails(
    aliceFoods.doc("entry_future").set(validFoodPayload(ALICE_UID, { createdAt: new Date(Date.now() + 60000) }))
  );

  // Cross-user isolation
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("food_entries").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("food_entries").doc("entry_1").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("food_entries").doc("entry_1").delete()
  );

  // Owner delete succeeds
  await assertSucceeds(aliceFoods.doc("entry_1").delete());
});

test("Workouts: owner CRUD succeeds, invalid durations/intensity/cross-user fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  const aliceWorkouts = aliceDb.collection("users").doc(ALICE_UID).collection("workouts");

  // Empty list query succeeds
  await assertSucceeds(aliceWorkouts.get());

  // Valid create with optional notes
  await assertSucceeds(
    aliceWorkouts.doc("workout_1").set(validWorkoutPayload(ALICE_UID, { notes: "Easy morning jog" }))
  );

  // Valid partial update
  await assertSucceeds(
    aliceWorkouts.doc("workout_1").update({
      durationMinutes: 45,
      caloriesBurned: 460,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject duration <= 0
  await assertFails(
    aliceWorkouts.doc("workout_bad_dur").set(validWorkoutPayload(ALICE_UID, { durationMinutes: 0 }))
  );

  // Reject invalid intensity enum
  await assertFails(
    aliceWorkouts.doc("workout_bad_int").set(validWorkoutPayload(ALICE_UID, { intensity: "EXTREME" }))
  );

  // Reject null notes (Kotlin omits null optional fields)
  await assertFails(
    aliceWorkouts.doc("workout_null_notes").set(validWorkoutPayload(ALICE_UID, { notes: null }))
  );

  // Cross-user isolation
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("workouts").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("workouts").doc("workout_1").delete());

  // Owner delete succeeds
  await assertSucceeds(aliceWorkouts.doc("workout_1").delete());
});

test("Weight entries: owner CRUD succeeds, invalid bounds/notes/cross-user fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  const aliceWeights = aliceDb.collection("users").doc(ALICE_UID).collection("weight_entries");

  // Empty list query succeeds
  await assertSucceeds(aliceWeights.get());

  // Valid create with optional note
  await assertSucceeds(
    aliceWeights.doc("wt_1").set(validWeightPayload(ALICE_UID, { note: "Morning weigh-in" }))
  );

  // Valid update
  await assertSucceeds(
    aliceWeights.doc("wt_1").update({
      weightKg: 71.8,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject out-of-range weightKg
  await assertFails(
    aliceWeights.doc("wt_bad_low").set(validWeightPayload(ALICE_UID, { weightKg: 10 }))
  );
  await assertFails(
    aliceWeights.doc("wt_bad_high").set(validWeightPayload(ALICE_UID, { weightKg: 400 }))
  );

  // Reject null note
  await assertFails(
    aliceWeights.doc("wt_null_note").set(validWeightPayload(ALICE_UID, { note: null }))
  );

  // Reject too-long note
  await assertFails(
    aliceWeights.doc("wt_long_note").set(validWeightPayload(ALICE_UID, { note: "a".repeat(161) }))
  );

  // Cross-user isolation
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("weight_entries").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("weight_entries").doc("wt_1").delete());

  // Owner delete succeeds
  await assertSucceeds(aliceWeights.doc("wt_1").delete());
});
