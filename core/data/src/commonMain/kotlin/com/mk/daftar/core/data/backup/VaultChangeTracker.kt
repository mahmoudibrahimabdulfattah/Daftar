package com.mk.daftar.core.data.backup

import com.mk.daftar.core.backup.BackupPreferences
import com.mk.daftar.core.data.session.VaultHost
import com.mk.daftar.core.domain.repository.PreferencesRead
import com.mk.daftar.core.domain.repository.UserPreferencesRepository
import com.mk.daftar.core.domain.session.VaultChangeSource
import com.mk.daftar.core.domain.session.VaultSession
import com.mk.daftar.core.domain.session.VaultSessionState
import com.mk.daftar.core.domain.storage.VaultRead
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.merge

/**
 * Reports every committed change to backed-up data. Room's invalidation tracker fires after a write transaction commits,
 * for the record tables and the manual prices. The price cache (`remote_quotes`) is left out on purpose: a quote
 * refresh is not a change the owner made. The net-worth history (`net_worth_points`) is left out too: it is written
 * by the app every hour, and a point alone must never schedule an upload. It still travels inside the next backup. Backed-up preferences are a separate committed read, so they are compared by
 * value. Both streams are live only while a session is open.
 */
internal class VaultChangeTracker(
    private val session: VaultSession,
    private val host: VaultHost,
    private val preferences: UserPreferencesRepository,
) : VaultChangeSource {

    @OptIn(ExperimentalCoroutinesApi::class)
    override val changes: Flow<Unit> = session.state
        .map { it is VaultSessionState.Open }
        .distinctUntilChanged()
        .flatMapLatest { open -> if (open) merge(records(), backedUpPreferences()) else emptyFlow() }

    private fun records(): Flow<Unit> = host
        .observe { database -> database.invalidationTracker.createFlow(*TABLES, emitInitialState = false) }
        .filterIsInstance<VaultRead.Ready<Set<String>>>()
        .map { }

    private fun backedUpPreferences(): Flow<Unit> = preferences.observe()
        .mapNotNull { read ->
            (read as? PreferencesRead.Ready)?.preferences?.let {
                BackupPreferences(it.themeMode, it.language, it.inactivityTimeout)
            }
        }
        .distinctUntilChanged()
        .drop(1)
        .map { }

    internal companion object {
        val TABLES = arrayOf(
            "gold_holdings",
            "banks",
            "bank_accounts",
            "cash_balances",
            "zakat_payments",
            "personal_notes",
            "manual_quotes",
            "zakat_years",
            "zakat_tracking",
            "investment_accounts",
            "thndr_gold_trades",
        )
    }
}
