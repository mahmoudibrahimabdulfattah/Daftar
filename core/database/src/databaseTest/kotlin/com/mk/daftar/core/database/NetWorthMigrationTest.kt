package com.mk.daftar.core.database

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import com.mk.daftar.core.database.driver.DatabaseKeyAccess
import com.mk.daftar.core.database.driver.createSqlCipherDriver
import com.mk.daftar.core.database.entity.NetWorthPointEntity
import com.mk.daftar.core.database.schema.ValidationTriggersV7
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

/**
 * Schema version 7 on a real engine. A version six file with a Thndr trade is opened, so the migration runs: the empty
 * `net_worth_points` table appears, every existing byte is unchanged, the version seven triggers are installed, an hour
 * and a day point may start at the same instant, and the triggers refuse a bad kind, a negative or non-canonical total
 * and a negative time.
 */
class NetWorthMigrationTest {

    private val key = ByteArray(32) { (0x70 + it).toByte() }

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

    private val tradeRow = "INSERT INTO thndr_gold_trades (id, created_seconds, created_nanos, updated_seconds, " +
        "updated_nanos, revision, kind, traded_on, price_per_gram, grams, fee_percent, fee, total, compare_buy_id) " +
        "VALUES ('b1', 1700000000, 5, 1700000001, 6, 2, 'BUY', '2026-11-01', '5000', '2', '1.5', '150', '10150', NULL)"

    private fun point(sql: String) = "INSERT INTO net_worth_points (kind, bucket_start, total, recorded_at) VALUES $sql"

    @Test
    fun aVersionSixFileGainsTheEmptyHistoryTableAndKeepsEveryRow() = inDatabase { path ->
        open(path).also { it.netWorthPointDao().observeAll().first() }.close()
        val before = withRawConnection(path) { connection ->
            ValidationTriggersV7.triggerNames.forEach { connection.execute("DROP TRIGGER IF EXISTS $it") }
            connection.execute("DROP TABLE net_worth_points")
            connection.execute(tradeRow)
            connection.execute("PRAGMA user_version = 6")
            tradeRows(connection)
        }

        val db = open(path)
        assertEquals(emptyList(), db.netWorthPointDao().observeAll().first())
        val dao = db.netWorthPointDao()
        val midnight = 1_700_000_000_000L
        dao.record(
            listOf(
                NetWorthPointEntity("HOUR", midnight, "100.5", 1),
                NetWorthPointEntity("DAY", midnight, "100.5", 1),
            ),
            hourCutoff = 0,
            dayCutoff = 0,
        )
        assertEquals(2, dao.observeAll().first().size)
        db.close()

        withRawConnection(path) { connection ->
            assertEquals(7L, connection.scalarLong("PRAGMA user_version"))
            assertEquals(before, tradeRows(connection), "existing rows are byte-identical")
            val triggers = connection.names("SELECT name FROM sqlite_master WHERE type = 'trigger'").toSet()
            assertTrue(triggers.containsAll(ValidationTriggersV7.triggerNames))
            assertFails("an unknown kind") { connection.execute(point("('WEEK', 1, '1', 1)")) }
            assertFails("a negative total") { connection.execute(point("('DAY', 2, '-1', 1)")) }
            assertFails("a non-canonical total") { connection.execute(point("('DAY', 3, '1.50', 1)")) }
            assertFails("three decimals") { connection.execute(point("('DAY', 4, '1.001', 1)")) }
            assertFails("a negative bucket") { connection.execute(point("('DAY', -1, '1', 1)")) }
            assertFails("a negative recorded time") { connection.execute(point("('DAY', 5, '1', -1)")) }
            assertFails("a duplicate bucket") { connection.execute(point("('DAY', $midnight, '1', 1)")) }
            connection.execute(point("('DAY', 6, '0', 1)"))
            assertFails("an update to a bad total") {
                connection.execute("UPDATE net_worth_points SET total = 'x' WHERE bucket_start = 6")
            }
        }
    }

    private fun tradeRows(connection: SQLiteConnection): List<String> = connection.names(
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
