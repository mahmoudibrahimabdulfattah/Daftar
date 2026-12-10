package com.mk.daftar.core.database

import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import com.mk.daftar.core.database.dao.BackupSnapshotDao
import com.mk.daftar.core.database.dao.BankAccountDao
import com.mk.daftar.core.database.dao.BankDao
import com.mk.daftar.core.database.dao.CashBalanceDao
import com.mk.daftar.core.database.dao.GoldHoldingDao
import com.mk.daftar.core.database.dao.InvestmentAccountDao
import com.mk.daftar.core.database.dao.ManualQuoteDao
import com.mk.daftar.core.database.dao.NetWorthPointDao
import com.mk.daftar.core.database.dao.PersonalNoteDao
import com.mk.daftar.core.database.dao.RemoteQuoteDao
import com.mk.daftar.core.database.dao.RestoreWriteDao
import com.mk.daftar.core.database.dao.ThndrGoldTradeDao
import com.mk.daftar.core.database.dao.ZakatPaymentDao
import com.mk.daftar.core.database.dao.ZakatYearDao
import com.mk.daftar.core.database.entity.BankAccountEntity
import com.mk.daftar.core.database.entity.BankEntity
import com.mk.daftar.core.database.entity.CashBalanceEntity
import com.mk.daftar.core.database.entity.GoldHoldingEntity
import com.mk.daftar.core.database.entity.InvestmentAccountEntity
import com.mk.daftar.core.database.entity.ManualQuoteEntity
import com.mk.daftar.core.database.entity.NetWorthPointEntity
import com.mk.daftar.core.database.entity.PersonalNoteEntity
import com.mk.daftar.core.database.entity.RemoteQuoteEntity
import com.mk.daftar.core.database.entity.ThndrGoldTradeEntity
import com.mk.daftar.core.database.entity.ZakatPaymentEntity
import com.mk.daftar.core.database.entity.ZakatTrackingEntity
import com.mk.daftar.core.database.entity.ZakatYearEntity

/** The private notebook database. Schema version 7, reached from earlier versions by [daftarMigrations]; there is no destructive fallback. */
@Database(
    entities = [
        GoldHoldingEntity::class,
        BankEntity::class,
        BankAccountEntity::class,
        CashBalanceEntity::class,
        ZakatPaymentEntity::class,
        PersonalNoteEntity::class,
        RemoteQuoteEntity::class,
        ManualQuoteEntity::class,
        ZakatYearEntity::class,
        ZakatTrackingEntity::class,
        InvestmentAccountEntity::class,
        ThndrGoldTradeEntity::class,
        NetWorthPointEntity::class,
    ],
    version = 7,
    exportSchema = true,
)
@ConstructedBy(DaftarDatabaseConstructor::class)
abstract class DaftarDatabase : RoomDatabase() {
    abstract fun goldHoldingDao(): GoldHoldingDao

    abstract fun bankDao(): BankDao

    abstract fun bankAccountDao(): BankAccountDao

    abstract fun cashBalanceDao(): CashBalanceDao

    abstract fun zakatPaymentDao(): ZakatPaymentDao

    abstract fun personalNoteDao(): PersonalNoteDao

    abstract fun remoteQuoteDao(): RemoteQuoteDao

    abstract fun manualQuoteDao(): ManualQuoteDao

    abstract fun backupSnapshotDao(): BackupSnapshotDao

    abstract fun restoreWriteDao(): RestoreWriteDao

    abstract fun zakatYearDao(): ZakatYearDao

    abstract fun investmentAccountDao(): InvestmentAccountDao

    abstract fun thndrGoldTradeDao(): ThndrGoldTradeDao

    abstract fun netWorthPointDao(): NetWorthPointDao
}

/** Room generates the implementation for each platform. */
@Suppress("KotlinNoActualForExpect", "NO_ACTUAL_FOR_EXPECT")
expect object DaftarDatabaseConstructor : RoomDatabaseConstructor<DaftarDatabase> {
    override fun initialize(): DaftarDatabase
}

/** The database file name, inside the platform's private, device-only directory. */
const val DAFTAR_DATABASE_FILE_NAME: String = "daftar.db"
