package com.mk.daftar.core.database.migration

import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import com.mk.daftar.core.database.schema.ValidationTriggersV6

/**
 * Version 5 to 6: the buy a Thndr gold sale is compared with. Adds the nullable `compare_buy_id` column, so every
 * existing row keeps its bytes and gets null (a sale with null compares with the latest earlier buy), then installs
 * the version six triggers. The column has no foreign key: a deleted buy leaves the sale intact.
 */
internal object Migration5To6 : Migration(5, 6) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execute("ALTER TABLE `thndr_gold_trades` ADD COLUMN `compare_buy_id` TEXT")
        ValidationTriggersV6.statements.forEach { connection.execute(it) }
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
