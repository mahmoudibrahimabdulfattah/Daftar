@file:OptIn(ExperimentalMaterial3Api::class)

package com.mk.daftar.feature.gold.thndr.ui

import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import com.mk.daftar.core.designsystem.component.DaftarTextButton
import com.mk.daftar.feature.gold.resources.Res
import com.mk.daftar.feature.gold.resources.gold_months
import com.mk.daftar.feature.gold.resources.thndr_common_cancel
import com.mk.daftar.feature.gold.resources.thndr_common_date_pick
import com.mk.daftar.feature.gold.resources.thndr_date
import com.mk.daftar.feature.gold.resources.thndr_date_short
import com.mk.daftar.feature.gold.thndr.isolated
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource

/** A calendar day up to today in Cairo. [onPick] never receives a later day; the view model also rejects one. */
@Composable
internal fun CairoDatePicker(initial: LocalDate, today: LocalDate, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val todayMillis = today.toUtcMillis()
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial.toUtcMillis(),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis <= todayMillis
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            DaftarTextButton(onClick = { state.selectedDateMillis?.let { onPick(it.toUtcLocalDate()) } }) {
                Text(stringResource(Res.string.thndr_common_date_pick))
            }
        },
        dismissButton = {
            DaftarTextButton(onClick = onDismiss) { Text(stringResource(Res.string.thndr_common_cancel)) }
        },
    ) {
        DatePicker(state = state)
    }
}

/** A trade day with each number isolated left to right, so the day and year keep their place in Arabic text. */
@Composable
internal fun thndrDateText(date: LocalDate): String = stringResource(
    Res.string.thndr_date,
    date.day.toString().isolated(),
    stringArrayResource(Res.array.gold_months)[date.month.ordinal],
    date.year.toString().isolated(),
)

/** A buy's day as a comparison names it: the year only when it differs from the sale's. */
@Composable
internal fun thndrCompareDateText(buyDate: LocalDate, saleDate: LocalDate): String = if (buyDate.year ==
    saleDate.year
) {
    stringResource(
        Res.string.thndr_date_short,
        buyDate.day.toString().isolated(),
        stringArrayResource(Res.array.gold_months)[buyDate.month.ordinal],
    )
} else {
    thndrDateText(buyDate)
}

private fun LocalDate.toUtcMillis(): Long = atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()

private fun Long.toUtcLocalDate(): LocalDate = Instant.fromEpochMilliseconds(this).toLocalDateTime(TimeZone.UTC).date
