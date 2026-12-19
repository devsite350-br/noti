package dev.noti.app.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Schema history (exported to app/schemas). Never rebuild destructively: the history must survive updates.
 *  1: notifications
 *  2: + excluded_apps
 *  3: + keywords
 *  4: + notifications.imagePath / imageWidth / imageHeight
 */
@Database(
    entities = [NotificationEntity::class, ExcludedApp::class, Keyword::class],
    version = 4,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4),
    ],
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun notificationDao(): NotificationDao

    companion object {
        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "noti.db").build()
    }
}
