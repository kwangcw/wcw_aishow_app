package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.util.Locale

enum class PortalMode {
    CLIENT,
    ADMIN
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class WorkspaceMeta(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val brandName: String = "爱秀美业集团",
    val currentBranch: String = "爱秀·星光旗舰店",
    val seeded: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ServiceItem(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val name: String = "",
    val category: String = "",
    val description: String = "",
    val durationMinutes: Long = 60L,
    val price: Long = 298L,
    val pointsReward: Long = 298L,
    val pointsRedeemCost: Long = 2500L,
    val requiredDeviceKey: String = "",
    val requiredDeviceName: String = "",
    val requiredProductKey: String = "",
    val requiredProductName: String = "",
    val productDosage: Long = 1L,
    val scheduleSlots: List<String> = emptyList(),
    val activeStatus: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Esthetician(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val name: String = "",
    val title: String = "",
    val branchName: String = "",
    val yearsExperience: Long = 5L,
    val ratingHundredths: Long = 490L,
    val reviewCount: Long = 50L,
    val specialties: List<String> = emptyList(),
    val bio: String = "",
    val avatarKey: String = "default",
    val availableSlots: List<String> = emptyList(),
    val activeStatus: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun formattedRating(): String =
        String.format(Locale.US, "%.2f", ratingHundredths.toDouble() / 100.0)
}

@Keep
@IgnoreExtraProperties
data class BeautyDevice(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val name: String = "",
    val modelCode: String = "",
    val homeBranch: String = "",
    val currentBranch: String = "",
    val sharedEnabled: Boolean = true,
    val status: String = "AVAILABLE",
    val usageHours: Long = 0L,
    val maintenanceCycleHours: Long = 120L,
    val nextMaintenanceDate: String = "2026-12-01",
    val currentBookingInfo: String = "",
    val lastMaintenanceNote: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun needsMaintenanceSoon(): Boolean =
        status == "MAINTENANCE" || usageHours >= (maintenanceCycleHours - 15L).coerceAtLeast(5L)

    fun statusLabel(): String = when (status) {
        "AVAILABLE" -> "空闲可约"
        "RESERVED" -> "预约已锁定"
        "IN_USE" -> "护理使用中"
        "SHARED_OUT" -> "跨店共享中"
        "MAINTENANCE" -> "维保检修中"
        else -> status
    }
}

@Keep
@IgnoreExtraProperties
data class BeautyProduct(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val name: String = "",
    val skuCode: String = "",
    val category: String = "",
    val unit: String = "盒",
    val stockCount: Long = 20L,
    val minAlertThreshold: Long = 10L,
    val monthlyLossCount: Long = 0L,
    val lossAlertThreshold: Long = 4L,
    val price: Long = 198L,
    val redeemPoints: Long = 1000L,
    val logisticsStatus: String = "IN_STOCK",
    val logisticsNote: String = "",
    val branchName: String = "爱秀·星光旗舰店",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isLowStock(): Boolean = stockCount <= minAlertThreshold
    fun isHighShrinkage(): Boolean = monthlyLossCount >= lossAlertThreshold

    fun logisticsLabel(): String = when (logisticsStatus) {
        "IN_STOCK" -> "正常在库"
        "LOW_STOCK" -> "库存紧缺预警"
        "IN_TRANSIT" -> "物流调拨在途"
        "ARRIVED" -> "补货刚签收"
        else -> logisticsStatus
    }
}

@Keep
@IgnoreExtraProperties
data class MemberProfile(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val memberName: String = "",
    val phoneMasked: String = "",
    val tierName: String = "璀璨钻卡",
    val skinAndCareTags: String = "",
    val pointsBalance: Long = 0L,
    val totalSpent: Long = 0L,
    val visitCount: Long = 0L,
    val selfProfile: Boolean = false,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Appointment(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val memberId: String = "",
    val memberName: String = "",
    val serviceId: String = "",
    val serviceName: String = "",
    val estheticianId: String = "",
    val estheticianName: String = "",
    val branchName: String = "",
    val appointmentDate: String = "",
    val timeSlot: String = "",
    val linkedDeviceKey: String = "",
    val linkedDeviceName: String = "",
    val linkedProductKey: String = "",
    val linkedProductName: String = "",
    val productDosage: Long = 1L,
    val pricePaid: Long = 0L,
    val pointsUsed: Long = 0L,
    val pointsEarned: Long = 0L,
    val status: String = "PENDING",
    val userRating: Long = 0L,
    val careNotes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun statusLabel(): String = when (status) {
        "PENDING" -> "待门店确认"
        "CONFIRMED" -> "已排期锁定"
        "COMPLETED" -> "已完成核销"
        "CANCELLED" -> "已取消"
        else -> status
    }
}

@Keep
@IgnoreExtraProperties
data class DeviceScheduleLog(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val deviceId: String = "",
    val deviceName: String = "",
    val actionType: String = "BOOKING_SYNC",
    val fromBranch: String = "",
    val toBranch: String = "",
    val operatorNote: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun actionLabel(): String = when (actionType) {
        "BOOKING_SYNC" -> "预约自动锁定"
        "CROSS_STORE_SHARE" -> "跨店共享调拨"
        "RETURN_HOME" -> "归还所属门店"
        "MAINTENANCE_DONE" -> "定期维保打卡"
        else -> actionType
    }
}

val SALON_BRANCHES = listOf(
    "爱秀·星光旗舰店",
    "爱秀·悦荟中心店",
    "爱秀·滨江美学馆"
)

enum class InventoryUndoKind {
    RESTORE_FIELDS,
    DELETE_CREATED_PRODUCT
}

data class InventoryUndoSnapshot(
    val undoId: String,
    val kind: InventoryUndoKind = InventoryUndoKind.RESTORE_FIELDS,
    val productId: String,
    val productName: String,
    val unit: String,
    val actionTitle: String,
    val detailSummary: String,
    val timeLabel: String,
    val prevStockCount: Long = 0L,
    val prevMonthlyLossCount: Long = 0L,
    val prevMinAlertThreshold: Long = 10L,
    val prevLogisticsStatus: String = "IN_STOCK",
    val prevLogisticsNote: String = ""
)
