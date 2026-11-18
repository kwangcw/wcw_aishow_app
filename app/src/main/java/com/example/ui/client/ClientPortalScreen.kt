package com.example.ui.client

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.DevicesOther
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.Appointment
import com.example.data.BeautyDevice
import com.example.data.BeautyProduct
import com.example.data.Esthetician
import com.example.data.MemberProfile
import com.example.data.SALON_BRANCHES
import com.example.data.ServiceItem
import com.example.data.TimeScheduleUtils
import com.example.ui.SalonViewModel
import com.example.ui.components.EstheticianAvatar
import com.example.ui.components.TagBadge
import kotlinx.coroutines.delay

@Composable
fun ClientPortalContent(
    tabIndex: Int,
    onSelectTab: (Int) -> Unit,
    services: List<ServiceItem>,
    estheticians: List<Esthetician>,
    devices: List<BeautyDevice>,
    products: List<BeautyProduct>,
    members: List<MemberProfile>,
    appointments: List<Appointment>,
    preselectedServiceId: String?,
    preselectedEstheticianId: String?,
    viewModel: SalonViewModel,
    modifier: Modifier = Modifier
) {
    if (tabIndex != 0) {
        BackHandler { onSelectTab(0) }
    }

    val nowMillis by produceState(initialValue = System.currentTimeMillis()) {
        while (true) {
            delay(20_000L)
            value = System.currentTimeMillis()
        }
    }

    val selfMember = remember(members) {
        members.firstOrNull { it.selfProfile } ?: members.firstOrNull()
    }

    when (tabIndex) {
        0 -> ClientBookingSection(
            selfMember = selfMember,
            services = services,
            estheticians = estheticians,
            devices = devices,
            products = products,
            appointments = appointments,
            nowMillis = nowMillis,
            preselectedServiceId = preselectedServiceId,
            preselectedEstheticianId = preselectedEstheticianId,
            onBook = { member, srv, est, branch, date, slot, usePts, note, dev ->
                viewModel.submitClientBooking(member, srv, est, branch, date, slot, usePts, note, dev)
            },
            modifier = modifier
        )
        1 -> ClientEstheticiansSection(
            estheticians = estheticians,
            nowMillis = nowMillis,
            onChooseEsthetician = { estId -> viewModel.jumpToBookingWithEsthetician(estId) },
            modifier = modifier
        )
        else -> ClientMemberSection(
            selfMember = selfMember,
            products = products,
            estheticians = estheticians,
            appointments = remember(appointments, selfMember, nowMillis) {
                appointments
                    .filter { selfMember == null || it.memberId == selfMember.id }
                    .sortedWith(
                        compareByDescending<Appointment> {
                            it.status in listOf("PENDING", "CONFIRMED") && TimeScheduleUtils.isAppointmentUpcoming(it, nowMillis)
                        }.thenByDescending { it.appointmentDate + " " + it.timeSlot }
                    )
            },
            onSaveDossier = { id, name, tags, notes ->
                viewModel.saveMemberProfile(id, name, tags, notes)
            },
            onRedeemProduct = { mem, prod -> viewModel.redeemProduct(mem, prod) },
            onCancelAppointment = { appt ->
                val dev = devices.firstOrNull { it.id == appt.linkedDeviceKey }
                viewModel.cancelAppointment(appt, selfMember, dev)
            },
            onRateAppointment = { appt, stars ->
                val est = estheticians.firstOrNull { it.id == appt.estheticianId }
                viewModel.rateAppointment(appt, stars, est)
            },
            modifier = modifier
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ClientBookingSection(
    selfMember: MemberProfile?,
    services: List<ServiceItem>,
    estheticians: List<Esthetician>,
    devices: List<BeautyDevice>,
    products: List<BeautyProduct>,
    appointments: List<Appointment>,
    nowMillis: Long,
    preselectedServiceId: String?,
    preselectedEstheticianId: String?,
    onBook: (
        MemberProfile, ServiceItem, Esthetician, String, String, String, Boolean, String, BeautyDevice?
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeServices = remember(services) { services.filter { it.activeStatus } }
    val activeEstheticians = remember(estheticians) { estheticians.filter { it.activeStatus } }

    var selectedBranch by rememberSaveable { mutableStateOf(SALON_BRANCHES.first()) }
    var selectedServiceId by rememberSaveable { mutableStateOf("") }
    var selectedEstheticianId by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(preselectedServiceId, activeServices) {
        if (!preselectedServiceId.isNullOrBlank() && activeServices.any { it.id == preselectedServiceId }) {
            selectedServiceId = preselectedServiceId
        } else if (selectedServiceId.isBlank() && activeServices.isNotEmpty()) {
            selectedServiceId = activeServices.first().id
        }
    }

    LaunchedEffect(preselectedEstheticianId, activeEstheticians) {
        if (!preselectedEstheticianId.isNullOrBlank() && activeEstheticians.any { it.id == preselectedEstheticianId }) {
            selectedEstheticianId = preselectedEstheticianId
        } else if (selectedEstheticianId.isBlank() && activeEstheticians.isNotEmpty()) {
            selectedEstheticianId = activeEstheticians.first().id
        }
    }

    val selectedService = activeServices.firstOrNull { it.id == selectedServiceId } ?: activeServices.firstOrNull()
    val selectedEsthetician = activeEstheticians.firstOrNull { it.id == selectedEstheticianId } ?: activeEstheticians.firstOrNull()

    val rawServiceSlots = remember(selectedService) {
        selectedService?.scheduleSlots?.ifEmpty { listOf("10:00", "14:00", "16:30", "19:00") }
            ?: listOf("10:00", "14:00", "16:30", "19:00")
    }

    // Strictly build dates that still have future slots after nowMillis (past dates & expired today excluded)
    val bookableDates = remember(rawServiceSlots, nowMillis) {
        TimeScheduleUtils.buildBookableDates(rawServiceSlots, nowMillis, daysCount = 6)
    }

    var selectedDate by rememberSaveable { mutableStateOf(bookableDates.first()) }
    val effectiveDate = if (selectedDate in bookableDates) selectedDate else bookableDates.first()

    LaunchedEffect(bookableDates, selectedDate) {
        if (selectedDate !in bookableDates) {
            selectedDate = bookableDates.first()
        }
    }

    // Strictly filter out any time slot at or before current salon time
    val futureSlotsForDate = remember(effectiveDate, rawServiceSlots, nowMillis) {
        TimeScheduleUtils.filterFutureSlotsForDate(effectiveDate, rawServiceSlots, nowMillis)
    }

    val linkedDevice = remember(selectedService, devices) {
        selectedService?.requiredDeviceKey?.takeIf { it.isNotBlank() }?.let { key ->
            devices.firstOrNull { it.id == key }
        }
    }
    val linkedProduct = remember(selectedService, products) {
        selectedService?.requiredProductKey?.takeIf { it.isNotBlank() }?.let { key ->
            products.firstOrNull { it.id == key }
        }
    }

    // Check already booked slots for the selected esthetician or shared device on effectiveDate
    val occupiedSlots = remember(appointments, effectiveDate, selectedEsthetician?.id, linkedDevice?.id) {
        appointments
            .filter { appt ->
                appt.status in listOf("PENDING", "CONFIRMED") &&
                    appt.appointmentDate == effectiveDate &&
                    (appt.estheticianId == selectedEsthetician?.id ||
                        (linkedDevice != null && appt.linkedDeviceKey == linkedDevice.id))
            }
            .map { it.timeSlot }
            .toSet()
    }

    val selectableFutureSlots = remember(futureSlotsForDate, occupiedSlots) {
        futureSlotsForDate.filterNot { it in occupiedSlots }
    }

    var selectedSlot by rememberSaveable { mutableStateOf("") }
    val effectiveSlot = selectedSlot.takeIf { it in selectableFutureSlots }
        ?: selectableFutureSlots.firstOrNull()
        ?: ""

    LaunchedEffect(selectableFutureSlots, selectedSlot) {
        if (selectedSlot != effectiveSlot) {
            selectedSlot = effectiveSlot
        }
    }

    var usePointsDiscount by rememberSaveable { mutableStateOf(false) }
    var careNote by rememberSaveable { mutableStateOf("") }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Luxury Welcome Banner
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(modifier = Modifier.height(155.dp)) {
                    Image(
                        painter = painterResource(id = R.drawable.img_hero_salon),
                        contentDescription = stringResource(R.string.hero_banner_desc),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(Color(0xD92B0F17), Color(0x552B0F17))
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(18.dp)
                    ) {
                        if (selfMember != null) {
                            TagBadge(
                                text = "${selfMember.tierName} · 可用 ${selfMember.pointsBalance} 积分",
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Spacer(Modifier.height(8.dp))
                        }
                        Text(
                            text = "在线奢护排课 · 设备库存全联动",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "预约自动锁定跨店共享仪器与院线正品耗材，完单即享等额积分回馈。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.88f)
                        )
                    }
                }
            }
        }

        // Step 1: Select Store Branch
        item {
            Column {
                Text(
                    text = "1. 选择到店机构门店（支持跨店仪器共享调入）",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SALON_BRANCHES.forEach { branch ->
                        FilterChip(
                            selected = selectedBranch == branch,
                            onClick = { selectedBranch = branch },
                            label = { Text(branch) },
                            modifier = Modifier.testTag("branch_chip_$branch")
                        )
                    }
                }
            }
        }

        // Step 2: Select Beauty Service Course
        item {
            Text(
                text = "2. 选择美容项目（实时查看设备与耗材排期状态）",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        items(activeServices, key = { it.id }) { srv ->
            val isSelected = selectedService?.id == srv.id
            val srvDevice = devices.firstOrNull { it.id == srv.requiredDeviceKey }
            val srvProduct = products.firstOrNull { it.id == srv.requiredProductKey }

            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.surface
                    }
                ),
                border = BorderStroke(
                    width = if (isSelected) 2.dp else 1.dp,
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { selectedServiceId = srv.id }
                    .testTag("service_card_${srv.id}")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = srv.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.width(8.dp))
                            TagBadge(text = srv.category)
                        }
                        Text(
                            text = "¥${srv.price}",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = srv.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TagBadge(
                            text = "${srv.durationMinutes} 分钟 · 赠 ${srv.pointsReward} 积分",
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        if (srvDevice != null) {
                            val crossShareNeeded = srvDevice.currentBranch != selectedBranch
                            TagBadge(
                                text = if (srvDevice.status == "MAINTENANCE") {
                                    "设备维保中：${srvDevice.name}"
                                } else if (crossShareNeeded) {
                                    "跨店共享可调入：${srvDevice.name}"
                                } else {
                                    "驻店仪器就绪：${srvDevice.name}"
                                },
                                containerColor = if (srvDevice.status == "MAINTENANCE") {
                                    MaterialTheme.colorScheme.errorContainer
                                } else {
                                    MaterialTheme.colorScheme.tertiaryContainer
                                },
                                contentColor = if (srvDevice.status == "MAINTENANCE") {
                                    MaterialTheme.colorScheme.onErrorContainer
                                } else {
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                }
                            )
                        }
                        if (srvProduct != null) {
                            TagBadge(
                                text = "配套耗材：${srvProduct.name}（余${srvProduct.stockCount}${srvProduct.unit}）",
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Step 3: Choose Esthetician (小娟 / 新新)
        item {
            Column {
                Text(
                    text = "3. 选择主理美容师",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    activeEstheticians.forEach { est ->
                        val chosen = selectedEsthetician?.id == est.id
                        val matchesSpecialty = selectedService != null && est.specialties.any {
                            it.contains(selectedService.name) || selectedService.name.contains(it)
                        }
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (chosen) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                } else {
                                    MaterialTheme.colorScheme.surface
                                }
                            ),
                            border = BorderStroke(
                                width = if (chosen) 2.dp else 1.dp,
                                color = if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedEstheticianId = est.id }
                                .testTag("esthetician_select_${est.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                EstheticianAvatar(avatarKey = est.avatarKey, name = est.name, size = 58.dp)
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = est.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Icon(
                                            imageVector = Icons.Default.Star,
                                            contentDescription = null,
                                            tint = Color(0xFFD99B26),
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "${est.formattedRating()} (${est.reviewCount}评)",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        if (matchesSpecialty) {
                                            Spacer(Modifier.width(6.dp))
                                            TagBadge(
                                                text = "擅长推荐",
                                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${est.title} · ${est.yearsExperience}年资历",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "擅长：${est.specialties.joinToString(" / ")}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Step 4: Date, Time Slot, Points Discount & Submit
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("4. 选择排期时段与会员积分权益", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "门店当前时间：${TimeScheduleUtils.currentDateTimeLabel(nowMillis)}（已自动屏蔽当前时间以前的日期与时段）",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )

                    Spacer(Modifier.height(12.dp))
                    Text("预约日期（仅开放未来可约日）", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        bookableDates.forEach { d ->
                            FilterChip(
                                selected = effectiveDate == d,
                                onClick = { selectedDate = d },
                                label = { Text(TimeScheduleUtils.formatDateChipLabel(d, nowMillis)) },
                                modifier = Modifier.testTag("date_chip_$d")
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Text("可选排课时段（仅显示未过时可约时段）", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    if (futureSlotsForDate.isEmpty()) {
                        Text(
                            text = "该日期已无可约时段，请选择后续日期。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            futureSlotsForDate.forEach { slot ->
                                val isBooked = slot in occupiedSlots
                                FilterChip(
                                    selected = !isBooked && effectiveSlot == slot,
                                    onClick = { if (!isBooked) selectedSlot = slot },
                                    enabled = !isBooked,
                                    label = { Text(if (isBooked) "$slot (已约)" else slot) },
                                    leadingIcon = {
                                        Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                                    },
                                    modifier = Modifier.testTag("slot_chip_$slot")
                                )
                            }
                        }
                    }

                    if (selfMember != null && selfMember.pointsBalance >= 300L) {
                        Spacer(Modifier.height(12.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "使用 300 会员积分抵扣 ¥30",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = "当前可用积分：${selfMember.pointsBalance} 分",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = usePointsDiscount,
                                    onCheckedChange = { usePointsDiscount = it },
                                    modifier = Modifier.testTag("points_discount_switch")
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = careNote,
                        onValueChange = { careNote = it },
                        label = { Text("护理偏好备注（如力度、肤质重点、茶饮偏好）") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("booking_note_input")
                    )

                    if (linkedDevice != null || linkedProduct != null) {
                        Spacer(Modifier.height(12.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "系统全流程自动联动预览：",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                                if (linkedDevice != null) {
                                    Text(
                                        text = "• 美容设备：预约后自动同步锁定「${linkedDevice.name}」" +
                                            if (linkedDevice.currentBranch != selectedBranch) "（触发从 ${linkedDevice.currentBranch} 跨店共享调度）" else "",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                                if (linkedProduct != null) {
                                    Text(
                                        text = "• 护理产品：核销时自动扣减「${linkedProduct.name}」1${linkedProduct.unit}",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                    val basePrice = selectedService?.price ?: 0L
                    val finalPrice = if (usePointsDiscount && (selfMember?.pointsBalance ?: 0L) >= 300L) {
                        (basePrice - 30L).coerceAtLeast(1L)
                    } else {
                        basePrice
                    }

                    Button(
                        onClick = {
                            if (selfMember != null && selectedService != null && selectedEsthetician != null && effectiveSlot.isNotBlank()) {
                                onBook(
                                    selfMember,
                                    selectedService,
                                    selectedEsthetician,
                                    selectedBranch,
                                    effectiveDate,
                                    effectiveSlot,
                                    usePointsDiscount,
                                    careNote,
                                    linkedDevice
                                )
                                careNote = ""
                            }
                        },
                        enabled = selfMember != null && selectedService != null && selectedEsthetician != null && effectiveSlot.isNotBlank(),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("submit_booking_button")
                    ) {
                        Text(
                            text = if (effectiveSlot.isBlank()) {
                                "该日时段已约满，请切换其他日期"
                            } else {
                                "确认在线预约 · 预计实付 ¥$finalPrice（赠 ${selectedService?.pointsReward ?: 0} 积分）"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ClientEstheticiansSection(
    estheticians: List<Esthetician>,
    nowMillis: Long,
    onChooseEsthetician: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val todayStr = remember(nowMillis) { TimeScheduleUtils.todayDateString(nowMillis) }
    val tomorrowStr = remember(nowMillis) { TimeScheduleUtils.tomorrowDateString(nowMillis) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = "爱秀明星美容师团队",
                style = MaterialTheme.typography.headlineSmall
            )
            Text(
                text = "支持查看美容师个人评分、资深履历与擅长领域，一键指定预约。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        items(estheticians, key = { it.id }) { est ->
            val todayFutureSlots = remember(est.availableSlots, todayStr, nowMillis) {
                TimeScheduleUtils.filterFutureSlotsForDate(todayStr, est.availableSlots, nowMillis)
            }
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("esthetician_profile_card_${est.id}")
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        EstheticianAvatar(avatarKey = est.avatarKey, name = est.name, size = 76.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = est.name,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.width(8.dp))
                                TagBadge(text = "${est.yearsExperience}年经验")
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = est.title,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "常驻门店：${est.branchName}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                repeat(5) {
                                    Icon(
                                        imageVector = Icons.Default.Star,
                                        contentDescription = null,
                                        tint = Color(0xFFD99B26),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "${est.formattedRating()} 分",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = "累计服务好评 ${est.reviewCount} 次",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = est.bio,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "擅长领域：",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        est.specialties.forEach { sp ->
                            TagBadge(text = sp)
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = if (todayFutureSlots.isNotEmpty()) {
                            "今日(${todayStr.substring(5)})剩余可约：${todayFutureSlots.joinToString(" · ")}"
                        } else {
                            "今日时段已结束 · 明日(${tomorrowStr.substring(5)})可约：${est.availableSlots.joinToString(" · ")}"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )

                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = { onChooseEsthetician(est.id) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("book_with_${est.id}")
                    ) {
                        Text("预约 ${est.name} 老师护理")
                    }
                }
            }
        }
    }
}

@Composable
private fun ClientMemberSection(
    selfMember: MemberProfile?,
    products: List<BeautyProduct>,
    estheticians: List<Esthetician>,
    appointments: List<Appointment>,
    onSaveDossier: (String, String, String, String) -> Unit,
    onRedeemProduct: (MemberProfile, BeautyProduct) -> Unit,
    onCancelAppointment: (Appointment) -> Unit,
    onRateAppointment: (Appointment, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var showEditDialog by remember { mutableStateOf(false) }

    if (showEditDialog && selfMember != null) {
        EditSelfProfileDialog(
            member = selfMember,
            onDismiss = { showEditDialog = false },
            onConfirm = { name, tags, notes ->
                onSaveDossier(selfMember.id, name, tags, notes)
                showEditDialog = false
            }
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // VIP Member Card
        if (selfMember != null) {
            item {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        MaterialTheme.colorScheme.primary,
                                        Color(0xFF6B2436)
                                    )
                                )
                            )
                            .padding(20.dp)
                    ) {
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "${selfMember.memberName} · ${selfMember.tierName}",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "会员卡号：${selfMember.phoneMasked}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White.copy(alpha = 0.85f)
                                    )
                                }
                                IconButton(
                                    onClick = { showEditDialog = true },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("edit_self_dossier_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = "编辑我的护理档案",
                                        tint = Color.White
                                    )
                                }
                            }

                            Spacer(Modifier.height(16.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                VipStatItem("可用积分", "${selfMember.pointsBalance}")
                                VipStatItem("累计消费", "¥${selfMember.totalSpent}")
                                VipStatItem("到店护理", "${selfMember.visitCount} 次")
                            }

                            Spacer(Modifier.height(14.dp))
                            Surface(
                                color = Color.White.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = "肤质与偏好档案：${selfMember.skinAndCareTags.ifBlank { "尚未填写" }}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color.White
                                    )
                                    if (selfMember.notes.isNotBlank()) {
                                        Text(
                                            text = "护理备注：${selfMember.notes}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White.copy(alpha = 0.85f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Points Reward Mall (积分兑换面膜/爽肤水，与后台库存实时联动)
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.CardGiftcard, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text("会员积分奖励兑换（与门店库存实时联动）", style = MaterialTheme.typography.titleMedium)
                }
            }

            items(products, key = { "redeem_${it.id}" }) { prod ->
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(prod.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.width(6.dp))
                                TagBadge(text = prod.category)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "门店在库：${prod.stockCount}${prod.unit} · 专柜价 ¥${prod.price}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = { onRedeemProduct(selfMember, prod) },
                            enabled = selfMember.pointsBalance >= prod.redeemPoints && prod.stockCount > 0L,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("redeem_product_${prod.id}")
                        ) {
                            Text("${prod.redeemPoints} 积分兑")
                        }
                    }
                }
            }
        }

        // Appointment & Consumption History
        item {
            Spacer(Modifier.height(4.dp))
            Text("我的预约排期与消费记录", style = MaterialTheme.typography.titleMedium)
        }

        if (appointments.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "暂无预约记录，快去「在线预约」选择心仪项目与美容师吧！",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(20.dp)
                    )
                }
            }
        } else {
            items(appointments, key = { it.id }) { appt ->
                ClientAppointmentCard(
                    appointment = appt,
                    onCancel = { onCancelAppointment(appt) },
                    onRate = { stars -> onRateAppointment(appt, stars) }
                )
            }
        }
    }
}

@Composable
private fun VipStatItem(label: String, value: String) {
    Column {
        Text(text = value, style = MaterialTheme.typography.headlineSmall, color = Color.White, fontWeight = FontWeight.Bold)
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.85f))
    }
}

@Composable
private fun ClientAppointmentCard(
    appointment: Appointment,
    onCancel: () -> Unit,
    onRate: (Int) -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("client_appt_card_${appointment.id}")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${appointment.serviceName} · ${appointment.estheticianName}老师",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                TagBadge(
                    text = appointment.statusLabel(),
                    containerColor = when (appointment.status) {
                        "COMPLETED" -> MaterialTheme.colorScheme.tertiaryContainer
                        "CANCELLED" -> MaterialTheme.colorScheme.surfaceVariant
                        else -> MaterialTheme.colorScheme.primaryContainer
                    },
                    contentColor = when (appointment.status) {
                        "COMPLETED" -> MaterialTheme.colorScheme.onTertiaryContainer
                        "CANCELLED" -> MaterialTheme.colorScheme.onSurfaceVariant
                        else -> MaterialTheme.colorScheme.onPrimaryContainer
                    }
                )
            }

            Spacer(Modifier.height(6.dp))
            Text(
                text = "${appointment.branchName} | ${appointment.appointmentDate} ${appointment.timeSlot}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "实付消费：¥${appointment.pricePaid} · 积分奖励 +${appointment.pointsEarned}" +
                    if (appointment.pointsUsed > 0) "（已用${appointment.pointsUsed}积分抵扣）" else "",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )

            if (appointment.linkedDeviceName.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.DevicesOther, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.secondary)
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "同步设备：${appointment.linkedDeviceName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }

            if (appointment.status in listOf("PENDING", "CONFIRMED")) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "提示：切换顶部「管理端」可确认排期或完成核销",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = onCancel,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("cancel_appt_${appointment.id}")
                    ) {
                        Text("取消预约", color = MaterialTheme.colorScheme.error)
                    }
                }
            }

            if (appointment.status == "COMPLETED") {
                HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
                if (appointment.userRating == 0L) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "为 ${appointment.estheticianName} 老师评分：",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Row {
                            (1..5).forEach { star ->
                                IconButton(
                                    onClick = { onRate(star) },
                                    modifier = Modifier
                                        .size(40.dp)
                                        .testTag("rate_star_${appointment.id}_$star")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.StarOutline,
                                        contentDescription = "评 $star 星",
                                        tint = Color(0xFFD99B26)
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("我的服务评价：", style = MaterialTheme.typography.labelMedium)
                        repeat(appointment.userRating.toInt()) {
                            Icon(
                                imageVector = Icons.Default.Star,
                                contentDescription = null,
                                tint = Color(0xFFD99B26),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditSelfProfileDialog(
    member: MemberProfile,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String) -> Unit
) {
    var name by remember { mutableStateOf(member.memberName) }
    var skinTags by remember { mutableStateOf(member.skinAndCareTags) }
    var notes by remember { mutableStateOf(member.notes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("编辑我的会员档案") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("会员称呼") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = skinTags,
                    onValueChange = { skinTags = it },
                    label = { Text("肤质与项目偏好标签") }
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("专属护理备注") }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name, skinTags, notes) },
                enabled = name.isNotBlank()
            ) {
                Text("保存同步")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}
