package com.example.ui.admin

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DevicesOther
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.Appointment
import com.example.data.BeautyDevice
import com.example.data.BeautyProduct
import com.example.data.DeviceScheduleLog
import com.example.data.MemberProfile
import com.example.data.ServiceItem
import com.example.data.TimeScheduleUtils
import com.example.ui.SalonViewModel
import com.example.ui.components.MetricStatCard
import com.example.ui.components.TagBadge
import kotlinx.coroutines.delay

@Composable
fun AdminPortalContent(
    tabIndex: Int,
    onSelectTab: (Int) -> Unit,
    services: List<ServiceItem>,
    devices: List<BeautyDevice>,
    products: List<BeautyProduct>,
    members: List<MemberProfile>,
    appointments: List<Appointment>,
    deviceLogs: List<DeviceScheduleLog>,
    viewModel: SalonViewModel,
    modifier: Modifier = Modifier
) {
    if (tabIndex != 0) {
        BackHandler { onSelectTab(0) }
    }

    val inventoryUndoStack by viewModel.inventoryUndoStack.collectAsStateWithLifecycle()
    val nowMillis by produceState(initialValue = System.currentTimeMillis()) {
        while (true) {
            delay(20_000L)
            value = System.currentTimeMillis()
        }
    }

    when (tabIndex) {
        0 -> AdminOverviewSection(
            services = services,
            devices = devices,
            products = products,
            members = members,
            appointments = appointments,
            nowMillis = nowMillis,
            onJumpToTab = onSelectTab,
            onConfirmAppointment = { viewModel.confirmAppointment(it) },
            onRescheduleToTomorrow = { appt ->
                val dev = devices.firstOrNull { it.id == appt.linkedDeviceKey }
                val tomorrow = TimeScheduleUtils.tomorrowDateString(nowMillis)
                viewModel.rescheduleAppointment(appt, tomorrow, "14:00", dev)
            },
            onCompleteAppointment = { appt ->
                val mem = members.firstOrNull { it.id == appt.memberId }
                val prod = products.firstOrNull { it.id == appt.linkedProductKey }
                val dev = devices.firstOrNull { it.id == appt.linkedDeviceKey }
                viewModel.completeAppointment(appt, mem, prod, dev)
            },
            onCancelAppointment = { appt ->
                val mem = members.firstOrNull { it.id == appt.memberId }
                val dev = devices.firstOrNull { it.id == appt.linkedDeviceKey }
                viewModel.cancelAppointment(appt, mem, dev)
            },
            onCreateService = { name, cat, desc, dur, price, dev, prod ->
                viewModel.createService(name, cat, desc, dur, price, dev, prod)
            },
            modifier = modifier
        )
        1 -> AdminDevicesSection(
            devices = devices,
            logs = deviceLogs,
            onDispatchDevice = { dev, branch, note -> viewModel.dispatchDevice(dev, branch, note) },
            onCompleteMaintenance = { dev, note -> viewModel.completeMaintenance(dev, note) },
            onToggleShared = { dev -> viewModel.toggleDeviceSharedFlag(dev) },
            modifier = modifier
        )
        2 -> AdminInventorySection(
            products = products,
            undoStack = inventoryUndoStack,
            onDispatchRestock = { prod, qty -> viewModel.dispatchRestock(prod, qty) },
            onCancelRestockDispatch = { prod -> viewModel.cancelRestockDispatch(prod) },
            onConfirmArrival = { prod, qty -> viewModel.confirmRestockArrival(prod, qty) },
            onRecordShrinkage = { prod, qty, reason -> viewModel.recordShrinkage(prod, qty, reason) },
            onAdjustInventory = { prod, stock, loss, minT, keepTransit, reason ->
                viewModel.adjustProductInventory(prod, stock, loss, minT, keepTransit, reason)
            },
            onUndoLastAction = { viewModel.undoLastInventoryAction() },
            onUndoSpecificAction = { snap -> viewModel.undoSpecificInventoryAction(snap) },
            onClearUndoHistory = { viewModel.clearInventoryUndoHistory() },
            onCreateProduct = { name, cat, unit, stock, minT, price ->
                viewModel.createProduct(name, cat, unit, stock, minT, price)
            },
            modifier = modifier
        )
        else -> AdminMembersSection(
            members = members,
            appointments = appointments,
            onCreateMember = { name, phone, tier, tags, pts ->
                viewModel.createNewMember(name, phone, tier, tags, pts)
            },
            onUpdateMember = { id, name, tags, notes ->
                viewModel.saveMemberProfile(id, name, tags, notes)
            },
            modifier = modifier
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminOverviewSection(
    services: List<ServiceItem>,
    devices: List<BeautyDevice>,
    products: List<BeautyProduct>,
    members: List<MemberProfile>,
    appointments: List<Appointment>,
    nowMillis: Long,
    onJumpToTab: (Int) -> Unit,
    onConfirmAppointment: (Appointment) -> Unit,
    onRescheduleToTomorrow: (Appointment) -> Unit,
    onCompleteAppointment: (Appointment) -> Unit,
    onCancelAppointment: (Appointment) -> Unit,
    onCreateService: (String, String, String, Long, Long, BeautyDevice?, BeautyProduct?) -> Unit,
    modifier: Modifier = Modifier
) {
    var showAddServiceDialog by remember { mutableStateOf(false) }
    var scheduleFilterTab by rememberSaveable { mutableIntStateOf(0) }

    val totalRevenue = remember(members, appointments) {
        members.sumOf { it.totalSpent }
    }
    val upcomingAppointments = remember(appointments, nowMillis) {
        appointments
            .filter { it.status in listOf("PENDING", "CONFIRMED") && TimeScheduleUtils.isAppointmentUpcoming(it, nowMillis) }
            .sortedBy { TimeScheduleUtils.parseSlotMillis(it.appointmentDate, it.timeSlot) ?: Long.MAX_VALUE }
    }
    val overdueActiveAppointments = remember(appointments, nowMillis) {
        appointments.filter {
            it.status in listOf("PENDING", "CONFIRMED") && !TimeScheduleUtils.isAppointmentUpcoming(it, nowMillis)
        }
    }
    val historyAppointments = remember(appointments) {
        appointments.filter { it.status in listOf("COMPLETED", "CANCELLED") }
    }
    val activeBookings = upcomingAppointments.size
    val sharedDevicesCount = remember(devices) {
        devices.count { it.sharedEnabled }
    }
    val maintenanceAlerts = remember(devices) { devices.filter { it.needsMaintenanceSoon() } }
    val inventoryAlerts = remember(products) { products.filter { it.isLowStock() || it.isHighShrinkage() } }

    if (showAddServiceDialog) {
        AddServiceCourseDialog(
            devices = devices,
            products = products,
            onDismiss = { showAddServiceDialog = false },
            onConfirm = { name, cat, desc, dur, price, dev, prod ->
                onCreateService(name, cat, desc, dur, price, dev, prod)
                showAddServiceDialog = false
            }
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // KPI Statistics Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricStatCard(
                        title = "会员累计总消费",
                        value = "¥$totalRevenue",
                        subtitle = "共 ${members.size} 位建档会员",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    MetricStatCard(
                        title = "待执行预约排期",
                        value = "$activeBookings 单",
                        subtitle = "客户端下单实时推送",
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricStatCard(
                        title = "跨店共享美容设备",
                        value = "$sharedDevicesCount 台",
                        subtitle = "排期与驻店状态自动同步",
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    MetricStatCard(
                        title = "维保与供应链预警",
                        value = "${maintenanceAlerts.size + inventoryAlerts.size} 项",
                        subtitle = "点击下方卡片快速处置",
                        containerColor = if (maintenanceAlerts.isNotEmpty() || inventoryAlerts.isNotEmpty()) {
                            MaterialTheme.colorScheme.errorContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        contentColor = if (maintenanceAlerts.isNotEmpty() || inventoryAlerts.isNotEmpty()) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Smart Warning Center (Device Maintenance + Supply Chain Shrinkage/Low Stock)
        if (maintenanceAlerts.isNotEmpty() || inventoryAlerts.isNotEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.WarningAmber,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "智能运维与供应链预警中心",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        maintenanceAlerts.forEach { dev ->
                            Text(
                                text = "• [设备保养提醒] ${dev.name} 已累计运行 ${dev.usageHours}h / ${dev.maintenanceCycleHours}h 周期（定检日：${dev.nextMaintenanceDate}）",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                        inventoryAlerts.forEach { prod ->
                            val reason = buildList {
                                if (prod.isLowStock()) add("库存余 ${prod.stockCount}${prod.unit} 低于安全线(${prod.minAlertThreshold})")
                                if (prod.isHighShrinkage()) add("本月损耗达 ${prod.monthlyLossCount}${prod.unit} 触发损耗预警")
                            }.joinToString("；")
                            Text(
                                text = "• [产品库存预警] ${prod.name}：$reason",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (maintenanceAlerts.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = { onJumpToTab(1) },
                                    modifier = Modifier.testTag("jump_device_alerts_btn")
                                ) {
                                    Text("前往设备维保")
                                }
                            }
                            if (inventoryAlerts.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = { onJumpToTab(2) },
                                    modifier = Modifier.testTag("jump_inventory_alerts_btn")
                                ) {
                                    Text("前往库存补货")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Service Course & Inventory Linkage Header + Future-Only Schedule Filter
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("在线预约排期与一站式核销", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "默认仅展示当前时间（${TimeScheduleUtils.currentDateTimeLabel(nowMillis)}）之后的待执行排期",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = { showAddServiceDialog = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("admin_add_service_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("新增排课")
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = scheduleFilterTab == 0,
                        onClick = { scheduleFilterTab = 0 },
                        label = { Text("即将到来排期 (${upcomingAppointments.size})") },
                        modifier = Modifier.testTag("admin_filter_upcoming")
                    )
                    if (overdueActiveAppointments.isNotEmpty()) {
                        FilterChip(
                            selected = scheduleFilterTab == 1,
                            onClick = { scheduleFilterTab = 1 },
                            label = { Text("逾期待处理 (${overdueActiveAppointments.size})") },
                            modifier = Modifier.testTag("admin_filter_overdue")
                        )
                    }
                    FilterChip(
                        selected = scheduleFilterTab == 2,
                        onClick = { scheduleFilterTab = 2 },
                        label = { Text("历史核销/已取消 (${historyAppointments.size})") },
                        modifier = Modifier.testTag("admin_filter_history")
                    )
                }
            }
        }

        val effectiveTab = if (scheduleFilterTab == 1 && overdueActiveAppointments.isEmpty()) 0 else scheduleFilterTab
        val displayedAppointments = when (effectiveTab) {
            0 -> upcomingAppointments
            1 -> overdueActiveAppointments
            else -> historyAppointments
        }

        if (displayedAppointments.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (effectiveTab == 0) {
                            "当前时间之后暂无待执行预约排期，可切至「客户端」提交新预约体验实时联动。"
                        } else {
                            "暂无相关历史记录。"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
        }

        items(displayedAppointments, key = { "admin_appt_${it.id}" }) { appt ->
            val isOverdue = appt.status in listOf("PENDING", "CONFIRMED") &&
                !TimeScheduleUtils.isAppointmentUpcoming(appt, nowMillis)
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_appt_card_${appt.id}")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${appt.memberName} · ${appt.serviceName}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${appt.branchName} · 美容师：${appt.estheticianName}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TagBadge(
                            text = if (isOverdue) "已过预约时间" else appt.statusLabel(),
                            containerColor = when {
                                isOverdue -> MaterialTheme.colorScheme.errorContainer
                                appt.status == "PENDING" -> MaterialTheme.colorScheme.secondaryContainer
                                appt.status == "CONFIRMED" -> MaterialTheme.colorScheme.primaryContainer
                                appt.status == "COMPLETED" -> MaterialTheme.colorScheme.tertiaryContainer
                                else -> MaterialTheme.colorScheme.surfaceVariant
                            },
                            contentColor = when {
                                isOverdue -> MaterialTheme.colorScheme.onErrorContainer
                                appt.status == "PENDING" -> MaterialTheme.colorScheme.onSecondaryContainer
                                appt.status == "CONFIRMED" -> MaterialTheme.colorScheme.onPrimaryContainer
                                appt.status == "COMPLETED" -> MaterialTheme.colorScheme.onTertiaryContainer
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }

                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "预约时段：${appt.appointmentDate} ${appt.timeSlot} | 金额：¥${appt.pricePaid}（赠+${appt.pointsEarned}分）",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )

                    if (appt.linkedDeviceName.isNotBlank() || appt.linkedProductName.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (appt.linkedDeviceName.isNotBlank()) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.DevicesOther, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.secondary)
                                    Spacer(Modifier.width(4.dp))
                                    Text("设备：${appt.linkedDeviceName}", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            if (appt.linkedProductName.isNotBlank()) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Inventory2, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.tertiary)
                                    Spacer(Modifier.width(4.dp))
                                    Text("耗材：${appt.linkedProductName} x${appt.productDosage}", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }

                    if (appt.careNotes.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "备注：${appt.careNotes}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (appt.status in listOf("PENDING", "CONFIRMED")) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            TextButton(
                                onClick = { onCancelAppointment(appt) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("admin_cancel_${appt.id}")
                            ) {
                                Text("取消排期", color = MaterialTheme.colorScheme.error)
                            }
                            if (isOverdue) {
                                OutlinedButton(
                                    onClick = { onRescheduleToTomorrow(appt) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("admin_reschedule_${appt.id}")
                                ) {
                                    Text("顺延至明日14:00")
                                }
                            } else if (appt.status == "PENDING") {
                                OutlinedButton(
                                    onClick = { onConfirmAppointment(appt) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("admin_confirm_${appt.id}")
                                ) {
                                    Text("确认排期")
                                }
                            }
                            Button(
                                onClick = { onCompleteAppointment(appt) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("admin_complete_${appt.id}")
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("完单核销入账")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminMembersSection(
    members: List<MemberProfile>,
    appointments: List<Appointment>,
    onCreateMember: (String, String, String, String, Long) -> Unit,
    onUpdateMember: (String, String, String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingMember by remember { mutableStateOf<MemberProfile?>(null) }

    if (showCreateDialog) {
        CreateMemberDialog(
            onDismiss = { showCreateDialog = false },
            onConfirm = { name, phone, tier, tags, pts ->
                onCreateMember(name, phone, tier, tags, pts)
                showCreateDialog = false
            }
        )
    }

    editingMember?.let { target ->
        EditMemberAdminDialog(
            member = target,
            onDismiss = { editingMember = null },
            onConfirm = { name, tags, notes ->
                onUpdateMember(target.id, name, tags, notes)
                editingMember = null
            }
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("用户会员档案与消费统计", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        text = "全方位记录肤质标签、累计消费明细与会员积分奖励",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(
                    onClick = { showCreateDialog = true },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("admin_add_member_button")
                ) {
                    Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("新建档案")
                }
            }
        }

        items(members, key = { it.id }) { mem ->
            val memberAppts = remember(appointments, mem.id) {
                appointments.filter { it.memberId == mem.id }.take(3)
            }
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_member_card_${mem.id}")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(mem.memberName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.width(8.dp))
                            TagBadge(text = mem.tierName)
                            if (mem.selfProfile) {
                                Spacer(Modifier.width(6.dp))
                                TagBadge(
                                    text = "当前客户端联动卡",
                                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                        }
                        IconButton(
                            onClick = { editingMember = mem },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = "编辑会员档案")
                        }
                    }

                    Text(
                        text = "档案编号：${mem.phoneMasked} · 到店护理 ${mem.visitCount} 次",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(Modifier.height(10.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("累计消费：¥${mem.totalSpent}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text("当前积分：${mem.pointsBalance} 分", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Text("肤质与项目偏好：${mem.skinAndCareTags.ifBlank { "暂未记录" }}", style = MaterialTheme.typography.bodyMedium)
                    if (mem.notes.isNotBlank()) {
                        Text("顾问备注：${mem.notes}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }

                    if (memberAppts.isNotEmpty()) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
                        Text("近期消费/排期记录：", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(4.dp))
                        memberAppts.forEach { record ->
                            Text(
                                text = "• ${record.appointmentDate} ${record.serviceName}（${record.estheticianName}）— ¥${record.pricePaid} [${record.statusLabel()}]",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddServiceCourseDialog(
    devices: List<BeautyDevice>,
    products: List<BeautyProduct>,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String, Long, Long, BeautyDevice?, BeautyProduct?) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("特色奢护") }
    var description by remember { mutableStateOf("") }
    var durationStr by remember { mutableStateOf("60") }
    var priceStr by remember { mutableStateOf("398") }
    var selectedDeviceId by remember { mutableStateOf(devices.firstOrNull()?.id ?: "") }
    var selectedProductId by remember { mutableStateOf(products.firstOrNull()?.id ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("发布新美容项目与联动排课") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("项目名称（如：黄金热玛吉提拉）") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = priceStr,
                        onValueChange = { priceStr = it.filter(Char::isDigit) },
                        label = { Text("价格(¥)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = durationStr,
                        onValueChange = { durationStr = it.filter(Char::isDigit) },
                        label = { Text("时长(分钟)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                }
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("项目功效描述") })

                Text("联动共享设备：", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = selectedDeviceId.isBlank(),
                        onClick = { selectedDeviceId = "" },
                        label = { Text("纯手工免仪器") }
                    )
                    devices.forEach { dev ->
                        FilterChip(
                            selected = selectedDeviceId == dev.id,
                            onClick = { selectedDeviceId = dev.id },
                            label = { Text(dev.name.take(8)) }
                        )
                    }
                }

                Text("联动扣减耗材：", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    products.forEach { prod ->
                        FilterChip(
                            selected = selectedProductId == prod.id,
                            onClick = { selectedProductId = prod.id },
                            label = { Text(prod.name.take(8)) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val dur = durationStr.toLongOrNull() ?: 60L
                    val pr = priceStr.toLongOrNull() ?: 398L
                    onConfirm(
                        name,
                        category,
                        description,
                        dur,
                        pr,
                        devices.firstOrNull { it.id == selectedDeviceId },
                        products.firstOrNull { it.id == selectedProductId }
                    )
                },
                enabled = name.isNotBlank()
            ) {
                Text("发布上线")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateMemberDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, String, String, String, Long) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("VIP-9901") }
    var tier by remember { mutableStateOf("玫瑰金卡") }
    var skinTags by remember { mutableStateOf("") }
    var ptsStr by remember { mutableStateOf("500") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("新建爱秀会员档案") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("会员姓名") }, singleLine = true)
                OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("会员卡号标识") }, singleLine = true)
                Text("会员等级：", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("玫瑰金卡", "璀璨钻卡", "黑金至尊").forEach { t ->
                        FilterChip(selected = tier == t, onClick = { tier = t }, label = { Text(t) })
                    }
                }
                OutlinedTextField(value = skinTags, onValueChange = { skinTags = it }, label = { Text("肤质与护理诉求") })
                OutlinedTextField(
                    value = ptsStr,
                    onValueChange = { ptsStr = it.filter(Char::isDigit) },
                    label = { Text("开卡赠送积分") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name, code, tier, skinTags, ptsStr.toLongOrNull() ?: 500L) },
                enabled = name.isNotBlank()
            ) {
                Text("确认建档")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

@Composable
private fun EditMemberAdminDialog(
    member: MemberProfile,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String) -> Unit
) {
    var name by remember { mutableStateOf(member.memberName) }
    var tags by remember { mutableStateOf(member.skinAndCareTags) }
    var notes by remember { mutableStateOf(member.notes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("维护会员护理档案") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("会员姓名") }, singleLine = true)
                OutlinedTextField(value = tags, onValueChange = { tags = it }, label = { Text("肤质与项目偏好") })
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("顾问跟进备注") })
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(name, tags, notes) }, enabled = name.isNotBlank()) {
                Text("保存更新")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}
