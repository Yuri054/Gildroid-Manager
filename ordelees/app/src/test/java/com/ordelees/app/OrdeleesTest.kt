package com.ordelees.app

import com.ordelees.app.data.Activity
import com.ordelees.app.data.Food
import com.ordelees.app.data.Gemini
import com.ordelees.app.data.GeminiError
import com.ordelees.app.data.HttpError
import com.ordelees.app.ui.screens.Draft
import com.ordelees.app.data.GoalSettings
import com.ordelees.app.data.Goals
import com.ordelees.app.data.MacroSplit
import com.ordelees.app.data.Nutrients
import com.ordelees.app.data.OpenFoodFacts
import com.ordelees.app.data.Profile
import com.ordelees.app.data.Search
import com.ordelees.app.data.Sex
import com.ordelees.app.data.Source
import com.ordelees.app.data.Strava
import com.ordelees.app.data.Trend
import com.ordelees.app.data.Weight
import com.ordelees.app.data.dailyKcal
import com.ordelees.app.data.parseAmount
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.util.zip.GZIPInputStream

class OrdeleesTest {
    private val banana = "SR\tBananas, raw\t89\t1.1\t22.8\t0.3\t2.6\t12.2\t1\t1 cup, mashed=225|1 medium (7\" to 7-7/8\" long)=118"

    @Test fun usdaLine() {
        val f = Food.fromUsdaLine(7, banana)!!
        assertEquals("Bananas, raw", f.name)
        assertEquals(89.0, f.nutrients.kcal, 0.0)
        assertEquals(2, f.portions.size)
        assertEquals(118.0, f.portions[1].second, 0.0)
        // A medium banana is offered first.
        val (m, amount) = f.defaultAmount()
        assertTrue(m.label.startsWith("1 medium"))
        assertEquals(1.0, amount, 0.0)
        assertEquals(105.0, f.nutrients.kcal * amount * m.factor, 0.1)
    }

    @Test fun measuresPerServing() {
        val f = Food(Source.CUSTOM, "1", "Bread", nutrients = Nutrients(80.0, 3.0, 15.0, 1.0), perServing = "1 slice", servingGrams = 32.0)
        val ms = f.measures()
        assertEquals(listOf("1 slice", "g", "oz"), ms.map { it.label })
        // 64 g is two slices.
        assertEquals(160.0, f.nutrients.kcal * 64 * ms[1].factor, 0.001)
    }

    @Test fun foodJsonRoundTrip() {
        val f = Food(Source.OFF, "123", "Oat drink", brand = "Oatly", barcode = "123", nutrients = Nutrients(46.0, 1.0, 6.7, 1.5, 0.8, 4.0, 40.0), portions = listOf("1 serving (250 ml)" to 250.0))
        assertEquals(f, Food.fromJson(f.toJson()))
    }

    @Test fun amounts() {
        assertEquals(1.5, parseAmount("1,5")!!, 0.0)
        assertEquals(0.5, parseAmount("1/2")!!, 0.0)
        assertEquals(1.25, parseAmount("1 1/4")!!, 0.0)
        assertNull(parseAmount("abc"))
        assertNull(parseAmount("1/0"))
        assertNull(parseAmount(""))
    }

    @Test fun searchRanksPlainFoodsFirst() {
        val tokens = Search.tokens("Apples")
        assertEquals(listOf("apple"), tokens)
        val names = listOf(
            "Babyfood, juice, apple",
            "Apples, raw, with skin, fuji",
            "Pie, apple, commercially prepared, enriched flour",
            "Apples, raw, with skin",
            "APPLEBEE'S, chili",
        )
        val ranked = names.sortedByDescending { Search.score(it, tokens) }
        assertEquals("Apples, raw, with skin", ranked.first())
        assertTrue(ranked.indexOf("APPLEBEE'S, chili") > ranked.indexOf("Apples, raw, with skin, fuji"))
        assertTrue(Search.score("Bananas, raw", tokens) < 0)
        assertEquals("creme brulee", Search.normalize("Crème brûlée"))
    }

