package com.mk.daftar.feature.investments.di

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.navigation3.ListDetailSceneStrategy
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.mk.daftar.core.designsystem.theme.DaftarTheme
import com.mk.daftar.core.model.CashBalanceId
import com.mk.daftar.core.navigation.ConvertCashRoute
import com.mk.daftar.core.navigation.InvestmentAddRoute
import com.mk.daftar.core.navigation.InvestmentDetailRoute
import com.mk.daftar.core.navigation.InvestmentEditRoute
import com.mk.daftar.core.navigation.InvestmentsRoute
import com.mk.daftar.core.navigation.ThndrGoldCalculatorRoute
import com.mk.daftar.core.navigation.ThndrGoldRoute
import com.mk.daftar.core.navigation.ThndrGoldTradeAddRoute
import com.mk.daftar.core.navigation.ThndrGoldTradeEditRoute
import com.mk.daftar.core.ui.shell.PaneActionsBar
import com.mk.daftar.core.ui.shell.ShellScreen
import com.mk.daftar.core.ui.shell.ValuesVisibilityAction
import com.mk.daftar.feature.investments.InvestmentConvertViewModel
import com.mk.daftar.feature.investments.InvestmentDetailViewModel
import com.mk.daftar.feature.investments.InvestmentEditorTarget
import com.mk.daftar.feature.investments.InvestmentEditorViewModel
import com.mk.daftar.feature.investments.InvestmentListViewModel
import com.mk.daftar.feature.investments.ThndrCalculatorViewModel
import com.mk.daftar.feature.investments.ThndrGoldViewModel
import com.mk.daftar.feature.investments.ThndrTradeTarget
import com.mk.daftar.feature.investments.ThndrTradeViewModel
import com.mk.daftar.feature.investments.resources.Res
import com.mk.daftar.feature.investments.resources.investments_select_account
import com.mk.daftar.feature.investments.ui.InvestmentConvertScreen
import com.mk.daftar.feature.investments.ui.InvestmentDetailScreen
import com.mk.daftar.feature.investments.ui.InvestmentEditorScreen
import com.mk.daftar.feature.investments.ui.InvestmentsListScreen
import com.mk.daftar.feature.investments.ui.ThndrCalculatorScreen
import com.mk.daftar.feature.investments.ui.ThndrGoldScreen
import com.mk.daftar.feature.investments.ui.ThndrTradeScreen
import org.jetbrains.compose.resources.stringResource
import org.koin.core.annotation.KoinExperimentalAPI
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module
import org.koin.dsl.navigation3.navigation

/**
 * The investments feature: the account list and its detail as one list-detail pair, and the editor, the cash
 * conversion and the Thndr gold screens beside them on wide windows. Use cases come from the application graph; nothing here reaches the data layer.
 */
@OptIn(KoinExperimentalAPI::class, ExperimentalMaterial3AdaptiveApi::class)
val investmentsModule: Module = module {
    viewModelOf(::InvestmentListViewModel)
    viewModel { params ->
        InvestmentDetailViewModel(
            investmentId = params.get(),
            observeInvestment = get(),
            deleteInvestment = get(),
            visibility = get(),
            clock = get(),
        )
    }
    viewModel { params ->
        InvestmentEditorViewModel(
            target = params.get<InvestmentEditorTarget>(),
            observeInvestment = get(),
            createInvestment = get(),
            updateInvestment = get(),
            deleteInvestment = get(),
            visibility = get(),
            clock = get(),
        )
    }
    viewModel { params ->
        // An empty text means no preselected entry; the route carries identifiers only.
        InvestmentConvertViewModel(
            presetSourceId = params.get<String>().takeIf { it.isNotEmpty() }?.let(::CashBalanceId),
            observeCash = get(),
            convert = get(),
            draftIds = get(),
            visibility = get(),
            clock = get(),
        )
    }
    viewModelOf(::ThndrGoldViewModel)
    viewModel { params ->
        ThndrTradeViewModel(
            target = params.get<ThndrTradeTarget>(),
            observeOverview = get(),
            createTrade = get(),
            updateTrade = get(),
            deleteTrade = get(),
            visibility = get(),
            clock = get(),
        )
    }
    viewModelOf(::ThndrCalculatorViewModel)

    navigation<InvestmentsRoute>(
        metadata = ListDetailSceneStrategy.listPane(detailPlaceholder = { SelectAccountPlaceholder() }),
    ) {
        InvestmentsListScreen()
    }
    navigation<InvestmentDetailRoute>(metadata = ListDetailSceneStrategy.detailPane()) { route ->
        InvestmentDetailScreen(investmentId = route.investmentId)
    }
    navigation<InvestmentAddRoute>(metadata = ListDetailSceneStrategy.detailPane()) {
        InvestmentEditorScreen(target = InvestmentEditorTarget.New)
    }
    navigation<InvestmentEditRoute>(metadata = ListDetailSceneStrategy.detailPane()) { route ->
        InvestmentEditorScreen(target = InvestmentEditorTarget.Existing(route.investmentId))
    }
    navigation<ConvertCashRoute>(metadata = ListDetailSceneStrategy.detailPane()) { route ->
        InvestmentConvertScreen(presetSourceId = route.sourceId?.let(::CashBalanceId))
    }
    navigation<ThndrGoldRoute>(metadata = ListDetailSceneStrategy.detailPane()) {
        ThndrGoldScreen()
    }
    navigation<ThndrGoldTradeAddRoute>(metadata = ListDetailSceneStrategy.detailPane()) { route ->
        ThndrTradeScreen(target = ThndrTradeTarget.New(route.sell))
    }
    navigation<ThndrGoldTradeEditRoute>(metadata = ListDetailSceneStrategy.detailPane()) { route ->
        ThndrTradeScreen(target = ThndrTradeTarget.Existing(route.tradeId))
    }
    navigation<ThndrGoldCalculatorRoute>(metadata = ListDetailSceneStrategy.detailPane()) {
        ThndrCalculatorScreen()
    }
}

@Composable
private fun SelectAccountPlaceholder() {
    ShellScreen {
        Column(modifier = Modifier.fillMaxSize()) {
            // The pair's header: the list's bar holds the title, this one the actions at the far end.
            PaneActionsBar { ValuesVisibilityAction() }
            Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Text(
                    text = stringResource(Res.string.investments_select_account),
                    style = DaftarTheme.typography.supportingBody,
                    color = DaftarTheme.colors.muted,
                )
            }
        }
    }
}
