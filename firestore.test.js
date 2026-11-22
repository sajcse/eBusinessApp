const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_owner_1";
const BOB_UID = "bob_other_2";
const SHOP_A = "shop_dhaka_main";
const SHOP_B = "shop_chittagong_branch";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

const pastDate = (offsetMs = 5000) => new Date(Date.now() - offsetMs);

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

test("Unauthenticated users cannot read or write any ERP collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("shops").doc(SHOP_A).collection("products").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("shops").doc(SHOP_A).collection("journal_entries").get()
  );
});

test("User profile & shop setup succeed for owner and block cross-user access & ghost fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "owner@smartshoperp.bd",
      displayName: "Shakil Rahman",
      activeShopId: SHOP_A,
      activeRole: "ADMIN",
      language: "EN",
      darkMode: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("shops").doc(SHOP_A).set({
      ownerId: ALICE_UID,
      shopName: "Dhaka Retail Mart",
      address: "Gulshan-2, Dhaka",
      phone: "+8801711000000",
      currencyCode: "BDT",
      currencySymbol: "৳",
      timezone: "Asia/Dhaka",
      invoicePrefix: "INV",
      defaultVatRateBps: 500,
      allowNegativeStock: false,
      requireExpenseApproval: true,
      financialYear: "2026-2027",
      fiscalLockEpochMs: 0,
      seeded: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Cross-user isolation
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("shops").doc(SHOP_A).get()
  );

  // Ghost field & future timestamp rejection
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isSuperAdmin: true,
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      darkMode: true,
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Multi-shop isolation enforces shopId match and product/stock ledger immutability", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = pastDate(10000);

  const shopAProducts = aliceDb.collection("users").doc(ALICE_UID).collection("shops").doc(SHOP_A).collection("products");

  // Valid Kotlin-mirrored product payload (no @DocumentId 'id' key)
  await assertSucceeds(
    shopAProducts.doc("prod_1").set({
      shopId: SHOP_A,
      name: "Miniket Rice 5kg",
      sku: "RICE-005",
      barcode: "8941100100051",
      categoryId: "cat_grocery",
      categoryName: "Grocery",
      brand: "Pran",
      unit: "Bag",
      locationName: "Main Store",
      purchasePricePaisa: 34000,
      salesPricePaisa: 39000,
      costPricePaisa: 34000,
      openingStock: 50,
      minStock: 10,
      currentStock: 50,
      status: "ACTIVE",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject cross-shop mismatch
  await assertFails(
    shopAProducts.doc("prod_bad_shop").set({
      shopId: SHOP_B,
      name: "Cross Shop Leak",
      sku: "LEAK-1",
      barcode: "",
      categoryId: "cat_1",
      categoryName: "General",
      brand: "X",
      unit: "Pcs",
      locationName: "Main Store",
      purchasePricePaisa: 1000,
      salesPricePaisa: 1500,
      costPricePaisa: 1000,
      openingStock: 5,
      minStock: 1,
      currentStock: 5,
      status: "ACTIVE",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject @DocumentId 'id' inside write map
  await assertFails(
    shopAProducts.doc("prod_with_id").set({
      id: "prod_with_id",
      shopId: SHOP_A,
      name: "Invalid Key",
      sku: "INV-1",
      barcode: "",
      categoryId: "cat_1",
      categoryName: "General",
      brand: "X",
      unit: "Pcs",
      locationName: "Main Store",
      purchasePricePaisa: 1000,
      salesPricePaisa: 1500,
      costPricePaisa: 1000,
      openingStock: 5,
      minStock: 1,
      currentStock: 5,
      status: "ACTIVE",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Valid partial stock update
  await assertSucceeds(
    shopAProducts.doc("prod_1").update({
      currentStock: 45,
      updatedAt: pastDate(1000),
    })
  );

  // Stock movement ledger is create-only immutable
  const movements = aliceDb.collection("users").doc(ALICE_UID).collection("shops").doc(SHOP_A).collection("stock_movements");
  await assertSucceeds(
    movements.doc("mov_1").set({
      shopId: SHOP_A,
      productId: "prod_1",
      productName: "Miniket Rice 5kg",
      movementType: "SALE_OUT",
      quantityDelta: -5,
      balanceAfter: 45,
      unitCostPaisa: 34000,
      totalValuePaisa: 170000,
      locationFrom: "Main Store",
      locationTo: "Customer",
      referenceType: "SALE",
      referenceId: "sale_1",
      note: "POS Sale INV-1001",
      dateEpochMs: Date.now() - 2000,
      createdAt: ts,
    })
  );
  await assertFails(movements.doc("mov_1").update({ quantityDelta: -1 }));
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("shops").doc(SHOP_A).collection("stock_movements").doc("mov_1").delete()
  );
});

test("Double-entry accounting rules enforce Debit == Credit and reversal-only immutability", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = pastDate(10000);
  const journals = aliceDb.collection("users").doc(ALICE_UID).collection("shops").doc(SHOP_A).collection("journal_entries");

  // Unbalanced entry MUST fail at security rules layer
  await assertFails(
    journals.doc("je_unbalanced").set({
      shopId: SHOP_A,
      entryNumber: "JE-0001",
      dateEpochMs: Date.now() - 2000,
      referenceType: "MANUAL",
      referenceId: "ref_1",
      description: "Unbalanced entry",
      status: "POSTED",
      reversedByEntryId: "",
      totalDebitPaisa: 10000,
      totalCreditPaisa: 9000,
      lines: [
        { accountCode: "1001", accountName: "Cash", debitPaisa: 10000, creditPaisa: 0 },
        { accountCode: "4001", accountName: "Sales Revenue", debitPaisa: 0, creditPaisa: 9000 },
      ],
      idempotencyKey: "idem_unbal_1",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Balanced entry succeeds
  await assertSucceeds(
    journals.doc("je_balanced").set({
      shopId: SHOP_A,
      entryNumber: "JE-0002",
      dateEpochMs: Date.now() - 2000,
      referenceType: "SALE",
      referenceId: "sale_1",
      description: "Cash Sale INV-1001",
      status: "POSTED",
      reversedByEntryId: "",
      totalDebitPaisa: 39000,
      totalCreditPaisa: 39000,
      lines: [
        { accountCode: "1001", accountName: "Cash", debitPaisa: 39000, creditPaisa: 0 },
        { accountCode: "4001", accountName: "Sales Revenue", debitPaisa: 0, creditPaisa: 39000 },
      ],
      idempotencyKey: "idem_je_2",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Silent editing posted journal entry MUST fail, and non-owner delete MUST fail
  await assertFails(
    journals.doc("je_balanced").update({
      description: "Tampered description",
      updatedAt: pastDate(1000),
    })
  );
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("shops").doc(SHOP_A).collection("journal_entries").doc("je_balanced").delete()
  );

  // Reversal transition succeeds ONCE
  await assertSucceeds(
    journals.doc("je_balanced").update({
      status: "REVERSED",
      reversedByEntryId: "je_rev_2",
      updatedAt: pastDate(1000),
    })
  );

  // Re-mutating already REVERSED entry MUST fail
  await assertFails(
    journals.doc("je_balanced").update({
      status: "POSTED",
      reversedByEntryId: "",
      updatedAt: pastDate(500),
    })
  );
});

test("Sales terminal locking and immutable payments & audit logs", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = pastDate(10000);
  const shopRef = aliceDb.collection("users").doc(ALICE_UID).collection("shops").doc(SHOP_A);

  await assertSucceeds(
    shopRef.collection("sales").doc("sale_1").set({
      shopId: SHOP_A,
      invoiceNumber: "INV-1001",
      saleMode: "POS",
      status: "INVOICED",
      customerId: "walkin",
      customerName: "Walk-in Customer",
      dateEpochMs: Date.now() - 2000,
      lines: [{ productId: "prod_1", productName: "Miniket Rice 5kg", quantity: 1, unitPricePaisa: 39000, discountPaisa: 0, unitCostPaisa: 34000, lineTotalPaisa: 39000 }],
      subtotalPaisa: 39000,
      discountPaisa: 0,
      vatPaisa: 0,
      totalPaisa: 39000,
      paidPaisa: 39000,
      duePaisa: 0,
      cogsPaisa: 34000,
      paymentMethod: "CASH",
      locationName: "Main Store",
      referenceNumber: "POS-REF-10001",
      delivered: true,
      invoiced: true,
      idempotencyKey: "pos_1",
      note: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Return transitions status to terminal RETURNED
  await assertSucceeds(
    shopRef.collection("sales").doc("sale_1").update({
      status: "RETURNED",
      duePaisa: 0,
      updatedAt: pastDate(1000),
    })
  );

  // Further updates after RETURNED are blocked
  await assertFails(
    shopRef.collection("sales").doc("sale_1").update({
      status: "INVOICED",
      updatedAt: pastDate(500),
    })
  );

  // Audit logs cannot be edited, and non-owner cannot delete
  await assertSucceeds(
    shopRef.collection("audit_logs").doc("log_1").set({
      shopId: SHOP_A,
      actorUid: ALICE_UID,
      actorRole: "ADMIN",
      action: "COMPLETE_POS_SALE",
      module: "SALES",
      entityId: "sale_1",
      summary: "Completed POS sale INV-1001 for 390.00 BDT",
      createdAt: ts,
    })
  );
  await assertFails(shopRef.collection("audit_logs").doc("log_1").update({ summary: "tampered" }));
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("shops").doc(SHOP_A).collection("audit_logs").doc("log_1").delete()
  );
});

test("Role permissions configuration and staff management enforce owner isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(10000);
  const shopRef = aliceDb.collection("users").doc(ALICE_UID).collection("shops").doc(SHOP_A);

  await assertSucceeds(
    shopRef.set({
      ownerId: ALICE_UID,
      shopName: "Dhaka Retail Mart",
      address: "Banani, Dhaka",
      phone: "+8801711000000",
      currencyCode: "BDT",
      currencySymbol: "৳",
      timezone: "Asia/Dhaka",
      invoicePrefix: "INV",
      defaultVatRateBps: 500,
      allowNegativeStock: false,
      requireExpenseApproval: true,
      financialYear: "2026-2027",
      fiscalLockEpochMs: 0,
      seeded: true,
      rolePermissions: {
        ADMIN: ["MANAGE_SETTINGS", "MANAGE_USERS"],
        SALESPERSON: ["MANAGE_SALES"],
      },
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Owner can update rolePermissions map
  await assertSucceeds(
    shopRef.update({
      rolePermissions: {
        ADMIN: ["MANAGE_SETTINGS", "MANAGE_USERS"],
        SALESPERSON: ["MANAGE_SALES", "MANAGE_INVENTORY"],
      },
      updatedAt: pastDate(1000),
    })
  );

  // Non-owner cannot modify rolePermissions
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("shops").doc(SHOP_A).update({
      rolePermissions: { SALESPERSON: ["MANAGE_USERS"] },
      updatedAt: pastDate(1000),
    })
  );

  // Staff create, update role/active, and delete succeed for owner
  const staffRef = shopRef.collection("staff").doc("staff_1");
  await assertSucceeds(
    staffRef.set({
      shopId: SHOP_A,
      name: "Nusrat Jahan",
      email: "nusrat@smartmart.bd",
      phone: "+8801819000000",
      role: "SALESPERSON",
      active: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    staffRef.update({
      role: "SHOP_MANAGER",
      active: false,
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(staffRef.delete());
});

test("Custom accounts, payment methods, UoM, locations, location-wise stock, transaction delete, and permanent account deletion", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(10000);
  const userRef = aliceDb.collection("users").doc(ALICE_UID);
  const shopRef = userRef.collection("shops").doc(SHOP_A);

  await assertSucceeds(
    userRef.set({
      userId: ALICE_UID,
      email: "owner@smartshoperp.bd",
      displayName: "Shakil Rahman",
      activeShopId: SHOP_A,
      activeRole: "ADMIN",
      language: "EN",
      darkMode: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    shopRef.set({
      ownerId: ALICE_UID,
      shopName: "Dhaka Retail Mart",
      address: "Banani, Dhaka",
      phone: "+8801711000000",
      currencyCode: "BDT",
      currencySymbol: "৳",
      timezone: "Asia/Dhaka",
      invoicePrefix: "INV",
      defaultVatRateBps: 500,
      allowNegativeStock: false,
      requireExpenseApproval: true,
      financialYear: "2026-2027",
      fiscalLockEpochMs: 0,
      seeded: true,
      unitsOfMeasure: ["Pcs", "Kg", "Carton"],
      locations: ["Main Store", "Warehouse A"],
      paymentMethods: [
        { code: "CASH", label: "Cash", accountCode: "1001", systemDefault: true },
        { code: "ROCKET", label: "DBBL Rocket", accountCode: "1004", systemDefault: false },
      ],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Add & remove custom ledger account
  const customAccRef = shopRef.collection("accounts").doc("acc_1004");
  await assertSucceeds(
    customAccRef.set({
      shopId: SHOP_A,
      code: "1004",
      name: "DBBL Rocket Wallet",
      accountType: "ASSET",
      subType: "MFS",
      balancePaisa: 0,
      systemAccount: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("shops").doc(SHOP_A).collection("accounts").doc("acc_1004").delete()
  );
  await assertSucceeds(customAccRef.delete());

  // Location-wise inventory product
  const prodRef = shopRef.collection("products").doc("prod_loc_1");
  await assertSucceeds(
    prodRef.set({
      shopId: SHOP_A,
      name: "Basmati Rice 5kg",
      sku: "RICE-LOC",
      barcode: "",
      categoryId: "cat_1",
      categoryName: "Grocery",
      brand: "Pran",
      unit: "Carton",
      locationName: "Main Store",
      locationStocks: { "Main Store": 30, "Warehouse A": 20 },
      purchasePricePaisa: 50000,
      salesPricePaisa: 62000,
      costPricePaisa: 50000,
      openingStock: 50,
      minStock: 10,
      currentStock: 50,
      status: "ACTIVE",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Custom payment method & locationName on Sale + partial delivery update + owner delete
  const saleRef = shopRef.collection("sales").doc("sale_rocket_1");
  await assertSucceeds(
    saleRef.set({
      shopId: SHOP_A,
      invoiceNumber: "INV-9001",
      saleMode: "ORDER",
      status: "CONFIRMED",
      customerId: "walkin",
      customerName: "Walk-in Customer",
      dateEpochMs: Date.now() - 2000,
      lines: [{ productId: "prod_loc_1", productName: "Basmati Rice 5kg", quantity: 5, deliveredQty: 0, unitPricePaisa: 62000, discountPaisa: 0, unitCostPaisa: 50000, lineTotalPaisa: 310000 }],
      subtotalPaisa: 310000,
      discountPaisa: 0,
      vatPaisa: 0,
      totalPaisa: 310000,
      paidPaisa: 0,
      duePaisa: 310000,
      cogsPaisa: 0,
      paymentMethod: "CREDIT",
      locationName: "Warehouse A",
      referenceNumber: "SO-REF-90001",
      delivered: false,
      invoiced: false,
      idempotencyKey: "sale_rocket_1",
      note: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    saleRef.update({
      status: "PARTIAL_DELIVERED",
      delivered: false,
      cogsPaisa: 100000,
      lines: [{ productId: "prod_loc_1", productName: "Basmati Rice 5kg", quantity: 5, deliveredQty: 2, unitPricePaisa: 62000, discountPaisa: 0, unitCostPaisa: 50000, lineTotalPaisa: 310000 }],
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("shops").doc(SHOP_A).collection("sales").doc("sale_rocket_1").delete()
  );
  await assertSucceeds(saleRef.delete());

  // Permanent client account deletion (owner only)
  await assertFails(bobDb.collection("users").doc(ALICE_UID).delete());
  await assertSucceeds(prodRef.delete());
  await assertSucceeds(shopRef.delete());
  await assertSucceeds(userRef.delete());
});

test("Audit trail logs support structured snapshots/reasons, enforce immutability, and reject invalid fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(5000);
  const auditCol = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("shops")
    .doc(SHOP_A)
    .collection("audit_logs");

  // 1. Valid structured audit log (modification with before/after snapshot + reason)
  await assertSucceeds(
    auditCol.doc("aud_mod_1").set({
      shopId: SHOP_A,
      actorUid: ALICE_UID,
      actorRole: "ACCOUNTANT",
      action: "RENAME_ACCOUNT",
      module: "ACCOUNTING",
      entityId: "acc_1001",
      summary: "Renamed account 1001 Cash in Hand -> Main Register Cash",
      changeType: "MODIFIED",
      entityRef: "1001 • Cash in Hand",
      beforeSnapshot: "Name: Cash in Hand | Balance: ৳1,28,415.00",
      afterSnapshot: "Name: Main Register Cash | Balance: ৳1,28,415.00",
      reason: "Clarified register naming",
      createdAt: ts,
    })
  );

  // 2. Valid structured deletion audit log
  await assertSucceeds(
    auditCol.doc("aud_del_1").set({
      shopId: SHOP_A,
      actorUid: ALICE_UID,
      actorRole: "ADMIN",
      action: "DELETE_JOURNAL",
      module: "ACCOUNTING",
      entityId: "je_101",
      summary: "Deleted journal JE-101 with balance rollback",
      changeType: "DELETED",
      entityRef: "JE-101",
      beforeSnapshot: "POSTED | DR=CR ৳5,000.00 | 1001 Cash DR ৳5,000.00, 3001 Equity CR ৳5,000.00",
      afterSnapshot: "DELETED (Account balances rolled back)",
      reason: "Duplicate manual entry",
      createdAt: ts,
    })
  );

  // 3. Audit logs are strictly immutable (update must fail)
  await assertFails(
    auditCol.doc("aud_del_1").update({
      summary: "Tampered audit log",
    })
  );

  // 4. Reject invalid changeType enum
  await assertFails(
    auditCol.doc("aud_bad_type").set({
      shopId: SHOP_A,
      actorUid: ALICE_UID,
      actorRole: "ADMIN",
      action: "DELETE_JOURNAL",
      module: "ACCOUNTING",
      entityId: "je_102",
      summary: "Invalid changeType test",
      changeType: "PURGED",
      createdAt: ts,
    })
  );

  // 5. Reject ghost fields & cross-user reads
  await assertFails(
    auditCol.doc("aud_ghost").set({
      shopId: SHOP_A,
      actorUid: ALICE_UID,
      actorRole: "ADMIN",
      action: "DELETE_JOURNAL",
      module: "ACCOUNTING",
      entityId: "je_103",
      summary: "Ghost field test",
      extraHack: true,
      createdAt: ts,
    })
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("shops")
      .doc(SHOP_A)
      .collection("audit_logs")
      .get()
  );

  // 6. Owner list query succeeds (mirrors observeAuditLogs)
  await assertSucceeds(auditCol.get());
});



