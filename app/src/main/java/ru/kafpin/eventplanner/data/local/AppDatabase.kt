package ru.kafpin.eventplanner.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import ru.kafpin.eventplanner.data.local.dao.EventDao
import ru.kafpin.eventplanner.data.local.entity.CachedEventEntity

/**
 * Основная база данных приложения на базе SQLite (Room).
 */
@Database(entities = [CachedEventEntity::class, ru.kafpin.eventplanner.data.local.entity.CachedEventSection::class], version = 3, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {

    abstract fun eventDao(): EventDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val migration1To2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Записи версии 1 не привязаны к аккаунту. Кэш заполняется заново после входа.
                db.execSQL("DROP TABLE cached_events")
                db.execSQL(
                    """
                    CREATE TABLE cached_events (
                        ownerId INTEGER NOT NULL,
                        eventId INTEGER NOT NULL,
                        title TEXT NOT NULL,
                        description TEXT,
                        status TEXT NOT NULL,
                        eventTypeName TEXT NOT NULL,
                        creatorName TEXT NOT NULL,
                        finalDate TEXT,
                        finalLocation TEXT,
                        createdAt TEXT NOT NULL,
                        memberRole TEXT,
                        PRIMARY KEY (ownerId, eventId)
                    )
                    """.trimIndent()
                )
            }
        }

        private val migration2To3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""CREATE TABLE cached_event_sections (
                    ownerId INTEGER NOT NULL, eventId INTEGER NOT NULL,
                    section TEXT NOT NULL, payload TEXT NOT NULL,
                    PRIMARY KEY (ownerId, eventId, section)
                )""")
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "event_planner_local.db"
                ).addMigrations(migration1To2, migration2To3).build().also { INSTANCE = it }
            }
        }
    }
}
