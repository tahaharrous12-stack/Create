package com.create.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Registro central de migraciones.
 * v1 → v2: tablas providers, api_keys (cifradas) y models (bloque B).
 */
object CreateMigrations {

    val MIGRATION_1_2: Migration = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `providers` (" +
                    "`id` TEXT NOT NULL, `type` TEXT NOT NULL, `name` TEXT NOT NULL, `baseUrl` TEXT, " +
                    "`enabled` INTEGER NOT NULL, `rank` INTEGER NOT NULL, `preset` TEXT, " +
                    "`createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `api_keys` (" +
                    "`id` TEXT NOT NULL, `providerId` TEXT NOT NULL, `label` TEXT NOT NULL, " +
                    "`fingerprint` TEXT NOT NULL, `ciphertextB64` TEXT NOT NULL, `ivB64` TEXT NOT NULL, " +
                    "`status` TEXT NOT NULL, `lastErrorCategory` TEXT, `lastErrorAt` INTEGER, `createdAt` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`id`), " +
                    "FOREIGN KEY(`providerId`) REFERENCES `providers`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_api_keys_providerId` ON `api_keys` (`providerId`)")
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_api_keys_providerId_fingerprint` ON `api_keys` (`providerId`, `fingerprint`)",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `models` (" +
                    "`rowId` INTEGER PRIMARY KEY AUTOINCREMENT, `providerId` TEXT NOT NULL, `modelId` TEXT NOT NULL, " +
                    "`displayName` TEXT NOT NULL, `modality` TEXT NOT NULL, `capabilities` TEXT NOT NULL, " +
                    "`contextTokens` INTEGER NOT NULL, `inputPricePer1M` REAL, `outputPricePer1M` REAL, " +
                    "`rank` INTEGER NOT NULL, `enabled` INTEGER NOT NULL, `rankEdited` INTEGER NOT NULL, " +
                    "FOREIGN KEY(`providerId`) REFERENCES `providers`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_models_providerId` ON `models` (`providerId`)")
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_models_providerId_modelId` ON `models` (`providerId`, `modelId`)",
            )
        }
    }

    val ALL: Array<Migration> = arrayOf(MIGRATION_1_2)
}
