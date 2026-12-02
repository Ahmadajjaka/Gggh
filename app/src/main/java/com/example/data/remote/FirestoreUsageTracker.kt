package com.example.data.remote

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Context.firestoreUsageDataStore: DataStore<Preferences> by preferencesDataStore(name = "mamo_firestore_usage")

enum class FirestoreUsageCategory(val labelAr: String) {
    PRODUCTS("الأصناف والمخزون"),
    PARTIES("الزبائن والموردين"),
    INVOICES("الفواتير والمبيعات"),
    LEDGER("القيود والصندوق والمصاريف"),
    SETTINGS("إعدادات المتجر"),
    MEMBERSHIP("العضويات والصلاحيات")
}

data class DailyFirestoreUsageRecord(
    val dateKey: String,
    val reads: Long = 0L,
    val writes: Long = 0L,
    val deletes: Long = 0L,
    val batchCommits: Long = 0L,
    val cacheReadsSaved: Long = 0L,
    val offlineQueued: Long = 0L,
    val productsReads: Long = 0L,
    val productsWrites: Long = 0L,
    val partiesReads: Long = 0L,
    val partiesWrites: Long = 0L,
    val invoicesReads: Long = 0L,
    val invoicesWrites: Long = 0L,
    val ledgerReads: Long = 0L,
    val ledgerWrites: Long = 0L,
    val settingsReads: Long = 0L,
    val settingsWrites: Long = 0L,
    val membershipReads: Long = 0L,
    val membershipWrites: Long = 0L,
    val lastUpdatedMs: Long = System.currentTimeMillis()
) {
    val totalBillableOps: Long
        get() = reads + writes + deletes
}

data class FirestoreUsageSummary(
    val today: DailyFirestoreUsageRecord,
    val history: List<DailyFirestoreUsageRecord> = emptyList(),
    val sparkReadLimit: Long = FirestoreUsageTracker.SPARK_DAILY_READ_LIMIT,
    val sparkWriteLimit: Long = FirestoreUsageTracker.SPARK_DAILY_WRITE_LIMIT,
    val sparkDeleteLimit: Long = FirestoreUsageTracker.SPARK_DAILY_DELETE_LIMIT
) {
    val readPercent: Float
        get() = (today.reads.toFloat() / sparkReadLimit.coerceAtLeast(1L)).coerceIn(0f, 1f)
    val writePercent: Float
        get() = (today.writes.toFloat() / sparkWriteLimit.coerceAtLeast(1L)).coerceIn(0f, 1f)
    val deletePercent: Float
        get() = (today.deletes.toFloat() / sparkDeleteLimit.coerceAtLeast(1L)).coerceIn(0f, 1f)
    val isWithinSparkQuota: Boolean
        get() = today.reads <= sparkReadLimit &&
            today.writes <= sparkWriteLimit &&
            today.deletes <= sparkDeleteLimit
}

object FirestoreUsageCalculator {
    fun todayDateKey(nowMs: Long = System.currentTimeMillis()): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return fmt.format(Date(nowMs))
    }

    fun applyReads(
        record: DailyFirestoreUsageRecord,
        category: FirestoreUsageCategory,
        count: Long,
        nowMs: Long = System.currentTimeMillis()
    ): DailyFirestoreUsageRecord {
        if (count <= 0L) return record
        return when (category) {
            FirestoreUsageCategory.PRODUCTS -> record.copy(
                reads = record.reads + count,
                productsReads = record.productsReads + count,
                lastUpdatedMs = nowMs
            )
            FirestoreUsageCategory.PARTIES -> record.copy(
                reads = record.reads + count,
                partiesReads = record.partiesReads + count,
                lastUpdatedMs = nowMs
            )
            FirestoreUsageCategory.INVOICES -> record.copy(
                reads = record.reads + count,
                invoicesReads = record.invoicesReads + count,
                lastUpdatedMs = nowMs
            )
            FirestoreUsageCategory.LEDGER -> record.copy(
                reads = record.reads + count,
                ledgerReads = record.ledgerReads + count,
                lastUpdatedMs = nowMs
            )
            FirestoreUsageCategory.SETTINGS -> record.copy(
                reads = record.reads + count,
                settingsReads = record.settingsReads + count,
                lastUpdatedMs = nowMs
            )
            FirestoreUsageCategory.MEMBERSHIP -> record.copy(
                reads = record.reads + count,
                membershipReads = record.membershipReads + count,
                lastUpdatedMs = nowMs
            )
        }
    }

    fun applyWrites(
        record: DailyFirestoreUsageRecord,
        category: FirestoreUsageCategory,
        count: Long,
        nowMs: Long = System.currentTimeMillis()
    ): DailyFirestoreUsageRecord {
        if (count <= 0L) return record
        return when (category) {
            FirestoreUsageCategory.PRODUCTS -> record.copy(
                writes = record.writes + count,
                productsWrites = record.productsWrites + count,
                lastUpdatedMs = nowMs
            )
            FirestoreUsageCategory.PARTIES -> record.copy(
                writes = record.writes + count,
                partiesWrites = record.partiesWrites + count,
                lastUpdatedMs = nowMs
            )
            FirestoreUsageCategory.INVOICES -> record.copy(
                writes = record.writes + count,
                invoicesWrites = record.invoicesWrites + count,
                lastUpdatedMs = nowMs
            )
            FirestoreUsageCategory.LEDGER -> record.copy(
                writes = record.writes + count,
                ledgerWrites = record.ledgerWrites + count,
                lastUpdatedMs = nowMs
            )
            FirestoreUsageCategory.SETTINGS -> record.copy(
                writes = record.writes + count,
                settingsWrites = record.settingsWrites + count,
                lastUpdatedMs = nowMs
            )
            FirestoreUsageCategory.MEMBERSHIP -> record.copy(
                writes = record.writes + count,
                membershipWrites = record.membershipWrites + count,
                lastUpdatedMs = nowMs
            )
        }
    }

    fun pruneToRecentDays(
        records: Map<String, DailyFirestoreUsageRecord>,
        maxDays: Int = 14
    ): List<DailyFirestoreUsageRecord> {
        return records.values
            .sortedByDescending { it.dateKey }
            .take(maxDays)
    }
}

