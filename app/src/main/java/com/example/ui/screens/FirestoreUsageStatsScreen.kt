package com.example.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DataSaverOn
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.remote.DailyFirestoreUsageRecord
import com.example.ui.MamoMainUiState
import com.example.ui.MamoViewModel
import com.example.ui.components.GlassCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalMamoColors
import com.example.utils.ArabicFormatters
import java.util.Locale

@Composable
fun FirestoreUsageStatsScreen(
    state: MamoMainUiState,
    viewModel: MamoViewModel
) {
    val mamoColors = LocalMamoColors.current
    val usageSummary by viewModel.firestoreUsageSummary.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val watermarks by viewModel.cloudWatermarks.collectAsStateWithLifecycle()
    val localOnly by viewModel.localOnlyStorageMode.collectAsStateWithLifecycle()
    val today = usageSummary.today
    val pendingSync = state.dashboardMetrics.pendingSyncCount

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("firestore_usage_stats_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Connectivity & Offline Queue Status Banner
        item {
            GlassCard(
                highlightGold = !isOnline || pendingSync > 0,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (isOnline) Icons.Default.CloudDone else Icons.Default.CloudOff,
                            contentDescription = if (isOnline) "متصل بالإنترنت" else "غير متصل بالإنترنت",
                            tint = if (isOnline) mamoColors.profit else mamoColors.warning,
                            modifier = Modifier.size(28.dp)
                        )
                        Column {
                            Text(
                                text = if (isOnline) "متصل بالإنترنت (المزامنة الاقتصادية جاهزة)" else "وضع أوفلاين — العمل محفوظ محلياً في الهاتف",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "الوضع المحلي الاقتصادي: ${if (localOnly) "مفعّل (توفير أقصى)" else "تلقائي عند التغيير"} • المعلق بالمزامنة: $pendingSync",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    StatusPill(
                        text = if (usageSummary.isWithinSparkQuota) "ضمن Spark المجاني" else "اقترب من الحد",
                        color = if (usageSummary.isWithinSparkQuota) mamoColors.profit else mamoColors.loss,
                        backgroundColor = if (usageSummary.isWithinSparkQuota) mamoColors.profitContainer else mamoColors.lossContainer
                    )
                }
            }
        }

        // Spark Free Plan Compliance & Text-Only Guarantee Card
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = mamoColors.profit)
                    Text(
                        text = "ضمان الخطة المجانية Firebase Spark",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "• يعمل التطبيق بالكامل بدون Cloud Functions وبدون الحاجة لترقية Blaze.\n" +
                        "• تعتمد الشاشات على قاعدة Room المحلية مع Pagination وذاكرة Firestore المؤقتة (40MB) ومزامنة الدلتا بالعلامات الزمنية.\n" +
                        "• يتم إرسال النصوص والأرقام فقط إلى Firestore، بينما تُحفظ الصور وملفات PDF على الهاتف فقط.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = "حفظ وتوليد الفواتير والتقارير بصيغة PDF يتم محلياً على جهازك فقط (0 بايت في السحابة).",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }

        // Today's Daily Quota Progress Bars (50K Reads / 20K Writes / 20K Deletes)
        item {
            GlassCard(highlightGold = true, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.QueryStats, contentDescription = null, tint = mamoColors.gold)
                        Text(
                            text = "استهلاك اليوم (${today.dateKey})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "الإجمالي: ${today.totalBillableOps} عملية",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))

                QuotaProgressRow(
                    title = "عمليات القراءة (Reads)",
                    used = today.reads,
                    limit = usageSummary.sparkReadLimit,
                    progress = usageSummary.readPercent,
                    accentColor = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(10.dp))
                QuotaProgressRow(
                    title = "عمليات الكتابة (Writes)",
                    used = today.writes,
                    limit = usageSummary.sparkWriteLimit,
                    progress = usageSummary.writePercent,
                    accentColor = mamoColors.profit
                )
                Spacer(modifier = Modifier.height(10.dp))
                QuotaProgressRow(
                    title = "عمليات الحذف (Deletes)",
                    used = today.deletes,
                    limit = usageSummary.sparkDeleteLimit,
                    progress = usageSummary.deletePercent,
                    accentColor = mamoColors.loss
                )
            }
        }

        // Savings & Batch Efficiency Strip
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.DataSaverOn, contentDescription = null, tint = mamoColors.profit)
                    Text("كفاءة التوفير والتجميع اليومي", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EfficiencyMetricTile(
                        label = "قراءات وفّرها الكاش",
                        value = today.cacheReadsSaved.toString(),
                        modifier = Modifier.weight(1f)
                    )
                    EfficiencyMetricTile(
                        label = "دفعات WriteBatch",
                        value = today.batchCommits.toString(),
                        modifier = Modifier.weight(1f)
                    )
                    EfficiencyMetricTile(
                        label = "طابور أوفلاين",
                        value = (today.offlineQueued + pendingSync).toString(),
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { viewModel.runEconomicalDeltaSyncNow() },
                        enabled = isOnline && !state.isSyncing,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quota_delta_sync_btn")
                    ) {
                        Icon(Icons.Default.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("مزامنة دلتا اقتصادية الآن", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { viewModel.resetTodayFirestoreUsage() },
                        modifier = Modifier.testTag("quota_reset_today_btn")
                    ) {
                        Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("تصفير اليوم")
                    }
                }
            }
        }

        // Category Breakdown
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("تفصيل الاستهلاك حسب القسم (اليوم)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                CategoryUsageRow("الأصناف والمخزون", today.productsReads, today.productsWrites)
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                CategoryUsageRow("الزبائن والموردين", today.partiesReads, today.partiesWrites)
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                CategoryUsageRow("الفواتير والمبيعات", today.invoicesReads, today.invoicesWrites)
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                CategoryUsageRow("القيود والصندوق والمصاريف", today.ledgerReads, today.ledgerWrites)
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                CategoryUsageRow("إعدادات المتجر", today.settingsReads, today.settingsWrites)
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                CategoryUsageRow("العضويات والصلاحيات", today.membershipReads, today.membershipWrites)
            }
        }

        // Incremental Delta Watermarks Card
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("علامات المزامنة التزايدية (Delta Watermarks)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(6.dp))
                WatermarkLine("الأصناف", watermarks.productsMs)
                WatermarkLine("الأطراف", watermarks.partiesMs)
                WatermarkLine("الفواتير", watermarks.invoicesMs)
                WatermarkLine("القيود والسجلات", watermarks.ledgerMs)
                WatermarkLine("الإعدادات", watermarks.settingsMs)
            }
        }

        // 14-Day Rolling History
        if (usageSummary.history.isNotEmpty()) {
            item {
                Text(
                    text = "سجل الاستهلاك اليومي (آخر ${usageSummary.history.size} أيام)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            items(usageSummary.history, key = { it.dateKey }) { dayRecord: DailyFirestoreUsageRecord ->
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(dayRecord.dateKey, fontWeight = FontWeight.Bold)
                        Text(
                            text = "قراءة: ${dayRecord.reads} | كتابة: ${dayRecord.writes} | حذف: ${dayRecord.deletes}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Text(
                        text = "وفرها الكاش: ${dayRecord.cacheReadsSaved} • دفعات WriteBatch: ${dayRecord.batchCommits}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun QuotaProgressRow(
    title: String,
    used: Long,
    limit: Long,
    progress: Float,
    accentColor: androidx.compose.ui.graphics.Color
) {
    val pctText = String.format(Locale.US, "%.2f%%", progress * 100f)
    val remaining = (limit - used).coerceAtLeast(0L)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(
                text = "$used / $limit ($pctText)",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold,
                color = accentColor
            )
        }
        LinearProgressIndicator(
            progress = { progress },
            color = accentColor,
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
        )
        Text(
            text = "المتبقي من حصة Spark اليومية: $remaining",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun EfficiencyMetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun CategoryUsageRow(
    label: String,
    reads: Long,
    writes: Long
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
        Text(
            text = "قراءة: $reads  •  كتابة: $writes",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun WatermarkLine(label: String, ms: Long) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall)
        Text(
            text = if (ms > 0L) ArabicFormatters.formatDateTime(ms) else "مزامنة كاملة قادمة",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
