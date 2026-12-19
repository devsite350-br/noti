package dev.noti.app.service

import android.app.Notification
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import dev.noti.app.data.NotificationDao
import dev.noti.app.data.NotificationEntity
import dev.noti.app.util.AppInfoCache
import dev.noti.app.util.ImageStore
import dev.noti.app.util.Prefs
import java.security.MessageDigest

/**
 * Turns a posted notification into rows in the database, without duplicates.
 *
 * Duplicates come from three places:
 *  1. Chat apps (WhatsApp, Telegram, SMS) re-post the same notification with all unread
 *     messages each time a new one arrives. We save each chat message once, by its own
 *     timestamp + sender + text.
 *  2. Apps updating the same notification (same key) with the same or growing text.
 *     Same text -> skipped. Text that contains the old text -> the old row is updated.
 *  3. Apps cancelling and re-posting identical content under a new key within minutes.
 *
 * Pictures (a photo in a chat message, a big picture in a regular notification) are copied
 * while the notification is showing, because the posting app's permission to read them ends
 * when it goes away. A row saved without its picture gets it later if the picture shows up.
 *
 * Called from one coroutine at a time (the service holds a lock), so check-then-insert is safe.
 */
class NotificationRecorder(
    private val dao: NotificationDao,
    private val appInfo: AppInfoCache,
    private val images: ImageStore,
    private val prefs: Prefs,
    private val ownPackage: String,
) {

    suspend fun record(sbn: StatusBarNotification) {
        val pkg = sbn.packageName ?: return
        if (pkg == ownPackage) return
        // The user turned this app off in "choose apps".
        if (dao.isExcluded(pkg)) return
        val n = sbn.notification ?: return

        // Group summaries repeat what the child notifications already say.
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        // Ongoing notifications (music, downloads, navigation, "checking for messages")
        // update constantly and are not real events.
        if (n.flags and (Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE) != 0) return

        val extras = n.extras ?: return
        val appName = appInfo.label(pkg)
        val now = System.currentTimeMillis()

        val messaging = runCatching {
            NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)
        }.getOrNull()

        if (messaging != null && messaging.messages.isNotEmpty()) {
            recordMessages(sbn, pkg, appName, extras, messaging, now)
        } else {
            recordRegular(sbn, pkg, appName, extras, now)
        }
    }

    private suspend fun recordMessages(
        sbn: StatusBarNotification,
        pkg: String,
        appName: String,
        extras: Bundle,
        style: NotificationCompat.MessagingStyle,
        now: Long,
    ) {
        val rawTitle = style.conversationTitle?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            ?: extras.text(Notification.EXTRA_TITLE)
            ?: appName
        val title = cleanConversationTitle(rawTitle)

        for (message in style.messages) {
            val text = message.text?.toString()?.trim().orEmpty()
            val imageUri = message.dataUri?.takeIf { message.dataMimeType?.startsWith("image/") == true }
            if (text.isEmpty() && imageUri == null) continue
            val sender = message.person?.name?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            val time = if (message.timestamp > 0) message.timestamp else sbn.postTime
            val dedupKey = hash("msg", pkg, sender.orEmpty(), time.toString(), normalize(text))

            val id = dao.insert(
                NotificationEntity(
                    packageName = pkg,
                    appName = appName,
                    title = title,
                    text = text,
                    sender = sender,
                    subText = null,
                    postedAt = time,
                    updatedAt = now,
                    notifKey = sbn.key,
                    sbnPostTime = sbn.postTime,
                    contentHash = hash(pkg, normalize(title), normalize(text)),
                    dedupKey = dedupKey,
                    isMessage = true,
                )
            )
            if (imageUri != null && prefs.saveImages) attachMessageImage(id, dedupKey, imageUri)
        }
    }

    /** [insertedId] is -1 when the message was already saved; then the picture is added only if it has none. */
    private suspend fun attachMessageImage(insertedId: Long, dedupKey: String, uri: Uri) {
        val rowId = if (insertedId != -1L) {
            insertedId
        } else {
            val existing = dao.imageByDedupKey(dedupKey) ?: return
            if (existing.imagePath != null) return
            existing.id
        }
        images.saveUri(uri)?.let { store(rowId, it) }
    }

    /** Copies the big picture of a regular notification into row [id], unless the row has one. */
    private suspend fun attachPicture(id: Long, currentPath: String?, extras: Bundle) {
        if (id == -1L || currentPath != null || !prefs.saveImages) return
        val saved = when (val picture = picture(extras)) {
            is Bitmap -> images.saveBitmap(picture)
            is Icon -> images.saveIcon(picture)
            else -> null
        } ?: return
        store(id, saved)
    }

    private suspend fun store(id: Long, saved: ImageStore.Saved) {
        try {
            dao.setImage(id, saved.name, saved.width, saved.height)
        } catch (e: Exception) {
            images.delete(saved.name)
            throw e
        }
    }

    /** BigPictureStyle picture: a Bitmap, or on Android 12+ maybe an Icon. */
    @Suppress("DEPRECATION")
    private fun picture(extras: Bundle): Any? = runCatching {
        extras.get(Notification.EXTRA_PICTURE)
            ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) extras.get(Notification.EXTRA_PICTURE_ICON) else null
    }.getOrNull()

    private suspend fun recordRegular(
        sbn: StatusBarNotification,
        pkg: String,
        appName: String,
        extras: Bundle,
        now: Long,
    ) {
        val title = (extras.text(Notification.EXTRA_TITLE_BIG) ?: extras.text(Notification.EXTRA_TITLE)).orEmpty()
        val text = fullText(extras)
        if (title.isEmpty() && text.isEmpty()) return
        val subText = extras.text(Notification.EXTRA_SUB_TEXT) ?: extras.text(Notification.EXTRA_SUMMARY_TEXT)

        val normTitle = normalize(title)
        val normText = normalize(text)
        val contentHash = hash(pkg, normTitle, normText)

        val last = dao.latestByKey(pkg, sbn.key)
        if (last != null) {
            // The exact same post seen again (e.g. re-reading active notifications after a restart).
            if (last.sbnPostTime == sbn.postTime) {
                attachPicture(last.id, last.imagePath, extras)
                return
            }

            if (now - last.updatedAt < SAME_KEY_WINDOW_MS) {
                val oldText = normalize(last.text)
                when {
                    // Same content re-posted.
                    last.contentHash == contentHash -> {
                        dao.touch(last.id, now, sbn.postTime)
                        attachPicture(last.id, last.imagePath, extras)
                        return
                    }
                    // Text grew (e.g. "1 new message" list getting longer): keep one row, with the full text.
                    oldText.isNotEmpty() && normText.contains(oldText) -> {
                        dao.updateContent(last.id, title, text, subText, sbn.postTime, now, sbn.postTime, contentHash)
                        attachPicture(last.id, last.imagePath, extras)
                        return
                    }
                    // Text shrank but is part of what we already saved.
                    normText.isNotEmpty() && oldText.contains(normText) && normTitle == normalize(last.title) -> {
                        dao.touch(last.id, now, sbn.postTime)
                        attachPicture(last.id, last.imagePath, extras)
                        return
                    }
                }
            }
        }

        if (dao.existsSameContentSince(pkg, contentHash, now - SAME_CONTENT_WINDOW_MS)) return

        val id = dao.insert(
            NotificationEntity(
                packageName = pkg,
                appName = appName,
                title = title,
                text = text,
                sender = null,
                subText = subText,
                postedAt = sbn.postTime,
                updatedAt = now,
                notifKey = sbn.key,
                sbnPostTime = sbn.postTime,
                contentHash = contentHash,
                dedupKey = null,
                isMessage = false,
            )
        )
        attachPicture(id, null, extras)
    }

    /** The longest of: big text, inbox lines, regular text. */
    private fun fullText(extras: Bundle): String {
        val big = extras.text(Notification.EXTRA_BIG_TEXT)
        val normal = extras.text(Notification.EXTRA_TEXT)
        val lines = runCatching { extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES) }.getOrNull()
            ?.mapNotNull { it?.toString()?.trim()?.takeIf(String::isNotEmpty) }
            ?.takeIf { it.isNotEmpty() }
            ?.joinToString("\n")
        return listOfNotNull(big, lines, normal).maxByOrNull { it.length }.orEmpty()
    }

    private fun Bundle.text(key: String): String? =
        runCatching { getCharSequence(key) }.getOrNull()?.toString()?.trim()?.takeIf { it.isNotEmpty() }

    companion object {
        private const val SAME_KEY_WINDOW_MS = 12 * 60 * 60 * 1000L
        private const val SAME_CONTENT_WINDOW_MS = 10 * 60 * 1000L

        private val BIDI_MARKS = Regex("[\u200E\u200F\u202A-\u202E\u2066-\u2069]")
        private val SPACES = Regex("\\s+")
        // "Family (3 messages)" / "משפחה (3 הודעות)" -> "Family" / "משפחה"
        private val COUNT_SUFFIX = Regex("\\s*[(\\[]\\s*\\d+[^)\\]]*[)\\]]\\s*$")

        fun normalize(s: String): String = s.replace(BIDI_MARKS, "").replace(SPACES, " ").trim()

        fun cleanConversationTitle(title: String): String =
            title.replace(COUNT_SUFFIX, "").trim().ifEmpty { title }

        fun hash(vararg parts: String): String {
            val digest = MessageDigest.getInstance("SHA-1")
                .digest(parts.joinToString("\u0001").toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }
    }
}
