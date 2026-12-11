package com.mk.daftar.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mk.daftar.core.designsystem.component.DaftarAllocationBar
import com.mk.daftar.core.designsystem.component.DaftarAllocationSegment
import com.mk.daftar.core.designsystem.component.DaftarAmount
import com.mk.daftar.core.designsystem.component.DaftarBalanceSummary
import com.mk.daftar.core.designsystem.component.DaftarCardGrid
import com.mk.daftar.core.designsystem.component.DaftarCategoryCard
import com.mk.daftar.core.designsystem.component.DaftarChangeChip
import com.mk.daftar.core.designsystem.component.DaftarChartPlaceholder
import com.mk.daftar.core.designsystem.component.DaftarChartTone
import com.mk.daftar.core.designsystem.component.DaftarCurrencyBadge
import com.mk.daftar.core.designsystem.component.DaftarEmptyState
import com.mk.daftar.core.designsystem.component.DaftarIcon
import com.mk.daftar.core.designsystem.component.DaftarIconButton
import com.mk.daftar.core.designsystem.component.DaftarLedgerRow
import com.mk.daftar.core.designsystem.component.DaftarLineChart
import com.mk.daftar.core.designsystem.component.DaftarNavCard
import com.mk.daftar.core.designsystem.component.DaftarNotePanel
import com.mk.daftar.core.designsystem.component.DaftarNoteTone
import com.mk.daftar.core.designsystem.component.DaftarPriceCard
import com.mk.daftar.core.designsystem.component.DaftarPriceTileSize
import com.mk.daftar.core.designsystem.component.DaftarQuote
import com.mk.daftar.core.designsystem.component.DaftarQuoteStrip
import com.mk.daftar.core.designsystem.component.DaftarSegmentedControl
import com.mk.daftar.core.designsystem.component.DaftarSkeleton
import com.mk.daftar.core.designsystem.component.DaftarStatusTag
import com.mk.daftar.core.designsystem.component.DaftarStatusTone
import com.mk.daftar.core.designsystem.component.DaftarTextButton
import com.mk.daftar.core.designsystem.component.DaftarTileIcon
import com.mk.daftar.core.designsystem.component.DaftarTileTone
import com.mk.daftar.core.designsystem.component.DaftarTopBar
import com.mk.daftar.core.designsystem.component.DaftarUpdatedRow
import com.mk.daftar.core.designsystem.component.OutlineButton
import com.mk.daftar.core.designsystem.component.PrimaryButton
import com.mk.daftar.core.designsystem.component.actionCursor
import com.mk.daftar.core.designsystem.icon.DaftarIcons
import com.mk.daftar.core.designsystem.theme.DaftarSpacing
import com.mk.daftar.core.designsystem.theme.DaftarTheme
import com.mk.daftar.core.domain.refresh.PriceAsset
import com.mk.daftar.core.domain.usecase.FirstRunGuideState
import com.mk.daftar.core.domain.valuation.AssetCategory
import com.mk.daftar.core.domain.valuation.NetWorthRange
import com.mk.daftar.core.domain.valuation.NetWorthTrend
import com.mk.daftar.core.model.FxBasis
import com.mk.daftar.core.model.QuoteKey
import com.mk.daftar.core.navigation.LocalNavigator
import com.mk.daftar.core.navigation.TopLevelDestination
import com.mk.daftar.core.ui.mvi.CollectEffects
import com.mk.daftar.core.ui.presentation.AssetFreshness
import com.mk.daftar.core.ui.presentation.CountNoun
import com.mk.daftar.core.ui.presentation.assetFreshnessText
import com.mk.daftar.core.ui.presentation.bankAndAccountLabel
import com.mk.daftar.core.ui.presentation.countLabel
import com.mk.daftar.core.ui.presentation.moneyText
import com.mk.daftar.core.ui.presentation.quoteMarkerText
import com.mk.daftar.core.ui.presentation.quoteUnavailableText
import com.mk.daftar.core.ui.presentation.quoteWaitingText
import com.mk.daftar.core.ui.shell.DesktopWidths
import com.mk.daftar.core.ui.shell.LocalDesktopLayout
import com.mk.daftar.core.ui.shell.RootReselectScroll
import com.mk.daftar.core.ui.shell.ShellScreen
import com.mk.daftar.core.ui.shell.desktopPage
import com.mk.daftar.core.ui.shell.pageScroll
import com.mk.daftar.core.ui.shell.windowWidth
import com.mk.daftar.feature.home.resources.Res
import com.mk.daftar.feature.home.resources.home_allocation
import com.mk.daftar.feature.home.resources.home_attribution
import com.mk.daftar.feature.home.resources.home_available_subtotal
import com.mk.daftar.feature.home.resources.home_banks
import com.mk.daftar.feature.home.resources.home_brand
import com.mk.daftar.feature.home.resources.home_cash
import com.mk.daftar.feature.home.resources.home_chart_down
import com.mk.daftar.feature.home.resources.home_chart_empty_body
import com.mk.daftar.feature.home.resources.home_chart_empty_title
import com.mk.daftar.feature.home.resources.home_chart_flat
import com.mk.daftar.feature.home.resources.home_chart_hidden
import com.mk.daftar.feature.home.resources.home_chart_next
import com.mk.daftar.feature.home.resources.home_chart_previous
import com.mk.daftar.feature.home.resources.home_chart_up
import com.mk.daftar.feature.home.resources.home_failed
import com.mk.daftar.feature.home.resources.home_gold
import com.mk.daftar.feature.home.resources.home_hide_values
import com.mk.daftar.feature.home.resources.home_incomplete
import com.mk.daftar.feature.home.resources.home_investments
import com.mk.daftar.feature.home.resources.home_masked_value
import com.mk.daftar.feature.home.resources.home_missing_karat
import com.mk.daftar.feature.home.resources.home_missing_usd
import com.mk.daftar.feature.home.resources.home_months
import com.mk.daftar.feature.home.resources.home_period_day
import com.mk.daftar.feature.home.resources.home_period_month
import com.mk.daftar.feature.home.resources.home_period_week
import com.mk.daftar.feature.home.resources.home_period_year
import com.mk.daftar.feature.home.resources.home_price_karat
import com.mk.daftar.feature.home.resources.home_price_updated
import com.mk.daftar.feature.home.resources.home_price_usd
import com.mk.daftar.feature.home.resources.home_quote_action
import com.mk.daftar.feature.home.resources.home_range_day
import com.mk.daftar.feature.home.resources.home_range_month
import com.mk.daftar.feature.home.resources.home_range_week
import com.mk.daftar.feature.home.resources.home_range_year
import com.mk.daftar.feature.home.resources.home_recovery_card
import com.mk.daftar.feature.home.resources.home_refresh
import com.mk.daftar.feature.home.resources.home_show_values
import com.mk.daftar.feature.home.resources.home_state_hidden
import com.mk.daftar.feature.home.resources.home_state_visible
import com.mk.daftar.feature.home.resources.home_total
import com.mk.daftar.feature.home.resources.home_total_previous
import com.mk.daftar.feature.home.resources.home_unavailable
import com.mk.daftar.feature.home.resources.home_unit_short
import com.mk.daftar.feature.home.resources.home_zakat_prepare
import com.mk.daftar.feature.home.resources.home_zakat_review
import com.mk.daftar.feature.home.resources.p25_empty_action
import com.mk.daftar.feature.home.resources.p25_empty_body
import com.mk.daftar.feature.home.resources.p25_empty_title
import com.mk.daftar.feature.home.resources.p25_guide_bank_action
import com.mk.daftar.feature.home.resources.p25_guide_body
import com.mk.daftar.feature.home.resources.p25_guide_cash_action
import com.mk.daftar.feature.home.resources.p25_guide_dismiss
import com.mk.daftar.feature.home.resources.p25_guide_gold_body
import com.mk.daftar.feature.home.resources.p25_guide_gold_title
import com.mk.daftar.feature.home.resources.p25_guide_investment_body
import com.mk.daftar.feature.home.resources.p25_guide_investment_title
import com.mk.daftar.feature.home.resources.p25_guide_money_body
import com.mk.daftar.feature.home.resources.p25_guide_money_title
import com.mk.daftar.feature.home.resources.p25_guide_title
import com.mk.daftar.feature.home.resources.p25_price_waiting
import com.mk.daftar.feature.home.resources.zakat_due_count
import com.mk.daftar.feature.home.resources.zakat_year_label
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** The Home screen: the view model's state, with the navigator performing its effects. */
@Composable
fun HomeScreen(modifier: Modifier = Modifier) {
    val viewModel: HomeViewModel = koinViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val navigator = LocalNavigator.current
    // Each return to Home reads again, so a recovery key created in Settings removes the suggestion.
    LaunchedEffect(Unit) { viewModel.onIntent(HomeIntent.CheckRecoveryKey) }
    CollectEffects(viewModel.effects) { effect ->
        when (effect) {
            is HomeEffect.Open -> navigator.goTo(effect.route)
        }
    }
    HomeContent(state = state, onIntent = viewModel::onIntent, modifier = modifier)
}

