package mx.com.informadorweb.mxnews.datos

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import kotlin.math.roundToInt

/** Clima de la Ciudad de México con Open-Meteo (sin clave), igual que la versión web. */
object Clima {
    private const val URL = "https://api.open-meteo.com/v1/forecast?latitude=19.43&longitude=-99.13" +
        "&current=temperature_2m,weather_code&timezone=America%2FMexico_City"
    private var ultimo: String? = null
    private var cuando = 0L

    suspend fun texto(http: OkHttpClient): String? = withContext(Dispatchers.IO) {
        if (ultimo != null && System.currentTimeMillis() - cuando < 30 * 60_000) return@withContext ultimo
        runCatching {
            http.newCall(Request.Builder().url(URL).build()).execute().use { r ->
                val c = JSONObject(r.body!!.string()).getJSONObject("current")
                ultimo = "${icono(c.getInt("weather_code"))} ${c.getDouble("temperature_2m").roundToInt()}° CDMX"
                cuando = System.currentTimeMillis()
            }
        }
        ultimo
    }

    fun icono(c: Int) = when {
        c == 0 -> "☀️"; c <= 2 -> "🌤️"; c == 3 -> "☁️"; c <= 48 -> "🌫️"; c <= 67 -> "🌧️"
        c <= 77 -> "🌨️"; c <= 82 -> "🌦️"; else -> "⛈️"
    }
}
