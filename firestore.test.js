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

test("Private rooms block random listing, reject uncalibrated start, enforce anti-heal + max shot delta, dedup shot_events, and restrict room chat to members", async () => {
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

  await assertFails(carolDb.collection("rooms").get());
  await assertSucceeds(
    aliceDb.collection("rooms").where("memberUids", "array-contains", ALICE_UID).get()
  );

  await assertFails(
    aliceDb.collection("rooms").doc("RA7788").update({
      status: "ACTIVE",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    bobDb.collection("rooms").doc("RA7788").update({
      memberUids: [ALICE_UID, BOB_UID],
      updatedAt: new Date(Date.now() - 900),
    })
  );

  await assertSucceeds(
    aliceDb.collection("rooms").doc("RA7788").update({
      arenaCalibrated: true,
      status: "ACTIVE",
      roundEndsAtMillis: Date.now() + 180000,
      updatedAt: new Date(Date.now() - 800),
    })
  );

  await assertFails(carolDb.collection("rooms").doc("RA7788").collection("players").get());

  await assertSucceeds(
    bobDb.collection("rooms").doc("RA7788").collection("players").doc(BOB_UID).set({
      playerUid: BOB_UID,
      roomHostUid: ALICE_UID,
      username: "Viper",
      avatarId: "tactical_1",
      team: "BRAVO",
      ready: true,
      connected: true,
      hp: 1000,
      maxHp: 1000,
      alive: true,
      primaryWeaponId: "m4_vanguard",
      secondaryWeaponId: "g18_tactical",
      activeWeaponSlot: 1,
      primaryMagAmmo: 30,
      primaryReserveAmmo: 120,
      secondaryMagAmmo: 12,
      secondaryReserveAmmo: 48,
      movementMode: "REAL_MOVEMENT",
      crouching: false,
      inSafeArena: true,
      distanceFromCenterMeters: 1.5,
      lat: 30.0444,
      lng: 31.2357,
      eliminations: 0,
      damageDealt: 0,
      comboCount: 0,
      comboPoints: 0,
      voiceMuted: false,
      speaking: false,
      lastHitDamage: 0,
      lastHitZone: "",
      lastHitByUid: "",
      lastHitShotId: "",
      lastHitFromAzimuthDeg: 0,
      lastHitAtMillis: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Immutable shot_events dedup record
  await assertSucceeds(
    aliceDb.collection("rooms").doc("RA7788").collection("shot_events").doc("sh_1").set({
      shotId: "sh_1",
      shooterUid: ALICE_UID,
      targetUid: BOB_UID,
      weaponId: "m4_vanguard",
      hitZone: "UPPER_BODY",
      damage: 54,
      hpBefore: 1000,
      hpAfter: 946,
      roundNumber: 1,
      createdAt: now,
    })
  );
  // Cannot overwrite or delete shot_events
  await assertFails(
    aliceDb.collection("rooms").doc("RA7788").collection("shot_events").doc("sh_1").update({ damage: 10 })
  );

  // Valid hit reduces HP within 300 cap
  await assertSucceeds(
    aliceDb.collection("rooms").doc("RA7788").collection("players").doc(BOB_UID).update({
      hp: 946,
      alive: true,
      lastHitDamage: 54,
      lastHitZone: "UPPER_BODY",
      lastHitByUid: ALICE_UID,
      lastHitShotId: "sh_1",
      lastHitFromAzimuthDeg: 180,
      lastHitAtMillis: Date.now(),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Exceeding 300 single-shot damage cap must fail
  await assertFails(
    aliceDb.collection("rooms").doc("RA7788").collection("players").doc(BOB_UID).update({
      hp: 600,
      alive: true,
      lastHitDamage: 346,
      lastHitZone: "HEAD",
      lastHitByUid: ALICE_UID,
      lastHitShotId: "sh_over",
      lastHitFromAzimuthDeg: 180,
      lastHitAtMillis: Date.now(),
      updatedAt: new Date(Date.now() - 450),
    })
  );

  // Anti-heal check: attacker cannot increase target HP
  await assertFails(
    aliceDb.collection("rooms").doc("RA7788").collection("players").doc(BOB_UID).update({
      hp: 1000,
      alive: true,
      lastHitDamage: 0,
      lastHitZone: "",
      lastHitByUid: ALICE_UID,
      lastHitShotId: "sh_bad",
      lastHitAtMillis: Date.now(),
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Room text chat restricted to members
  await assertSucceeds(
    aliceDb.collection("rooms").doc("RA7788").collection("chat_messages").doc("msg_1").set({
      senderUid: ALICE_UID,
      senderName: "Falcon",
      senderAvatarId: "tactical_1",
      text: "أهلاً شباب، جاهزين؟",
      createdAt: now,
    })
  );
  await assertFails(carolDb.collection("rooms").doc("RA7788").collection("chat_messages").get());
});

test("Global player stats enforce atomic +1 increments and immutable per-user rank tickets", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  // Initial create must be exactly 1
  await assertFails(
    aliceDb.collection("meta").doc("player_stats").set({
      totalRegisteredPlayers: 50,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("meta").doc("player_stats").set({
      totalRegisteredPlayers: 1,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("player_ranks").doc(ALICE_UID).set({
      userId: ALICE_UID,
      rank: 1,
      createdAt: now,
    })
  );

  // Bob cannot skip count by +5, must be +1
  await assertFails(
    bobDb.collection("meta").doc("player_stats").update({
      totalRegisteredPlayers: 6,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    bobDb.collection("meta").doc("player_stats").update({
      totalRegisteredPlayers: 2,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Rank ticket is immutable and owner-only
  await assertFails(
    aliceDb.collection("player_ranks").doc(ALICE_UID).update({ rank: 99 })
  );
  await assertFails(
    bobDb.collection("player_ranks").doc(ALICE_UID).get()
  );
});
