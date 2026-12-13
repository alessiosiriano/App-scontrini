package io.github.alessiosiriano.scontrini.tools.productdb

import io.github.alessiosiriano.scontrini.core.category.Categorizer
import io.github.alessiosiriano.scontrini.core.category.CategoryChoice
import io.github.alessiosiriano.scontrini.core.category.DefaultCategory
import io.github.alessiosiriano.scontrini.core.category.ProductKey
import io.github.alessiosiriano.scontrini.core.category.ProductWordTable
import io.github.alessiosiriano.scontrini.core.receipt.ReceiptParser
import java.io.File
import java.io.InputStream
import java.net.URI
import java.time.LocalDate
import java.util.zip.GZIPInputStream

/** One export of the Open Facts family: tab separated, gzip compressed, one product per line. */
enum class Source(
    val label: String,
    val url: String,
    /** Every product of the source is in this category; otherwise the rules of [sections] decide, in order. */
    val fixed: DefaultCategory?,
    val sections: List<String>,
) {
    FOOD(
        "Open Food Facts",
        "https://static.openfoodfacts.org/data/en.openfoodfacts.org.products.csv.gz",
        null,
        listOf("food", "nonfood"),
    ),
    BEAUTY(
        "Open Beauty Facts",
        "https://static.openbeautyfacts.org/data/en.openbeautyfacts.org.products.csv.gz",
        DefaultCategory.PERSONAL_CARE,
        emptyList(),
    ),
    PET_FOOD(
        "Open Pet Food Facts",
        "https://static.openpetfoodfacts.org/data/en.openpetfoodfacts.org.products.csv.gz",
        DefaultCategory.PETS,
        emptyList(),
    ),
    PRODUCTS(
        "Open Products Facts",
        "https://static.openproductsfacts.org/data/en.openproductsfacts.org.products.csv.gz",
        null,
        listOf("nonfood"),
    ),
}

/** What one source gave, for the report. */
class SourceStats(
    val source: Source,
) {
    var rows = 0
    var selected = 0
    var used = 0
    val unmappedTags = HashMap<String, Int>()
}

/** A product kept for training the category model: its first name, brands and category. */
class Product(
    val name: String,
    val brands: String,
    val category: DefaultCategory,
    /** The Italian name, when the database has one: readable names are taught from these only. */
    val italianName: String = "",
)

/**
 * Usage: `<table output> <report output> <corpus directory> [SOURCE=path-or-url ...] [--min-food-products=N]
 * [--model=<model output>] [--names=<name words output>] [--name-pairs=<training pairs output>]
 * [--catalog=<product names output>]`.
 * Without overrides the exports are downloaded from the Open Facts servers. The job fails when fewer than N
 * (default 50 000) Open Food Facts products could be used.
 */
fun main(args: Array<String>) {
    require(args.size >= PATH_ARGS) { "Usage: <table output> <report output> <corpus directory> [SOURCE=location ...]" }
    val overrides =
        args.drop(PATH_ARGS).filterNot { it.startsWith("--") }.associate {
            it.substringBefore('=') to
                it.substringAfter('=')
        }
    val rules = CategoryRules.load()
    val counter = WordCounter()
    val products = mutableListOf<Product>()
    val stats =
        Source.entries.map { source ->
            val location = overrides[source.name] ?: source.url
            println("Reading ${source.label} from $location")
            readSource(
                source,
                open(location),
                rules,
                counter,
                products,
            ).also { println("  ${it.selected} products selected") }
        }
    // A changed export format must stop the job, not replace the table with an empty one.
    val minimum = args.firstOrNull { it.startsWith(MIN_PRODUCTS_ARG) }?.substringAfter('=')?.toInt() ?: MIN_FOOD_USED
    val food = stats.first { it.source == Source.FOOD }
    check(food.used >= minimum) { "Only ${food.used} Open Food Facts products used: has the export format changed?" }
    val lines = counter.tableLines()
    File(args[0]).writeText((header() + lines).joinToString("\n", postfix = "\n"))
    println("Wrote ${lines.size} lines to ${args[0]}")
    val table = ProductWordTable.parse(lines.asSequence())
    val modelPath = args.firstOrNull { it.startsWith(MODEL_ARG) }?.substringAfter('=')
    val modelReport = modelPath?.let { trainModel(products, File(it), File(args[2])) }.orEmpty()
    val namesPath = args.firstOrNull { it.startsWith(NAMES_ARG) }?.substringAfter('=')
    val namesReport = namesPath?.let { buildNames(products, File(it), File(args[2])) }.orEmpty()
    val pairsPath = args.firstOrNull { it.startsWith(PAIRS_ARG) }?.substringAfter('=')
    val pairsReport = pairsPath?.let { writeNamePairs(products, File(it)) }.orEmpty()
    val catalogPath = args.firstOrNull { it.startsWith(CATALOG_ARG) }?.substringAfter('=')
    val catalogReport = catalogPath?.let { buildCatalog(products, File(it), File(args[2])) }.orEmpty()
    File(args[1]).writeText(
        report(stats, counter, table, File(args[2])) + modelReport + namesReport + pairsReport + catalogReport,
    )
}

