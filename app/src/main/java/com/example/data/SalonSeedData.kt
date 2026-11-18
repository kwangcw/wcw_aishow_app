package com.example.data

import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.WriteBatch

object SalonSeedData {

    fun populateInitialBatch(
        batch: WriteBatch,
        workspaceRef: DocumentReference,
        ownerUid: String,
        displayUserName: String
    ) {
        val ts = FieldValue.serverTimestamp()
        val safeMemberName = displayUserName.trim().ifBlank { "爱秀尊享会员" }.take(40)

        // 1. Workspace Root
        batch.set(
            workspaceRef,
            mapOf(
                "ownerUid" to ownerUid,
                "brandName" to "爱秀美业集团",
                "currentBranch" to "爱秀·星光旗舰店",
                "seeded" to true,
                "createdAt" to ts,
                "updatedAt" to ts
            )
        )

        val tomorrowDate = TimeScheduleUtils.tomorrowDateString()
        val twoDaysAgoDate = TimeScheduleUtils.dateStringWithOffset(-2)
        val nextMaintSoonDate = TimeScheduleUtils.dateStringWithOffset(6)
        val nextMaintMidDate = TimeScheduleUtils.dateStringWithOffset(30)
        val nextMaintFarDate = TimeScheduleUtils.dateStringWithOffset(55)

        // 2. Shared Beauty Devices (Highlighting cross-branch sharing & maintenance alerts)
        val devices = listOf(
            "dev_magic_rf" to mapOf(
                "ownerUid" to ownerUid,
                "name" to "魔法射频紧致仪 Pro",
                "modelCode" to "AX-RF900",
                "homeBranch" to "爱秀·星光旗舰店",
                "currentBranch" to "爱秀·星光旗舰店",
                "sharedEnabled" to true,
                "status" to "AVAILABLE",
                "usageHours" to 108L,
                "maintenanceCycleHours" to 120L,
                "nextMaintenanceDate" to nextMaintSoonDate,
                "currentBookingInfo" to "",
                "lastMaintenanceNote" to "探头温控正常，距下次定检仅剩12小时",
                "createdAt" to ts,
                "updatedAt" to ts
            ),
            "dev_acid_sonic" to mapOf(
                "ownerUid" to ownerUid,
                "name" to "深层声波排酸仪",
                "modelCode" to "AX-AC320",
                "homeBranch" to "爱秀·悦荟中心店",
                "currentBranch" to "爱秀·星光旗舰店",
                "sharedEnabled" to true,
                "status" to "RESERVED",
                "usageHours" to 52L,
                "maintenanceCycleHours" to 150L,
                "nextMaintenanceDate" to nextMaintMidDate,
                "currentBookingInfo" to "$tomorrowDate 14:00 · 苏婉清 (排酸)",
                "lastMaintenanceNote" to "由悦荟中心店跨店共享支援旗舰店排期",
                "createdAt" to ts,
                "updatedAt" to ts
            ),
            "dev_foot_spa" to mapOf(
                "ownerUid" to ownerUid,
                "name" to "天使恒温足疗太空舱",
                "modelCode" to "AX-FT108",
                "homeBranch" to "爱秀·星光旗舰店",
                "currentBranch" to "爱秀·星光旗舰店",
                "sharedEnabled" to true,
                "status" to "AVAILABLE",
                "usageHours" to 64L,
                "maintenanceCycleHours" to 200L,
                "nextMaintenanceDate" to nextMaintFarDate,
                "currentBookingInfo" to "",
                "lastMaintenanceNote" to "水循环臭氧杀菌滤芯已换新",
                "createdAt" to ts,
                "updatedAt" to ts
            )
        )
        devices.forEach { (docId, payload) ->
            batch.set(workspaceRef.collection("devices").document(docId), payload)
        }

        // 3. Beauty Products Inventory (面膜、爽肤水等 + 物流追踪与损耗预警)
        val products = listOf(
            "prod_mask" to mapOf(
                "ownerUid" to ownerUid,
                "name" to "玻尿酸修护面膜",
                "skuCode" to "AX-MASK-01",
                "category" to "院线面膜",
                "unit" to "盒",
                "stockCount" to 13L,
                "minAlertThreshold" to 15L,
                "monthlyLossCount" to 1L,
                "lossAlertThreshold" to 4L,
                "price" to 198L,
                "redeemPoints" to 1000L,
                "logisticsStatus" to "LOW_STOCK",
                "logisticsNote" to "低于安全库存线15盒，建议发起总仓补货",
                "branchName" to "爱秀·星光旗舰店",
                "createdAt" to ts,
                "updatedAt" to ts
            ),
            "prod_toner" to mapOf(
                "ownerUid" to ownerUid,
                "name" to "大马士革玫瑰爽肤水",
                "skuCode" to "AX-TONER-02",
                "category" to "基础护肤",
                "unit" to "瓶",
                "stockCount" to 24L,
                "minAlertThreshold" to 10L,
                "monthlyLossCount" to 5L,
                "lossAlertThreshold" to 4L,
                "price" to 168L,
                "redeemPoints" to 800L,
                "logisticsStatus" to "IN_STOCK",
                "logisticsNote" to "本月试用开瓶及破损达5瓶，触发损耗预警",
                "branchName" to "爱秀·星光旗舰店",
                "createdAt" to ts,
                "updatedAt" to ts
            ),
            "prod_acid_oil" to mapOf(
                "ownerUid" to ownerUid,
                "name" to "草本经络排酸精油",
                "skuCode" to "AX-OIL-03",
                "category" to "排酸耗材",
                "unit" to "支",
                "stockCount" to 18L,
                "minAlertThreshold" to 8L,
                "monthlyLossCount" to 1L,
                "lossAlertThreshold" to 4L,
                "price" to 228L,
                "redeemPoints" to 1200L,
                "logisticsStatus" to "IN_TRANSIT",
                "logisticsNote" to "顺丰冷链 SF809212 跨仓补货12支在途",
                "branchName" to "爱秀·星光旗舰店",
                "createdAt" to ts,
                "updatedAt" to ts
            ),
            "prod_foot_cream" to mapOf(
                "ownerUid" to ownerUid,
                "name" to "天使乳木果足部焕肤霜",
                "skuCode" to "AX-FOOT-04",
                "category" to "足护专享",
                "unit" to "罐",
                "stockCount" to 20L,
                "minAlertThreshold" to 8L,
                "monthlyLossCount" to 0L,
                "lossAlertThreshold" to 4L,
                "price" to 158L,
                "redeemPoints" to 750L,
                "logisticsStatus" to "IN_STOCK",
                "logisticsNote" to "库存充足，批次效期至2028-06",
                "branchName" to "爱秀·星光旗舰店",
                "createdAt" to ts,
                "updatedAt" to ts
            )
        )
        products.forEach { (docId, payload) ->
            batch.set(workspaceRef.collection("products").document(docId), payload)
        }

        // 4. Beauty Services (天使之足、魔法仪器、排酸、水光敷面 —— 与设备及库存一站式联动)
        val services = listOf(
            "srv_angel_foot" to mapOf(
                "ownerUid" to ownerUid,
                "name" to "天使之足",
                "category" to "足部奢护",
                "description" to "恒温太空舱微泡软化角质 + 足底反射区舒压 + 乳木果深层封包嫩肤，重现柔滑双足。",
                "durationMinutes" to 60L,
                "price" to 298L,
                "pointsReward" to 298L,
                "pointsRedeemCost" to 2600L,
                "requiredDeviceKey" to "dev_foot_spa",
                "requiredDeviceName" to "天使恒温足疗太空舱",
                "requiredProductKey" to "prod_foot_cream",
                "requiredProductName" to "天使乳木果足部焕肤霜",
                "productDosage" to 1L,
                "scheduleSlots" to listOf("10:00", "11:30", "14:00", "16:00", "19:30"),
                "activeStatus" to true,
                "createdAt" to ts,
                "updatedAt" to ts
            ),
            "srv_magic_device" to mapOf(
                "ownerUid" to ownerUid,
                "name" to "魔法仪器",
                "category" to "科技抗衰",
                "description" to "多极射频胶原唤醒紧致提拉 + 冰导玻尿酸修护面膜镇静锁水，轮廓立体紧致。",
                "durationMinutes" to 75L,
                "price" to 680L,
                "pointsReward" to 680L,
                "pointsRedeemCost" to 5600L,
                "requiredDeviceKey" to "dev_magic_rf",
                "requiredDeviceName" to "魔法射频紧致仪 Pro",
                "requiredProductKey" to "prod_mask",
                "requiredProductName" to "玻尿酸修护面膜",
                "productDosage" to 1L,
                "scheduleSlots" to listOf("10:30", "13:30", "15:30", "18:30"),
                "activeStatus" to true,
                "createdAt" to ts,
                "updatedAt" to ts
            ),
            "srv_acid_detox" to mapOf(
                "ownerUid" to ownerUid,
                "name" to "排酸",
                "category" to "经络排酸",
                "description" to "深层声波负压共振排酸仪配合温感草本精油，靶向释缓肩颈背部乳酸堆积与疲惫感。",
                "durationMinutes" to 90L,
                "price" to 468L,
                "pointsReward" to 468L,
                "pointsRedeemCost" to 4000L,
                "requiredDeviceKey" to "dev_acid_sonic",
                "requiredDeviceName" to "深层声波排酸仪",
                "requiredProductKey" to "prod_acid_oil",
                "requiredProductName" to "草本经络排酸精油",
                "productDosage" to 1L,
                "scheduleSlots" to listOf("10:00", "14:00", "16:30", "19:00"),
                "activeStatus" to true,
                "createdAt" to ts,
                "updatedAt" to ts
            ),
            "srv_rose_hydra" to mapOf(
                "ownerUid" to ownerUid,
                "name" to "玫瑰水光湿敷SPA",
                "category" to "深层补水",
                "description" to "大马士革玫瑰爽肤水高纯氧雾导入与面部淋巴轻柔引流，唤醒通透水光肌。",
                "durationMinutes" to 50L,
                "price" to 258L,
                "pointsReward" to 258L,
                "pointsRedeemCost" to 2200L,
                "requiredDeviceKey" to "",
                "requiredDeviceName" to "",
                "requiredProductKey" to "prod_toner",
                "requiredProductName" to "大马士革玫瑰爽肤水",
                "productDosage" to 1L,
                "scheduleSlots" to listOf("11:00", "13:00", "15:00", "17:30", "20:00"),
                "activeStatus" to true,
                "createdAt" to ts,
                "updatedAt" to ts
            )
        )
        services.forEach { (docId, payload) ->
            batch.set(workspaceRef.collection("services").document(docId), payload)
        }

        // 5. Estheticians (小娟、新新)
        val estheticians = listOf(
            "est_xiaojuan" to mapOf(
                "ownerUid" to ownerUid,
                "name" to "小娟",
                "title" to "首席经络排酸与足道导师",
                "branchName" to "爱秀·星光旗舰店",
                "yearsExperience" to 8L,
                "ratingHundredths" to 495L,
                "reviewCount" to 128L,
                "specialties" to listOf("天使之足", "排酸", "肩颈深层疏通", "温感芳疗"),
                "bio" to "8年高定美体经验，持有国际IFA芳疗师认证，尤擅声波排酸与足部经络精准舒压，手法细腻沉稳。",
                "avatarKey" to "xiaojuan",
                "availableSlots" to listOf("10:00", "11:30", "14:00", "16:30", "19:00"),
                "activeStatus" to true,
                "createdAt" to ts,
                "updatedAt" to ts
            ),
            "est_xinxin" to mapOf(
                "ownerUid" to ownerUid,
                "name" to "新新",
                "title" to "高科轻医美光电仪器专家",
                "branchName" to "爱秀·星光旗舰店",
                "yearsExperience" to 6L,
                "ratingHundredths" to 492L,
                "reviewCount" to 96L,
                "specialties" to listOf("魔法仪器", "轮廓紧致提拉", "玫瑰水光湿敷SPA", "敏感肌修护"),
                "bio" to "专注光电抗衰与皮肤屏障管理6年，精通射频与声波仪器能量定制，广受年轻白领与熟龄会员好评。",
                "avatarKey" to "xinxin",
                "availableSlots" to listOf("10:30", "13:30", "15:30", "17:30", "19:30"),
                "activeStatus" to true,
                "createdAt" to ts,
                "updatedAt" to ts
            )
        )
        estheticians.forEach { (docId, payload) ->
            batch.set(workspaceRef.collection("estheticians").document(docId), payload)
        }

        // 6. Member Profiles (Current Interactive Client + Store VIP Dossiers)
        val members = listOf(
            "member_self" to mapOf(
                "ownerUid" to ownerUid,
                "memberName" to safeMemberName,
                "phoneMasked" to "VIP-8866",
                "tierName" to "璀璨钻卡",
                "skinAndCareTags" to "混合偏干肌 · 偏好魔法仪器与天使之足",
                "pointsBalance" to 2680L,
                "totalSpent" to 4560L,
                "visitCount" to 8L,
                "selfProfile" to true,
                "notes" to "喜爱温热草本茶饮，面部护理后需敷玻尿酸修护面膜。",
                "createdAt" to ts,
                "updatedAt" to ts
            ),
            "member_vip_su" to mapOf(
                "ownerUid" to ownerUid,
                "memberName" to "苏婉清",
                "phoneMasked" to "VIP-6619",
                "tierName" to "黑金至尊",
                "skinAndCareTags" to "久坐肩颈酸胀 · 固定每周排酸调理",
                "pointsBalance" to 6420L,
                "totalSpent" to 18900L,
                "visitCount" to 26L,
                "selfProfile" to false,
                "notes" to "小娟老师老客，偏好中度偏重力道。",
                "createdAt" to ts,
                "updatedAt" to ts
            ),
            "member_vip_chen" to mapOf(
                "ownerUid" to ownerUid,
                "memberName" to "陈思思",
                "phoneMasked" to "VIP-3092",
                "tierName" to "玫瑰金卡",
                "skinAndCareTags" to "换季轻敏肌 · 玫瑰爽肤水补水常客",
                "pointsBalance" to 920L,
                "totalSpent" to 1980L,
                "visitCount" to 4L,
                "selfProfile" to false,
                "notes" to "对高浓度果酸敏感，温和补水为主。",
                "createdAt" to ts,
                "updatedAt" to ts
            )
        )
        members.forEach { (docId, payload) ->
            batch.set(workspaceRef.collection("members").document(docId), payload)
        }

        // 7. Sample Appointments (1 Upcoming cross-synced booking + 1 Completed consumption record)
        batch.set(
            workspaceRef.collection("appointments").document("appt_seed_pending"),
            mapOf(
                "ownerUid" to ownerUid,
                "memberId" to "member_vip_su",
                "memberName" to "苏婉清",
                "serviceId" to "srv_acid_detox",
                "serviceName" to "排酸",
                "estheticianId" to "est_xiaojuan",
                "estheticianName" to "小娟",
                "branchName" to "爱秀·星光旗舰店",
                "appointmentDate" to tomorrowDate,
                "timeSlot" to "14:00",
                "linkedDeviceKey" to "dev_acid_sonic",
                "linkedDeviceName" to "深层声波排酸仪",
                "linkedProductKey" to "prod_acid_oil",
                "linkedProductName" to "草本经络排酸精油",
                "productDosage" to 1L,
                "pricePaid" to 468L,
                "pointsUsed" to 0L,
                "pointsEarned" to 468L,
                "status" to "CONFIRMED",
                "userRating" to 0L,
                "careNotes" to "已联动锁定跨店共享排酸仪，可在管理端点击核销体验库存扣减与积分入账",
                "createdAt" to ts,
                "updatedAt" to ts
            )
        )
        batch.set(
            workspaceRef.collection("appointments").document("appt_seed_done"),
            mapOf(
                "ownerUid" to ownerUid,
                "memberId" to "member_self",
                "memberName" to safeMemberName,
                "serviceId" to "srv_angel_foot",
                "serviceName" to "天使之足",
                "estheticianId" to "est_xiaojuan",
                "estheticianName" to "小娟",
                "branchName" to "爱秀·星光旗舰店",
                "appointmentDate" to twoDaysAgoDate,
                "timeSlot" to "16:00",
                "linkedDeviceKey" to "dev_foot_spa",
                "linkedDeviceName" to "天使恒温足疗太空舱",
                "linkedProductKey" to "prod_foot_cream",
                "linkedProductName" to "天使乳木果足部焕肤霜",
                "productDosage" to 1L,
                "pricePaid" to 298L,
                "pointsUsed" to 0L,
                "pointsEarned" to 298L,
                "status" to "COMPLETED",
                "userRating" to 0L,
                "careNotes" to "历史已完成消费示范，可在客户端「会员与积分」为小娟老师打星评价",
                "createdAt" to ts,
                "updatedAt" to ts
            )
        )

        // 8. Sample Device Schedule & Sharing Logs
        batch.set(
            workspaceRef.collection("deviceLogs").document("log_seed_share"),
            mapOf(
                "ownerUid" to ownerUid,
                "deviceId" to "dev_acid_sonic",
                "deviceName" to "深层声波排酸仪",
                "actionType" to "CROSS_STORE_SHARE",
                "fromBranch" to "爱秀·悦荟中心店",
                "toBranch" to "爱秀·星光旗舰店",
                "operatorNote" to "因星光旗舰店排酸预约集中，由悦荟店跨店共享调入支援",
                "createdAt" to ts,
                "updatedAt" to ts
            )
        )
        batch.set(
            workspaceRef.collection("deviceLogs").document("log_seed_lock"),
            mapOf(
                "ownerUid" to ownerUid,
                "deviceId" to "dev_acid_sonic",
                "deviceName" to "深层声波排酸仪",
                "actionType" to "BOOKING_SYNC",
                "fromBranch" to "爱秀·星光旗舰店",
                "toBranch" to "爱秀·星光旗舰店",
                "operatorNote" to "苏婉清预约14:00排酸项目，系统自动同步锁定设备排期",
                "createdAt" to ts,
                "updatedAt" to ts
            )
        )
    }
}
