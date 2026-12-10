package com.mk.daftar.feature.gold.thndr

import androidx.lifecycle.viewModelScope
import com.mk.daftar.core.common.Outcome
import com.mk.daftar.core.domain.repository.ThndrGoldTradeInput
import com.mk.daftar.core.domain.storage.StorageError
import com.mk.daftar.core.domain.storage.Stored
import com.mk.daftar.core.domain.storage.VaultRead
import com.mk.daftar.core.domain.thndr.GoldPosition
import com.mk.daftar.core.domain.thndr.GoldTrade
import com.mk.daftar.core.domain.thndr.ThndrGold
import com.mk.daftar.core.domain.thndr.position
import com.mk.daftar.core.domain.usecase.CreateThndrGoldTradeUseCase
import com.mk.daftar.core.domain.usecase.DeleteThndrGoldTradeUseCase
import com.mk.daftar.core.domain.usecase.ObserveThndrGoldOverviewUseCase
import com.mk.daftar.core.domain.usecase.ThndrGoldOverview
import com.mk.daftar.core.domain.usecase.UpdateThndrGoldTradeUseCase
import com.mk.daftar.core.model.GoldTradeKind
import com.mk.daftar.core.model.ThndrGoldTrade
import com.mk.daftar.core.model.ThndrGoldTradeId
import com.mk.daftar.core.ui.mvi.MviViewModel
import com.mk.daftar.core.ui.presentation.ValuesVisibility
import com.mk.daftar.feature.gold.GoldAction
import com.mk.daftar.feature.gold.GoldBusy
import com.mk.daftar.feature.gold.GoldEffect
import com.mk.daftar.feature.gold.GoldFailure
import com.mk.daftar.feature.gold.GoldPhase
import com.mk.daftar.feature.gold.editor.GoldConfirmation
import com.mk.daftar.feature.gold.hiddenFlow
import com.mk.daftar.feature.gold.reveal
import kotlin.time.Clock
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toLocalDateTime

/**
 * Adds and edits one Thndr gold purchase or sale. The ledger is read as a whole: a sale previews against everything held
 * except the trade being edited, and the repository re-checks the whole ledger on every write, so a refusal
 * ([StorageError.InvalidInput]) keeps the draft and says why. Dirty drafts, conflicts and concealed values behave like
 * the account editor.
 */
