package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AssignmentReturn
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.InvoiceStatus
import com.example.data.local.InvoiceType
import com.example.data.local.InvoiceWithItems
import com.example.data.local.ReturnType
import com.example.ui.MamoMainUiState
import com.example.ui.MamoViewModel
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.GlassCard
import com.example.ui.components.InvoiceReturnDialog
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalMamoColors
import com.example.utils.ArabicFormatters

@Composable
fun InvoicesHubScreen(
    state: MamoMainUiState,
    viewModel: MamoViewModel,
    initialTab: Int = 0,
    openSaleCreatorInitially: Boolean = false,
    onSaleCreatorHandled: () -> Unit = {},
    openPurchaseCreatorInitially: Boolean = false,
    onPurchaseCreatorHandled: () -> Unit = {}
) {
    var selectedTab by remember { mutableIntStateOf(initialTab.coerceIn(0, 2)) }

    LaunchedEffect(initialTab) {
        selectedTab = initialTab.coerceIn(0, 2)
    }

    LaunchedEffect(selectedTab) {
        val tabLabel = when (selectedTab) {
            0 -> "فواتير البيع"
            1 -> "فواتير الشراء"
            else -> "فواتير مرتجعة"
        }
        viewModel.updateVoiceScreenContext(
            section = ErpSection.INVOICES_HUB,
            subTabLabel = tabLabel
        )
    }

    LaunchedEffect(Unit) {
        viewModel.voiceScreenCommandEvents.collect { evt ->
            if (evt.targetSection == ErpSection.INVOICES_HUB) {
                evt.subTabIndex?.let { selectedTab = it.coerceIn(0, 2) }
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(
            selectedTabIndex = selectedTab,
            modifier = Modifier.testTag("invoices_hub_tab_row")
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("فواتير البيع") },
                modifier = Modifier.testTag("invoices_tab_sales")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("فواتير الشراء") },
                modifier = Modifier.testTag("invoices_tab_purchases")
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = { Text("فواتير مرتجعة") },
                modifier = Modifier.testTag("invoices_tab_returns")
            )
        }

        when (selectedTab) {
            0 -> SalesScreen(
                state = state,
                viewModel = viewModel,
                openCreatorInitially = openSaleCreatorInitially,
                onCreatorHandled = onSaleCreatorHandled
            )
            1 -> PurchasesScreen(
                state = state,
                viewModel = viewModel,
                openCreatorInitially = openPurchaseCreatorInitially,
                onCreatorHandled = onPurchaseCreatorHandled
            )
            else -> ReturnedInvoicesTab(
                state = state,
                viewModel = viewModel
            )
        }
    }
}

