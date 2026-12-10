package com.mk.daftar.feature.auth.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mk.daftar.core.designsystem.component.DaftarChoiceCard
import com.mk.daftar.core.designsystem.component.DaftarChoiceGroup
import com.mk.daftar.core.designsystem.component.DaftarIcon
import com.mk.daftar.core.designsystem.component.DaftarIconButton
import com.mk.daftar.core.designsystem.component.DaftarTextButton
import com.mk.daftar.core.designsystem.component.OutlineButton
import com.mk.daftar.core.designsystem.component.PrimaryButton
import com.mk.daftar.core.designsystem.icon.DaftarIcons
import com.mk.daftar.core.designsystem.illustration.DaftarIllustration
import com.mk.daftar.core.designsystem.resources.Res as DesignRes
import com.mk.daftar.core.designsystem.resources.btn_back
import com.mk.daftar.core.designsystem.theme.DaftarSpacing
import com.mk.daftar.core.designsystem.theme.DaftarTheme
import com.mk.daftar.core.domain.repository.AppLanguage
import com.mk.daftar.core.domain.repository.ThemeMode
import com.mk.daftar.feature.auth.OnboardingIntent
import com.mk.daftar.feature.auth.OnboardingUiState
import com.mk.daftar.feature.auth.resources.Res
import com.mk.daftar.feature.auth.resources.onb_backup_line
import com.mk.daftar.feature.auth.resources.onb_backup_title
import com.mk.daftar.feature.auth.resources.onb_everything_line
import com.mk.daftar.feature.auth.resources.onb_everything_title
import com.mk.daftar.feature.auth.resources.onb_have_backup
import com.mk.daftar.feature.auth.resources.onb_language
import com.mk.daftar.feature.auth.resources.onb_new_notebook
import com.mk.daftar.feature.auth.resources.onb_next
import com.mk.daftar.feature.auth.resources.onb_page_position
import com.mk.daftar.feature.auth.resources.onb_private_line
import com.mk.daftar.feature.auth.resources.onb_private_title
import com.mk.daftar.feature.auth.resources.onb_skip
import com.mk.daftar.feature.auth.resources.onb_start
import com.mk.daftar.feature.auth.resources.onb_theme
import com.mk.daftar.feature.auth.resources.onb_theme_auto
import com.mk.daftar.feature.auth.resources.onb_theme_dark
import com.mk.daftar.feature.auth.resources.onb_theme_light
import com.mk.daftar.feature.auth.resources.onb_welcome_line
import com.mk.daftar.feature.auth.resources.onb_welcome_title
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** The welcome page plus three illustrated pages. */
const val ONBOARDING_PAGE_COUNT = 4

private const val LAST_PAGE = ONBOARDING_PAGE_COUNT - 1

/** The pager of [OnboardingContent], hoisted so the host can send system Back to the previous page. */
@Composable
fun rememberOnboardingPager(): PagerState = rememberPagerState { ONBOARDING_PAGE_COUNT }

/**
 * First-launch onboarding: a welcome page that sets language and theme live, then three pages (everything, private,
 * backup). It scrolls and swipes in the reading direction. Every page scrolls vertically with its buttons at the end, so
 * a large font or a short screen never clips anything. The host owns the system insets.
 */
@Composable
fun OnboardingContent(
    state: OnboardingUiState,
    pager: PagerState,
    onIntent: (OnboardingIntent) -> Unit,
    onNewNotebook: () -> Unit,
    onRestore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    fun goTo(page: Int) {
        scope.launch { pager.animateScrollToPage(page) }
    }
    Column(modifier = modifier.fillMaxSize().background(DaftarTheme.colors.paper)) {
        // The lane keeps its height on the welcome page, so the pages never shift when it appears.
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(
                min = DaftarSpacing.touch,
            ).padding(horizontal = DaftarSpacing.xs),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (pager.currentPage > 0) {
                DaftarIconButton(
                    onClick = { goTo(pager.currentPage - 1) },
                    icon = DaftarIcons.Back,
                    contentDescription = stringResource(DesignRes.string.btn_back),
                    mirrorInRtl = true,
                )
                DaftarTextButton(onClick = { onIntent(OnboardingIntent.Complete) }) {
                    Text(stringResource(Res.string.onb_skip))
                }
            }
        }
        HorizontalPager(state = pager, modifier = Modifier.weight(1f).fillMaxWidth()) { page ->
            OnboardingPage(
                page = page,
                state = state,
                onIntent = onIntent,
                onNext = { goTo(page + 1) },
                onNewNotebook = onNewNotebook,
                onRestore = onRestore,
            )
        }
    }
}

