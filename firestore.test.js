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
const OWNER_EMAIL = "shafaath243@gmail.com";
const OWNER_UID = "owner_uid_001";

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

function pastDate(offsetMs = 1000) {
  return new Date(Date.now() - offsetMs);
}

function validUserPayload(uid, userId = "FA-00001", mobile = "03001234567") {
  const now = pastDate(2000);
  return {
    authUid: uid,
    userId,
    fullName: "Ahmad Khan",
    fatherName: "Tariq Khan",
    mobileNumber: mobile,
    email: "ahmad@example.com",
    registrationDate: "2026-12-07",
    accountStatus: "ACTIVE",
    createdAt: now,
    updatedAt: now,
  };
}

function validAttendancePayload(uid, userId = "FA-00001", date = "2026-12-07") {
  const now = pastDate(2000);
  return {
    authUid: uid,
    userId,
    fullName: "Ahmad Khan",
    fatherName: "Tariq Khan",
    mobileNumber: "03001234567",
    attendanceDate: date,
    attendanceTime: "06:15:30",
    selfiePhotoData: "BASE64_SELFIE_DATA_SAMPLE",
    deviceTimestamp: Date.now() - 2000,
    lastTrustedServerTimestampMs: Date.now() - 2500,
    serverTimestamp: now,
    synchronizationStatus: "SYNCED",
    verificationStatus: "VERIFIED",
    locationVerificationStatus: "NOT_REQUIRED",
    clockTampered: false,
    submittedOffline: false,
    createdAt: now,
    updatedAt: now,
  };
}

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("attendance").where("authUid", "==", ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).set(validUserPayload(ALICE_UID)));
});

test("User registration creates profile, counter, and mobile registry, and blocks duplicate mobile", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, {
    email: "bob@example.com",
    email_verified: true,
  }).firestore();

  const now = pastDate(2000);
  await assertSucceeds(
    aliceDb.collection("system_config").doc("user_counter").set({
      lastSequence: 1,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("mobile_registry").doc("03001234567").set({
      authUid: ALICE_UID,
      userId: "FA-00001",
      createdAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validUserPayload(ALICE_UID, "FA-00001"))
  );

  // Duplicate mobile number must fail for Bob
  await assertFails(
    bobDb.collection("mobile_registry").doc("03001234567").set({
      authUid: BOB_UID,
      userId: "FA-00002",
      createdAt: pastDate(1000),
    })
  );

  // Counter cannot skip sequences (+2 fails)
  await assertFails(
    bobDb.collection("system_config").doc("user_counter").update({
      lastSequence: 3,
      updatedAt: pastDate(1000),
    })
  );

  // Counter +1 succeeds
  await assertSucceeds(
    bobDb.collection("system_config").doc("user_counter").update({
      lastSequence: 2,
      updatedAt: pastDate(1000),
    })
  );
});

test("Ordinary user cannot self-promote to admin or modify permanent userId/accountStatus", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(ALICE_UID).set(validUserPayload(ALICE_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();

  // Cannot create admin doc
  await assertFails(
    aliceDb.collection("admins").doc(ALICE_UID).set({
      adminId: "ADM-1",
      authUid: ALICE_UID,
      name: "Alice",
      email: "alice@example.com",
      role: "OWNER",
      accountStatus: "ACTIVE",
      createdAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );

  // Cannot change userId or accountStatus
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      userId: "FA-99999",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      accountStatus: "INACTIVE",
      updatedAt: pastDate(500),
    })
  );

  // Allowed profile fields update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      fullName: "Ahmad Tariq Khan",
      updatedAt: pastDate(500),
    })
  );

  // Cannot list all users
  await assertFails(aliceDb.collection("users").get());
  // Own filtered query succeeds
  await assertSucceeds(aliceDb.collection("users").where("authUid", "==", ALICE_UID).get());
});

test("Attendance uniqueness, immutability for users, and cross-user isolation", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(ALICE_UID).set(validUserPayload(ALICE_UID, "FA-00001"));
    await ctx.firestore().collection("users").doc(BOB_UID).set(validUserPayload(BOB_UID, "FA-00002", "03007654321"));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const docId = "FA-00001_2026-12-07";

  // Mismatched doc key rejected
  await assertFails(
    aliceDb.collection("attendance").doc("wrong_key").set(validAttendancePayload(ALICE_UID))
  );

  // Valid attendance create succeeds
  await assertSucceeds(
    aliceDb.collection("attendance").doc(docId).set(validAttendancePayload(ALICE_UID))
  );

  // User cannot modify or delete submitted attendance
  await assertFails(
    aliceDb.collection("attendance").doc(docId).update({
      attendanceTime: "06:11:00",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(aliceDb.collection("attendance").doc(docId).delete());

  // Bob cannot read Alice's attendance or query unfiltered attendance
  await assertFails(bobDb.collection("attendance").doc(docId).get());
  await assertFails(bobDb.collection("attendance").get());

  // Alice's own filtered query succeeds
  await assertSucceeds(
    aliceDb.collection("attendance").where("authUid", "==", ALICE_UID).get()
  );
});

test("Email spoofing with unverified email is rejected for owner admin privileges", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(ALICE_UID).set(validUserPayload(ALICE_UID));
  });

  const spoofedOwnerDb = testEnv.authenticatedContext("spoof_uid", {
    email: OWNER_EMAIL,
    email_verified: false,
  }).firestore();

  await assertFails(spoofedOwnerDb.collection("users").get());
  await assertFails(spoofedOwnerDb.collection("attendance").get());
});

test("Verified Owner can read all users, verify attendance, write audit logs, and configure mosque settings", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(ALICE_UID).set(validUserPayload(ALICE_UID));
    await ctx.firestore().collection("attendance").doc("FA-00001_2026-12-07").set({
      ...validAttendancePayload(ALICE_UID),
      verificationStatus: "PENDING_VERIFICATION",
      synchronizationStatus: "PENDING_ADMIN_VERIFICATION",
      submittedOffline: true,
    });
  });

  const ownerDb = testEnv.authenticatedContext(OWNER_UID, {
    email: OWNER_EMAIL,
    email_verified: true,
  }).firestore();

  await assertSucceeds(ownerDb.collection("users").get());
  await assertSucceeds(ownerDb.collection("attendance").get());

  await assertSucceeds(
    ownerDb.collection("attendance").doc("FA-00001_2026-12-07").update({
      verificationStatus: "VERIFIED",
      synchronizationStatus: "SYNCED",
      adminNotes: "Verified by Imam",
      updatedAt: pastDate(500),
    })
  );

  // Attendance delete still forbidden even for admin (permanent retention)
  await assertFails(ownerDb.collection("attendance").doc("FA-00001_2026-12-07").delete());

  await assertSucceeds(
    ownerDb.collection("audit_logs").doc("log_1").set({
      adminId: OWNER_UID,
      adminEmail: OWNER_EMAIL,
      action: "VERIFY_ATTENDANCE",
      affectedUserId: "FA-00001",
      affectedDocId: "FA-00001_2026-12-07",
      previousValue: "PENDING_VERIFICATION",
      newValue: "VERIFIED",
      timestamp: pastDate(500),
    })
  );

  await assertSucceeds(
    ownerDb.collection("settings").doc("mosque_location").set({
      mosqueName: "Jamia Masjid Al-Fajar",
      mosqueAddress: "Sector F-6, Islamabad",
      latitude: 33.7294,
      longitude: 73.0931,
      permittedRadiusMeters: 100.0,
      locationVerificationEnabled: true,
      updatedBy: OWNER_EMAIL,
      updatedAt: pastDate(500),
    })
  );
});
