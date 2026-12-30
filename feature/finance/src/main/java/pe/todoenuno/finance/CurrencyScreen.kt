package pe.todoenuno.finance

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import pe.todoenuno.design.*
import android.content.Context
import java.net.HttpURLConnection
import java.net.URL
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class ExchangeRate(val base: String, val quote: String, val rate: Double, val date: String)

class ExchangeRepository(context: Context) {
    private val prefs = context.getSharedPreferences("exchange_rates", Context.MODE_PRIVATE)

    fun cached(base: String, quote: String): ExchangeRate? = runCatching {
        val data = JSONObject(prefs.getString("${base}_$quote", null) ?: return null)
        ExchangeRate(base, quote, data.getDouble("rate"), data.getString("date"))
    }.getOrNull()

    suspend fun fetch(base: String, quote: String): ExchangeRate = withContext(Dispatchers.IO) {
        require(base.matches(Regex("[A-Z]{3}")) && quote.matches(Regex("[A-Z]{3}")))
        val connection = URL("https://api.frankfurter.dev/v2/rate/$base/$quote").openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10000; connection.readTimeout = 10000
            connection.setRequestProperty("Accept", "application/json")
            check(connection.responseCode == 200) { "HTTP ${connection.responseCode}" }
            val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            val rate = json.getDouble("rate"); val date = json.getString("date")
            check(rate > 0 && rate.isFinite())
            prefs.edit().putString("${base}_$quote", JSONObject().put("rate", rate).put("date", date).toString()).apply()
            ExchangeRate(base, quote, rate, date)
        } finally { connection.disconnect() }
    }
}

private val currencies = linkedMapOf("PEN" to "Sol", "USD" to "Dólar", "EUR" to "Euro", "BRL" to "Real", "CLP" to "Peso chileno",
    "COP" to "Peso colombiano", "MXN" to "Peso mexicano", "ARS" to "Peso argentino", "GBP" to "Libra", "CNY" to "Yuan", "JPY" to "Yen", "CAD" to "Dólar canadiense")

@Composable
fun CurrencyScreen() {
    val context = LocalContext.current
    val repo = remember(context) { ExchangeRepository(context.applicationContext) }
    val prefs = remember(context) { context.getSharedPreferences("exchange_choice", Context.MODE_PRIVATE) }
    var base by rememberSaveable { mutableStateOf(prefs.getString("base", "USD") ?: "USD") }
    var quote by rememberSaveable { mutableStateOf(prefs.getString("quote", "PEN") ?: "PEN") }
    var amount by rememberSaveable { mutableStateOf("100") }
    var rate by remember { mutableStateOf<ExchangeRate?>(null) }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var round by remember { mutableIntStateOf(0) }
    LaunchedEffect(base, quote, round) {
        prefs.edit().putString("base", base).putString("quote", quote).apply()
        failed = false
        rate = if (base == quote) ExchangeRate(base, quote, 1.0, "") else repo.cached(base, quote)
        if (base == quote) return@LaunchedEffect
        loading = true
        try { rate = repo.fetch(base, quote) } catch (error: Exception) {
            if (error is CancellationException) throw error
            failed = true
        } finally { loading = false }
    }
    val money = remember { DecimalFormat("#,##0.00", DecimalFormatSymbols(Locale.US)) }
    val number = amount.replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }
    val current = rate?.takeIf { it.base == base && it.quote == quote }
    ToolColumn {
        Panel {
            Field(amount, { amount = it.take(14) }, "Tengo", keyboard = KeyboardType.Decimal, suffix = base, error = number == null)
            Picker(currencies.keys.toList(), base, label = { currencies.getValue(it) }) { base = it }
        }
        RoundAction(Ph.swap, "Invertir monedas", Modifier.align(Alignment.CenterHorizontally).rotate(90f), size = 54.dp) {
            val old = base; base = quote; quote = old
        }
        Panel(color = MaterialTheme.colorScheme.primaryContainer) {
            val ink = MaterialTheme.colorScheme.onPrimaryContainer
            Text("Recibo", color = ink)
            Readout(if (number != null && current != null) money.format(number * current.rate) else "–", unit = quote, size = 40.sp, color = ink)
            Picker(currencies.keys.toList(), quote, label = { currencies.getValue(it) }) { quote = it }
        }
        if (current != null && base != quote) Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("1 $base = ${"%.4f".format(Locale.ROOT, current.rate)} $quote", style = MaterialTheme.typography.titleMedium)
                Text("Tasa del ${current.date}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (loading) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
            else IconAction(Ph.arrowsClockwise, "Actualizar", filled = true) { round++ }
        }
        if (failed) Note(if (current != null) "Sin conexión: se usa la última tasa guardada." else "Conéctate a Internet para traer la tasa.", warning = true)
        Note("Es una tasa de referencia de bancos centrales (Frankfurter). En una casa de cambio el precio de compra y venta será distinto.")
    }
}
