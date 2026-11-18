package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.Appointment
import com.example.data.BeautyDevice
import com.example.data.BeautyProduct
import com.example.data.DeviceScheduleLog
import com.example.data.Esthetician
import com.example.data.InventoryUndoKind
import com.example.data.InventoryUndoSnapshot
import com.example.data.MemberProfile
import com.example.data.PortalMode
import com.example.data.SalonRepository
import com.example.data.ServiceItem
import com.example.data.TimeScheduleUtils
import com.example.data.UiState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SalonViewModel(
    private val repository: SalonRepository,
    private val currentUserId: String,
    private val userDisplayName: String
) : ViewModel() {

    private val _portalMode = MutableStateFlow(PortalMode.CLIENT)
    val portalMode: StateFlow<PortalMode> = _portalMode.asStateFlow()

    private val _clientTabIndex = MutableStateFlow(0)
    val clientTabIndex: StateFlow<Int> = _clientTabIndex.asStateFlow()

    private val _adminTabIndex = MutableStateFlow(0)
    val adminTabIndex: StateFlow<Int> = _adminTabIndex.asStateFlow()

    private val _preselectedEstheticianId = MutableStateFlow<String?>(null)
    val preselectedEstheticianId: StateFlow<String?> = _preselectedEstheticianId.asStateFlow()

    private val _preselectedServiceId = MutableStateFlow<String?>(null)
    val preselectedServiceId: StateFlow<String?> = _preselectedServiceId.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _busyAction = MutableStateFlow(false)
    val busyAction: StateFlow<Boolean> = _busyAction.asStateFlow()

    private val _inventoryUndoStack = MutableStateFlow<List<InventoryUndoSnapshot>>(emptyList())
    val inventoryUndoStack: StateFlow<List<InventoryUndoSnapshot>> = _inventoryUndoStack.asStateFlow()

    val servicesState: StateFlow<UiState<List<ServiceItem>>> =
        repository.observeServices(currentUserId).toUiStateFlow("加载美容项目失败")

    val estheticiansState: StateFlow<UiState<List<Esthetician>>> =
        repository.observeEstheticians(currentUserId).toUiStateFlow("加载美容师档案失败")

    val devicesState: StateFlow<UiState<List<BeautyDevice>>> =
        repository.observeDevices(currentUserId).toUiStateFlow("加载共享设备失败")

    val productsState: StateFlow<UiState<List<BeautyProduct>>> =
        repository.observeProducts(currentUserId).toUiStateFlow("加载产品库存失败")

    val membersState: StateFlow<UiState<List<MemberProfile>>> =
        repository.observeMembers(currentUserId).toUiStateFlow("加载会员档案失败")

    val appointmentsState: StateFlow<UiState<List<Appointment>>> =
        repository.observeAppointments(currentUserId).toUiStateFlow("加载预约记录失败")

    val deviceLogsState: StateFlow<UiState<List<DeviceScheduleLog>>> =
        repository.observeDeviceLogs(currentUserId).toUiStateFlow("加载设备调度日志失败")

    init {
        viewModelScope.launch {
            repository.ensureWorkspaceSeeded(currentUserId, userDisplayName)
                .onSuccess { newlySeeded ->
                    if (newlySeeded) {
                        _statusBanner.value = "已为您初始化「爱秀美管家」云端演示数据，可随时切换客户端/管理端互动体验！"
                    }
                }
                .onFailure { err ->
                    _statusBanner.value = err.localizedMessage ?: "初始化云端工作区失败"
                }
        }
    }

    private fun <T> Flow<T>.toUiStateFlow(fallbackMessage: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                emit(UiState.Error(rootError.localizedMessage ?: fallbackMessage))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    fun setPortalMode(mode: PortalMode) {
        _portalMode.value = mode
    }

    fun selectClientTab(index: Int) {
        _clientTabIndex.value = index
    }

    fun selectAdminTab(index: Int) {
        _adminTabIndex.value = index
    }

    fun jumpToBookingWithEsthetician(estheticianId: String) {
        _preselectedEstheticianId.value = estheticianId
        _clientTabIndex.value = 0
    }

    fun jumpToBookingWithService(serviceId: String) {
        _preselectedServiceId.value = serviceId
        _clientTabIndex.value = 0
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    private fun runMutation(successMessage: String, block: suspend () -> Result<Unit>) {
        if (_busyAction.value) return
        _busyAction.value = true
        viewModelScope.launch {
            try {
                block()
                    .onSuccess { _statusBanner.value = successMessage }
                    .onFailure { err -> _statusBanner.value = err.localizedMessage ?: "操作未能完成，请重试" }
            } finally {
                _busyAction.value = false
            }
        }
    }

    fun resetDemoData() {
        runMutation("已重置「爱秀美管家」全套初始项目、美容师、设备与库存数据！") {
            repository.resetDemoWorkspace(currentUserId, userDisplayName)
                .onSuccess { _inventoryUndoStack.value = emptyList() }
        }
    }

    fun submitClientBooking(
        member: MemberProfile,
        service: ServiceItem,
        esthetician: Esthetician,
        branchName: String,
        date: String,
        slot: String,
        usePointsDiscount: Boolean,
        notes: String,
        linkedDevice: BeautyDevice?
    ) {
        val deviceHint = if (linkedDevice != null) "并已同步锁定共享设备「${linkedDevice.name}」" else ""
        runMutation("预约成功！已生成排期单$deviceHint，可切至「管理端」查看并核销。") {
            repository.bookAppointment(
                ownerUid = currentUserId,
                member = member,
                service = service,
                esthetician = esthetician,
                branchName = branchName,
                appointmentDate = date,
                timeSlot = slot,
                usePointsDiscount = usePointsDiscount,
                careNotes = notes,
                linkedDevice = linkedDevice
            )
        }
    }

    fun confirmAppointment(appointment: Appointment) {
        runMutation("已确认「${appointment.memberName} · ${appointment.serviceName}」预约排期！") {
            repository.confirmAppointment(currentUserId, appointment)
        }
    }

    fun rescheduleAppointment(
        appointment: Appointment,
        newDate: String,
        newSlot: String,
        linkedDevice: BeautyDevice?
    ) {
        runMutation("已将「${appointment.memberName} · ${appointment.serviceName}」改期至 $newDate $newSlot！") {
            repository.rescheduleAppointment(currentUserId, appointment, newDate, newSlot, linkedDevice)
        }
    }

    fun completeAppointment(
        appointment: Appointment,
        member: MemberProfile?,
        linkedProduct: BeautyProduct?,
        linkedDevice: BeautyDevice?
    ) {
        runMutation("已完成护理核销！自动扣减耗材库存、释放设备，并向会员发放 +${appointment.pointsEarned} 积分。") {
            repository.completeAppointment(currentUserId, appointment, member, linkedProduct, linkedDevice)
        }
    }

    fun cancelAppointment(
        appointment: Appointment,
        member: MemberProfile?,
        linkedDevice: BeautyDevice?
    ) {
        runMutation("已取消该预约排期，关联设备及抵扣积分已自动释放退回。") {
            repository.cancelAppointment(currentUserId, appointment, member, linkedDevice)
        }
    }

    fun rateAppointment(appointment: Appointment, stars: Int, esthetician: Esthetician?) {
        runMutation("感谢评价！已实时更新美容师「${appointment.estheticianName}」个人评分。") {
            repository.rateCompletedAppointment(currentUserId, appointment, stars, esthetician)
        }
    }

    fun redeemProduct(member: MemberProfile, product: BeautyProduct) {
        runMutation("积分兑换成功！已兑换「${product.name}」1${product.unit}，门店库存已同步扣减。") {
            repository.redeemProductWithPoints(currentUserId, member, product)
        }
    }

    fun saveMemberProfile(memberId: String, name: String, skinTags: String, notes: String) {
        runMutation("会员个人护理档案已云端保存同步！") {
            repository.updateMemberDossier(currentUserId, memberId, name, skinTags, notes)
        }
    }

    fun createNewMember(
        name: String,
        phoneMasked: String,
        tierName: String,
        skinTags: String,
        initialPoints: Long
    ) {
        runMutation("新会员「$name」建档成功，已实时同步至云端！") {
            repository.createMemberProfile(currentUserId, name, phoneMasked, tierName, skinTags, initialPoints)
        }
    }

    fun dispatchDevice(device: BeautyDevice, targetBranch: String, note: String) {
        runMutation("共享设备「${device.name}」已调拨至 $targetBranch，状态已实时更新！") {
            repository.dispatchSharedDevice(currentUserId, device, targetBranch, note)
        }
    }

    fun completeMaintenance(device: BeautyDevice, note: String) {
        runMutation("设备「${device.name}」已完成定期保养打卡，运行工时已清零并恢复可约状态！") {
            repository.performDeviceMaintenance(currentUserId, device, note)
        }
    }

    fun toggleDeviceSharedFlag(device: BeautyDevice) {
        val nextText = if (device.sharedEnabled) "关闭" else "开启"
        runMutation("已${nextText}「${device.name}」跨门店共享权限。") {
            repository.toggleDeviceSharing(currentUserId, device)
        }
    }

    private fun buildProductSnapshot(
        product: BeautyProduct,
        actionTitle: String,
        detailSummary: String
    ): InventoryUndoSnapshot = InventoryUndoSnapshot(
        undoId = "undo_${System.currentTimeMillis()}_${product.id}",
        kind = InventoryUndoKind.RESTORE_FIELDS,
        productId = product.id,
        productName = product.name,
        unit = product.unit,
        actionTitle = actionTitle,
        detailSummary = detailSummary,
        timeLabel = TimeScheduleUtils.currentClockHm(),
        prevStockCount = product.stockCount,
        prevMonthlyLossCount = product.monthlyLossCount,
        prevMinAlertThreshold = product.minAlertThreshold,
        prevLogisticsStatus = product.logisticsStatus,
        prevLogisticsNote = product.logisticsNote
    )

    private fun pushUndoSnapshot(snapshot: InventoryUndoSnapshot) {
        _inventoryUndoStack.value = (listOf(snapshot) + _inventoryUndoStack.value).take(20)
    }

    fun dispatchRestock(product: BeautyProduct, qty: Long) {
        val snapshot = buildProductSnapshot(
            product = product,
            actionTitle = "发起总仓补货",
            detailSummary = "${product.name} · 发起 +${qty}${product.unit} 在途调拨（原状态：${product.logisticsLabel()}）"
        )
        runMutation("已向总仓发起「${product.name}」+${qty}${product.unit} 冷链物流补货！（支持随时回退）") {
            repository.dispatchProductRestock(currentUserId, product, qty)
                .onSuccess { pushUndoSnapshot(snapshot) }
        }
    }

    fun cancelRestockDispatch(product: BeautyProduct) {
        val snapshot = buildProductSnapshot(
            product = product,
            actionTitle = "撤回在途补货单",
            detailSummary = "${product.name} · 取消在途补货（原状态：${product.logisticsLabel()}）"
        )
        runMutation("已撤回「${product.name}」的在途补货申请，恢复门店实盘状态。") {
            repository.cancelProductRestockDispatch(currentUserId, product)
                .onSuccess { pushUndoSnapshot(snapshot) }
        }
    }

    fun confirmRestockArrival(product: BeautyProduct, qty: Long) {
        val afterStock = (product.stockCount + qty).coerceIn(0L, 100_000L)
        val snapshot = buildProductSnapshot(
            product = product,
            actionTitle = "签收入库 +${qty}${product.unit}",
            detailSummary = "${product.name} · 库存 ${product.stockCount} → ${afterStock}${product.unit}"
        )
        runMutation("「${product.name}」+${qty}${product.unit} 已签收入库！（如误签收可一键回退）") {
            repository.confirmProductRestockArrival(currentUserId, product, qty)
                .onSuccess { pushUndoSnapshot(snapshot) }
        }
    }

    fun recordShrinkage(product: BeautyProduct, qty: Long, reason: String) {
        val afterStock = (product.stockCount - qty).coerceAtLeast(0L)
        val afterLoss = (product.monthlyLossCount + qty).coerceAtMost(10_000L)
        val snapshot = buildProductSnapshot(
            product = product,
            actionTitle = "登记损耗 -${qty}${product.unit}",
            detailSummary = "${product.name} · 库存 ${product.stockCount}→${afterStock}${product.unit}，月损耗 ${product.monthlyLossCount}→${afterLoss}${product.unit}"
        )
        runMutation("已登记「${product.name}」损耗 ${qty}${product.unit}（如属误触可点击回退恢复）。") {
            repository.recordProductShrinkage(currentUserId, product, qty, reason)
                .onSuccess { pushUndoSnapshot(snapshot) }
        }
    }

    fun adjustProductInventory(
        product: BeautyProduct,
        newStock: Long,
        newMonthlyLoss: Long,
        newMinThreshold: Long,
        keepInTransit: Boolean,
        reasonNote: String
    ) {
        val snapshot = buildProductSnapshot(
            product = product,
            actionTitle = "手动盘点校准",
            detailSummary = "${product.name} · 库存 ${product.stockCount}→${newStock}${product.unit}，月损耗 ${product.monthlyLossCount}→${newMonthlyLoss}${product.unit}"
        )
        runMutation("已完成「${product.name}」库存与损耗纠错校准！（支持一键回退）") {
            repository.adjustProductInventory(
                ownerUid = currentUserId,
                product = product,
                newStockCount = newStock,
                newMonthlyLossCount = newMonthlyLoss,
                newMinAlertThreshold = newMinThreshold,
                keepInTransit = keepInTransit,
                reasonNote = reasonNote
            ).onSuccess { pushUndoSnapshot(snapshot) }
        }
    }

    fun undoLastInventoryAction() {
        val top = _inventoryUndoStack.value.firstOrNull() ?: return
        undoSpecificInventoryAction(top)
    }

    fun undoSpecificInventoryAction(snapshot: InventoryUndoSnapshot) {
        val msg = if (snapshot.kind == InventoryUndoKind.DELETE_CREATED_PRODUCT) {
            "已撤回误建商品「${snapshot.productName}」并从库存列表中移除！"
        } else {
            "回退成功！「${snapshot.productName}」已恢复至「${snapshot.actionTitle}」前的库存与损耗状态（库存 ${snapshot.prevStockCount}${snapshot.unit} / 月损耗 ${snapshot.prevMonthlyLossCount}${snapshot.unit}）。"
        }
        runMutation(msg) {
            repository.restoreProductSnapshot(currentUserId, snapshot)
                .onSuccess {
                    _inventoryUndoStack.value = _inventoryUndoStack.value.filterNot { it.undoId == snapshot.undoId }
                }
        }
    }

    fun clearInventoryUndoHistory() {
        _inventoryUndoStack.value = emptyList()
    }

    fun createService(
        name: String,
        category: String,
        description: String,
        durationMinutes: Long,
        price: Long,
        device: BeautyDevice?,
        product: BeautyProduct?
    ) {
        runMutation("新美容项目「$name」已发布并联动排课，客户端现在可直接预约！") {
            repository.createServiceItem(currentUserId, name, category, description, durationMinutes, price, device, product)
        }
    }

    fun createProduct(
        name: String,
        category: String,
        unit: String,
        stock: Long,
        minThreshold: Long,
        price: Long
    ) {
        if (_busyAction.value) return
        _busyAction.value = true
        viewModelScope.launch {
            try {
                repository.createBeautyProduct(currentUserId, name, category, unit, stock, minThreshold, price)
                    .onSuccess { createdId ->
                        pushUndoSnapshot(
                            InventoryUndoSnapshot(
                                undoId = "undo_create_${System.currentTimeMillis()}_$createdId",
                                kind = InventoryUndoKind.DELETE_CREATED_PRODUCT,
                                productId = createdId,
                                productName = name.trim(),
                                unit = unit.trim().ifBlank { "盒" },
                                actionTitle = "新增商品录入",
                                detailSummary = "${name.trim()} · 新建初始库存 ${stock}${unit.trim().ifBlank { "盒" }}",
                                timeLabel = TimeScheduleUtils.currentClockHm()
                            )
                        )
                        _statusBanner.value = "新产品「$name」已录入供应链库存系统！（支持误建回退）"
                    }
                    .onFailure { err ->
                        _statusBanner.value = err.localizedMessage ?: "操作未能完成，请重试"
                    }
            } finally {
                _busyAction.value = false
            }
        }
    }
}
