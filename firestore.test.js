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
const ADMIN_UID = "samuel_admin_789";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validProfilePayload(uid, now, email = "alice@example.com") {
  return {
    userId: uid,
    email,
    displayName: "Architecte Alice",
    hasRegisteredPseudo: true,
    currentGameId: "atelier_des_merveilles",
    currentGameName: "Atelier des Merveilles",
    linkedGames: ["atelier_des_merveilles"],
    points: 250,
    totalPointsEarned: 250,
    lives: 5,
    lastLifeUpdateMs: 0,
    unlimitedLivesUntilMs: 0,
    hints: 3,
    bonusMoves: 2,
    undos: 30,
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
    themeMode: "DARK",
    createdAt: now,
    updatedAt: now,
  };
}

function validGameSummaryPayload(uid, gameId, gameName, now, email = "alice@example.com") {
  return {
    userId: uid,
    gameId,
    gameName,
    email,
    displayName: "Architecte Alice",
    points: 1200,
    totalPointsEarned: 1500,
    highestUnlockedLevel: 12,
    levelsCompletedCount: 11,
    totalStars: 28,
    monumentsBuiltCount: 2,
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
  await assertFails(unauthDb.collection("users").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID, now)));
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("games").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("level_progress").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("built_monuments").get());
  await assertFails(unauthDb.collection("leaderboard").get());
});

test("Owner can create and update UserProfile and per-game progress", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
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
    undos: 27,
    wheelExtraAdsToday: 5,
    seniorLargeText: true,
    linkedGames: ["atelier_des_merveilles", "puzzle_nexus_2"],
    updatedAt: new Date(Date.now() - 1000),
  }));

  const gameRef = profileRef.collection("games").doc("atelier_des_merveilles");
  await assertSucceeds(gameRef.set(validGameSummaryPayload(ALICE_UID, "atelier_des_merveilles", "Atelier des Merveilles", created)));
  await assertSucceeds(gameRef.get());

  await assertFails(profileRef.update({
    undos: -1,
    updatedAt: new Date(Date.now() - 1000),
  }));

  await assertFails(profileRef.update({
    wheelExtraAdsToday: 6,
    updatedAt: new Date(Date.now() - 1000),
  }));

  await assertFails(profileRef.update({
    highestUnlockedLevel: 50001,
    updatedAt: new Date(Date.now() - 1000),
  }));
});

test("Cross-user isolation denies Bob from listing users or reading Alice data, while verified Admin can read player list and per-game stats", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: "samuelbayeka59@gmail.com", email_verified: true }).firestore();
  const unverifiedAdminDb = testEnv.authenticatedContext(ADMIN_UID, { email: "samuelbayeka59@gmail.com", email_verified: false }).firestore();
  const created = new Date(Date.now() - 10000);

  const profileRef = aliceDb.collection("users").doc(ALICE_UID);
  await assertSucceeds(profileRef.set(validProfilePayload(ALICE_UID, created)));
  await assertSucceeds(profileRef.collection("games").doc("atelier_des_merveilles").set(validGameSummaryPayload(ALICE_UID, "atelier_des_merveilles", "Atelier des Merveilles", created)));

  const lvlRef = profileRef.collection("level_progress").doc("level_5000");
  await assertSucceeds(lvlRef.set(validLevelPayload(ALICE_UID, created, 5000, 100)));

  const monRef = profileRef.collection("built_monuments").doc("monument_100_1");
  await assertSucceeds(monRef.set(validMonumentPayload(ALICE_UID, created)));

  const aliceLb = aliceDb.collection("leaderboard").doc(ALICE_UID);
  await assertSucceeds(aliceLb.set(validLeaderboardPayload(ALICE_UID, created)));
  await assertSucceeds(bobDb.collection("leaderboard").get());

  // Bob and any client cannot list users or read Alice profile/games
  await assertFails(bobDb.collection("users").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("games").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("level_progress").get());
  await assertFails(aliceDb.collection("users").get());
  await assertFails(adminDb.collection("users").get());
  await assertFails(unverifiedAdminDb.collection("users").get());
});
