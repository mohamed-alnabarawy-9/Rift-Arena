const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_ra_01";
const BOB_UID = "bob_ra_02";
const CAROL_UID = "carol_ra_03";
const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: { rules, host: emulatorHost, port: emulatorPort },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Private rooms block random listing, reject uncalibrated start, enforce anti-heal, and restrict room chat to members", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const carolDb = testEnv.authenticatedContext(CAROL_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("rooms").doc("RA7788").set({
      roomCode: "RA7788",
      name: "غرفة خاصة",
      hostUid: ALICE_UID,
      mode: "TEAM_BATTLE",
      formation: "1v1",
      maxPlayers: 2,
      roundDurationMinutes: 3,
      totalRounds: 4,
      currentRound: 1,
      roundEndsAtMillis: 0,
      status: "LOBBY",
      arenaLat: 30.0444,
      arenaLng: 31.2357,
      arenaRadiusMeters: 45.0,
      arenaAnchorCode: "QR-RA7788",
      arenaCalibrated: false,
      teamAlphaScore: 0,
      teamBravoScore: 0,
      winnerLabel: "",
      pauseRequestedBy: "",
      pauseRequestedByName: "",
      pauseCountdownEndsAtMillis: 0,
      pauseCooldownEndsAtMillis: 0,
      memberUids: [ALICE_UID],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Stranger Carol cannot list rooms
  await assertFails(carolDb.collection("rooms").get());
  await assertFails(
    carolDb.collection("rooms").where("matchmakingOpen", "==", true).get()
  );

  // Member Alice can list own private rooms
  await assertSucceeds(
    aliceDb.collection("rooms").where("memberUids", "array-contains", ALICE_UID).get()
  );

  // Cannot start match uncalibrated or with only 1 player
  await assertFails(
    aliceDb.collection("rooms").doc("RA7788").update({
      status: "ACTIVE",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Bob joins with room code
  await assertSucceeds(
    bobDb.collection("rooms").doc("RA7788").update({
      memberUids: [ALICE_UID, BOB_UID],
      updatedAt: new Date(Date.now() - 900),
    })
  );

  // Calibrate arena and start succeeds with 2 players
  await assertSucceeds(
    aliceDb.collection("rooms").doc("RA7788").update({
      arenaCalibrated: true,
      status: "ACTIVE",
      roundEndsAtMillis: Date.now() + 180000,
      updatedAt: new Date(Date.now() - 800),
    })
  );

  // Stranger Carol cannot read room players
  await assertFails(carolDb.collection("rooms").doc("RA7788").collection("players").get());

  // Bob writes player state
  await assertSucceeds(
    bobDb.collection("rooms").doc("RA7788").collection("players").doc(BOB_UID).set({
      playerUid: BOB_UID,
      roomHostUid: ALICE_UID,
      username: "Viper",
      avatarId: "tactical_1",
      team: "BRAVO",
      ready: true,
      connected: true,
      hp: 200,
      maxHp: 200,
      alive: true,
      primaryWeaponId: "pulse_pistol",
      secondaryWeaponId: "burst_blaster",
      activeWeaponSlot: 1,
      primaryMagAmmo: 15,
      primaryReserveAmmo: 60,
      secondaryMagAmmo: 18,
      secondaryReserveAmmo: 72,
      knivesLeft: 10,
      glooWallsLeft: 2,
      movementMode: "REAL_MOVEMENT",
      inSafeArena: true,
      distanceFromCenterMeters: 1.5,
      lat: 30.0444,
      lng: 31.2357,
      eliminations: 0,
      damageDealt: 0,
      voiceMuted: false,
      speaking: false,
      lastHitDamage: 0,
      lastHitAtMillis: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid hit reduces HP
  await assertSucceeds(
    aliceDb.collection("rooms").doc("RA7788").collection("players").doc(BOB_UID).update({
      hp: 174,
      alive: true,
      lastHitDamage: 26,
      lastHitAtMillis: Date.now(),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Anti-heal check: attacker cannot increase target HP
  await assertFails(
    aliceDb.collection("rooms").doc("RA7788").collection("players").doc(BOB_UID).update({
      hp: 200,
      alive: true,
      lastHitDamage: 0,
      lastHitAtMillis: Date.now(),
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Room text chat allowed for members, denied to stranger Carol
  await assertSucceeds(
    aliceDb.collection("rooms").doc("RA7788").collection("chat_messages").doc("msg_1").set({
      senderUid: ALICE_UID,
      senderName: "Falcon",
      senderAvatarId: "tactical_1",
      text: "أهلاً شباب، جاهزين؟",
      createdAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("rooms").doc("RA7788").collection("chat_messages").get()
  );
  await assertFails(
    carolDb.collection("rooms").doc("RA7788").collection("chat_messages").get()
  );
  await assertFails(
    carolDb.collection("rooms").doc("RA7788").collection("chat_messages").doc("msg_bad").set({
      senderUid: CAROL_UID,
      senderName: "Intruder",
      senderAvatarId: "tactical_1",
      text: "غير مسموح",
      createdAt: now,
    })
  );
});
