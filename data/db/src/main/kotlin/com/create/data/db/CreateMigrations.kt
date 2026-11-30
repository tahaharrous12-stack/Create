package com.create.data.db

import androidx.room.migration.Migration

/**
 * Registro central de migraciones. El bloque B añadirá la AutoMigration(1 → 2)
 * con las tablas de proveedores, claves cifradas y catálogo de modelos.
 */
object CreateMigrations {

    val ALL: Array<Migration> = emptyArray()
}