    @Test fun goals() {
        val p = Profile(Sex.MALE, 1990, 180.0, Activity.MODERATE)
        val today = LocalDate.of(2026, 6, 1)
        // 10*80 + 6.25*180 - 5*36 + 5 = 1750
        assertEquals(1750.0, Goals.bmr(p, 80.0, today), 0.001)
        assertEquals(2713, Goals.maintenance(p, 80.0, today))
        // Losing half a kilo a week takes off 550 a day.
        assertEquals(2160, Goals.dailyGoal(p, 80.0, -0.5, today))
        // Never below the floor.
        assertEquals(1200, Goals.dailyGoal(p.copy(sex = Sex.FEMALE, activity = Activity.SEDENTARY, heightCm = 150.0), 45.0, -1.0, today))
        val eta = Goals.eta(p, 80.0, 75.0, 2160, today)!!
        assertTrue(eta.isAfter(today.plusDays(60)) && eta.isBefore(today.plusDays(80)))
        assertNull(Goals.eta(p, 80.0, 75.0, 3000, today))
    }

    @Test fun goalSettings() {
        assertEquals(2000, GoalSettings().dailyKcal(80.0))
        assertEquals(1800, GoalSettings(manualKcal = 1800).dailyKcal(null))
        val g = GoalSettings(profile = Profile(Sex.MALE, 1990, 180.0, Activity.MODERATE), goalKg = 85.0, rate = -0.5, set = true)
        // Already under the goal weight: maintain instead of losing more.
        assertEquals(Goals.dailyGoal(g.profile, 80.0, 0.0), g.dailyKcal(80.0))
        assertEquals(Triple(150, 270, 80), MacroSplit(25, 45, 30).grams(2400))
    }

    @Test fun trendFollowsSlowly() {
        val t = Trend.of(listOf(Weight(1, 80.0), Weight(2, 81.0), Weight(3, 79.0)))
        assertEquals(80.0, t[0].kg, 0.0)
        assertEquals(80.1, t[1].kg, 1e-9)
        assertEquals(80.1 + 0.1 * (79.0 - 80.1), t[2].kg, 1e-9)
        // A gap of a week moves it further.
        val gap = Trend.of(listOf(Weight(1, 80.0), Weight(8, 70.0)))
        assertTrue(gap[1].kg < 76.0)
    }

    @Test fun openFoodFactsProduct() {
        val p = JSONObject(
            """{"code":"3017620422003","product_name":"Nutella","brands":"Ferrero,Nutella",
               "serving_quantity":15,"serving_size":"15 g",
               "nutriments":{"energy-kcal_100g":539,"proteins_100g":6.3,"carbohydrates_100g":57.5,"fat_100g":30.9,"sugars_100g":56.3,"salt_100g":0.107}}""",
        )
        val f = OpenFoodFacts.parse(p, null)!!
        assertEquals("Ferrero", f.brand)
        assertEquals(539.0, f.nutrients.kcal, 0.0)
        assertEquals(42.8, f.nutrients.sodium!!, 0.01)
        val (m, amount) = f.defaultAmount()
        assertEquals("1 serving (15 g)", m.label)
        assertEquals(80.85, f.nutrients.kcal * amount * m.factor, 0.001)
        // Energy only in kJ.
        val kj = OpenFoodFacts.parse(JSONObject("""{"code":"1","product_name":"X","nutriments":{"energy_100g":418.4}}"""), null)!!
        assertEquals(100.0, kj.nutrients.kcal, 0.001)
        assertNull(OpenFoodFacts.parse(JSONObject("""{"code":"1","product_name":"X","nutriments":{}}"""), null))
        assertEquals("Nutella", OpenFoodFacts.brandName("xx:nutella"))
        assertEquals("Ferrero", OpenFoodFacts.brandName(" Ferrero "))
        assertEquals("Ben Jerry S", OpenFoodFacts.brandName("ben-jerry-s"))
        // Both search answers.
        assertEquals(1, OpenFoodFacts.parseList("""{"hits":[$p]}""").size)
        assertEquals(1, OpenFoodFacts.parseList("""{"products":[$p, $p]}""").size)
    }

