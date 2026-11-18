package com.example.ui.admin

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.HomeWork
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.BeautyDevice
import com.example.data.DeviceScheduleLog
import com.example.data.SALON_BRANCHES
import com.example.ui.components.TagBadge

@Composable
fun AdminDevicesSection(
    devices: List<BeautyDevice>,
    logs: List<DeviceScheduleLog>,
    onDispatchDevice: (BeautyDevice, String, String) -> Unit,
    onCompleteMaintenance: (BeautyDevice, String) -> Unit,
    onToggleShared: (BeautyDevice) -> Unit,
    modifier: Modifier = Modifier
) {
    var dispatchingDevice by remember { mutableStateOf<BeautyDevice?>(null) }

    dispatchingDevice?.let { target ->
        DispatchSharedDeviceDialog(
            device = target,
            onDismiss = { dispatchingDevice = null },
            onConfirm = { branch, note ->
                onDispatchDevice(target, branch, note)
                dispatchingDevice = null
            }
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("跨机构设备共享与维保调度中心", style = MaterialTheme.typography.headlineSmall)
            Text(
                text = "整合各门店高价值美容仪器共享池，与在线预约排期自动同步，并提供定期保养工时预警。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        items(devices, key = { it.id }) { dev ->
            val progress = (dev.usageHours.toFloat() / dev.maintenanceCycleHours.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
            val needsMaint = dev.needsMaintenanceSoon()
            val isCrossBranch = dev.currentBranch != dev.homeBranch

            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_device_card_${dev.id}")
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(dev.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.width(8.dp))
                                TagBadge(text = dev.modelCode)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "所属门店：${dev.homeBranch} | 当前驻店：${dev.currentBranch}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isCrossBranch) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (isCrossBranch) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                        TagBadge(
                            text = dev.statusLabel(),
                            containerColor = when (dev.status) {
                                "AVAILABLE" -> MaterialTheme.colorScheme.tertiaryContainer
                                "RESERVED", "SHARED_OUT" -> MaterialTheme.colorScheme.secondaryContainer
                                else -> MaterialTheme.colorScheme.errorContainer
                            },
                            contentColor = when (dev.status) {
                                "AVAILABLE" -> MaterialTheme.colorScheme.onTertiaryContainer
                                "RESERVED", "SHARED_OUT" -> MaterialTheme.colorScheme.onSecondaryContainer
                                else -> MaterialTheme.colorScheme.onErrorContainer
                            }
                        )
                    }

                    if (dev.currentBookingInfo.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "排期/调拨动态：${dev.currentBookingInfo}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "本周期累计工时：${dev.usageHours}h / ${dev.maintenanceCycleHours}h",
                            style = MaterialTheme.typography.labelMedium
                        )
                        Text(
                            text = "计划定检日：${dev.nextMaintenanceDate}",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (needsMaint) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { progress },
                        color = if (needsMaint) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )

                    if (needsMaint) {
                        Spacer(Modifier.height(8.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.ReportProblem, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "定期保养预警：即将达到维保工时上限，请安排探头校准与无菌保养！",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    } else if (dev.lastMaintenanceNote.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "维保记录：${dev.lastMaintenanceNote}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("开放跨店共享", style = MaterialTheme.typography.labelLarge)
                            Spacer(Modifier.width(8.dp))
                            Switch(
                                checked = dev.sharedEnabled,
                                onCheckedChange = { onToggleShared(dev) },
                                modifier = Modifier.testTag("toggle_share_${dev.id}")
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (isCrossBranch) {
                                OutlinedButton(
                                    onClick = {
                                        onDispatchDevice(dev, dev.homeBranch, "跨店支援结束，归还所属门店 ${dev.homeBranch}")
                                    },
                                    modifier = Modifier.testTag("return_home_${dev.id}")
                                ) {
                                    Icon(Icons.Default.HomeWork, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("归还本院")
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { dispatchingDevice = dev },
                                    enabled = dev.sharedEnabled,
                                    modifier = Modifier.testTag("dispatch_device_${dev.id}")
                                ) {
                                    Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("跨店调拨")
                                }
                            }

                            Button(
                                onClick = {
                                    onCompleteMaintenance(dev, "已完成能量输出校准、滤芯更换与深度消毒")
                                },
                                modifier = Modifier.testTag("maintain_device_${dev.id}")
                            ) {
                                Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("完成保养")
                            }
                        }
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(4.dp))
            Text("设备预约同步与跨店调拨追踪记录", style = MaterialTheme.typography.titleMedium)
        }

        items(logs.take(10), key = { it.id }) { log ->
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(log.deviceName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        TagBadge(text = log.actionLabel())
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${log.fromBranch} → ${log.toBranch}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = log.operatorNote,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DispatchSharedDeviceDialog(
    device: BeautyDevice,
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit
) {
    val candidateBranches = remember(device.currentBranch) {
        SALON_BRANCHES.filter { it != device.currentBranch }.ifEmpty { SALON_BRANCHES }
    }
    var targetBranch by remember { mutableStateOf(candidateBranches.first()) }
    var note by remember { mutableStateOf("跨店共享支援周末高峰预约排期") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("跨店共享调度：${device.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("当前驻店：${device.currentBranch}", style = MaterialTheme.typography.bodyMedium)
                Text("选择调入目标机构门店：", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    candidateBranches.forEach { branch ->
                        FilterChip(
                            selected = targetBranch == branch,
                            onClick = { targetBranch = branch },
                            label = { Text(branch) }
                        )
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("调拨事由与预约批次备注") }
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(targetBranch, note) }) {
                Text("确认调拨并发车")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}
