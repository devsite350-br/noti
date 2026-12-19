package dev.noti.app.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One saved notification. For chat apps (MessagingStyle, e.g. WhatsApp) every chat message
 * is its own row, so a notification that grows from 1 to 5 messages gives 5 rows, not 15.
 */
@Entity(
    tableName = "notifications",
    indices = [
        Index("postedAt"),
        Index("packageName", "postedAt"),
        Index("packageName", "notifKey"),
        Index("packageName", "contentHash"),
        Index(value = ["dedupKey"], unique = true),
    ],
)
data class NotificationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val appName: String,
    val title: String,
    val text: String,
    /** Message sender in chat notifications (null for regular notifications and own messages). */
    val sender: String?,
    val subText: String?,
    /** When the notification (or chat message) arrived. The list is sorted by this. */
    val postedAt: Long,
    /** Last time this row was seen or updated. Used for duplicate detection. */
    val updatedAt: Long,
    /** StatusBarNotification.key: stays the same while an app updates the same notification. */
    val notifKey: String,
    /** StatusBarNotification.postTime of the last post that touched this row. */
    val sbnPostTime: Long,
    /** Hash of package + title + text, to spot repeats of the same content. */
    val contentHash: String,
    /** Unique id of a chat message; null for regular notifications. */
    val dedupKey: String?,
    val isMessage: Boolean,
    /** File name of a picture copied from the notification (in [dev.noti.app.util.ImageStore]), or null. */
    val imagePath: String? = null,
    val imageWidth: Int? = null,
    val imageHeight: Int? = null,
)

/** The picture of a row, for attaching one to a row that was saved without it. */
data class ImageRef(val id: Long, val imagePath: String?)

/** An app whose notifications are not saved and not shown. Rows saved before it was excluded are kept, hidden. */
@Entity(tableName = "excluded_apps")
data class ExcludedApp(
    @PrimaryKey val packageName: String,
    val excludedAt: Long,
)

/**
 * A keyword (word or phrase). Notifications whose title, text or sender contain it show in the keywords tab.
 * [pattern] is the ready LIKE pattern ('%word%' with \ escaping), so queries can match it directly.
 */
@Entity(tableName = "keywords", indices = [Index(value = ["word"], unique = true)])
data class Keyword(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val word: String,
    val pattern: String,
    val createdAt: Long,
)

data class KeywordCount(
    val id: Long,
    val word: String,
    val count: Int,
)

/** '%text%' for LIKE ... ESCAPE '\', with %, _ and \ in the text matched literally. Null for blank text. */
fun likePattern(text: String): String? {
    val t = text.trim()
    if (t.isEmpty()) return null
    val escaped = t.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
    return "%$escaped%"
}

data class AppCount(
    val packageName: String,
    val appName: String,
    val count: Int,
)
