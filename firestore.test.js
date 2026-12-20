const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";
const CAROL_UID = "carol_789";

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

test("Unauthenticated user cannot read or write any ledger collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("people").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("people")
      .doc("p_1")
      .set({
        userId: ALICE_UID,
        ledgerType: "PERSONAL",
        name: "Unauthorized",
        relationshipType: "PERSONAL",
        archived: false,
        createdAt: now,
        updatedAt: now,
      })
  );
  await assertFails(
    unauthDb.collection("sharedLedgers").where("memberUids", "array-contains", ALICE_UID).get()
  );
});

test("Owner can create and update user profile, people, debts, and immutable transactions", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const t0 = new Date(Date.now() - 10000);
  const t1 = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Ahmed",
      email: "ahmed@example.com",
      currencyCode: "SAR",
      usageMode: "BOTH",
      languageTag: "ar",
      createdAt: t0,
      updatedAt: t0,
    })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("people")
      .doc("person_1")
      .set({
        userId: ALICE_UID,
        ledgerType: "BUSINESS",
        name: "شركة النور للتجارة",
        phone: "0554829103",
        relationshipType: "CLIENT",
        creditLimitMinor: 1500000,
        archived: false,
        createdAt: t0,
        updatedAt: t0,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("debts")
      .doc("debt_1")
      .set({
        userId: ALICE_UID,
        ledgerType: "BUSINESS",
        personId: "person_1",
        direction: "RECEIVABLE",
        title: "توريد أجهزة",
        principalMinor: 1500000,
        remainingMinor: 1500000,
        status: "ACTIVE",
        hasInstallments: false,
        createdAt: t0,
        updatedAt: t0,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("debts")
      .doc("debt_1")
      .update({
        remainingMinor: 1240000,
        status: "PARTIAL",
        updatedAt: t1,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx_1")
      .set({
        userId: ALICE_UID,
        ledgerType: "BUSINESS",
        personId: "person_1",
        debtId: "debt_1",
        type: "PAYMENT_RECEIVED",
        amountMinor: 260000,
        paymentMethod: "BANK_TRANSFER",
        balanceAfterMinor: 1240000,
        referenceCode: "TX-9482",
        occurredAtMillis: Date.now() - 2000,
        reversed: false,
        createdAt: t0,
        updatedAt: t0,
      })
  );

  // Reversal transition from reversed:false -> reversed:true succeeds
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx_1")
      .update({
        reversed: true,
        updatedAt: t1,
      })
  );

  // Second reversal update is blocked (terminal state lock)
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx_1")
      .update({
        reversed: false,
        updatedAt: t1,
      })
  );

  // Deleting immutable transaction ledger entry is blocked
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx_1")
      .delete()
  );
});

test("Cross-user isolation blocks Bob from reading or modifying Alice's private ledger", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const t0 = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("people")
      .doc("person_1")
      .set({
        userId: ALICE_UID,
        ledgerType: "PERSONAL",
        name: "خالد",
        relationshipType: "PERSONAL",
        archived: false,
        createdAt: t0,
        updatedAt: t0,
      })
  );

  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("people").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("people")
      .doc("person_1")
      .get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("people")
      .doc("person_1")
      .update({ name: "Hijacked", updatedAt: t0 })
  );
});

test("Validation rejects shadow fields, @DocumentId id key, orphaned debts, and future timestamps", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const t0 = new Date(Date.now() - 10000);
  const future = new Date(Date.now() + 60000);

  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("people")
      .doc("person_bad")
      .set({
        id: "person_bad",
        userId: ALICE_UID,
        ledgerType: "PERSONAL",
        name: "Bad",
        relationshipType: "PERSONAL",
        archived: false,
        createdAt: t0,
        updatedAt: t0,
      })
  );

  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("people")
      .doc("person_ghost")
      .set({
        userId: ALICE_UID,
        ledgerType: "PERSONAL",
        name: "Ghost",
        relationshipType: "PERSONAL",
        archived: false,
        isAdmin: true,
        createdAt: t0,
        updatedAt: t0,
      })
  );

  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("people")
      .doc("person_future")
      .set({
        userId: ALICE_UID,
        ledgerType: "PERSONAL",
        name: "Future",
        relationshipType: "PERSONAL",
        archived: false,
        createdAt: future,
        updatedAt: future,
      })
  );

  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("debts")
      .doc("orphan_debt")
      .set({
        userId: ALICE_UID,
        ledgerType: "PERSONAL",
        personId: "missing_person",
        direction: "RECEIVABLE",
        title: "Orphan",
        principalMinor: 1000,
        remainingMinor: 1000,
        status: "ACTIVE",
        hasInstallments: false,
        createdAt: t0,
        updatedAt: t0,
      })
  );
});

