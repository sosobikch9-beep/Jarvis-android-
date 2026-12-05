package com.example.tools

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class WeatherResult(
    val locationName: String,
    val temperatureCelsius: Double,
    val apparentCelsius: Double,
    val humidityPercent: Int,
    val windKmh: Double,
    val condition: String
)

class WeatherService(private val context: Context) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    suspend fun getWeather(locationQuery: String?): Result<WeatherResult> = withContext(Dispatchers.IO) {
        try {
            val trimmed = locationQuery?.trim().orEmpty()
            val (lat, lon, resolvedName) = if (
                trimmed.isEmpty() ||
                trimmed.equals("current", ignoreCase = true) ||
                trimmed.equals("here", ignoreCase = true) ||
                trimmed.equals("my location", ignoreCase = true)
            ) {
                val deviceLoc = getLastKnownLocation()
                if (deviceLoc != null) {
                    Triple(deviceLoc.latitude, deviceLoc.longitude, "Your current location")
                } else {
                    // Fallback to London if no location permission & no city specified
                    geocodeCity("London") ?: return@withContext Result.failure(
                        IllegalStateException("Location unavailable. Please specify a city name.")
                    )
                }
            } else {
                geocodeCity(trimmed) ?: return@withContext Result.failure(
                    IllegalStateException("Could not find location '$trimmed'.")
                )
            }

            val forecastUrl =
                "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                    "&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m" +
                    "&timezone=auto"
            val request = Request.Builder().url(forecastUrl).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("Open-Meteo returned HTTP ${response.code}"))
                }
                val body = response.body?.string().orEmpty()
                val json = JSONObject(body)
                val current = json.getJSONObject("current")
                val temp = current.getDouble("temperature_2m")
                val apparent = current.optDouble("apparent_temperature", temp)
                val humidity = current.optInt("relative_humidity_2m", 0)
                val wind = current.optDouble("wind_speed_10m", 0.0)
                val code = current.optInt("weather_code", 0)

                Result.success(
                    WeatherResult(
                        locationName = resolvedName,
                        temperatureCelsius = temp,
                        apparentCelsius = apparent,
                        humidityPercent = humidity,
                        windKmh = wind,
                        condition = mapWmoCode(code)
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun geocodeCity(city: String): Triple<Double, Double, String>? {
        val encoded = URLEncoder.encode(city, "UTF-8")
        val url = "https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=1&language=en&format=json"
        val request = Request.Builder().url(url).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val body = response.body?.string().orEmpty()
            val json = JSONObject(body)
            val results = json.optJSONArray("results") ?: return null
            if (results.length() == 0) return null
            val first = results.getJSONObject(0)
            val lat = first.getDouble("latitude")
            val lon = first.getDouble("longitude")
            val name = first.optString("name", city)
            val country = first.optString("country", "")
            val label = if (country.isNotBlank()) "$name, $country" else name
            return Triple(lat, lon, label)
        }
    }

    @SuppressLint("MissingPermission")
    private fun getLastKnownLocation(): Location? {
        val hasCoarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasCoarse) return null

        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val providers = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
        for (provider in providers) {
            try {
                val loc = manager.getLastKnownLocation(provider)
                if (loc != null) return loc
            } catch (_: Exception) {
            }
        }
        return null
    }

    private fun mapWmoCode(code: Int): String = when (code) {
        0 -> "Clear sky"
        1, 2, 3 -> "Partly cloudy"
        45, 48 -> "Foggy"
        51, 53, 55 -> "Light drizzle"
        61, 63, 65 -> "Rain"
        66, 67 -> "Freezing rain"
        71, 73, 75, 77 -> "Snow"
        80, 81, 82 -> "Rain showers"
        85, 86 -> "Snow showers"
        95, 96, 99 -> "Thunderstorm"
        else -> "Variable conditions"
    }
}
