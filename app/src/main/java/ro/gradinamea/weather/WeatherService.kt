package ro.gradinamea.weather

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate

data class DailyForecast(
    val date: LocalDate,
    val minTemperature: Double,
    val maxTemperature: Double,
    val precipitationProbability: Int,
    val weatherCode: Int,
    val windSpeedMax: Double = 0.0,
    val humidityMean: Int = 0
)

data class WeatherForecast(
    val days: List<DailyForecast>
)

object WeatherService {

    suspend fun getForecast(latitude: Double, longitude: Double): WeatherForecast = withContext(Dispatchers.IO) {
        val urlString = "https://api.open-meteo.com/v1/forecast" +
            "?latitude=$latitude" +
            "&longitude=$longitude" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max,wind_speed_10m_max,relative_humidity_2m_mean" +
            "&forecast_days=7" +
            "&timezone=Europe%2FBucharest"
        val connection = URL(urlString).openConnection() as HttpURLConnection

        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = 10000
            connection.readTimeout = 10000
            connection.setRequestProperty("Accept", "application/json")

            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                throw Exception("Serviciul meteo a răspuns cu eroarea ${connection.responseCode}.")
            }

            val response = connection.inputStream.bufferedReader().use { it.readText() }
            val daily = JSONObject(response).getJSONObject("daily")

            val dates = daily.getJSONArray("time")
            val codes = daily.getJSONArray("weather_code")
            val minimums = daily.getJSONArray("temperature_2m_min")
            val maximums = daily.getJSONArray("temperature_2m_max")
            val probabilities = daily.getJSONArray("precipitation_probability_max")
            val windSpeeds = if (daily.has("wind_speed_10m_max")) daily.getJSONArray("wind_speed_10m_max") else null
            val humidities = if (daily.has("relative_humidity_2m_mean")) daily.getJSONArray("relative_humidity_2m_mean") else null

            val forecasts = (0 until dates.length()).map { index ->
                DailyForecast(
                    date = LocalDate.parse(dates.getString(index)),
                    minTemperature = minimums.getDouble(index),
                    maxTemperature = maximums.getDouble(index),
                    precipitationProbability = if (probabilities.isNull(index)) 0 else probabilities.getInt(index),
                    weatherCode = codes.getInt(index),
                    windSpeedMax = if (windSpeeds != null && !windSpeeds.isNull(index)) windSpeeds.getDouble(index) else 0.0,
                    humidityMean = if (humidities != null && !humidities.isNull(index)) humidities.getInt(index) else 65
                )
            }

            WeatherForecast(forecasts)
        } finally {
            connection.disconnect()
        }
    }

    fun description(code: Int): String = when (code) {
        0 -> "Cer senin"
        1 -> "Predominant senin"
        2 -> "Parțial noros"
        3 -> "Noros"
        45, 48 -> "Ceață"
        51, 53, 55 -> "Burniță"
        56, 57 -> "Burniță înghețată"
        61, 63, 65 -> "Ploaie"
        66, 67 -> "Ploaie înghețată"
        71, 73, 75 -> "Ninsoare"
        77 -> "Ninsoare grăunțoasă"
        80, 81, 82 -> "Averse"
        85, 86 -> "Averse de ninsoare"
        95 -> "Furtună"
        96, 99 -> "Furtună cu grindină"
        else -> "Condiții variabile"
    }
}
