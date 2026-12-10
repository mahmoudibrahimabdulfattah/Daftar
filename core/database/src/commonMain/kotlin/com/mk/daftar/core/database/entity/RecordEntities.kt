package com.mk.daftar.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/*
 * Schema version 1 tables, plus the version 2 annual declarations and the payment year link (ZakatYearEntity, ZakatTrackingEntity). Every column is NOT NULL unless it is nullable below. Instants are stored as seconds and
 * nanoseconds, enums by name, decimals as canonical text, and dates as ISO text. Room annotations carry the keys and
 * indexes; enum membership, timestamp ordering, revisions and numeric text are enforced by the validation triggers.
 */

@Entity(
    tableName = "gold_holdings",
    indices = [Index(value = ["created_seconds", "created_nanos", "id"])],
)
data class GoldHoldingEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "created_seconds") val createdSeconds: Long,
    @ColumnInfo(name = "created_nanos") val createdNanos: Int,
    @ColumnInfo(name = "updated_seconds") val updatedSeconds: Long,
    @ColumnInfo(name = "updated_nanos") val updatedNanos: Int,
    @ColumnInfo(name = "revision") val revision: Long,
    @ColumnInfo(name = "karat") val karat: String,
    @ColumnInfo(name = "form") val form: String,
    @ColumnInfo(name = "weight_grams") val weightGrams: String,
    @ColumnInfo(name = "note") val note: String?,
)

@Entity(
    tableName = "banks",
    indices = [Index(value = ["created_seconds", "created_nanos", "id"])],
)
data class BankEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "created_seconds") val createdSeconds: Long,
    @ColumnInfo(name = "created_nanos") val createdNanos: Int,
    @ColumnInfo(name = "updated_seconds") val updatedSeconds: Long,
    @ColumnInfo(name = "updated_nanos") val updatedNanos: Int,
    @ColumnInfo(name = "revision") val revision: Long,
    @ColumnInfo(name = "name") val name: String,
    /** The catalog institution ID, or null for a custom or unidentified bank. Version 3. */
    @ColumnInfo(name = "institution_id") val institutionId: String? = null,
    /** Whether the user made the identity choice. Version 3; automatic matching never sets it. */
    @ColumnInfo(name = "identity_reviewed") val identityReviewed: Boolean = false,
)

@Entity(
    tableName = "bank_accounts",
    foreignKeys = [
        ForeignKey(
            entity = BankEntity::class,
            parentColumns = ["id"],
            childColumns = ["bank_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index(value = ["bank_id", "created_seconds", "created_nanos", "id"])],
)
data class BankAccountEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "created_seconds") val createdSeconds: Long,
    @ColumnInfo(name = "created_nanos") val createdNanos: Int,
    @ColumnInfo(name = "updated_seconds") val updatedSeconds: Long,
    @ColumnInfo(name = "updated_nanos") val updatedNanos: Int,
    @ColumnInfo(name = "revision") val revision: Long,
    @ColumnInfo(name = "bank_id") val bankId: String,
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "balance") val balance: String,
    @ColumnInfo(name = "currency") val currency: String,
    @ColumnInfo(name = "note") val note: String?,
)

@Entity(
    tableName = "cash_balances",
    indices = [Index(value = ["created_seconds", "created_nanos", "id"])],
)
data class CashBalanceEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "created_seconds") val createdSeconds: Long,
    @ColumnInfo(name = "created_nanos") val createdNanos: Int,
    @ColumnInfo(name = "updated_seconds") val updatedSeconds: Long,
    @ColumnInfo(name = "updated_nanos") val updatedNanos: Int,
    @ColumnInfo(name = "revision") val revision: Long,
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "kind") val kind: String,
    @ColumnInfo(name = "balance") val balance: String,
    @ColumnInfo(name = "currency") val currency: String,
    @ColumnInfo(name = "note") val note: String?,
)

@Entity(
    tableName = "zakat_payments",
    indices = [Index(value = ["paid_on", "id"])],
)
data class ZakatPaymentEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "created_seconds") val createdSeconds: Long,
    @ColumnInfo(name = "created_nanos") val createdNanos: Int,
    @ColumnInfo(name = "updated_seconds") val updatedSeconds: Long,
    @ColumnInfo(name = "updated_nanos") val updatedNanos: Int,
    @ColumnInfo(name = "revision") val revision: Long,
    @ColumnInfo(name = "paid_on") val paidOn: String,
    @ColumnInfo(name = "amount") val amount: String,
    @ColumnInfo(name = "currency") val currency: String,
    @ColumnInfo(name = "note") val note: String?,
    @ColumnInfo(name = "for_hijri_year") val forHijriYear: Int? = null,
)

