package com.example.ui.admin

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.BeautyProduct
import com.example.data.InventoryUndoSnapshot
import com.example.ui.components.TagBadge

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminInventorySection(
    products: List<BeautyProduct>,
    undoStack: List<InventoryUndoSnapshot>,
    onDispatchRestock: (BeautyProduct, Long) -> Unit,
    onCancelRestockDispatch: (BeautyProduct) -> Unit,
    onConfirmArrival: (BeautyProduct, Long) -> Unit,
    onRecordShrinkage: (BeautyProduct, Long, String) -> Unit,
    onAdjustInventory: (BeautyProduct, Long, Long, Long, Boolean, String) -> Unit,
    onUndoLastAction: () -> Unit,
    onUndoSpecificAction: (InventoryUndoSnapshot) -> Unit,
    onClearUndoHistory: () -> Unit,
    onCreateProduct: (String, String, String, Long, Long, Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var showAddProductDialog by remember { mutableStateOf(false) }
    var adjustingProduct by remember { mutableStateOf<BeautyProduct?>(null) }
    var showFullUndoHistory by remember { mutableStateOf(false) }

    if (showAddProductDialog) {
        AddBeautyProductDialog(
            onDismiss = { showAddProductDialog = false },
            onConfirm = { name, cat, unit, stock, minT, price ->
                onCreateProduct(name, cat, unit, stock, minT, price)
                showAddProductDialog = false
            }
        )
    }

    adjustingProduct?.let { target ->
        AdjustInventoryDialog(
            product = target,
            onDismiss = { adjustingProduct = null },
            onConfirm = { newStock, newLoss, newMin, keepTransit, reason ->
                onAdjustInventory(target, newStock, newLoss, newMin, keepTransit, reason)
                adjustingProduct = null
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
                    Text("美容产品库存与物流损耗管控", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        text = "支持多步库存误操作一键回退、在途补货撤回与盘点纠错校准。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = { showAddProductDialog = true },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("admin_add_product_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("新商品")
                }
            }
        }

        // Prominent Multi-Step Undo & Rollback Center
        if (undoStack.isNotEmpty()) {
            item {
                val latest = undoStack.first()
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f)
                    ),
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("inventory_undo_center_card")
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.History,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "库存误操作回退中心（可回退 ${undoStack.size} 步）",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                            Button(
                                onClick = onUndoLastAction,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("undo_last_inventory_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Undo,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("回退上一步")
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "最近变动 [${latest.timeLabel}] ${latest.actionTitle}：${latest.detailSummary}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (undoStack.size > 1) {
                                TextButton(
                                    onClick = { showFullUndoHistory = !showFullUndoHistory },
                                    modifier = Modifier.testTag("toggle_undo_history_btn")
                                ) {
                                    Text(if (showFullUndoHistory) "收起历史操作栈" else "查看其余 ${undoStack.size - 1} 条可回退记录")
                                }
                            } else {
                                Spacer(Modifier.width(4.dp))
                            }
                            TextButton(
                                onClick = onClearUndoHistory,
                                modifier = Modifier.testTag("clear_undo_history_btn")
                            ) {
                                Text("清空回退记录", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }

                        if (showFullUndoHistory && undoStack.size > 1) {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                undoStack.drop(1).take(6).forEach { entry ->
                                    Surface(
                                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "[${entry.timeLabel}] ${entry.actionTitle}",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Text(
                                                    text = entry.detailSummary,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            OutlinedButton(
                                                onClick = { onUndoSpecificAction(entry) },
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("undo_history_${entry.undoId}")
                                            ) {
                                                Text("撤回此项")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        items(products, key = { it.id }) { prod ->
            val lowStock = prod.isLowStock()
            val highLoss = prod.isHighShrinkage()
            val productUndoEntry = remember(undoStack, prod.id) {
                undoStack.firstOrNull { it.productId == prod.id }
            }

            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_product_card_${prod.id}")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(prod.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.width(8.dp))
                                TagBadge(text = prod.category)
                            }
                            Text(
                                text = "编码：${prod.skuCode} · 门店：${prod.branchName} · 售价 ¥${prod.price}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TagBadge(
                            text = prod.logisticsLabel(),
                            containerColor = when {
                                lowStock -> MaterialTheme.colorScheme.errorContainer
                                prod.logisticsStatus == "IN_TRANSIT" -> MaterialTheme.colorScheme.secondaryContainer
                                else -> MaterialTheme.colorScheme.tertiaryContainer
                            },
                            contentColor = when {
                                lowStock -> MaterialTheme.colorScheme.onErrorContainer
                                prod.logisticsStatus == "IN_TRANSIT" -> MaterialTheme.colorScheme.onSecondaryContainer
                                else -> MaterialTheme.colorScheme.onTertiaryContainer
                            }
                        )
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "当前库存：${prod.stockCount} ${prod.unit}（预警线 ${prod.minAlertThreshold}${prod.unit}）",
                            style = MaterialTheme.typography.titleSmall,
                            color = if (lowStock) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "本月损耗：${prod.monthlyLossCount} ${prod.unit}",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (highLoss) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (lowStock || highLoss) {
                        Spacer(Modifier.height(8.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            val alertMsg = buildList {
                                if (lowStock) add("库存低于安全线，急需调拨补货")
                                if (highLoss) add("月度开封/破损损耗已达预警阈值(${prod.lossAlertThreshold}${prod.unit})，请核查领用台账")
                            }.joinToString("；")
                            Text(
                                text = "预警提醒：$alertMsg",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    if (prod.logisticsNote.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "物流与台账动态：${prod.logisticsNote}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Per-Product Instant Undo Strip when this product has a recent operation
                    if (productUndoEntry != null) {
                        Spacer(Modifier.height(8.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.48f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "上次操作：${productUndoEntry.actionTitle}（操作前库存 ${productUndoEntry.prevStockCount}${prod.unit}）",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = { onUndoSpecificAction(productUndoEntry) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("undo_product_${prod.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Undo,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("撤回误操作", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(
                            onClick = { adjustingProduct = prod },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("adjust_product_${prod.id}")
                        ) {
                            Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("盘点修正")
                        }

                        TextButton(
                            onClick = { onRecordShrinkage(prod, 1L, "院线护理损耗登记") },
                            enabled = prod.stockCount > 0L,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("shrinkage_btn_${prod.id}")
                        ) {
                            Text("登记损耗 -1", color = MaterialTheme.colorScheme.error)
                        }

                        if (prod.logisticsStatus == "IN_TRANSIT") {
                            OutlinedButton(
                                onClick = { onCancelRestockDispatch(prod) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("cancel_transit_${prod.id}")
                            ) {
                                Text("取消在途补货")
                            }
                            Button(
                                onClick = { onConfirmArrival(prod, 12L) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("confirm_arrival_${prod.id}")
                            ) {
                                Text("签收入库 +12${prod.unit}")
                            }
                        } else {
                            OutlinedButton(
                                onClick = { onDispatchRestock(prod, 12L) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("restock_dispatch_${prod.id}")
                            ) {
                                Icon(Icons.Default.LocalShipping, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("总仓物流补货")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdjustInventoryDialog(
    product: BeautyProduct,
    onDismiss: () -> Unit,
    onConfirm: (Long, Long, Long, Boolean, String) -> Unit
) {
    var stockStr by remember(product.id) { mutableStateOf(product.stockCount.toString()) }
    var lossStr by remember(product.id) { mutableStateOf(product.monthlyLossCount.toString()) }
    var minThresholdStr by remember(product.id) { mutableStateOf(product.minAlertThreshold.toString()) }
    var keepInTransit by remember(product.id) { mutableStateOf(product.logisticsStatus == "IN_TRANSIT") }
    var reasonNote by remember(product.id) { mutableStateOf("误操作纠错/门店实盘校准") }

    val parsedStock = stockStr.toLongOrNull() ?: 0L
    val parsedLoss = lossStr.toLongOrNull() ?: 0L

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("库存盘点与误操作修正：${product.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "可直接修正误登记的库存数量、扣减误点的本月损耗，或撤回在途补货状态。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Stock stepper + input
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = { stockStr = (parsedStock - 1L).coerceAtLeast(0L).toString() },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("dialog_stock_minus")
                    ) {
                        Icon(Icons.Default.Remove, contentDescription = "库存减1")
                    }
                    OutlinedTextField(
                        value = stockStr,
                        onValueChange = { stockStr = it.filter(Char::isDigit).take(6) },
                        label = { Text("当前实盘库存 (${product.unit})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dialog_stock_input")
                    )
                    IconButton(
                        onClick = { stockStr = (parsedStock + 1L).coerceAtMost(100_000L).toString() },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("dialog_stock_plus")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "库存加1")
                    }
                }

                // Monthly shrinkage stepper + input
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = { lossStr = (parsedLoss - 1L).coerceAtLeast(0L).toString() },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("dialog_loss_minus")
                    ) {
                        Icon(Icons.Default.Remove, contentDescription = "月损耗减1")
                    }
                    OutlinedTextField(
                        value = lossStr,
                        onValueChange = { lossStr = it.filter(Char::isDigit).take(5) },
                        label = { Text("本月累计损耗 (${product.unit})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dialog_loss_input")
                    )
                    IconButton(
                        onClick = { lossStr = (parsedLoss + 1L).coerceAtMost(10_000L).toString() },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("dialog_loss_plus")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "月损耗加1")
                    }
                }

                OutlinedTextField(
                    value = minThresholdStr,
                    onValueChange = { minThresholdStr = it.filter(Char::isDigit).take(5) },
                    label = { Text("安全库存预警线 (${product.unit})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("保留「物流调拨在途」状态", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = keepInTransit,
                        onCheckedChange = { keepInTransit = it },
                        modifier = Modifier.testTag("dialog_keep_transit_switch")
                    )
                }

                OutlinedTextField(
                    value = reasonNote,
                    onValueChange = { reasonNote = it },
                    label = { Text("修正原因说明") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_adjust_reason_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val safeStock = (stockStr.toLongOrNull() ?: product.stockCount).coerceIn(0L, 100_000L)
                    val safeLoss = (lossStr.toLongOrNull() ?: product.monthlyLossCount).coerceIn(0L, 10_000L)
                    val safeMin = (minThresholdStr.toLongOrNull() ?: product.minAlertThreshold).coerceIn(1L, 10_000L)
                    onConfirm(safeStock, safeLoss, safeMin, keepInTransit, reasonNote)
                },
                modifier = Modifier.testTag("dialog_confirm_adjust_btn")
            ) {
                Text("保存修正")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

@Composable
private fun AddBeautyProductDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, String, String, Long, Long, Long) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("院线面膜") }
    var unit by remember { mutableStateOf("盒") }
    var stockStr by remember { mutableStateOf("20") }
    var minStr by remember { mutableStateOf("10") }
    var priceStr by remember { mutableStateOf("198") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("录入美容产品与预警阈值") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("产品名称（如：胶原蛋白冻干面膜）") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("品类") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = unit, onValueChange = { unit = it }, label = { Text("单位") }, modifier = Modifier.weight(1f), singleLine = true)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = stockStr,
                        onValueChange = { stockStr = it.filter(Char::isDigit) },
                        label = { Text("初始库存") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = minStr,
                        onValueChange = { minStr = it.filter(Char::isDigit) },
                        label = { Text("预警线") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                }
                OutlinedTextField(
                    value = priceStr,
                    onValueChange = { priceStr = it.filter(Char::isDigit) },
                    label = { Text("零售/核算单价(¥)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        name,
                        category,
                        unit,
                        stockStr.toLongOrNull() ?: 20L,
                        minStr.toLongOrNull() ?: 10L,
                        priceStr.toLongOrNull() ?: 198L
                    )
                },
                enabled = name.isNotBlank()
            ) {
                Text("保存入库")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}