private fun open(location: String): InputStream {
    val raw = if (location.contains("://")) URI(location).toURL().openStream() else File(location).inputStream()
    return GZIPInputStream(raw.buffered(BUFFER), BUFFER)
}

private fun readSource(
    source: Source,
    input: InputStream,
    rules: Map<String, CategoryRules>,
    counter: WordCounter,
    products: MutableList<Product>,
): SourceStats {
    val stats = SourceStats(source)
    val sectionRules = source.sections.map { checkNotNull(rules[it]) { "No section [$it]" } }
    input.bufferedReader().useLines { lines ->
        val iterator = lines.iterator()
        val columns =
            iterator
                .next()
                .split('\t')
                .withIndex()
                .associate { it.value to it.index }
        val missing = REQUIRED_COLUMNS - columns.keys
        check(missing.isEmpty()) { "${source.label}: missing columns $missing" }

        fun List<String>.field(name: String): String = columns[name]?.let(::getOrNull).orEmpty()
        iterator.forEach { line ->
            stats.rows++
            // Cheap test first: most of the five million rows are not sold in Italy.
            if (!line.contains(ITALY)) return@forEach
            val fields = line.split('\t')
            val countries = fields.field("countries_tags").split(',')
            // Only products sold in Italy: foreign names share words with Italian receipts that mean something else
            // (read from every country, "COOP" became pet food), and they would fill the table for nothing.
            if (ITALY !in countries) return@forEach
            stats.selected++
            val tags = fields.field("categories_tags").split(',').filter { it.isNotEmpty() }
            val category = source.fixed ?: sectionRules.firstNotNullOfOrNull { it.categoryOf(tags) }
            if (category == null) {
                tags.forEach { stats.unmappedTags.merge(it, 1, Int::plus) }
                return@forEach
            }
            val names = NAME_COLUMNS.map { fields.field(it) }.filter { it.isNotBlank() }
            counter.add(names, fields.field("brands"), category)
            names.firstOrNull()?.let {
                val language = fields.field("lang").ifEmpty { fields.field("lc") }
                val italian =
                    fields.field("product_name_it").ifEmpty {
                        fields
                            .field("product_name")
                            .takeIf { name ->
                                language == "it" || (language.isEmpty() && looksItalian(name))
                            }.orEmpty()
                    }
                products += Product(it, fields.field("brands"), category, italian)
            }
            stats.used++
        }
    }
    return stats
}

private fun header(): List<String> =
    listOf(
        "# Words and brands of products sold in Italy, with the category most of their products belong to.",
        "# Generated by tools/productdb on ${LocalDate.now()}. Columns: word (~ for a brand), category, products in",
        "# that category, products in all.",
        "# Contains information from Open Food Facts, Open Beauty Facts, Open Pet Food Facts and Open Products Facts",
        "# (https://world.openfoodfacts.org), made available under the Open Database License (ODbL) 1.0:",
        "# https://opendatacommons.org/licenses/odbl/1-0/ . This table is a derived database under the same license.",
    )

