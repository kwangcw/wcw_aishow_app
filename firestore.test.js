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
const BOB_UID = "bob_intruder_456";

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

test("Unauthenticated user: rejected across workspace and all subcollections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ts = new Date(Date.now() - 2000);

  await assertFails(unauthDb.collection("workspaces").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("workspaces").doc(ALICE_UID).collection("services").get()
  );
  await assertFails(
    unauthDb.collection("workspaces").doc(ALICE_UID).set({
      ownerUid: ALICE_UID,
      brandName: "爱秀美业",
      currentBranch: "爱秀·星光旗舰店",
      seeded: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("Cross-user isolation: Bob cannot read, list, or mutate Alice's salon workspace", async () => {
  const ts = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db
      .collection("workspaces")
      .doc(ALICE_UID)
      .collection("services")
      .doc("srv_angel_foot")
      .set({
        ownerUid: ALICE_UID,
        name: "天使之足",
        category: "足部奢护",
        description: "恒温太空舱足部深层舒缓与去角质奢护",
        durationMinutes: 60,
        price: 298,
        pointsReward: 300,
        pointsRedeemCost: 2800,
        requiredDeviceKey: "dev_foot_spa",
        requiredDeviceName: "天使恒温足疗太空舱",
        requiredProductKey: "prod_foot_cream",
        requiredProductName: "天使足部焕肤霜",
        productDosage: 1,
        scheduleSlots: ["10:00", "14:00", "16:30"],
        activeStatus: true,
        createdAt: ts,
        updatedAt: ts,
      });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb
      .collection("workspaces")
      .doc(ALICE_UID)
      .collection("services")
      .doc("srv_angel_foot")
      .get()
  );
  await assertFails(
    bobDb.collection("workspaces").doc(ALICE_UID).collection("services").get()
  );
  await assertFails(
    bobDb
      .collection("workspaces")
      .doc(ALICE_UID)
      .collection("services")
      .doc("srv_angel_foot")
      .update({ price: 1, updatedAt: new Date(Date.now() - 1000) })
  );
});

test("Kotlin-mirrored create, list, and partial updates succeed for all salon collections", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const rootRef = aliceDb.collection("workspaces").doc(ALICE_UID);
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);

  // 1. WorkspaceMeta create & update
  await assertSucceeds(
    rootRef.set({
      ownerUid: ALICE_UID,
      brandName: "爱秀美业集团",
      currentBranch: "爱秀·星光旗舰店",
      seeded: true,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    rootRef.update({
      currentBranch: "爱秀·悦荟中心店",
      updatedAt: updated,
    })
  );

  // 2. ServiceItem create, list & partial update
  const srvRef = rootRef.collection("services").doc("srv_magic_rf");
  await assertSucceeds(
    srvRef.set({
      ownerUid: ALICE_UID,
      name: "魔法仪器",
      category: "科技抗衰",
      description: "多极射频紧致提拉与水光导入联动护理",
      durationMinutes: 75,
      price: 680,
      pointsReward: 680,
      pointsRedeemCost: 6000,
      requiredDeviceKey: "dev_magic_rf",
      requiredDeviceName: "魔法射频紧致仪 Pro",
      requiredProductKey: "prod_mask",
      requiredProductName: "玻尿酸修护面膜",
      productDosage: 1,
      scheduleSlots: ["10:30", "14:00", "16:00", "19:00"],
      activeStatus: true,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(rootRef.collection("services").get());
  await assertSucceeds(
    srvRef.update({
      price: 698,
      updatedAt: updated,
    })
  );

  // 3. Esthetician create & rating update
  const estRef = rootRef.collection("estheticians").doc("est_xiaojuan");
  await assertSucceeds(
    estRef.set({
      ownerUid: ALICE_UID,
      name: "小娟",
      title: "首席经络排酸与足道导师",
      branchName: "爱秀·星光旗舰店",
      yearsExperience: 8,
      ratingHundredths: 495,
      reviewCount: 128,
      specialties: ["天使之足", "排酸", "肩颈经络疏通"],
      bio: "8年资深美体芳疗经验，手法柔和渗透力强。",
      avatarKey: "xiaojuan",
      availableSlots: ["10:00", "11:30", "14:00", "16:30", "19:00"],
      activeStatus: true,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    estRef.update({
      ratingHundredths: 496,
      reviewCount: 129,
      updatedAt: updated,
    })
  );

  // 4. BeautyDevice create, cross-store sharing & maintenance update
  const devRef = rootRef.collection("devices").doc("dev_magic_rf");
  await assertSucceeds(
    devRef.set({
      ownerUid: ALICE_UID,
      name: "魔法射频紧致仪 Pro",
      modelCode: "AX-RF900",
      homeBranch: "爱秀·星光旗舰店",
      currentBranch: "爱秀·星光旗舰店",
      sharedEnabled: true,
      status: "AVAILABLE",
      usageHours: 108,
      maintenanceCycleHours: 120,
      nextMaintenanceDate: "2026-11-25",
      currentBookingInfo: "",
      lastMaintenanceNote: "上次校准能量探头正常",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    devRef.update({
      currentBranch: "爱秀·悦荟中心店",
      status: "SHARED_OUT",
      currentBookingInfo: "跨店调拨至悦荟店支援周末排期",
      updatedAt: updated,
    })
  );

  // 5. BeautyProduct create, inventory deduction & logistics update
  const prodRef = rootRef.collection("products").doc("prod_mask");
  await assertSucceeds(
    prodRef.set({
      ownerUid: ALICE_UID,
      name: "玻尿酸修护面膜",
      skuCode: "SKU-MASK-01",
      category: "院线面膜",
      unit: "盒",
      stockCount: 18,
      minAlertThreshold: 15,
      monthlyLossCount: 1,
      lossAlertThreshold: 5,
      price: 198,
      redeemPoints: 1200,
      logisticsStatus: "IN_STOCK",
      logisticsNote: "星光店中心仓正常在库",
      branchName: "爱秀·星光旗舰店",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    prodRef.update({
      stockCount: 12,
      logisticsStatus: "LOW_STOCK",
      logisticsNote: "库存低于安全线，待补货",
      updatedAt: updated,
    })
  );

  // 6. MemberProfile create & points/spend update
  const memRef = rootRef.collection("members").doc("member_self");
  await assertSucceeds(
    memRef.set({
      ownerUid: ALICE_UID,
      memberName: "林雅芝",
      phoneMasked: "VIP-8866",
      tierName: "璀璨钻卡",
      skinAndCareTags: "混合偏干 · 偏好魔法仪器与排酸",
      pointsBalance: 1680,
      totalSpent: 5260,
      visitCount: 9,
      selfProfile: true,
      notes: "对玫瑰精油耐受良好",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    memRef.update({
      pointsBalance: 2360,
      totalSpent: 5940,
      visitCount: 10,
      updatedAt: updated,
    })
  );

  // 7. DeviceScheduleLog create (append-only; update must fail)
  const logRef = rootRef.collection("deviceLogs").doc("log_1");
  await assertSucceeds(
    logRef.set({
      ownerUid: ALICE_UID,
      deviceId: "dev_magic_rf",
      deviceName: "魔法射频紧致仪 Pro",
      actionType: "CROSS_STORE_SHARE",
      fromBranch: "爱秀·星光旗舰店",
      toBranch: "爱秀·悦荟中心店",
      operatorNote: "调度支援下午魔法仪器排期",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    logRef.update({ operatorNote: "篡改历史记录", updatedAt: updated })
  );
});

test("Appointment lifecycle, Terminal State Locking, and Red Team negative bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const rootRef = aliceDb.collection("workspaces").doc(ALICE_UID);
  const created = new Date(Date.now() - 15000);

  const apptRef = rootRef.collection("appointments").doc("appt_101");
  await assertSucceeds(
    apptRef.set({
      ownerUid: ALICE_UID,
      memberId: "member_self",
      memberName: "林雅芝",
      serviceId: "srv_magic_rf",
      serviceName: "魔法仪器",
      estheticianId: "est_xinxin",
      estheticianName: "新新",
      branchName: "爱秀·星光旗舰店",
      appointmentDate: "2026-11-18",
      timeSlot: "14:00",
      linkedDeviceKey: "dev_magic_rf",
      linkedDeviceName: "魔法射频紧致仪 Pro",
      linkedProductKey: "prod_mask",
      linkedProductName: "玻尿酸修护面膜",
      productDosage: 1,
      pricePaid: 680,
      pointsUsed: 0,
      pointsEarned: 680,
      status: "PENDING",
      userRating: 0,
      careNotes: "希望加强下颌线提拉",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Confirm -> Complete
  await assertSucceeds(
    apptRef.update({
      status: "CONFIRMED",
      updatedAt: new Date(Date.now() - 8000),
    })
  );
  await assertSucceeds(
    apptRef.update({
      status: "COMPLETED",
      careNotes: "护理已完成，仪器探头已消毒",
      updatedAt: new Date(Date.now() - 5000),
    })
  );

  // Completed session: status cannot be rolled back to PENDING
  await assertFails(
    apptRef.update({
      status: "PENDING",
      updatedAt: new Date(Date.now() - 3000),
    })
  );

  // Completed session: client can rate ONCE (userRating 0 -> 5)
  await assertSucceeds(
    apptRef.update({
      userRating: 5,
      careNotes: "新新老师操作非常细致！",
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Terminal State Lock: cannot re-rate once userRating > 0
  await assertFails(
    apptRef.update({
      userRating: 1,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Red Team: reject @DocumentId `id` field & ghost fields & future timestamps
  await assertFails(
    rootRef.collection("products").doc("prod_bad_id").set({
      id: "prod_bad_id",
      ownerUid: ALICE_UID,
      name: "玫瑰爽肤水",
      skuCode: "SKU-02",
      category: "基础护肤",
      unit: "瓶",
      stockCount: 20,
      minAlertThreshold: 5,
      monthlyLossCount: 0,
      lossAlertThreshold: 3,
      price: 168,
      redeemPoints: 900,
      logisticsStatus: "IN_STOCK",
      logisticsNote: "",
      branchName: "爱秀·星光旗舰店",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertFails(
    rootRef.collection("products").doc("prod_future_ts").set({
      ownerUid: ALICE_UID,
      name: "玫瑰爽肤水",
      skuCode: "SKU-02",
      category: "基础护肤",
      unit: "瓶",
      stockCount: 20,
      minAlertThreshold: 5,
      monthlyLossCount: 0,
      lossAlertThreshold: 3,
      price: 168,
      redeemPoints: 900,
      logisticsStatus: "IN_STOCK",
      logisticsNote: "",
      branchName: "爱秀·星光旗舰店",
      createdAt: new Date(Date.now() + 120000),
      updatedAt: new Date(Date.now() + 120000),
    })
  );
});
