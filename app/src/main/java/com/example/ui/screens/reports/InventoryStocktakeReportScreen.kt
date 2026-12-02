package com.example.ui.screens.reports

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.example.data.repository.AccountingEngine
import com.example.data.repository.ComprehensiveReportsBundle
import com.example.data.repository.InventoryItemValuationRow
import com.example.data.repository.ReportTone
import com.example.ui.components.GlassCard
import com.example.utils.ArabicFormatters

@Composable
fun InventoryStocktakeReportScreen(
    bundle: ComprehensiveReportsBundle,
    cur: String,
    canViewProfits: Boolean,
    canApproveStocktake: Boolean,
    canWrite: Boolean,
    onSubmitUnitStockCount: (
        productId: Long,
        countedUnitQty: Double,
        unitName: String,
        conversionFactor: Double,
        notes: String
    ) -> Unit,
    onApproveStockCount: (Long) -> Unit,
    onOpenDrillDown: (String) -> Unit
) {
    val inv = bundle.inventoryReport
    var searchQuery by remember { mutableStateOf("") }
    var filterMode by remember { mutableStateOf("الكل") }
    var selectedProductId by remember { mutableStateOf<Long?>(inv.items.firstOrNull()?.productId) }
    var selectedUnitName by remember { mutableStateOf("") }
    var selectedFactor by remember { mutableStateOf(1.0) }
    var countedQtyText by remember { mutableStateOf("") }
    var notesText by remember { mutableStateOf("") }

    val selectedItem: InventoryItemValuationRow? = remember(inv.items, selectedProductId) {
        inv.items.firstOrNull { it.productId == selectedProductId } ?: inv.items.firstOrNull()
    }

    val unitChoices: List<Pair<String, Double>> = remember(selectedItem) {
        if (selectedItem == null) emptyList()
        else buildList {
            add(selectedItem.baseUnit to 1.0)
            selectedItem.unitEquivalents.forEach { eq ->
                if (!eq.unitName.equals(selectedItem.baseUnit, ignoreCase = true)) {
                    add(eq.unitName to eq.conversionToBase)
                }
            }
        }
    }

    val effectiveUnitName = if (selectedUnitName.isNotBlank() && unitChoices.any { it.first == selectedUnitName }) {
        selectedUnitName
    } else {
        unitChoices.firstOrNull()?.first.orEmpty()
    }
    val effectiveFactor = unitChoices.firstOrNull { it.first == effectiveUnitName }?.second ?: 1.0

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ReportKpiTile(
            label = if (canViewProfits) "تقييم المخزون بالتكلفة المرجحة" else "عدد الأصناف والوحدات",
            value = if (canViewProfits) {
                ArabicFormatters.formatMoney(inv.totalValuationAtCost, cur)
            } else {
                "${inv.activeProductCount} صنف (${ArabicFormatters.formatNumber(inv.totalUnitsInStock)})"
            },
            hint = if (canViewProfits) {
                "الافتتاحي: ${ArabicFormatters.formatMoney(inv.openingInventoryCostValue, cur)}"
            } else {
                "نواقص: ${inv.lowStockCount} • منعدم: ${inv.outOfStockCount}"
            },
            tone = ReportTone.GOLD,
            testTag = "kpi_inventory_valuation",
            onClick = { onOpenDrillDown("INVENTORY_VALUATION") },
            modifier = Modifier.weight(1f)
        )
        ReportKpiTile(
            label = if (canViewProfits) "قيمة البيع المتوقعة" else "جلسات الجرد المعلقة",
            value = if (canViewProfits) {
                ArabicFormatters.formatMoney(inv.totalValuationAtRetail, cur)
            } else {
                "${inv.pendingStockCountSessions} جلسة"
            },
            hint = if (canViewProfits) {
                "ربح متوقع: ${ArabicFormatters.formatMoney(inv.totalPotentialProfit, cur)}"
            } else {
                "أصناف راكدة: ${inv.staleCount}"
            },
            tone = ReportTone.PROFIT,
            onClick = { onOpenDrillDown("INVENTORY_VALUATION") },
            modifier = Modifier.weight(1f)
        )
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ReportKpiTile(
            label = "تنبيهات النواقص / الراكد",
            value = "${inv.lowStockCount} نقص / ${inv.staleCount} راكد",
            hint = "أصناف نفذت: ${inv.outOfStockCount}",
            tone = if (inv.lowStockCount > 0) ReportTone.WARN else ReportTone.PROFIT,
            modifier = Modifier.weight(1f)
        )
        ReportKpiTile(
            label = "جرد فعلي بانتظار الاعتماد",
            value = "${inv.pendingStockCountSessions} جلسة",
            hint = "صافي فرق معلق: ${ArabicFormatters.formatMoney(inv.pendingVarianceNetValue, cur)}",
            tone = if (inv.pendingStockCountSessions > 0) ReportTone.WARN else ReportTone.NEUTRAL,
            modifier = Modifier.weight(1f)
        )
    }

    if (canWrite && selectedItem != null) {
        GlassCard(borderColor = ReportPalette.Gold.copy(alpha = 0.55f)) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "تسجيل الجرد الفعلي بالوحدات (قطعة / كرتون / دستة / متر)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = ReportPalette.GoldBright
                    )
                    Icon(Icons.Default.Inventory2, contentDescription = null, tint = ReportPalette.Gold)
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(inv.items.take(20), key = { it.productId }) { item ->
                        FilterChip(
                            selected = item.productId == selectedItem.productId,
                            onClick = {
                                selectedProductId = item.productId
                                selectedUnitName = item.baseUnit
                                selectedFactor = 1.0
                            },
                            label = { Text(item.name) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                Text(
                    "الصنف المختار: ${selectedItem.name} • الرصيد الدفتري: ${ArabicFormatters.formatNumber(selectedItem.currentQuantity)} ${selectedItem.baseUnit}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (unitChoices.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(unitChoices, key = { it.first }) { (uName, factor) ->
                            FilterChip(
                                selected = uName == effectiveUnitName,
                                onClick = {
                                    selectedUnitName = uName
                                    selectedFactor = factor
                                },
                                label = {
                                    Text(if (factor == 1.0) uName else "$uName (×${ArabicFormatters.formatNumber(factor)})")
                                },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = countedQtyText,
                        onValueChange = { countedQtyText = it },
                        label = { Text("الكمية الفعلية ($effectiveUnitName)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("stocktake_counted_input")
                    )
                    OutlinedTextField(
                        value = notesText,
                        onValueChange = { notesText = it },
                        label = { Text("ملاحظة الجرد") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                val parsedUnitQty = countedQtyText.trim().toDoubleOrNull()
                if (parsedUnitQty != null && parsedUnitQty >= 0.0) {
                    val baseCounted = AccountingEngine.roundQty(parsedUnitQty * effectiveFactor)
                    val varianceQty = AccountingEngine.roundQty(baseCounted - selectedItem.currentQuantity)
                    val varianceValue = AccountingEngine.roundMoney(varianceQty * selectedItem.weightedAverageCost)
                    val vLabel = when {
                        varianceQty < 0 -> "عجز ${ArabicFormatters.formatNumber(-varianceQty)} ${selectedItem.baseUnit}"
                        varianceQty > 0 -> "زيادة +${ArabicFormatters.formatNumber(varianceQty)} ${selectedItem.baseUnit}"
                        else -> "مطابق تماماً"
                    }
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = ReportPalette.CharcoalElevated,
                        border = BorderStroke(1.dp, ReportPalette.Gold.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "المعادل: ${ArabicFormatters.formatNumber(baseCounted)} ${selectedItem.baseUnit} • $vLabel",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = ReportPalette.GoldBright
                            )
                            if (canViewProfits) {
                                Text(
                                    ArabicFormatters.formatMoney(varianceValue, cur),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = toneColor(
                                        when {
                                            varianceQty < 0 -> ReportTone.LOSS
                                            varianceQty > 0 -> ReportTone.PROFIT
                                            else -> ReportTone.GOLD
                                        }
                                    )
                                )
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        val qty = countedQtyText.trim().toDoubleOrNull()
                        if (qty != null && qty >= 0.0) {
                            onSubmitUnitStockCount(
                                selectedItem.productId,
                                qty,
                                effectiveUnitName.ifBlank { selectedItem.baseUnit },
                                effectiveFactor,
                                notesText.trim().ifBlank { "جرد دوري شامل" }
                            )
                            countedQtyText = ""
                            notesText = ""
                        }
                    },
                    enabled = countedQtyText.trim().toDoubleOrNull()?.let { it >= 0.0 } == true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_submit_unit_stocktake"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ReportPalette.Gold,
                        contentColor = ReportPalette.CharcoalDeep
                    )
                ) {
                    Text("حفظ الجرد الفعلي (بانتظار اعتماد المدير)", fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }

    if (inv.stockCounts.isNotEmpty()) {
        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "جلسات الجرد الفعلي والفروقات (${inv.stockCounts.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                inv.stockCounts.take(25).forEach { sc ->
                    val isPending = sc.status == "PENDING"
                    val vTone = when {
                        sc.varianceQty < 0 -> ReportTone.LOSS
                        sc.varianceQty > 0 -> ReportTone.PROFIT
                        else -> ReportTone.GOLD
                    }
                    GlassCard(borderColor = toneColor(vTone).copy(alpha = 0.35f)) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(sc.productName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = if (isPending) ReportPalette.Amber.copy(alpha = 0.16f) else ReportPalette.Emerald.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        if (isPending) "بانتظار اعتماد المدير" else "معتمد ومُرحّل",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isPending) ReportPalette.Amber else ReportPalette.Emerald,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            Text(
                                "العدّ: ${ArabicFormatters.formatNumber(sc.countedUnitQty)} ${sc.unitName} = ${ArabicFormatters.formatNumber(sc.countedQty)} أساسي | الدفتري: ${ArabicFormatters.formatNumber(sc.systemQty)} | الفرق: ${ArabicFormatters.formatNumber(sc.varianceQty)}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "${ArabicFormatters.formatDateTime(sc.countedAtMs)} • ${sc.countedBy}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (canViewProfits) {
                                    Text(
                                        ArabicFormatters.formatMoney(sc.varianceValue, cur),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = toneColor(vTone)
                                    )
                                }
                            }
                            if (isPending) {
                                if (canApproveStocktake) {
                                    OutlinedButton(
                                        onClick = { onApproveStockCount(sc.id) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("btn_approve_stock_count_${sc.id}"),
                                        border = BorderStroke(1.dp, ReportPalette.Gold)
                                    ) {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("اعتماد التسوية وتحديث المخزون والقيد", fontWeight = FontWeight.Bold)
                                    }
                                } else {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(15.dp), tint = ReportPalette.Amber)
                                        Text(
                                            "اعتماد تسوية الجرد متاح للمالك/المدير فقط",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ReportPalette.Amber
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    OutlinedTextField(
        value = searchQuery,
        onValueChange = { searchQuery = it },
        label = { Text("بحث في جرد الأصناف (اسم / باركود / تصنيف)") },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )

    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("الكل", "نواقص", "راكد").forEach { mode ->
            item {
                FilterChip(
                    selected = filterMode == mode,
                    onClick = { filterMode = mode },
                    label = { Text(mode) },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
        }
    }

    val filteredItems = remember(inv.items, searchQuery, filterMode) {
        inv.items.filter { item ->
            val q = searchQuery.trim()
            val matchesQ = q.isBlank() ||
                item.name.contains(q, ignoreCase = true) ||
                item.category.contains(q, ignoreCase = true) ||
                item.barcode.contains(q, ignoreCase = true)
            val matchesFilter = when (filterMode) {
                "نواقص" -> item.isLowStock
                "راكد" -> item.isStale
                else -> true
            }
            matchesQ && matchesFilter
        }
    }

    GlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("تفاصيل أرصدة وتقييم الأصناف (${filteredItems.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            filteredItems.take(50).forEach { item ->
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                            Text(
                                "${item.category} • افتتاحي: ${ArabicFormatters.formatNumber(item.openingQuantity)} | حالي: ${ArabicFormatters.formatNumber(item.currentQuantity)} ${item.baseUnit}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (item.unitEquivalents.isNotEmpty()) {
                                val eqStr = item.unitEquivalents.joinToString(" | ") { eq ->
                                    "${ArabicFormatters.formatNumber(eq.qtyInUnit)} ${eq.unitName}"
                                }
                                Text(
                                    "بوحدات القياس: $eqStr",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ReportPalette.Gold
                                )
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            if (canViewProfits) {
                                Text(
                                    ArabicFormatters.formatMoney(item.totalCostValue, cur),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = ReportPalette.GoldBright
                                )
                                Text(
                                    "متوسط: ${ArabicFormatters.formatMoney(item.weightedAverageCost, cur)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                Text(
                                    ArabicFormatters.formatMoney(item.totalRetailValue, cur),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (item.isLowStock || item.isStale) {
                                Text(
                                    listOfNotNull(
                                        if (item.isLowStock) "نقص مخزون" else null,
                                        if (item.isStale) "راكد" else null
                                    ).joinToString(" • "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = toneColor(ReportTone.WARN)
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))
                }
            }
        }
    }
}
