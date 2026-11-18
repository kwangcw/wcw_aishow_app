package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.Appointment
import com.example.data.BeautyDevice
import com.example.data.BeautyProduct
import com.example.data.DeviceScheduleLog
import com.example.data.Esthetician
import com.example.data.MemberProfile
import com.example.data.PortalMode
import com.example.data.SalonRepository
import com.example.data.ServiceItem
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

    fun dispatchRestock(product: BeautyProduct, qty: Long) {
        runMutation("已向总仓发起「${product.name}」+${qty}${product.unit} 冷链物流补货！") {
            repository.dispatchProductRestock(currentUserId, product, qty)
        }
    }

    fun confirmRestockArrival(product: BeautyProduct, qty: Long) {
        runMutation("「${product.name}」+${qty}${product.unit} 已签收入库，低库存预警已解除！") {
            repository.confirmProductRestockArrival(currentUserId, product, qty)
        }
    }

    fun recordShrinkage(product: BeautyProduct, qty: Long, reason: String) {
        runMutation("已登记「${product.name}」损耗 ${qty}${product.unit}，库存与月度损耗统计已同步。") {
            repository.recordProductShrinkage(currentUserId, product, qty, reason)
        }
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
        runMutation("新产品「$name」已录入供应链库存系统！") {
            repository.createBeautyProduct(currentUserId, name, category, unit, stock, minThreshold, price)
        }
    }
}
