package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class SalonRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("请先登录 Google 账号后再执行云端同步操作。")
        check(uid == expectedUserId) { "当前登录账号已切换，请重新操作。" }
        return uid
    }

    private fun workspaceRef(ownerUid: String): DocumentReference =
        db.collection("workspaces").document(ownerUid)

    private inline fun <reified T : Any> observeSubcollection(
        ownerUid: String,
        subcollection: String,
        crossinline sortSelector: (T) -> Comparable<*>?
    ): Flow<List<T>> {
        val fullPath = "workspaces/$ownerUid/$subcollection"
        return workspaceRef(ownerUid)
            .collection(subcollection)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(T::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedWith(compareByDescending { sortSelector(it) })
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val exceptionToLog = firestoreError ?: (error as? Exception)
                if (exceptionToLog != null && auth.currentUser?.uid == ownerUid) {
                    handleFirestoreError(exceptionToLog, OperationType.LIST, fullPath)
                }
                throw error
            }
    }

    fun observeServices(ownerUid: String): Flow<List<ServiceItem>> =
        observeSubcollection(ownerUid, "services") { it.price }

    fun observeEstheticians(ownerUid: String): Flow<List<Esthetician>> =
        observeSubcollection(ownerUid, "estheticians") { it.ratingHundredths }

    fun observeDevices(ownerUid: String): Flow<List<BeautyDevice>> =
        observeSubcollection(ownerUid, "devices") { it.usageHours }

    fun observeProducts(ownerUid: String): Flow<List<BeautyProduct>> =
        observeSubcollection(ownerUid, "products") { it.createdAt ?: Timestamp(0, 0) }

    fun observeMembers(ownerUid: String): Flow<List<MemberProfile>> =
        observeSubcollection(ownerUid, "members") { if (it.selfProfile) 1_000_000_000L else it.totalSpent }

    fun observeAppointments(ownerUid: String): Flow<List<Appointment>> =
        observeSubcollection(ownerUid, "appointments") { it.createdAt ?: Timestamp(0, 0) }

    fun observeDeviceLogs(ownerUid: String): Flow<List<DeviceScheduleLog>> =
        observeSubcollection(ownerUid, "deviceLogs") { it.createdAt ?: Timestamp(0, 0) }

    suspend fun ensureWorkspaceSeeded(ownerUid: String, displayName: String): Result<Boolean> {
        val path = "workspaces/$ownerUid"
        return try {
            val uid = requireUserId(ownerUid)
            val rootRef = workspaceRef(uid)
            val snap = rootRef.get().await()
            if (snap.exists() && snap.getBoolean("seeded") == true) {
                refreshExpiredDemoScheduleIfNeeded(rootRef)
                return Result.success(false)
            }
            val batch = db.batch()
            SalonSeedData.populateInitialBatch(batch, rootRef, uid, displayName)
            batch.commit().await()
            Result.success(true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private suspend fun refreshExpiredDemoScheduleIfNeeded(rootRef: DocumentReference) {
        try {
            val seedApptRef = rootRef.collection("appointments").document("appt_seed_pending")
            val seedSnap = seedApptRef.get().await()
            if (!seedSnap.exists()) return
            val status = seedSnap.getString("status") ?: return
            val dateStr = seedSnap.getString("appointmentDate") ?: ""
            val slotStr = seedSnap.getString("timeSlot") ?: ""
            if (status in listOf("PENDING", "CONFIRMED") && !TimeScheduleUtils.isFutureSlot(dateStr, slotStr)) {
                val tomorrowDate = TimeScheduleUtils.tomorrowDateString()
                val ts = FieldValue.serverTimestamp()
                val batch = db.batch()
                batch.update(
                    seedApptRef,
                    mapOf(
                        "appointmentDate" to tomorrowDate,
                        "timeSlot" to "14:00",
                        "updatedAt" to ts
                    )
                )
                val devRef = rootRef.collection("devices").document("dev_acid_sonic")
                val devSnap = devRef.get().await()
                if (devSnap.exists() && devSnap.getString("status") == "RESERVED") {
                    batch.update(
                        devRef,
                        mapOf(
                            "currentBookingInfo" to "$tomorrowDate 14:00 · 苏婉清 (排酸)",
                            "updatedAt" to ts
                        )
                    )
                }
                batch.commit().await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Non-blocking best-effort migration of expired demo schedule
        }
    }

    suspend fun resetDemoWorkspace(ownerUid: String, displayName: String): Result<Unit> {
        val path = "workspaces/$ownerUid"
        return try {
            val uid = requireUserId(ownerUid)
            val rootRef = workspaceRef(uid)
            val subcollections = listOf(
                "services", "estheticians", "devices", "products",
                "members", "appointments", "deviceLogs"
            )
            val deleteBatch = db.batch()
            for (sub in subcollections) {
                val docs = rootRef.collection(sub).get().await()
                for (doc in docs.documents) {
                    deleteBatch.delete(doc.reference)
                }
            }
            val rootSnap = rootRef.get().await()
            if (rootSnap.exists()) {
                deleteBatch.delete(rootRef)
            }
            deleteBatch.commit().await()

            val seedBatch = db.batch()
            SalonSeedData.populateInitialBatch(seedBatch, rootRef, uid, displayName)
            seedBatch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // Client Action 1: Online Booking with automatic Shared Device sync & optional Points discount
    suspend fun bookAppointment(
        ownerUid: String,
        member: MemberProfile,
        service: ServiceItem,
        esthetician: Esthetician,
        branchName: String,
        appointmentDate: String,
        timeSlot: String,
        usePointsDiscount: Boolean,
        careNotes: String,
        linkedDevice: BeautyDevice?
    ): Result<Unit> {
        val path = "workspaces/$ownerUid/appointments"
        return try {
            val uid = requireUserId(ownerUid)
            require(member.id.isNotBlank() && service.id.isNotBlank() && esthetician.id.isNotBlank()) {
                "请选择完整的会员、美容项目与美容师。"
            }
            if (!TimeScheduleUtils.isFutureSlot(appointmentDate, timeSlot)) {
                return Result.failure(IllegalStateException("所选预约时段（$appointmentDate $timeSlot）已过当前时间，请重新选择未来的可约时段。"))
            }
            if (linkedDevice != null && linkedDevice.status == "MAINTENANCE") {
                return Result.failure(IllegalStateException("该项目关联的设备「${linkedDevice.name}」正在维保检修中，请先在管理端完成保养或选择其他项目。"))
            }

            val maxRedeemablePoints = if (usePointsDiscount && member.pointsBalance >= 300L) 300L else 0L
            val discountYuan = maxRedeemablePoints / 10L
            val finalPrice = (service.price - discountYuan).coerceAtLeast(1L)
            val ts = FieldValue.serverTimestamp()

            val rootRef = workspaceRef(uid)
            val apptRef = rootRef.collection("appointments").document()
            val batch = db.batch()

            batch.set(
                apptRef,
                mapOf(
                    "ownerUid" to uid,
                    "memberId" to member.id,
                    "memberName" to member.memberName.take(60),
                    "serviceId" to service.id,
                    "serviceName" to service.name.take(60),
                    "estheticianId" to esthetician.id,
                    "estheticianName" to esthetician.name.take(40),
                    "branchName" to branchName.take(60),
                    "appointmentDate" to appointmentDate.take(20),
                    "timeSlot" to timeSlot.take(20),
                    "linkedDeviceKey" to service.requiredDeviceKey.take(80),
                    "linkedDeviceName" to service.requiredDeviceName.take(80),
                    "linkedProductKey" to service.requiredProductKey.take(80),
                    "linkedProductName" to service.requiredProductName.take(80),
                    "productDosage" to service.productDosage.coerceIn(0L, 20L),
                    "pricePaid" to finalPrice,
                    "pointsUsed" to maxRedeemablePoints,
                    "pointsEarned" to service.pointsReward.coerceIn(0L, 50000L),
                    "status" to "PENDING",
                    "userRating" to 0L,
                    "careNotes" to careNotes.trim().take(240),
                    "createdAt" to ts,
                    "updatedAt" to ts
                )
            )

            if (maxRedeemablePoints > 0L) {
                batch.update(
                    rootRef.collection("members").document(member.id),
                    mapOf(
                        "pointsBalance" to (member.pointsBalance - maxRedeemablePoints).coerceAtLeast(0L),
                        "updatedAt" to ts
                    )
                )
            }

            // Automatic Device Sync: reserve device & auto-dispatch if located at another branch!
            if (linkedDevice != null && linkedDevice.id.isNotBlank()) {
                val devRef = rootRef.collection("devices").document(linkedDevice.id)
                val targetBranch = branchName.take(60)
                val crossBranchTriggered = linkedDevice.currentBranch != targetBranch
                batch.update(
                    devRef,
                    mapOf(
                        "status" to "RESERVED",
                        "currentBranch" to targetBranch,
                        "currentBookingInfo" to "${appointmentDate.take(16)} ${timeSlot.take(10)} · ${member.memberName.take(20)} (${service.name.take(20)})",
                        "updatedAt" to ts
                    )
                )
                val logRef = rootRef.collection("deviceLogs").document()
                batch.set(
                    logRef,
                    mapOf(
                        "ownerUid" to uid,
                        "deviceId" to linkedDevice.id,
                        "deviceName" to linkedDevice.name.take(80),
                        "actionType" to if (crossBranchTriggered) "CROSS_STORE_SHARE" else "BOOKING_SYNC",
                        "fromBranch" to linkedDevice.currentBranch.take(60),
                        "toBranch" to targetBranch,
                        "operatorNote" to if (crossBranchTriggered) {
                            "因客户端在线预约「${service.name}」，自动发起跨店共享调拨并锁定排期（$appointmentDate $timeSlot）"
                        } else {
                            "客户端预约「${service.name}」（美容师：${esthetician.name}），自动锁定设备排期（$appointmentDate $timeSlot）"
                        }.take(200),
                        "createdAt" to ts,
                        "updatedAt" to ts
                    )
                )
            }

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // Admin Action: Confirm Appointment Schedule
    suspend fun confirmAppointment(ownerUid: String, appointment: Appointment): Result<Unit> {
        val path = "workspaces/$ownerUid/appointments/${appointment.id}"
        return try {
            val uid = requireUserId(ownerUid)
            require(appointment.id.isNotBlank()) { "预约单号无效" }
            workspaceRef(uid).collection("appointments").document(appointment.id).update(
                mapOf(
                    "status" to "CONFIRMED",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // Admin/Client Action: Reschedule Appointment to a Future Date & Time Slot
    suspend fun rescheduleAppointment(
        ownerUid: String,
        appointment: Appointment,
        newDate: String,
        newSlot: String,
        linkedDevice: BeautyDevice?
    ): Result<Unit> {
        val path = "workspaces/$ownerUid/appointments/${appointment.id}"
        return try {
            val uid = requireUserId(ownerUid)
            require(appointment.id.isNotBlank()) { "预约单号无效" }
            if (appointment.status !in listOf("PENDING", "CONFIRMED")) {
                return Result.failure(IllegalStateException("仅待执行预约可调整排期。"))
            }
            if (!TimeScheduleUtils.isFutureSlot(newDate, newSlot)) {
                return Result.failure(IllegalStateException("新排期时段必须晚于当前时间。"))
            }
            val ts = FieldValue.serverTimestamp()
            val rootRef = workspaceRef(uid)
            val batch = db.batch()
            batch.update(
                rootRef.collection("appointments").document(appointment.id),
                mapOf(
                    "appointmentDate" to newDate.take(20),
                    "timeSlot" to newSlot.take(20),
                    "updatedAt" to ts
                )
            )
            if (linkedDevice != null && linkedDevice.id.isNotBlank() && linkedDevice.status == "RESERVED") {
                batch.update(
                    rootRef.collection("devices").document(linkedDevice.id),
                    mapOf(
                        "currentBookingInfo" to "${newDate.take(16)} ${newSlot.take(10)} · ${appointment.memberName.take(20)} (${appointment.serviceName.take(20)})",
                        "updatedAt" to ts
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // Admin Action: Complete Appointment -> Deduct Inventory + Credit Member Points/Spend + Update Device Usage Hours
    suspend fun completeAppointment(
        ownerUid: String,
        appointment: Appointment,
        member: MemberProfile?,
        linkedProduct: BeautyProduct?,
        linkedDevice: BeautyDevice?
    ): Result<Unit> {
        val path = "workspaces/$ownerUid/appointments/${appointment.id}"
        return try {
            val uid = requireUserId(ownerUid)
            require(appointment.id.isNotBlank()) { "预约单号无效" }
            if (appointment.status !in listOf("PENDING", "CONFIRMED")) {
                return Result.failure(IllegalStateException("该预约已完成或已取消，不可重复核销。"))
            }

            val ts = FieldValue.serverTimestamp()
            val rootRef = workspaceRef(uid)
            val batch = db.batch()

            batch.update(
                rootRef.collection("appointments").document(appointment.id),
                mapOf(
                    "status" to "COMPLETED",
                    "careNotes" to (if (appointment.careNotes.isBlank()) "门店已完成服务核销、耗材扣减与积分发放" else appointment.careNotes).take(240),
                    "updatedAt" to ts
                )
            )

            // Credit Member Consumption & Points Reward
            if (member != null && member.id.isNotBlank()) {
                val newSpent = (member.totalSpent + appointment.pricePaid).coerceAtMost(100_000_000L)
                val newPoints = (member.pointsBalance + appointment.pointsEarned).coerceAtMost(10_000_000L)
                val newVisits = (member.visitCount + 1L).coerceAtMost(100_000L)
                val upgradedTier = when {
                    newSpent >= 12000L -> "黑金至尊"
                    newSpent >= 4000L -> "璀璨钻卡"
                    else -> member.tierName
                }
                batch.update(
                    rootRef.collection("members").document(member.id),
                    mapOf(
                        "totalSpent" to newSpent,
                        "pointsBalance" to newPoints,
                        "visitCount" to newVisits,
                        "tierName" to upgradedTier,
                        "updatedAt" to ts
                    )
                )
            }

            // Deduct Beauty Product Consumable Stock & Trigger Low-Stock Warning if needed
            if (linkedProduct != null && linkedProduct.id.isNotBlank() && appointment.productDosage > 0L) {
                val updatedStock = (linkedProduct.stockCount - appointment.productDosage).coerceAtLeast(0L)
                val lowStockTriggered = updatedStock <= linkedProduct.minAlertThreshold
                batch.update(
                    rootRef.collection("products").document(linkedProduct.id),
                    mapOf(
                        "stockCount" to updatedStock,
                        "logisticsStatus" to if (lowStockTriggered && linkedProduct.logisticsStatus != "IN_TRANSIT") "LOW_STOCK" else linkedProduct.logisticsStatus,
                        "logisticsNote" to if (lowStockTriggered) {
                            "服务核销扣减后余${updatedStock}${linkedProduct.unit}，低于安全线(${linkedProduct.minAlertThreshold})，请及时补货"
                        } else {
                            linkedProduct.logisticsNote
                        }.take(160),
                        "updatedAt" to ts
                    )
                )
            }

            // Release Shared Device & Accumulate Runtime Hours (+2h per treatment cycle)
            if (linkedDevice != null && linkedDevice.id.isNotBlank()) {
                val newHours = (linkedDevice.usageHours + 2L).coerceAtMost(50000L)
                batch.update(
                    rootRef.collection("devices").document(linkedDevice.id),
                    mapOf(
                        "status" to "AVAILABLE",
                        "usageHours" to newHours,
                        "currentBookingInfo" to "",
                        "updatedAt" to ts
                    )
                )
            }

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // Cancel Appointment (Client or Admin) & Release Device + Refund Redeemed Points
    suspend fun cancelAppointment(
        ownerUid: String,
        appointment: Appointment,
        member: MemberProfile?,
        linkedDevice: BeautyDevice?
    ): Result<Unit> {
        val path = "workspaces/$ownerUid/appointments/${appointment.id}"
        return try {
            val uid = requireUserId(ownerUid)
            require(appointment.id.isNotBlank()) { "预约单号无效" }
            val ts = FieldValue.serverTimestamp()
            val rootRef = workspaceRef(uid)
            val batch = db.batch()

            batch.update(
                rootRef.collection("appointments").document(appointment.id),
                mapOf(
                    "status" to "CANCELLED",
                    "updatedAt" to ts
                )
            )

            if (member != null && appointment.pointsUsed > 0L) {
                batch.update(
                    rootRef.collection("members").document(member.id),
                    mapOf(
                        "pointsBalance" to (member.pointsBalance + appointment.pointsUsed).coerceAtMost(10_000_000L),
                        "updatedAt" to ts
                    )
                )
            }

            if (linkedDevice != null && linkedDevice.id.isNotBlank() && linkedDevice.status == "RESERVED") {
                batch.update(
                    rootRef.collection("devices").document(linkedDevice.id),
                    mapOf(
                        "status" to "AVAILABLE",
                        "currentBookingInfo" to "",
                        "updatedAt" to ts
                    )
                )
            }

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // Client Action: Rate Completed Appointment & Sync Esthetician Personal Score
    suspend fun rateCompletedAppointment(
        ownerUid: String,
        appointment: Appointment,
        stars: Int,
        esthetician: Esthetician?
    ): Result<Unit> {
        val path = "workspaces/$ownerUid/appointments/${appointment.id}"
        return try {
            val uid = requireUserId(ownerUid)
            require(stars in 1..5) { "评分需在 1 至 5 星之间" }
            val ts = FieldValue.serverTimestamp()
            val rootRef = workspaceRef(uid)
            val batch = db.batch()

            batch.update(
                rootRef.collection("appointments").document(appointment.id),
                mapOf(
                    "userRating" to stars.toLong(),
                    "updatedAt" to ts
                )
            )

            if (esthetician != null && esthetician.id.isNotBlank()) {
                val prevTotal = esthetician.ratingHundredths * esthetician.reviewCount
                val nextCount = (esthetician.reviewCount + 1L).coerceAtMost(100_000L)
                val nextRatingHundredths = ((prevTotal + stars * 100L) / nextCount).coerceIn(100L, 500L)
                batch.update(
                    rootRef.collection("estheticians").document(esthetician.id),
                    mapOf(
                        "ratingHundredths" to nextRatingHundredths,
                        "reviewCount" to nextCount,
                        "updatedAt" to ts
                    )
                )
            }

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // Client Action: Redeem Member Points for Beauty Product (面膜 / 爽肤水)
    suspend fun redeemProductWithPoints(
        ownerUid: String,
        member: MemberProfile,
        product: BeautyProduct
    ): Result<Unit> {
        val path = "workspaces/$ownerUid/products/${product.id}"
        return try {
            val uid = requireUserId(ownerUid)
            if (member.pointsBalance < product.redeemPoints) {
                return Result.failure(IllegalStateException("会员积分不足（需 ${product.redeemPoints} 积分，当前 ${member.pointsBalance} 积分）"))
            }
            if (product.stockCount < 1L) {
                return Result.failure(IllegalStateException("「${product.name}」门店库存不足，待后台补货后再兑换"))
            }

            val ts = FieldValue.serverTimestamp()
            val rootRef = workspaceRef(uid)
            val batch = db.batch()

            val nextStock = (product.stockCount - 1L).coerceAtLeast(0L)
            val lowStock = nextStock <= product.minAlertThreshold

            batch.update(
                rootRef.collection("members").document(member.id),
                mapOf(
                    "pointsBalance" to (member.pointsBalance - product.redeemPoints).coerceAtLeast(0L),
                    "updatedAt" to ts
                )
            )
            batch.update(
                rootRef.collection("products").document(product.id),
                mapOf(
                    "stockCount" to nextStock,
                    "logisticsStatus" to if (lowStock && product.logisticsStatus != "IN_TRANSIT") "LOW_STOCK" else product.logisticsStatus,
                    "logisticsNote" to if (lowStock) "会员积分兑换扣减后库存偏低，请尽快补货" else product.logisticsNote,
                    "updatedAt" to ts
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // Client/Admin Action: Update Member Profile Skin Tags & Notes
    suspend fun updateMemberDossier(
        ownerUid: String,
        memberId: String,
        memberName: String,
        skinAndCareTags: String,
        notes: String
    ): Result<Unit> {
        val path = "workspaces/$ownerUid/members/$memberId"
        return try {
            val uid = requireUserId(ownerUid)
            val cleanName = memberName.trim()
            require(cleanName.isNotEmpty() && cleanName.length <= 60) { "会员姓名需在 1-60 字以内" }
            workspaceRef(uid).collection("members").document(memberId).update(
                mapOf(
                    "memberName" to cleanName,
                    "skinAndCareTags" to skinAndCareTags.trim().take(160),
                    "notes" to notes.trim().take(240),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // Admin Action: Add New Member Dossier
    suspend fun createMemberProfile(
        ownerUid: String,
        memberName: String,
        phoneMasked: String,
        tierName: String,
        skinTags: String,
        initialPoints: Long
    ): Result<Unit> {
        val path = "workspaces/$ownerUid/members"
        return try {
            val uid = requireUserId(ownerUid)
            val cleanName = memberName.trim()
            require(cleanName.isNotEmpty()) { "请输入会员姓名" }
            val ts = FieldValue.serverTimestamp()
            workspaceRef(uid).collection("members").document().set(
                mapOf(
                    "ownerUid" to uid,
                    "memberName" to cleanName.take(60),
                    "phoneMasked" to phoneMasked.trim().ifBlank { "VIP-新客" }.take(30),
                    "tierName" to if (tierName in listOf("玫瑰金卡", "璀璨钻卡", "黑金至尊")) tierName else "玫瑰金卡",
                    "skinAndCareTags" to skinTags.trim().ifBlank { "新建建档 · 待首次肤质检测" }.take(160),
                    "pointsBalance" to initialPoints.coerceIn(0L, 10_000_000L),
                    "totalSpent" to 0L,
                    "visitCount" to 0L,
                    "selfProfile" to false,
                    "notes" to "后台新建会员档案",
                    "createdAt" to ts,
                    "updatedAt" to ts
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // Admin Action: Cross-Salon Shared Device Dispatch / Return / Periodic Maintenance
    suspend fun dispatchSharedDevice(
        ownerUid: String,
        device: BeautyDevice,
        targetBranch: String,
        reasonNote: String
    ): Result<Unit> {
        val path = "workspaces/$ownerUid/devices/${device.id}"
        return try {
            val uid = requireUserId(ownerUid)
            val ts = FieldValue.serverTimestamp()
            val rootRef = workspaceRef(uid)
            val batch = db.batch()
            val isReturningHome = targetBranch == device.homeBranch

            batch.update(
                rootRef.collection("devices").document(device.id),
                mapOf(
                    "currentBranch" to targetBranch.take(60),
                    "status" to if (isReturningHome) "AVAILABLE" else "SHARED_OUT",
                    "currentBookingInfo" to if (isReturningHome) "" else "共享驻店：$targetBranch",
                    "updatedAt" to ts
                )
            )
            batch.set(
                rootRef.collection("deviceLogs").document(),
                mapOf(
                    "ownerUid" to uid,
                    "deviceId" to device.id,
                    "deviceName" to device.name.take(80),
                    "actionType" to if (isReturningHome) "RETURN_HOME" else "CROSS_STORE_SHARE",
                    "fromBranch" to device.currentBranch.take(60),
                    "toBranch" to targetBranch.take(60),
                    "operatorNote" to reasonNote.trim().ifBlank { "跨门店设备协同调度" }.take(200),
                    "createdAt" to ts,
                    "updatedAt" to ts
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun performDeviceMaintenance(
        ownerUid: String,
        device: BeautyDevice,
        maintenanceNote: String
    ): Result<Unit> {
        val path = "workspaces/$ownerUid/devices/${device.id}"
        return try {
            val uid = requireUserId(ownerUid)
            val ts = FieldValue.serverTimestamp()
            val nextDate = TimeScheduleUtils.dateStringWithOffset(30)

            val rootRef = workspaceRef(uid)
            val batch = db.batch()

            batch.update(
                rootRef.collection("devices").document(device.id),
                mapOf(
                    "status" to "AVAILABLE",
                    "usageHours" to 0L,
                    "nextMaintenanceDate" to nextDate,
                    "currentBookingInfo" to "",
                    "lastMaintenanceNote" to maintenanceNote.trim().ifBlank { "完成全套能量校准与无菌保养，工时清零" }.take(200),
                    "updatedAt" to ts
                )
            )
            batch.set(
                rootRef.collection("deviceLogs").document(),
                mapOf(
                    "ownerUid" to uid,
                    "deviceId" to device.id,
                    "deviceName" to device.name.take(80),
                    "actionType" to "MAINTENANCE_DONE",
                    "fromBranch" to device.currentBranch.take(60),
                    "toBranch" to device.currentBranch.take(60),
                    "operatorNote" to "完成定期保养检修，下次定检日更新至 $nextDate".take(200),
                    "createdAt" to ts,
                    "updatedAt" to ts
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleDeviceSharing(ownerUid: String, device: BeautyDevice): Result<Unit> {
        val path = "workspaces/$ownerUid/devices/${device.id}"
        return try {
            val uid = requireUserId(ownerUid)
            workspaceRef(uid).collection("devices").document(device.id).update(
                mapOf(
                    "sharedEnabled" to !device.sharedEnabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // Admin Action: Supply Chain Logistics Dispatch, Restock Arrival & Shrinkage Recording
    suspend fun dispatchProductRestock(
        ownerUid: String,
        product: BeautyProduct,
        quantity: Long
    ): Result<Unit> {
        val path = "workspaces/$ownerUid/products/${product.id}"
        return try {
            val uid = requireUserId(ownerUid)
            val batchCode = "SF" + (System.currentTimeMillis() % 1_000_000L)
            workspaceRef(uid).collection("products").document(product.id).update(
                mapOf(
                    "logisticsStatus" to "IN_TRANSIT",
                    "logisticsNote" to "总仓调拨 ${quantity}${product.unit} 在途（运单 $batchCode），到店后请点击签收入库".take(160),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun confirmProductRestockArrival(
        ownerUid: String,
        product: BeautyProduct,
        addedQuantity: Long
    ): Result<Unit> {
        val path = "workspaces/$ownerUid/products/${product.id}"
        return try {
            val uid = requireUserId(ownerUid)
            val nextStock = (product.stockCount + addedQuantity).coerceIn(0L, 100_000L)
            workspaceRef(uid).collection("products").document(product.id).update(
                mapOf(
                    "stockCount" to nextStock,
                    "logisticsStatus" to if (nextStock <= product.minAlertThreshold) "LOW_STOCK" else "ARRIVED",
                    "logisticsNote" to "已签收入库 +${addedQuantity}${product.unit}，当前库存充足".take(160),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun recordProductShrinkage(
        ownerUid: String,
        product: BeautyProduct,
        lossQty: Long,
        reason: String
    ): Result<Unit> {
        val path = "workspaces/$ownerUid/products/${product.id}"
        return try {
            val uid = requireUserId(ownerUid)
            val nextStock = (product.stockCount - lossQty).coerceAtLeast(0L)
            val nextLoss = (product.monthlyLossCount + lossQty).coerceAtMost(10_000L)
            val lowStock = nextStock <= product.minAlertThreshold
            workspaceRef(uid).collection("products").document(product.id).update(
                mapOf(
                    "stockCount" to nextStock,
                    "monthlyLossCount" to nextLoss,
                    "logisticsStatus" to if (lowStock && product.logisticsStatus != "IN_TRANSIT") "LOW_STOCK" else product.logisticsStatus,
                    "logisticsNote" to "登记损耗 -${lossQty}${product.unit}（${reason.ifBlank { "院线开封损耗" }}）".take(160),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // Admin Action: Cancel Accidental In-Transit Restock Dispatch
    suspend fun cancelProductRestockDispatch(
        ownerUid: String,
        product: BeautyProduct
    ): Result<Unit> {
        val path = "workspaces/$ownerUid/products/${product.id}"
        return try {
            val uid = requireUserId(ownerUid)
            val revertedStatus = if (product.stockCount <= product.minAlertThreshold) "LOW_STOCK" else "IN_STOCK"
            workspaceRef(uid).collection("products").document(product.id).update(
                mapOf(
                    "logisticsStatus" to revertedStatus,
                    "logisticsNote" to "已撤回在途物流补货单，恢复当前实盘库存（${product.stockCount}${product.unit}）".take(160),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // Admin Action: Roll Back / Undo Previous Inventory Operation Snapshot
    suspend fun restoreProductSnapshot(
        ownerUid: String,
        snapshot: InventoryUndoSnapshot
    ): Result<Unit> {
        val path = "workspaces/$ownerUid/products/${snapshot.productId}"
        return try {
            val uid = requireUserId(ownerUid)
            val prodRef = workspaceRef(uid).collection("products").document(snapshot.productId)
            if (snapshot.kind == InventoryUndoKind.DELETE_CREATED_PRODUCT) {
                prodRef.delete().await()
                return Result.success(Unit)
            }
            val validStatuses = setOf("IN_STOCK", "LOW_STOCK", "IN_TRANSIT", "ARRIVED")
            val safeStock = snapshot.prevStockCount.coerceIn(0L, 100_000L)
            val safeMin = snapshot.prevMinAlertThreshold.coerceIn(1L, 10_000L)
            val safeLoss = snapshot.prevMonthlyLossCount.coerceIn(0L, 10_000L)
            val safeStatus = if (snapshot.prevLogisticsStatus in validStatuses) {
                snapshot.prevLogisticsStatus
            } else if (safeStock <= safeMin) {
                "LOW_STOCK"
            } else {
                "IN_STOCK"
            }
            prodRef.update(
                mapOf(
                    "stockCount" to safeStock,
                    "monthlyLossCount" to safeLoss,
                    "minAlertThreshold" to safeMin,
                    "logisticsStatus" to safeStatus,
                    "logisticsNote" to snapshot.prevLogisticsNote.ifBlank {
                        "已回退误操作，恢复至操作前状态"
                    }.take(160),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // Admin Action: Manual Inventory Calibration & Misoperation Correction
    suspend fun adjustProductInventory(
        ownerUid: String,
        product: BeautyProduct,
        newStockCount: Long,
        newMonthlyLossCount: Long,
        newMinAlertThreshold: Long,
        keepInTransit: Boolean,
        reasonNote: String
    ): Result<Unit> {
        val path = "workspaces/$ownerUid/products/${product.id}"
        return try {
            val uid = requireUserId(ownerUid)
            val safeStock = newStockCount.coerceIn(0L, 100_000L)
            val safeLoss = newMonthlyLossCount.coerceIn(0L, 10_000L)
            val safeMin = newMinAlertThreshold.coerceIn(1L, 10_000L)
            val nextStatus = when {
                keepInTransit -> "IN_TRANSIT"
                safeStock <= safeMin -> "LOW_STOCK"
                else -> "IN_STOCK"
            }
            val cleanReason = reasonNote.trim().ifBlank { "管理端手动盘点校准纠错" }
            workspaceRef(uid).collection("products").document(product.id).update(
                mapOf(
                    "stockCount" to safeStock,
                    "monthlyLossCount" to safeLoss,
                    "minAlertThreshold" to safeMin,
                    "logisticsStatus" to nextStatus,
                    "logisticsNote" to "盘点修正：库存${safeStock}${product.unit} / 月损耗${safeLoss}${product.unit}（$cleanReason）".take(160),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // Admin Action: Create New Service Course Linked with Shared Device & Product Inventory
    suspend fun createServiceItem(
        ownerUid: String,
        name: String,
        category: String,
        description: String,
        durationMinutes: Long,
        price: Long,
        linkedDevice: BeautyDevice?,
        linkedProduct: BeautyProduct?
    ): Result<Unit> {
        val path = "workspaces/$ownerUid/services"
        return try {
            val uid = requireUserId(ownerUid)
            val cleanName = name.trim()
            require(cleanName.isNotEmpty()) { "请输入美容项目名称" }
            val safePrice = price.coerceIn(1L, 50000L)
            val ts = FieldValue.serverTimestamp()
            workspaceRef(uid).collection("services").document().set(
                mapOf(
                    "ownerUid" to uid,
                    "name" to cleanName.take(60),
                    "category" to category.trim().ifBlank { "特色护理" }.take(40),
                    "description" to description.trim().ifBlank { "爱秀定制院线奢护课程，预约自动联动设备与耗材排期。" }.take(300),
                    "durationMinutes" to durationMinutes.coerceIn(15L, 240L),
                    "price" to safePrice,
                    "pointsReward" to safePrice,
                    "pointsRedeemCost" to (safePrice * 9L).coerceAtMost(100000L),
                    "requiredDeviceKey" to (linkedDevice?.id ?: "").take(80),
                    "requiredDeviceName" to (linkedDevice?.name ?: "").take(80),
                    "requiredProductKey" to (linkedProduct?.id ?: "").take(80),
                    "requiredProductName" to (linkedProduct?.name ?: "").take(80),
                    "productDosage" to if (linkedProduct != null) 1L else 0L,
                    "scheduleSlots" to listOf("10:00", "13:30", "15:30", "18:30"),
                    "activeStatus" to true,
                    "createdAt" to ts,
                    "updatedAt" to ts
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // Admin Action: Add New Beauty Product (returns created document ID for undo support)
    suspend fun createBeautyProduct(
        ownerUid: String,
        name: String,
        category: String,
        unit: String,
        stockCount: Long,
        minThreshold: Long,
        price: Long
    ): Result<String> {
        val path = "workspaces/$ownerUid/products"
        return try {
            val uid = requireUserId(ownerUid)
            val cleanName = name.trim()
            require(cleanName.isNotEmpty()) { "请输入产品名称" }
            val safePrice = price.coerceIn(1L, 50000L)
            val safeStock = stockCount.coerceIn(0L, 100000L)
            val safeMin = minThreshold.coerceIn(1L, 10000L)
            val ts = FieldValue.serverTimestamp()
            val docRef = workspaceRef(uid).collection("products").document()
            docRef.set(
                mapOf(
                    "ownerUid" to uid,
                    "name" to cleanName.take(80),
                    "skuCode" to "AX-${System.currentTimeMillis() % 10000}",
                    "category" to category.trim().ifBlank { "院线护肤" }.take(40),
                    "unit" to unit.trim().ifBlank { "盒" }.take(20),
                    "stockCount" to safeStock,
                    "minAlertThreshold" to safeMin,
                    "monthlyLossCount" to 0L,
                    "lossAlertThreshold" to 4L,
                    "price" to safePrice,
                    "redeemPoints" to (safePrice * 5L).coerceIn(50L, 100000L),
                    "logisticsStatus" to if (safeStock <= safeMin) "LOW_STOCK" else "IN_STOCK",
                    "logisticsNote" to "新商品建档入库",
                    "branchName" to "爱秀·星光旗舰店",
                    "createdAt" to ts,
                    "updatedAt" to ts
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }
}
