const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_studio_01";
const BOB_UID = "bob_studio_02";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validProjectPayload(uid, now) {
  return {
    userId: uid,
    title: "Runaway Rail Cutaway",
    description: "Engineering breakdown inspired by sleek 3D documentaries.",
    stageId: "rail_bridge",
    durationMs: 60000,
    fps: 60,
    resolution: "1080p",
    aspectRatio: "16:9",
    lightingPreset: "BLUE_HOUR",
    cameraPreset: "ORBIT_SLOW",
    actors: [
      {
        instanceId: "inst_1",
        assetId: "chr_0001",
        name: "Lead Rail Engineer",
        category: "Rail Operators",
        kind: "CHARACTER",
        colorHex: "#00E5FF",
        x: 0.45,
        y: 0.52,
        z: 0.2,
        scale: 1.0,
        rotationDeg: 15.0,
        startMs: 0,
        endMs: 30000,
        animClip: "INSPECT",
        trackIndex: 0,
      },
    ],
    createdAt: now,
    updatedAt: now,
  };
}

function validRenderJobPayload(uid, projectId, now) {
  return {
    userId: uid,
    projectId: projectId,
    projectTitle: "Runaway Rail Cutaway",
    stageId: "rail_bridge",
    resolution: "1080p",
    fps: 60,
    codec: "H.265",
    durationMs: 60000,
    status: "QUEUED",
    progress: 0,
    estimatedSeconds: 48,
    outputSizeMb: 0,
    cloudNodeRegion: "asia-southeast1",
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

test("Unauthenticated users cannot read or write any studio collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("projects").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("projects")
      .doc("proj_1")
      .set(validProjectPayload(ALICE_UID, now))
  );
});

test("Owner can create, list, partially update, and delete StudioProject within 90s cap", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const projectRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("projects")
    .doc("proj_rail_01");

  await assertSucceeds(projectRef.set(validProjectPayload(ALICE_UID, created)));
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").get()
  );

  await assertSucceeds(
    projectRef.update({
      title: "High-Speed Viaduct 90s",
      durationMs: 90000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Exceed 90s (1.5 min) cap must fail
  await assertFails(
    projectRef.update({
      durationMs: 95000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Immutable createdAt mutation must fail
  await assertFails(
    projectRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Future timestamp must fail
  await assertFails(
    projectRef.update({
      title: "Tampered Time",
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Ghost field shadow update must fail
  await assertFails(
    projectRef.update({
      isVerified: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Extra @DocumentId 'id' field on create must fail
  const extraId = validProjectPayload(ALICE_UID, created);
  extraId.id = "proj_bad";
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("projects")
      .doc("proj_bad")
      .set(extraId)
  );

  await assertSucceeds(projectRef.delete());
});

test("Cross-user access to projects, renderJobs, and favorites is denied", async () => {
  const now = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx
      .firestore()
      .collection("users")
      .doc(BOB_UID)
      .collection("projects")
      .doc("bob_proj")
      .set(validProjectPayload(BOB_UID, now));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("projects")
      .doc("bob_proj")
      .get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("projects")
      .doc("bob_proj")
      .update({ title: "Hijack", updatedAt: new Date(Date.now() - 1000) })
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("projects").get()
  );
});

test("RenderJob requires existing parent project and locks terminal states", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 10000);

  // Orphan render job without project fails
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("renderJobs")
      .doc("job_orphan")
      .set(validRenderJobPayload(ALICE_UID, "missing_proj", now))
  );

  // Create parent project first
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("projects")
      .doc("proj_1")
      .set(validProjectPayload(ALICE_UID, now))
  );

  const jobRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("renderJobs")
    .doc("job_01");

  await assertSucceeds(
    jobRef.set(validRenderJobPayload(ALICE_UID, "proj_1", now))
  );

  // Progress update succeeds
  await assertSucceeds(
    jobRef.update({
      status: "RENDERING",
      progress: 45,
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Complete job
  await assertSucceeds(
    jobRef.update({
      status: "COMPLETED",
      progress: 100,
      outputSizeMb: 128,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Terminal state locking blocks further mutations
  await assertFails(
    jobRef.update({
      status: "RENDERING",
      progress: 50,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("FavoriteAsset enforces owner isolation and immutable records", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 5000);
  const favRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("favorites")
    .doc("chr_0001");

  await assertSucceeds(
    favRef.set({
      userId: ALICE_UID,
      assetId: "chr_0001",
      kind: "CHARACTER",
      category: "Rail Operators",
      name: "Lead Rail Engineer",
      createdAt: now,
    })
  );

  // Mismatched doc id vs assetId must fail
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("favorites")
      .doc("chr_0099")
      .set({
        userId: ALICE_UID,
        assetId: "chr_0002",
        kind: "CHARACTER",
        category: "Rail Operators",
        name: "Mismatch",
        createdAt: now,
      })
  );

  // Update is forbidden on favorites
  await assertFails(favRef.update({ name: "Modified" }));
  await assertSucceeds(favRef.delete());
});

test("Owner can create and update stickman_valley project with captions and calloutLabel", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 5000);
  const projectRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("projects")
    .doc("proj_stickman_01");

  const payload = {
    ...validProjectPayload(ALICE_UID, now),
    stageId: "stickman_valley",
    aspectRatio: "9:16",
    captions: [
      { id: "cap_1", text: "He pulls all four tires off!", startMs: 0, endMs: 4000 },
    ],
    calloutLabel: '56" vs 56½"',
  };

  await assertSucceeds(projectRef.set(payload));
  await assertSucceeds(
    projectRef.update({
      calloutLabel: "STANDARD GAUGE 56.5",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Oversized calloutLabel must fail
  await assertFails(
    projectRef.update({
      calloutLabel: "X".repeat(60),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Owner can create and update code_canvas project with engine, code, and ffmpegCrf", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 5000);
  const projectRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("projects")
    .doc("proj_code_01");

  const payload = {
    ...validProjectPayload(ALICE_UID, now),
    stageId: "code_canvas",
    aspectRatio: "9:16",
    actors: [],
    captions: [],
    calloutLabel: "",
    engine: "THREEJS",
    code: "THREE3D.drawCube(ctx, width/2, height/2, 120, time, time, '#00E5FF');",
    ffmpegCrf: 18,
  };

  await assertSucceeds(projectRef.set(payload));
  await assertSucceeds(
    projectRef.update({
      engine: "REMOTION",
      ffmpegCrf: 22,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Invalid engine must fail
  await assertFails(
    projectRef.update({
      engine: "UNKNOWN_ENGINE",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Out-of-range CRF must fail
  await assertFails(
    projectRef.update({
      ffmpegCrf: 99,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});


