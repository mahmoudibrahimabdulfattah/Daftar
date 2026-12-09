package com.mk.daftar.core.database

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import com.mk.daftar.core.database.driver.DatabaseKeyAccess
import com.mk.daftar.core.database.driver.createSqlCipherDriver
import com.mk.daftar.core.database.schema.ValidationTriggersV5
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

/**
 * Schema version 5 on a real engine. A version four file with an investment and a cash entry is opened, so the
 * migration runs: the Thndr gold table and its triggers appear empty, every existing row is byte-identical, and the
 * triggers refuse invalid trades.
 */
class ThndrGoldMigrationTest {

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

    @Test
    fun aVersionFourFileGainsTheEmptyLedgerAndKeepsItsRecords() = inDatabase { path ->
        open(path).also { it.goldHoldingDao().observeAll().first() }.close()
        val before = withRawConnection(path) { connection ->
            ValidationTriggersV5.triggerNames.forEach { connection.execute("DROP TRIGGER IF EXISTS $it") }
            connection.execute("DROP TABLE thndr_gold_trades")
            connection.execute("PRAGMA user_version = 4")
            connection.execute(
                "INSERT INTO cash_balances (id, created_seconds, created_nanos, updated_seconds, updated_nanos, " +
                    "revision, name, kind, balance, currency, note) VALUES ('wallet', 1700000000, 0, 1700000000, 0, " +
                    "2, 'Wallet', 'WALLET', '7500', 'EGP', 'cash')",
            )
            connection.execute(
                "INSERT INTO investment_accounts (id, created_seconds, created_nanos, updated_seconds, " +
                    "updated_nanos, revision, provider_id, name, amount, value_as_of_seconds, value_as_of_nanos, " +
                    "note, converted_from_cash_id) VALUES ('inv', 1700000000, 0, 1700000000, 0, 1, 'eg.thndr', " +
                    "'Thndr', '50000.25', 1700000000, 0, NULL, NULL)",
            )
            existingRows(connection)
        }

        val db = open(path)
        assertEquals(emptyList(), db.thndrGoldTradeDao().observeAll().first())
        db.close()

        withRawConnection(path) { connection ->
            assertEquals(5L, connection.scalarLong("PRAGMA user_version"))
            assertEquals(before, existingRows(connection), "existing rows are byte-identical")
            val triggers = connection.names("SELECT name FROM sqlite_master WHERE type = 'trigger'").toSet()
            assertEquals(true, triggers.containsAll(ValidationTriggersV5.triggerNames))
            assertEquals(0L, connection.scalarLong("SELECT count(*) FROM thndr_gold_trades"))

            connection.execute(tradeSql("ok"))
            connection.execute(
                tradeSql(
                    "max",
                    price = "999999999.99",
                    grams = "999999.9999",
                    percent = "99.9999",
                    fee = "999998999890000.110000999999",
                    total = "1999998999780000.110001999999",
                ),
            )
            assertFails("an unknown kind") { connection.execute(tradeSql("k", kind = "HOLD")) }
            assertFails("a malformed date") { connection.execute(tradeSql("d1", tradedOn = "2026-10-1")) }
            assertFails("an impossible date") { connection.execute(tradeSql("d2", tradedOn = "2026-02-30")) }
            assertFails("a zero price") { connection.execute(tradeSql("p0", price = "0")) }
            assertFails("three price decimals") { connection.execute(tradeSql("p3", price = "1.001")) }
            assertFails("a price over the bound") { connection.execute(tradeSql("p9", price = "1000000000")) }
            assertFails("zero grams") { connection.execute(tradeSql("g0", grams = "0")) }
            assertFails("five gram decimals") { connection.execute(tradeSql("g5", grams = "1.00001")) }
            assertFails("grams over the bound") { connection.execute(tradeSql("g6", grams = "1000000")) }
            assertFails("a negative fee percent") { connection.execute(tradeSql("f1", percent = "-1")) }
            assertFails("a fee percent of 100") { connection.execute(tradeSql("f2", percent = "100")) }
            assertFails("a non-canonical total") { connection.execute(tradeSql("c1", total = "10150.0")) }
            assertFails("revision zero") { connection.execute(tradeSql("r0", revision = 0)) }
            assertFails("a duplicate id") { connection.execute(tradeSql("ok")) }
            assertFails("revision must step by one") {
                connection.execute("UPDATE thndr_gold_trades SET revision = 5 WHERE id = 'ok'")
            }
            connection.execute("UPDATE thndr_gold_trades SET revision = 2 WHERE id = 'ok'")
        }
    }

    private fun existingRows(connection: SQLiteConnection): List<String> = connection.names(
        "SELECT 'cash|' || id || '|' || created_seconds || '|' || revision || '|' || name || '|' || kind || '|' || " +
            "balance || '|' || currency || '|' || ifnull(note, '') FROM cash_balances UNION ALL " +
            "SELECT 'inv|' || id || '|' || revision || '|' || name || '|' || amount || '|' || " +
            "ifnull(provider_id, '') FROM investment_accounts ORDER BY 1",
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
