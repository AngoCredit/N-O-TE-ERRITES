const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_1";
const BOB_UID = "bob_uid_2";
const CHARLIE_UID = "charlie_uid_3";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validMatchPayload(hostUid, created) {
  return {
    hostUid,
    inviteCode: "NTE492",
    publicRoom: true,
    status: "WAITING",
    memberUids: [hostUid],
    slots: [
      { color: "RED", uid: hostUid, name: "Alice", control: "HUMAN" },
      { color: "BLUE", uid: "", name: "Vago", control: "OFF" },
      { color: "GREEN", uid: "", name: "Bot Verde", control: "BOT" },
      { color: "PURPLE", uid: "", name: "Vago", control: "OFF" },
    ],
    rules: {
      exitOnlyOnSix: true,
      bonusOnCapture: true,
      safeStarsEnabled: true,
      diceCupMode: true,
    },
    currentTurnIndex: 0,
    phase: "WAITING_FOR_ROLL",
    diceValue: 6,
    diceValue2: 6,
    remainingDieIndices: [],
    selectedDieIndex: 0,
    pendingBonusTurn: false,
    consecutiveSixes: 0,
    pawns: new Array(16).fill(-1),
    finishedColors: [],
    bannerMessage: "Sala criada! Partilha o código.",
    bannerColor: "RED",
    bannerIsCapture: false,
    createdAt: created,
    updatedAt: created,
  };
}

function validPlayerProfilePayload(uid, name, code, created) {
  return {
    userId: uid,
    displayName: name,
    displayNameLower: name.toLowerCase(),
    friendCode: code,
    wins: 0,
    matchesPlayed: 0,
    onlineNow: true,
    lastSeenAt: created,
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

test("Unauthenticated users cannot read or write users, playerProfiles, friendships, gameInvites, or matches", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("playerProfiles").doc(ALICE_UID).get());
  await assertFails(unauth.collection("friendships").where("userIds", "array-contains", ALICE_UID).get());
  await assertFails(unauth.collection("gameInvites").where("toUid", "==", ALICE_UID).get());
  await assertFails(unauth.collection("matches").where("status", "==", "WAITING").get());
  await assertFails(unauth.collection("matches").doc("m1").set(validMatchPayload(ALICE_UID, now)));
});