/**
 * The redesigned Home: the brand bar with the privacy eye and refresh, the net worth with its change for the chosen
 * range, the chart and its range selector, the allocation strip and four category cards, then the zakat and recovery
 * rows and the prices as small chips. It renders [state] only, so the screenshot host can show every state.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeContent(state: HomeUiState, onIntent: (HomeIntent) -> Unit, modifier: Modifier = Modifier) {
    val refreshLabel = stringResource(Res.string.home_refresh)
    val hideLabel = stringResource(if (state.valuesHidden) Res.string.home_show_values else Res.string.home_hide_values)
    val visibilityState = stringResource(
        if (state.valuesHidden) Res.string.home_state_hidden else Res.string.home_state_visible,
    )
    val scroll = rememberScrollState()
    var moneyChoiceOpen by remember { mutableStateOf(false) }
    RootReselectScroll(TopLevelDestination.HOME) { scroll.animateScrollTo(0) }
    ShellScreen(modifier = modifier) {
        Column(modifier = Modifier.fillMaxSize()) {
            // The privacy eye and the price refresh stay pinned in the compact bar, eye first, so neither scrolls away.
            DaftarTopBar(
                title = stringResource(Res.string.home_brand),
                actions = {
                    DaftarIconButton(
                        onClick = { onIntent(HomeIntent.ToggleValues) },
                        icon = if (state.valuesHidden) DaftarIcons.EyeOff else DaftarIcons.Eye,
                        contentDescription = hideLabel,
                        modifier = Modifier.semantics { stateDescription = visibilityState },
                    )
                    DaftarIconButton(
                        onClick = { onIntent(HomeIntent.Refresh) },
                        icon = DaftarIcons.Refresh,
                        contentDescription = refreshLabel,
                        enabled = !state.refreshing,
                    )
                },
            )
            val content: @Composable () -> Unit = {
                val desktop = LocalDesktopLayout.current
                // The window width, before the rail, decides the large class (design phase 28).
                val twoColumns = desktop && windowWidth() >= DesktopWidths.Large
                Column(
                    modifier = Modifier
                        .desktopPage(if (twoColumns) DesktopWidths.HomeGroup else DesktopWidths.Page)
                        .fillMaxSize()
                        .pageScroll(scroll)
                        .padding(horizontal = DaftarSpacing.md)
                        .padding(bottom = DaftarSpacing.xxl),
                ) {
                    when (val load = state.load) {
                        HomeLoad.Loading -> DaftarSkeleton()

                        is HomeLoad.Failed -> DaftarNotePanel(tone = DaftarNoteTone.Error) {
                            Text(stringResource(Res.string.home_failed))
                        }

                        is HomeLoad.Ready -> ReadyBody(
                            figures = load.figures,
                            state = state,
                            onIntent = onIntent,
                            onMoneyChoice = { moneyChoiceOpen = true },
                            twoColumns = twoColumns,
                        )
                    }
                }
            }
            if (pullToRefreshAvailable) {
                PullToRefreshBox(
                    isRefreshing = state.refreshing,
                    onRefresh = { onIntent(HomeIntent.Refresh) },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                ) {
                    content()
                }
            } else {
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) { content() }
            }
        }
    }
    if (moneyChoiceOpen) {
        ModalBottomSheet(onDismissRequest = { moneyChoiceOpen = false }) {
            MoneyChoice(
                onChoose = { entry ->
                    moneyChoiceOpen = false
                    onIntent(HomeIntent.OpenFirstRunEntry(entry))
                },
            )
        }
    }
}

@Composable
private fun ReadyBody(
    figures: HomeFigures,
    state: HomeUiState,
    onIntent: (HomeIntent) -> Unit,
    onMoneyChoice: () -> Unit,
    twoColumns: Boolean,
) {
    val main: @Composable () -> Unit = {
        if (figures.isEmpty) {
            EmptyOverview(state = state, onIntent = onIntent, onMoneyChoice = onMoneyChoice)
        } else {
            Hero(figures = figures, state = state)
            ChartSection(state = state, onIntent = onIntent)
            Allocation(figures = figures, hidden = state.valuesHidden, onIntent = onIntent)
        }
    }
    val support: @Composable () -> Unit = {
        // An empty vault has nothing to give zakat on yet, so the yearly reminder waits for the first record.
        if (state.firstRun is FirstRunGuideState.HasRecords) {
            ZakatCard(due = state.zakatDue, onIntent = onIntent)
            if (state.recoveryKeyMissing) {
                DaftarNavCard(
                    text = stringResource(Res.string.home_recovery_card),
                    icon = DaftarIcons.Key,
                    onClick = { onIntent(HomeIntent.OpenRecoveryKey) },
                    modifier = Modifier.padding(top = CARD_GAP),
                )
            }
        }
        PriceChips(
            quotes = figures.quotes,
            failedAssets = state.failedPriceAssets,
            attributionUrl = figures.fxAttributionUrl,
            onIntent = onIntent,
        )
    }
    if (twoColumns) {
        // Desktop at the large width (design phase 28): the overview in the main column, the rows and prices beside it.
        Row(horizontalArrangement = Arrangement.spacedBy(DesktopGutter)) {
            Column(modifier = Modifier.weight(1f)) { main() }
            Column(modifier = Modifier.width(DesktopWidths.HomeSupporting).padding(top = DaftarSpacing.sm)) {
                support()
            }
        }
    } else {
        main()
        Column(modifier = Modifier.padding(top = CARD_GAP)) { support() }
    }
}

/** The guide or empty state for an empty vault. */
@Composable
private fun EmptyOverview(state: HomeUiState, onIntent: (HomeIntent) -> Unit, onMoneyChoice: () -> Unit) {
    when (state.firstRun) {
        FirstRunGuideState.Pending -> FirstRunGuide(onIntent = onIntent, onMoneyChoice = onMoneyChoice)

        // Without records the guide is gone for good: the plain empty state takes its place.
        FirstRunGuideState.Dismissed, is FirstRunGuideState.HasRecords -> DaftarEmptyState(
            title = stringResource(Res.string.p25_empty_title),
            message = stringResource(Res.string.p25_empty_body),
            actionLabel = stringResource(Res.string.p25_empty_action),
            onAction = { onIntent(HomeIntent.AddFirstAsset) },
            icon = DaftarIcons.Book,
        )

        // Reads that have not settled show nothing, so the guide never flashes over a vault with records.
        FirstRunGuideState.Unknown -> Unit
    }
}

