package dev.noti.app

import android.app.Application
import android.content.Context
import dev.noti.app.data.AppDatabase
import dev.noti.app.util.AppInfoCache
import dev.noti.app.util.ImageStore
import dev.noti.app.util.Prefs
import dev.noti.app.util.Retention

class NotiApp : Application() {
    val database: AppDatabase by lazy { AppDatabase.build(this) }
    val appInfo: AppInfoCache by lazy { AppInfoCache(this) }
    val prefs: Prefs by lazy { Prefs(this) }
    val images: ImageStore by lazy { ImageStore(this) }
    val retention: Retention by lazy { Retention(database.notificationDao(), prefs, images) }
}

val Context.notiApp: NotiApp
    get() = applicationContext as NotiApp