@Composable
private fun ReturnedInvoicesTab(
    state: MamoMainUiState,
    viewModel: MamoViewModel
) {
    val mamoColors = LocalMamoColors.current
    val cur = state.settings.currencySymbol
    val dateFmt = state.settings.dateFormatPattern
    val returnsList by viewModel.returns.collectAsStateWithLifecycle()
    val cashAccounts by viewModel.cashAccounts.collectAsStateWithLifecycle()

    var filterType by remember { mutableStateOf("ALL") }
    var searchQuery by remember { mutableStateOf("") }
    var showPickInvoiceDialog by remember { mutableStateOf(false) }
    var returnTarget by remember { mutableStateOf<InvoiceWithItems?>(null) }

    LaunchedEffect(Unit) {
        viewModel.voiceScreenCommandEvents.collect { evt ->
            if (evt.targetSection == ErpSection.INVOICES_HUB) {
                evt.searchQuery?.let { searchQuery = it }
            }
        }
    }

    val filteredReturns = remember(returnsList, filterType, searchQuery) {
        returnsList.filter { ret ->
            (filterType == "ALL" || ret.returnType == filterType) &&
                (searchQuery.isBlank() ||
                    ret.returnNumber.contains(searchQuery, ignoreCase = true) ||
                    ret.originalInvoiceNumber.contains(searchQuery, ignoreCase = true) ||
                    ret.productName.contains(searchQuery, ignoreCase = true) ||
                    ret.partyName.contains(searchQuery, ignoreCase = true))
        }
    }

    val returnableInvoices = remember(state.invoices) {
        state.invoices.filter {
            it.invoice.status == InvoiceStatus.POSTED && it.items.isNotEmpty()
        }
    }

    Scaffold(
        floatingActionButton = {
            if (state.activeStaff != null && returnableInvoices.isNotEmpty()) {
                FloatingActionButton(
                    onClick = { showPickInvoiceDialog = true },
                    containerColor = mamoColors.gold,
                    contentColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("create_return_invoice_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "تسجيل فاتورة مرتجع")
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(10.dp))

            GlassCard(highlightGold = true, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "سجل الفواتير المرتجعة واستعادة المخزون",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "عند تسجيل مرتجع مبيعات تعود الكمية تلقائياً إلى المخزون الأساسي للوحدة الأساسية للصنف",
                            style = MaterialTheme.typography.labelSmall,
                            color = mamoColors.profit
                        )
                    }
                    StatusPill(
                        text = "${returnsList.size} مرتجع",
                        color = mamoColors.gold,
                        backgroundColor = mamoColors.goldContainer
                    )
                }
                if (state.activeStaff != null && returnableInvoices.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = { showPickInvoiceDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("register_return_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.AssignmentReturn, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("تسجيل فاتورة مرتجع وإعادة الكمية للمخزون")
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("بحث برقم المرتجع أو الفاتورة أو الصنف أو العميل") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(8.dp))

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = filterType == "ALL",
                        onClick = { filterType = "ALL" },
                        label = { Text("الكل (${returnsList.size})") }
                    )
                }
                item {
                    FilterChip(
                        selected = filterType == ReturnType.SALE_RETURN,
                        onClick = { filterType = ReturnType.SALE_RETURN },
                        label = { Text("مرتجع مبيعات") }
                    )
                }
                item {
                    FilterChip(
                        selected = filterType == ReturnType.PURCHASE_RETURN,
                        onClick = { filterType = ReturnType.PURCHASE_RETURN },
                        label = { Text("مرتجع مشتريات") }
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (filteredReturns.isEmpty()) {
                EmptyStateCard(
                    icon = Icons.AutoMirrored.Filled.AssignmentReturn,
                    title = "لا توجد فواتير مرتجعة مسجلة",
                    subtitle = "عند إرجاع أي صنف من فاتورة بيع، تعود الكمية المرتجعة مباشرة إلى المخزون الأساسي ويُدرج السند هنا"
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 90.dp)
                ) {
                    items(filteredReturns, key = { it.id }) { ret ->
                        val isSaleReturn = ret.returnType == ReturnType.SALE_RETURN
                        GlassCard(modifier = Modifier.fillMaxWidth().testTag("return_card_${ret.id}")) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${ret.returnNumber} • ${ret.productName}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "الفاتورة الأصلية: ${ret.originalInvoiceNumber} • ${ret.partyName}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StatusPill(
                                    text = if (isSaleReturn) "مرتجع مبيعات" else "مرتجع مشتريات",
                                    color = if (isSaleReturn) mamoColors.profit else mamoColors.warning,
                                    backgroundColor = if (isSaleReturn) mamoColors.profitContainer else mamoColors.warningContainer
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "المرتجع: ${ArabicFormatters.formatNumber(ret.returnedQty)} ${ret.unitName} (${ArabicFormatters.formatDateTime(ret.returnDateMs, dateFmt)})",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Text(
                                        text = if (isSaleReturn) {
                                            "أعيد للمخزون الأساسي: +${ArabicFormatters.formatNumber(ret.baseQty)}"
                                        } else {
                                            "خصم من المخزون للمورد: -${ArabicFormatters.formatNumber(ret.baseQty)}"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSaleReturn) mamoColors.profit else mamoColors.loss
                                    )
                                }
                                Text(
                                    text = ArabicFormatters.formatMoney(ret.totalRefundAmount, cur),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (ret.reason.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "السبب: ${ret.reason} • ${ret.staffName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPickInvoiceDialog) {
        AlertDialog(
            onDismissRequest = { showPickInvoiceDialog = false },
            title = { Text("اختر الفاتورة المراد إرجاع صنف منها") },
            text = {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(returnableInvoices, key = { it.invoice.id }) { inv ->
                        val isSale = inv.invoice.invoiceType == InvoiceType.SALE
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    returnTarget = inv
                                    showPickInvoiceDialog = false
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${inv.invoice.invoiceNumber} (${if (isSale) "بيع" else "شراء"})",
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${inv.invoice.partyName.ifBlank { "نقدي" }} • ${inv.items.size} أصناف",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = ArabicFormatters.formatMoney(inv.invoice.netTotal, cur),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showPickInvoiceDialog = false }) { Text("إغلاق") }
            }
        )
    }

    returnTarget?.let { target ->
        val isSale = target.invoice.invoiceType == InvoiceType.SALE
        InvoiceReturnDialog(
            title = if (isSale) "مرتجع مبيعات (تعود الكمية للمخزون)" else "مرتجع مشتريات",
            invoiceWithItems = target,
            cashAccounts = cashAccounts,
            currencySymbol = cur,
            isSaleReturn = isSale,
            onDismiss = { returnTarget = null },
            onConfirm = { productId, unitName, conversionFactor, returnedQty, refundCash, reason, accountId ->
                if (isSale) {
                    viewModel.postSaleReturn(
                        originalInvoiceId = target.invoice.id,
                        productId = productId,
                        unitName = unitName,
                        conversionFactor = conversionFactor,
                        returnedQty = returnedQty,
                        refundCashAmount = refundCash,
                        reason = reason,
                        accountId = accountId
                    )
                } else {
                    viewModel.postPurchaseReturn(
                        originalInvoiceId = target.invoice.id,
                        productId = productId,
                        unitName = unitName,
                        conversionFactor = conversionFactor,
                        returnedQty = returnedQty,
                        refundCashAmount = refundCash,
                        reason = reason,
                        accountId = accountId
                    )
                }
                returnTarget = null
            }
        )
    }
}
