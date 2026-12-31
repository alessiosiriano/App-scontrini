package io.github.alessiosiriano.scontrini.data.category

import android.content.Context
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import io.github.alessiosiriano.scontrini.core.category.DefaultCategory
import io.github.alessiosiriano.scontrini.data.db.ProductRuleEntity
import io.github.alessiosiriano.scontrini.data.db.ScontriniDatabase
import io.github.alessiosiriano.scontrini.data.db.StoreCategoryEntity
import io.github.alessiosiriano.scontrini.domain.category.CategoryStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35, 36])
class RoomCategoryRepositoryTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val fileName = "categories-test.db"
    private val database = ScontriniDatabase.builder(context, fileName) { it.key }.build()
    private val repository =
        RoomCategoryRepository(
            database.categoryDao(),
            database.categoryEditDao(),
            Dispatchers.IO,
            inTransaction = { block -> database.withTransaction { block() } },
            defaultName = { it.key },
        )

    @After
    fun tearDown() {
        database.close()
        context.deleteDatabase(fileName)
    }

    private val style = CategoryStyle("🧸", 0x123456)

    private suspend fun names() = repository.observeCategories().first().map { it.name }

    private suspend fun id(name: String) =
        repository
            .observeCategories()
            .first()
            .first { it.name == name }
            .id

    @Test
    fun `add, rename and move`() =
        runBlocking {
            repository.add("  Bimbi ", style)
            repository.add("   ", style)
            repository.update(id("Bimbi"), "Bambini", style)
            repository.move(id("Bambini"), -1)

            val names = names()
            assertEquals(DefaultCategory.entries.size + 1, names.size)
            assertEquals(listOf("Bambini", "other"), names.takeLast(2))
        }

    @Test
    fun `the emoji and the colour chosen are saved`() =
        runBlocking {
            repository.add("Bimbi", style)
            repository.update(id("fish"), "fish", CategoryStyle("🦐", 0xFFFFFF))

            val styles = repository.observeCategories().first().associate { it.name to it.style }
            assertEquals(style, styles["Bimbi"])
            assertEquals(CategoryStyle("🦐", 0xFFFFFF), styles["fish"])
            assertEquals(CategoryStyle.of(DefaultCategory.MEAT), styles["meat"])
        }

    @Test
    fun `deleting a category moves its products, corrections and dictionary guesses`() =
        runBlocking {
            val fish = id("fish")
            val meat = id("meat")
            database.categoryDao().insertRule(ProductRuleEntity(0, "ORATA", null, null, fish, 1))

            database.categoryEditDao().setStoreCategory(StoreCategoryEntity("pescheria", fish))
            repository.delete(fish, moveTo = meat)

            assertEquals(DefaultCategory.entries.size - 1, names().size)
            assertEquals(
                meat,
                database
                    .categoryDao()
                    .observeRules()
                    .first()
                    .single()
                    .categoryId,
            )
            val stores = database.categoryDao().observeStoreCategories().first()
            assertEquals(listOf(StoreCategoryEntity("pescheria", meat)), stores)
            val defaults =
                database
                    .categoryDao()
                    .observeDefaults()
                    .first()
                    .associate { it.defaultKey to it.categoryId }
            assertEquals(meat, defaults[DefaultCategory.FISH.key])
        }

    @Test
    fun `a category is never deleted without a valid destination`() =
        runBlocking {
            val fish = id("fish")

            repository.delete(fish, moveTo = fish)
            repository.delete(fish, moveTo = 999)

            assertEquals(DefaultCategory.entries.size, names().size)
        }

    @Test
    fun `a starting category created again takes back the dictionary's guesses`() =
        runBlocking {
            repository.delete(id("fish"), moveTo = id("meat"))
            repository.add("fish", style)

            val defaults =
                database
                    .categoryDao()
                    .observeDefaults()
                    .first()
                    .associate { it.defaultKey to it.categoryId }
            assertEquals(id("fish"), defaults["fish"])
            assertEquals(id("meat"), defaults["meat"])
        }

    @Test
    fun `a starting category renamed on purpose keeps the dictionary's guesses`() =
        runBlocking {
            val meat = id("meat")
            repository.update(meat, "Macelleria", style)
            repository.add("meat", style)

            val defaults =
                database
                    .categoryDao()
                    .observeDefaults()
                    .first()
                    .associate { it.defaultKey to it.categoryId }
            assertEquals(meat, defaults["meat"])
        }
}
