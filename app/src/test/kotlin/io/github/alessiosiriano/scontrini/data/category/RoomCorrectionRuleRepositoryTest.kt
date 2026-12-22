package io.github.alessiosiriano.scontrini.data.category

import android.content.Context
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import io.github.alessiosiriano.scontrini.data.db.ProductRuleEntity
import io.github.alessiosiriano.scontrini.data.db.ScontriniDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35, 36])
class RoomCorrectionRuleRepositoryTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val fileName = "correction-rules-test.db"
    private val database = ScontriniDatabase.builder(context, fileName) { it.key }.build()
    private val repository =
        RoomCorrectionRuleRepository(
            database.categoryDao(),
            database.categoryEditDao(),
            Dispatchers.IO,
            inTransaction = { block -> database.withTransaction { block() } },
            nowEpochMs = { NOW },
        )

    @After
    fun tearDown() {
        database.close()
        context.deleteDatabase(fileName)
    }

    private suspend fun categoryId(key: String) =
        database
            .categoryDao()
            .observeCategories()
            .first()
            .first { it.name == key }
            .id

    private suspend fun insert(rule: ProductRuleEntity) = database.categoryDao().insertRule(rule)

    @Test
    fun `one entry per printed text, with the newest name and category, the most recent first`() =
        runBlocking {
            val dairy = categoryId("dairy_eggs")
            insert(ProductRuleEntity(0, "LATTE PS", "Lidl", "Latte", dairy, 1))
            insert(ProductRuleEntity(0, "LATTE PS", "Coop", "Latte parzialmente scremato", null, 3))
            insert(ProductRuleEntity(0, "MOZZ", null, "Mozzarella", null, 2))

            val rules = repository.observeRules().first()

            assertEquals(listOf("LATTE PS", "MOZZ"), rules.map { it.printed })
            val milk = rules.first()
            assertEquals("Latte parzialmente scremato", milk.name)
            assertEquals(dairy, milk.category?.id)
            assertEquals(listOf("Coop", "Lidl"), milk.stores)
            assertEquals(listOf(null), rules.last().stores)
        }

    @Test
    fun `update changes every store, keeps the date when nothing changes, and forgets an empty rule`() =
        runBlocking {
            val dairy = categoryId("dairy_eggs")
            insert(ProductRuleEntity(0, "LATTE PS", "Lidl", "Latte", dairy, 1))
            insert(ProductRuleEntity(0, "LATTE PS", "Coop", null, dairy, 2))

            repository.update("LATTE PS", "  Latte PS Granarolo ", categoryId = null)
            val stored = database.categoryDao().rulesFor("LATTE PS")
            assertEquals(listOf("Latte PS Granarolo", "Latte PS Granarolo"), stored.map { it.name })
            assertEquals(listOf(null, null), stored.map { it.categoryId })
            assertEquals(listOf(NOW, NOW), stored.map { it.updatedAtEpochMs })

            val later =
                RoomCorrectionRuleRepository(
                    database.categoryDao(),
                    database.categoryEditDao(),
                    Dispatchers.IO,
                    inTransaction = { block -> database.withTransaction { block() } },
                    nowEpochMs = { NOW + 1 },
                )
            later.update("LATTE PS", "Latte PS Granarolo", categoryId = null)
            assertEquals(listOf(NOW, NOW), database.categoryDao().rulesFor("LATTE PS").map { it.updatedAtEpochMs })

            repository.update("LATTE PS", "   ", categoryId = null)
            assertTrue(repository.observeRules().first().isEmpty())
            assertTrue(database.categoryDao().rulesFor("LATTE PS").isEmpty())
        }

    @Test
    fun `a category deleted meanwhile is not remembered`() =
        runBlocking {
            insert(ProductRuleEntity(0, "LATTE PS", "Lidl", "Lat", null, 1))

            repository.update("LATTE PS", "Latte", categoryId = MISSING_CATEGORY)

            val rule = database.categoryDao().rulesFor("LATTE PS").single()
            assertEquals("Latte", rule.name)
            assertNull(rule.categoryId)
        }

    @Test
    fun `forget deletes the printed text in every store, and only that`() =
        runBlocking {
            insert(ProductRuleEntity(0, "LATTE PS", "Lidl", "Latte", null, 1))
            insert(ProductRuleEntity(0, "LATTE PS", "Coop", "Latte", null, 2))
            insert(ProductRuleEntity(0, "MOZZ", "Coop", "Mozzarella", null, 3))

            repository.forget("LATTE PS")

            assertEquals(listOf("MOZZ"), repository.observeRules().first().map { it.printed })
        }

    private companion object {
        const val NOW = 1_000L
        const val MISSING_CATEGORY = 999_999L
    }
}
