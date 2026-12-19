package dev.noti.app.util

import android.content.Context

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("prefs", Context.MODE_PRIVATE)

    var onboardingDone: Boolean
        get() = sp.getBoolean("onboarding_done", false)
        set(value) = sp.edit().putBoolean("onboarding_done", value).apply()

    /** The user said they turned on Autostart (used when the phone does not let us check). */
    var autostartConfirmed: Boolean
        get() = sp.getBoolean("autostart_confirmed", false)
        set(value) = sp.edit().putBoolean("autostart_confirmed", value).apply()

    /** Delete notifications older than this many days. 0 = never. */
    var autoDeleteDays: Int
        get() = sp.getInt("auto_delete_days", 0)
        set(value) = sp.edit().putInt("auto_delete_days", value).apply()

    /** When auto-deleting, keep notifications that match a keyword. */
    var keepKeywordMatches: Boolean
        get() = sp.getBoolean("keep_keyword_matches", false)
        set(value) = sp.edit().putBoolean("keep_keyword_matches", value).apply()

    /** Copy pictures from notifications (photos in chats and so on). */
    var saveImages: Boolean
        get() = sp.getBoolean("save_images", true)
        set(value) = sp.edit().putBoolean("save_images", value).apply()

    var lastCleanupAt: Long
        get() = sp.getLong("last_cleanup_at", 0L)
        set(value) = sp.edit().putLong("last_cleanup_at", value).apply()
}
