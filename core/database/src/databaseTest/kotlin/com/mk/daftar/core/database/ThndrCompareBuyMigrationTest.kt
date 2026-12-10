package com.mk.daftar.core.database

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import com.mk.daftar.core.database.dao.LedgerWrite
import com.mk.daftar.core.database.driver.DatabaseKeyAccess
import com.mk.daftar.core.database.driver.createSqlCipherDriver
import com.mk.daftar.core.database.entity.ThndrGoldTradeEntity
import com.mk.daftar.core.database.schema.ValidationTriggersV5
import com.mk.daftar.core.database.schema.ValidationTriggersV6
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

/**
 * Schema version 6 on a real engine. A version five file with a buy and sells is opened, so the migration runs: the
 * nullable `compare_buy_id` column appears null on every row, every existing byte is unchanged, the version six triggers
 * are installed, and a version six sale with a buy id round-trips and survives that buy being deleted.
 */
class ThndrCompareBuyMigrationTest {

    private val key = ByteArray(32) { (0x60 + it).toByte() }

    private fun keyOf(bytes: ByteArray) = object : DatabaseKeyAccess {
        override fun <R> useKey(block: (ByteArray) -> R): R = block(bytes.copyOf())
    }

    private fun open(path: String): DaftarDatabase = buildDaftarDatabase(
        testDatabaseBuilder(path),
        createSqlCipherDriver(keyOf(key)),
    )

    private fun inDatabase(block: suspend (path: String) -> Unit) = runTest {
        val path = TestStorage.newDatabasePath()
        try {
            block(path)
        } finally {
            TestStorage.deleteDatabase(path)
        }
    }

    private fun <R> withRawConnection(path: String, block: (SQLiteConnection) -> R): R {
        val connection = createSqlCipherDriver(keyOf(key)).open(path)
        try {
            return block(connection)
        } finally {
            connection.close()
        }
    }

    private fun tradeSql(
        id: String = "t",
        kind: String = "BUY",
        tradedOn: String = "2026-10-12",
        price: String = "5000",
        grams: String = "2",
        percent: String = "1.5",
        fee: String = "150",
        total: String = "10150",
        revision: Int = 1,
    ) = "INSERT INTO thndr_gold_trades (id, created_seconds, created_nanos, updated_seconds, updated_nanos, " +
        "revision, kind, traded_on, price_per_gram, grams, fee_percent, fee, total) VALUES ('$id', 1700000000, 0, " +
        "1700000000, 0, $revision, '$kind', '$tradedOn', '$price', '$grams', '$percent', '$fee', '$total')"

    private val columns = "id, created_seconds, created_nanos, updated_seconds, updated_nanos, revision, kind, " +
        "traded_on, price_per_gram, grams, fee_percent, fee, total"

    private fun versionFiveRow(
        id: String,
        kind: String,
        price: String,
        grams: String,
        percent: String,
        fee: String,
        total: String,
        date: String,
    ) = "INSERT INTO thndr_gold_trades ($columns) VALUES ('$id', 1700000000, 5, 1700000001, 6, 2, '$kind', '$date', " +
        "'$price', '$grams', '$percent', '$fee', '$total')"

    private fun entity(id: String, kind: String, price: String, grams: String, total: String, compare: String?) =
        ThndrGoldTradeEntity(
            id = id, createdSeconds = 1_700_000_000, createdNanos = 0, updatedSeconds = 1_700_000_000, updatedNanos = 0,
            revision = 1, kind = kind, tradedOn = "2026-11-20", pricePerGram = price, grams = grams, feePercent = "0",
            fee = "0", total = total, compareBuyId = compare,
        )

