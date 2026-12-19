package dev.noti.app.util

import dev.noti.app.data.NotificationDao
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Auto-delete of old notifications.
 *
 * No background job: it runs when the app opens, when the setting is saved, and from the
 * notification service at most once every few hours (the service is always running anyway).
 * Pictures of deleted notifications are deleted with them.
 */
class Retention(private val dao: NotificationDao, private val prefs: Prefs, private val images: ImageStore) {
    private val lock = Mutex()

    /** Deletes old rows if auto-delete is on and the last run was long enough ago. Returns how many were deleted. */
    suspend fun runIfDue(force: Boolean = false): Int = lock.withLock {
        val days = prefs.autoDeleteDays
        if (days <= 0) return@withLock 0
        val now = System.currentTimeMillis()
        if (!force && now - prefs.lastCleanupAt < MIN_INTERVAL_MS) return@withLock 0
        prefs.lastCleanupAt = now
        val cutoff = cutoff(days, now)
        val deleted = if (prefs.keepKeywordMatches) dao.deleteOlderThanKeepingKeywords(cutoff) else dao.deleteOlderThan(cutoff)
        // Pictures of the deleted notifications go too.
        if (deleted > 0) images.deleteUnused(dao.imagePaths().toSet())
        deleted
    }

    /** How many rows a given setting would delete right now. */
    suspend fun countToDelete(days: Int, keepKeywordMatches: Boolean): Int {
        if (days <= 0) return 0
        val cutoff = cutoff(days, System.currentTimeMillis())
        return if (keepKeywordMatches) dao.countOlderThanKeepingKeywords(cutoff) else dao.countOlderThan(cutoff)
    }

    private fun cutoff(days: Int, now: Long) = now - days * DAY_MS

    companion object {
        private const val DAY_MS = 24 * 60 * 60 * 1000L
        private const val MIN_INTERVAL_MS = 6 * 60 * 60 * 1000L
        const val MAX_DAYS = 3650
    }
}
