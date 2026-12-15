package com.smfta.appsbuild.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ProjectEntity::class,
        BuildEntity::class,
        ArtifactEntity::class,
        NotificationEntity::class,
        BuildQueueEntity::class,
        RepairPatchEntity::class,
        AiProviderEntity::class
    ],
    version = 6,
    exportSchema = false
)
abstract class SmftaDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao
    abstract fun buildDao(): BuildDao
    abstract fun artifactDao(): ArtifactDao
    abstract fun notificationDao(): NotificationDao
    abstract fun buildQueueDao(): BuildQueueDao
    abstract fun repairPatchDao(): RepairPatchDao
    abstract fun aiProviderDao(): AiProviderDao

    companion object {
        private val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS build_queue (id TEXT NOT NULL PRIMARY KEY, projectId TEXT NOT NULL, projectName TEXT NOT NULL, buildType TEXT NOT NULL, githubRepo TEXT NOT NULL, githubBranch TEXT NOT NULL, appName TEXT NOT NULL, packageName TEXT NOT NULL, versionName TEXT NOT NULL, versionCode TEXT NOT NULL, status TEXT NOT NULL, runId INTEGER NOT NULL, errorMessage TEXT NOT NULL, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL)")
            }
        }
        private val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS repair_patches (id TEXT NOT NULL PRIMARY KEY, githubRepo TEXT NOT NULL, baseBranch TEXT NOT NULL, repairBranch TEXT NOT NULL, filePath TEXT NOT NULL, originalSnippet TEXT NOT NULL, fixedSnippet TEXT NOT NULL, commitSha TEXT NOT NULL, status TEXT NOT NULL, createdAt INTEGER NOT NULL)")
            }
        }
        private val MIGRATION_3_4 = object : androidx.room.migration.Migration(3, 4) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE artifacts ADD COLUMN verified INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE artifacts ADD COLUMN sha256 TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE artifacts ADD COLUMN signingStatus TEXT NOT NULL DEFAULT 'UNVERIFIED'")
            }
        }
        private val MIGRATION_4_5 = object : androidx.room.migration.Migration(4, 5) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS ai_providers (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, providerType TEXT NOT NULL, baseUrl TEXT NOT NULL, modelName TEXT NOT NULL, createdAt INTEGER NOT NULL)")
            }
        }
        private val MIGRATION_5_6 = object : androidx.room.migration.Migration(5, 6) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE projects ADD COLUMN fileCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE projects ADD COLUMN folderCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE projects ADD COLUMN extractedSizeBytes INTEGER NOT NULL DEFAULT 0")
            }
        }
        @Volatile
        private var INSTANCE: SmftaDatabase? = null

        fun getInstance(context: Context): SmftaDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SmftaDatabase::class.java,
                    "smfta_apps_build.db"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6).build().also { INSTANCE = it }
            }
        }
    }
}