@Entity(
    tableName = "personal_notes",
    indices = [Index(value = ["updated_seconds", "updated_nanos", "id"])],
)
data class PersonalNoteEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "created_seconds") val createdSeconds: Long,
    @ColumnInfo(name = "created_nanos") val createdNanos: Int,
    @ColumnInfo(name = "updated_seconds") val updatedSeconds: Long,
    @ColumnInfo(name = "updated_nanos") val updatedNanos: Int,
    @ColumnInfo(name = "revision") val revision: Long,
    @ColumnInfo(name = "title") val title: String,
    @ColumnInfo(name = "body") val body: String,
)

/*
 * Schema version 4. One row per broker account with its single manually maintained EGP value. [providerId] is null for
 * Other. [valueAsOf] is the effective time of [amount] and is stored apart from [updatedSeconds]. [convertedFromCashId]
 * is the historical source cash ID of a user-confirmed conversion: unique, immutable, and deliberately without a foreign
 * key because the source row is removed by the same transaction.
 */
@Entity(
    tableName = "investment_accounts",
    indices = [
        Index(value = ["created_seconds", "created_nanos", "id"]),
        Index(value = ["converted_from_cash_id"], unique = true),
    ],
)
data class InvestmentAccountEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "created_seconds") val createdSeconds: Long,
    @ColumnInfo(name = "created_nanos") val createdNanos: Int,
    @ColumnInfo(name = "updated_seconds") val updatedSeconds: Long,
    @ColumnInfo(name = "updated_nanos") val updatedNanos: Int,
    @ColumnInfo(name = "revision") val revision: Long,
    @ColumnInfo(name = "provider_id") val providerId: String?,
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "amount") val amount: String,
    @ColumnInfo(name = "value_as_of_seconds") val valueAsOfSeconds: Long,
    @ColumnInfo(name = "value_as_of_nanos") val valueAsOfNanos: Int,
    @ColumnInfo(name = "note") val note: String?,
    @ColumnInfo(name = "converted_from_cash_id") val convertedFromCashId: String?,
)

/*
 * Schema version 5. One row per purchase or sale of Thndr gold. [kind] is BUY or SELL and [tradedOn] an ISO date. Every
 * decimal is canonical text; [fee] and [total] are the exact values the model derives from the three inputs.
 */
@Entity(
    tableName = "thndr_gold_trades",
    indices = [Index(value = ["traded_on", "created_seconds", "created_nanos", "id"])],
)
data class ThndrGoldTradeEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "created_seconds") val createdSeconds: Long,
    @ColumnInfo(name = "created_nanos") val createdNanos: Int,
    @ColumnInfo(name = "updated_seconds") val updatedSeconds: Long,
    @ColumnInfo(name = "updated_nanos") val updatedNanos: Int,
    @ColumnInfo(name = "revision") val revision: Long,
    @ColumnInfo(name = "kind") val kind: String,
    @ColumnInfo(name = "traded_on") val tradedOn: String,
    @ColumnInfo(name = "price_per_gram") val pricePerGram: String,
    @ColumnInfo(name = "grams") val grams: String,
    @ColumnInfo(name = "fee_percent") val feePercent: String,
    @ColumnInfo(name = "fee") val fee: String,
    @ColumnInfo(name = "total") val total: String,
    @ColumnInfo(name = "compare_buy_id") val compareBuyId: String? = null,
)

/*
 * Schema version 2. One row per Hijri year of Ramadan. [paid] is the declaration; [markedSeconds] and [markedNanos] are
 * both set exactly when it is paid. [overrideDays] is -1, 0 or +1; [userAdjusted] is true exactly when it is not 0.
 */
@Entity(tableName = "zakat_years")
data class ZakatYearEntity(
    @PrimaryKey @ColumnInfo(name = "hijri_year") val hijriYear: Int,
    @ColumnInfo(name = "paid") val paid: Boolean,
    @ColumnInfo(name = "marked_seconds") val markedSeconds: Long?,
    @ColumnInfo(name = "marked_nanos") val markedNanos: Int?,
    @ColumnInfo(name = "override_days") val overrideDays: Int,
    @ColumnInfo(name = "user_adjusted") val userAdjusted: Boolean,
)

/** The single tracking row. Its [id] is always 1, enforced by a validation trigger. */
@Entity(tableName = "zakat_tracking")
data class ZakatTrackingEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: Int,
    @ColumnInfo(name = "tracking_start_year") val trackingStartYear: Int,
)

/*
 * Schema version 7. One row per recorded net-worth bucket. [kind] is HOUR or DAY and [bucketStart] the epoch
 * milliseconds of the local hour or day start. The key is both columns, because the first hour of a day starts at the
 * same instant as the day. [total] is canonical EGP text, never negative; [recordedAt] is epoch milliseconds.
 */
@Entity(tableName = "net_worth_points", primaryKeys = ["kind", "bucket_start"])
data class NetWorthPointEntity(
    @ColumnInfo(name = "kind") val kind: String,
    @ColumnInfo(name = "bucket_start") val bucketStart: Long,
    @ColumnInfo(name = "total") val total: String,
    @ColumnInfo(name = "recorded_at") val recordedAt: Long,
)
