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
const OWNER_UID = "owner_uid_999";
const OWNER_EMAIL = "arpichouhan106@gmail.com";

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

function nowTs() {
  return new Date(Date.now() - 1000);
}

test("Unauthenticated users cannot read protected collections or invalid rooms", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").limit(25).get());
  await assertFails(unauthDb.collection("rooms").doc("room_unknown").collection("messages").get());
  await assertFails(unauthDb.collection("private_chats").get());
  await assertFails(unauthDb.collection("host_chats").get());
});

test("Public user profile vs private PII isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();

  const ts = nowTs();
  // Alice creates her public profile (no email/Google name)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      nickname: "AliceDost",
      uniqueId: "#SUK4821",
      avatarIndex: 2,
      online: true,
      lastSeenAt: ts,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Alice creates her private info
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("private").doc("info").set({
      userId: ALICE_UID,
      email: "alice@example.com",
      googleName: "Alice Real Name",
      blockedUserIds: [],
      sukoonUnlocked: false,
      extraMessagesUnlocked: false,
      dailyAiCount: 0,
      dailyAiDate: "2026-12-03",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob can read Alice's public profile (get), list /users with limit <= 100, cannot list /users without limit, and CANNOT read Alice's private PII
  await assertSucceeds(bobDb.collection("users").doc(ALICE_UID).get());
  await assertSucceeds(bobDb.collection("users").limit(25).get());
  await assertFails(bobDb.collection("users").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("private").doc("info").get());

  // Shadow update with ghost field fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      nickname: "AliceNew",
      isVerified: true,
      updatedAt: nowTs(),
    })
  );

  // Valid partial update succeeds (including custom @username)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      nickname: "AliceNew",
      nicknameLower: "alicenew",
      uniqueId: "@arpi_01",
      usernameLower: "arpi_01",
      updatedAt: nowTs(),
    })
  );
});