    @Test fun stravaActivity() {
        val s = JSONObject("""{"id":42,"name":"Morning Run","sport_type":"Run","moving_time":1800,"start_date_local":"2026-05-03T07:15:00Z"}""")
        val a = Strava.activity(s, 350.0, 70.0)!!
        assertEquals(LocalDate.of(2026, 5, 3).toEpochDay(), a.day)
        assertEquals(350.0, a.kcal, 0.0)
        assertEquals(30, a.minutes)
        // No calories from Strava: worked out from the sport.
        val est = Strava.activity(s, null, 70.0)!!
        assertEquals(9.8 * 70 * 0.5, est.kcal, 0.001)
        val ride = JSONObject("""{"id":43,"name":"Ride","type":"Ride","moving_time":3600,"kilojoules":600,"start_date_local":"2026-05-03T17:00:00Z"}""")
        assertEquals(600.0, Strava.activity(ride, 0.0, 70.0)!!.kcal, 0.0)
    }

    @Test fun bundledFoodList() {
        val asset = File("src/main/assets/foods.tsv.gz")
        val lines = GZIPInputStream(asset.inputStream()).bufferedReader().readLines()
        assertTrue("only ${lines.size} foods", lines.size > 7000)
        val foods = lines.mapIndexedNotNull { i, l -> Food.fromUsdaLine(i + 1L, l) }
        assertEquals(lines.size, foods.size)
        val apple = foods.firstOrNull { it.name == "Apples, raw, with skin" }
        assertNotNull(apple)
        assertEquals(52.0, apple!!.nutrients.kcal, 1.0)
    }

    @Test
    fun geminiRequestCarriesPhotoTextAndSchema() {
        val body = JSONObject(Gemini.requestBody("two eggs", byteArrayOf(1, 2, 3)))
        val parts = body.getJSONArray("contents").getJSONObject(0).getJSONArray("parts")
        assertEquals("AQID", parts.getJSONObject(0).getJSONObject("inline_data").getString("data"))
        assertEquals("image/jpeg", parts.getJSONObject(0).getJSONObject("inline_data").getString("mime_type"))
        assertTrue(parts.getJSONObject(1).getString("text").contains("two eggs"))
        val config = body.getJSONObject("generationConfig")
        assertEquals("application/json", config.getString("responseMimeType"))
        assertTrue(config.getJSONObject("responseSchema").getJSONObject("properties").has("items"))
        // Text alone: no image part.
        val textOnly = JSONObject(Gemini.requestBody("a banana", null))
        assertEquals(1, textOnly.getJSONArray("contents").getJSONObject(0).getJSONArray("parts").length())
    }

    @Test
    fun geminiAnswerBecomesFoods() {
        val answer = JSONObject().put("items", org.json.JSONArray()
            .put(JSONObject().put("name", "Scrambled eggs").put("portion", "2 large eggs").put("grams", 120)
                .put("kcal", 182).put("protein", 12.5).put("carbs", 2).put("fat", 13.8).put("sodium_mg", 340))
            .put(JSONObject().put("name", "Toast").put("portion", "1 slice").put("grams", 30)
                .put("protein", 3).put("carbs", 14).put("fat", 1))
            .put(JSONObject().put("name", " ").put("portion", "x")))
            .put("note", "Butter used for cooking is a guess.")
        val response = JSONObject().put("candidates", org.json.JSONArray().put(JSONObject()
            .put("finishReason", "STOP")
            .put("content", JSONObject().put("parts", org.json.JSONArray()
                .put(JSONObject().put("text", "thinking…").put("thought", true))
                .put(JSONObject().put("text", answer.toString())))))).toString()
        val guess = Gemini.parse(response)
        assertEquals(2, guess.items.size)
        assertEquals("Butter used for cooking is a guess.", guess.note)
        val eggs = guess.items[0]
        assertEquals(182.0, eggs.nutrients.kcal, 0.01)
        assertEquals(340.0, eggs.nutrients.sodium!!, 0.01)
        // No kcal given: worked out from the macros.
        assertEquals(4 * 3 + 4 * 14 + 9 * 1.0, guess.items[1].nutrients.kcal, 0.01)
        // Logged as one portion, also measurable in grams.
        val food = eggs.toFood(1L, 0)
        assertEquals(Source.QUICK, food.source)
        val ms = food.measures()
        assertEquals("2 large eggs", ms.first().label)
        assertEquals(182.0, (food.nutrients * ms.first().factor).kcal, 0.01)
        val grams = ms.first { it.label == "g" }
        assertEquals(182.0, (food.nutrients * (120 * grams.factor)).kcal, 0.01)
    }

