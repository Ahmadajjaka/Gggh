package com.example

import com.example.data.remote.CloudDeltaPullResult
import com.example.data.remote.CloudSyncSummary
import com.example.data.remote.DailyFirestoreUsageRecord
import com.example.data.remote.FirestoreUsageCalculator
import com.example.data.remote.FirestoreUsageCategory
import com.example.data.remote.FirestoreUsageSummary
import com.example.data.remote.FirestoreUsageTracker
import com.example.data.remote.SyncedProductDoc
import com.example.data.remote.TextOnlyFirestoreGuard
import com.example.data.repository.UserPreferencesRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FirestoreSparkOptimizationTest {

    @Test
    fun firestoreUsageCalculatorTracksCategoriesAndEnforcesSparkQuotaBounds() {
        var record = DailyFirestoreUsageRecord(dateKey = "2026-11-28")
        record = FirestoreUsageCalculator.applyReads(record, FirestoreUsageCategory.PRODUCTS, 120L, 1000L)
        record = FirestoreUsageCalculator.applyReads(record, FirestoreUsageCategory.INVOICES, 80L, 2000L)
        record = FirestoreUsageCalculator.applyWrites(record, FirestoreUsageCategory.INVOICES, 15L, 3000L)
        record = FirestoreUsageCalculator.applyWrites(record, FirestoreUsageCategory.LEDGER, 5L, 4000L)

        assertEquals(200L, record.reads)
        assertEquals(120L, record.productsReads)
        assertEquals(80L, record.invoicesReads)
        assertEquals(20L, record.writes)
        assertEquals(15L, record.invoicesWrites)
        assertEquals(5L, record.ledgerWrites)
        assertEquals(220L, record.totalBillableOps)

        val withinSummary = FirestoreUsageSummary(today = record)
        assertTrue(withinSummary.isWithinSparkQuota)
        assertEquals(200f / 50_000f, withinSummary.readPercent, 0.0001f)
        assertEquals(20f / 20_000f, withinSummary.writePercent, 0.0001f)

        val overReadSummary = FirestoreUsageSummary(
            today = record.copy(reads = FirestoreUsageTracker.SPARK_DAILY_READ_LIMIT + 1L)
        )
        assertFalse(overReadSummary.isWithinSparkQuota)
        assertEquals(1f, overReadSummary.readPercent, 0.0001f)
    }

    @Test
    fun firestoreUsageCalculatorPrunesHistoryToLatestFourteenDays() {
        val records = (1..20).associate { day ->
            val key = "2026-11-%02d".format(day)
            key to DailyFirestoreUsageRecord(dateKey = key, reads = day.toLong())
        }

        val pruned = FirestoreUsageCalculator.pruneToRecentDays(records, maxDays = 14)

        assertEquals(14, pruned.size)
        assertEquals("2026-11-20", pruned.first().dateKey)
        assertEquals("2026-11-07", pruned.last().dateKey)
    }

    @Test
    fun firestoreUsageTrackerRecordsBatchSavingsAndResetsToday() {
        val tracker = FirestoreUsageTracker(context = null)

        tracker.recordReads(FirestoreUsageCategory.PARTIES, 40L)
        tracker.recordBatchWrites(
            mapOf(
                FirestoreUsageCategory.INVOICES to 3L,
                FirestoreUsageCategory.PRODUCTS to 4L
            )
        )
        tracker.recordDeletes(2L)
        tracker.recordCacheReadsSaved(25L)
        tracker.recordOfflineQueued(2L)

        val summary = tracker.summary.value
        assertEquals(40L, summary.today.reads)
        assertEquals(7L, summary.today.writes)
        assertEquals(2L, summary.today.deletes)
        assertEquals(1L, summary.today.batchCommits)
        assertEquals(25L, summary.today.cacheReadsSaved)
        assertEquals(2L, summary.today.offlineQueued)

        tracker.resetToday()
        val afterReset = tracker.summary.value
        assertEquals(0L, afterReset.today.reads)
        assertEquals(0L, afterReset.today.writes)
        assertEquals(0L, afterReset.today.deletes)
        assertEquals(0L, afterReset.today.batchCommits)
    }

    @Test
    fun textOnlyFirestoreGuardBlocksBinaryUrisAndPreservesSafeText() {
        assertEquals(
            "",
            TextOnlyFirestoreGuard.sanitizeText("data:image/png;base64,AAAA", maxLen = 100)
        )
        assertEquals(
            "",
            TextOnlyFirestoreGuard.sanitizeText("data:application/pdf;base64,JVBERi0x", maxLen = 100)
        )
        assertEquals(
            "",
            TextOnlyFirestoreGuard.sanitizeText("content://media/external/images/12", maxLen = 100)
        )
        assertEquals(
            "",
            TextOnlyFirestoreGuard.sanitizeText("file:///storage/emulated/0/invoice.pdf", maxLen = 100)
        )
        assertEquals(
            "افتراضي",
            TextOnlyFirestoreGuard.sanitizeText("/sdcard/Download/report.pdf", maxLen = 100, fallback = "افتراضي")
        )
        assertEquals(
            "مفك براغي صليبي 6مم",
            TextOnlyFirestoreGuard.sanitizeText("  مفك براغي صليبي 6مم  ", maxLen = 40)
        )
        assertEquals(
            "12345",
            TextOnlyFirestoreGuard.sanitizeText("1234567890", maxLen = 5)
        )
    }

    @Test
    fun deltaPullResultAndWatermarksTrackIncrementalStateCleanly() {
        val watermarks = UserPreferencesRepository.CloudSyncWatermarks(
            settingsMs = 5000L,
            productsMs = 1000L,
            partiesMs = 2000L,
            invoicesMs = 3000L,
            ledgerMs = 4000L
        )
        val delta = CloudDeltaPullResult(
            products = listOf(SyncedProductDoc(syncId = "p1", name = "مفك")),
            updatedWatermarks = watermarks,
            serverReadsUsed = 1
        )
        val syncSummary = CloudSyncSummary(
            syncedProducts = 10,
            batchCommits = 1,
            cacheReadsSaved = 4
        )

        assertEquals(1, delta.totalDeltaDocs)
        assertEquals(1, delta.serverReadsUsed)
        assertEquals(3000L, delta.updatedWatermarks.invoicesMs)
        assertEquals(1, syncSummary.batchCommits)
        assertEquals(4, syncSummary.cacheReadsSaved)
    }
}
