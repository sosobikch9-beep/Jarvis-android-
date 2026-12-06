package com.example.tools

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.pow

class ResearchAndUtilityService {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    suspend fun lookupWikipedia(topic: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val slug = URLEncoder.encode(topic.trim().replace(" ", "_"), "UTF-8")
            val req = Request.Builder()
                .url("https://en.wikipedia.org/api/rest_v1/page/summary/$slug")
                .addHeader("User-Agent", "JARVIS-Android/2.0")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("Wikipedia article not found for '$topic'"))
                }
                val json = JSONObject(resp.body?.string().orEmpty())
                val title = json.optString("title", topic)
                val extract = json.optString("extract", "")
                Result.success("$title: $extract")
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getCryptoPrice(coinId: String, vsCurrency: String = "usd"): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                val normalized = when (coinId.trim().lowercase()) {
                    "btc", "bitcoin" -> "bitcoin"
                    "eth", "ethereum" -> "ethereum"
                    "sol", "solana" -> "solana"
                    "doge", "dogecoin" -> "dogecoin"
                    "xrp", "ripple" -> "ripple"
                    else -> coinId.trim().lowercase()
                }
                val cur = vsCurrency.trim().lowercase().ifBlank { "usd" }
                val url = "https://api.coingecko.com/api/v3/simple/price?ids=$normalized&vs_currencies=$cur&include_24hr_change=true"
                val req = Request.Builder().url(url).get().build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext Result.failure(IllegalStateException("CoinGecko HTTP ${resp.code}"))
                    val json = JSONObject(resp.body?.string().orEmpty())
                    val coinObj = json.optJSONObject(normalized)
                        ?: return@withContext Result.failure(IllegalStateException("Coin '$coinId' not found."))
                    val price = coinObj.getDouble(cur)
                    val change = coinObj.optDouble("${cur}_24h_change", 0.0)
                    Result.success("$normalized: $price ${cur.uppercase()} (24h: ${String.format(Locale.US, "%.2f", change)}%)")
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun convertCurrency(amount: Double, fromCode: String, toCode: String): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                val from = fromCode.trim().uppercase()
                val to = toCode.trim().uppercase()
                val req = Request.Builder()
                    .url("https://open.er-api.com/v6/latest/$from")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext Result.failure(IllegalStateException("FX API HTTP ${resp.code}"))
                    val json = JSONObject(resp.body?.string().orEmpty())
                    val rates = json.optJSONObject("rates")
                        ?: return@withContext Result.failure(IllegalStateException("Currency $from unavailable."))
                    if (!rates.has(to)) return@withContext Result.failure(IllegalStateException("Target currency $to unavailable."))
                    val rate = rates.getDouble(to)
                    val converted = amount * rate
                    Result.success("$amount $from = ${String.format(Locale.US, "%.2f", converted)} $to (rate: ${String.format(Locale.US, "%.4f", rate)})")
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    fun convertUnits(value: Double, fromUnit: String, toUnit: String): String {
        val f = fromUnit.trim().lowercase()
        val t = toUnit.trim().lowercase()
        // Temperature
        if ((f in listOf("c", "celsius")) && (t in listOf("f", "fahrenheit"))) {
            return "${String.format(Locale.US, "%.2f", value * 9.0 / 5.0 + 32.0)} °F"
        }
        if ((f in listOf("f", "fahrenheit")) && (t in listOf("c", "celsius"))) {
            return "${String.format(Locale.US, "%.2f", (value - 32.0) * 5.0 / 9.0)} °C"
        }
        // Length -> meters
        val toMeters = mapOf(
            "m" to 1.0, "meter" to 1.0, "meters" to 1.0,
            "km" to 1000.0, "kilometer" to 1000.0, "kilometers" to 1000.0,
            "cm" to 0.01, "mm" to 0.001,
            "mi" to 1609.344, "mile" to 1609.344, "miles" to 1609.344,
            "ft" to 0.3048, "foot" to 0.3048, "feet" to 0.3048,
            "in" to 0.0254, "inch" to 0.0254, "inches" to 0.0254
        )
        if (f in toMeters && t in toMeters) {
            val res = value * toMeters[f]!! / toMeters[t]!!
            return "${String.format(Locale.US, "%.4f", res)} $toUnit"
        }
        // Mass -> grams
        val toGrams = mapOf(
            "g" to 1.0, "gram" to 1.0, "grams" to 1.0,
            "kg" to 1000.0, "kilogram" to 1000.0, "kilograms" to 1000.0,
            "lb" to 453.59237, "lbs" to 453.59237, "pound" to 453.59237, "pounds" to 453.59237,
            "oz" to 28.34952, "ounce" to 28.34952
        )
        if (f in toGrams && t in toGrams) {
            val res = value * toGrams[f]!! / toGrams[t]!!
            return "${String.format(Locale.US, "%.4f", res)} $toUnit"
        }
        return "Direct conversion between $fromUnit and $toUnit is unsupported."
    }

    fun evaluateMath(expression: String): Result<Double> {
        return try {
            val parser = SimpleMathParser(expression.replace("×", "*").replace("÷", "/"))
            Result.success(parser.parse())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private class SimpleMathParser(private val str: String) {
        private var pos = -1
        private var ch = 0

        private fun nextChar() {
            ch = if (++pos < str.length) str[pos].code else -1
        }

        private fun eat(charToEat: Int): Boolean {
            while (ch == ' '.code) nextChar()
            if (ch == charToEat) {
                nextChar()
                return true
            }
            return false
        }

        fun parse(): Double {
            nextChar()
            val x = parseExpression()
            if (pos < str.length) throw IllegalArgumentException("Unexpected character: ${ch.toChar()}")
            return x
        }

        private fun parseExpression(): Double {
            var x = parseTerm()
            while (true) {
                when {
                    eat('+'.code) -> x += parseTerm()
                    eat('-'.code) -> x -= parseTerm()
                    else -> return x
                }
            }
        }

        private fun parseTerm(): Double {
            var x = parseFactor()
            while (true) {
                when {
                    eat('*'.code) -> x *= parseFactor()
                    eat('/'.code) -> x /= parseFactor()
                    else -> return x
                }
            }
        }

        private fun parseFactor(): Double {
            if (eat('+'.code)) return parseFactor()
            if (eat('-'.code)) return -parseFactor()
            var x: Double
            val startPos = pos
            if (eat('('.code)) {
                x = parseExpression()
                eat(')'.code)
            } else if ((ch in '0'.code..'9'.code) || ch == '.'.code) {
                while ((ch in '0'.code..'9'.code) || ch == '.'.code) nextChar()
                x = str.substring(startPos, pos).toDouble()
            } else {
                throw IllegalArgumentException("Unexpected: ${ch.toChar()}")
            }
            if (eat('^'.code)) x = x.pow(parseFactor())
            return x
        }
    }
}