class FirestoreUsageTracker(context: Context? = null) {
    private val appContext = context?.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private val historyKey = stringPreferencesKey("daily_usage_history_json")

    private val recordsByDay = mutableMapOf<String, DailyFirestoreUsageRecord>()
    private val _summary = MutableStateFlow(
        FirestoreUsageSummary(today = DailyFirestoreUsageRecord(dateKey = FirestoreUsageCalculator.todayDateKey()))
    )
    val summary: StateFlow<FirestoreUsageSummary> = _summary.asStateFlow()

    init {
        if (appContext != null) {
            scope.launch {
                loadPersistedHistory()
            }
        }
    }

    private suspend fun loadPersistedHistory() {
        val ctx = appContext ?: return
        val raw = runCatching { ctx.firestoreUsageDataStore.data.first()[historyKey] }.getOrNull() ?: return
        val parsed = runCatching { parseRecordsJson(raw) }.getOrNull() ?: return
        synchronized(lock) {
            parsed.forEach { rec ->
                val existing = recordsByDay[rec.dateKey]
                if (existing == null) {
                    recordsByDay[rec.dateKey] = rec
                } else {
                    recordsByDay[rec.dateKey] = existing.copy(
                        reads = maxOf(existing.reads, rec.reads),
                        writes = maxOf(existing.writes, rec.writes),
                        deletes = maxOf(existing.deletes, rec.deletes),
                        batchCommits = maxOf(existing.batchCommits, rec.batchCommits),
                        cacheReadsSaved = maxOf(existing.cacheReadsSaved, rec.cacheReadsSaved),
                        offlineQueued = maxOf(existing.offlineQueued, rec.offlineQueued)
                    )
                }
            }
            publishLocked()
        }
    }

    fun recordReads(category: FirestoreUsageCategory, count: Long) {
        if (count <= 0L) return
        mutateToday { current, now ->
            FirestoreUsageCalculator.applyReads(current, category, count, now)
        }
    }

    fun recordWrites(category: FirestoreUsageCategory, count: Long) {
        if (count <= 0L) return
        mutateToday { current, now ->
            FirestoreUsageCalculator.applyWrites(current, category, count, now)
        }
    }

    fun recordBatchWrites(countsByCategory: Map<FirestoreUsageCategory, Long>) {
        if (countsByCategory.isEmpty()) return
        mutateToday { current, now ->
            var updated = current.copy(
                batchCommits = current.batchCommits + 1L,
                lastUpdatedMs = now
            )
            countsByCategory.forEach { (cat, count) ->
                updated = FirestoreUsageCalculator.applyWrites(updated, cat, count, now)
            }
            updated
        }
    }

    fun recordDeletes(count: Long) {
        if (count <= 0L) return
        mutateToday { current, now ->
            current.copy(
                deletes = current.deletes + count,
                lastUpdatedMs = now
            )
        }
    }

    fun recordCacheReadsSaved(count: Long) {
        if (count <= 0L) return
        mutateToday { current, now ->
            current.copy(
                cacheReadsSaved = current.cacheReadsSaved + count,
                lastUpdatedMs = now
            )
        }
    }

    fun recordOfflineQueued(count: Long = 1L) {
        if (count <= 0L) return
        mutateToday { current, now ->
            current.copy(
                offlineQueued = current.offlineQueued + count,
                lastUpdatedMs = now
            )
        }
    }

