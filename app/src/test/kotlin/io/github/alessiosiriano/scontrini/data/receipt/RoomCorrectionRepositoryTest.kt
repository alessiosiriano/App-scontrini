package io.github.alessiosiriano.scontrini.data.receipt

import android.content.Context
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import io.github.alessiosiriano.scontrini.core.EuroAmount
import io.github.alessiosiriano.scontrini.core.receipt.ParsedItem
import io.github.alessiosiriano.scontrini.core.receipt.SumCheck
import io.github.alessiosiriano.scontrini.data.category.RoomStoreCategoryRepository
import io.github.alessiosiriano.scontrini.data.db.ReceiptEntity
import io.github.alessiosiriano.scontrini.data.db.ReceiptPieceEntity
import io.github.alessiosiriano.scontrini.data.db.ScontriniDatabase
import io.github.alessiosiriano.scontrini.data.photo.PhotoStore
import io.github.alessiosiriano.scontrini.domain.receipt.CategorySource
import io.github.alessiosiriano.scontrini.domain.receipt.ItemEdit
import io.github.alessiosiriano.scontrini.domain.receipt.LearnedCorrection
import io.github.alessiosiriano.scontrini.domain.receipt.ProductLine
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptDetails
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Corrections against a real database: what the user fixes is saved, remembered and never lost. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35, 36])
class RoomCorrectionRepositoryTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val fileName = "corrections-test.db"
    private val database = ScontriniDatabase.builder(context, fileName) { it.key }.build()
    private val receipts =
        RoomReceiptRepository(
            database.receiptDao(),
            database.receiptPieceDao(),
            database.categoryDao(),
            PhotoStore(context, Dispatchers.IO),
            Dispatchers.IO,
        )
    private val corrections =
        RoomCorrectionRepository(
            database.correctionDao(),
            database.receiptPieceDao(),
            database.categoryDao(),
            Dispatchers.IO,
            inTransaction = { block -> database.withTransaction { block() } },
            nowEpochMs = { 1000 },
        )

    private val lidl = "LIDL ITALIA\nDESCRIZIONE\nLATTE 1,29\nMOZZ FDL 0,99\nTOTALE 2,28"

    @After
    fun tearDown() {
        database.close()
        context.deleteDatabase(fileName)
    }

    private suspend fun save(text: String): Long =
        database.receiptDao().insert(ReceiptEntity(0, 0, null, "READ", text, null))

    private suspend fun details(id: Long): ReceiptDetails = checkNotNull(receipts.observeReceipt(id).first()?.details)

    private suspend fun categoryId(name: String): Long =
        database
            .categoryDao()
            .observeCategories()
            .first()
            .first { it.name == name }
            .id

    @Test
    fun `the first correction keeps the other items and stops following the text`() =
        runBlocking {
            val id = save(lidl)

            val edit = ItemEdit(ParsedItem("LATTE", EuroAmount(139)), name = null, categoryId = null)
            corrections.saveItem(id, 0, edit, learn = null)

            val details = details(id)
            assertTrue(details.itemsEdited)
            assertEquals(listOf("LATTE", "MOZZ FDL"), details.lines.map { it.item.description })
            assertEquals(listOf(EuroAmount(139), EuroAmount(99)), details.lines.map { it.item.price })
        }

    private suspend fun saveDoubtful(lower: String): Long {
        val id = save("LIDL ITALIA\nDESCRIZIONE\nPANE 0,90\nLATTE 1,29\nMELE 2,10")
        database.receiptPieceDao().insertPiece(
            ReceiptPieceEntity(
                receiptId = id,
                position = 1,
                photoFileName = null,
                readingStatus = "READ",
                ocrText = lower,
                failureReason = null,
            ),
        )
        return id
    }

    @Test
    fun `rows that may be there twice stay until the user takes them away`() =
        runBlocking {
            val id = saveDoubtful("LAIIF 1,29\nNEIF 2,10\nUVA 3,00")
            assertEquals(6, details(id).lines.size)
            assertEquals(EuroAmount(729), details(id).sumWithoutRepeats)

            corrections.removeRepeats(id)

            val details = details(id)
            assertEquals(listOf("PANE", "LAIIF", "NEIF", "UVA"), details.lines.map { it.item.description })
            assertTrue(details.itemsEdited)
            assertEquals(null, details.sumWithoutRepeats)
            // A second tap changes nothing.
            corrections.removeRepeats(id)
            assertEquals(4, details(id).lines.size)
        }

    @Test
    fun `typing the total keeps the question until the items add up`() =
        runBlocking {
            val id = saveDoubtful("LAIIF 1,29\nNEIF 2,10\nUVA 3,00")

            corrections.saveHeader(id, null, null, EuroAmount(729))
            assertEquals(EuroAmount(729), details(id).sumWithoutRepeats)
            corrections.removeRepeats(id)
            assertEquals(SumCheck.Matches, details(id).sumCheck)

            val bought = saveDoubtful("LAIIF 1,29\nNEIF 2,10\nUVA 3,00")
            corrections.saveHeader(bought, null, null, EuroAmount(1068))
            assertEquals(null, details(bought).sumWithoutRepeats)
        }

    @Test
    fun `without a doubt taking away repeats changes nothing`() =
        runBlocking {
            val id = saveDoubtful("UVA 3,00\nPERE 1,80")

            corrections.removeRepeats(id)

            assertFalse(details(id).itemsEdited)
            assertEquals(5, details(id).lines.size)
        }

    @Test
    fun `the first correction of a long receipt keeps the items of every piece`() =
        runBlocking {
            val id = save("LIDL ITALIA\nDESCRIZIONE\nLATTE 1,29\nMOZZ FDL 0,99")
            database.receiptPieceDao().insertPiece(
                ReceiptPieceEntity(
                    receiptId = id,
                    position = 1,
                    photoFileName = null,
                    readingStatus = "READ",
                    ocrText = "MOZZ FDL 0,99\nPANE 1,20\nTOTALE 3,48",
                    failureReason = null,
                ),
            )
            val pane = details(id).lines[2].item

            corrections.saveItem(id, 2, ItemEdit(pane, name = "Pane", categoryId = null), learn = null)

            val details = details(id)
            assertEquals(listOf("LATTE", "MOZZ FDL", "PANE"), details.lines.map { it.item.description })
            assertEquals("Pane", details.lines[2].name)
        }

    @Test
    fun `a learned category applies to the same product on another receipt but not to own choices`() =
        runBlocking {
            val dairy = categoryId("dairy_eggs")
            val other = categoryId("other")
            val first = save(lidl)
            val second = save("CONAD\nDESCRIZIONE\nMOZZ.FDL 1,05\nTOTALE 1,05")

            val mozz = details(first).lines[1].item
            corrections.saveItem(first, 1, ItemEdit(mozz, "Mozzarella", dairy), LearnedCorrection("Mozzarella", dairy))

            val learned = details(second).lines.single()
            assertEquals("Mozzarella", learned.name)
            assertEquals(dairy, learned.category?.id)
            assertEquals(CategorySource.LEARNED, learned.categorySource)

            // A later correction elsewhere does not change a line the user set by hand.
            val conad = details(second).lines.single().item
            corrections.saveItem(second, 0, ItemEdit(conad, null, other), LearnedCorrection(null, other))
            assertEquals(dairy, details(first).lines[1].category?.id)
            assertEquals(CategorySource.OWN, details(first).lines[1].categorySource)
        }

    @Test
    fun `a product corrected from the statistics changes every receipt, also lines chosen by hand`() =
        runBlocking {
            val dairy = categoryId("dairy_eggs")
            val other = categoryId("other")
            val first = save(lidl)
            val second = save("CONAD\nDESCRIZIONE\nMOZZ.FDL 1,05\nTOTALE 1,05")
            val mozz = details(first).lines[1].item
            corrections.saveItem(first, 1, ItemEdit(mozz, "Mozzarella", other), learn = null)
            val milk = details(first).lines[0]

            corrections.saveProduct(
                listOf(ProductLine(first, 1, "MOZZ FDL"), ProductLine(second, 0, "MOZZ.FDL")),
                LearnedCorrection("Mozzarella fior di latte", dairy),
            )

            val handChosen = details(first).lines[1]
            assertEquals("Mozzarella fior di latte", handChosen.name)
            assertEquals(dairy, handChosen.category?.id)
            assertEquals(EuroAmount(99), handChosen.item.price)
            assertEquals(milk, details(first).lines[0])
            val learned = details(second).lines.single()
            assertEquals("Mozzarella fior di latte", learned.name)
            assertEquals(dairy, learned.category?.id)
            // Future receipts of the same store learn it too.
            val third = save("CONAD\nDESCRIZIONE\nMOZZ.FDL 1,10\nTOTALE 1,10")
            assertEquals("Mozzarella fior di latte", details(third).lines.single().name)
        }

    @Test
    fun `a line without letters takes the product correction as its own`() =
        runBlocking {
            val fruit = categoryId("fruit_vegetables")
            val id = save(lidl)
            corrections.saveItem(id, null, ItemEdit(ParsedItem("0,512", EuroAmount(153)), null, null), null)

            corrections.saveProduct(listOf(ProductLine(id, 2, "0,512")), LearnedCorrection("Mele", fruit))

            assertEquals("Mele", details(id).lines[2].name)
            assertEquals(fruit, details(id).lines[2].category?.id)
        }

    @Test
    fun `a product correction with only a category keeps the names`() =
        runBlocking {
            val dairy = categoryId("dairy_eggs")
            val id = save(lidl)
            val mozz = details(id).lines[1].item
            corrections.saveItem(id, 1, ItemEdit(mozz, "Mozzarella", null), learn = null)

            corrections.saveProduct(listOf(ProductLine(id, 1, "MOZZ FDL")), LearnedCorrection(null, dairy))

            assertEquals("Mozzarella", details(id).lines[1].name)
            assertEquals(dairy, details(id).lines[1].category?.id)
        }

    @Test
    fun `items can be added and deleted`() =
        runBlocking {
            val id = save(lidl)

            corrections.saveItem(id, null, ItemEdit(ParsedItem("PANE", EuroAmount(120)), null, null), null)
            corrections.deleteItem(id, 0)

            assertEquals(listOf("MOZZ FDL", "PANE"), details(id).lines.map { it.item.description })
            corrections.deleteItem(id, 1)
            assertEquals(listOf("MOZZ FDL"), details(id).lines.map { it.item.description })
        }

    @Test
    fun `header and checked are saved`() =
        runBlocking {
            val id = save(lidl)

            corrections.saveHeader(id, " Lidl Esempio ", LocalDate.of(2026, 11, 20), EuroAmount(300))
            corrections.setChecked(id, true)

            val details = details(id)
            assertEquals("Lidl Esempio", details.content.store)
            assertEquals(LocalDate.of(2026, 11, 20), details.content.date)
            assertEquals(EuroAmount(300), details.content.total)
            assertFalse(details.needsReview)
            assertFalse(details.itemsEdited)
        }

    private val unreadableShop = "SUPERM\nP.IVA 01234560587\nDESCRIZIONE\nLATTE 1,29\nTOTALE 1,29"

    @Test
    fun `a store typed once names every receipt with the same VAT number`() =
        runBlocking {
            val first = save(unreadableShop)
            val second = save(unreadableShop)
            val elsewhere = save(unreadableShop.replace("01234560587", "07654320154"))
            assertEquals(null, details(second).content.store)

            corrections.saveHeader(first, " Pewex ", null, null)

            assertEquals("Pewex", details(second).content.store)
            assertEquals(null, details(elsewhere).content.store)
            val listed = receipts.observeReceipts().first().associate { it.id to it.details?.content?.store }
            assertEquals(mapOf(first to "Pewex", second to "Pewex", elsewhere to null), listed)
        }

    @Test
    fun `a store read on one receipt names the others but never replaces a name read or typed`() =
        runBlocking {
            save("PEWEX\n$unreadableShop")
            val unreadable = save(unreadableShop)
            val read = save("LIDL\n$unreadableShop")
            val typed = save(unreadableShop)
            corrections.saveHeader(typed, "Sotto casa", null, null)

            assertEquals("Lidl", details(read).content.store)
            assertEquals("Sotto casa", details(typed).content.store)
            // What the user typed wins over what was read elsewhere.
            assertEquals("Sotto casa", details(unreadable).content.store)
        }

    @Test
    fun `saving the date does not turn a store only shown into one typed`() =
        runBlocking {
            val typed = save(unreadableShop)
            val other = save(unreadableShop)
            corrections.saveHeader(typed, "Pewx", null, null)

            corrections.saveHeader(other, details(other).content.store, LocalDate.of(2026, 12, 20), null)
            corrections.saveHeader(typed, "Pewex", null, null)

            assertEquals("Pewex", details(other).content.store)
            assertEquals(LocalDate.of(2026, 12, 20), details(other).content.date)
        }

    private val greengrocer = "PACHINO 3\nVIA DEGLI ESEMPI 1\nkg €/kg\n1,200 1,00 1,20\n0,450 2,50 1,13\nTot 2,33"
    private val fadedGreengrocer = "PACHINO 3\nVIA DEGLI ESEMPI 1\nxq\nl:J 1,20\n. J 1,13\nl,: 1,50\nA. T.r 3,83"

    @Test
    fun `a category given to a store is for what is not recognised on all its receipts`() =
        runBlocking {
            val stores = RoomStoreCategoryRepository(database.categoryDao(), database.categoryEditDao())
            val good = save(greengrocer)
            val faded = save(fadedGreengrocer)
            val elsewhere = save(fadedGreengrocer.replace("PACHINO", "MERCATO"))
            val meat = categoryId("meat")
            assertEquals(listOf(null, null, null), details(faded).lines.map { it.category })

            corrections.saveHeader(good, "Pachino", null, null)
            stores.set(" PACHINO ", meat)

            assertEquals("Pachino", details(faded).content.store)
            assertEquals(SumCheck.Matches, details(faded).sumCheck)
            assertEquals(listOf(meat, meat, meat), details(faded).lines.map { it.category?.id })
            // Also instead of the fruit and vegetables that scale rows get without one.
            assertEquals(listOf(meat, meat), details(good).lines.map { it.category?.id })
            assertEquals(listOf(null, null, null), details(elsewhere).lines.map { it.category })

            stores.set("Pachino", null)

            assertEquals(emptyMap(), stores.observe().first())
            assertEquals(listOf(null, null, null), details(faded).lines.map { it.category })
        }

    @Test
    fun `a product corrected where the store was learned is remembered for that store`() =
        runBlocking {
            save("PEWEX\n$unreadableShop")
            val id = save(unreadableShop)
            val milk = details(id).lines.single().item

            corrections.saveItem(id, 0, ItemEdit(milk, "Latte fresco", null), LearnedCorrection("Latte fresco", null))

            assertEquals("Latte fresco", database.categoryDao().findRule("LATTE", "Pewex")?.name)
        }

    @Test
    fun `a product corrected from the statistics is remembered for the learned store`() =
        runBlocking {
            save("PEWEX\n$unreadableShop")
            val ids = List(2) { save(unreadableShop) }

            corrections.saveProduct(ids.map { ProductLine(it, 0, "LATTE") }, LearnedCorrection("Latte fresco", null))

            assertEquals("Latte fresco", database.categoryDao().findRule("LATTE", "Pewex")?.name)
            assertEquals(null, database.categoryDao().findRule("LATTE", null))
        }
}