/** The net worth, its change for the chosen range, and what is missing from it when it is incomplete. */
@Composable
private fun Hero(figures: HomeFigures, state: HomeUiState) {
    val colors = DaftarTheme.colors
    val hidden = state.valuesHidden
    val series = state.chartSeries
    Column(modifier = Modifier.fillMaxWidth().padding(top = DaftarSpacing.sm)) {
        Text(
            stringResource(if (state.refreshing) Res.string.home_total_previous else Res.string.home_total),
            style = DaftarTheme.typography.fineText,
            color = colors.muted,
        )
        Spacer(Modifier.height(DaftarSpacing.xxs))
        DaftarAmount(
            amount = figures.total?.moneyText(),
            unit = stringResource(Res.string.home_unit_short),
            masked = hidden,
            maskedDescription = stringResource(Res.string.home_masked_value),
            unavailableDescription = stringResource(Res.string.home_unavailable),
        )
        if (figures.incomplete) {
            Spacer(Modifier.height(DaftarSpacing.xs))
            Column(verticalArrangement = Arrangement.spacedBy(DaftarSpacing.xs)) {
                IncompleteFooter(figures = figures, hidden = hidden, waiting = state.waitingForPrices)
            }
        }
        if (series != null && series.change != null) {
            val tone = HomeChartFormat.toneOf(series.trend)
            DaftarChangeChip(
                text = if (hidden) MASK else isolate(HomeChartFormat.chipText(series)),
                tone = if (hidden) DaftarChartTone.Flat else tone,
                period = periodText(series.range),
                icon = when {
                    hidden -> null
                    tone == DaftarChartTone.Up -> DaftarIcons.TrendUp
                    tone == DaftarChartTone.Down -> DaftarIcons.TrendDown
                    else -> null
                },
                modifier = Modifier.padding(top = DaftarSpacing.xs),
            )
        }
    }
}