    @Test
    fun aVersionFiveFileGainsTheNullCompareColumnAndKeepsEveryTrade() = inDatabase { path ->
        open(path).also { it.thndrGoldTradeDao().observeAll().first() }.close()
        val before = withRawConnection(path) { connection ->
            ValidationTriggersV6.triggerNames.forEach { connection.execute("DROP TRIGGER IF EXISTS $it") }
            ValidationTriggersV5.triggerNames.forEach { connection.execute("DROP TRIGGER IF EXISTS $it") }
            connection.execute("DROP TABLE thndr_gold_trades")
            connection.execute(
                "CREATE TABLE `thndr_gold_trades` (`id` TEXT NOT NULL, `created_seconds` INTEGER NOT NULL, " +
                    "`created_nanos` INTEGER NOT NULL, `updated_seconds` INTEGER NOT NULL, " +
                    "`updated_nanos` INTEGER NOT NULL, `revision` INTEGER NOT NULL, `kind` TEXT NOT NULL, " +
                    "`traded_on` TEXT NOT NULL, `price_per_gram` TEXT NOT NULL, `grams` TEXT NOT NULL, " +
                    "`fee_percent` TEXT NOT NULL, `fee` TEXT NOT NULL, `total` TEXT NOT NULL, PRIMARY KEY(`id`))",
            )
            connection.execute(
                "CREATE INDEX IF NOT EXISTS `index_thndr_gold_trades_traded_on_created_seconds_created_nanos_id` " +
                    "ON `thndr_gold_trades` (`traded_on`, `created_seconds`, `created_nanos`, `id`)",
            )
            ValidationTriggersV5.statements.forEach { connection.execute(it) }
            connection.execute(versionFiveRow("b1", "BUY", "5000", "2", "1.5", "150", "10150", "2026-11-01"))
            connection.execute(versionFiveRow("s1", "SELL", "5100", "1", "0", "0", "5100", "2026-11-10"))
            connection.execute(versionFiveRow("s2", "SELL", "5200", "0.5", "0", "0", "2600", "2026-11-12"))
            connection.execute("PRAGMA user_version = 5")
            rows(connection)
        }

        val db = open(path)
        val migrated = db.thndrGoldTradeDao().observeAll().first()
        assertEquals(listOf("b1", "s1", "s2"), migrated.map { it.id })
        assertEquals(listOf(null, null, null), migrated.map { it.compareBuyId })
        // A version six sale compares with a buy, and keeps the id after that buy is gone.
        val dao = db.thndrGoldTradeDao()
        assertEquals(LedgerWrite.WRITTEN, dao.insertIfHolds(entity("s3", "SELL", "5300", "0.5", "2650", "b1")))
        assertEquals("b1", dao.get("s3")?.compareBuyId)
        db.close()

        withRawConnection(path) { connection ->
            assertEquals(6L, connection.scalarLong("PRAGMA user_version"))
            assertEquals(before, rows(connection).take(before.size), "existing rows are byte-identical")
            assertEquals(
                0L,
                connection.scalarLong(
                    "SELECT count(*) FROM thndr_gold_trades WHERE id <> 's3' AND compare_buy_id IS NOT NULL",
                ),
            )
            val triggers = connection.names("SELECT name FROM sqlite_master WHERE type = 'trigger'").toSet()
            val expected = ValidationTriggersV5.triggerNames + ValidationTriggersV6.triggerNames
            assertEquals(true, triggers.containsAll(expected))
            assertFails("a buy with a compare id") {
                connection.execute(
                    "INSERT INTO thndr_gold_trades ($columns, compare_buy_id) VALUES ('b2', 1700000000, 0, " +
                        "1700000000, 0, 1, 'BUY', '2026-11-02', '5000', '2', '1.5', '150', '10150', 'b1')",
                )
            }
            assertFails("a blank compare id") {
                connection.execute("UPDATE thndr_gold_trades SET revision = 3, compare_buy_id = ' ' WHERE id = 's3'")
            }
            // No foreign key: deleting the buy leaves the sale and its stored id untouched.
            connection.execute("DELETE FROM thndr_gold_trades WHERE id = 'b1'")
            assertEquals(
                "b1",
                connection.names("SELECT compare_buy_id FROM thndr_gold_trades WHERE id = 's3'").single(),
            )
        }
    }

    private fun rows(connection: SQLiteConnection): List<String> = connection.names(
        "SELECT id || '|' || created_seconds || '|' || created_nanos || '|' || updated_seconds || '|' || " +
            "updated_nanos || '|' || revision || '|' || kind || '|' || traded_on || '|' || price_per_gram || '|' || " +
            "grams || '|' || fee_percent || '|' || fee || '|' || total FROM thndr_gold_trades ORDER BY id",
    )

    private fun SQLiteConnection.execute(sql: String) {
        prepare(sql).use { statement -> statement.step() }
    }

    private fun SQLiteConnection.names(sql: String): List<String> = prepare(sql).use { statement ->
        buildList { while (statement.step()) add(statement.getText(0)) }
    }

    private fun SQLiteConnection.scalarLong(sql: String): Long = prepare(sql).use { statement ->
        check(statement.step())
        statement.getLong(0)
    }

    private inline fun <T> SQLiteStatement.use(block: (SQLiteStatement) -> T): T = try {
        block(this)
    } finally {
        close()
    }
}
