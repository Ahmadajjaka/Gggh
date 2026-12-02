const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

const STORE_ID = "mamo-main";
const OWNER_UID = "owner_uid_mamo_9876543210";
const ADMIN_UID = "admin_uid_mamo_1234567890";
const STAFF_UID = "staff_uid_mamo_1234567890";
const READONLY_UID = "readonly_uid_1234567890";
const NEW_USER_UID = "newuser_uid_1234567890";
const SUSPENDED_UID = "suspended_uid_12345678";

const rawRules = fs.readFileSync("./firestore.rules", "utf8");
const ownerFnPattern = /function configuredOwnerUid\(\)\s*\{\s*return '[^']*';\s*\}/;
const emptyOwnerRules = rawRules.replace(
  ownerFnPattern,
  `function configuredOwnerUid() {\n      return '';\n    }`
);
const configuredRules = rawRules.replace(
  ownerFnPattern,
  `function configuredOwnerUid() {\n      return '${OWNER_UID}';\n    }`
);

let configuredEnv;
let unconfiguredEnv;

before(async () => {
  configuredEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules: configuredRules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (configuredEnv) await configuredEnv.cleanup();
  if (unconfiguredEnv) await unconfiguredEnv.cleanup();
});

beforeEach(async () => {
  if (configuredEnv) {
    await configuredEnv.clearFirestore();
  }
});

async function seedApprovedMember(uid, role, email = `${uid}@mamo.test`) {
  await configuredEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const past = new Date(Date.now() - 5000);
    await db.doc(`stores/${STORE_ID}/members/${uid}`).set({
      uid,
      email,
      displayName: `User ${role}`,
      role,
      status: "approved",
      approvedBy: OWNER_UID,
      createdAt: past,
      approvedAt: past,
      updatedAt: past,
    });
  });
}

test("Fail-closed when OWNER_UID is empty: nobody can self-promote to owner or access store", async () => {
  const failClosedEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules: emptyOwnerRules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
  try {
    await failClosedEnv.clearFirestore();
    const attackerDb = failClosedEnv.authenticatedContext(OWNER_UID).firestore();
    const past = new Date(Date.now() - 1000);

    await assertFails(
      attackerDb.doc(`stores/${STORE_ID}/members/${OWNER_UID}`).set({
        uid: OWNER_UID,
        email: "attacker@example.com",
        displayName: "Attacker",
        role: "owner",
        status: "approved",
        approvedBy: OWNER_UID,
        createdAt: past,
        approvedAt: past,
        updatedAt: past,
      })
    );

    await assertFails(attackerDb.collection(`stores/${STORE_ID}/products`).get());
  } finally {
    await failClosedEnv.cleanup();
    // Reload configuredRules into emulator for subsequent tests
    await initializeTestEnvironment({
      projectId: PROJECT_ID,
      firestore: {
        rules: configuredRules,
        host: emulatorHost,
        port: emulatorPort,
      },
    }).then((env) => env.cleanup());
  }
});

