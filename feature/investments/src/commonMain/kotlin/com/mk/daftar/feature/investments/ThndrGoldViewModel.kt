package com.mk.daftar.feature.investments

import androidx.lifecycle.viewModelScope
import com.mk.daftar.core.domain.storage.VaultRead
import com.mk.daftar.core.domain.usecase.ObserveThndrGoldOverviewUseCase
import com.mk.daftar.core.navigation.ThndrGoldCalculatorRoute
import com.mk.daftar.core.navigation.ThndrGoldTradeAddRoute
import com.mk.daftar.core.navigation.ThndrGoldTradeEditRoute
import com.mk.daftar.core.ui.mvi.MviViewModel
import com.mk.daftar.core.ui.presentation.ValuesVisibility
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * The Thndr gold screen: the position, its break-even and the ledger. Values come only from the repositories; nothing
 * here refreshes prices. Opening an editor needs no reveal, because the editor conceals its own form while values are
 * hidden.
 */
class ThndrGoldViewModel(observeOverview: ObserveThndrGoldOverviewUseCase, private val visibility: ValuesVisibility) :
    MviViewModel<ThndrGoldUiState, ThndrGoldIntent, InvestmentEffect>(ThndrGoldUiState()) {

    init {
        viewModelScope.launch {
            combine(observeOverview(), visibility.hiddenFlow()) { read, hidden -> read to hidden }
                .collect { (read, hidden) ->
                    reduce {
                        when (read) {
                            VaultRead.Loading -> ThndrGoldUiState(phase = InvestmentPhase.Loading, hidden = hidden)

                            VaultRead.Locked -> ThndrGoldUiState(phase = InvestmentPhase.Locked, hidden = hidden)

                            is VaultRead.Failed ->
                                ThndrGoldUiState(phase = InvestmentPhase.Failed(read.error), hidden = hidden)

                            is VaultRead.Ready -> read.value.toScreenState(hidden)
                        }
                    }
                }
        }
    }

    override fun onIntent(intent: ThndrGoldIntent) {
        when (intent) {
            is ThndrGoldIntent.RecordTrade -> emitEffect(InvestmentEffect.Navigate(ThndrGoldTradeAddRoute(intent.sell)))

            is ThndrGoldIntent.OpenTrade ->
                emitEffect(InvestmentEffect.Navigate(ThndrGoldTradeEditRoute(intent.id.value)))

            ThndrGoldIntent.OpenCalculator -> emitEffect(InvestmentEffect.Navigate(ThndrGoldCalculatorRoute))

            ThndrGoldIntent.ToggleHidden -> visibility.toggle()
        }
    }
}