/**
 * The chart for the chosen range and the range selector under it. Hidden values show a fixed dotted line; an empty or
 * single-point history shows the dashed "starts today" box instead of a line.
 */
@Composable
private fun ChartSection(state: HomeUiState, onIntent: (HomeIntent) -> Unit) {
    val hidden = state.valuesHidden
    val series = state.chartSeries
    val months = stringArrayResource(Res.array.home_months)
    val unit = stringResource(Res.string.home_unit_short)
    var selected by remember(state.range) { mutableStateOf<Int?>(null) }
    val previous = stringResource(Res.string.home_chart_previous)
    val next = stringResource(Res.string.home_chart_next)
    Column(modifier = Modifier.fillMaxWidth().padding(top = DaftarSpacing.sm)) {
        when {
            hidden -> DaftarLineChart(
                points = emptyList(),
                tone = DaftarChartTone.Flat,
                maxLabel = "",
                minLabel = "",
                startLabel = "",
                endLabel = "",
                contentDescription = stringResource(Res.string.home_chart_hidden),
                previousLabel = previous,
                nextLabel = next,
                selectedIndex = null,
                onSelectedIndexChange = {},
                hidden = true,
            )

            series == null -> Spacer(Modifier.height(CHART_PLACEHOLDER_HEIGHT))

            series.trend == NetWorthTrend.EMPTY || series.trend == NetWorthTrend.SINGLE -> DaftarChartPlaceholder(
                title = stringResource(Res.string.home_chart_empty_title),
                subtitle = stringResource(Res.string.home_chart_empty_body),
                valueText = series.points.singleOrNull()?.let {
                    isolate(HomeChartFormat.wholeText(it.total)) + " " +
                        unit
                },
            )

            else -> {
                val points = remember(series, months) { HomeChartFormat.pointsOf(series, CAIRO, months) }
                val values = points.map { it.value }
                val first = series.points.first()
                val last = series.points.last()
                val summary = stringResource(
                    when (series.trend) {
                        NetWorthTrend.UP -> Res.string.home_chart_up
                        NetWorthTrend.DOWN -> Res.string.home_chart_down
                        else -> Res.string.home_chart_flat
                    },
                    periodSummaryLabel(series.range),
                    isolate(HomeChartFormat.wholeText(first.total)),
                    isolate(HomeChartFormat.wholeText(last.total)),
                    isolate(HomeChartFormat.spokenChange(series)),
                )
                DaftarLineChart(
                    points = points,
                    tone = HomeChartFormat.toneOf(series.trend),
                    maxLabel = HomeChartFormat.compact(values.max()),
                    minLabel = HomeChartFormat.compact(values.min()),
                    startLabel = HomeChartFormat.axisLabel(series.range, first.at, CAIRO, months),
                    endLabel = HomeChartFormat.axisLabel(series.range, last.at, CAIRO, months),
                    contentDescription = summary,
                    previousLabel = previous,
                    nextLabel = next,
                    selectedIndex = selected,
                    onSelectedIndexChange = { selected = it },
                )
            }
        }
        Spacer(Modifier.height(DaftarSpacing.xs))
        val labels = listOf(
            stringResource(Res.string.home_range_day),
            stringResource(Res.string.home_range_week),
            stringResource(Res.string.home_range_month),
            stringResource(Res.string.home_range_year),
        )
        val selectedRange = NetWorthRange.entries.indexOf(state.range)
        // At large fonts four segments would break words mid-letter, so they become two rows of two.
        val rows = if (LocalDensity.current.fontScale > LARGE_FONT_SCALE) labels.chunked(2) else listOf(labels)
        Column(verticalArrangement = Arrangement.spacedBy(DaftarSpacing.xxs)) {
            rows.forEachIndexed { row, options ->
                val offset = row * 2
                DaftarSegmentedControl(
                    options = options,
                    selectedIndex = if (selectedRange - offset in options.indices) selectedRange - offset else -1,
                    onSelect = { onIntent(HomeIntent.SelectRange(NetWorthRange.entries[offset + it])) },
                )
            }
        }
    }
}

