package com.mk.daftar.feature.gold.thndr.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.mk.daftar.core.designsystem.component.DaftarBankMark
import com.mk.daftar.core.designsystem.component.DaftarBankTile
import com.mk.daftar.core.model.bank.BankArtworkConfig
import com.mk.daftar.core.model.bank.BankArtworkMode
import com.mk.daftar.core.model.bank.BankInstitution
import com.mk.daftar.core.model.broker.BrokerDirectoryData

private const val THNDR_ID = "eg.thndr"

/**
 * Thndr's identity tile: its official mark on the backing the directory names (its own near-black tile, never yellow),
 * or the brand monogram in the monogram build and when the asset is missing. Decorative: the row names Thndr once.
 */
@Composable
internal fun ThndrLogo(modifier: Modifier = Modifier, mode: BankArtworkMode = BankArtworkConfig.mode) {
    DaftarBankTile(mark = thndrMark(mode), modifier = modifier)
}

internal fun thndrMark(mode: BankArtworkMode): DaftarBankMark {
    val broker = BrokerDirectoryData.institutions.first { it.id.value == THNDR_ID }
    val brand = broker.brandBackground.opaqueColor()
    val monogram = DaftarBankMark.Monogram(
        initials = broker.monogram,
        background = brand,
        foreground = broker.monogramForeground.opaqueColor(),
    )
    val asset = broker.officialAsset
    if (mode != BankArtworkMode.OFFICIAL || asset == null) return monogram
    val backing = when (broker.officialBacking) {
        BankInstitution.BACKING_BRAND -> brand
        BankInstitution.BACKING_DARK -> broker.officialBackground?.opaqueColor()
        else -> null
    }
    return DaftarBankMark.Official(assetKey = asset, brandBacking = backing, fallback = monogram)
}

private fun String.opaqueColor(): Color = Color(removePrefix("#").toLong(HEX_RADIX) or OPAQUE_ALPHA)

private const val HEX_RADIX = 16
private const val OPAQUE_ALPHA = 0xFF000000L
