package com.example.ui.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.security.FIXED_STORE_ID
import com.example.security.StoreAccessGovernance
import com.example.security.VerifiedStoreAccess
import com.example.ui.theme.CairoFontFamily
import com.example.ui.theme.IbmPlexArabicFontFamily
import kotlinx.coroutines.delay

@Composable
fun MembershipGateScreen(
    access: VerifiedStoreAccess,
    onRefreshStatus: () -> Unit,
    onSignOut: () -> Unit
) {
    val clipboardManager = LocalClipboardManager.current
    var copiedUid by remember { mutableStateOf(false) }

    LaunchedEffect(copiedUid) {
        if (copiedUid) {
            delay(1800)
            copiedUid = false
        }
    }

    val (badgeColor, icon, titleText, subtitleText) = when {
        !access.membershipLoaded -> Quad(
            Color(0xFF38BDF8),
            Icons.Default.Security,
            "جاري التحقق من صلاحيات المتجر",
            "يتم الآن مطابقة حسابك مع عضوية متجر المامو ($FIXED_STORE_ID) في الخادم..."
        )
        access.matchesConfiguredOwnerUid && !access.membershipError.isNullOrBlank() -> Quad(
            Color(0xFFEF4444),
            Icons.Default.Security,
            "تعذر تفعيل جلسة المالك الرئيسي في الخادم",
            "تأكد من مطابقة معرف OWNER_UID في قواعد Firestore (firestore.rules) ونشرها على المشروع واتصالك بالإنترنت، ثم اضغط تحديث الحالة."
        )
        access.isSuspended -> Quad(
            Color(0xFFEF4444),
            Icons.Default.Block,
            "العضوية موقوفة مؤقتاً",
            StoreAccessGovernance.SUSPENDED_MESSAGE_AR
        )
        access.isRejected -> Quad(
            Color(0xFFEF4444),
            Icons.Default.Block,
            "تم رفض طلب الانضمام",
            StoreAccessGovernance.REJECTED_MESSAGE_AR
        )
        else -> Quad(
            Color(0xFFF59E0B),
            Icons.Default.HourglassTop,
            StoreAccessGovernance.PENDING_APPROVAL_MESSAGE_AR,
            "حسابك مسجل في Firebase Authentication بنجاح، ولكن الوصول إلى بيانات المتجر محجوب تلقائياً حتى يعتمد المالك الرئيسي عضويتك ويحدد دورك الوظيفي."
        )
    }

    androidx.compose.runtime.CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF061224),
                            Color(0xFF0A1D3D),
                            Color(0xFF0E2952)
                        )
                    )
                )
                .safeDrawingPadding()
                .padding(20.dp)
                .testTag("membership_gate_screen"),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color(0xFF0C1E3A),
                border = BorderStroke(1.2.dp, badgeColor.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = badgeColor.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.5f))
                    ) {
                        Box(
                            modifier = Modifier.padding(14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!access.membershipLoaded) {
                                CircularProgressIndicator(
                                    color = badgeColor,
                                    modifier = Modifier.size(34.dp),
                                    strokeWidth = 3.dp
                                )
                            } else {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = titleText,
                                    tint = badgeColor,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }
                    }

                    Text(
                        text = "متجر خردوات المامو • $FIXED_STORE_ID",
                        fontFamily = CairoFontFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF93C5FD)
                    )

                    Text(
                        text = titleText,
                        fontFamily = CairoFontFamily,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("membership_gate_title")
                    )

                    Text(
                        text = subtitleText,
                        fontFamily = IbmPlexArabicFontFamily,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFCBD5E1),
                        textAlign = TextAlign.Center
                    )

                    if (!access.isOwnerUidConfigured) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0x29F59E0B),
                            border = BorderStroke(1.dp, Color(0x66F59E0B)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("owner_uid_unconfigured_banner")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Key,
                                        contentDescription = null,
                                        tint = Color(0xFFFBBF24),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "إعداد المالك الرئيسي مطلوب (OWNER_UID)",
                                        fontFamily = CairoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = Color(0xFFFBBF24)
                                    )
                                }
                                Text(
                                    text = StoreAccessGovernance.OWNER_UID_UNCONFIGURED_MESSAGE_AR,
                                    fontFamily = IbmPlexArabicFontFamily,
                                    fontSize = 12.sp,
                                    color = Color(0xFFFDE68A)
                                )
                            }
                        }
                    }

                    if (!access.membershipError.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0x28EF4444),
                            border = BorderStroke(1.dp, Color(0x66EF4444)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "تنبيه التحقق: ${access.membershipError}",
                                fontFamily = IbmPlexArabicFontFamily,
                                fontSize = 12.sp,
                                color = Color(0xFFFCA5A5),
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    HorizontalDivider(color = Color(0x2493C5FD))

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF071529),
                        border = BorderStroke(1.dp, Color(0x2E93C5FD)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (access.firebaseEmail.isNotBlank()) {
                                Text(
                                    text = "الحساب المسجل: ${access.firebaseEmail}",
                                    fontFamily = IbmPlexArabicFontFamily,
                                    fontSize = 12.5.sp,
                                    color = Color(0xFFE2E8F0)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "معرف الحساب Firebase Auth UID:",
                                        fontFamily = IbmPlexArabicFontFamily,
                                        fontSize = 11.sp,
                                        color = Color(0xFF94A3B8)
                                    )
                                    SelectionContainer {
                                        Text(
                                            text = access.firebaseUid.ifBlank { "-" },
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 12.sp,
                                            color = Color(0xFF38BDF8),
                                            modifier = Modifier.testTag("gate_firebase_uid_text")
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        if (access.firebaseUid.isNotBlank()) {
                                            clipboardManager.setText(AnnotatedString(access.firebaseUid))
                                            copiedUid = true
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = if (copiedUid) Icons.Default.VerifiedUser else Icons.Default.ContentCopy,
                                        contentDescription = "نسخ UID",
                                        tint = if (copiedUid) Color(0xFF4ADE80) else Color(0xFF93C5FD)
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onRefreshStatus,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1D4ED8)),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("membership_gate_refresh_btn")
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("تحديث الحالة", fontFamily = CairoFontFamily, fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = onSignOut,
                            border = BorderStroke(1.dp, Color(0x66F87171)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFCA5A5)),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("membership_gate_signout_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("تسجيل الخروج", fontFamily = CairoFontFamily, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
