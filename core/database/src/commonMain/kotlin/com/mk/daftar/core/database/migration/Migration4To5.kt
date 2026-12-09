package com.mk.daftar.core.database.migration

import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import com.mk.daftar.core.database.schema.ValidationTriggersV5

/**
 * Version 4 to 5: the Thndr gold ledger. Creates `thndr_gold_trades` and its chronological index, then installs the
 * version five triggers. Existing tables are not touched and no rows are written. The shape must match
 * [com.mk.daftar.core.database.entity.ThndrGoldTradeEntity] exactly, because Room validates it when the file opens.
 */
internal object Migration4To5 : Migration(4, 5) {
    private val statements: List<String> = listOf(
        "CREATE TABLE IF NOT EXISTS `thndr_gold_trades` (" +
            "`id` TEXT NOT NULL, " +
            "`created_seconds` INTEGER NOT NULL, " +
            "`created_nanos` INTEGER NOT NULL, " +
            "`updated_seconds` INTEGER NOT NULL, " +
            "`updated_nanos` INTEGER NOT NULL, " +
            "`revision` INTEGER NOT NULL, " +
            "`kind` TEXT NOT NULL, " +
            "`traded_on` TEXT NOT NULL, " +
            "`price_per_gram` TEXT NOT NULL, " +
            "`grams` TEXT NOT NULL, " +
            "`fee_percent` TEXT NOT NULL, " +
            "`fee` TEXT NOT NULL, " +
            "`total` TEXT NOT NULL, " +
            "PRIMARY KEY(`id`))",
        "CREATE INDEX IF NOT EXISTS `index_thndr_gold_trades_traded_on_created_seconds_created_nanos_id` " +
            "ON `thndr_gold_trades` (`traded_on`, `created_seconds`, `created_nanos`, `id`)",
    )

    override fun migrate(connection: SQLiteConnection) {
        statements.forEach { connection.execute(it) }
        ValidationTriggersV5.statements.forEach { connection.execute(it) }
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