@Composable
private fun periodText(range: NetWorthRange): String = stringResource(
    when (range) {
        NetWorthRange.DAY -> Res.string.home_period_day
        NetWorthRange.WEEK -> Res.string.home_period_week
        NetWorthRange.MONTH -> Res.string.home_period_month
        NetWorthRange.YEAR -> Res.string.home_period_year
    },
)

/** "Your net worth this month": the label and the period word, for the spoken summary. */
@Composable
private fun periodSummaryLabel(range: NetWorthRange): String =
    stringResource(Res.string.home_total) + " " + periodText(range)

/** The thin stacked bar of the shares, then the four category cards. Hidden values draw no bar and no shares. */
@Composable
private fun Allocation(figures: HomeFigures, hidden: Boolean, onIntent: (HomeIntent) -> Unit) {
    val allocation = figures.allocation
    Column(modifier = Modifier.fillMaxWidth().padding(top = DaftarSpacing.lg)) {
        if (allocation != null && !hidden) {
            val whole = allocation.sumOf { it.exact.toPlainString().toDouble() }.toFloat()
            val summary = stringResource(
                Res.string.home_allocation,
                percentText(allocation.percentOf(AssetCategory.GOLD)),
                percentText(allocation.percentOf(AssetCategory.BANKS)),
                percentText(allocation.percentOf(AssetCategory.INVESTMENTS)),
                percentText(allocation.percentOf(AssetCategory.CASH)),
            )
            DaftarAllocationBar(
                segments = allocation.map {
                    DaftarAllocationSegment(it.exact.toPlainString().toFloat() / whole, categoryColor(it.category))
                },
                summary = summary,
            )
            Spacer(Modifier.height(DaftarSpacing.sm))
        }
        val cards = listOf(
            Triple(AssetCategory.GOLD to HomeCategory.GOLD, DaftarIcons.GoldBar, DaftarTileTone.Gold),
            Triple(AssetCategory.BANKS to HomeCategory.BANKS, DaftarIcons.Bank, DaftarTileTone.Bank),
            Triple(
                AssetCategory.INVESTMENTS to HomeCategory.INVESTMENTS,
                DaftarIcons.Investments,
                DaftarTileTone.Investments,
            ),
            Triple(AssetCategory.CASH to HomeCategory.CASH, DaftarIcons.Wallet, DaftarTileTone.Cash),
        )
        DaftarCardGrid(
            items = cards.map { (ids, icon, tone) ->
                val (category, route) = ids
                val total = figures.categoryOf(category).total
                val share = allocation?.takeIf { !hidden }?.percentOf(category)
                val card: @Composable (Modifier) -> Unit = { cardModifier ->
                    DaftarCategoryCard(
                        title = stringResource(categoryName(category)),
                        share = share?.let { isolate(percentText(it)) },
                        icon = icon,
                        tone = tone,
                        onClick = { onIntent(HomeIntent.OpenCategory(route)) },
                        modifier = cardModifier,
                    ) {
                        DaftarAmount(
                            amount = total?.moneyText(),
                            unit = stringResource(Res.string.home_unit_short),
                            masked = hidden,
                            maskedDescription = stringResource(Res.string.home_masked_value),
                            unavailableDescription = stringResource(Res.string.home_unavailable),
                            style = DaftarTheme.typography.ledgerValue,
                        )
                    }
                }
                card
            },
        )
    }
}