test("Unique username & ID lookup prevents duplicates and list scraping", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = nowTs();

  await assertSucceeds(
    aliceDb.collection("unique_ids").doc("arpi_01").set({
      userId: ALICE_UID,
      uniqueId: "@arpi_01",
      usernameLower: "arpi_01",
      nickname: "AliceDost",
      nicknameLower: "alicedost",
      avatarIndex: 2,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob cannot overwrite/claim the same username @arpi_01
  await assertFails(
    bobDb.collection("unique_ids").doc("arpi_01").set({
      userId: BOB_UID,
      uniqueId: "@arpi_01",
      usernameLower: "arpi_01",
      nickname: "BobDost",
      nicknameLower: "bobdost",
      avatarIndex: 1,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(bobDb.collection("unique_ids").doc("arpi_01").get());
  await assertFails(bobDb.collection("unique_ids").get());
});

test("Public room messages allow valid rooms and reject spoofing or invalid rooms", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = nowTs();

  await assertSucceeds(
    aliceDb.collection("rooms").doc("room_chai").collection("messages").doc("msg_1").set({
      senderId: ALICE_UID,
      senderName: "AliceDost",
      senderUniqueId: "#SUK4821",
      senderAvatarIndex: 2,
      text: "Chai peene aao doston!",
      roomId: "room_chai",
      createdAt: ts,
    })
  );

  // Sender spoofing fails
  await assertFails(
    aliceDb.collection("rooms").doc("room_chai").collection("messages").doc("msg_2").set({
      senderId: BOB_UID,
      senderName: "Bob",
      senderUniqueId: "#SUK1234",
      senderAvatarIndex: 1,
      text: "Spoof",
      roomId: "room_chai",
      createdAt: ts,
    })
  );

  // Valid voice message succeeds
  await assertSucceeds(
    aliceDb.collection("rooms").doc("room_chai").collection("messages").doc("msg_voice_ok").set({
      senderId: ALICE_UID,
      senderName: "AliceDost",
      senderUniqueId: "#SUK4821",
      senderAvatarIndex: 2,
      text: "🎤 Voice message (0:09)",
      audioBase64: "AAAAIGZ0eXBpc29tAAACAGlzb21pc28y",
      durationSec: 9,
      roomId: "room_chai",
      createdAt: ts,
    })
  );

  // Voice message up to 25 seconds succeeds
  await assertSucceeds(
    aliceDb.collection("rooms").doc("room_chai").collection("messages").doc("msg_voice_25s").set({
      senderId: ALICE_UID,
      senderName: "AliceDost",
      senderUniqueId: "#SUK4821",
      senderAvatarIndex: 2,
      text: "🎤 Voice message (0:25)",
      audioBase64: "AAAAIGZ0eXBpc29tAAACAGlzb21pc28y",
      durationSec: 25,
      roomId: "room_chai",
      createdAt: ts,
    })
  );

  // Voice message exceeding 25 seconds fails
  await assertFails(
    aliceDb.collection("rooms").doc("room_chai").collection("messages").doc("msg_voice_too_long").set({
      senderId: ALICE_UID,
      senderName: "AliceDost",
      senderUniqueId: "#SUK4821",
      senderAvatarIndex: 2,
      text: "🎤 Voice message (0:26)",
      audioBase64: "AAAAIGZ0eXBpc29tAAACAGlzb21pc28y",
      durationSec: 26,
      roomId: "room_chai",
      createdAt: ts,
    })
  );

  // Voice message exceeding 180KB Base64 fails
  await assertFails(
    aliceDb.collection("rooms").doc("room_chai").collection("messages").doc("msg_voice_too_big").set({
      senderId: ALICE_UID,
      senderName: "AliceDost",
      senderUniqueId: "#SUK4821",
      senderAvatarIndex: 2,
      text: "🎤 Voice message (0:25)",
      audioBase64: "A".repeat(180001),
      durationSec: 25,
      roomId: "room_chai",
      createdAt: ts,
    })
  );

  // Invalid room fails
  await assertFails(
    aliceDb.collection("rooms").doc("room_unknown").collection("messages").doc("msg_3").set({
      senderId: ALICE_UID,
      senderName: "AliceDost",
      senderUniqueId: "#SUK4821",
      senderAvatarIndex: 2,
      text: "Hi",
      roomId: "room_unknown",
      createdAt: ts,
    })
  );
});

test("Public room auto-clean allows deleting expired (>24h) messages and DESC limit(100) query", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID, { email: OWNER_EMAIL, email_verified: true }).firestore();

  const recentTs = nowTs();
  const expiredTs = new Date(Date.now() - 25 * 60 * 60 * 1000);

  await testEnv.withSecurityRulesDisabled(async (context) => {
    const adminRoomRef = context.firestore().collection("rooms").doc("room_gupshup").collection("messages");
    await adminRoomRef.doc("msg_recent_alice").set({
      senderId: ALICE_UID,
      senderName: "AliceDost",
      senderUniqueId: "#SUK4821",
      senderAvatarIndex: 2,
      text: "Recent message",
      roomId: "room_gupshup",
      createdAt: recentTs,
    });
    await adminRoomRef.doc("msg_expired_alice").set({
      senderId: ALICE_UID,
      senderName: "AliceDost",
      senderUniqueId: "#SUK4821",
      senderAvatarIndex: 2,
      text: "Old expired message",
      roomId: "room_gupshup",
      createdAt: expiredTs,
    });
  });

  // Matches Kotlin repository query: orderBy("createdAt", DESCENDING).limit(100)
  await assertSucceeds(
    bobDb.collection("rooms").doc("room_gupshup").collection("messages")
      .orderBy("createdAt", "desc")
      .limit(100)
      .get()
  );

  // Bob cannot delete Alice's recent (<24h) message
  await assertFails(
    bobDb.collection("rooms").doc("room_gupshup").collection("messages").doc("msg_recent_alice").delete()
  );

  // Bob CAN auto-clean Alice's expired (>24h) message
  await assertSucceeds(
    bobDb.collection("rooms").doc("room_gupshup").collection("messages").doc("msg_expired_alice").delete()
  );

  // Owner CAN manually clear Alice's recent message anytime
  await assertSucceeds(
    ownerDb.collection("rooms").doc("room_gupshup").collection("messages").doc("msg_recent_alice").delete()
  );
});

test("Private chats isolate participants and enforce query filters", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext("charlie_303").firestore();
  const chatId = `${ALICE_UID}_${BOB_UID}`;
  const ts = nowTs();

  await assertSucceeds(
    aliceDb.collection("private_chats").doc(chatId).set({
      participantIds: [ALICE_UID, BOB_UID],
      user1Id: ALICE_UID,
      user1Name: "AliceDost",
      user1UniqueId: "#SUK4821",
      user1AvatarIndex: 2,
      user2Id: BOB_UID,
      user2Name: "BobDost",
      user2UniqueId: "#SUK9988",
      user2AvatarIndex: 4,
      lastMessage: "Namaste!",
      lastSenderId: ALICE_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    bobDb.collection("private_chats").doc(chatId).collection("messages").doc("pm_1").set({
      chatId,
      participantIds: [ALICE_UID, BOB_UID],
      senderId: BOB_UID,
      senderName: "BobDost",
      text: "Namaste Alice!",
      createdAt: nowTs(),
    })
  );

  // Valid private voice message succeeds
  await assertSucceeds(
    aliceDb.collection("private_chats").doc(chatId).collection("messages").doc("pm_voice_ok").set({
      chatId,
      participantIds: [ALICE_UID, BOB_UID],
      senderId: ALICE_UID,
      senderName: "AliceDost",
      text: "🎤 Voice message (0:09)",
      audioBase64: "AAAAIGZ0eXBpc29tAAACAGlzb21pc28y",
      durationSec: 9,
      createdAt: nowTs(),
    })
  );

  // Invalid private voice message (>25s) fails
  await assertFails(
    aliceDb.collection("private_chats").doc(chatId).collection("messages").doc("pm_voice_too_long").set({
      chatId,
      participantIds: [ALICE_UID, BOB_UID],
      senderId: ALICE_UID,
      senderName: "AliceDost",
      text: "🎤 Voice message (0:28)",
      audioBase64: "AAAAIGZ0eXBpc29tAAACAGlzb21pc28y",
      durationSec: 28,
      createdAt: nowTs(),
    })
  );

  // Filtered participant list query succeeds for Bob
  await assertSucceeds(
    bobDb.collection("private_chats").where("participantIds", "array-contains", BOB_UID).get()
  );

  // Unfiltered list fails
  await assertFails(bobDb.collection("private_chats").get());

  // Outsider cannot read chat, direct message, unfiltered messages, or Alice's messages
  await assertFails(outsiderDb.collection("private_chats").doc(chatId).get());
  await assertFails(outsiderDb.collection("private_chats").doc(chatId).collection("messages").doc("pm_1").get());
  await assertFails(outsiderDb.collection("private_chats").doc(chatId).collection("messages").get());
  await assertFails(
    outsiderDb.collection("private_chats").doc(chatId).collection("messages").where("participantIds", "array-contains", ALICE_UID).get()
  );
});

test("Host chats protect mode toggle to verified owner email only", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const spoofedOwnerDb = testEnv.authenticatedContext("spoof_uid", { email: "fake_owner@example.com", email_verified: true }).firestore();
  const verifiedOwnerDb = testEnv.authenticatedContext(OWNER_UID, { email: OWNER_EMAIL, email_verified: true }).firestore();
  const ts = nowTs();

  // Alice creates her Dil Se Saathi thread in AI mode
  await assertSucceeds(
    aliceDb.collection("host_chats").doc(ALICE_UID).set({
      userId: ALICE_UID,
      userName: "AliceDost",
      userUniqueId: "#SUK4821",
      userAvatarIndex: 2,
      mode: "AI",
      aiStyle: "Friendly Saathi",
      lastMessage: "Hello Saathi",
      lastMessageBy: "USER",
      lastUserMessageAt: ts,
      unreadForOwner: 1,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Alice cannot switch her own mode to HUMAN
  await assertFails(
    aliceDb.collection("host_chats").doc(ALICE_UID).update({
      mode: "HUMAN",
      updatedAt: nowTs(),
    })
  );

  // Spoofed unverified owner email cannot list host_chats or toggle mode
  await assertFails(spoofedOwnerDb.collection("host_chats").get());
  await assertFails(
    spoofedOwnerDb.collection("host_chats").doc(ALICE_UID).update({
      mode: "HUMAN",
      updatedAt: nowTs(),
    })
  );

  // Verified owner can list inbox, toggle mode to HUMAN, and send OWNER message
  await assertSucceeds(verifiedOwnerDb.collection("host_chats").get());
  await assertSucceeds(
    verifiedOwnerDb.collection("host_chats").doc(ALICE_UID).update({
      mode: "HUMAN",
      updatedAt: nowTs(),
    })
  );
  await assertSucceeds(
    verifiedOwnerDb.collection("host_chats").doc(ALICE_UID).collection("messages").doc("hm_owner_1").set({
      userId: ALICE_UID,
      senderId: OWNER_UID,
      senderName: "Dil Se Saathi (Host)",
      senderRole: "OWNER",
      text: "Main khud baat kar rahi hoon!",
      createdAt: nowTs(),
    })
  );

  // User can send a valid <=25s voice message in Dil Se Sukoon
  await assertSucceeds(
    aliceDb.collection("host_chats").doc(ALICE_UID).collection("messages").doc("hm_voice_ok").set({
      userId: ALICE_UID,
      senderId: ALICE_UID,
      senderName: "AliceDost",
      senderRole: "USER",
      style: "Dil Se Sukoon",
      text: "🎤 Voice message (0:22)",
      audioBase64: "AAAAIGZ0eXBpc29tAAACAGlzb21pc28y",
      durationSec: 22,
      createdAt: nowTs(),
    })
  );

  // Host voice message >25s fails
  await assertFails(
    aliceDb.collection("host_chats").doc(ALICE_UID).collection("messages").doc("hm_voice_too_long").set({
      userId: ALICE_UID,
      senderId: ALICE_UID,
      senderName: "AliceDost",
      senderRole: "USER",
      style: "Dil Se Sukoon",
      text: "🎤 Voice message (0:28)",
      audioBase64: "AAAAIGZ0eXBpc29tAAACAGlzb21pc28y",
      durationSec: 28,
      createdAt: nowTs(),
    })
  );
});

test("User reports can be created by signed-in users and only read by verified owner", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const verifiedOwnerDb = testEnv.authenticatedContext(OWNER_UID, { email: OWNER_EMAIL, email_verified: true }).firestore();

  await assertSucceeds(
    aliceDb.collection("reports").doc("rep_1").set({
      reporterId: ALICE_UID,
      reportedUserId: BOB_UID,
      reportedUserName: "BobDost",
      contextType: "PUBLIC_ROOM",
      contextId: "room_chai",
      reason: "Abusive language",
      createdAt: nowTs(),
    })
  );

  await assertFails(aliceDb.collection("reports").get());
  await assertSucceeds(verifiedOwnerDb.collection("reports").get());
});

test("Users can delete their own account data but cannot delete others", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = nowTs();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      nickname: "AliceDost",
      uniqueId: "#SUK4821",
      avatarIndex: 2,
      online: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("private").doc("info").set({
      userId: ALICE_UID,
      email: "alice@example.com",
      googleName: "Alice",
      blockedUserIds: [],
      sukoonUnlocked: false,
      extraMessagesUnlocked: false,
      dailyAiCount: 0,
      dailyAiDate: "2026-12-03",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("unique_ids").doc("SUK4821").set({
      userId: ALICE_UID,
      uniqueId: "#SUK4821",
      nickname: "AliceDost",
      avatarIndex: 2,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("host_chats").doc(ALICE_UID).set({
      userId: ALICE_UID,
      userName: "AliceDost",
      userUniqueId: "#SUK4821",
      userAvatarIndex: 2,
      mode: "AI",
      aiStyle: "Friendly Saathi",
      lastMessage: "Hi",
      lastMessageBy: "USER",
      unreadForOwner: 1,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob cannot delete Alice's records
  await assertFails(bobDb.collection("users").doc(ALICE_UID).delete());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("private").doc("info").delete());
  await assertFails(bobDb.collection("unique_ids").doc("SUK4821").delete());
  await assertFails(bobDb.collection("host_chats").doc(ALICE_UID).delete());

  // Alice can delete her own records
  await assertSucceeds(aliceDb.collection("host_chats").doc(ALICE_UID).delete());
  await assertSucceeds(aliceDb.collection("unique_ids").doc("SUK4821").delete());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("private").doc("info").delete());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).delete());
});

test("24-hour Personal Stories enforce visibility, viewer tracking, and author-only delete", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = nowTs();
  const createdMs = Date.now() - 1000;
  const expiresMs = createdMs + 86400000;

  // Alice posts a followers-only story allowing only Alice (not Bob)
  await assertSucceeds(
    aliceDb.collection("stories").doc("story_followers_1").set({
      authorId: ALICE_UID,
      authorName: "AliceDost",
      authorUniqueId: "@alice_01",
      authorAvatarIndex: 2,
      storyType: "TEXT",
      caption: "Chai aur sukoon",
      bgStyleIndex: 1,
      visibility: "FOLLOWERS",
      allowedViewerIds: [ALICE_UID],
      viewerIds: [],
      createdAtMs: createdMs,
      expiresAtMs: expiresMs,
      createdAt: ts,
    })
  );

  // Bob cannot read or list followers-only story he isn't allowed on
  await assertFails(bobDb.collection("stories").doc("story_followers_1").get());

  // Alice posts an EVERYONE photo story
  await assertSucceeds(
    aliceDb.collection("stories").doc("story_public_1").set({
      authorId: ALICE_UID,
      authorName: "AliceDost",
      authorUniqueId: "@alice_01",
      authorAvatarIndex: 2,
      storyType: "PHOTO",
      imageBase64: "dGVzdF9iYXNlNjRfaW1hZ2U=",
      caption: "Evening sunset",
      bgStyleIndex: 0,
      visibility: "EVERYONE",
      allowedViewerIds: [],
      viewerIds: [],
      createdAtMs: createdMs,
      expiresAtMs: expiresMs,
      createdAt: ts,
    })
  );

  // Bob can query EVERYONE stories and mark viewed
  await assertSucceeds(bobDb.collection("stories").where("visibility", "==", "EVERYONE").get());
  await assertSucceeds(
    bobDb.collection("stories").doc("story_public_1").update({
      viewerIds: [BOB_UID],
    })
  );

  // Bob cannot delete Alice's story; Alice can
  await assertFails(bobDb.collection("stories").doc("story_public_1").delete());
  await assertSucceeds(aliceDb.collection("stories").doc("story_public_1").delete());

  // Full HD DP up to 220KB succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      nickname: "AliceDost",
      uniqueId: "@alice_01",
      avatarIndex: 2,
      avatarBase64: "A".repeat(200000),
      online: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Flexible Video Story <= 30s with music & video_chunks succeeds
  await assertSucceeds(
    aliceDb.collection("stories").doc("story_video_1").set({
      authorId: ALICE_UID,
      authorName: "AliceDost",
      authorUniqueId: "@alice_01",
      authorAvatarIndex: 2,
      storyType: "VIDEO",
      videoChunkCount: 1,
      videoDurationMs: 12000,
      musicTitle: "Bansuri Sukoon",
      musicArtist: "Mera Sukoon Studio",
      musicCoverUrl: "https://example.com/cover.jpg",
      musicUrl: "https://example.com/bansuri.mp3",
      musicStartMs: 8000,
      musicDurationMs: 15000,
      overlayText: "Sukoon",
      overlayTextColor: 0xFFFFFFFF,
      overlayTextFont: "ITALIC_SHAYARI",
      overlayTextX: 0.5,
      overlayTextY: 0.4,
      caption: "Peaceful evening video",
      bgStyleIndex: 0,
      visibility: "FOLLOWERS",
      allowedViewerIds: [BOB_UID],
      viewerIds: [],
      createdAtMs: createdMs,
      expiresAtMs: expiresMs,
      createdAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("stories").doc("story_video_1").collection("video_chunks").doc("chunk_0").set({
      authorId: ALICE_UID,
      chunkIndex: 0,
      data: "AAAAIGZ0eXBpc29tAAACAGlzb21pc28y",
      createdAt: ts,
    })
  );

  // Allowed follower Bob can read chunk; outsider Charlie cannot
  const charlieDb = testEnv.authenticatedContext("charlie_303").firestore();
  await assertSucceeds(bobDb.collection("stories").doc("story_video_1").collection("video_chunks").get());
  await assertFails(charlieDb.collection("stories").doc("story_video_1").collection("video_chunks").get());

  // Video story > 30000 ms is rejected
  await assertFails(
    aliceDb.collection("stories").doc("story_video_too_long").set({
      authorId: ALICE_UID,
      authorName: "AliceDost",
      authorUniqueId: "@alice_01",
      authorAvatarIndex: 2,
      storyType: "VIDEO",
      videoBase64: "AAAAIGZ0eXBpc29tAAACAGlzb21pc28y",
      videoDurationMs: 45000,
      caption: "Too long",
      bgStyleIndex: 0,
      visibility: "EVERYONE",
      allowedViewerIds: [],
      viewerIds: [],
      createdAtMs: createdMs,
      expiresAtMs: expiresMs,
      createdAt: ts,
    })
  );
});

test("Dil Ki Baat anonymous wall enforces alias, reactions, gold highlight, and deletion", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = nowTs();
  const createdMs = Date.now() - 1000;

  // Non-anonymous alias fails
  await assertFails(
    aliceDb.collection("confessions").doc("conf_bad_alias").set({
      authorId: ALICE_UID,
      displayAlias: "AliceReal",
      text: "Hello",
      category: "Dil Ki Baat",
      heartUserIds: [],
      hugUserIds: [],
      sparkleUserIds: [],
      goldHighlightUntilMs: 0,
      createdAtMs: createdMs,
      createdAt: ts,
    })
  );

  // Valid anonymous post succeeds
  await assertSucceeds(
    aliceDb.collection("confessions").doc("conf_1").set({
      authorId: ALICE_UID,
      displayAlias: "Ek Anjaan Saathi",
      text: "Aaj dil halka karne ka mann tha.",
      category: "Dil Ki Baat",
      heartUserIds: [],
      hugUserIds: [],
      sparkleUserIds: [],
      goldHighlightUntilMs: 0,
      createdAtMs: createdMs,
      createdAt: ts,
    })
  );

  // Bob can read and react, cannot tamper with goldHighlightUntilMs or delete
  await assertSucceeds(bobDb.collection("confessions").get());
  await assertSucceeds(
    bobDb.collection("confessions").doc("conf_1").update({
      heartUserIds: [BOB_UID],
    })
  );
  await assertFails(
    bobDb.collection("confessions").doc("conf_1").update({
      goldHighlightUntilMs: createdMs + 7200000,
    })
  );
  await assertFails(bobDb.collection("confessions").doc("conf_1").delete());

  // Alice can gold-highlight and delete her own confession
  await assertSucceeds(
    aliceDb.collection("confessions").doc("conf_1").update({
      goldHighlightUntilMs: createdMs + 7200000,
    })
  );
  await assertSucceeds(aliceDb.collection("confessions").doc("conf_1").delete());
});

test("Username-to-email mapping blocks list scraping, prevents spoofing, and supports single-doc lookup for login", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const ts = nowTs();

  // Unauthenticated or spoofed email write fails
  await assertFails(
    unauthDb.collection("usernames").doc("arpi_01").set({
      uid: ALICE_UID,
      email: "alice@example.com",
      updatedAt: ts,
    })
  );
  await assertFails(
    bobDb.collection("usernames").doc("bob_spoof").set({
      uid: BOB_UID,
      email: "alice@example.com",
      updatedAt: ts,
    })
  );

  // Owner writes valid mapping matching their token email
  await assertSucceeds(
    aliceDb.collection("usernames").doc("arpi_01").set({
      uid: ALICE_UID,
      email: "alice@example.com",
      updatedAt: ts,
    })
  );

  // Bob cannot overwrite or delete Alice's mapping
  await assertFails(
    bobDb.collection("usernames").doc("arpi_01").set({
      uid: BOB_UID,
      email: "bob@example.com",
      updatedAt: ts,
    })
  );
  await assertFails(bobDb.collection("usernames").doc("arpi_01").delete());

  // Single-doc get works for login/forgot-password lookup, while list scraping is blocked
  await assertSucceeds(unauthDb.collection("usernames").doc("arpi_01").get());
  await assertFails(unauthDb.collection("usernames").get());
  await assertFails(bobDb.collection("usernames").get());

  // Alice can delete her own mapping
  await assertSucceeds(aliceDb.collection("usernames").doc("arpi_01").delete());
});

test("Multi-ID linked profiles under same Google account work seamlessly while blocking spoofing", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const ALICE_SUB_UID = `${ALICE_UID}_1700000001`;
  const ts = nowTs();

  // Primary ID + Linked 2nd ID under Alice's Google account
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      ownerUid: ALICE_UID,
      email: "alice@example.com",
      nickname: "AliceMain",
      nicknameLower: "alicemain",
      uniqueId: "@alice_main",
      usernameLower: "alice_main",
      avatarIndex: 1,
      online: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Linked 2nd profile created in batch/transaction style
  const batch = aliceDb.batch();
  batch.set(aliceDb.collection("users").doc(ALICE_SUB_UID), {
    userId: ALICE_SUB_UID,
    ownerUid: ALICE_UID,
    email: "alice@example.com",
    nickname: "AliceAlt",
    nicknameLower: "alicealt",
    uniqueId: "@alice_alt",
    usernameLower: "alice_alt",
    avatarIndex: 3,
    online: true,
    createdAt: ts,
    updatedAt: ts,
  });
  batch.set(aliceDb.collection("users").doc(ALICE_SUB_UID).collection("private").doc("info"), {
    userId: ALICE_SUB_UID,
    email: "alice@example.com",
    googleName: "Alice",
    blockedUserIds: [],
    sukoonUnlocked: false,
    extraMessagesUnlocked: false,
    dailyAiCount: 0,
    dailyAiDate: "2026-12-15",
    createdAt: ts,
    updatedAt: ts,
  });
  batch.set(aliceDb.collection("unique_ids").doc("alice_alt"), {
    userId: ALICE_SUB_UID,
    uniqueId: "@alice_alt",
    usernameLower: "alice_alt",
    nickname: "AliceAlt",
    nicknameLower: "alicealt",
    avatarIndex: 3,
    createdAt: ts,
    updatedAt: ts,
  });
  await assertSucceeds(batch.commit());

  // Querying linked IDs by Google email or ownerUid succeeds
  await assertSucceeds(aliceDb.collection("users").where("email", "==", "alice@example.com").limit(20).get());
  await assertSucceeds(aliceDb.collection("users").where("ownerUid", "==", ALICE_UID).limit(20).get());

  // Bob CANNOT spoof Alice's ownerUid or email when creating a profile
  await assertFails(
    bobDb.collection("users").doc("spoof_sub_uid").set({
      userId: "spoof_sub_uid",
      ownerUid: ALICE_UID,
      email: "alice@example.com",
      nickname: "FakeAlice",
      uniqueId: "@fake_alice",
      avatarIndex: 0,
      online: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_SUB_UID).update({ nickname: "Hacked", updatedAt: nowTs() }));
  await assertFails(bobDb.collection("users").doc(ALICE_SUB_UID).collection("private").doc("info").get());

  // Alice's linked sub-profile can map username, send chat request, accept/chat, post story, and receive notification
  await assertSucceeds(
    aliceDb.collection("usernames").doc("alice_alt").set({
      uid: ALICE_SUB_UID,
      email: "alice@example.com",
      updatedAt: ts,
    })
  );

  const pairId = `${ALICE_SUB_UID}_${BOB_UID}`;
  await assertSucceeds(
    aliceDb.collection("chat_requests").doc(pairId).set({
      participantIds: [ALICE_SUB_UID, BOB_UID],
      ownerUids: [ALICE_UID, BOB_UID],
      requesterId: ALICE_SUB_UID,
      requesterName: "AliceAlt",
      requesterUniqueId: "@alice_alt",
      requesterAvatarIndex: 3,
      receiverId: BOB_UID,
      receiverName: "BobDost",
      receiverUniqueId: "#SUK9988",
      receiverAvatarIndex: 4,
      status: "PENDING",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    bobDb.collection("chat_requests").doc(pairId).update({
      status: "ACCEPTED",
      ownerUids: [ALICE_UID, BOB_UID],
      updatedAt: nowTs(),
    })
  );
  await assertSucceeds(
    bobDb.collection("private_chats").doc(pairId).set({
      participantIds: [ALICE_SUB_UID, BOB_UID],
      ownerUids: [ALICE_UID, BOB_UID],
      user1Id: ALICE_SUB_UID,
      user1Name: "AliceAlt",
      user1UniqueId: "@alice_alt",
      user1AvatarIndex: 3,
      user2Id: BOB_UID,
      user2Name: "BobDost",
      user2UniqueId: "#SUK9988",
      user2AvatarIndex: 4,
      lastMessage: "Accepted!",
      lastSenderId: BOB_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("private_chats").doc(pairId).collection("messages").doc("m_sub_1").set({
      chatId: pairId,
      participantIds: [ALICE_SUB_UID, BOB_UID],
      ownerUids: [ALICE_UID, BOB_UID],
      senderId: ALICE_SUB_UID,
      senderName: "AliceAlt",
      text: "Hi from my second ID!",
      createdAt: nowTs(),
    })
  );
  await assertSucceeds(aliceDb.collection("private_chats").where("ownerUids", "array-contains", ALICE_UID).get());
  await assertSucceeds(aliceDb.collection("private_chats").doc(pairId).collection("messages").where("ownerUids", "array-contains", ALICE_UID).get());

  // Notifications for linked sub-profile
  await assertSucceeds(
    bobDb.collection("notifications").doc(ALICE_SUB_UID).collection("items").doc("n1").set({
      type: "STORY_LIKE",
      senderUid: BOB_UID,
      senderName: "BobDost",
      title: "Story Liked ❤️",
      body: "@bob liked your story",
      timestamp: ts,
      isRead: false,
    })
  );
  await assertSucceeds(aliceDb.collection("notifications").doc(ALICE_SUB_UID).collection("items").where("isRead", "==", false).get());
  await assertFails(bobDb.collection("notifications").doc(ALICE_SUB_UID).collection("items").get());

  // Stories posted & queried by linked sub-profile
  await assertSucceeds(
    aliceDb.collection("stories").doc("sub_story_1").set({
      authorId: ALICE_SUB_UID,
      ownerUid: ALICE_UID,
      authorName: "AliceAlt",
      authorUniqueId: "@alice_alt",
      authorAvatarIndex: 3,
      storyType: "TEXT",
      caption: "Alt account story",
      bgStyleIndex: 0,
      visibility: "FOLLOWERS",
      allowedViewerIds: [BOB_UID],
      allowedOwnerUids: [ALICE_UID, BOB_UID],
      viewerIds: [],
      createdAtMs: Date.now() - 1000,
      expiresAtMs: Date.now() + 86400000,
      createdAt: ts,
    })
  );
  await assertSucceeds(aliceDb.collection("stories").where("ownerUid", "==", ALICE_UID).limit(30).get());
  await assertSucceeds(aliceDb.collection("stories").where("allowedOwnerUids", "array-contains", ALICE_UID).limit(100).get());

  // Alice can delete only her secondary profile without touching primary profile
  await assertSucceeds(aliceDb.collection("stories").doc("sub_story_1").delete());
  await assertSucceeds(aliceDb.collection("usernames").doc("alice_alt").delete());
  await assertSucceeds(aliceDb.collection("unique_ids").doc("alice_alt").delete());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_SUB_UID).collection("private").doc("info").delete());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_SUB_UID).delete());
});

test("Strict 2-button registration saves uid/name/username and unauthenticated login query enforces limit(1)", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@gmail.com", email_verified: true }).firestore();
  const ts = nowTs();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      userId: ALICE_UID,
      ownerUid: ALICE_UID,
      email: "alice@gmail.com",
      name: "Alice Verma",
      nickname: "Alice Verma",
      nicknameLower: "alice verma",
      username: "alice_v",
      uniqueId: "@alice_v",
      usernameLower: "alice_v",
      avatarIndex: 0,
      online: true,
      lastSeenAt: ts,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Unauthenticated login/reset lookup with exact limit(1) succeeds
  await assertSucceeds(
    unauthDb.collection("users").where("username", "==", "alice_v").limit(1).get()
  );

  // Unauthenticated bulk listing or unfiltered collection scan still fails
  await assertFails(unauthDb.collection("users").limit(25).get());
  await assertFails(unauthDb.collection("users").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
});

test("Dil Ki Baat styled studio card + music creation, POST_LIKE alert, and strict author/admin-only delete", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID, { email: "arpichouhan106@gmail.com", email_verified: true }).firestore();
  const ts = nowTs();

  await assertSucceeds(
    aliceDb.collection("confessions").doc("styled_post_1").set({
      authorId: ALICE_UID,
      displayAlias: "Ek Anjaan Saathi",
      text: "Shaam ki chai aur kuch purani yaadein...",
      category: "Sukoon",
      moodTag: "✨ Sukoon",
      bgThemeId: "SHAAM_CHAI_MOON",
      particleEffect: "FIREFLIES",
      fontStyle: "POETIC_ITALIC",
      musicTitle: "Kesariya",
      musicArtist: "Arijit Singh",
      musicCoverUrl: "https://is1-ssl.mzstatic.com/image/thumb/sample.jpg",
      musicUrl: "https://audio-ssl.itunes.apple.com/itunes-assets/sample.m4a",
      musicStartMs: 5000,
      musicDurationMs: 15000,
      heartUserIds: [],
      hugUserIds: [],
      sparkleUserIds: [],
      goldHighlightUntilMs: 0,
      createdAtMs: Date.now() - 1000,
      createdAt: ts,
    })
  );

  // Invalid particleEffect is rejected
  await assertFails(
    aliceDb.collection("confessions").doc("styled_post_bad").set({
      authorId: ALICE_UID,
      displayAlias: "Ek Anjaan Saathi",
      text: "Invalid effect test",
      category: "Sukoon",
      particleEffect: "LASER_BEAM",
      heartUserIds: [],
      hugUserIds: [],
      sparkleUserIds: [],
      goldHighlightUntilMs: 0,
      createdAtMs: Date.now() - 1000,
      createdAt: ts,
    })
  );

  // Bob can react HEART and notify Alice
  await assertSucceeds(
    bobDb.collection("confessions").doc("styled_post_1").update({
      heartUserIds: [BOB_UID],
    })
  );
  await assertSucceeds(
    bobDb.collection("notifications").doc(ALICE_UID).collection("items").doc("like_post_1").set({
      type: "POST_LIKE",
      senderUid: BOB_UID,
      senderName: "BobDost",
      title: "New Like ❤️",
      body: "@bob_dost liked your Dil Ki Baat post ❤️",
      timestamp: ts,
      isRead: false,
    })
  );

  // Public viewer Bob CANNOT delete Alice's Dil Ki Baat post
  await assertFails(bobDb.collection("confessions").doc("styled_post_1").delete());

  // Author Alice CAN delete her own post
  await assertSucceeds(aliceDb.collection("confessions").doc("styled_post_1").delete());

  // Admin can delete any post
  await assertSucceeds(
    bobDb.collection("confessions").doc("styled_post_2").set({
      authorId: BOB_UID,
      displayAlias: "Ek Anjaan Saathi",
      text: "Admin moderation test",
      category: "Dil Ki Baat",
      moodTag: "🌙 Tanhaai",
      bgThemeId: "STARRY_MIDNIGHT",
      particleEffect: "HEARTS",
      fontStyle: "CURSIVE",
      heartUserIds: [],
      hugUserIds: [],
      sparkleUserIds: [],
      goldHighlightUntilMs: 0,
      createdAtMs: Date.now() - 1000,
      createdAt: ts,
    })
  );
  await assertSucceeds(ownerDb.collection("confessions").doc("styled_post_2").delete());
});

test("Smart Listener settings, live 30s auto-routing queue, star rating, and UPI reward claims", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID, { email: OWNER_EMAIL, email_verified: true }).firestore();
  const ts = nowTs();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      nickname: "AliceListener",
      uniqueId: "@alice_listener",
      avatarIndex: 2,
      online: true,
      listenerMode: true,
      listenerStatus: "ONLINE",
      listenerTopics: ["💔 Breakup & Heartbreak", "🌿 Zindagi & Sukoon"],
      listenerRating: 0,
      ratingSum: 0,
      ratingCount: 0,
      listenerSessionsCount: 0,
      upiId: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Owner updates her UPI ID & topics
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      upiId: "alice@upi",
      listenerSessionsCount: 5,
      updatedAt: nowTs(),
    })
  );

  // Bob can rate Alice (1..5 stars)
  await assertSucceeds(
    bobDb.collection("users").doc(ALICE_UID).update({
      ratingSum: 5,
      ratingCount: 1,
      listenerRating: 5.0,
      updatedAt: nowTs(),
    })
  );

  // Bob cannot give 6 stars or modify Alice's upiId
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      ratingSum: 11,
      ratingCount: 2,
      listenerRating: 5.5,
      updatedAt: nowTs(),
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      upiId: "hacker@upi",
      updatedAt: nowTs(),
    })
  );

  // Bob creates a live listener request
  await assertSucceeds(
    bobDb.collection("live_listener_requests").doc("req_live_1").set({
      requesterId: BOB_UID,
      requesterName: "BobDost",
      requesterUniqueId: "#SUK9988",
      requesterAvatarIndex: 4,
      mood: "💔 Breakup & Heartbreak",
      status: "waiting",
      createdAtMs: Date.now() - 1000,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Alice queries waiting requests and matches it atomically
  await assertSucceeds(
    aliceDb.collection("live_listener_requests").where("status", "==", "waiting").limit(20).get()
  );
  await assertSucceeds(
    aliceDb.collection("live_listener_requests").doc("req_live_1").update({
      status: "matched",
      acceptedByUid: ALICE_UID,
      acceptedByName: "AliceListener",
      chatId: `${ALICE_UID}_${BOB_UID}`,
      updatedAt: nowTs(),
    })
  );

  // Reward claims enforce >= 51 and owner isolation
  await assertFails(
    aliceDb.collection("reward_claims").doc("claim_low").set({
      uid: ALICE_UID,
      username: "@alice_listener",
      email: "alice@example.com",
      upiId: "alice@upi",
      amount: 50,
      sessionsCount: 5,
      likesCount: 0,
      status: "pending",
      timestamp: nowTs(),
    })
  );
  await assertSucceeds(
    aliceDb.collection("reward_claims").doc("claim_ok").set({
      uid: ALICE_UID,
      username: "@alice_listener",
      email: "alice@example.com",
      upiId: "alice@upi",
      amount: 51,
      sessionsCount: 5,
      likesCount: 500,
      postIds: ["conf_winner_1"],
      paidTalkMinutes: 10,
      status: "pending",
      timestamp: nowTs(),
    })
  );
  await assertSucceeds(aliceDb.collection("reward_claims").where("uid", "==", ALICE_UID).get());
  await assertFails(bobDb.collection("reward_claims").where("uid", "==", ALICE_UID).get());
  await assertSucceeds(ownerDb.collection("reward_claims").get());
});

test("1-on-1 chat timestamps, seen receipts, reactions, liveMood, and heartbeat touch rules", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const outsiderDb = testEnv.authenticatedContext("charlie_303").firestore();
  const chatId = `${ALICE_UID}_${BOB_UID}`;
  const ts = nowTs();
  const clientNow = Date.now() - 500;

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      nickname: "AliceDost",
      uniqueId: "#SUK4821",
      avatarIndex: 2,
      online: true,
      liveMood: "🌿 Sukoon",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Alice updates her liveMood pill
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      liveMood: "🥺 Yaad aa rahi hai",
      updatedAt: nowTs(),
    })
  );

  // Bob cannot hijack Alice's liveMood
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      liveMood: "😴 Thaka hua",
      updatedAt: nowTs(),
    })
  );

  await assertSucceeds(
    aliceDb.collection("private_chats").doc(chatId).set({
      participantIds: [ALICE_UID, BOB_UID],
      user1Id: ALICE_UID,
      user1Name: "AliceDost",
      user1UniqueId: "#SUK4821",
      user1AvatarIndex: 2,
      user2Id: BOB_UID,
      user2Name: "BobDost",
      user2UniqueId: "#SUK9988",
      user2AvatarIndex: 4,
      lastMessage: "Hi Bob!",
      lastSenderId: ALICE_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Alice sends a message with timestamp & unseen metadata
  await assertSucceeds(
    aliceDb.collection("private_chats").doc(chatId).collection("messages").doc("msg_seen_test").set({
      chatId,
      participantIds: [ALICE_UID, BOB_UID],
      senderId: ALICE_UID,
      senderName: "AliceDost",
      text: "Kaise ho?",
      timestamp: clientNow,
      isSeen: false,
      seenAt: 0,
      reaction: "",
      messageType: "text",
      createdAt: ts,
    })
  );

  // Sender Alice cannot mark her own message as seen
  await assertFails(
    aliceDb.collection("private_chats").doc(chatId).collection("messages").doc("msg_seen_test").update({
      isSeen: true,
      seenAt: Date.now(),
    })
  );

  // Recipient Bob marks Alice's message as seen
  await assertSucceeds(
    bobDb.collection("private_chats").doc(chatId).collection("messages").doc("msg_seen_test").update({
      isSeen: true,
      seenAt: Date.now(),
    })
  );

  // Either participant can double-tap react on the message
  await assertSucceeds(
    bobDb.collection("private_chats").doc(chatId).collection("messages").doc("msg_seen_test").update({
      reaction: "💓",
    })
  );
  await assertSucceeds(
    aliceDb.collection("private_chats").doc(chatId).collection("messages").doc("msg_seen_test").update({
      reaction: "❤️",
    })
  );

  // Participant cannot edit message text during reaction update
  await assertFails(
    bobDb.collection("private_chats").doc(chatId).collection("messages").doc("msg_seen_test").update({
      text: "Tampered",
      reaction: "😂",
    })
  );

  // Outsider cannot update reaction or seen state
  await assertFails(
    outsiderDb.collection("private_chats").doc(chatId).collection("messages").doc("msg_seen_test").update({
      reaction: "🔥",
    })
  );

  // Alice sends a Heartbeat Touch signal on chat doc and message subcollection
  await assertSucceeds(
    aliceDb.collection("private_chats").doc(chatId).update({
      lastHeartbeatAt: Date.now(),
      heartbeatFromUid: ALICE_UID,
      lastMessage: "💓 Sent a Heartbeat Touch",
      lastSenderId: ALICE_UID,
      updatedAt: nowTs(),
    })
  );
  await assertSucceeds(
    aliceDb.collection("private_chats").doc(chatId).collection("messages").doc("msg_hb_1").set({
      chatId,
      participantIds: [ALICE_UID, BOB_UID],
      senderId: ALICE_UID,
      senderName: "AliceDost",
      text: "💓 Sent a Heartbeat Touch",
      timestamp: Date.now(),
      isSeen: false,
      seenAt: 0,
      messageType: "heartbeat",
      createdAt: nowTs(),
    })
  );
});

test("Owner dashboard moderation, global notice, escalation alerts, gestures, and bell filtering", async () => {
  const ownerDb = testEnv.authenticatedContext(OWNER_UID, { email: OWNER_EMAIL, email_verified: true }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const ts = nowTs();
  const chatId = `${ALICE_UID}_${BOB_UID}`;

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      nickname: "AliceDost",
      uniqueId: "#SUK4821",
      avatarIndex: 2,
      online: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Owner can block and unblock user; non-owner cannot set blockedByOwner
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      blockedByOwner: true,
      updatedAt: nowTs(),
    })
  );
  await assertSucceeds(
    ownerDb.collection("users").doc(ALICE_UID).update({
      blockedByOwner: true,
      updatedAt: nowTs(),
    })
  );
  await assertSucceeds(ownerDb.collection("users").get());

  // Global notice: owner writes, signed-in reads, non-owner fails to write
  await assertFails(
    aliceDb.collection("app_config").doc("global_notice").set({
      message: "Fake notice",
      isActive: true,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    ownerDb.collection("app_config").doc("global_notice").set({
      message: "Welcome to Mera Sukoon!",
      isActive: true,
      updatedBy: OWNER_EMAIL,
      updatedAt: ts,
    })
  );
  await assertSucceeds(aliceDb.collection("app_config").doc("global_notice").get());

  // Listener escalation notification + auto-route host_chats HUMAN mode
  await assertSucceeds(
    aliceDb.collection("owner_notifications").doc("esc_1").set({
      toEmail: OWNER_EMAIL,
      type: "owner_listener_escalation",
      title: "🔔 Direct Listener Request",
      message: "AliceDost ko abhi baat karni hai",
      isRead: false,
      timestamp: Date.now(),
      userId: ALICE_UID,
      userName: "AliceDost",
      userUniqueId: "#SUK4821",
      chatId,
      listenerId: BOB_UID,
      mood: "💔 Breakup & Heartbreak",
      createdAt: ts,
    })
  );
  await assertFails(bobDb.collection("owner_notifications").get());
  await assertSucceeds(ownerDb.collection("owner_notifications").get());
  await assertSucceeds(ownerDb.collection("owner_notifications").doc("esc_1").update({ isRead: true }));

  // Normal host_chat without escalation cannot force HUMAN, escalated host_chat can
  await assertFails(
    bobDb.collection("host_chats").doc(BOB_UID).set({
      userId: BOB_UID,
      userName: "BobDost",
      userUniqueId: "#SUK9988",
      userAvatarIndex: 4,
      mode: "HUMAN",
      aiStyle: "Dil Se Sukoon",
      lastMessage: "Hi",
      lastMessageBy: "USER",
      unreadForOwner: 1,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("host_chats").doc(ALICE_UID).set({
      userId: ALICE_UID,
      userName: "AliceDost",
      userUniqueId: "#SUK4821",
      userAvatarIndex: 2,
      mode: "HUMAN",
      aiStyle: "Dil Se Sukoon",
      lastMessage: "Listener offline fallback",
      lastMessageBy: "USER",
      unreadForOwner: 1,
      escalatedFromListener: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bell notifications reject CHAT_MESSAGE & STORY_REPLY, allow FOLLOW_REQUEST
  await assertFails(
    aliceDb.collection("notifications").doc(BOB_UID).collection("items").doc("n_chat").set({
      type: "CHAT_MESSAGE",
      senderUid: ALICE_UID,
      senderName: "AliceDost",
      title: "Chat",
      body: "Hi",
      isRead: false,
      timestamp: ts,
    })
  );
  await assertFails(
    aliceDb.collection("notifications").doc(BOB_UID).collection("items").doc("n_sr").set({
      type: "STORY_REPLY",
      senderUid: ALICE_UID,
      senderName: "AliceDost",
      title: "Reply",
      body: "Nice",
      isRead: false,
      timestamp: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("notifications").doc(BOB_UID).collection("items").doc("n_fol").set({
      type: "FOLLOW_REQUEST",
      senderUid: ALICE_UID,
      senderName: "AliceDost",
      title: "Follow Request",
      body: "AliceDost wants to connect",
      isRead: false,
      timestamp: ts,
    })
  );

  // Private chat gesture message & reward claim admin mark paid
  await assertSucceeds(
    aliceDb.collection("private_chats").doc(chatId).set({
      participantIds: [ALICE_UID, BOB_UID],
      user1Id: ALICE_UID,
      user1Name: "AliceDost",
      user1UniqueId: "#SUK4821",
      user1AvatarIndex: 2,
      user2Id: BOB_UID,
      user2Name: "BobDost",
      user2UniqueId: "#SUK9988",
      user2AvatarIndex: 4,
      lastMessage: "🤗 Sent a Warm Hug",
      lastSenderId: ALICE_UID,
      lastGestureEmoji: "🤗",
      lastGestureLabel: "Warm Hug",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("private_chats").doc(chatId).collection("messages").doc("msg_g1").set({
      chatId,
      participantIds: [ALICE_UID, BOB_UID],
      senderId: ALICE_UID,
      senderName: "AliceDost",
      text: "🤗 Sent a Warm Hug",
      timestamp: Date.now(),
      isSeen: false,
      seenAt: 0,
      messageType: "gesture",
      createdAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("reward_claims").doc("claim_admin_1").set({
      uid: ALICE_UID,
      username: "@alice",
      userName: "AliceDost",
      email: "alice@example.com",
      upiId: "alice@okaxis",
      amount: 250,
      sessionsCount: 50,
      likesCount: 1500,
      listenerRating: 4.8,
      status: "pending",
      timestamp: ts,
    })
  );
  await assertFails(
    aliceDb.collection("reward_claims").doc("claim_admin_1").update({ status: "paid" })
  );
  await assertSucceeds(
    ownerDb.collection("reward_claims").doc("claim_admin_1").update({ status: "paid" })
  );

  // Real-time custom emoji gesture & live mood updates on private_chats succeed for participants and fail for outsiders
  const nowMs = Date.now();
  await assertSucceeds(
    aliceDb.collection("private_chats").doc(chatId).update({
      lastHeartbeatAt: nowMs,
      heartbeatFromUid: ALICE_UID,
      lastGestureEmoji: "🥰",
      lastGestureLabel: "Favorite Touch",
      lastGestureAt: nowMs,
      gestureFromUid: ALICE_UID,
      lastMessage: "🥰 Sent a Special Touch",
      lastSenderId: ALICE_UID,
      updatedAt: nowTs(),
    })
  );
  await assertSucceeds(
    bobDb.collection("private_chats").doc(chatId).update({
      lastMoodEmoji: "🥺",
      lastMoodText: "Miss You",
      lastMoodAt: nowMs + 100,
      moodFromUid: BOB_UID,
      updatedAt: nowTs(),
    })
  );
  const outsiderDb = testEnv.authenticatedContext("charlie_out_99").firestore();
  await assertFails(
    outsiderDb.collection("private_chats").doc(chatId).update({
      lastMoodEmoji: "😡",
      lastMoodAt: nowMs + 200,
      moodFromUid: "charlie_out_99",
      updatedAt: nowTs(),
    })
  );

  // Admin can toggle blockedByOwner & listenerMode/listenerStatus on another user's profile; non-admin fails
  await assertSucceeds(
    ownerDb.collection("users").doc(ALICE_UID).update({
      listenerMode: true,
      listenerStatus: "ONLINE",
      updatedAt: nowTs(),
    })
  );
  await assertSucceeds(
    ownerDb.collection("users").doc(ALICE_UID).update({
      blockedByOwner: true,
      updatedAt: nowTs(),
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      listenerMode: false,
      updatedAt: nowTs(),
    })
  );

  // Admin can delete any inappropriate Dil Ki Baat confession post
  await assertSucceeds(
    aliceDb.collection("confessions").doc("conf_mod_1").set({
      authorId: ALICE_UID,
      displayAlias: "Ek Anjaan Saathi",
      text: "Testing moderation",
      category: "SUKOON",
      heartUserIds: [],
      hugUserIds: [],
      sparkleUserIds: [],
      goldHighlightUntilMs: 0,
      createdAtMs: Date.now(),
      createdAt: ts,
    })
  );
  await assertFails(bobDb.collection("confessions").doc("conf_mod_1").delete());
  await assertSucceeds(ownerDb.collection("confessions").doc("conf_mod_1").delete());
});
