package pl.scanprice.data

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import pl.scanprice.model.ExchangeRate
import java.math.BigDecimal
import java.time.LocalDate
import java.util.concurrent.TimeUnit

class NbpClient(
    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build(),
) {
    fun fetchEurPln(): ExchangeRate {
        val request = Request.Builder()
            .url("https://api.nbp.pl/api/exchangerates/rates/a/eur/?format=json")
            .header("Accept", "application/json")
            .build()

        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                error("NBP zwróciło HTTP ${response.code}")
            }
            val body = response.body?.string().orEmpty()
            if (body.isBlank()) error("Pusta odpowiedź z NBP")
            val json = JSONObject(body)
            val rate = json.getJSONArray("rates").getJSONObject(0)
            return ExchangeRate(
                plnPerEur = BigDecimal(rate.getString("mid")),
                effectiveDate = LocalDate.parse(rate.getString("effectiveDate")),
                tableNo = rate.getString("no"),
            )
        }
    }
}