private fun categoryName(category: AssetCategory): StringResource = when (category) {
    AssetCategory.GOLD -> Res.string.home_gold
    AssetCategory.BANKS -> Res.string.home_banks
    AssetCategory.INVESTMENTS -> Res.string.home_investments
    AssetCategory.CASH -> Res.string.home_cash
}

/** The zakat row, one line: the calculator normally, or the review of the year (or years) awaiting confirmation. */
@Composable
private fun ZakatCard(due: List<ZakatDueYear>, onIntent: (HomeIntent) -> Unit) {
    if (due.isEmpty()) {
        DaftarNavCard(
            text = stringResource(Res.string.home_zakat_prepare),
            icon = DaftarIcons.Zakat,
            onClick = { onIntent(HomeIntent.OpenZakatCalculator) },
        )
        return
    }
    val detail = if (due.size == 1) {
        stringResource(Res.string.zakat_year_label, due.single().hijriYear, due.single().gregorianYear)
    } else {
        pluralStringResource(Res.plurals.zakat_due_count, due.size, due.size)
    }
    DaftarNavCard(
        text = stringResource(Res.string.home_zakat_review) + " \u00B7 " + detail,
        icon = DaftarIcons.Zakat,
        onClick = { onIntent(HomeIntent.OpenZakatReview) },
        warm = true,
    )
}

/**
 * Gold and dollar prices as a grid of cards that open Prices, then the time they were updated. The updated row carries
 * the freshness lines for screen readers; it turns to the warning colour when a price is stale or failed to refresh.
 */
