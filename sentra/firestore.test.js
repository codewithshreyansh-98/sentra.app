const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_sentra_123";
const BOB_UID = "bob_sentra_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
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

function validProfilePayload(uid, now) {
  return {
    userId: uid,
    fullName: "Aarav Sharma",
    email: "aarav@example.com",
    phoneNumber: "+919876543210",
    emergencyInfo: "Blood Group O+",
    preferredLanguage: "en-IN",
    customEmergencyMessage: "EMERGENCY ALERT — I may need immediate assistance.",
    onboardingCompleted: true,
    voicePhrase: "Sentra, I need help",
    voiceSosEnabled: true,
    checkInReminderMinutes: 30,
    aiSpokenResponsesEnabled: true,
    locationSharingEnabled: true,
    createdAt: now,
    updatedAt: now,
  };
}

test("Unauthenticated users cannot read or write any Sentra collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID, past))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("contacts").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("incidents").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("checkins").get()
  );
});

test("User profile: owner create, partial update, cross-user denial, and ghost field rejection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  // Alice creates her profile
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID, created))
  );

  // Alice updates voice phrase and language
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      voicePhrase: "Sentra emergency",
      preferredLanguage: "hi-IN",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      fullName: "Tampered",
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Reject cross-user read/write by Bob
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      fullName: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  // Reject listing users collection
  await assertFails(aliceDb.collection("users").get());
});

test("Trusted contacts: CRUD, priority ordering, and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("contacts").doc("contact_1").set({
      userId: ALICE_UID,
      name: "Priya Sharma",
      phoneNumber: "+919811122233",
      relationship: "Sister",
      priority: 1,
      email: "priya@example.com",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("contacts").orderBy("priority").get()
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("contacts").doc("contact_1").update({
      priority: 2,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject invalid priority or @DocumentId 'id' leak
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("contacts").doc("contact_2").set({
      id: "contact_2",
      userId: ALICE_UID,
      name: "Bad Contact",
      phoneNumber: "1234567",
      relationship: "Friend",
      priority: 1,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Bob cannot list or read Alice's contacts
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("contacts").get()
  );
});

test("Emergency incidents & notification attempts: lifecycle, terminal lock, and relational gate", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  const incidentRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("incidents")
    .doc("inc_1001");

  await assertSucceeds(
    incidentRef.set({
      userId: ALICE_UID,
      activationMethod: "MANUAL_HOLD",
      status: "CREATED",
      locationStatus: "CAPTURED",
      latitude: 28.6139,
      longitude: 77.209,
      accuracyMeters: 12.5,
      readableAddress: "Connaught Place, New Delhi",
      emergencyMessage: "EMERGENCY ALERT — I may need immediate assistance.",
      shareLink: "https://maps.google.com/?q=28.6139,77.2090",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Create notification attempt linked to parent incident
  await assertSucceeds(
    incidentRef.collection("attempts").doc("att_1").set({
      userId: ALICE_UID,
      incidentId: "inc_1001",
      contactId: "contact_1",
      contactName: "Priya Sharma",
      contactPhone: "+919811122233",
      channel: "SMS_COMPOSER",
      deliveryStatus: "COMPOSER_OPENED",
      detail: "Opened native SMS composer for user confirmation.",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject orphaned attempt when parent incident does not exist
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("incidents")
      .doc("nonexistent_inc")
      .collection("attempts")
      .doc("att_orphan")
      .set({
        userId: ALICE_UID,
        incidentId: "nonexistent_inc",
        contactId: "contact_1",
        contactName: "Priya Sharma",
        contactPhone: "+919811122233",
        channel: "SMS_COMPOSER",
        deliveryStatus: "PREPARED",
        createdAt: created,
        updatedAt: created,
      })
  );

  // Resolve incident
  await assertSucceeds(
    incidentRef.update({
      status: "RESOLVED",
      notes: "Safe at destination.",
      resolvedAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Terminal state lock: cannot update after RESOLVED
  await assertFails(
    incidentRef.update({
      status: "CREATED",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user denial on incidents
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("incidents").get()
  );
});

test("Safety check-ins: active -> checked in, terminal lock, and cross-user denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const checkInRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("checkins")
    .doc("chk_1");

  await assertSucceeds(
    checkInRef.set({
      userId: ALICE_UID,
      title: "Evening Walk",
      intervalMinutes: 15,
      status: "ACTIVE",
      dueAtMillis: Date.now() + 900000,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    checkInRef.update({
      status: "CHECKED_IN",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertFails(
    checkInRef.update({
      status: "MISSED",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("checkins").get()
  );
});
