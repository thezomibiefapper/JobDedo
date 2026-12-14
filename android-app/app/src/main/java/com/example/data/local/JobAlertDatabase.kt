package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.model.AiBriefCacheEntity
import com.example.data.model.AiCycleForecastCacheEntity
import com.example.data.model.ExamFamilyEntity
import com.example.data.model.NoticeDateEntity
import com.example.data.model.NoticeEntity
import com.example.data.model.NoticeSourceEntity
import com.example.data.model.OrganisationEntity
import com.example.data.model.RevisionEntity
import com.example.data.model.ScanRunEntity
import com.example.data.model.SourceEntity
import com.example.data.model.WatchEntity

@Database(
    entities = [
        OrganisationEntity::class,
        ExamFamilyEntity::class,
        NoticeEntity::class,
        NoticeDateEntity::class,
        NoticeSourceEntity::class,
        RevisionEntity::class,
        SourceEntity::class,
        ScanRunEntity::class,
        WatchEntity::class,
        AiBriefCacheEntity::class,
        AiCycleForecastCacheEntity::class
    ],
    version = 5,
    exportSchema = false
)
abstract class JobAlertDatabase : RoomDatabase() {
    abstract fun dao(): JobAlertDao

    companion object {
        @Volatile
        private var INSTANCE: JobAlertDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE organisations ADD COLUMN sector TEXT NOT NULL DEFAULT 'central'")
                db.execSQL("ALTER TABLE exam_families ADD COLUMN sector TEXT NOT NULL DEFAULT 'central'")
                db.execSQL("ALTER TABLE exam_families ADD COLUMN stateCode TEXT")
                db.execSQL("ALTER TABLE exam_families ADD COLUMN qualificationLevel TEXT")
                db.execSQL("ALTER TABLE notices ADD COLUMN sector TEXT")
                db.execSQL("ALTER TABLE notices ADD COLUMN stateCode TEXT")
                db.execSQL("ALTER TABLE notices ADD COLUMN vacancies TEXT")
                db.execSQL("ALTER TABLE notices ADD COLUMN qualification TEXT")
                db.execSQL("ALTER TABLE notices ADD COLUMN advtNo TEXT")
                db.execSQL("ALTER TABLE notices ADD COLUMN location TEXT")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_organisations_sector_stateCode ON organisations(sector, stateCode)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_exam_families_sector_active ON exam_families(sector, active)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_exam_families_stateCode_active ON exam_families(stateCode, active)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_notices_sector_status ON notices(sector, status)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_notices_stateCode_status ON notices(stateCode, status)")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `ai_brief_cache` (
                        `cacheKey` TEXT NOT NULL,
                        `familyId` TEXT NOT NULL,
                        `examTitle` TEXT NOT NULL,
                        `eligibilityVerdict` TEXT NOT NULL,
                        `hiddenTrapsJson` TEXT NOT NULL,
                        `multiExamLeverage` TEXT NOT NULL,
                        `sprintPhasesJson` TEXT NOT NULL,
                        `modelUsed` TEXT NOT NULL,
                        `generatedAtLabel` TEXT NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`cacheKey`)
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `ai_cycle_forecast_cache` (
                        `cacheKey` TEXT NOT NULL,
                        `familyId` TEXT NOT NULL,
                        `examName` TEXT NOT NULL,
                        `lastNotificationSummary` TEXT NOT NULL,
                        `typicalReleaseMonths` TEXT NOT NULL,
                        `cycleFrequency` TEXT NOT NULL,
                        `nextExpectedWindow` TEXT NOT NULL,
                        `nextExpectedDateIso` TEXT NOT NULL,
                        `historicalNotesJson` TEXT NOT NULL,
                        `officialPortalHint` TEXT NOT NULL,
                        `modelUsed` TEXT NOT NULL,
                        `generatedAtLabel` TEXT NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`cacheKey`)
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notices ADD COLUMN applicationMode TEXT")
                db.execSQL("ALTER TABLE notices ADD COLUMN salaryHint TEXT")
                db.execSQL("ALTER TABLE notices ADD COLUMN ageLimitHint TEXT")
            }
        }

        fun getInstance(context: Context): JobAlertDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    JobAlertDatabase::class.java,
                    "jobalert_exam_hall.db"
                )
                    .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
