package com.fieldexplorer.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.fieldexplorer.data.local.dao.BlockOptionDao
import com.fieldexplorer.data.local.dao.DatasetImportDao
import com.fieldexplorer.data.local.dao.FieldDataDao
import com.fieldexplorer.data.local.dao.ReportDao
import com.fieldexplorer.data.local.entity.BlockOptionEntity
import com.fieldexplorer.data.local.entity.DatasetImportEntity
import com.fieldexplorer.data.local.entity.FieldDataEntity
import com.fieldexplorer.data.local.entity.ReportEntity
import com.fieldexplorer.data.local.entity.ReportPhotoEntity

@Database(
    entities = [
        FieldDataEntity::class,
        ReportEntity::class,
        ReportPhotoEntity::class,
        DatasetImportEntity::class,
        BlockOptionEntity::class,
    ],
    version = 5,
    exportSchema = false,
)
@TypeConverters(RoomTypeConverters::class)
abstract class FieldExplorerDatabase : RoomDatabase() {
    abstract fun fieldDataDao(): FieldDataDao
    abstract fun reportDao(): ReportDao
    abstract fun datasetImportDao(): DatasetImportDao
    abstract fun blockOptionDao(): BlockOptionDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    ALTER TABLE reports
                    ADD COLUMN criteria TEXT NOT NULL DEFAULT ''
                    """.trimIndent(),
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS block_options (
                        value TEXT NOT NULL PRIMARY KEY,
                        sourceImportId TEXT NOT NULL
                    )
                    """.trimIndent(),
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS field_data (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        imagePath TEXT NOT NULL,
                        latitude REAL NOT NULL,
                        longitude REAL NOT NULL,
                        accuracy REAL NOT NULL,
                        timestamp INTEGER NOT NULL,
                        status TEXT NOT NULL,
                        parentId INTEGER,
                        category TEXT,
                        description TEXT,
                        actionPlan TEXT,
                        block TEXT
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_field_data_status ON field_data(status)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_field_data_parentId ON field_data(parentId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_field_data_timestamp ON field_data(timestamp)")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    ALTER TABLE reports
                    ADD COLUMN captureStatus TEXT NOT NULL DEFAULT 'COMPLETED'
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    ALTER TABLE reports
                    ADD COLUMN imagePath TEXT NOT NULL DEFAULT ''
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    ALTER TABLE reports
                    ADD COLUMN timestamp INTEGER NOT NULL DEFAULT 0
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    ALTER TABLE reports
                    ADD COLUMN accuracy REAL NOT NULL DEFAULT 0
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_reports_captureStatus ON reports(captureStatus)")
            }
        }
    }
}
