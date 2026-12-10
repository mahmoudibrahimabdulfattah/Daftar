package com.mk.daftar.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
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

/** Every stored row of one snapshot, read inside one transaction so no write can fall between two tables. */
data class BackupRows(
    val goldHoldings: List<GoldHoldingEntity>,
    val banks: List<BankEntity>,
    val bankAccounts: List<BankAccountEntity>,
    val cashBalances: List<CashBalanceEntity>,
    val zakatPayments: List<ZakatPaymentEntity>,
    val personalNotes: List<PersonalNoteEntity>,
    val remoteQuotes: List<RemoteQuoteEntity>,
    val manualQuotes: List<ManualQuoteEntity>,
    val zakatYears: List<ZakatYearEntity>,
    val zakatTracking: List<ZakatTrackingEntity>,
    val investmentAccounts: List<InvestmentAccountEntity>,
    val thndrGoldTrades: List<ThndrGoldTradeEntity>,
    val netWorthPoints: List<NetWorthPointEntity>,
)

/** The read side of a backup. It only reads; writes never go through this DAO. */
@Dao
abstract class BackupSnapshotDao {
    /** One transaction over all thirteen tables. Room runs it on the write connection, so the rows agree with each other. */
    @Transaction
    open suspend fun readAll(): BackupRows = BackupRows(
        goldHoldings = goldHoldings(),
        banks = banks(),
        bankAccounts = bankAccounts(),
        cashBalances = cashBalances(),
        zakatPayments = zakatPayments(),
        personalNotes = personalNotes(),
        remoteQuotes = remoteQuotes(),
        manualQuotes = manualQuotes(),
        zakatYears = zakatYears(),
        zakatTracking = zakatTracking(),
        investmentAccounts = investmentAccounts(),
        thndrGoldTrades = thndrGoldTrades(),
        netWorthPoints = netWorthPoints(),
    )

    @Query("SELECT * FROM gold_holdings ORDER BY id ASC")
    protected abstract suspend fun goldHoldings(): List<GoldHoldingEntity>

    @Query("SELECT * FROM banks ORDER BY id ASC")
    protected abstract suspend fun banks(): List<BankEntity>

    @Query("SELECT * FROM bank_accounts ORDER BY id ASC")
    protected abstract suspend fun bankAccounts(): List<BankAccountEntity>

    @Query("SELECT * FROM cash_balances ORDER BY id ASC")
    protected abstract suspend fun cashBalances(): List<CashBalanceEntity>

    @Query("SELECT * FROM zakat_payments ORDER BY id ASC")
    protected abstract suspend fun zakatPayments(): List<ZakatPaymentEntity>

    @Query("SELECT * FROM personal_notes ORDER BY id ASC")
    protected abstract suspend fun personalNotes(): List<PersonalNoteEntity>

    @Query("SELECT * FROM remote_quotes ORDER BY quote_key ASC, provider ASC")
    protected abstract suspend fun remoteQuotes(): List<RemoteQuoteEntity>

    @Query("SELECT * FROM manual_quotes ORDER BY quote_key ASC")
    protected abstract suspend fun manualQuotes(): List<ManualQuoteEntity>

    @Query("SELECT * FROM zakat_years ORDER BY hijri_year ASC")
    protected abstract suspend fun zakatYears(): List<ZakatYearEntity>

    @Query("SELECT * FROM zakat_tracking WHERE id = 1")
    protected abstract suspend fun zakatTracking(): List<ZakatTrackingEntity>

    @Query("SELECT * FROM investment_accounts ORDER BY id ASC")
    protected abstract suspend fun investmentAccounts(): List<InvestmentAccountEntity>

    @Query("SELECT * FROM thndr_gold_trades ORDER BY id ASC")
    protected abstract suspend fun thndrGoldTrades(): List<ThndrGoldTradeEntity>

    @Query("SELECT * FROM net_worth_points ORDER BY kind ASC, bucket_start ASC")
    protected abstract suspend fun netWorthPoints(): List<NetWorthPointEntity>
}