@Composable
private fun OnboardingPage(
    page: Int,
    state: OnboardingUiState,
    onIntent: (OnboardingIntent) -> Unit,
    onNext: () -> Unit,
    onNewNotebook: () -> Unit,
    onRestore: () -> Unit,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val padding = DaftarSpacing.md
        val viewport = maxHeight
        // The picture gives way on a short screen, never the text or the buttons.
        val artHeight = (viewport * ART_SHARE).coerceIn(ART_MIN_HEIGHT, ART_MAX_HEIGHT)
        Box(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = padding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = CONTENT_MAX_WIDTH)
                    .fillMaxWidth()
                    .padding(bottom = padding)
                    .heightIn(min = (viewport - padding).coerceAtLeast(0.dp)),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                // An empty first child makes SpaceBetween leave equal gaps above and below the block, centering it.
                Spacer(Modifier.height(0.dp))
                if (page == 0) WelcomeTop(state, onIntent, artHeight) else InfoTop(page, artHeight)
                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = DaftarSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(DaftarSpacing.xs),
                ) {
                    when (page) {
                        0 -> PrimaryButton(onClick = onNext, fullWidth = true) {
                            Text(stringResource(Res.string.onb_start))
                            DaftarIcon(DaftarIcons.ArrowForward, contentDescription = null, mirrorInRtl = true)
                        }

                        LAST_PAGE -> {
                            PrimaryButton(onClick = onNewNotebook, fullWidth = true, leadingIcon = DaftarIcons.Plus) {
                                Text(stringResource(Res.string.onb_new_notebook))
                            }
                            OutlineButton(onClick = onRestore, fullWidth = true, leadingIcon = DaftarIcons.CloudUp) {
                                Text(stringResource(Res.string.onb_have_backup))
                            }
                        }

                        else -> PrimaryButton(onClick = onNext, fullWidth = true) {
                            Text(stringResource(Res.string.onb_next))
                            DaftarIcon(DaftarIcons.ArrowForward, contentDescription = null, mirrorInRtl = true)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WelcomeTop(state: OnboardingUiState, onIntent: (OnboardingIntent) -> Unit, artHeight: Dp) {
    val colors = DaftarTheme.colors
    val typography = DaftarTheme.typography
    TopColumn {
        DaftarIllustration(DaftarIllustration.Welcome, Modifier.height(artHeight))
        Heading(stringResource(Res.string.onb_welcome_title))
        Text(
            text = stringResource(Res.string.onb_welcome_line),
            style = typography.supportingBody,
            color = colors.muted,
            textAlign = TextAlign.Center,
        )
        ChoiceLabel(stringResource(Res.string.onb_language))
        DaftarChoiceGroup(Modifier.fillMaxWidth()) {
            DaftarChoiceCard(
                label = "العربية",
                glyph = "ع",
                selected = state.language == AppLanguage.AR,
                onClick = { onIntent(OnboardingIntent.SelectLanguage(AppLanguage.AR)) },
            )
            DaftarChoiceCard(
                label = "English",
                glyph = "A",
                selected = state.language == AppLanguage.EN,
                onClick = { onIntent(OnboardingIntent.SelectLanguage(AppLanguage.EN)) },
            )
        }
        ChoiceLabel(stringResource(Res.string.onb_theme))
        DaftarChoiceGroup(Modifier.fillMaxWidth()) {
            DaftarChoiceCard(
                label = stringResource(Res.string.onb_theme_light),
                icon = DaftarIcons.Sun,
                selected = state.theme == ThemeMode.LIGHT,
                onClick = { onIntent(OnboardingIntent.SelectTheme(ThemeMode.LIGHT)) },
            )
            DaftarChoiceCard(
                label = stringResource(Res.string.onb_theme_auto),
                icon = DaftarIcons.ThemeAuto,
                selected = state.theme == ThemeMode.SYSTEM,
                onClick = { onIntent(OnboardingIntent.SelectTheme(ThemeMode.SYSTEM)) },
            )
            DaftarChoiceCard(
                label = stringResource(Res.string.onb_theme_dark),
                icon = DaftarIcons.Moon,
                selected = state.theme == ThemeMode.DARK,
                onClick = { onIntent(OnboardingIntent.SelectTheme(ThemeMode.DARK)) },
            )
        }
    }
}

@Composable
private fun InfoTop(page: Int, artHeight: Dp) {
    val illustration = when (page) {
        1 -> DaftarIllustration.Everything
        2 -> DaftarIllustration.Private
        else -> DaftarIllustration.Backup
    }
    val title = when (page) {
        1 -> stringResource(Res.string.onb_everything_title)
        2 -> stringResource(Res.string.onb_private_title)
        else -> stringResource(Res.string.onb_backup_title)
    }
    val line = when (page) {
        1 -> stringResource(Res.string.onb_everything_line)
        2 -> stringResource(Res.string.onb_private_line)
        else -> stringResource(Res.string.onb_backup_line)
    }
    TopColumn {
        DaftarIllustration(illustration, Modifier.height(artHeight))
        Heading(title)
        Text(
            text = line,
            style = DaftarTheme.typography.supportingBody,
            color = DaftarTheme.colors.muted,
            textAlign = TextAlign.Center,
        )
        PageDots(page = page)
    }
}

@Composable
private fun TopColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(DaftarSpacing.sm),
        content = content,
    )
}

@Composable
private fun Heading(text: String) {
    Text(
        text = text,
        style = DaftarTheme.typography.screenHeading,
        color = DaftarTheme.colors.ink,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().semantics { heading() },
    )
}

@Composable
private fun ChoiceLabel(text: String) {
    Text(
        text = text,
        style = DaftarTheme.typography.fieldLabel,
        color = DaftarTheme.colors.muted,
        modifier = Modifier.fillMaxWidth().padding(top = DaftarSpacing.xs),
    )
}

/** Three dots for pages 1 to 3; the current one is a longer primary pill. It is announced as one "page x of 3". */
@Composable
private fun PageDots(page: Int) {
    val colors = DaftarTheme.colors
    val description = stringResource(Res.string.onb_page_position, page, LAST_PAGE)
    Row(
        modifier = Modifier.padding(vertical = DaftarSpacing.xs).semantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(DaftarSpacing.xs),
    ) {
        for (index in 1..LAST_PAGE) {
            val current = index == page
            Spacer(
                Modifier
                    .size(width = if (current) 22.dp else 8.dp, height = 8.dp)
                    .background(
                        color = if (current) colors.primary else colors.line,
                        shape = if (current) RoundedCornerShape(4.dp) else CircleShape,
                    ),
            )
        }
    }
}

private val CONTENT_MAX_WIDTH = 420.dp
private val ART_MIN_HEIGHT = 72.dp
private val ART_MAX_HEIGHT = 160.dp
private const val ART_SHARE = 0.24f