test("User profile enforces strict owner isolation, custom photo update, and immutable createdAt", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      provider: "google.com",
      wins: 0,
      matchesPlayed: 0,
      captures: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({ wins: 99, updatedAt: new Date(Date.now() - 1000) })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      photoUrl: "data:image/jpeg;base64,/9j/4AAQSkZJRg==",
      wins: 1,
      matchesPlayed: 1,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Public playerProfiles allow bounded directory & presence queries and enforce owner-only writes", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("playerProfiles").doc(ALICE_UID).set(
      validPlayerProfilePayload(ALICE_UID, "Alice", "ALC123", created)
    )
  );

  await assertSucceeds(
    bobDb.collection("playerProfiles").where("friendCode", "==", "ALC123").limit(5).get()
  );
  await assertSucceeds(
    bobDb.collection("playerProfiles")
      .orderBy("displayNameLower")
      .startAt("ali")
      .endAt("ali\uf8ff")
      .limit(15)
      .get()
  );
  await assertSucceeds(
    bobDb.collection("playerProfiles").orderBy("lastSeenAt", "desc").limit(100).get()
  );

  await assertFails(bobDb.collection("playerProfiles").get());

  await assertFails(
    bobDb.collection("playerProfiles").doc(ALICE_UID).update({
      wins: 10,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertFails(
    aliceDb.collection("playerProfiles").doc(ALICE_UID).update({
      friendCode: "ZZZ999",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    aliceDb.collection("playerProfiles").doc(ALICE_UID).update({
      displayName: "Alice Pro",
      displayNameLower: "alice pro",
      photoUrl: "data:image/jpeg;base64,/9j/4AAQSkZJRg==",
      onlineNow: true,
      lastSeenAt: new Date(Date.now() - 1000),
      wins: 2,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Friendships enforce sorted pair IDs, participant isolation, and recipient-only accept/decline", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const pairId = `${ALICE_UID}_${BOB_UID}`;

  await assertSucceeds(
    aliceDb.collection("friendships").doc(pairId).set({
      userIds: [ALICE_UID, BOB_UID],
      requesterUid: ALICE_UID,
      requesterName: "Alice",
      recipientUid: BOB_UID,
      recipientName: "Bob",
      status: "PENDING",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertFails(charlieDb.collection("friendships").doc(pairId).get());
  await assertFails(charlieDb.collection("friendships").get());
  await assertFails(
    charlieDb.collection("friendships").doc(pairId).update({
      status: "ACCEPTED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(charlieDb.collection("friendships").doc(pairId).delete());

  await assertFails(
    aliceDb.collection("friendships").doc(pairId).update({
      status: "ACCEPTED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    bobDb.collection("friendships").where("userIds", "array-contains", BOB_UID).get()
  );

  await assertSucceeds(
    bobDb.collection("friendships").doc(pairId).update({
      status: "ACCEPTED",
      recipientName: "Bob",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(aliceDb.collection("friendships").doc(pairId).delete());
});

test("GameInvites validate referenced WAITING match, sender membership, and recipient-only response", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const created = new Date(Date.now() - 8000);

  await assertSucceeds(
    aliceDb.collection("matches").doc("match_inv_1").set(validMatchPayload(ALICE_UID, created))
  );

  const inviteId = `match_inv_1_${BOB_UID}`;

  await assertFails(
    charlieDb.collection("gameInvites").doc(inviteId).set({
      matchId: "match_inv_1",
      inviteCode: "NTE492",
      fromUid: CHARLIE_UID,
      fromName: "Charlie",
      toUid: BOB_UID,
      toName: "Bob",
      status: "PENDING",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("gameInvites").doc(inviteId).set({
      matchId: "match_inv_1",
      inviteCode: "NTE492",
      fromUid: ALICE_UID,
      fromName: "Alice",
      toUid: BOB_UID,
      toName: "Bob",
      status: "PENDING",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertFails(bobDb.collection("gameInvites").get());
  await assertSucceeds(bobDb.collection("gameInvites").where("toUid", "==", BOB_UID).get());
  await assertSucceeds(aliceDb.collection("gameInvites").where("fromUid", "==", ALICE_UID).get());

  await assertFails(charlieDb.collection("gameInvites").doc(inviteId).get());

  await assertFails(
    aliceDb.collection("gameInvites").doc(inviteId).update({
      status: "ACCEPTED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    bobDb.collection("gameInvites").doc(inviteId).update({
      status: "ACCEPTED",
      toName: "Bob",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertFails(
    bobDb.collection("gameInvites").doc(inviteId).update({
      status: "DECLINED",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Room chat messages and voice clips enforce match membership and payload bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const created = new Date(Date.now() - 8000);

  await assertSucceeds(
    aliceDb.collection("matches").doc("match_chat_1").set(validMatchPayload(ALICE_UID, created))
  );
  await assertSucceeds(
    bobDb.collection("matches").doc("match_chat_1").update({
      memberUids: [ALICE_UID, BOB_UID],
      slots: [
        { color: "RED", uid: ALICE_UID, name: "Alice", control: "HUMAN" },
        { color: "BLUE", uid: BOB_UID, name: "Bob", control: "HUMAN" },
        { color: "GREEN", uid: "", name: "Bot Verde", control: "BOT" },
        { color: "PURPLE", uid: "", name: "Vago", control: "OFF" },
      ],
      bannerMessage: "Bob entrou!",
      bannerColor: "BLUE",
      bannerIsCapture: false,
      updatedAt: new Date(Date.now() - 6000),
    })
  );

  // Member Alice sends chat message and voice clip
  await assertSucceeds(
    aliceDb.collection("matches").doc("match_chat_1").collection("messages").doc("msg_1").set({
      senderUid: ALICE_UID,
      senderName: "Alice",
      senderColor: "RED",
      text: "Boa sorte na mesa!",
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: new Date(Date.now() - 2000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("matches").doc("match_chat_1").collection("voiceClips").doc("clip_1").set({
      senderUid: ALICE_UID,
      senderName: "Alice",
      audioBase64: "AAAAIGZ0eXBtcDQyAAAAAG1wNDJpc29t",
      durationMs: 1800,
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: new Date(Date.now() - 1500),
    })
  );

  // Member Bob lists messages & voice clips with memberUids filter
  await assertSucceeds(
    bobDb.collection("matches").doc("match_chat_1").collection("messages")
      .where("memberUids", "array-contains", BOB_UID).get()
  );
  await assertSucceeds(
    bobDb.collection("matches").doc("match_chat_1").collection("voiceClips")
      .where("memberUids", "array-contains", BOB_UID).get()
  );

  // Non-member Charlie cannot send, read, or list room chat or voice clips
  await assertFails(
    charlieDb.collection("matches").doc("match_chat_1").collection("messages").doc("msg_bad").set({
      senderUid: CHARLIE_UID,
      senderName: "Charlie",
      senderColor: "GREEN",
      text: "Invasor",
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      createdAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    charlieDb.collection("matches").doc("match_chat_1").collection("messages").doc("msg_1").get()
  );
  await assertFails(
    charlieDb.collection("matches").doc("match_chat_1").collection("voiceClips").get()
  );
});

test("Match room lifecycle: create, join by invite, start, play, and terminal lock", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("matches").doc("match_1").set(validMatchPayload(ALICE_UID, created))
  );

  await assertSucceeds(
    bobDb.collection("matches").where("status", "==", "WAITING").where("publicRoom", "==", true).get()
  );
  await assertSucceeds(
    bobDb.collection("matches").where("status", "==", "WAITING").where("inviteCode", "==", "NTE492").get()
  );

  await assertFails(bobDb.collection("matches").get());

  await assertSucceeds(
    bobDb.collection("matches").doc("match_1").update({
      memberUids: [ALICE_UID, BOB_UID],
      slots: [
        { color: "RED", uid: ALICE_UID, name: "Alice", control: "HUMAN" },
        { color: "BLUE", uid: BOB_UID, name: "Bob", control: "HUMAN" },
        { color: "GREEN", uid: "", name: "Bot Verde", control: "BOT" },
        { color: "PURPLE", uid: "", name: "Vago", control: "OFF" },
      ],
      bannerMessage: "Bob entrou na sala!",
      bannerColor: "BLUE",
      bannerIsCapture: false,
      updatedAt: new Date(Date.now() - 3000),
    })
  );

  await assertFails(
    bobDb.collection("matches").doc("match_1").update({
      status: "PLAYING",
      updatedAt: new Date(Date.now() - 2500),
    })
  );

  await assertSucceeds(
    aliceDb.collection("matches").doc("match_1").update({
      status: "PLAYING",
      bannerMessage: "Partida iniciada!",
      bannerColor: "RED",
      bannerIsCapture: false,
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  await assertFails(charlieDb.collection("matches").doc("match_1").get());
  await assertFails(
    charlieDb.collection("matches").doc("match_1").update({
      diceValue: 6,
      updatedAt: new Date(Date.now() - 1500),
    })
  );

  await assertFails(
    bobDb.collection("matches").doc("match_1").update({
      diceValue: 6,
      isAdminOverride: true,
      updatedAt: new Date(Date.now() - 1500),
    })
  );

  await assertFails(
    bobDb.collection("matches").doc("match_1").update({
      diceValue: 4,
      diceValue2: 7,
      updatedAt: new Date(Date.now() - 1400),
    })
  );

  await assertSucceeds(
    aliceDb.collection("matches").doc("match_1").update({
      phase: "SELECTING_PAWN",
      diceValue: 6,
      diceValue2: 3,
      remainingDieIndices: [0, 1],
      selectedDieIndex: 1,
      pendingBonusTurn: false,
      updatedAt: new Date(Date.now() - 1300),
    })
  );

  const finishedPawns = new Array(16).fill(-1);
  finishedPawns[4] = 85;
  finishedPawns[5] = 85;
  finishedPawns[6] = 85;
  finishedPawns[7] = 85;
  await assertSucceeds(
    bobDb.collection("matches").doc("match_1").update({
      status: "FINISHED",
      pawns: finishedPawns,
      finishedColors: ["BLUE"],
      winnerUid: BOB_UID,
      phase: "GAME_OVER",
      bannerMessage: "Bob venceu!",
      bannerColor: "BLUE",
      bannerIsCapture: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertFails(
    aliceDb.collection("matches").doc("match_1").update({
      diceValue: 3,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Virtual chips: starter balance, daily bonus cooldown, anti-cheat bounds, and verified Admin grant", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const fakeAdminDb = testEnv.authenticatedContext("fake_admin", { email: "bytekwanza@gmail.com", email_verified: false }).firestore();
  const adminDb = testEnv.authenticatedContext("real_admin", { email: "bytekwanza@gmail.com", email_verified: true }).firestore();
  const created = new Date(Date.now() - 25 * 3600 * 1000);

  // Cannot create user with inflated chips
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      provider: "google.com",
      chips: 50000,
      wins: 0,
      matchesPlayed: 0,
      captures: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Valid starter user creation (1000 chips)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      provider: "google.com",
      chips: 1000,
      wins: 0,
      matchesPlayed: 0,
      captures: 0,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    aliceDb.collection("playerProfiles").doc(ALICE_UID).set({
      ...validPlayerProfilePayload(ALICE_UID, "Alice", "ALC123", created),
      chips: 1000,
    })
  );

  // Regular user cannot arbitrarily inflate chips
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      chips: 5000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Daily free bonus (+250) via WriteBatch succeeds once
  const claimNow = new Date(Date.now() - 5000);
  const bonusBatch = aliceDb.batch();
  bonusBatch.update(aliceDb.collection("users").doc(ALICE_UID), {
    chips: 1250,
    lastDailyBonusAt: claimNow,
    updatedAt: claimNow,
  });
  bonusBatch.update(aliceDb.collection("playerProfiles").doc(ALICE_UID), {
    chips: 1250,
    updatedAt: claimNow,
  });
  await assertSucceeds(bonusBatch.commit());

  // Immediate second daily bonus claim fails cooldown
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      chips: 1500,
      lastDailyBonusAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Non-admin & unverified email cannot grant chips
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      chips: 3000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    fakeAdminDb.collection("users").doc(ALICE_UID).update({
      chips: 3000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Verified Admin can inspect user & grant chips atomically
  await assertSucceeds(adminDb.collection("users").doc(ALICE_UID).get());
  const adminBatch = adminDb.batch();
  const grantTs = new Date(Date.now() - 1000);
  adminBatch.update(adminDb.collection("users").doc(ALICE_UID), {
    chips: 2250,
    updatedAt: grantTs,
  });
  adminBatch.update(adminDb.collection("playerProfiles").doc(ALICE_UID), {
    chips: 2250,
    updatedAt: grantTs,
  });
  await assertSucceeds(adminBatch.commit());
});

test("Virtual chips: atomic stake create/join, leave refund, and idempotent win pot claim", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const t0 = new Date(Date.now() - 10000);

  // Seed Alice and Bob with 1000 chips each
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID, displayName: "Alice", chips: 1000, wins: 0, matchesPlayed: 0, captures: 0, createdAt: t0, updatedAt: t0,
    })
  );
  await assertSucceeds(
    aliceDb.collection("playerProfiles").doc(ALICE_UID).set({
      ...validPlayerProfilePayload(ALICE_UID, "Alice", "ALC123", t0), chips: 1000,
    })
  );
  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID, displayName: "Bob", chips: 1000, wins: 0, matchesPlayed: 0, captures: 0, createdAt: t0, updatedAt: t0,
    })
  );
  await assertSucceeds(
    bobDb.collection("playerProfiles").doc(BOB_UID).set({
      ...validPlayerProfilePayload(BOB_UID, "Bob", "BOB456", t0), chips: 1000,
    })
  );

  // Alice creates a 100-chip room atomically
  const t1 = new Date(Date.now() - 8000);
  const createBatch = aliceDb.batch();
  createBatch.set(aliceDb.collection("matches").doc("stake_m1"), {
    ...validMatchPayload(ALICE_UID, t1),
    stakeChips: 100,
    potChips: 100,
    stakePaidUids: [ALICE_UID],
  });
  createBatch.update(aliceDb.collection("users").doc(ALICE_UID), { chips: 900, updatedAt: t1 });
  createBatch.update(aliceDb.collection("playerProfiles").doc(ALICE_UID), { chips: 900, updatedAt: t1 });
  await assertSucceeds(createBatch.commit());

  // Bob joins & pays 100 chips atomically
  const t2 = new Date(Date.now() - 6000);
  const joinBatch = bobDb.batch();
  joinBatch.update(bobDb.collection("matches").doc("stake_m1"), {
    memberUids: [ALICE_UID, BOB_UID],
    stakePaidUids: [ALICE_UID, BOB_UID],
    potChips: 200,
    slots: [
      { color: "RED", uid: ALICE_UID, name: "Alice", control: "HUMAN" },
      { color: "BLUE", uid: BOB_UID, name: "Bob", control: "HUMAN" },
      { color: "GREEN", uid: "", name: "Bot Verde", control: "BOT" },
      { color: "PURPLE", uid: "", name: "Vago", control: "OFF" },
    ],
    bannerMessage: "Bob entrou!",
    bannerColor: "BLUE",
    bannerIsCapture: false,
    updatedAt: t2,
  });
  joinBatch.update(bobDb.collection("users").doc(BOB_UID), { chips: 900, updatedAt: t2 });
  joinBatch.update(bobDb.collection("playerProfiles").doc(BOB_UID), { chips: 900, updatedAt: t2 });
  await assertSucceeds(joinBatch.commit());

  // Bob leaves waiting room and gets atomic 100-chip refund
  const t3 = new Date(Date.now() - 5000);
  const leaveBatch = bobDb.batch();
  leaveBatch.update(bobDb.collection("matches").doc("stake_m1"), {
    memberUids: [ALICE_UID],
    stakePaidUids: [ALICE_UID],
    potChips: 100,
    slots: [
      { color: "RED", uid: ALICE_UID, name: "Alice", control: "HUMAN" },
      { color: "BLUE", uid: "", name: "Vago", control: "OFF" },
      { color: "GREEN", uid: "", name: "Bot Verde", control: "BOT" },
      { color: "PURPLE", uid: "", name: "Vago", control: "OFF" },
    ],
    bannerMessage: "Bob saiu.",
    bannerColor: "RED",
    bannerIsCapture: false,
    updatedAt: t3,
  });
  leaveBatch.update(bobDb.collection("users").doc(BOB_UID), {
    chips: 1000,
    lastRefundMatchId: "stake_m1",
    updatedAt: t3,
  });
  leaveBatch.update(bobDb.collection("playerProfiles").doc(BOB_UID), { chips: 1000, updatedAt: t3 });
  await assertSucceeds(leaveBatch.commit());

  // Bob rejoins, match starts and Bob wins the 200-chip pot
  const t4 = new Date(Date.now() - 4000);
  const rejoinBatch = bobDb.batch();
  rejoinBatch.update(bobDb.collection("matches").doc("stake_m1"), {
    memberUids: [ALICE_UID, BOB_UID],
    stakePaidUids: [ALICE_UID, BOB_UID],
    potChips: 200,
    slots: [
      { color: "RED", uid: ALICE_UID, name: "Alice", control: "HUMAN" },
      { color: "BLUE", uid: BOB_UID, name: "Bob", control: "HUMAN" },
      { color: "GREEN", uid: "", name: "Bot Verde", control: "BOT" },
      { color: "PURPLE", uid: "", name: "Vago", control: "OFF" },
    ],
    bannerMessage: "Bob voltou!",
    bannerColor: "BLUE",
    bannerIsCapture: false,
    updatedAt: t4,
  });
  rejoinBatch.update(bobDb.collection("users").doc(BOB_UID), { chips: 900, updatedAt: t4 });
  rejoinBatch.update(bobDb.collection("playerProfiles").doc(BOB_UID), { chips: 900, updatedAt: t4 });
  await assertSucceeds(rejoinBatch.commit());

  await assertSucceeds(
    aliceDb.collection("matches").doc("stake_m1").update({
      status: "PLAYING",
      updatedAt: new Date(Date.now() - 3000),
    })
  );

  const finishedPawns = new Array(16).fill(-1);
  finishedPawns[4] = 85;
  finishedPawns[5] = 85;
  finishedPawns[6] = 85;
  finishedPawns[7] = 85;
  await assertSucceeds(
    bobDb.collection("matches").doc("stake_m1").update({
      status: "FINISHED",
      pawns: finishedPawns,
      finishedColors: ["BLUE"],
      winnerUid: BOB_UID,
      phase: "GAME_OVER",
      bannerMessage: "Bob venceu!",
      bannerColor: "BLUE",
      bannerIsCapture: false,
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Non-winner Alice cannot claim Bob's pot
  const badClaim = aliceDb.batch();
  const t5 = new Date(Date.now() - 1500);
  badClaim.set(aliceDb.collection("users").doc(ALICE_UID).collection("claimedMatches").doc("stake_m1"), {
    matchId: "stake_m1",
    potChips: 200,
    createdAt: t5,
  });
  badClaim.update(aliceDb.collection("users").doc(ALICE_UID), {
    chips: 1100,
    lastRewardMatchId: "stake_m1",
    updatedAt: t5,
  });
  await assertFails(badClaim.commit());

  // Winner Bob claims 200 chips once
  const winClaim = bobDb.batch();
  const t6 = new Date(Date.now() - 1000);
  winClaim.set(bobDb.collection("users").doc(BOB_UID).collection("claimedMatches").doc("stake_m1"), {
    matchId: "stake_m1",
    potChips: 200,
    createdAt: t6,
  });
  winClaim.update(bobDb.collection("users").doc(BOB_UID), {
    chips: 1100,
    lastRewardMatchId: "stake_m1",
    updatedAt: t6,
  });
  winClaim.update(bobDb.collection("playerProfiles").doc(BOB_UID), {
    chips: 1100,
    updatedAt: t6,
  });
  await assertSucceeds(winClaim.commit());

  // Duplicate claim for same match fails
  const dupClaim = bobDb.batch();
  const t7 = new Date(Date.now() - 500);
  dupClaim.set(bobDb.collection("users").doc(BOB_UID).collection("claimedMatches").doc("stake_m1"), {
    matchId: "stake_m1",
    potChips: 200,
    createdAt: t7,
  });
  dupClaim.update(bobDb.collection("users").doc(BOB_UID), {
    chips: 1300,
    lastRewardMatchId: "stake_m1",
    updatedAt: t7,
  });
  await assertFails(dupClaim.commit());
});

test("PendingBonusSteps, finished match one-time rematch link, and animated emoji reactions enforce security rules", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("matches").doc("match_r1").set({
      ...validMatchPayload(ALICE_UID, created),
      pendingBonusSteps: [],
    })
  );
  await assertSucceeds(
    bobDb.collection("matches").doc("match_r1").update({
      memberUids: [ALICE_UID, BOB_UID],
      slots: [
        { color: "RED", uid: ALICE_UID, name: "Alice", control: "HUMAN" },
        { color: "BLUE", uid: BOB_UID, name: "Bob", control: "HUMAN" },
        { color: "GREEN", uid: "", name: "Bot Verde", control: "BOT" },
        { color: "PURPLE", uid: "", name: "Vago", control: "OFF" },
      ],
      bannerMessage: "Bob entrou!",
      bannerColor: "BLUE",
      bannerIsCapture: false,
      updatedAt: new Date(Date.now() - 8000),
    })
  );

  // Member Alice sends animated emoji reaction
  await assertSucceeds(
    aliceDb.collection("matches").doc("match_r1").collection("reactions").doc("rx_1").set({
      senderUid: ALICE_UID,
      senderName: "Alice",
      senderColor: "RED",
      emojiId: "FIRE",
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: new Date(Date.now() - 6000),
    })
  );

  // Invalid emojiId or non-member reaction fails
  await assertFails(
    aliceDb.collection("matches").doc("match_r1").collection("reactions").doc("rx_bad").set({
      senderUid: ALICE_UID,
      senderName: "Alice",
      senderColor: "RED",
      emojiId: "INVALID_EMOJI",
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: new Date(Date.now() - 5500),
    })
  );
  await assertFails(
    charlieDb.collection("matches").doc("match_r1").collection("reactions").doc("rx_charlie").set({
      senderUid: CHARLIE_UID,
      senderName: "Charlie",
      senderColor: "GREEN",
      emojiId: "LAUGH",
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      createdAt: new Date(Date.now() - 5000),
    })
  );
  await assertSucceeds(
    bobDb.collection("matches").doc("match_r1").collection("reactions")
      .where("memberUids", "array-contains", BOB_UID).get()
  );

  // Start and update pendingBonusSteps during PLAYING
  await assertSucceeds(
    aliceDb.collection("matches").doc("match_r1").update({
      status: "PLAYING",
      pendingBonusSteps: [20],
      updatedAt: new Date(Date.now() - 4000),
    })
  );

  // Finish match
  const finishedPawns = new Array(16).fill(-1);
  finishedPawns[0] = 85;
  finishedPawns[1] = 85;
  finishedPawns[2] = 85;
  finishedPawns[3] = 85;
  await assertSucceeds(
    aliceDb.collection("matches").doc("match_r1").update({
      status: "FINISHED",
      pawns: finishedPawns,
      finishedColors: ["RED"],
      winnerUid: ALICE_UID,
      pendingBonusSteps: [],
      phase: "GAME_OVER",
      bannerMessage: "Alice venceu!",
      bannerColor: "RED",
      bannerIsCapture: false,
      updatedAt: new Date(Date.now() - 3000),
    })
  );

  // Cannot link rematchMatchId to a non-existent match
  await assertFails(
    bobDb.collection("matches").doc("match_r1").update({
      rematchMatchId: "ghost_match",
      updatedAt: new Date(Date.now() - 2500),
    })
  );

  // Non-member Charlie cannot link rematch
  await assertFails(
    charlieDb.collection("matches").doc("match_r1").update({
      rematchMatchId: "match_r2",
      updatedAt: new Date(Date.now() - 2500),
    })
  );

  // Member Bob atomically creates rematch_r2 and links rematchMatchId once
  const tRematch = new Date(Date.now() - 2000);
  const rematchBatch = bobDb.batch();
  rematchBatch.set(bobDb.collection("matches").doc("match_r2"), validMatchPayload(BOB_UID, tRematch));
  rematchBatch.update(bobDb.collection("matches").doc("match_r1"), {
    rematchMatchId: "match_r2",
    updatedAt: tRematch,
  });
  await assertSucceeds(rematchBatch.commit());

  // Cannot overwrite rematchMatchId a second time or tamper with winnerUid
  await assertFails(
    aliceDb.collection("matches").doc("match_r1").update({
      rematchMatchId: "match_r3",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    bobDb.collection("matches").doc("match_r1").update({
      winnerUid: BOB_UID,
      rematchMatchId: "match_r2",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});


