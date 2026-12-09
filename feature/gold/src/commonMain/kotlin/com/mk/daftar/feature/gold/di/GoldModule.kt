package com.mk.daftar.feature.gold.di

import com.mk.daftar.core.navigation.GoldAddRoute
import com.mk.daftar.core.navigation.GoldEditRoute
import com.mk.daftar.core.navigation.GoldRoute
import com.mk.daftar.core.navigation.ThndrGoldCalculatorRoute
import com.mk.daftar.core.navigation.ThndrGoldRoute
import com.mk.daftar.core.navigation.ThndrGoldTradeAddRoute
import com.mk.daftar.core.navigation.ThndrGoldTradeEditRoute
import com.mk.daftar.feature.gold.editor.GoldEditorTarget
import com.mk.daftar.feature.gold.editor.GoldEditorViewModel
import com.mk.daftar.feature.gold.list.GoldListViewModel
import com.mk.daftar.feature.gold.thndr.ThndrCalculatorViewModel
import com.mk.daftar.feature.gold.thndr.ThndrGoldViewModel
import com.mk.daftar.feature.gold.thndr.ThndrTradeTarget
import com.mk.daftar.feature.gold.thndr.ThndrTradeViewModel
import com.mk.daftar.feature.gold.thndr.ui.ThndrCalculatorScreen
import com.mk.daftar.feature.gold.thndr.ui.ThndrGoldScreen
import com.mk.daftar.feature.gold.thndr.ui.ThndrTradeScreen
import com.mk.daftar.feature.gold.ui.GoldEditorScreen
import com.mk.daftar.feature.gold.ui.GoldListScreen
import kotlinx.datetime.TimeZone
import org.koin.core.annotation.KoinExperimentalAPI
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module
import org.koin.dsl.navigation3.navigation

/**
 * The Gold feature: the holdings list with its category valuation, the add and edit editor, and the Thndr gold screens. Its use cases and
 * privacy state come from the application graph; nothing here reaches the data layer.
 */
@OptIn(KoinExperimentalAPI::class)
val goldModule: Module = module {
    viewModel {
        GoldListViewModel(
            observeHoldings = get(),
            observePortfolio = get(),
            observeQuotes = get(),
            observeThndrGold = get(),
            visibility = get(),
            timeZone = TimeZone.currentSystemDefault(),
        )
    }
    viewModel { params ->
        GoldEditorViewModel(
            target = params.get<GoldEditorTarget>(),
            observeHolding = get(),
            observeHoldings = get(),
            observeQuotes = get(),
            createHolding = get(),
            updateHolding = get(),
            deleteHolding = get(),
            visibility = get(),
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

    navigation<GoldRoute> { GoldListScreen() }
    navigation<GoldAddRoute> { GoldEditorScreen(target = GoldEditorTarget.New) }
    navigation<GoldEditRoute> { route -> GoldEditorScreen(target = GoldEditorTarget.Existing(route.holdingId)) }
    navigation<ThndrGoldRoute> { ThndrGoldScreen() }
    navigation<ThndrGoldTradeAddRoute> { route -> ThndrTradeScreen(target = ThndrTradeTarget.New(route.sell)) }
    navigation<ThndrGoldTradeEditRoute> { route ->
        ThndrTradeScreen(target = ThndrTradeTarget.Existing(route.tradeId))
    }
    navigation<ThndrGoldCalculatorRoute> { ThndrCalculatorScreen() }
}
