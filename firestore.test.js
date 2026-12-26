const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

const MERCHANT_UID = "merchant_1";
const OTHER_MERCHANT_UID = "merchant_2";
const COURIER_UID = "courier_1";
const ADMIN_UID = "admin_1";
const ADMIN_EMAIL = "claricemique06@gmail.com";
const STORE_CODE = "ROT-4821";

function ts(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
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

test("Unauthenticated users cannot read or write any collection", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(MERCHANT_UID).get());
  await assertFails(db.collection("stores").doc(MERCHANT_UID).get());
  await assertFails(db.collection("store_codes").doc(STORE_CODE).get());
  await assertFails(db.collection("stores").get());
});

test("Merchant can register profile, store, store code, and private tokens; cannot self-assign SUPER_ADMIN", async () => {
  const merchantDb = testEnv.authenticatedContext(MERCHANT_UID).firestore();
  const now = ts();

  // Reject self-assigned SUPER_ADMIN
  await assertFails(
    merchantDb.collection("users").doc(MERCHANT_UID).set({
      userId: MERCHANT_UID,
      displayName: "Hacker",
      email: "hacker@example.com",
      role: "SUPER_ADMIN",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Allow valid MERCHANT registration
  await assertSucceeds(
    merchantDb.collection("users").doc(MERCHANT_UID).set({
      userId: MERCHANT_UID,
      displayName: "Burger da Vila",
      email: "burger@example.com",
      role: "MERCHANT",
      storeId: MERCHANT_UID,
      storeCode: STORE_CODE,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Allow valid store creation with TRIAL
  await assertSucceeds(
    merchantDb.collection("stores").doc(MERCHANT_UID).set({
      ownerId: MERCHANT_UID,
      name: "Burger da Vila",
      category: "Hamburgueria",
      address: "Av Paulista, 1000",
      phone: "11999990000",
      storeCode: STORE_CODE,
      subscriptionStatus: "TRIAL",
      planName: "Plano Pro IA",
      monthlyFeeCents: 14990,
      dueDay: 10,
      autoPrintEnabled: true,
      paperWidthMm: 80,
      ifoodEnabled: false,
      food99Enabled: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject merchant escalating own subscriptionStatus to ACTIVE
  await assertFails(
    merchantDb.collection("stores").doc(MERCHANT_UID).update({
      subscriptionStatus: "ACTIVE",
      updatedAt: ts(1000),
    })
  );

  // Allow merchant to store private iFood/99Food tokens
  await assertSucceeds(
    merchantDb
      .collection("stores")
      .doc(MERCHANT_UID)
      .collection("secrets")
      .doc("integrations")
      .set({
        ownerId: MERCHANT_UID,
        ifoodClientId: "cid_123",
        ifoodToken: "tok_abc",
        ifoodMerchantId: "m_1",
        ifoodStatus: "CONNECTED",
        food99Status: "DISCONNECTED",
        updatedAt: now,
      })
  );

  // Reject another merchant reading private tokens
  const otherDb = testEnv.authenticatedContext(OTHER_MERCHANT_UID).firestore();
  await assertFails(
    otherDb
      .collection("stores")
      .doc(MERCHANT_UID)
      .collection("secrets")
      .doc("integrations")
      .get()
  );
});

test("Courier affiliates using exact store code and updates only assigned orders", async () => {
  const merchantDb = testEnv.authenticatedContext(MERCHANT_UID).firestore();
  const courierDb = testEnv.authenticatedContext(COURIER_UID).firestore();
  const now = ts();

  await merchantDb.collection("stores").doc(MERCHANT_UID).set({
    ownerId: MERCHANT_UID,
    name: "Pizza Express",
    category: "Pizzaria",
    address: "Rua Augusta, 500",
    storeCode: STORE_CODE,
    subscriptionStatus: "TRIAL",
    planName: "Plano Pro IA",
    monthlyFeeCents: 14990,
    dueDay: 10,
    autoPrintEnabled: true,
    paperWidthMm: 80,
    ifoodEnabled: true,
    food99Enabled: false,
    createdAt: now,
    updatedAt: now,
  });

  await merchantDb.collection("store_codes").doc(STORE_CODE).set({
    storeId: MERCHANT_UID,
    ownerId: MERCHANT_UID,
    storeName: "Pizza Express",
    category: "Pizzaria",
    createdAt: now,
  });

  // Exact lookup succeeds; list fails
  await assertSucceeds(courierDb.collection("store_codes").doc(STORE_CODE).get());
  await assertFails(courierDb.collection("store_codes").get());

  // Courier joins with matching storeCode
  await assertSucceeds(
    courierDb
      .collection("stores")
      .doc(MERCHANT_UID)
      .collection("couriers")
      .doc(COURIER_UID)
      .set({
        courierUid: COURIER_UID,
        storeId: MERCHANT_UID,
        storeCode: STORE_CODE,
        displayName: "Carlos Moto",
        vehiclePlate: "ABC1D23",
        status: "AVAILABLE",
        currentLat: -23.5505,
        currentLng: -46.6333,
        completedDeliveries: 0,
        createdAt: now,
        updatedAt: now,
      })
  );

  // Courier cannot read store API tokens
  await assertFails(
    courierDb
      .collection("stores")
      .doc(MERCHANT_UID)
      .collection("secrets")
      .doc("integrations")
      .get()
  );

  // Merchant creates order assigned to courier
  await assertSucceeds(
    merchantDb
      .collection("stores")
      .doc(MERCHANT_UID)
      .collection("orders")
      .doc("ord_1")
      .set({
        storeId: MERCHANT_UID,
        storeOwnerId: MERCHANT_UID,
        orderNumber: "#1001",
        channel: "IFOOD",
        customerName: "Maria Silva",
        deliveryAddress: "Rua Oscar Freire, 200",
        destLat: -23.5629,
        destLng: -46.6695,
        itemsSummary: "1x Pizza Calabresa G",
        totalCents: 6990,
        deliveryFeeCents: 900,
        paymentMethod: "ONLINE",
        status: "READY",
        assignedCourierUid: COURIER_UID,
        assignedCourierName: "Carlos Moto",
        printed: true,
        aiPriorityScore: 85,
        createdAt: now,
        updatedAt: now,
      })
  );

  // Courier filtered query succeeds; unfiltered query fails
  await assertSucceeds(
    courierDb
      .collection("stores")
      .doc(MERCHANT_UID)
      .collection("orders")
      .where("assignedCourierUid", "==", COURIER_UID)
      .get()
  );
  await assertFails(
    courierDb.collection("stores").doc(MERCHANT_UID).collection("orders").get()
  );

  // Courier cannot mutate totalCents
  await assertFails(
    courierDb
      .collection("stores")
      .doc(MERCHANT_UID)
      .collection("orders")
      .doc("ord_1")
      .update({
        totalCents: 100,
        updatedAt: ts(1000),
      })
  );

  // Courier marks OUT_FOR_DELIVERY then DELIVERED
  await assertSucceeds(
    courierDb
      .collection("stores")
      .doc(MERCHANT_UID)
      .collection("orders")
      .doc("ord_1")
      .update({
        status: "DELIVERED",
        updatedAt: ts(1000),
      })
  );

  // Terminal state lock prevents courier from reopening DELIVERED order
  await assertFails(
    courierDb
      .collection("stores")
      .doc(MERCHANT_UID)
      .collection("orders")
      .doc("ord_1")
      .update({
        status: "OUT_FOR_DELIVERY",
        updatedAt: ts(500),
      })
  );
});

test("Super Admin manages stores & monthly payments; spoofed unverified email rejected", async () => {
  const merchantDb = testEnv.authenticatedContext(MERCHANT_UID).firestore();
  const spoofedDb = testEnv
    .authenticatedContext(ADMIN_UID, {
      email: ADMIN_EMAIL,
      email_verified: false,
    })
    .firestore();
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, {
      email: ADMIN_EMAIL,
      email_verified: true,
    })
    .firestore();
  const now = ts();

  await merchantDb.collection("stores").doc(MERCHANT_UID).set({
    ownerId: MERCHANT_UID,
    name: "Sushi Top",
    category: "Japonesa",
    address: "Alameda Santos, 120",
    storeCode: "SUS-2026",
    subscriptionStatus: "TRIAL",
    planName: "Plano Pro IA",
    monthlyFeeCents: 14990,
    dueDay: 10,
    autoPrintEnabled: true,
    paperWidthMm: 80,
    ifoodEnabled: false,
    food99Enabled: false,
    createdAt: now,
    updatedAt: now,
  });

  // Spoofed unverified admin cannot list stores or create payments
  await assertFails(spoofedDb.collection("stores").get());
  await assertFails(
    spoofedDb
      .collection("stores")
      .doc(MERCHANT_UID)
      .collection("payments")
      .doc("2026-12")
      .set({
        storeId: MERCHANT_UID,
        referenceMonth: "2026-12",
        amountCents: 14990,
        status: "PAID",
        dueDate: "2026-12-10",
        createdAt: now,
        updatedAt: now,
      })
  );

  // Verified Super Admin can list stores, update subscriptionStatus, and record payments
  await assertSucceeds(adminDb.collection("stores").get());
  await assertSucceeds(
    adminDb.collection("stores").doc(MERCHANT_UID).update({
      subscriptionStatus: "ACTIVE",
      monthlyFeeCents: 19990,
      updatedAt: ts(1000),
    })
  );
  await assertSucceeds(
    adminDb
      .collection("stores")
      .doc(MERCHANT_UID)
      .collection("payments")
      .doc("2026-12")
      .set({
        storeId: MERCHANT_UID,
        referenceMonth: "2026-12",
        amountCents: 19990,
        status: "PAID",
        dueDate: "2026-12-10",
        paidAtLabel: "22/12/2026",
        createdAt: now,
        updatedAt: now,
      })
  );

  // Merchant can read own payment but cannot write
  await assertSucceeds(
    merchantDb
      .collection("stores")
      .doc(MERCHANT_UID)
      .collection("payments")
      .get()
  );
  await assertFails(
    merchantDb
      .collection("stores")
      .doc(MERCHANT_UID)
      .collection("payments")
      .doc("2027-01")
      .set({
        storeId: MERCHANT_UID,
        referenceMonth: "2027-01",
        amountCents: 0,
        status: "PAID",
        dueDate: "2027-01-10",
        createdAt: now,
        updatedAt: now,
      })
  );
});

test("Super Admin manages config/portal HTTPS link; merchants can only read it", async () => {
  const merchantDb = testEnv.authenticatedContext(MERCHANT_UID).firestore();
  const anonDb = testEnv.unauthenticatedContext().firestore();
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, {
      email: ADMIN_EMAIL,
      email_verified: true,
    })
    .firestore();
  const now = ts();

  // Unauthenticated cannot read
  await assertFails(anonDb.collection("config").doc("portal").get());

  // Merchant cannot write
  await assertFails(
    merchantDb.collection("config").doc("portal").set({
      url: "https://evil.example.com",
      label: "Fake",
      updatedAt: now,
    })
  );

  // Admin cannot save non-HTTPS URL
  await assertFails(
    adminDb.collection("config").doc("portal").set({
      url: "javascript:alert(1)",
      label: "Bad",
      updatedAt: now,
    })
  );

  // Admin saves valid HTTPS URL
  await assertSucceeds(
    adminDb.collection("config").doc("portal").set({
      url: "https://rotaia.app/lojista",
      label: "Painel Web do Lojista",
      updatedAt: now,
    })
  );

  // Merchant can read saved portal config
  await assertSucceeds(merchantDb.collection("config").doc("portal").get());
  // Nobody can list config collection
  await assertFails(merchantDb.collection("config").get());
});

test("Courier confirms arrival to join waiting queue; merchant dequeues on dispatch", async () => {
  const merchantDb = testEnv.authenticatedContext(MERCHANT_UID).firestore();
  const courierDb = testEnv.authenticatedContext(COURIER_UID).firestore();
  const otherCourierDb = testEnv.authenticatedContext("courier_2").firestore();
  const now = ts();

  await merchantDb.collection("stores").doc(MERCHANT_UID).set({
    ownerId: MERCHANT_UID,
    name: "Burger Fila",
    category: "Hamburgueria",
    address: "Av Brasil, 100",
    storeCode: STORE_CODE,
    subscriptionStatus: "TRIAL",
    planName: "Plano Pro IA",
    monthlyFeeCents: 14990,
    dueDay: 10,
    autoPrintEnabled: true,
    paperWidthMm: 80,
    ifoodEnabled: false,
    food99Enabled: false,
    createdAt: now,
    updatedAt: now,
  });

  await merchantDb.collection("store_codes").doc(STORE_CODE).set({
    storeId: MERCHANT_UID,
    ownerId: MERCHANT_UID,
    storeName: "Burger Fila",
    category: "Hamburgueria",
    createdAt: now,
  });

  await assertSucceeds(
    courierDb
      .collection("stores")
      .doc(MERCHANT_UID)
      .collection("couriers")
      .doc(COURIER_UID)
      .set({
        courierUid: COURIER_UID,
        storeId: MERCHANT_UID,
        storeCode: STORE_CODE,
        displayName: "Joao Moto",
        status: "AVAILABLE",
        currentLat: -23.5505,
        currentLng: -46.6333,
        completedDeliveries: 0,
        inWaitingQueue: false,
        createdAt: now,
        updatedAt: now,
      })
  );

  // Courier confirms arrival at store to join FIFO queue
  await assertSucceeds(
    courierDb
      .collection("stores")
      .doc(MERCHANT_UID)
      .collection("couriers")
      .doc(COURIER_UID)
      .update({
        inWaitingQueue: true,
        queueJoinedAt: ts(3000),
        updatedAt: ts(2000),
      })
  );

  // Another courier cannot alter Joao's waiting queue status
  await assertFails(
    otherCourierDb
      .collection("stores")
      .doc(MERCHANT_UID)
      .collection("couriers")
      .doc(COURIER_UID)
      .update({
        inWaitingQueue: false,
        updatedAt: ts(1000),
      })
  );

  // Merchant dispatches courier and removes from queue (sets inWaitingQueue false)
  await assertSucceeds(
    merchantDb
      .collection("stores")
      .doc(MERCHANT_UID)
      .collection("couriers")
      .doc(COURIER_UID)
      .update({
        status: "ON_DELIVERY",
        inWaitingQueue: false,
        updatedAt: ts(500),
      })
  );
});

