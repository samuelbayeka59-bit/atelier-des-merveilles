const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_architect_123";
const BOB_UID = "bob_architect_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validProfilePayload(uid, now) {
  return {
    userId: uid,
    displayName: "Architecte Alice",
    hasRegisteredPseudo: true,
    points: 250,
    totalPointsEarned: 250,
    lives: 5,
    lastLifeUpdateMs: 0,
    unlimitedLivesUntilMs: 0,
    hints: 3,
    bonusMoves: 2,
    highestUnlockedLevel: 1,
    levelsCompletedCount: 0,
    gamesWonCount: 0,
    gamesLostCount: 0,
    totalStars: 0,
    monumentsBuiltCount: 0,
    adsWatchedCount: 0,
    dailyBonusCount: 0,
    lastDailyClaimDay: 0,
    wheelLastDay: 0,
    wheelFreeUsedDay: 0,
    wheelExtraAdsToday: 0,
    seniorLargeText: false,
    hapticsEnabled: true,
    themeMode: "AUTO",
    createdAt: now,
    updatedAt: now,
  };
}

function validLevelPayload(uid, now, levelNum = 5000, worldNum = 100) {
  return {
    userId: uid,
    levelNumber: levelNum,
    worldNumber: worldNum,
    stars: 3,
    bestScore: 5420,
    bestMovesUsed: 18,
    completed: true,
    createdAt: now,
    updatedAt: now,
  };
}

function validMonumentPayload(uid, now) {
  return {
    userId: uid,
    monumentId: "monument_100_1",
    worldNumber: 100,
    tier: 1,
    pointsInvested: 1500,
    createdAt: now,
    updatedAt: now,
  };
}

function validLeaderboardPayload(uid, now) {
  return {
    userId: uid,
    displayName: "Architecte Alice",
    totalPointsEarned: 12000,
    highestUnlockedLevel: 150,
    levelsCompletedCount: 149,
    totalStars: 400,
    createdAt: now,
    updatedAt: now,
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

test("Unauthenticated user cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID, now)));
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("level_progress").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("built_monuments").get());
  await assertFails(unauthDb.collection("leaderboard").get());
});

test("Owner can create and update UserProfile up to 5000 levels, wheel, and 24h pass", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const profileRef = aliceDb.collection("users").doc(ALICE_UID);

  await assertSucceeds(profileRef.set(validProfilePayload(ALICE_UID, created)));
  await assertSucceeds(profileRef.get());

  await assertSucceeds(profileRef.update({
    points: 5000,
    totalPointsEarned: 5000,
    highestUnlockedLevel: 4999,
    levelsCompletedCount: 4998,
    gamesWonCount: 10,
    gamesLostCount: 3,
    totalStars: 14000,
    lives: 4,
    wheelExtraAdsToday: 5,
    seniorLargeText: true,
    updatedAt: new Date(Date.now() - 1000),
  }));

  await assertFails(profileRef.update({
    wheelExtraAdsToday: 6,
    updatedAt: new Date(Date.now() - 1000),
  }));

  await assertFails(profileRef.update({
    highestUnlockedLevel: 5001,
    updatedAt: new Date(Date.now() - 1000),
  }));

  await assertFails(profileRef.update({
    lives: 10,
    updatedAt: new Date(Date.now() - 500),
  }));
});

test("Owner can access level_progress, built_monuments up to World 100, and leaderboard isolation works", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  const lvlRef = aliceDb.collection("users").doc(ALICE_UID).collection("level_progress").doc("level_5000");
  await assertSucceeds(lvlRef.set(validLevelPayload(ALICE_UID, created, 5000, 100)));

  const monRef = aliceDb.collection("users").doc(ALICE_UID).collection("built_monuments").doc("monument_100_1");
  await assertSucceeds(monRef.set(validMonumentPayload(ALICE_UID, created)));

  const aliceLb = aliceDb.collection("leaderboard").doc(ALICE_UID);
  await assertSucceeds(aliceLb.set(validLeaderboardPayload(ALICE_UID, created)));
  await assertSucceeds(bobDb.collection("leaderboard").get());

  // Bob cannot overwrite Alice's leaderboard entry
  await assertFails(bobDb.collection("leaderboard").doc(ALICE_UID).update({
    totalPointsEarned: 0,
    updatedAt: new Date(Date.now() - 500),
  }));

  // Cross-user isolation on users/{uid}
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("level_progress").get());
});