    fun resetToday() {
        val todayKey = FirestoreUsageCalculator.todayDateKey()
        synchronized(lock) {
            recordsByDay[todayKey] = DailyFirestoreUsageRecord(dateKey = todayKey)
            publishLocked()
        }
        persistAsync()
    }

    private fun mutateToday(
        transform: (DailyFirestoreUsageRecord, Long) -> DailyFirestoreUsageRecord
    ) {
        val now = System.currentTimeMillis()
        val todayKey = FirestoreUsageCalculator.todayDateKey(now)
        synchronized(lock) {
            val current = recordsByDay[todayKey] ?: DailyFirestoreUsageRecord(dateKey = todayKey)
            recordsByDay[todayKey] = transform(current, now)
            publishLocked()
        }
        persistAsync()
    }

    private fun publishLocked() {
        val todayKey = FirestoreUsageCalculator.todayDateKey()
        val today = recordsByDay[todayKey] ?: DailyFirestoreUsageRecord(dateKey = todayKey)
        val history = FirestoreUsageCalculator.pruneToRecentDays(recordsByDay, maxDays = 14)
        _summary.value = FirestoreUsageSummary(
            today = today,
            history = history
        )
    }

    private fun persistAsync() {
        val ctx = appContext ?: return
        val snapshot = synchronized(lock) {
            FirestoreUsageCalculator.pruneToRecentDays(recordsByDay, maxDays = 14)
        }
        scope.launch {
            runCatching {
                ctx.firestoreUsageDataStore.edit { prefs ->
                    prefs[historyKey] = serializeRecordsJson(snapshot)
                }
            }
        }
    }

    private fun serializeRecordsJson(list: List<DailyFirestoreUsageRecord>): String {
        val arr = JSONArray()
        list.forEach { rec ->
            arr.put(
                JSONObject().apply {
                    put("dateKey", rec.dateKey)
                    put("reads", rec.reads)
                    put("writes", rec.writes)
                    put("deletes", rec.deletes)
                    put("batchCommits", rec.batchCommits)
                    put("cacheReadsSaved", rec.cacheReadsSaved)
                    put("offlineQueued", rec.offlineQueued)
                    put("productsReads", rec.productsReads)
                    put("productsWrites", rec.productsWrites)
                    put("partiesReads", rec.partiesReads)
                    put("partiesWrites", rec.partiesWrites)
                    put("invoicesReads", rec.invoicesReads)
                    put("invoicesWrites", rec.invoicesWrites)
                    put("ledgerReads", rec.ledgerReads)
                    put("ledgerWrites", rec.ledgerWrites)
                    put("settingsReads", rec.settingsReads)
                    put("settingsWrites", rec.settingsWrites)
                    put("membershipReads", rec.membershipReads)
                    put("membershipWrites", rec.membershipWrites)
                    put("lastUpdatedMs", rec.lastUpdatedMs)
                }
            )
        }
        return arr.toString()
    }

    private fun parseRecordsJson(raw: String): List<DailyFirestoreUsageRecord> {
        val arr = JSONArray(raw)
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val dateKey = obj.optString("dateKey", "")
                if (dateKey.isBlank()) continue
                add(
                    DailyFirestoreUsageRecord(
                        dateKey = dateKey,
                        reads = obj.optLong("reads", 0L),
                        writes = obj.optLong("writes", 0L),
                        deletes = obj.optLong("deletes", 0L),
                        batchCommits = obj.optLong("batchCommits", 0L),
                        cacheReadsSaved = obj.optLong("cacheReadsSaved", 0L),
                        offlineQueued = obj.optLong("offlineQueued", 0L),
                        productsReads = obj.optLong("productsReads", 0L),
                        productsWrites = obj.optLong("productsWrites", 0L),
                        partiesReads = obj.optLong("partiesReads", 0L),
                        partiesWrites = obj.optLong("partiesWrites", 0L),
                        invoicesReads = obj.optLong("invoicesReads", 0L),
                        invoicesWrites = obj.optLong("invoicesWrites", 0L),
                        ledgerReads = obj.optLong("ledgerReads", 0L),
                        ledgerWrites = obj.optLong("ledgerWrites", 0L),
                        settingsReads = obj.optLong("settingsReads", 0L),
                        settingsWrites = obj.optLong("settingsWrites", 0L),
                        membershipReads = obj.optLong("membershipReads", 0L),
                        membershipWrites = obj.optLong("membershipWrites", 0L),
                        lastUpdatedMs = obj.optLong("lastUpdatedMs", System.currentTimeMillis())
                    )
                )
            }
        }
    }

    companion object {
        const val SPARK_DAILY_READ_LIMIT = 50_000L
        const val SPARK_DAILY_WRITE_LIMIT = 20_000L
        const val SPARK_DAILY_DELETE_LIMIT = 20_000L
    }
}
