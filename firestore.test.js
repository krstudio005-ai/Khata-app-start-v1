const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_owner_123";
const BOB_UID = "bob_other_456";
const BIZ_ID = "biz_kirana_01";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msAgo = 2000) {
  return new Date(Date.now() - msAgo);
}

async function seedAliceBusiness() {
  const created = pastDate(10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("businesses").doc(BIZ_ID).set({
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      appDisplayName: "Khata & Stock Manager",
      businessName: "Sharma Kirana Store",
      ownerName: "Ramesh Sharma",
      currencyCode: "INR",
      costingMethod: "MOVING_WEIGHTED_AVERAGE",
      createdAt: created,
      updatedAt: created,
    });
    await db
      .collection("businesses")
      .doc(BIZ_ID)
      .collection("members")
      .doc(ALICE_UID)
      .set({
        userId: ALICE_UID,
        businessId: BIZ_ID,
        ownerId: ALICE_UID,
        memberUids: [ALICE_UID],
        role: "OWNER",
        displayName: "Ramesh Sharma",
        createdAt: created,
        updatedAt: created,
      });
  });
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

test("Unauthenticated users are denied all reads and writes", async () => {
  await seedAliceBusiness();
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("businesses").doc(BIZ_ID).get());
  await assertFails(
    unauth.collection("businesses").doc(BIZ_ID).collection("customers").get()
  );
  await assertFails(
    unauth.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Hacker",
      themeMode: "SYSTEM",
      accentPreset: "EMERALD",
      densityMode: "COMFORTABLE",
      languageCode: "en",
      onboardingCompleted: false,
      checklistDismissed: false,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
});

test("User profile: owner CRUD works; cross-user and ghost fields fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate(5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Ramesh",
      email: "ramesh@example.com",
      themeMode: "SYSTEM",
      accentPreset: "EMERALD",
      densityMode: "COMFORTABLE",
      languageCode: "en",
      onboardingCompleted: true,
      checklistDismissed: false,
      dashboardWidgets: ["TODAY_SALES", "KHATA_RECEIVABLES"],
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      themeMode: "DARK",
      updatedAt: pastDate(1000),
    })
  );

  // Cross-user read denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  // Shadow ghost field denied
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: pastDate(500),
    })
  );
  // Future timestamp denied
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      themeMode: "LIGHT",
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Business creation + OWNER membership atomic batch and cross-business isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate(5000);

  const batch = aliceDb.batch();
  batch.set(aliceDb.collection("businesses").doc(BIZ_ID), {
    ownerId: ALICE_UID,
    memberUids: [ALICE_UID],
    appDisplayName: "Khata & Stock Manager",
    businessName: "Sharma Kirana",
    ownerName: "Ramesh Sharma",
    currencyCode: "INR",
    costingMethod: "MOVING_WEIGHTED_AVERAGE",
    createdAt: now,
    updatedAt: now,
  });
  batch.set(
    aliceDb
      .collection("businesses")
      .doc(BIZ_ID)
      .collection("members")
      .doc(ALICE_UID),
    {
      userId: ALICE_UID,
      businessId: BIZ_ID,
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      role: "OWNER",
      displayName: "Ramesh Sharma",
      createdAt: now,
      updatedAt: now,
    }
  );
  await assertSucceeds(batch.commit());

  // Filtered business list succeeds for Alice
  await assertSucceeds(
    aliceDb
      .collection("businesses")
      .where("memberUids", "array-contains", ALICE_UID)
      .get()
  );

  // Unfiltered business list fails
  await assertFails(aliceDb.collection("businesses").get());

  // Bob cannot read Alice's business or create a fake OWNER membership under Alice's business
  await assertFails(bobDb.collection("businesses").doc(BIZ_ID).get());
  await assertFails(
    bobDb
      .collection("businesses")
      .doc(BIZ_ID)
      .collection("members")
      .doc(BOB_UID)
      .set({
        userId: BOB_UID,
        businessId: BIZ_ID,
        ownerId: BOB_UID,
        memberUids: [BOB_UID],
        role: "OWNER",
        displayName: "Attacker",
        createdAt: now,
        updatedAt: now,
      })
  );
});