@Composable
private fun PriceChips(
    quotes: QuoteStripFigures,
    failedAssets: Set<PriceAsset>,
    attributionUrl: String?,
    onIntent: (HomeIntent) -> Unit,
) {
    val colors = DaftarTheme.colors
    val uriHandler = LocalUriHandler.current
    val now = Clock.System.now()
    val goldFreshness = assetFreshnessText(PriceAsset.GOLD, quotes.gold.failedIf(PriceAsset.GOLD in failedAssets), now)
    val usdFreshness = assetFreshnessText(PriceAsset.USD, quotes.usd.failedIf(PriceAsset.USD in failedAssets), now)
    val waiting = quotes.gold == null && quotes.usd == null
    val freshness = if (waiting) listOf(quoteWaitingText()) else listOf(goldFreshness, usdFreshness)
    val unavailable = quoteUnavailableText()
    val actionLabel = stringResource(Res.string.home_quote_action)
    val open = { onIntent(HomeIntent.OpenPrices) }
    val attention =
        failedAssets.isNotEmpty() || quotes.badge == QuoteBadge.STALE || quotes.badge == QuoteBadge.CLOCK_UNCERTAIN
    Column(modifier = Modifier.fillMaxWidth().padding(top = CARD_GAP)) {
        DaftarCardGrid(
            items = quotes.quotes.map { figure ->
                { cardModifier ->
                    val key = figure.key
                    DaftarPriceCard(
                        label = when (key) {
                            is QuoteKey.Gold -> stringResource(Res.string.home_price_karat, key.karat.carats)
                            QuoteKey.UsdEgp -> stringResource(Res.string.home_price_usd)
                        },
                        value = figure.value?.moneyText() ?: unavailable,
                        onClick = open,
                        modifier = cardModifier,
                    ) {
                        when (key) {
                            is QuoteKey.Gold -> DaftarTileIcon(
                                icon = DaftarIcons.GoldBar,
                                contentDescription = null,
                                modifier = Modifier.size(DaftarPriceTileSize),
                                tone = DaftarTileTone.Gold,
                            )

                            QuoteKey.UsdEgp -> DaftarCurrencyBadge(
                                glyph = "$",
                                modifier = Modifier.size(DaftarPriceTileSize),
                            )
                        }
                    }
                }
            },
        )
        quotes.referenceAt?.let { at ->
            val local = at.toLocalDateTime(CAIRO)
            val time = "${local.hour.toString().padStart(2, '0')}:${local.minute.toString().padStart(2, '0')}"
            DaftarUpdatedRow(
                text = stringResource(Res.string.home_price_updated, time),
                onClick = open,
                attention = attention,
                modifier = Modifier
                    .padding(top = DaftarSpacing.xs)
                    .semantics {
                        contentDescription = actionLabel
                        stateDescription = freshness.joinToString(", ")
                    },
            )
        }
        if (waiting) {
            Text(
                freshness.single(),
                modifier = Modifier.padding(top = DaftarSpacing.xs),
                style = DaftarTheme.typography.fineText,
                color = colors.muted,
            )
        }
        if (attributionUrl != null) {
            DaftarTextButton(onClick = { uriHandler.openUri(attributionUrl) }) {
                Text(stringResource(Res.string.home_attribution), style = DaftarTheme.typography.caption)
            }
        }
    }
}

/**
 * The first-run guide for an empty vault: one restrained panel with three optional entry points and a visible way to
 * hide it. Each entry opens an existing add flow; nothing is required and nothing is counted down.
 */
