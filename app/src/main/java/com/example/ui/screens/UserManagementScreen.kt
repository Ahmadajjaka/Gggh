package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.HowToReg
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.ApprovalStatus
import com.example.data.local.StaffRole
import com.example.data.local.StaffUserEntity
import com.example.data.repository.StoreCategoryCatalog
import com.example.security.FIXED_STORE_ID
import com.example.security.MembershipStatus
import com.example.security.StoreMemberDoc
import com.example.security.StoreRole
import com.example.security.VerifiedStoreAccess
import com.example.ui.MamoMainUiState
import com.example.ui.MamoViewModel
import com.example.ui.components.GlassCard
import com.example.ui.theme.LocalMamoColors
import com.example.utils.ArabicFormatters

@Composable
fun UserManagementScreen(
    state: MamoMainUiState,
    viewModel: MamoViewModel,
    verifiedAccess: VerifiedStoreAccess
) {
    val mamoColors = LocalMamoColors.current
    val isLocalOwner = state.activeStaff?.role == StaffRole.OWNER ||
        state.activeStaff?.canManageSettings == true ||
        verifiedAccess.canManageUsers

    if (!isLocalOwner) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("user_mgmt_owner_restricted_card")
            ) {
                Icon(
                    imageVector = Icons.Default.AdminPanelSettings,
                    contentDescription = "مقيد للمالك",
                    tint = mamoColors.loss,
                    modifier = Modifier.size(40.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text("إدارة الموظفين والأدوار مقيدة للمالك الرئيسي فقط", style = MaterialTheme.typography.titleLarge)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "هذه الشاشة متاحة حصرياً لصاحب المتجر (Owner) لإضافة حسابات الموظفين وتحديد صلاحياتهم وإعادة تعيين كلمات المرور محلياً دون إنترنت.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }

    val backupPrefs by viewModel.backupAndCloudPrefs.collectAsStateWithLifecycle()
    val members by viewModel.storeMembers.collectAsStateWithLifecycle()
    val isBusy by viewModel.isMembersBusy.collectAsStateWithLifecycle()
    val isDbBusy by viewModel.isDbBusy.collectAsStateWithLifecycle()
    val customCategories by viewModel.customCategories.collectAsStateWithLifecycle()
    val allCategories by viewModel.allProductCategories.collectAsStateWithLifecycle()
    var newCategoryInput by remember { mutableStateOf("") }

    val pendingLocalStaff = state.staffUsers.filter { it.approvalStatus == ApprovalStatus.PENDING }
    val activeLocalStaff = state.staffUsers.filter {
        it.approvalStatus != ApprovalStatus.PENDING && it.isActive
    }
    val disabledLocalStaff = state.staffUsers.filter {
        it.approvalStatus != ApprovalStatus.PENDING && !it.isActive
    }

    val pendingMembers = members.filter { it.status == MembershipStatus.PENDING.wireValue }
    val approvedMembers = members.filter { it.status == MembershipStatus.APPROVED.wireValue }
    val suspendedOrRejected = members.filter {
        it.status == MembershipStatus.SUSPENDED.wireValue || it.status == MembershipStatus.REJECTED.wireValue
    }

    var showLocalStaffDialog by remember { mutableStateOf(false) }
    var editingLocalStaff by remember { mutableStateOf<StaffUserEntity?>(null) }
    var resetPasswordTarget by remember { mutableStateOf<StaffUserEntity?>(null) }
    var approvalTarget by remember { mutableStateOf<StaffUserEntity?>(null) }
    var rejectTarget by remember { mutableStateOf<StaffUserEntity?>(null) }

    val dateFmt = state.settings.dateFormatPattern

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("user_management_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Local Staff Header Card (SQLite-First Offline Multi-Staff)
        item {
            GlassCard(highlightGold = true, modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.ManageAccounts,
                        contentDescription = null,
                        tint = mamoColors.gold,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "إدارة الموظفين والصلاحيات المحلية ($FIXED_STORE_ID)",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "المالك النشط: ${state.activeStaff?.name ?: verifiedAccess.firebaseEmail} • قاعدة SQLite محلية",
                            style = MaterialTheme.typography.bodySmall,
                            color = mamoColors.profit
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MemberCounterPill(
                        label = "نشطون",
                        count = activeLocalStaff.size,
                        container = mamoColors.profitContainer,
                        content = mamoColors.profit,
                        modifier = Modifier.weight(1f)
                    )
                    MemberCounterPill(
                        label = "بانتظار الموافقة",
                        count = pendingLocalStaff.size,
                        container = mamoColors.warningContainer,
                        content = mamoColors.warning,
                        modifier = Modifier.weight(1f)
                    )
                    MemberCounterPill(
                        label = "معطّلون",
                        count = disabledLocalStaff.size,
                        container = MaterialTheme.colorScheme.errorContainer,
                        content = mamoColors.loss,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = {
                        editingLocalStaff = null
                        showLocalStaffDialog = true
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_local_staff_btn")
                ) {
                    Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("إضافة موظف محلي جديد على هذا الجهاز")
                }
                if (isBusy || isDbBusy) {
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
        }

        // Store Categories Manager Card (5 Core + Custom Categories)
        item {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_categories_card")
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Category,
                        contentDescription = null,
                        tint = mamoColors.gold,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "تصنيفات المخزن والمبيعات (${allCategories.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "التصنيفات الأساسية الخمسة محفوظة دائماً مع إمكانية إضافة تصنيف إضافي للمتجر",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(allCategories, key = { "admin_cat_$it" }) { cat ->
                        val isCore = cat in StoreCategoryCatalog.DEFAULT_CATEGORIES
                        val isRemovableCustom = !isCore && cat in customCategories
                        FilterChip(
                            selected = isCore,
                            onClick = {
                                if (isRemovableCustom) {
                                    viewModel.removeCustomCategory(cat)
                                }
                            },
                            trailingIcon = if (isRemovableCustom) {
                                {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "حذف $cat",
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            } else null,
                            label = {
                                Text(if (isCore) cat else "$cat ★")
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newCategoryInput,
                        onValueChange = { newCategoryInput = it },
                        label = { Text("تصنيف إضافي جديد") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_new_category_input")
                    )
                    Button(
                        onClick = {
                            val clean = newCategoryInput.trim()
                            if (clean.isNotEmpty()) {
                                viewModel.addCustomCategory(clean)
                                newCategoryInput = ""
                            }
                        },
                        enabled = newCategoryInput.isNotBlank(),
                        modifier = Modifier.testTag("admin_add_category_btn")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("إضافة")
                    }
                }
            }
        }

        // Pending Local Staff Join Requests
        if (pendingLocalStaff.isNotEmpty()) {
            item {
                Text(
                    text = "طلبات الحسابات المحلية المعلقة (${pendingLocalStaff.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            items(pendingLocalStaff, key = { "local_pending_${it.id}" }) { pending ->
                GlassCard(highlightGold = true, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(pending.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            if (pending.loginIdentifier.isNotBlank()) {
                                Text("معرف الدخول: ${pending.loginIdentifier}", style = MaterialTheme.typography.bodySmall)
                            }
                            Text(
                                "الدور المطلوب: ${ArabicFormatters.staffRoleLabel(pending.requestedRole)} • ${ArabicFormatters.formatDateTime(pending.requestedAtMs, dateFmt)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(shape = RoundedCornerShape(8.dp), color = mamoColors.warningContainer) {
                            Text(
                                "معلق",
                                style = MaterialTheme.typography.labelSmall,
                                color = mamoColors.warning,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { approvalTarget = pending },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("قبول وتحديد الصلاحيات", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { rejectTarget = pending },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = mamoColors.loss)
                        ) {
                            Icon(Icons.Default.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("رفض")
                        }
                    }
                }
            }
        }

        // Local Staff Accounts List (SQLite)
        item {
            Text(
                text = "حسابات الموظفين على الجهاز (${activeLocalStaff.size + disabledLocalStaff.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
        items(activeLocalStaff + disabledLocalStaff, key = { "local_staff_${it.id}" }) { staff ->
            val isSelf = staff.id == state.activeStaff?.id
            GlassCard(
                highlightGold = staff.role == StaffRole.OWNER,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("local_staff_card_${staff.id}")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${staff.name}${if (isSelf) " (أنت)" else ""}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        if (staff.loginIdentifier.isNotBlank()) {
                            Text("معرف الدخول: ${staff.loginIdentifier}", style = MaterialTheme.typography.bodySmall)
                        }
                        Text(
                            text = buildString {
                                append(ArabicFormatters.staffRoleLabel(staff.role))
                                if (staff.canViewProfits) append(" • أرباح")
                                if (staff.canEditPrices) append(" • أسعار")
                                if (staff.canManageInventory) append(" • مخزون")
                                if (staff.canCancelInvoices) append(" • إلغاء فواتير")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (staff.isActive) mamoColors.profitContainer else MaterialTheme.colorScheme.errorContainer
                    ) {
                        Text(
                            text = if (staff.isActive) "نشط" else "معطل",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (staff.isActive) mamoColors.profit else mamoColors.loss,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            editingLocalStaff = staff
                            showLocalStaffDialog = true
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("الصلاحيات", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { resetPasswordTarget = staff },
                        modifier = Modifier.weight(1f).testTag("reset_pwd_btn_${staff.id}")
                    ) {
                        Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("تعيين كلمة السر", maxLines = 1)
                    }
                }
                if (!isSelf && staff.role != StaffRole.OWNER) {
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = {
                            viewModel.adminUpdateStaffStatusAndPin(
                                staffId = staff.id,
                                newPin = null,
                                isActive = !staff.isActive
                            )
                        },
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = if (staff.isActive) mamoColors.loss else mamoColors.profit
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = if (staff.isActive) Icons.Default.Block else Icons.Default.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (staff.isActive) "تعطيل الحساب محلياً" else "إعادة تفعيل الحساب محلياً")
                    }
                }
            }
        }

        // Optional Cloud Members Section (ONLY when Firebase is enabled AND verified cloud Owner)
        if (backupPrefs.firebaseCloudEnabled && verifiedAccess.isVerifiedOwner) {
            item {
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text(
                    text = "أعضاء المزامنة السحابية (Firebase Optional)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            if (pendingMembers.isEmpty()) {
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.HowToReg, contentDescription = null, tint = mamoColors.profit)
                            Text(
                                text = "لا توجد طلبات انضمام سحابية قيد الانتظار حالياً.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(pendingMembers, key = { "pending_${it.uid}" }) { member ->
                    PendingMemberCard(
                        member = member,
                        isBusy = isBusy,
                        onApprove = { role -> viewModel.approveStoreMember(member.uid, role) },
                        onReject = { viewModel.rejectStoreMember(member.uid) }
                    )
                }
            }

            items(approvedMembers, key = { "approved_${it.uid}" }) { member ->
                ApprovedOrInactiveMemberCard(
                    member = member,
                    configuredOwnerUid = verifiedAccess.configuredOwnerUid,
                    isBusy = isBusy,
                    onChangeRole = { newRole -> viewModel.changeStoreMemberRole(member.uid, newRole) },
                    onSuspend = { viewModel.suspendStoreMember(member.uid) },
                    onReactivate = { viewModel.reactivateStoreMember(member.uid, StoreRole.fromWire(member.role) ?: StoreRole.STAFF) }
                )
            }

            if (suspendedOrRejected.isNotEmpty()) {
                items(suspendedOrRejected, key = { "inactive_${it.uid}" }) { member ->
                    ApprovedOrInactiveMemberCard(
                        member = member,
                        configuredOwnerUid = verifiedAccess.configuredOwnerUid,
                        isBusy = isBusy,
                        onChangeRole = { newRole -> viewModel.changeStoreMemberRole(member.uid, newRole) },
                        onSuspend = { viewModel.suspendStoreMember(member.uid) },
                        onReactivate = { viewModel.reactivateStoreMember(member.uid, StoreRole.STAFF) }
                    )
                }
            }
        }

        // Recent RBAC Audit Trail
        val rbacAudit = state.auditLogs.take(10)
        if (rbacAudit.isNotEmpty()) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Security, contentDescription = null, tint = mamoColors.gold)
                        Text("أحدث عمليات التدقيق الإداري", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    rbacAudit.forEachIndexed { idx, log ->
                        Column(modifier = Modifier.padding(vertical = 4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(log.action, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                Text(ArabicFormatters.formatDateTime(log.occurredAtMs, dateFmt), style = MaterialTheme.typography.labelSmall)
                            }
                            Text(log.details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (idx < rbacAudit.lastIndex) HorizontalDivider()
                    }
                }
            }
        }
    }

    // Add / Edit Local Staff Dialog
    if (showLocalStaffDialog) {
        val current = editingLocalStaff
        var name by remember(current) { mutableStateOf(current?.name ?: "") }
        var loginIdentifier by remember(current) { mutableStateOf(current?.loginIdentifier ?: "") }
        var role by remember(current) { mutableStateOf(current?.role ?: StaffRole.CASHIER) }
        var pin by remember(current) { mutableStateOf("") }
        var canProfits by remember(current) { mutableStateOf(current?.canViewProfits ?: false) }
        var canCancel by remember(current) { mutableStateOf(current?.canCancelInvoices ?: false) }
        var canInv by remember(current) { mutableStateOf(current?.canManageInventory ?: false) }
        var canExp by remember(current) { mutableStateOf(current?.canManageExpenses ?: false) }
        var canSettings by remember(current) { mutableStateOf(current?.canManageSettings ?: false) }
        var canEditPrices by remember(current) { mutableStateOf(current?.canEditPrices ?: false) }
        var canWithdrawDeposit by remember(current) { mutableStateOf(current?.canWithdrawDeposit ?: false) }
        var canApproveStocktake by remember(current) { mutableStateOf(current?.canApproveStocktake ?: false) }
        var isActive by remember(current) { mutableStateOf(current?.isActive ?: true) }

        AlertDialog(
            onDismissRequest = { showLocalStaffDialog = false },
            title = { Text(if (current == null) "إضافة موظف محلي وتحديد مهامه" else "تعديل مهام وصلاحيات ${current.name}") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("اسم الموظف (يظهر على واجهة الدخول)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("admin_staff_name_input")
                    )
                    OutlinedTextField(
                        value = loginIdentifier,
                        onValueChange = { loginIdentifier = it },
                        label = { Text("اسم مستخدم مختصر (اختياري — بدون بريد إلكتروني)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("admin_staff_identifier_input")
                    )
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { if (it.length <= 16) pin = it },
                        label = { Text(if (current == null) "كلمة المرور / PIN (4 خانات+)" else "كلمة مرور جديدة (اختياري)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("admin_staff_pin_input")
                    )
                    Text("الدور الوظيفي (المهام الافتراضية):", style = MaterialTheme.typography.labelLarge)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(
                            listOf(
                                StaffRole.OWNER to "مدير عام",
                                StaffRole.ACCOUNTANT to "محاسب",
                                StaffRole.CASHIER to "بائع / كاشير",
                                StaffRole.WAREHOUSE_KEEPER to "أمين مخزن",
                                StaffRole.AUDITOR to "مراقب فقط"
                            )
                        ) { (r, label) ->
                            FilterChip(
                                selected = role == r,
                                onClick = {
                                    role = r
                                    when (r) {
                                        StaffRole.OWNER -> {
                                            canProfits = true; canCancel = true; canInv = true; canExp = true
                                            canSettings = true; canEditPrices = true; canWithdrawDeposit = true; canApproveStocktake = true
                                        }
                                        StaffRole.ACCOUNTANT -> {
                                            canProfits = true; canCancel = true; canInv = true; canExp = true
                                            canSettings = false; canEditPrices = true; canWithdrawDeposit = true; canApproveStocktake = false
                                        }
                                        StaffRole.WAREHOUSE_KEEPER -> {
                                            canProfits = false; canCancel = false; canInv = true; canExp = false
                                            canSettings = false; canEditPrices = false; canWithdrawDeposit = false; canApproveStocktake = false
                                        }
                                        else -> {
                                            canProfits = false; canCancel = false; canInv = false; canExp = false
                                            canSettings = false; canEditPrices = false; canWithdrawDeposit = false; canApproveStocktake = false
                                        }
                                    }
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                    Text("تحديد المهام والصلاحيات الدقيقة:", style = MaterialTheme.typography.labelLarge)
                    LocalPermRow("عرض الأرباح ورأس المال", canProfits) { canProfits = it }
                    LocalPermRow("إلغاء وتعديل الفواتير", canCancel) { canCancel = it }
                    LocalPermRow("إدارة المخزون والمشتريات", canInv) { canInv = it }
                    LocalPermRow("تسجيل المصاريف", canExp) { canExp = it }
                    LocalPermRow("إدارة الإعدادات والنسخ", canSettings) { canSettings = it }
                    LocalPermRow("تعديل أسعار البيع والخصم", canEditPrices) { canEditPrices = it }
                    LocalPermRow("الإيداع والسحب وإغلاق الصندوق", canWithdrawDeposit) { canWithdrawDeposit = it }
                    LocalPermRow("اعتماد تسويات الجرد", canApproveStocktake) { canApproveStocktake = it }
                    if (current != null && current.id != state.activeStaff?.id) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("الحساب نشط")
                            Switch(checked = isActive, onCheckedChange = { isActive = it })
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveStaffUser(
                            existingId = current?.id,
                            name = name,
                            role = role,
                            pin = pin.takeIf { it.isNotBlank() },
                            canViewProfits = canProfits,
                            canCancelInvoices = canCancel,
                            canManageInventory = canInv,
                            canManageExpenses = canExp,
                            canManageSettings = canSettings || role == StaffRole.OWNER,
                            isActive = isActive,
                            canEditPrices = canEditPrices,
                            canWithdrawDeposit = canWithdrawDeposit,
                            canApproveStocktake = canApproveStocktake,
                            loginIdentifier = loginIdentifier
                        )
                        showLocalStaffDialog = false
                    },
                    enabled = name.isNotBlank() && (current != null || pin.length >= 4),
                    modifier = Modifier.testTag("admin_save_staff_btn")
                ) { Text("حفظ") }
            },
            dismissButton = { TextButton(onClick = { showLocalStaffDialog = false }) { Text("إلغاء") } }
        )
    }

    // Owner Offline Reset Password Dialog
    resetPasswordTarget?.let { target ->
        var newPass by remember(target.id) { mutableStateOf("") }
        var ownerPin by remember(target.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { resetPasswordTarget = null },
            title = { Text("إعادة تعيين كلمة مرور: ${target.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "أدخل كلمة المرور / رمز PIN الجديد للموظف ورمز PIN الخاص بالمالك للتأكيد محلياً دون إنترنت.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = newPass,
                        onValueChange = { if (it.length <= 16) newPass = it },
                        label = { Text("كلمة المرور / PIN الجديد (4 خانات+)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = ownerPin,
                        onValueChange = { if (it.length <= 16) ownerPin = it },
                        label = { Text("رمز PIN / كلمة مرور المالك") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.resetStaffPasswordByOwner(
                            targetStaffId = target.id,
                            newPassword = newPass,
                            ownerPin = ownerPin
                        ) {
                            resetPasswordTarget = null
                        }
                    },
                    enabled = newPass.length >= 4 && ownerPin.length >= 4
                ) { Text("تحديث كلمة المرور") }
            },
            dismissButton = { TextButton(onClick = { resetPasswordTarget = null }) { Text("إلغاء") } }
        )
    }

    // Pending Local Staff Approval Dialog
    approvalTarget?.let { target ->
        var assignedRole by remember(target.id) { mutableStateOf(target.requestedRole.ifBlank { StaffRole.CASHIER }) }
        var canProfits by remember(target.id) { mutableStateOf(assignedRole == StaffRole.OWNER || assignedRole == StaffRole.ACCOUNTANT) }
        var canCancel by remember(target.id) { mutableStateOf(assignedRole == StaffRole.OWNER || assignedRole == StaffRole.ACCOUNTANT) }
        var canInv by remember(target.id) { mutableStateOf(assignedRole == StaffRole.OWNER || assignedRole == StaffRole.ACCOUNTANT || assignedRole == StaffRole.WAREHOUSE_KEEPER) }
        var canExp by remember(target.id) { mutableStateOf(assignedRole == StaffRole.OWNER || assignedRole == StaffRole.ACCOUNTANT) }
        var canSettings by remember(target.id) { mutableStateOf(assignedRole == StaffRole.OWNER) }
        var canEditPrices by remember(target.id) { mutableStateOf(assignedRole == StaffRole.OWNER || assignedRole == StaffRole.ACCOUNTANT) }
        var canWithdrawDeposit by remember(target.id) { mutableStateOf(assignedRole == StaffRole.OWNER || assignedRole == StaffRole.ACCOUNTANT) }
        var canApproveStocktake by remember(target.id) { mutableStateOf(assignedRole == StaffRole.OWNER) }

        AlertDialog(
            onDismissRequest = { approvalTarget = null },
            title = { Text("قبول وتحديد صلاحيات: ${target.name}") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(
                            listOf(
                                StaffRole.OWNER to "مدير عام",
                                StaffRole.ACCOUNTANT to "محاسب",
                                StaffRole.CASHIER to "بائع / كاشير",
                                StaffRole.WAREHOUSE_KEEPER to "أمين مخزن",
                                StaffRole.AUDITOR to "مراقب فقط"
                            )
                        ) { (r, label) ->
                            FilterChip(
                                selected = assignedRole == r,
                                onClick = {
                                    assignedRole = r
                                    when (r) {
                                        StaffRole.OWNER -> {
                                            canProfits = true; canCancel = true; canInv = true; canExp = true
                                            canSettings = true; canEditPrices = true; canWithdrawDeposit = true; canApproveStocktake = true
                                        }
                                        StaffRole.ACCOUNTANT -> {
                                            canProfits = true; canCancel = true; canInv = true; canExp = true
                                            canSettings = false; canEditPrices = true; canWithdrawDeposit = true; canApproveStocktake = false
                                        }
                                        StaffRole.WAREHOUSE_KEEPER -> {
                                            canProfits = false; canCancel = false; canInv = true; canExp = false
                                            canSettings = false; canEditPrices = false; canWithdrawDeposit = false; canApproveStocktake = false
                                        }
                                        else -> {
                                            canProfits = false; canCancel = false; canInv = false; canExp = false
                                            canSettings = false; canEditPrices = false; canWithdrawDeposit = false; canApproveStocktake = false
                                        }
                                    }
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                    LocalPermRow("عرض الأرباح", canProfits) { canProfits = it }
                    LocalPermRow("إلغاء وتعديل الفواتير", canCancel) { canCancel = it }
                    LocalPermRow("إدارة المخزون", canInv) { canInv = it }
                    LocalPermRow("تسجيل المصاريف", canExp) { canExp = it }
                    LocalPermRow("إدارة الإعدادات", canSettings) { canSettings = it }
                    LocalPermRow("تعديل الأسعار", canEditPrices) { canEditPrices = it }
                    LocalPermRow("الإيداع والسحب", canWithdrawDeposit) { canWithdrawDeposit = it }
                    LocalPermRow("اعتماد الجرد", canApproveStocktake) { canApproveStocktake = it }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.approvePendingStaff(
                            staffId = target.id,
                            assignedRole = assignedRole,
                            canViewProfits = canProfits,
                            canCancelInvoices = canCancel,
                            canManageInventory = canInv,
                            canManageExpenses = canExp,
                            canManageSettings = canSettings,
                            canEditPrices = canEditPrices,
                            canWithdrawDeposit = canWithdrawDeposit,
                            canApproveStocktake = canApproveStocktake
                        ) {
                            approvalTarget = null
                        }
                    }
                ) { Text("اعتماد الحساب") }
            },
            dismissButton = { TextButton(onClick = { approvalTarget = null }) { Text("إلغاء") } }
        )
    }

    rejectTarget?.let { target ->
        var reason by remember(target.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { rejectTarget = null },
            title = { Text("رفض طلب ${target.name}", color = mamoColors.loss) },
            text = {
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("سبب الرفض (اختياري)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.rejectPendingStaff(target.id, reason) {
                            rejectTarget = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = mamoColors.loss)
                ) { Text("تأكيد الرفض") }
            },
            dismissButton = { TextButton(onClick = { rejectTarget = null }) { Text("إلغاء") } }
        )
    }
}

@Composable
private fun LocalPermRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Text(label, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun MemberCounterPill(
    label: String,
    count: Int,
    container: androidx.compose.ui.graphics.Color,
    content: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = container.copy(alpha = 0.72f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(count.toString(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = content)
            Text(label, style = MaterialTheme.typography.labelSmall, color = content)
        }
    }
}

@Composable
private fun PendingMemberCard(
    member: StoreMemberDoc,
    isBusy: Boolean,
    onApprove: (StoreRole) -> Unit,
    onReject: () -> Unit
) {
    val mamoColors = LocalMamoColors.current
    GlassCard(highlightGold = true, modifier = Modifier.fillMaxWidth().testTag("pending_member_${member.uid}")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = member.displayName.ifBlank { "عضو جديد" },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                if (member.email.isNotBlank()) {
                    Text(member.email, style = MaterialTheme.typography.bodySmall)
                }
                Text(
                    text = "UID: ${member.uid}",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Surface(shape = RoundedCornerShape(8.dp), color = mamoColors.warningContainer) {
                Text(
                    text = "بانتظار الموافقة",
                    style = MaterialTheme.typography.labelSmall,
                    color = mamoColors.warning,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { onApprove(StoreRole.STAFF) },
                enabled = !isBusy,
                modifier = Modifier.weight(1f).testTag("approve_member_staff_${member.uid}")
            ) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("قبول كـ Staff", maxLines = 1)
            }
            OutlinedButton(
                onClick = { onApprove(StoreRole.ADMIN) },
                enabled = !isBusy,
                modifier = Modifier.weight(1f).testTag("approve_member_admin_${member.uid}")
            ) {
                Text("قبول كـ Admin", maxLines = 1)
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = { onApprove(StoreRole.READ_ONLY) },
                enabled = !isBusy,
                modifier = Modifier.weight(1f)
            ) {
                Text("قبول (عرض فقط)", maxLines = 1)
            }
            OutlinedButton(
                onClick = onReject,
                enabled = !isBusy,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = mamoColors.loss),
                modifier = Modifier.weight(1f).testTag("reject_member_${member.uid}")
            ) {
                Icon(Icons.Default.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("رفض الطلب", maxLines = 1)
            }
        }
    }
}

@Composable
private fun ApprovedOrInactiveMemberCard(
    member: StoreMemberDoc,
    configuredOwnerUid: String,
    isBusy: Boolean,
    onChangeRole: (StoreRole) -> Unit,
    onSuspend: () -> Unit,
    onReactivate: () -> Unit
) {
    val mamoColors = LocalMamoColors.current
    val currentRole = StoreRole.fromWire(member.role) ?: StoreRole.STAFF
    val currentStatus = MembershipStatus.fromWire(member.status) ?: MembershipStatus.PENDING
    val isSoleOwner = member.uid == configuredOwnerUid && currentRole == StoreRole.OWNER

    GlassCard(
        highlightGold = isSoleOwner,
        modifier = Modifier.fillMaxWidth().testTag("member_card_${member.uid}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = member.displayName.ifBlank { member.email.ifBlank { member.uid } },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                if (member.email.isNotBlank()) {
                    Text(member.email, style = MaterialTheme.typography.bodySmall)
                }
                Text(
                    text = "UID: ${member.uid}",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = when (currentStatus) {
                    MembershipStatus.APPROVED -> mamoColors.profitContainer
                    MembershipStatus.PENDING -> mamoColors.warningContainer
                    else -> MaterialTheme.colorScheme.errorContainer
                }
            ) {
                Text(
                    text = "${currentRole.arabicLabel} • ${currentStatus.arabicLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = when (currentStatus) {
                        MembershipStatus.APPROVED -> mamoColors.profit
                        MembershipStatus.PENDING -> mamoColors.warning
                        else -> mamoColors.loss
                    },
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        if (isSoleOwner) {
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = mamoColors.profitContainer.copy(alpha = 0.5f),
                border = BorderStroke(1.dp, mamoColors.gold.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = mamoColors.gold, modifier = Modifier.size(18.dp))
                    Text(
                        text = "حساب المالك الوحيد (OWNER_UID) محمي من التخفيض أو التعليق.",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        } else {
            Spacer(modifier = Modifier.height(8.dp))
            Text("تحديد الدور الوظيفي:", style = MaterialTheme.typography.labelMedium)
            Spacer(modifier = Modifier.height(4.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(StoreRole.assignableByOwner) { roleOption ->
                    FilterChip(
                        selected = currentRole == roleOption,
                        onClick = { if (!isBusy && currentRole != roleOption) onChangeRole(roleOption) },
                        label = { Text(roleOption.arabicLabel) },
                        modifier = Modifier.testTag("role_chip_${member.uid}_${roleOption.wireValue}")
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            if (currentStatus == MembershipStatus.APPROVED) {
                OutlinedButton(
                    onClick = onSuspend,
                    enabled = !isBusy,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = mamoColors.loss),
                    modifier = Modifier.fillMaxWidth().testTag("suspend_member_${member.uid}")
                ) {
                    Icon(Icons.Default.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("تعليق العضوية وإيقاف الوصول")
                }
            } else {
                Button(
                    onClick = onReactivate,
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth().testTag("reactivate_member_${member.uid}")
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("إعادة تفعيل العضوية")
                }
            }
        }
    }
}
