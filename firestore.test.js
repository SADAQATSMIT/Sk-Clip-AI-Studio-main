const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_studio_123";
const BOB_UID = "bob_studio_456";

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

function validProfile(uid, ts) {
  return {
    userId: uid,
    displayName: "SK Creator",
    email: "creator@skstudio.app",
    plan: "FREE",
    defaultSourceLang: "ENGLISH",
    defaultTargetLang: "URDU",
    preferredVoice: "STUDIO_PRO",
    autoCaptionsEnabled: true,
    speechRate: 1.0,
    totalExports: 0,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validProject(uid, ts) {
  return {
    userId: uid,
    title: "Tech Launch Reel",
    description: "Short clip for YouTube Shorts",
    videoUri: "content://media/picker/123",
    videoFileName: "launch_demo.mp4",
    durationMs: 120000,
    sourceLanguage: "ENGLISH",
    targetLanguage: "HINDI",
    status: "UPLOADED",
    trimStartMs: 0,
    trimEndMs: 120000,
    playbackSpeed: 1.0,
    audioMuted: false,
    brightness: 0.0,
    aspectRatio: "RATIO_9_16",
    transcriptText: "Welcome to SK Clip AI Studio.",
    translatedText: "",
    voiceOverScript: "",
    voiceStyle: "STUDIO_PRO",
    captionStyle: "BASIC",
    clipCount: 0,
    subtitleCount: 0,
    createdAt: ts,
    updatedAt: ts,
  };
}

test("Unauthenticated users cannot read or write user data or projects", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ts = new Date(Date.now() - 2000);
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, ts)));
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("projects").get());
});

test("Owner can create, read, and partially update profile", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, ts))
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      plan: "PREMIUM",
      defaultTargetLang: "HINDI",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Owner can manage projects, clips, and subtitles with full isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  const projRef = aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1");
  await assertSucceeds(projRef.set(validProject(ALICE_UID, ts)));

  // Empty & populated subcollection list works for owner
  await assertSucceeds(projRef.collection("clips").get());
  await assertSucceeds(projRef.collection("subtitles").get());

  // Partial update on project
  await assertSucceeds(
    projRef.update({
      trimStartMs: 5000,
      trimEndMs: 65000,
      captionStyle: "NEON_GLOW",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject extra @DocumentId field "id"
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_bad").set({
      id: "proj_bad",
      ...validProject(ALICE_UID, ts),
    })
  );

  // Add clip
  const clipRef = projRef.collection("clips").doc("clip_1");
  await assertSucceeds(
    clipRef.set({
      userId: ALICE_UID,
      projectId: "proj_1",
      title: "Opening Hook",
      hookSummary: "High energy intro",
      startMs: 0,
      endMs: 28000,
      viralScore: 92,
      origin: "AUTO_AI",
      language: "ENGLISH",
      selected: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject clip where endMs < startMs
  await assertFails(
    projRef.collection("clips").doc("clip_bad").set({
      userId: ALICE_UID,
      projectId: "proj_1",
      title: "Invalid Range",
      startMs: 30000,
      endMs: 10000,
      viralScore: 50,
      origin: "MANUAL",
      language: "URDU",
      selected: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Add subtitle segment
  const subRef = projRef.collection("subtitles").doc("sub_1");
  await assertSucceeds(
    subRef.set({
      userId: ALICE_UID,
      projectId: "proj_1",
      index: 0,
      startMs: 0,
      endMs: 4500,
      originalText: "Welcome to SK Clip AI Studio.",
      translatedText: "ایس کے کلپ اے آئی اسٹوڈیو میں خوش آمدید۔",
      language: "URDU",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Cross-user isolation: Bob cannot read or mutate Alice's profile, project, clip, or subtitle
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("projects").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").update({
      title: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").collection("clips").doc("clip_1").delete()
  );
});