test("Shared ledgers enforce Owner/Manager/Editor/Viewer RBAC, invite safety, revocation, and append-only audit logs", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const carolDb = testEnv.authenticatedContext(CAROL_UID).firestore();
  const t0 = new Date(Date.now() - 10000);
  const t1 = new Date(Date.now() - 1000);
  const ledgerId = "shl_team_01";

  // Atomic create of shared ledger + owner member + audit log succeeds
  const batch = aliceDb.batch();
  const ledgerRef = aliceDb.collection("sharedLedgers").doc(ledgerId);
  batch.set(ledgerRef, {
    ownerUserId: ALICE_UID,
    name: "Family Ledger",
    currencyCode: "SAR",
    memberUids: [ALICE_UID],
    roles: { [ALICE_UID]: "OWNER" },
    archived: false,
    createdAt: t0,
    updatedAt: t0,
  });
  batch.set(ledgerRef.collection("members").doc(ALICE_UID), {
    ledgerId,
    ownerUserId: ALICE_UID,
    memberUid: ALICE_UID,
    email: "alice@example.com",
    displayName: "Alice",
    role: "OWNER",
    status: "ACTIVE",
    invitedByUserId: ALICE_UID,
    createdAt: t0,
    updatedAt: t0,
  });
  batch.set(ledgerRef.collection("auditLogs").doc("aud_1"), {
    ledgerId,
    actorUserId: ALICE_UID,
    action: "LEDGER_CREATED",
    targetId: ledgerId,
    summary: "Created Family Ledger",
    createdAt: t0,
  });
  await assertSucceeds(batch.commit());

  // Filtered memberUids query succeeds for Alice; unfiltered list fails
  await assertSucceeds(
    aliceDb.collection("sharedLedgers").where("memberUids", "array-contains", ALICE_UID).get()
  );
  await assertFails(aliceDb.collection("sharedLedgers").get());

  // Non-member Carol is denied read/list/write
  await assertFails(carolDb.collection("sharedLedgers").doc(ledgerId).get());
  await assertFails(carolDb.collection("sharedLedgers").doc(ledgerId).collection("auditLogs").get());

  // Owner can invite Bob as VIEWER; cannot invite as OWNER (prevents takeover)
  await assertSucceeds(
    ledgerRef.collection("invites").doc("inv_bob").set({
      ledgerId,
      ownerUserId: ALICE_UID,
      inviteEmail: "bob@example.com",
      role: "VIEWER",
      status: "PENDING",
      invitedByUserId: ALICE_UID,
      createdAt: t0,
      updatedAt: t0,
    })
  );
  await assertFails(
    ledgerRef.collection("invites").doc("inv_bad_owner").set({
      ledgerId,
      ownerUserId: ALICE_UID,
      inviteEmail: "mallory@example.com",
      role: "OWNER",
      status: "PENDING",
      invitedByUserId: ALICE_UID,
      createdAt: t0,
      updatedAt: t0,
    })
  );

  // Add Bob as VIEWER via owner update
  await assertSucceeds(
    ledgerRef.update({
      memberUids: [ALICE_UID, BOB_UID],
      roles: { [ALICE_UID]: "OWNER", [BOB_UID]: "VIEWER" },
      updatedAt: t1,
    })
  );
  await assertSucceeds(
    ledgerRef.collection("members").doc(BOB_UID).set({
      ledgerId,
      ownerUserId: ALICE_UID,
      memberUid: BOB_UID,
      email: "bob@example.com",
      displayName: "Bob",
      role: "VIEWER",
      status: "ACTIVE",
      invitedByUserId: ALICE_UID,
      createdAt: t1,
      updatedAt: t1,
    })
  );

  // VIEWER Bob can read shared ledger and audit logs, but CANNOT invite or modify metadata or delete audit logs
  await assertSucceeds(bobDb.collection("sharedLedgers").doc(ledgerId).get());
  await assertSucceeds(bobDb.collection("sharedLedgers").doc(ledgerId).collection("auditLogs").get());
  await assertFails(
    bobDb.collection("sharedLedgers").doc(ledgerId).update({ name: "Hijacked", updatedAt: t1 })
  );
  await assertFails(
    bobDb.collection("sharedLedgers").doc(ledgerId).collection("invites").doc("inv_x").set({
      ledgerId,
      ownerUserId: ALICE_UID,
      inviteEmail: "x@example.com",
      role: "EDITOR",
      status: "PENDING",
      invitedByUserId: BOB_UID,
      createdAt: t1,
      updatedAt: t1,
    })
  );

  // Audit logs are strictly append-only (even OWNER cannot edit or delete)
  await assertFails(
    ledgerRef.collection("auditLogs").doc("aud_1").update({ summary: "Tampered" })
  );
  await assertFails(ledgerRef.collection("auditLogs").doc("aud_1").delete());

  // Owner revokes Bob -> immediate loss of read access!
  await assertSucceeds(
    ledgerRef.update({
      memberUids: [ALICE_UID],
      roles: { [ALICE_UID]: "OWNER" },
      updatedAt: t1,
    })
  );
  await assertSucceeds(
    ledgerRef.collection("members").doc(BOB_UID).update({
      status: "REVOKED",
      revokedAt: t1,
      updatedAt: t1,
    })
  );
  await assertFails(bobDb.collection("sharedLedgers").doc(ledgerId).get());
  await assertFails(bobDb.collection("sharedLedgers").doc(ledgerId).collection("auditLogs").get());
});