test("Customers and append-only customerTransactions enforce accounting integrity & isolation", async () => {
  await seedAliceBusiness();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate(5000);

  const custRef = aliceDb
    .collection("businesses")
    .doc(BIZ_ID)
    .collection("customers")
    .doc("cust_01");

  await assertSucceeds(
    custRef.set({
      businessId: BIZ_ID,
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      fullName: "Suresh Verma",
      mobile: "9876543210",
      whatsappNumber: "9876543210",
      openingBalancePaise: 0,
      currentBalancePaise: 50000,
      totalCreditPaise: 50000,
      totalPaidPaise: 0,
      totalSalesPaise: 50000,
      whatsappOptOut: false,
      archived: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Create immutable ledger entry
  const txRef = aliceDb
    .collection("businesses")
    .doc(BIZ_ID)
    .collection("customerTransactions")
    .doc("tx_01");
  await assertSucceeds(
    txRef.set({
      businessId: BIZ_ID,
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      customerId: "cust_01",
      customerName: "Suresh Verma",
      type: "UDHAAR",
      amountPaise: 50000,
      signedDeltaPaise: 50000,
      balanceAfterPaise: 50000,
      currencyCode: "INR",
      transactionDateEpochMs: Date.now() - 1000,
      description: "Monthly grocery bill",
      createdByUid: ALICE_UID,
      idempotencyKey: "idem_udhaar_001",
      createdAt: now,
    })
  );

  // Ledger entries are append-only: update and delete must FAIL
  await assertFails(txRef.update({ amountPaise: 100 }));
  await assertFails(txRef.delete());

  // Customer balance projection update succeeds
  await assertSucceeds(
    custRef.update({
      currentBalancePaise: 20000,
      totalPaidPaise: 30000,
      lastTransactionEpochMs: Date.now(),
      updatedAt: pastDate(500),
    })
  );

  // Filtered list query succeeds; unfiltered fails
  await assertSucceeds(
    aliceDb
      .collection("businesses")
      .doc(BIZ_ID)
      .collection("customers")
      .where("memberUids", "array-contains", ALICE_UID)
      .get()
  );
  await assertFails(
    aliceDb.collection("businesses").doc(BIZ_ID).collection("customers").get()
  );

  // Cross-user access denied
  await assertFails(
    bobDb
      .collection("businesses")
      .doc(BIZ_ID)
      .collection("customers")
      .doc("cust_01")
      .get()
  );
});

test("Products, append-only inventoryMovements, sales, purchases, expenses & idempotency keys", async () => {
  await seedAliceBusiness();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = pastDate(5000);

  // Idempotency key: non-existent get succeeds for member, create succeeds, update/delete fail
  const idemRef = aliceDb
    .collection("businesses")
    .doc(BIZ_ID)
    .collection("idempotencyKeys")
    .doc("sale_key_001");
  await assertSucceeds(idemRef.get());
  await assertSucceeds(
    idemRef.set({
      businessId: BIZ_ID,
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      operation: "CREATE_SALE",
      actorUid: ALICE_UID,
      createdAt: now,
    })
  );
  await assertFails(idemRef.delete());

  // Product create + stock projection update
  const prodRef = aliceDb
    .collection("businesses")
    .doc(BIZ_ID)
    .collection("products")
    .doc("prod_atta");
  await assertSucceeds(
    prodRef.set({
      businessId: BIZ_ID,
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      name: "Aashirvaad Atta 5kg",
      purchaseCostPaise: 22000,
      avgCostPaise: 22000,
      sellingPricePaise: 26500,
      stockMilli: 20000,
      minStockMilli: 5000,
      targetStockMilli: 30000,
      unit: "pkt",
      archived: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Inventory movement append-only
  const movRef = aliceDb
    .collection("businesses")
    .doc(BIZ_ID)
    .collection("inventoryMovements")
    .doc("mov_01");
  await assertSucceeds(
    movRef.set({
      businessId: BIZ_ID,
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      productId: "prod_atta",
      productName: "Aashirvaad Atta 5kg",
      deltaMilli: 20000,
      stockAfterMilli: 20000,
      unit: "pkt",
      unitCostPaise: 22000,
      movementType: "OPENING_STOCK",
      actorUid: ALICE_UID,
      idempotencyKey: "idem_open_001",
      createdAt: now,
    })
  );
  await assertFails(movRef.update({ deltaMilli: 50000 }));

  // Sale create & return lock
  const saleRef = aliceDb
    .collection("businesses")
    .doc(BIZ_ID)
    .collection("sales")
    .doc("sale_01");
  await assertSucceeds(
    saleRef.set({
      businessId: BIZ_ID,
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      invoiceNumber: "INV-0001",
      items: [
        {
          productId: "prod_atta",
          productName: "Aashirvaad Atta 5kg",
          qtyMilli: 1000,
          unit: "pkt",
          unitPricePaise: 26500,
          unitCostPaise: 22000,
          lineTotalPaise: 26500,
        },
      ],
      subtotalPaise: 26500,
      discountPaise: 0,
      taxablePaise: 26500,
      taxPaise: 0,
      grandTotalPaise: 26500,
      cogsPaise: 22000,
      cashPaidPaise: 26500,
      upiPaidPaise: 0,
      bankPaidPaise: 0,
      otherPaidPaise: 0,
      creditAmountPaise: 0,
      paymentStatus: "PAID",
      returnedAmountPaise: 0,
      returnedCogsPaise: 0,
      saleDateEpochMs: Date.now() - 1000,
      createdByUid: ALICE_UID,
      idempotencyKey: "sale_key_001",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Return update succeeds once, then terminal RETURNED state blocks further edits
  await assertSucceeds(
    saleRef.update({
      paymentStatus: "RETURNED",
      returnedAmountPaise: 26500,
      returnedCogsPaise: 22000,
      returnReason: "Customer changed mind",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    saleRef.update({
      returnReason: "Tampered after return",
      updatedAt: pastDate(200),
    })
  );

  // Expense create & update
  const expRef = aliceDb
    .collection("businesses")
    .doc(BIZ_ID)
    .collection("expenses")
    .doc("exp_01");
  await assertSucceeds(
    expRef.set({
      businessId: BIZ_ID,
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      amountPaise: 150000,
      category: "Electricity",
      paymentMethod: "UPI",
      paidStatus: "PAID",
      description: "November shop electricity bill",
      expenseDateEpochMs: Date.now() - 1000,
      createdByUid: ALICE_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Google, Email/Password, and Anonymous Guest auth contexts enforce strict per-UID isolation and UID-preserving upgrade", async () => {
  await seedAliceBusiness();
  const GUEST_UID = "guest_anon_789";
  const EMAIL_UID = "email_shop_901";
  const GUEST_BIZ = "biz_guest_shop_01";
  const EMAIL_BIZ = "biz_email_shop_01";
  const now = pastDate(5000);

  const guestDb = testEnv
    .authenticatedContext(GUEST_UID, {
      firebase: { sign_in_provider: "anonymous" },
    })
    .firestore();

  const emailDb = testEnv
    .authenticatedContext(EMAIL_UID, {
      email: "kirana@example.com",
      firebase: { sign_in_provider: "password" },
    })
    .firestore();

  // 1. Guest creates profile without email and creates own business + customer
  await assertSucceeds(
    guestDb.collection("users").doc(GUEST_UID).set({
      userId: GUEST_UID,
      displayName: "Guest Merchant",
      email: null,
      themeMode: "SYSTEM",
      accentPreset: "EMERALD",
      densityMode: "COMFORTABLE",
      languageCode: "en",
      onboardingCompleted: false,
      checklistDismissed: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  const guestBatch = guestDb.batch();
  guestBatch.set(guestDb.collection("businesses").doc(GUEST_BIZ), {
    ownerId: GUEST_UID,
    memberUids: [GUEST_UID],
    appDisplayName: "Khata & Stock Manager",
    businessName: "Guest Trial Kirana",
    ownerName: "Guest Merchant",
    currencyCode: "INR",
    costingMethod: "MOVING_WEIGHTED_AVERAGE",
    logoUri: "/data/user/0/com.aistudio.khatastock.mrxqkp/files/media/logo.jpg",
    createdAt: now,
    updatedAt: now,
  });
  guestBatch.set(
    guestDb
      .collection("businesses")
      .doc(GUEST_BIZ)
      .collection("members")
      .doc(GUEST_UID),
    {
      userId: GUEST_UID,
      businessId: GUEST_BIZ,
      ownerId: GUEST_UID,
      memberUids: [GUEST_UID],
      role: "OWNER",
      displayName: "Guest Merchant",
      createdAt: now,
      updatedAt: now,
    }
  );
  await assertSucceeds(guestBatch.commit());

  await assertSucceeds(
    guestDb
      .collection("businesses")
      .doc(GUEST_BIZ)
      .collection("customers")
      .doc("g_cust_1")
      .set({
        businessId: GUEST_BIZ,
        ownerId: GUEST_UID,
        memberUids: [GUEST_UID],
        fullName: "Mohan Lal",
        openingBalancePaise: 25000,
        currentBalancePaise: 25000,
        totalCreditPaise: 25000,
        totalPaidPaise: 0,
        totalSalesPaise: 0,
        whatsappOptOut: false,
        archived: false,
        createdAt: now,
        updatedAt: now,
      })
  );

  // 2. Guest CANNOT read/write Alice's business or escalate membership
  await assertFails(guestDb.collection("businesses").doc(BIZ_ID).get());
  await assertFails(
    guestDb
      .collection("businesses")
      .doc(BIZ_ID)
      .collection("customers")
      .doc("hack_c")
      .set({
        businessId: BIZ_ID,
        ownerId: GUEST_UID,
        memberUids: [GUEST_UID],
        fullName: "Intruder",
        openingBalancePaise: 0,
        currentBalancePaise: 0,
        totalCreditPaise: 0,
        totalPaidPaise: 0,
        totalSalesPaise: 0,
        whatsappOptOut: false,
        archived: false,
        createdAt: now,
        updatedAt: now,
      })
  );

  // 3. Email/Password user creates own business and cannot read Guest's or Alice's shop
  const emailBatch = emailDb.batch();
  emailBatch.set(emailDb.collection("businesses").doc(EMAIL_BIZ), {
    ownerId: EMAIL_UID,
    memberUids: [EMAIL_UID],
    appDisplayName: "Khata & Stock Manager",
    businessName: "Verma General Store",
    ownerName: "Vikram Verma",
    currencyCode: "INR",
    costingMethod: "MOVING_WEIGHTED_AVERAGE",
    createdAt: now,
    updatedAt: now,
  });
  emailBatch.set(
    emailDb
      .collection("businesses")
      .doc(EMAIL_BIZ)
      .collection("members")
      .doc(EMAIL_UID),
    {
      userId: EMAIL_UID,
      businessId: EMAIL_BIZ,
      ownerId: EMAIL_UID,
      memberUids: [EMAIL_UID],
      role: "OWNER",
      displayName: "Vikram Verma",
      createdAt: now,
      updatedAt: now,
    }
  );
  await assertSucceeds(emailBatch.commit());
  await assertFails(emailDb.collection("businesses").doc(GUEST_BIZ).get());
  await assertFails(emailDb.collection("businesses").doc(BIZ_ID).get());

  // 4. UID-preserving guest link (same GUEST_UID, now sign_in_provider = "google.com")
  const linkedGoogleDb = testEnv
    .authenticatedContext(GUEST_UID, {
      email: "upgraded@example.com",
      firebase: { sign_in_provider: "google.com" },
    })
    .firestore();

  await assertSucceeds(
    linkedGoogleDb.collection("users").doc(GUEST_UID).update({
      displayName: "Upgraded Owner",
      email: "upgraded@example.com",
      updatedAt: pastDate(500),
    })
  );
  await assertSucceeds(
    linkedGoogleDb
      .collection("businesses")
      .doc(GUEST_BIZ)
      .collection("customers")
      .doc("g_cust_1")
      .get()
  );
  await assertSucceeds(
    linkedGoogleDb.collection("businesses").doc(GUEST_BIZ).update({
      businessName: "Upgraded Kirana Store",
      updatedAt: pastDate(300),
    })
  );
});

test("Redesign collections: manualProfits, restockItems, append-only restockHistory, and partial/recurring expenses", async () => {
  await seedAliceBusiness();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate(5000);

  // Manual profit entry
  const mpRef = aliceDb
    .collection("businesses")
    .doc(BIZ_ID)
    .collection("manualProfits")
    .doc("mp_01");
  await assertSucceeds(
    mpRef.set({
      businessId: BIZ_ID,
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      dateEpochMs: Date.now() - 86400000,
      dateKey: "2026-11-29",
      amountPaise: 325000,
      description: "Daily cashbook profit",
      notes: "Before digital billing",
      source: "Cashbook",
      createdByUid: ALICE_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    bobDb.collection("businesses").doc(BIZ_ID).collection("manualProfits").doc("mp_01").get()
  );

  // Restock item + append-only restockHistory
  const riRef = aliceDb
    .collection("businesses")
    .doc(BIZ_ID)
    .collection("restockItems")
    .doc("ri_01");
  await assertSucceeds(
    riRef.set({
      businessId: BIZ_ID,
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      name: "Parle-G 10rs Pack",
      normalizedName: "parle-g 10rs pack",
      requestedQtyMilli: 20000,
      purchasedQtyMilli: 0,
      remainingQtyMilli: 20000,
      unit: "pkt",
      status: "PENDING",
      createdByUid: ALICE_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    riRef.update({
      purchasedQtyMilli: 10000,
      remainingQtyMilli: 10000,
      status: "PARTIALLY_BOUGHT",
      updatedAt: pastDate(1000),
    })
  );

  const rhRef = aliceDb
    .collection("businesses")
    .doc(BIZ_ID)
    .collection("restockHistory")
    .doc("rh_01");
  await assertSucceeds(
    rhRef.set({
      businessId: BIZ_ID,
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      restockItemId: "ri_01",
      itemName: "Parle-G 10rs Pack",
      actionType: "PARTIALLY_PURCHASED",
      qtyMilli: 10000,
      unit: "pkt",
      purchasePricePaise: 8500,
      statusAfter: "PARTIALLY_BOUGHT",
      eventEpochMs: Date.now() - 1000,
      actorUid: ALICE_UID,
      createdAt: now,
    })
  );
  // History is strictly append-only
  await assertFails(rhRef.update({ itemName: "Tampered" }));
  await assertFails(rhRef.delete());

  // Recurring & partially paid expense with CARD/CHEQUE/OTHER custom method
  const recExpRef = aliceDb
    .collection("businesses")
    .doc(BIZ_ID)
    .collection("expenses")
    .doc("exp_rec_01");
  await assertSucceeds(
    recExpRef.set({
      businessId: BIZ_ID,
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      amountPaise: 1200000,
      category: "Rent",
      paymentMethod: "OTHER",
      customPaymentMethod: "NEFT Mandate",
      paidStatus: "PARTIALLY_PAID",
      paidAmountPaise: 600000,
      remainingAmountPaise: 600000,
      description: "Shop Monthly Rent",
      vendorName: "Landlord Verma",
      billNumber: "RENT-NOV",
      referenceNumber: "UTR998877",
      expenseDateEpochMs: Date.now() - 2000,
      dueDateEpochMs: Date.now() + 86400000 * 5,
      reminderEnabled: true,
      recurrenceType: "MONTHLY",
      recurrenceActive: true,
      createdByUid: ALICE_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("B2B licensing: clients cannot self-activate ACTIVE license, cannot write businessLicenses, and SUSPENDED blocks writes", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = pastDate(5000);

  // Client cannot write to businessLicenses
  await assertFails(
    aliceDb.collection("businessLicenses").doc(BIZ_ID).set({
      businessId: BIZ_ID,
      status: "ACTIVE",
      authorizedUids: [ALICE_UID],
    })
  );

  // Client cannot create a business directly with licenseStatus = ACTIVE
  await assertFails(
    aliceDb.collection("businesses").doc("biz_hack_active").set({
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      appDisplayName: "Khata & Stock Manager",
      businessName: "Self Activated Shop",
      ownerName: "Alice",
      currencyCode: "INR",
      costingMethod: "MOVING_WEIGHTED_AVERAGE",
      licenseStatus: "ACTIVE",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Admin seeds a SUSPENDED business; client can read but CANNOT un-suspend or write data under it
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("businesses").doc("biz_susp").set({
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      appDisplayName: "Khata & Stock Manager",
      businessName: "Suspended Shop",
      ownerName: "Alice",
      currencyCode: "INR",
      costingMethod: "MOVING_WEIGHTED_AVERAGE",
      licenseStatus: "SUSPENDED",
      licenseNote: "License expired",
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("businesses").doc("biz_susp").collection("members").doc(ALICE_UID).set({
      userId: ALICE_UID,
      businessId: "biz_susp",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      role: "OWNER",
      displayName: "Alice",
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("businessLicenses").doc("biz_susp").set({
      businessId: "biz_susp",
      status: "SUSPENDED",
      authorizedUids: [ALICE_UID],
      note: "Contact admin",
    });
  });

  // Member can read their license doc
  await assertSucceeds(aliceDb.collection("businessLicenses").doc("biz_susp").get());
  // Member CANNOT self-activate or update suspended business
  await assertFails(
    aliceDb.collection("businesses").doc("biz_susp").update({
      licenseStatus: "ACTIVE",
      updatedAt: pastDate(500),
    })
  );
  // Member CANNOT create customer inside suspended business
  await assertFails(
    aliceDb.collection("businesses").doc("biz_susp").collection("customers").doc("c_blocked").set({
      businessId: "biz_susp",
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      fullName: "Blocked Customer",
      openingBalancePaise: 0,
      currentBalancePaise: 0,
      totalCreditPaise: 0,
      totalPaidPaise: 0,
      totalSalesPaise: 0,
      whatsappOptOut: false,
      archived: false,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Dual business modes: one-time legacy migration works, post-confirmation client mode switch is DENIED, multi-item Udhaar + allocations stay append-only", async () => {
  await seedAliceBusiness();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = pastDate(5000);

  // 1. Legacy business (without modeSelectionConfirmed) can perform one-time mode confirmation
  await assertSucceeds(
    aliceDb.collection("businesses").doc(BIZ_ID).update({
      businessMode: "STOCK_ONLY",
      modeSelectionConfirmed: true,
      updatedAt: pastDate(2000),
    })
  );

  // 2. Once confirmed, client CANNOT arbitrarily switch businessMode to bypass licensing
  await assertFails(
    aliceDb.collection("businesses").doc(BIZ_ID).update({
      businessMode: "UDHAAR_AND_STOCK",
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    aliceDb.collection("businesses").doc(BIZ_ID).update({
      businessMode: "UDHAAR_AND_STOCK",
      modeSelectionConfirmed: true,
      updatedAt: pastDate(900),
    })
  );

  // 3. Per-shop appearance & shop details update still succeeds
  await assertSucceeds(
    aliceDb.collection("businesses").doc(BIZ_ID).update({
      accentPreset: "ROSE",
      themeMode: "DARK",
      defaultLanguage: "kn",
      city: "Bengaluru",
      state: "Karnataka",
      pinCode: "560001",
      updatedAt: pastDate(800),
    })
  );

  // 4. appConfig is client read-only (cannot be written by clients)
  await assertFails(
    aliceDb.collection("appConfig").doc("pricing").set({
      stockOnlyMonthlyInr: 1,
    })
  );
  await assertSucceeds(aliceDb.collection("appConfig").doc("pricing").get());

  // 5. Multi-item Udhaar transaction & allocated payment are accepted and stay append-only
  const txUdhaar = aliceDb
    .collection("businesses")
    .doc(BIZ_ID)
    .collection("customerTransactions")
    .doc("tx_multi_01");
  await assertSucceeds(
    txUdhaar.set({
      businessId: BIZ_ID,
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      customerId: "cust_m1",
      customerName: "Raju",
      type: "UDHAAR",
      amountPaise: 32000,
      signedDeltaPaise: 32000,
      balanceAfterPaise: 32000,
      currencyCode: "INR",
      transactionDateEpochMs: Date.now() - 2000,
      description: "Milk, Bread",
      cycleNumber: 1,
      items: [
        { lineId: "l1", name: "Milk 1L", qtyMilli: 2000, unit: "L", unitPricePaise: 6000, discountPaise: 0, lineTotalPaise: 12000 },
        { lineId: "l2", name: "Rice 2kg", qtyMilli: 2000, unit: "kg", unitPricePaise: 10000, discountPaise: 0, lineTotalPaise: 20000 },
      ],
      createdByUid: ALICE_UID,
      idempotencyKey: "idem_multi_01",
      createdAt: now,
    })
  );
  await assertFails(txUdhaar.update({ amountPaise: 100 }));
  await assertFails(txUdhaar.delete());

  const txPay = aliceDb
    .collection("businesses")
    .doc(BIZ_ID)
    .collection("customerTransactions")
    .doc("tx_pay_01");
  await assertSucceeds(
    txPay.set({
      businessId: BIZ_ID,
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      customerId: "cust_m1",
      customerName: "Raju",
      type: "PARTIAL_PAYMENT",
      amountPaise: 15000,
      signedDeltaPaise: -15000,
      balanceAfterPaise: 17000,
      currencyCode: "INR",
      transactionDateEpochMs: Date.now() - 1000,
      paymentMethod: "UPI",
      cycleNumber: 1,
      allocationMode: "FIFO",
      allocations: [
        { targetTxId: "tx_multi_01", targetLineId: "l1", targetLabel: "Milk 1L", allocatedPaise: 12000 },
        { targetTxId: "tx_multi_01", targetLineId: "l2", targetLabel: "Rice 2kg", allocatedPaise: 3000 },
      ],
      advanceCreatedPaise: 0,
      createdByUid: ALICE_UID,
      idempotencyKey: "idem_pay_01",
      createdAt: now,
    })
  );
  await assertFails(txPay.update({ amountPaise: 999 }));
});