    @Test
    fun geminiFailuresReadPlainly() {
        val blocked = JSONObject().put("promptFeedback", JSONObject().put("blockReason", "SAFETY")).toString()
        assertTrue(runCatching { Gemini.parse(blocked) }.exceptionOrNull() is GeminiError)
        val badKey = HttpError(400, JSONObject().put("error", JSONObject().put("message", "API key not valid. Please pass a valid API key.")).toString())
        assertTrue(Gemini.errorMessage(badKey).contains("API key"))
        assertTrue(Gemini.errorMessage(HttpError(429, "{}")).contains("limit"))
    }

    @Test
    fun editedDraftScalesTheRest() {
        val eggs = Gemini.parse(JSONObject().put("candidates", org.json.JSONArray().put(JSONObject().put("content",
            JSONObject().put("parts", org.json.JSONArray().put(JSONObject().put("text",
                JSONObject().put("items", org.json.JSONArray().put(JSONObject().put("name", "Eggs").put("portion", "2")
                    .put("grams", 100).put("kcal", 150).put("protein", 12).put("carbs", 1).put("fat", 10).put("sodium_mg", 200))).toString())))))).toString())
            .items.single()
        val d = Draft.of(eggs)
        assertEquals("150", d.kcal)
        val doubled = d.copy(kcal = "300").toItem()
        assertEquals(400.0, doubled.nutrients.sodium!!, 0.01)
        // Survives saving and restoring.
        assertEquals(d, Draft.fromJson(d.toJson()))
        // Calories cleared: worked out from the macros.
        assertEquals(4 * 12 + 4 * 1 + 9 * 10.0, d.copy(kcal = "").kcalValue!!, 0.01)
    }

    @Test
    fun loggingStreaks() {
        val days = setOf(10L, 11L, 12L, 20L, 21L)
        assertEquals(2, com.ordelees.app.data.ProgressProvider.streak(days, 21))
        // Today not logged yet: the streak up to yesterday still counts.
        assertEquals(2, com.ordelees.app.data.ProgressProvider.streak(days, 22))
        // Two missed days are forgiven; a third ends it.
        assertEquals(2, com.ordelees.app.data.ProgressProvider.streak(days, 23))
        assertEquals(2, com.ordelees.app.data.ProgressProvider.streak(days, 24))
        assertEquals(0, com.ordelees.app.data.ProgressProvider.streak(days, 25))
        assertEquals(3, com.ordelees.app.data.ProgressProvider.longest(days))
        assertEquals(0, com.ordelees.app.data.ProgressProvider.longest(emptySet()))
    }

    @Test
    fun geminiFallsBackToStableFlashModels() {
        val available = listOf(
            "gemini-flash-latest", "gemini-2.0-flash", "gemini-2.5-flash", "gemini-2.5-flash-lite",
            "gemini-2.5-flash-image", "gemini-2.5-flash-preview-tts", "gemini-3-flash-preview",
            "gemini-2.5-pro", "text-embedding-004",
        )
        assertEquals(
            listOf("gemini-2.5-flash", "gemini-2.5-flash-lite", "gemini-2.0-flash", "gemini-3-flash-preview"),
            Gemini.fallbacks(available, "gemini-flash-latest"),
        )
    }

    @Test
    fun geminiServerErrorsSayWhy() {
        val overloaded = """{"error":{"code":503,"message":"The model is overloaded. Please try again later.","status":"UNAVAILABLE"}}"""
        assertTrue(Gemini.errorMessage(HttpError(503, overloaded)).contains("overloaded"))
        assertTrue(Gemini.errorMessage(HttpError(500, "")).contains("500"))
        val loose = JSONObject(Gemini.requestBody("toast", null, strict = false))
        assertFalse(loose.getJSONObject("generationConfig").has("responseSchema"))
    }
}
