package io.github.alessiosiriano.scontrini.core.category

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CategorizerTest {
    private fun rule(
        text: String,
        store: String? = null,
        name: String? = null,
        categoryId: Long? = null,
        at: Long = 0,
    ) = ProductRule(ProductKey.of(text), store, name, categoryId, at)

    @Test
    fun `without corrections the dictionary suggests a category`() {
        val result = Categorizer(emptyList()).classify("LATTE ESL BIO INT1L", store = "Coop")

        assertNull(result.name)
        assertEquals(CategoryChoice.Suggested(DefaultCategory.DAIRY_EGGS), result.category)
    }

    @Test
    fun `unknown product is unassigned`() {
        val categorizer = Categorizer(emptyList(), ProductWordTable.empty)

        assertEquals(CategoryChoice.Unassigned, categorizer.classify("KINI COOP", "Coop").category)
    }

    @Test
    fun `a correction applies at any store`() {
        val categorizer = Categorizer(listOf(rule("MOZZ.FDL", store = "Lidl", name = "Mozzarella", categoryId = 7)))

        val result = categorizer.classify("MOZZ FDL", store = "Conad")

        assertEquals("Mozzarella", result.name)
        assertEquals(CategoryChoice.Learned(7), result.category)
    }

    @Test
    fun `a correction at the same store wins over a newer one elsewhere`() {
        val categorizer =
            Categorizer(
                listOf(
                    rule("SPECIALE ROSSO", store = "Conad", categoryId = 1, at = 1),
                    rule("SPECIALE ROSSO", store = "Lidl", categoryId = 2, at = 2),
                ),
            )

        assertEquals(CategoryChoice.Learned(1), categorizer.classify("SPECIALE ROSSO", "Conad").category)
        assertEquals(CategoryChoice.Learned(2), categorizer.classify("SPECIALE ROSSO", "Coop").category)
        assertEquals(CategoryChoice.Learned(2), categorizer.classify("SPECIALE ROSSO", null).category)
    }

    @Test
    fun `one misread character still finds the correction, but an exact match wins`() {
        val categorizer =
            Categorizer(
                listOf(
                    rule("POMODORINI", categoryId = 1, at = 1),
                    // One character away and newer: used only when there is no exact match.
                    rule("POMODORlNI", categoryId = 2, at = 2),
                ),
            )

        assertEquals(CategoryChoice.Learned(1), categorizer.classify("POMODORINI", null).category)
        assertEquals(CategoryChoice.Learned(2), categorizer.classify("POMODORLNI", null).category)
        assertEquals(CategoryChoice.Learned(1), categorizer.classify("POMODORINO", null).category)
    }

    @Test
    fun `a line without letters never matches a correction`() {
        val categorizer = Categorizer(listOf(rule("-2,47", categoryId = 1)))

        assertEquals(CategoryChoice.Unassigned, categorizer.classify("2 4 6", null).category)
    }

    @Test
    fun `name and category are learned separately`() {
        val categorizer =
            Categorizer(
                listOf(
                    rule("MOZZ FDL", categoryId = 3, at = 1),
                    rule("MOZZ FDL", name = "Mozzarella fior di latte", at = 2),
                ),
            )

        val result = categorizer.classify("MOZZ FDL", null)

        assertEquals("Mozzarella fior di latte", result.name)
        assertEquals(CategoryChoice.Learned(3), result.category)
    }

    @Test
    fun `a corrected name helps the dictionary`() {
        val categorizer = Categorizer(listOf(rule("XYZ 125G", name = "Yogurt bianco")))

        val result = categorizer.classify("XYZ 125G", null)

        assertEquals(CategoryChoice.Suggested(DefaultCategory.DAIRY_EGGS), result.category)
    }

    @Test
    fun `a line read with a few different letters finds the closest correction`() {
        val categorizer =
            Categorizer(
                listOf(
                    rule("MOZZARELLA S.LUCIA", name = "Mozzarella Santa Lucia", categoryId = 5, at = 1),
                    // Also close, and newer, but with a letter the reader does not usually confuse.
                    rule("MOZZARFLLA S.LUCIO", name = "Altro", categoryId = 6, at = 2),
                ),
            )

        val result = categorizer.classify("MOZZARFLLA S.LUCIA", "Coop")

        assertEquals("Mozzarella Santa Lucia", result.name)
        assertEquals(CategoryChoice.Learned(5), result.category)
    }

    @Test
    fun `a word always put in one category guesses it for a new product`() {
        val categorizer =
            Categorizer(
                listOf(
                    rule("CAFFE LAVAZZA ORO", categoryId = 8),
                    rule("LAVAZZA CREMA GUSTO", categoryId = 8),
                ),
            )

        assertEquals(CategoryChoice.FromHistory(8), categorizer.classify("ALTU.LAVAZZA250GN2", null).category)
    }

    @Test
    fun `a word used in two categories teaches nothing`() {
        val categorizer =
            Categorizer(
                listOf(
                    rule("KINI COOP", categoryId = 1),
                    rule("BISCOTTI COOP", categoryId = 8),
                ),
                ProductWordTable.empty,
            )

        assertEquals(CategoryChoice.Unassigned, categorizer.classify("QWERTY COOP", null).category)
    }

    @Test
    fun `a word seen once only fills in where the dictionary knows nothing`() {
        val categorizer = Categorizer(listOf(rule("LATTE STERILGARDA", categoryId = 9)))

        assertEquals(
            CategoryChoice.Suggested(DefaultCategory.DAIRY_EGGS),
            categorizer.classify("LATTE INTERO", null).category,
        )
        assertEquals(CategoryChoice.FromHistory(9), categorizer.classify("QWERTY STERILGARDA", null).category)
    }

    @Test
    fun `a product word of the dictionary wins over habits, a brand does not`() {
        val categorizer =
            Categorizer(
                listOf(
                    rule("LATTE SANTANNA", categoryId = 5),
                    rule("YOGURT SANTANNA", categoryId = 5),
                ),
            )

        assertEquals(
            CategoryChoice.Suggested(DefaultCategory.BREAKFAST_SWEETS),
            categorizer.classify("BISCOTTI SANTANNA", null).category,
        )
        assertEquals(CategoryChoice.FromHistory(5), categorizer.classify("QWERTY SANTANNA", null).category)
    }

    @Test
    fun `the store's own name teaches nothing`() {
        val categorizer =
            Categorizer(
                listOf(
                    rule("KINI COOP", store = "Coop", categoryId = 1),
                    rule("QWERTY COOP", store = "Coop", categoryId = 1),
                ),
                ProductWordTable.empty,
            )

        assertEquals(CategoryChoice.Unassigned, categorizer.classify("ASDFGH COOP", "Coop").category)
    }

    @Test
    fun `the open product databases fill in only where nothing else knows the product`() {
        val table =
            ProductWordTable.parse(
                sequenceOf("ZORBULACCI\tpantry\t40\t42", "QWERTY\tfish\t9\t9", "LATTERIA\tpantry\t9\t9"),
            )
        val categorizer = Categorizer(listOf(rule("LATTE STERILGARDA", categoryId = 9)), table)

        assertEquals(
            CategoryChoice.Suggested(DefaultCategory.PANTRY),
            categorizer.classify("ZORB.GIGANTI", null).category,
        )
        // The dictionary and the user's habits come first.
        assertEquals(
            CategoryChoice.Suggested(DefaultCategory.DAIRY_EGGS),
            categorizer.classify("LATTERIA FRESCO", null).category,
        )
        assertEquals(CategoryChoice.FromHistory(9), categorizer.classify("QWERTY STERILGARDA", null).category)
    }

    private fun recognized(
        name: String?,
        category: DefaultCategory?,
    ): (String) -> Recognition =
        {
            Recognition(
                name,
                name?.let { NameSource.CATALOG },
                category,
                category?.let { CategorySource.CLASSIFIER },
                null,
                null,
            )
        }

    @Test
    fun `a product nothing else knows gets name and category from the catalog and the classifier`() {
        val categorizer =
            Categorizer(
                emptyList(),
                ProductWordTable.empty,
                recognized("Consilia polenta istantanea", DefaultCategory.BREAD_PASTA_RICE),
            )

        val result = categorizer.classify("R CONSILIA POLENTA ISTA", "Pewex")

        assertNull(result.name)
        assertEquals("Consilia polenta istantanea", result.suggestedName)
        assertEquals(CategoryChoice.Suggested(DefaultCategory.BREAD_PASTA_RICE), result.category)
    }

    @Test
    fun `the user's correction wins over the catalog`() {
        val categorizer =
            Categorizer(
                listOf(rule("CAS.S.MARIA POMPEA PR", name = "Caciotta Pompea", categoryId = 3)),
                ProductWordTable.empty,
                recognized("Castagno maria pompea prosciutto", DefaultCategory.COLD_CUTS),
            )

        val result = categorizer.classify("CAS.S.MARIA POMPEA PR", "Pewex")

        assertEquals("Caciotta Pompea", result.name)
        assertNull(result.suggestedName)
        assertEquals(CategoryChoice.Learned(3), result.category)
    }

    @Test
    fun `the dictionary wins over the classifier`() {
        val categorizer = Categorizer(emptyList(), ProductWordTable.empty, recognized(null, DefaultCategory.ALCOHOL))

        assertEquals(
            CategoryChoice.Suggested(DefaultCategory.DAIRY_EGGS),
            categorizer.classify("LATTE ESL BIO INT1L", "Coop").category,
        )
    }

    @Test
    fun `a line with no letters is never recognised`() {
        var asked = false
        val categorizer =
            Categorizer(emptyList(), ProductWordTable.empty) {
                asked = true
                recognized("Pane", DefaultCategory.BREAD_PASTA_RICE)(it)
            }

        val result = categorizer.classify("-2,47", null)

        assertEquals(CategoryChoice.Unassigned, result.category)
        assertNull(result.suggestedName)
        assertEquals(false, asked)
    }

    @Test
    fun `a scale row is never recognised`() {
        val categorizer =
            Categorizer(emptyList(), ProductWordTable.empty) { error("scale rows have no product to recognise") }

        val result = categorizer.classify("1,130 kg × 1,00 €/kg", null)

        assertEquals(CategoryChoice.Suggested(DefaultCategory.FRUIT_VEGETABLES), result.category)
        assertNull(result.suggestedName)
    }

    @Test
    fun `a name the user gave keeps the catalog's name away but not its category`() {
        val categorizer =
            Categorizer(
                listOf(rule("CUKI VASCHETTA S/COP.", name = "Vaschette Cuki")),
                ProductWordTable.empty,
                recognized("Cuki vaschetta coppa", DefaultCategory.HOUSEHOLD),
            )

        val result = categorizer.classify("CUKI VASCHETTA S/COP.", null)

        assertEquals("Vaschette Cuki", result.name)
        assertNull(result.suggestedName)
        assertEquals(CategoryChoice.Suggested(DefaultCategory.HOUSEHOLD), result.category)
    }

    @Test
    fun `lines that differ only in dots are recognised each on its own text`() {
        val categorizer = Categorizer(emptyList(), ProductWordTable.empty) { recognized(it, null)(it) }

        assertEquals("MOZZ.FDL", categorizer.classify("MOZZ.FDL", null).suggestedName)
        assertEquals("MOZZ FDL", categorizer.classify("MOZZ FDL", null).suggestedName)
    }

    @Test
    fun `the category of the store is for what is not recognised`() {
        val rules = listOf(ProductRule(ProductKey.of("ZXCVB"), "Pachino", null, 5, 1))
        val categorizer = Categorizer(rules)
        val store = CategoryChoice.OfStore(9)

        fun at(text: String) = categorizer.classify(text, "Pachino", storeCategoryId = 9).category
        listOf("QWRTP", "l:J", "2,50", "1,130 kg × 1,00 €/kg", "? kg × 2,50 €/kg").forEach {
            assertEquals(store, at(it), it)
        }
        // Corrections and known products come first; without a store category nothing changes.
        assertEquals(CategoryChoice.Learned(5), at("ZXCVB"))
        assertEquals(CategoryChoice.Suggested(DefaultCategory.BREAD_PASTA_RICE), at("PANE"))
        assertEquals(CategoryChoice.Unassigned, categorizer.classify("QWRTP", "Pachino").category)
    }

    @Test
    fun `the category of the store wins over the classifier, not over the catalog`() {
        fun at(source: CategorySource) =
            Categorizer(
                emptyList(),
                recognize = { Recognition(null, null, DefaultCategory.PETS, source, null, null) },
            ).classify("QWRTP", "Pachino", storeCategoryId = 9).category

        assertEquals(CategoryChoice.OfStore(9), at(CategorySource.CLASSIFIER))
        assertEquals(CategoryChoice.Suggested(DefaultCategory.PETS), at(CategorySource.CATALOG_SURE))
    }
}