class ThndrTradeViewModel(
    private val target: ThndrTradeTarget,
    observeOverview: ObserveThndrGoldOverviewUseCase,
    private val createTrade: CreateThndrGoldTradeUseCase,
    private val updateTrade: UpdateThndrGoldTradeUseCase,
    private val deleteTrade: DeleteThndrGoldTradeUseCase,
    private val visibility: ValuesVisibility,
    private val clock: Clock,
) : MviViewModel<ThndrTradeUiState, ThndrTradeIntent, GoldEffect>(initialStateOf(target, clock)) {
    private val tradeId: ThndrGoldTradeId? = (target as? ThndrTradeTarget.Existing)?.let {
        ThndrGoldTradeId(it.tradeId)
    }
    private var initialized = false
    private var loadedRevision: Long? = null
    private var latest: Stored<ThndrGoldTrade>? = null
    private var lockEpoch = 0
    private var pendingLeave: ((Boolean) -> Unit)? = null

    init {
        viewModelScope.launch { observeOverview().collect { read -> onRead(read) } }
        viewModelScope.launch { visibility.hiddenFlow().collect { hidden -> reduce { copy(concealed = hidden) } } }
    }

    private fun today(): LocalDate = clock.now().toLocalDateTime(CairoZone).date

    override fun onIntent(intent: ThndrTradeIntent) {
        when (intent) {
            is ThndrTradeIntent.PriceChanged -> edit { copy(priceText = intent.text) }

            is ThndrTradeIntent.GramsChanged -> edit { copy(gramsText = intent.text) }

            is ThndrTradeIntent.FeeChanged -> edit { copy(feeText = intent.text) }

            is ThndrTradeIntent.DateChosen -> chooseDate(intent.date)

            is ThndrTradeIntent.CompareBuyChosen -> {
                if (currentState.eligibleBuys.any { it.id == intent.id }) {
                    edit { copy(pickedBuyId = intent.id.value) }
                }
            }

            ThndrTradeIntent.Save -> save()

            ThndrTradeIntent.DismissFailure -> reduce { copy(failure = null) }

            ThndrTradeIntent.RequestDelete -> requestConfirmation(GoldConfirmation.Delete)

            ThndrTradeIntent.ConfirmDelete -> confirmDelete()

            ThndrTradeIntent.RequestReload -> requestConfirmation(GoldConfirmation.Reload)

            ThndrTradeIntent.ConfirmReload -> confirmReload()

            ThndrTradeIntent.ConfirmDiscard -> confirmDiscard()

            ThndrTradeIntent.DismissConfirmation -> {
                pendingLeave = null
                reduce { copy(confirmation = null) }
            }

            ThndrTradeIntent.RevealForm -> visibility.reveal()
        }
    }

    /** The shell asks before it leaves. Without unsaved edits it proceeds at once; otherwise the discard prompt opens. */
    fun onLeaveRequested(proceed: (discarded: Boolean) -> Unit) {
        val state = currentState
        if (state.busy != null) return
        if (state.completed || !state.dirty) {
            proceed(false)
            return
        }
        pendingLeave = proceed
        reduce { copy(confirmation = GoldConfirmation.Discard) }
    }

    private fun edit(change: ThndrTradeDraft.() -> ThndrTradeDraft) {
        val state = currentState
        if (state.busy != null || state.completed || state.concealed || state.phase != GoldPhase.Ready) return
        reduce { copy(draft = draft.change()) }
    }

    private fun chooseDate(date: LocalDate) {
        val state = currentState
        if (state.busy != null || state.completed || state.concealed) return
        val valid = date <= today() && date.year in ThndrGoldTrade.MIN_YEAR..ThndrGoldTrade.MAX_YEAR
        reduce { copy(dateInvalid = !valid, draft = if (valid) draft.copy(date = date) else draft) }
    }

    private fun onRead(read: VaultRead<ThndrGoldOverview>) {
        when (read) {
            VaultRead.Locked -> onLocked()
            VaultRead.Loading -> if (!initialized) reduce { copy(phase = GoldPhase.Loading) }
            is VaultRead.Failed -> if (!initialized) reduce { copy(phase = GoldPhase.Failed(read.error)) }
            is VaultRead.Ready -> onOverview(read.value)
        }
    }

    private fun onOverview(overview: ThndrGoldOverview) {
        if (currentState.completed) return
        val others = positionWithout(overview, tradeId)
        val buys = overview.trades.map { it.value }.filter { it.kind == GoldTradeKind.BUY }
        if (tradeId == null) {
            initialized = true
            reduce { copy(phase = GoldPhase.Ready, others = others, buys = buys) }
            return
        }
        val stored = overview.trades.firstOrNull { it.value.id == tradeId }
        if (stored == null) {
            reduce { copy(phase = GoldPhase.Missing, others = others, buys = buys) }
            return
        }
        latest = stored
        reduce { copy(others = others, buys = buys) }
        when {
            !initialized -> {
                initialized = true
                adopt(stored)
            }

            !currentState.dirty -> adopt(stored)

            stored.revision != loadedRevision -> reduce { copy(conflict = true) }
        }
    }

    private fun adopt(stored: Stored<ThndrGoldTrade>) {
        loadedRevision = stored.revision
        val draft = stored.value.toDraft()
        reduce {
            copy(
                phase = GoldPhase.Ready,
                kind = stored.value.kind,
                draft = draft,
                baseline = draft.values(),
                conflict = false,
                dateInvalid = false,
            )
        }
    }

    private fun save() {
        val state = currentState
        if (state.busy != null || state.completed || state.concealed || state.conflict) return
        if (state.phase != GoldPhase.Ready || !state.canSave) return
        val price = state.price ?: return
        val grams = state.grams ?: return
        val fee = state.feePercent ?: return
        if (state.draft.date > today()) {
            reduce { copy(dateInvalid = true) }
            return
        }
        val input = ThndrGoldTradeInput(state.kind, state.draft.date, price, grams, fee, state.compareBuy?.id)
        val id = tradeId
        val revision = loadedRevision
        if (id != null && revision == null) return
        reduce { copy(busy = GoldBusy.Saving, failure = null) }
        val epoch = lockEpoch
        viewModelScope.launch {
            val outcome = if (id == null || revision == null) {
                createTrade(input)
            } else {
                updateTrade(id, revision, input)
            }
            if (epoch != lockEpoch) return@launch
            when (outcome) {
                is Outcome.Success -> {
                    latest = outcome.data
                    loadedRevision = outcome.data.revision
                    reduce { copy(busy = null, completed = true, baseline = draft.values(), conflict = false) }
                    emitEffect(GoldEffect.Completed)
                }

                is Outcome.Failure -> onWriteFailed(GoldAction.Save, outcome.error)
            }
        }
    }

    private fun onWriteFailed(action: GoldAction, error: StorageError) {
        when (error) {
            StorageError.Conflict -> reduce { copy(busy = null, conflict = true) }
            StorageError.NotFound -> reduce { copy(busy = null, phase = GoldPhase.Missing) }
            StorageError.Locked -> onLocked()
            else -> reduce { copy(busy = null, failure = GoldFailure(action, error)) }
        }
    }

    private fun requestConfirmation(confirmation: GoldConfirmation) {
        val state = currentState
        if (state.busy != null || state.completed || state.isNew) return
        if (confirmation == GoldConfirmation.Reload && !state.conflict) return
        reduce { copy(confirmation = confirmation) }
    }

    private fun confirmDelete() {
        val state = currentState
        val id = tradeId ?: return
        val revision = loadedRevision ?: return
        if (state.busy != null || state.completed || state.confirmation != GoldConfirmation.Delete) return
        reduce { copy(confirmation = null, busy = GoldBusy.Deleting, failure = null) }
        val epoch = lockEpoch
        viewModelScope.launch {
            val outcome = deleteTrade(id, revision)
            if (epoch != lockEpoch) return@launch
            when (outcome) {
                is Outcome.Success -> {
                    reduce { copy(busy = null, completed = true) }
                    emitEffect(GoldEffect.Completed)
                }

                is Outcome.Failure -> onWriteFailed(GoldAction.Delete, outcome.error)
            }
        }
    }

    private fun confirmDiscard() {
        if (currentState.busy != null) return
        val proceed = pendingLeave
        pendingLeave = null
        reduce { copy(confirmation = null, draft = baseline.toDraft(), failure = null) }
        proceed?.invoke(true)
    }

    private fun confirmReload() {
        if (currentState.busy != null) return
        reduce { copy(confirmation = null) }
        latest?.let { adopt(it) }
    }

    private fun onLocked() {
        lockEpoch++
        pendingLeave = null
        latest = null
        loadedRevision = null
        initialized = false
        reduce {
            initialStateOf(target, clock).copy(phase = GoldPhase.Locked, concealed = concealed)
        }
    }

    private companion object {
        fun initialStateOf(target: ThndrTradeTarget, clock: Clock): ThndrTradeUiState {
            val kind = if ((target as? ThndrTradeTarget.New)?.sell == true) GoldTradeKind.SELL else GoldTradeKind.BUY
            val draft = ThndrTradeDraft("", "", defaultFeeText(kind), clock.now().toLocalDateTime(CairoZone).date)
            return ThndrTradeUiState(
                kind = kind,
                isNew = target is ThndrTradeTarget.New,
                draft = draft,
                baseline = draft.values(),
            )
        }
    }
}

/** The position of the ledger without [excluded], or null when what remains cannot be replayed. */
private fun positionWithout(overview: ThndrGoldOverview, excluded: ThndrGoldTradeId?): GoldPosition? {
    val replay = overview.trades.asReversed().filter { it.value.id != excluded }.map { (trade, _) ->
        if (trade.kind == GoldTradeKind.BUY) {
            GoldTrade.Purchase(trade.pricePerGram, trade.grams, trade.feePercent)
        } else {
            GoldTrade.Sale(trade.pricePerGram, trade.grams, trade.feePercent)
        }
    }
    return (ThndrGold.position(replay) as? Outcome.Success)?.data
}
