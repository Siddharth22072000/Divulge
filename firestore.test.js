const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_user_123";
const BOB_UID = "bob_user_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validNotePayload(userId, overrides = {}) {
  const ts = new Date(Date.now() - 5000);
  return {
    userId,
    title: "Q1 Product Kickoff",
    rawTranscript: "uh hey team let's ship the voice notes feature by Friday and ping Maya for QA",
    formattedContent: "Let's target Friday for shipping voice notes and loop in Maya for QA.",
    detectedIntent: "Action Items",
    outputMode: "ACTION_ITEMS",
    tone: "CONCISE",
    customPrompt: "Turn into crisp bullet points",
    actionItems: ["Ship voice notes feature by Friday", "Ping Maya for QA"],
    tags: ["product", "launch"],
    durationSeconds: 18,
    wordCount: 12,
    pinned: false,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function validPrefsPayload(userId, overrides = {}) {
  const ts = new Date(Date.now() - 5000);
  return {
    userId,
    displayName: "Alice",
    defaultMode: "AUTO",
    tone: "NATURAL",
    customVocabulary: ["Divulge", "KMP", "Maya"],
    customInstruction: "Keep action items concise",
    removeFillers: true,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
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

test("Unauthenticated users cannot read or write preferences or notes", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).set(validPrefsPayload(ALICE_UID)));
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("notes").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("notes").doc("note_1").set(validNotePayload(ALICE_UID))
  );
});

test("Owner can create, update, pin, list, and delete their voice notes", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const notesRef = aliceDb.collection("users").doc(ALICE_UID).collection("notes");

  // Create matches Kotlin repository payload (no @DocumentId `id` field)
  await assertSucceeds(notesRef.doc("note_1").set(validNotePayload(ALICE_UID)));

  // List query matches Kotlin observeNotes query
  await assertSucceeds(notesRef.orderBy("createdAt", "desc").get());

  // Partial pin toggle matches Kotlin togglePin
  await assertSucceeds(
    notesRef.doc("note_1").update({
      pinned: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Edit / AI-reformat matches Kotlin updateNoteContent
  await assertSucceeds(
    notesRef.doc("note_1").update({
      title: "Friday Ship Checklist",
      formattedContent: "- Ship voice notes by Friday\n- Coordinate QA with Maya",
      detectedIntent: "Action Items",
      outputMode: "ACTION_ITEMS",
      tone: "DIRECT",
      actionItems: ["Ship voice notes by Friday", "Coordinate QA with Maya"],
      tags: ["launch", "qa"],
      wordCount: 9,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Delete
  await assertSucceeds(notesRef.doc("note_1").delete());
});

test("Cross-user reads, lists, and writes are strictly denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(BOB_UID).set(validPrefsPayload(BOB_UID));
    await db.collection("users").doc(BOB_UID).collection("notes").doc("bob_note").set(validNotePayload(BOB_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("notes").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("notes").doc("bob_note").get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("notes").doc("bob_note").update({
      pinned: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("notes").doc("bob_note").delete());
});

test("Shadow fields, @DocumentId id key, future timestamps, and invalid enums fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const notesRef = aliceDb.collection("users").doc(ALICE_UID).collection("notes");

  // Extra ghost field rejected
  await assertFails(notesRef.doc("ghost_1").set({ ...validNotePayload(ALICE_UID), isAdmin: true }));

  // Redundant id key rejected
  await assertFails(notesRef.doc("id_1").set({ ...validNotePayload(ALICE_UID), id: "id_1" }));

  // Future timestamp rejected
  await assertFails(
    notesRef.doc("future_1").set(
      validNotePayload(ALICE_UID, { createdAt: new Date(Date.now() + 60000), updatedAt: new Date(Date.now() + 60000) })
    )
  );

  // Invalid mode enum rejected
  await assertFails(notesRef.doc("bad_mode").set(validNotePayload(ALICE_UID, { outputMode: "INVALID" })));

  // Immutable createdAt mutation rejected
  await assertSucceeds(notesRef.doc("immut_1").set(validNotePayload(ALICE_UID)));
  await assertFails(
    notesRef.doc("immut_1").update({
      createdAt: new Date(Date.now() - 200),
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Cross-owner userId spoofing rejected
  await assertFails(notesRef.doc("spoof_1").set(validNotePayload(BOB_UID)));

  // Optional fields omitted cleanly succeed
  const minimalNote = validNotePayload(ALICE_UID);
  delete minimalNote.customPrompt;
  delete minimalNote.actionItems;
  delete minimalNote.tags;
  await assertSucceeds(notesRef.doc("minimal_1").set(minimalNote));
});

test("User preferences create, update, and user list denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(validPrefsPayload(ALICE_UID)));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      defaultMode: "EMAIL",
      tone: "PROFESSIONAL",
      removeFillers: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  // Root users collection listing is forbidden
  await assertFails(aliceDb.collection("users").get());
  // Invalid vocabulary array size / extra field rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      role: "admin",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});
