package dev.noti.app.data

import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface NotificationDao {

    /** Returns -1 when a row with the same dedupKey already exists. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entity: NotificationEntity): Long

    @Query(
        """
        SELECT * FROM notifications
        WHERE packageName = :pkg AND notifKey = :key AND isMessage = 0
        ORDER BY updatedAt DESC LIMIT 1
        """
    )
    suspend fun latestByKey(pkg: String, key: String): NotificationEntity?

    @Query(
        """
        UPDATE notifications
        SET title = :title, text = :text, subText = :subText, postedAt = :postedAt,
            updatedAt = :updatedAt, sbnPostTime = :sbnPostTime, contentHash = :contentHash
        WHERE id = :id
        """
    )
    suspend fun updateContent(
        id: Long,
        title: String,
        text: String,
        subText: String?,
        postedAt: Long,
        updatedAt: Long,
        sbnPostTime: Long,
        contentHash: String,
    )

    @Query("UPDATE notifications SET updatedAt = :updatedAt, sbnPostTime = :sbnPostTime WHERE id = :id")
    suspend fun touch(id: Long, updatedAt: Long, sbnPostTime: Long)

    // ---- Pictures ----

    @Query("SELECT id, imagePath FROM notifications WHERE dedupKey = :dedupKey LIMIT 1")
    suspend fun imageByDedupKey(dedupKey: String): ImageRef?

    @Query("UPDATE notifications SET imagePath = :path, imageWidth = :width, imageHeight = :height WHERE id = :id")
    suspend fun setImage(id: Long, path: String, width: Int, height: Int)

    /** Every picture file that a row still points to (hidden apps included). */
    @Query("SELECT imagePath FROM notifications WHERE imagePath IS NOT NULL")
    suspend fun imagePaths(): List<String>

    @Query(
        """
        SELECT EXISTS(
            SELECT 1 FROM notifications
            WHERE packageName = :pkg AND contentHash = :contentHash AND updatedAt >= :since
        )
        """
    )
    suspend fun existsSameContentSince(pkg: String, contentHash: String, since: Long): Boolean

    /** [pattern] is a LIKE pattern with '\' as the escape character, or null for no text search. */
    @Query(
        """
        SELECT * FROM notifications
        WHERE packageName NOT IN (SELECT packageName FROM excluded_apps)
          AND (:pkg IS NULL OR packageName = :pkg)
          AND (:pattern IS NULL
               OR title LIKE :pattern ESCAPE '\'
               OR text LIKE :pattern ESCAPE '\'
               OR sender LIKE :pattern ESCAPE '\'
               OR appName LIKE :pattern ESCAPE '\')
        ORDER BY postedAt DESC, id DESC
        """
    )
    fun page(pkg: String?, pattern: String?): PagingSource<Int, NotificationEntity>

    /** Apps shown in the history (excluded apps left out). */
    @Query(
        """
        SELECT packageName, MAX(appName) AS appName, COUNT(*) AS count
        FROM notifications
        WHERE packageName NOT IN (SELECT packageName FROM excluded_apps)
        GROUP BY packageName
        ORDER BY count DESC
        """
    )
    fun appCounts(): Flow<List<AppCount>>

    /** Every app that has saved notifications, excluded or not. */
    @Query(
        """
        SELECT packageName, MAX(appName) AS appName, COUNT(*) AS count
        FROM notifications
        GROUP BY packageName
        """
    )
    fun allAppCounts(): Flow<List<AppCount>>

    @Query("SELECT COUNT(*) FROM notifications WHERE packageName NOT IN (SELECT packageName FROM excluded_apps)")
    fun count(): Flow<Int>

    // --- Keywords ---

    /** Notifications that contain any keyword (or only [keywordId]), excluded apps left out. */
    @Query(
        """
        SELECT * FROM notifications AS n
        WHERE n.packageName NOT IN (SELECT packageName FROM excluded_apps)
          AND (:pattern IS NULL
               OR n.title LIKE :pattern ESCAPE '\'
               OR n.text LIKE :pattern ESCAPE '\'
               OR n.sender LIKE :pattern ESCAPE '\'
               OR n.appName LIKE :pattern ESCAPE '\')
          AND EXISTS (
               SELECT 1 FROM keywords AS k
               WHERE (:keywordId IS NULL OR k.id = :keywordId)
                 AND (n.title LIKE k.pattern ESCAPE '\'
                      OR n.text LIKE k.pattern ESCAPE '\'
                      OR n.sender LIKE k.pattern ESCAPE '\'))
        ORDER BY n.postedAt DESC, n.id DESC
        """
    )
    fun keywordPage(keywordId: Long?, pattern: String?): PagingSource<Int, NotificationEntity>

    @Query(
        """
        SELECT COUNT(*) FROM notifications AS n
        WHERE n.packageName NOT IN (SELECT packageName FROM excluded_apps)
          AND EXISTS (
               SELECT 1 FROM keywords AS k
               WHERE n.title LIKE k.pattern ESCAPE '\'
                  OR n.text LIKE k.pattern ESCAPE '\'
                  OR n.sender LIKE k.pattern ESCAPE '\')
        """
    )
    fun keywordMatchCount(): Flow<Int>

    @Query(
        """
        SELECT k.id AS id, k.word AS word,
               (SELECT COUNT(*) FROM notifications AS n
                WHERE n.packageName NOT IN (SELECT packageName FROM excluded_apps)
                  AND (n.title LIKE k.pattern ESCAPE '\'
                       OR n.text LIKE k.pattern ESCAPE '\'
                       OR n.sender LIKE k.pattern ESCAPE '\')) AS count
        FROM keywords AS k
        ORDER BY k.createdAt
        """
    )
    fun keywordCounts(): Flow<List<KeywordCount>>

    /** Returns -1 if the word already exists. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addKeyword(keyword: Keyword): Long

    @Query("DELETE FROM keywords WHERE id = :id")
    suspend fun deleteKeyword(id: Long)

    // --- Auto-delete ---

    @Query("SELECT COUNT(*) FROM notifications WHERE postedAt < :cutoff")
    suspend fun countOlderThan(cutoff: Long): Int

    @Query(
        """
        SELECT COUNT(*) FROM notifications AS n
        WHERE n.postedAt < :cutoff
          AND NOT EXISTS (
               SELECT 1 FROM keywords AS k
               WHERE n.title LIKE k.pattern ESCAPE '\'
                  OR n.text LIKE k.pattern ESCAPE '\'
                  OR n.sender LIKE k.pattern ESCAPE '\')
        """
    )
    suspend fun countOlderThanKeepingKeywords(cutoff: Long): Int

    @Query("DELETE FROM notifications WHERE postedAt < :cutoff")
    suspend fun deleteOlderThan(cutoff: Long): Int

    @Query(
        """
        DELETE FROM notifications
        WHERE postedAt < :cutoff
          AND NOT EXISTS (
               SELECT 1 FROM keywords AS k
               WHERE notifications.title LIKE k.pattern ESCAPE '\'
                  OR notifications.text LIKE k.pattern ESCAPE '\'
                  OR notifications.sender LIKE k.pattern ESCAPE '\')
        """
    )
    suspend fun deleteOlderThanKeepingKeywords(cutoff: Long): Int

    // --- Excluded apps ---

    @Query("SELECT packageName FROM excluded_apps")
    fun excludedPackages(): Flow<List<String>>

    @Query("SELECT EXISTS(SELECT 1 FROM excluded_apps WHERE packageName = :pkg)")
    suspend fun isExcluded(pkg: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun exclude(app: ExcludedApp)

    @Query("DELETE FROM excluded_apps WHERE packageName = :pkg")
    suspend fun include(pkg: String)
}
