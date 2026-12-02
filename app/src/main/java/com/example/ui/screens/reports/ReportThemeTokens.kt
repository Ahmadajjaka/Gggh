package com.example.ui.screens.reports

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.repository.DrillDownPayload
import com.example.data.repository.ReportTone
import com.example.ui.components.GlassCard
import com.example.ui.theme.LocalMamoColors

object ReportPalette {
    val CharcoalDeep = Color(0xFF0E1218)
    val CharcoalSurface = Color(0xFF161B24)
    val CharcoalElevated = Color(0xFF1E2531)
    val Gold = Color(0xFFD4AF37)
    val GoldBright = Color(0xFFE5B84B)
    val Emerald = Color(0xFF10B981)
    val Crimson = Color(0xFFEF4444)
    val Amber = Color(0xFFF59E0B)
}

@Composable
fun toneColor(tone: ReportTone): Color {
    val mamo = LocalMamoColors.current
    return when (tone) {
        ReportTone.GOLD -> ReportPalette.GoldBright
        ReportTone.PROFIT -> mamo.profit
        ReportTone.LOSS -> mamo.loss
        ReportTone.WARN -> mamo.warning
        ReportTone.NEUTRAL -> MaterialTheme.colorScheme.onSurface
    }
}

@Composable
fun ReportHeaderBanner(
    numberBadge: String,
    title: String,
    subtitle: String,
    periodLabel: String,
    onBack: () -> Unit
) {
    val brush = Brush.horizontalGradient(
        listOf(ReportPalette.CharcoalDeep, ReportPalette.CharcoalElevated, ReportPalette.CharcoalSurface)
    )
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, ReportPalette.Gold.copy(alpha = 0.45f), RoundedCornerShape(20.dp)),
        shape = RoundedCornerShape(20.dp),
        color = Color.Transparent
    ) {
        Column(
            modifier = Modifier
                .background(brush)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .background(ReportPalette.Gold.copy(alpha = 0.16f))
                        .testTag("report_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "رجوع إلى مركز التقارير",
                        tint = ReportPalette.GoldBright
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(ReportPalette.Gold)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = numberBadge,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Black,
                        color = ReportPalette.CharcoalDeep
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = ReportPalette.GoldBright,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFCBD5E1),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "متجر خردوات المامو • محلي SQLite",
                    style = MaterialTheme.typography.labelSmall,
                    color = ReportPalette.Gold.copy(alpha = 0.9f)
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = ReportPalette.Gold.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, ReportPalette.Gold.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = periodLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = ReportPalette.GoldBright,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun ReportExportBar(
    onExportPdf: () -> Unit,
    onExportXlsx: () -> Unit,
    onPrint: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Button(
            onClick = onExportPdf,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("btn_export_pdf"),
            colors = ButtonDefaults.buttonColors(
                containerColor = ReportPalette.CharcoalElevated,
                contentColor = ReportPalette.GoldBright
            ),
            border = BorderStroke(1.dp, ReportPalette.Gold.copy(alpha = 0.55f))
        ) {
            Icon(Icons.Default.PictureAsPdf, contentDescription = "تصدير PDF", modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(5.dp))
            Text("PDF", maxLines = 1, fontWeight = FontWeight.Bold)
        }
        Button(
            onClick = onExportXlsx,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("btn_export_xlsx"),
            colors = ButtonDefaults.buttonColors(
                containerColor = ReportPalette.Gold,
                contentColor = ReportPalette.CharcoalDeep
            )
        ) {
            Icon(Icons.Default.TableChart, contentDescription = "تصدير Excel XLSX", modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(5.dp))
            Text("Excel XLSX", maxLines = 1, fontWeight = FontWeight.Bold)
        }
        OutlinedButton(
            onClick = onPrint,
            modifier = Modifier
                .weight(0.9f)
                .heightIn(min = 48.dp)
                .testTag("btn_print_report"),
            border = BorderStroke(1.dp, ReportPalette.Gold.copy(alpha = 0.6f))
        ) {
            Icon(Icons.Default.Print, contentDescription = "طباعة", modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text("طباعة", maxLines = 1, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun ReportKpiTile(
    label: String,
    value: String,
    hint: String = "",
    tone: ReportTone = ReportTone.NEUTRAL,
    icon: ImageVector? = null,
    testTag: String = "",
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val accent = toneColor(tone)
    val baseMod = modifier
        .then(if (testTag.isNotBlank()) Modifier.testTag(testTag) else Modifier)
        .then(
            if (onClick != null) {
                Modifier
                    .minimumInteractiveComponentSize()
                    .clickable(onClick = onClick)
            } else Modifier
        )
    GlassCard(
        modifier = baseMod,
        borderColor = accent.copy(alpha = 0.35f)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (icon != null) {
                        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (onClick != null) {
                    Icon(
                        imageVector = Icons.Default.TouchApp,
                        contentDescription = "عرض التفاصيل",
                        tint = ReportPalette.Gold,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (hint.isNotBlank()) {
                Text(
                    text = hint,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun ClickableFinancialMetricRow(
    label: String,
    value: String,
    note: String = "",
    tone: ReportTone = ReportTone.NEUTRAL,
    drillDownKey: String? = null,
    onOpenDrillDown: (String) -> Unit = {}
) {
    val accent = toneColor(tone)
    val rowMod = if (drillDownKey != null) {
        Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .clickable { onOpenDrillDown(drillDownKey) }
            .padding(vertical = 8.dp, horizontal = 4.dp)
    } else {
        Modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp, horizontal = 4.dp)
    }

    Column {
        Row(
            modifier = rowMod,
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (drillDownKey != null) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = "تفاصيل المؤشر",
                            tint = ReportPalette.Gold,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                if (note.isNotBlank()) {
                    Text(
                        text = note,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                color = accent
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f))
    }
}

@Composable
fun ProfitMaskNoticeCard(title: String = "عرض الأرباح وهوامش الربح مقيد") {
    val mamo = LocalMamoColors.current
    GlassCard(borderColor = mamo.warning.copy(alpha = 0.5f)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = "صلاحية المدير",
                tint = mamo.warning,
                modifier = Modifier.size(28.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    "صلاحية الحساب الحالي لا تتضمن عرض التكاليف أو صافي الأرباح (canViewProfits). يرجى مراجعة المدير.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DrillDownModalSheet(
    payload: DrillDownPayload,
    onDismiss: () -> Unit,
    onNavigateToSource: (sectionName: String, tabIndex: Int) -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = payload.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = payload.explanation,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ReportPalette.Gold.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, ReportPalette.Gold.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = payload.totalFormatted,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = ReportPalette.GoldBright,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            if (payload.targetSectionName.isNotBlank()) {
                Button(
                    onClick = {
                        onDismiss()
                        onNavigateToSource(payload.targetSectionName, payload.targetTab)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("drilldown_open_source_btn"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ReportPalette.CharcoalElevated,
                        contentColor = ReportPalette.GoldBright
                    ),
                    border = BorderStroke(1.dp, ReportPalette.Gold.copy(alpha = 0.55f))
                ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("فتح العمليات الأصلية في القسم المختص", fontWeight = FontWeight.Bold)
                }
            }

            if (payload.rows.isEmpty()) {
                GlassCard {
                    Text(
                        "لا توجد حركات مسجلة ضمن هذا المؤشر خلال الفترة المختارة.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(payload.rows, key = { it.id }) { row ->
                        val rowTone = toneColor(row.tone)
                        GlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (row.targetSectionName.isNotBlank()) {
                                        Modifier.clickable {
                                            onDismiss()
                                            onNavigateToSource(row.targetSectionName, row.targetTab)
                                        }
                                    } else Modifier
                                ),
                            borderColor = rowTone.copy(alpha = 0.3f)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(row.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                    if (row.subtitle.isNotBlank()) {
                                        Text(
                                            row.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (row.dateFormatted.isNotBlank()) {
                                        Text(
                                            row.dateFormatted,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        row.amountFormatted,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = rowTone
                                    )
                                    if (row.statusBadge.isNotBlank()) {
                                        Text(
                                            row.statusBadge,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ReportPalette.Gold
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
}