private fun report(
    stats: List<SourceStats>,
    counter: WordCounter,
    table: ProductWordTable,
    corpus: File,
): String =
    buildString {
        appendLine("# Tabella prodotti: rapporto dell'ultima generazione (${LocalDate.now()})")
        appendLine()
        appendLine("| Fonte | Righe | Vendute in Italia | Con categoria |")
        appendLine("|---|---|---|---|")
        stats.forEach { appendLine("| ${it.source.label} | ${it.rows} | ${it.selected} | ${it.used} |") }
        appendLine()
        appendLine("Voci nella tabella: ${table.size}")
        appendLine()
        appendLine("## Prodotti per categoria e parole più frequenti")
        DefaultCategory.entries.forEach { category ->
            appendLine()
            appendLine("- ${category.key}: ${counter.products[category.ordinal]} prodotti")
            appendLine("  " + counter.topWords(category, TOP_WORDS).joinToString(", ") { "${it.first} (${it.second})" })
        }
        appendLine()
        appendLine("## Categorie delle fonti senza regola (le più frequenti)")
        stats.filter { it.source.sections.isNotEmpty() }.forEach { source ->
            appendLine()
            appendLine("- ${source.source.label}:")
            source.unmappedTags.entries
                .sortedByDescending { it.value }
                .take(TOP_UNMAPPED)
                .forEach { appendLine("  - ${it.key} (${it.value})") }
        }
        appendLine()
        appendLine("## Prove su parole di scontrino")
        appendLine()
        SAMPLES.forEach { appendLine("- $it: ${table.categoryOf(ProductKey.of(it))?.key ?: "-"}") }
        appendLine()
        append(corpusReport(table, corpus))
    }

/** How many lines of the receipts in [corpus] stay "Da assegnare" without and with the table. */
private fun corpusReport(
    table: ProductWordTable,
    corpus: File,
): String =
    buildString {
        val receipts = corpus.listFiles { file -> file.extension == "txt" }.orEmpty().sortedBy { it.name }
        val before = Categorizer(emptyList(), ProductWordTable.empty)
        val after = Categorizer(emptyList(), table)
        var unassignedBefore = 0
        var unassignedAfter = 0
        var lines = 0
        appendLine("## Scontrini di prova (${corpus.path})")
        appendLine()
        receipts.flatMap { ReceiptParser.parse(it.readText()).items }.forEach { item ->
            lines++
            val old = before.classify(item.description, null).category
            val new = after.classify(item.description, null).category
            if (old == CategoryChoice.Unassigned) unassignedBefore++
            if (new == CategoryChoice.Unassigned) unassignedAfter++
            if (old != new) appendLine("- ${item.description}: ${old.label()} -> ${new.label()}")
        }
        appendLine()
        appendLine("Righe: $lines. Da assegnare: $unassignedBefore senza tabella, $unassignedAfter con la tabella.")
    }

private fun CategoryChoice.label(): String =
    when (this) {
        is CategoryChoice.Suggested -> category.key
        CategoryChoice.Unassigned -> "da assegnare"
        else -> toString()
    }

private const val PATH_ARGS = 3
private const val MIN_PRODUCTS_ARG = "--min-food-products="
private const val MODEL_ARG = "--model="
private const val NAMES_ARG = "--names="
private const val PAIRS_ARG = "--name-pairs="
private const val CATALOG_ARG = "--catalog="
private const val MIN_FOOD_USED = 50_000

// "brands" is optional: the Open Beauty Facts export has none.
private val REQUIRED_COLUMNS = setOf("product_name", "categories_tags", "countries_tags")
private const val ITALY = "en:italy"
private const val BUFFER = 1 shl 16
private const val TOP_WORDS = 25
private const val TOP_UNMAPPED = 60
private val NAME_COLUMNS = listOf("product_name", "product_name_it", "abbreviated_product_name", "generic_name")

/** Receipt words read in real receipts, to see the table at work in the report. */
private val SAMPLES =
    listOf(
        "FILETTI DI SGOMBRO P",
        "LENT.GIGANTI VVERDEB",
        "SFOGLIATISS. LORIANA",
        "KINI COOP IT 75-85",
        "POMODORINI FF G400",
        "SALVASLIP COOP MAXI",
        "ALTU.LAVAZZA250GN2",
        "VIGORSOL AST-AIR ACT",
        "EMULSIO SPLENDILEGN",
        "AMMORB. COCCOLINO",
        "CROCCANTINI GATTO",
        "BAGNOSCHIUMA",
        "CANDEGGINA ACE",
        "STRACCHINO",
        "GRISSINI TORINESI",
        "PIADINA ROMAGNOLA",
        "TORTELLINI",
        "HUMMUS",
        "TOFU NATURALE",
        "KOMBUCHA",
        "PROSECCO DOC",
        "SPAZZ. DENTI",
    )