test("Test 1: Configured Owner signs in, creates owner membership & store settings, and owns store", async () => {
  const ownerDb = configuredEnv.authenticatedContext(OWNER_UID).firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    ownerDb.doc(`stores/${STORE_ID}/members/${OWNER_UID}`).set({
      uid: OWNER_UID,
      email: "owner@almamo.com",
      displayName: "أحمد نوار المامو",
      role: "owner",
      status: "approved",
      approvedBy: OWNER_UID,
      createdAt: now,
      approvedAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    ownerDb.doc(`stores/${STORE_ID}/settings/store`).set({
      storeId: STORE_ID,
      ownerUid: OWNER_UID,
      storeName: "خردوات المامو",
      managerName: "أحمد نوار المامو",
      currencyCode: "SYP",
      costingMethod: "WEIGHTED_AVERAGE",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Test 1b: Pre-existing pending doc for configured Owner upgrades cleanly to owner/approved", async () => {
  const past = new Date(Date.now() - 4000);
  await configuredEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(`stores/${STORE_ID}/members/${OWNER_UID}`).set({
      uid: OWNER_UID,
      email: "owner@almamo.com",
      displayName: "المالك",
      role: "staff",
      status: "pending",
      approvedBy: "",
      createdAt: past,
      updatedAt: past,
    });
  });

  const ownerDb = configuredEnv.authenticatedContext(OWNER_UID).firestore();
  const now = new Date(Date.now() - 500);
  await assertSucceeds(
    ownerDb.doc(`stores/${STORE_ID}/members/${OWNER_UID}`).update({
      role: "owner",
      status: "approved",
      approvedBy: OWNER_UID,
      approvedAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(ownerDb.collection(`stores/${STORE_ID}/members`).get());
});

test("Test 2: New Google user creates pending staff request ONLY; admin/owner/approved self-creation fails", async () => {
  const newDb = configuredEnv.authenticatedContext(NEW_USER_UID).firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(
    newDb.doc(`stores/${STORE_ID}/members/${NEW_USER_UID}`).set({
      uid: NEW_USER_UID,
      email: "new@gmail.com",
      displayName: "New User",
      role: "owner",
      status: "approved",
      approvedBy: NEW_USER_UID,
      createdAt: now,
      approvedAt: now,
      updatedAt: now,
    })
  );

  await assertFails(
    newDb.doc(`stores/${STORE_ID}/members/${NEW_USER_UID}`).set({
      uid: NEW_USER_UID,
      email: "new@gmail.com",
      displayName: "New User",
      role: "staff",
      status: "approved",
      approvedBy: "",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(
    newDb.doc(`stores/${STORE_ID}/members/${NEW_USER_UID}`).set({
      uid: NEW_USER_UID,
      email: "new@gmail.com",
      displayName: "Future Tamper",
      role: "staff",
      status: "pending",
      approvedBy: "",
      createdAt: new Date(Date.now() + 180000),
      updatedAt: now,
    })
  );

  await assertSucceeds(
    newDb.doc(`stores/${STORE_ID}/members/${NEW_USER_UID}`).set({
      uid: NEW_USER_UID,
      email: "new@gmail.com",
      displayName: "مستخدم جديد",
      role: "staff",
      status: "pending",
      approvedBy: "",
      createdAt: new Date(Date.now() + 5000),
      updatedAt: now,
    })
  );
});

test("Test 3 & 7: Unauthenticated & unapproved/pending/suspended users cannot read or write products or invoices", async () => {
  await seedApprovedMember(OWNER_UID, "owner");
  await configuredEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const past = new Date(Date.now() - 2000);
    await db.doc(`stores/${STORE_ID}/members/${NEW_USER_UID}`).set({
      uid: NEW_USER_UID,
      email: "pending@gmail.com",
      displayName: "Pending User",
      role: "staff",
      status: "pending",
      approvedBy: "",
      createdAt: past,
      updatedAt: past,
    });
    await db.doc(`stores/${STORE_ID}/members/${SUSPENDED_UID}`).set({
      uid: SUSPENDED_UID,
      email: "susp@gmail.com",
      displayName: "Suspended User",
      role: "staff",
      status: "suspended",
      approvedBy: OWNER_UID,
      createdAt: past,
      updatedAt: past,
    });
    await db.doc(`stores/${STORE_ID}/products/prod_1`).set({
      syncId: "prod_1",
      name: "مفك براغي",
      category: "أدوات",
      averageCost: 100,
      sellingPrice: 150,
      quantity: 20,
      minStockLevel: 5,
      isArchived: false,
      createdAt: past,
      updatedAt: past,
    });
    await db.doc(`stores/${STORE_ID}/invoices/inv_1`).set({
      syncId: "inv_1",
      invoiceNumber: "INV-001",
      invoiceType: "SALE",
      partyName: "زبون",
      status: "POSTED",
      paymentMethod: "CASH",
      subtotal: 150,
      discountAmount: 0,
      netTotal: 150,
      paidAmount: 150,
      remainingAmount: 0,
      totalCost: 100,
      staffName: "المالك",
      invoiceDateMs: Date.now() - 1000,
      createdAt: past,
      updatedAt: past,
    });
  });

  const unauthDb = configuredEnv.unauthenticatedContext().firestore();
  const pendingDb = configuredEnv.authenticatedContext(NEW_USER_UID).firestore();
  const suspendedDb = configuredEnv.authenticatedContext(SUSPENDED_UID).firestore();

  await assertFails(unauthDb.collection(`stores/${STORE_ID}/products`).get());
  await assertFails(pendingDb.collection(`stores/${STORE_ID}/products`).get());
  await assertFails(pendingDb.doc(`stores/${STORE_ID}/products/prod_1`).get());
  await assertFails(pendingDb.collection(`stores/${STORE_ID}/invoices`).get());
  await assertFails(pendingDb.doc(`stores/${STORE_ID}/invoices/inv_1`).update({ paidAmount: 0 }));
  await assertFails(suspendedDb.collection(`stores/${STORE_ID}/products`).get());
  await assertFails(suspendedDb.collection(`stores/${STORE_ID}/invoices`).get());
});

test("Test 4 & 5: Owner approves pending user as Staff; Staff adds product and Owner + Read-Only devices read it", async () => {
  await seedApprovedMember(OWNER_UID, "owner");
  await seedApprovedMember(READONLY_UID, "read_only");
  const past = new Date(Date.now() - 3000);
  await configuredEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(`stores/${STORE_ID}/members/${STAFF_UID}`).set({
      uid: STAFF_UID,
      email: "staff@almamo.com",
      displayName: "موظف مبيعات",
      role: "staff",
      status: "pending",
      approvedBy: "",
      createdAt: past,
      updatedAt: past,
    });
  });

  const ownerDb = configuredEnv.authenticatedContext(OWNER_UID).firestore();
  const staffDb = configuredEnv.authenticatedContext(STAFF_UID).firestore();
  const readOnlyDb = configuredEnv.authenticatedContext(READONLY_UID).firestore();
  const now = new Date(Date.now() - 500);

  // Owner cannot promote another account to owner
  await assertFails(
    ownerDb.doc(`stores/${STORE_ID}/members/${STAFF_UID}`).update({
      role: "owner",
      status: "approved",
      approvedBy: OWNER_UID,
      approvedAt: now,
      updatedAt: now,
    })
  );

  // Owner approves as staff
  await assertSucceeds(
    ownerDb.doc(`stores/${STORE_ID}/members/${STAFF_UID}`).update({
      role: "staff",
      status: "approved",
      approvedBy: OWNER_UID,
      approvedAt: now,
      updatedAt: now,
    })
  );

  // Staff adds a product to shared store
  await assertSucceeds(
    staffDb.doc(`stores/${STORE_ID}/products/prod_shared_1`).set({
      syncId: "prod_shared_1",
      name: "مثقاب كهربائي",
      category: "عدد كهربائية",
      averageCost: 5000,
      sellingPrice: 6500,
      quantity: 12,
      minStockLevel: 3,
      isArchived: false,
      updatedByUid: STAFF_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Owner and other approved devices (Read-Only) read the shared product
  const ownerRead = await assertSucceeds(
    ownerDb.doc(`stores/${STORE_ID}/products/prod_shared_1`).get()
  );
  if (!ownerRead.exists || ownerRead.data().name !== "مثقاب كهربائي") {
    throw new Error("Owner did not receive staff-created product");
  }
  await assertSucceeds(readOnlyDb.collection(`stores/${STORE_ID}/products`).get());

  // Read-Only user cannot create/update/delete
  await assertFails(
    readOnlyDb.doc(`stores/${STORE_ID}/products/prod_ro`).set({
      syncId: "prod_ro",
      name: "Blocked",
      category: "عام",
      averageCost: 1,
      sellingPrice: 2,
      quantity: 1,
      minStockLevel: 0,
      isArchived: false,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Test 6 & 8: Staff cannot self-escalate to Owner/Admin, cannot access other stores or list members", async () => {
  await seedApprovedMember(OWNER_UID, "owner");
  await seedApprovedMember(ADMIN_UID, "admin");
  await seedApprovedMember(STAFF_UID, "staff");

  const staffDb = configuredEnv.authenticatedContext(STAFF_UID).firestore();
  const adminDb = configuredEnv.authenticatedContext(ADMIN_UID).firestore();
  const now = new Date(Date.now() - 500);

  // Staff tries self-escalation to owner or admin
  await assertFails(
    staffDb.doc(`stores/${STORE_ID}/members/${STAFF_UID}`).update({
      role: "owner",
      updatedAt: now,
    })
  );
  await assertFails(
    staffDb.doc(`stores/${STORE_ID}/members/${STAFF_UID}`).update({
      role: "admin",
      updatedAt: now,
    })
  );

  // Even Admin cannot manage members or change settings (Owner only per chosen policy)
  await assertFails(adminDb.collection(`stores/${STORE_ID}/members`).get());
  await assertFails(
    adminDb.doc(`stores/${STORE_ID}/members/${STAFF_UID}`).update({
      role: "admin",
      updatedAt: now,
    })
  );
  await assertFails(
    adminDb.doc(`stores/${STORE_ID}/settings/store`).set({
      storeId: STORE_ID,
      ownerUid: ADMIN_UID,
      storeName: "Hijack",
      managerName: "Hijack",
      currencyCode: "USD",
      costingMethod: "LAST_COST",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Staff cannot list members or read Owner member document
  await assertFails(staffDb.collection(`stores/${STORE_ID}/members`).get());
  await assertFails(staffDb.doc(`stores/${STORE_ID}/members/${OWNER_UID}`).get());

  // Cross-store path tampering blocked
  await assertFails(staffDb.collection("stores/other-store/products").get());
  await assertFails(
    staffDb.doc("stores/other-store/products/p1").set({
      syncId: "p1",
      name: "X",
      category: "Y",
      averageCost: 1,
      sellingPrice: 2,
      quantity: 1,
      minStockLevel: 0,
      isArchived: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Legacy users/{uid} writes denied (read-only for non-destructive migration)
  await assertFails(
    staffDb.doc(`users/${STAFF_UID}/products/legacy_p1`).set({
      syncId: "legacy_p1",
      name: "Legacy",
      category: "Y",
      averageCost: 1,
      sellingPrice: 2,
      quantity: 1,
      minStockLevel: 0,
      isArchived: false,
      createdAt: now,
      updatedAt: now,
    })
  );
});