@Composable
private fun FirstRunGuide(onIntent: (HomeIntent) -> Unit, onMoneyChoice: () -> Unit) {
    DaftarNotePanel(modifier = Modifier.fillMaxWidth(), tone = DaftarNoteTone.Context) {
        Text(
            text = stringResource(Res.string.p25_guide_title),
            style = DaftarTheme.typography.sectionHeading,
        )
        Spacer(Modifier.height(DaftarSpacing.xs))
        Text(
            text = stringResource(Res.string.p25_guide_body),
            style = DaftarTheme.typography.noteBody,
        )
        Spacer(Modifier.height(DaftarSpacing.sm))
        Column(verticalArrangement = Arrangement.spacedBy(DaftarSpacing.xs)) {
            DaftarLedgerRow(
                title = stringResource(Res.string.p25_guide_gold_title),
                subtitle = stringResource(Res.string.p25_guide_gold_body),
                icon = DaftarIcons.GoldBar,
                tone = DaftarTileTone.Gold,
                onClick = { onIntent(HomeIntent.OpenFirstRunEntry(FirstRunEntry.GOLD)) },
                modifier = Modifier.fillMaxWidth(),
            )
            DaftarLedgerRow(
                title = stringResource(Res.string.p25_guide_money_title),
                subtitle = stringResource(Res.string.p25_guide_money_body),
                icon = DaftarIcons.Wallet,
                tone = DaftarTileTone.Bank,
                onClick = onMoneyChoice,
                modifier = Modifier.fillMaxWidth(),
            )
            DaftarLedgerRow(
                title = stringResource(Res.string.p25_guide_investment_title),
                subtitle = stringResource(Res.string.p25_guide_investment_body),
                icon = DaftarIcons.Investments,
                tone = DaftarTileTone.Investments,
                onClick = { onIntent(HomeIntent.OpenFirstRunEntry(FirstRunEntry.INVESTMENT)) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        DaftarTextButton(
            onClick = { onIntent(HomeIntent.DismissFirstRunGuide) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(Res.string.p25_guide_dismiss))
        }
    }
}

/** The bank-or-cash choice: two actions of at least 48dp, each opening its own add flow. */
@Composable
private fun MoneyChoice(onChoose: (FirstRunEntry) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = DaftarSpacing.md)
            .padding(bottom = DaftarSpacing.xl),
        verticalArrangement = Arrangement.spacedBy(DaftarSpacing.sm),
    ) {
        Text(
            text = stringResource(Res.string.p25_guide_money_title),
            style = DaftarTheme.typography.sectionHeading,
            color = DaftarTheme.colors.ink,
        )
        PrimaryButton(
            onClick = { onChoose(FirstRunEntry.BANK) },
            fullWidth = true,
            modifier = Modifier.fillMaxWidth().heightIn(min = DaftarSpacing.buttonMinHeight),
        ) {
            Text(stringResource(Res.string.p25_guide_bank_action))
        }
        OutlineButton(
            onClick = { onChoose(FirstRunEntry.CASH) },
            fullWidth = true,
            modifier = Modifier.fillMaxWidth().heightIn(min = DaftarSpacing.buttonMinHeight),
        ) {
            Text(stringResource(Res.string.p25_guide_cash_action))
        }
    }
}

@Composable
private fun ColumnScope.IncompleteFooter(figures: HomeFigures, hidden: Boolean, waiting: Boolean) {
    val colors = DaftarTheme.colors
    // While prices are still on their way the total is awaited quietly, not reported as a problem.
    Text(
        stringResource(if (waiting) Res.string.p25_price_waiting else Res.string.home_incomplete),
        style = DaftarTheme.typography.fineText,
        color = if (waiting) colors.muted else colors.warning,
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            stringResource(Res.string.home_available_subtotal),
            style = DaftarTheme.typography.fineText,
            color = colors.muted,
        )
        DaftarAmount(
            amount = figures.subtotal.moneyText(),
            unit = stringResource(Res.string.home_unit_short),
            masked = hidden,
            maskedDescription = stringResource(Res.string.home_masked_value),
            style = DaftarTheme.typography.ledgerValue,
        )
    }
    if (!waiting) {
        figures.missingQuotes.forEach { key ->
            DaftarNotePanel(tone = DaftarNoteTone.Warning) {
                Text(missingQuoteText(key))
            }
        }
    }
}

/** A remote freshness marked as not updated by the latest refresh; other kinds are unchanged. */
private fun AssetFreshness?.failedIf(failed: Boolean): AssetFreshness? =
    if (failed && this is AssetFreshness.Remote) copy(failed = true) else this

private val CAIRO: TimeZone = TimeZone.of("Africa/Cairo")

private val CARD_GAP = 10.dp

private const val LARGE_FONT_SCALE = 1.3f

/** The room kept for the chart while its history is still being read. */
private val CHART_PLACEHOLDER_HEIGHT = 186.dp

private const val MASK = "\u2022\u2022\u2022\u2022"

/** Numbers and signs read left to right even inside Arabic text. */
private fun isolate(text: String): String = "\u2066$text\u2069"

@Composable
private fun missingQuoteText(key: QuoteKey): String = when (key) {
    is QuoteKey.Gold -> stringResource(Res.string.home_missing_karat, quoteLabel(key))
    QuoteKey.UsdEgp -> stringResource(Res.string.home_missing_usd)
}

private fun quoteLabel(key: QuoteKey): String = when (key) {
    is QuoteKey.Gold -> "${key.karat.carats}K"
    QuoteKey.UsdEgp -> "USD"
}

private fun HomeFigures.categoryOf(category: AssetCategory): CategoryFigures =
    categories.first { it.category == category }

private fun List<AllocationPart>.percentOf(category: AssetCategory): Int = first { it.category == category }.percent

/** The one place a percentage gets its sign, so the allocation text never doubles or drops it. */
private fun percentText(percent: Int): String = "$percent%"

@Composable
private fun categoryColor(category: AssetCategory): Color = when (category) {
    AssetCategory.GOLD -> DaftarTheme.colors.gold
    AssetCategory.BANKS -> DaftarTheme.colors.primary
    AssetCategory.CASH -> DaftarTheme.colors.cashAccent
    AssetCategory.INVESTMENTS -> DaftarTheme.colors.investmentAccent
}

/** The gap between Home's columns on a wide desktop window. */
private val DesktopGutter = 24.dp
