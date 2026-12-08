package com.ordelees.app.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * Packaged foods from Open Food Facts (openfoodfacts.org), the open database of
 * millions of products, by name or barcode. Data under the Open Database License.
 */
object OpenFoodFacts {
    private const val FIELDS = "code,product_name,product_name_en,generic_name,brands,nutriments,serving_size,serving_quantity,quantity,product_quantity_unit,serving_quantity_unit"

    /** Products matching [query], best first. Throws on network errors. */
    fun search(query: String, pageSize: Int = 30): List<Food> {
        val q = Http.encode(mapOf("q" to query, "page_size" to pageSize.toString(), "fields" to FIELDS, "langs" to "en"))
        val primary = runCatching {
            parseList(Http.get("https://search.openfoodfacts.org/search?$q"))
        }
        primary.getOrNull()?.takeIf { it.isNotEmpty() }?.let { return it }
        // The classic search, if the new one is down or finds nothing.
        val legacy = Http.encode(
            mapOf(
                "search_terms" to query, "search_simple" to "1", "action" to "process", "json" to "1",
                "page_size" to pageSize.toString(), "fields" to FIELDS,
            ),
        )
        return runCatching { parseList(Http.get("https://world.openfoodfacts.org/cgi/search.pl?$legacy", timeoutMs = 20_000)) }
            .getOrElse { e -> primary.exceptionOrNull()?.let { throw it } ?: throw e }
    }

    /** The product with this barcode, or null if Open Food Facts doesn't know it. */
    fun product(barcode: String): Food? {
        val text = try {
            Http.get("https://world.openfoodfacts.org/api/v2/product/${barcode.filter(Char::isDigit)}?fields=$FIELDS")
        } catch (e: HttpError) {
            if (e.code == 404) return null else throw e
        }
        val o = JSONObject(text)
        if (o.optInt("status", 0) != 1) return null
        return parse(o.optJSONObject("product") ?: return null, barcode)
    }

    /** Either search's answer: {"hits": [...]} or {"products": [...]}. */
    fun parseList(text: String): List<Food> {
        val o = JSONObject(text)
        val a: JSONArray = o.optJSONArray("hits") ?: o.optJSONArray("products") ?: return emptyList()
        return (0 until a.length()).mapNotNull { a.optJSONObject(it)?.let { p -> parse(p, null) } }
            .distinctBy { it.ref }
    }

    /** A product as a [Food] per 100 g, or null if it has no energy value. */
    fun parse(p: JSONObject, barcode: String?): Food? {
        val n = p.optJSONObject("nutriments") ?: return null
        val code = barcode ?: p.optString("code").ifEmpty { return null }
        val name = listOf("product_name", "product_name_en", "generic_name")
            .map { p.optString(it).trim() }.firstOrNull { it.isNotEmpty() } ?: return null
        val kcal = n.optNumber("energy-kcal_100g")
            ?: n.optNumber("energy_100g")?.let { it / 4.184 } // kJ
            ?: return null
        val sodium = n.optNumber("sodium_100g")?.times(1000) ?: n.optNumber("salt_100g")?.times(400)
        val brand = brands(p)
        val servingGrams = p.optNumber("serving_quantity")?.takeIf { it > 0 && it < 5000 }
        val servingSize = p.optString("serving_size").trim()
        val portions = buildList {
            if (servingGrams != null) add((if (servingSize.isNotEmpty()) "1 serving ($servingSize)" else "1 serving") to servingGrams)
        }
        return Food(
            source = Source.OFF,
            ref = code,
            name = name,
            brand = brand,
            barcode = code,
            nutrients = Nutrients(
                kcal = kcal,
                protein = n.optNumber("proteins_100g"),
                carbs = n.optNumber("carbohydrates_100g"),
                fat = n.optNumber("fat_100g"),
                fiber = n.optNumber("fiber_100g"),
                sugar = n.optNumber("sugars_100g"),
                sodium = sodium,
            ),
            portions = portions,
        )
    }

    private fun brands(p: JSONObject): String? = when (val b = p.opt("brands")) {
        is JSONArray -> (0 until b.length()).map { b.optString(it) }
        is String -> b.split(',')
        else -> emptyList()
    }.map(::brandName).firstOrNull { it.isNotEmpty() }

    /** "Ferrero" as is; tags like "xx:nutella" or "ben-jerry-s" as "Nutella", "Ben Jerry S". */
    fun brandName(raw: String): String {
        val b = raw.trim()
        if (!b.contains(':') && b != b.lowercase()) return b
        return b.substringAfter(':').replace('-', ' ').split(' ').filter { it.isNotEmpty() }
            .joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
    }
}
