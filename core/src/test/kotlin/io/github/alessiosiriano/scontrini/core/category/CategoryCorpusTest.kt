package io.github.alessiosiriano.scontrini.core.category

import io.github.alessiosiriano.scontrini.core.category.DefaultCategory.BREAD_PASTA_RICE
import io.github.alessiosiriano.scontrini.core.category.DefaultCategory.BREAKFAST_SWEETS
import io.github.alessiosiriano.scontrini.core.category.DefaultCategory.COLD_CUTS
import io.github.alessiosiriano.scontrini.core.category.DefaultCategory.DAIRY_EGGS
import io.github.alessiosiriano.scontrini.core.category.DefaultCategory.FROZEN
import io.github.alessiosiriano.scontrini.core.category.DefaultCategory.FRUIT_VEGETABLES
import io.github.alessiosiriano.scontrini.core.category.DefaultCategory.HOUSEHOLD
import io.github.alessiosiriano.scontrini.core.category.DefaultCategory.MEAT
import io.github.alessiosiriano.scontrini.core.category.DefaultCategory.OTHER
import io.github.alessiosiriano.scontrini.core.category.DefaultCategory.PANTRY
import io.github.alessiosiriano.scontrini.core.category.DefaultCategory.PERSONAL_CARE
import io.github.alessiosiriano.scontrini.core.category.DefaultCategory.WATER_SOFT_DRINKS
import io.github.alessiosiriano.scontrini.core.receipt.PieceMerger
import io.github.alessiosiriano.scontrini.core.receipt.ReceiptParser
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Pins the dictionary's first guess on the items of the invented receipts in `src/test/resources/corpus`. `null`
 * means the app shows the product as "Da assegnare": better than a wrong guess on unreadable text.
 */
class CategoryCorpusTest {
    private fun read(name: String): String = checkNotNull(javaClass.getResource("/corpus/$name.txt")).readText()

    private fun categoriesOf(text: String): List<Pair<String, DefaultCategory?>> =
        ReceiptParser.parse(text).items.map {
            it.description to CategoryDictionary.categoryOf(ProductKey.of(it.description))
        }

    @Test
    fun coop() {
        assertEquals(
            listOf(
                "LATTE PS UHT 1L" to DAIRY_EGGS,
                "MELE GOLDEN IT" to FRUIT_VEGETABLES,
                "INSALATA ICEBERG" to FRUIT_VEGETABLES,
                "NS SACCHETTO COMPOST" to OTHER,
                "BANANE BIO EC" to FRUIT_VEGETABLES,
                "PASSATA POMODORO 700" to PANTRY,
                "PASSATA POMODORO 700" to PANTRY,
                "SPAGHETTI N.5" to BREAD_PASTA_RICE,
                "TONNO OLIO OLIVA X3" to PANTRY,
                "CAFFE MACINATO 250G" to BREAKFAST_SWEETS,
                "FAGIOLI BORLOTTI" to PANTRY,
                "FAGIOLI BORLOTTI" to PANTRY,
                "DETERSIVO PIATTI" to HOUSEHOLD,
            ),
            categoriesOf(read("esempio-coop")),
        )
    }

    @Test
    fun conad() {
        assertEquals(
            listOf(
                "ACQUA NATURALE 1,5L" to WATER_SOFT_DRINKS,
                "RISO CARNAROLI 1KG" to BREAD_PASTA_RICE,
                "PETTO DI POLLO FETT." to MEAT,
                "YOGURT BIANCO X2" to DAIRY_EGGS,
            ),
            categoriesOf(read("esempio-conad")),
        )
    }

    @Test
    fun lidl() {
        assertEquals(
            listOf(
                "BISCOTTI FROLLINI" to BREAKFAST_SWEETS,
                "FILONE INTEGRALE" to BREAD_PASTA_RICE,
                "SPUGNE CUCINA 3PZ-1234567" to HOUSEHOLD,
                // A tool: no starting category fits, so the user picks one.
                "R CACCIAVITE SET RIC-7654321" to null,
            ),
            categoriesOf(read("esempio-lidl")),
        )
    }

    @Test
    fun `Italmark noisy names`() {
        val categories = categoriesOf(read("esempio-italmark")).toMap()

        // O read as 0 and I as 1: the dictionary still recognises the product.
        assertEquals(PANTRY, categories["Off.0L10 EXTRAV. 1L"])
        assertEquals(PANTRY, categories["ZUCCHER0 SEMOLATO 1KG"])
        assertEquals(DAIRY_EGGS, categories["FORMAGG1O SPALM ES"])
        assertEquals(PERSONAL_CARE, categories["SHAMP0 NUTRIENTE"])
        assertEquals(HOUSEHOLD, categories["OFF.CARTA CUCINA X2"])
    }

    @Test
    fun `Pewex long receipt`() {
        val pieces = listOf(1, 2).map { read("esempio-pewex-lungo-$it").lines() }
        val categories = categoriesOf(PieceMerger.merge(pieces).joinToString("\n")).toMap()

        assertEquals(MEAT, categories["R MACINATO MISTO 500G"])
        assertEquals(COLD_CUTS, categories["R PROSCIUTTO COTTO FETT"])
        assertEquals(FROZEN, categories["R FAGIOLINI SURG 450G"])
        assertEquals(BREAD_PASTA_RICE, categories["R PANE CASERECCIO"])
    }
}
