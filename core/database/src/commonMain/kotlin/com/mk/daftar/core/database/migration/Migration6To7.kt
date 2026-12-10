package com.mk.daftar.core.database.migration

import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import com.mk.daftar.core.database.schema.ValidationTriggersV7

/**
 * Version 6 to 7: the net-worth history. Creates `net_worth_points`, empty (history starts with this version), then
 * installs the version seven triggers. Existing tables are not touched. The shape must match
 * [com.mk.daftar.core.database.entity.NetWorthPointEntity] exactly, because Room validates it when the file opens.
 */
internal object Migration6To7 : Migration(6, 7) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execute(
            "CREATE TABLE IF NOT EXISTS `net_worth_points` (" +
                "`kind` TEXT NOT NULL, " +
                "`bucket_start` INTEGER NOT NULL, " +
                "`total` TEXT NOT NULL, " +
                "`recorded_at` INTEGER NOT NULL, " +
                "PRIMARY KEY(`kind`, `bucket_start`))",
        )
        ValidationTriggersV7.statements.forEach { connection.execute(it) }
    }
}

private fun SQLiteConnection.execute(sql: String) {
    prepare(sql).use { statement: SQLiteStatement -> statement.step() }
}

private inline fun <T> SQLiteStatement.use(block: (SQLiteStatement) -> T): T {
    try {
        return block(this)
    } finally {
        close()
    }
}
