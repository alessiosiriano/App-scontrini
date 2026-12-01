package io.github.alessiosiriano.scontrini.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.alessiosiriano.scontrini.R
import io.github.alessiosiriano.scontrini.core.EuroAmount

/** "39,95 €", the way amounts are written in Italian. */
@Composable
fun euro(amount: EuroAmount): String = stringResource(R.string.amount_euro, amount.toString())

/** "0,550": kilograms with three decimals, as printed on receipts. */
fun kilos(grams: Int): String =
    "${grams / GRAMS_PER_KG},${(grams % GRAMS_PER_KG).toString().padStart(GRAM_DIGITS, '0')}"

private const val GRAMS_PER_KG = 1000
private const val GRAM_DIGITS = 3
