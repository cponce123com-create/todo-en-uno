package pe.todoenuno.math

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
import kotlin.math.ceil
import kotlin.math.pow

object FinancialMath {
    fun splitBill(amount: Double, tipPercent: Double, people: Int): Double {
        require(amount >= 0 && tipPercent >= 0 && people > 0)
        return amount * (1.0 + tipPercent / 100.0) / people
    }
    /** Cuota fija con tasa nominal anual (TNA) capitalizada cada mes. */
    fun monthlyPayment(principal: Double, annualPercent: Double, months: Int): Double =
        payment(principal, annualPercent / 1200.0, months)

    /** Cuota fija con tasa efectiva anual (TEA), la que publican los bancos en Perú. */
    fun effectivePayment(principal: Double, effectivePercent: Double, months: Int): Double =
        payment(principal, monthlyRate(effectivePercent), months)

    fun monthlyRate(effectivePercent: Double) = (1 + effectivePercent / 100).pow(1 / 12.0) - 1

    private fun payment(principal: Double, rate: Double, months: Int): Double {
        require(principal >= 0 && rate >= 0 && months > 0)
        return if (rate == 0.0) principal / months else principal * rate / (1.0 - (1.0 + rate).pow(-months))
    }
    /** Monto final de un ahorro con aporte al cierre de cada mes. */
    fun savings(initial: Double, monthly: Double, effectivePercent: Double, months: Int): Double {
        require(initial >= 0 && monthly >= 0 && effectivePercent >= 0 && months > 0)
        val rate = monthlyRate(effectivePercent)
        val growth = (1 + rate).pow(months)
        return initial * growth + if (rate == 0.0) monthly * months else monthly * (growth - 1) / rate
    }
    /** Base e impuesto a partir de un total que ya lo incluye. */
    fun withoutTax(total: Double, percent: Double): Pair<Double, Double> {
        require(total >= 0 && percent >= 0)
        val base = total / (1 + percent / 100)
        return base to total - base
    }
    /** Descuentos sucesivos: 20 % + 10 % es 28 %, no 30 %. */
    fun discounted(price: Double, vararg percents: Double): Double {
        require(price >= 0 && percents.all { it in 0.0..100.0 })
        return percents.fold(price) { value, percent -> value * (1 - percent / 100) }
    }
}

@Composable
private fun Result(label: String, value: Double?, detail: String = "") {
    val context = LocalContext.current
    Panel(onClick = { value?.let { context.copyText(label, "%.2f".format(java.util.Locale.ROOT, it)) } },
        color = MaterialTheme.colorScheme.primaryContainer, spacing = 2.dp) {
        val ink = MaterialTheme.colorScheme.onPrimaryContainer
        Text(label, color = ink)
        Readout(value?.takeIf { it.isFinite() }?.let { "S/ " + amount(it) } ?: "–", size = 32.sp, color = ink)
        if (detail.isNotEmpty() && value != null) Text(detail, color = ink, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Money(value: String, label: String, suffix: String = "S/", onChange: (String) -> Unit) =
    Field(value, { onChange(it.take(14)) }, label, keyboard = KeyboardType.Decimal, suffix = suffix, error = number(value) == null)

private enum class MoneyMode(val title: String, val icon: Int) {
    SPLIT("Dividir cuenta", Ph.usersThree), LOAN("Préstamo", Ph.handCoins), SAVE("Ahorro", Ph.coins)
}

@Composable
fun FinancialToolsScreen() {
    var mode by rememberSaveable { mutableStateOf(MoneyMode.SPLIT) }
    ToolColumn {
        Picker(MoneyMode.entries, mode, label = { it.title }, icon = { it.icon }) { mode = it }
        when (mode) {
            MoneyMode.SPLIT -> SplitPanel()
            MoneyMode.LOAN -> LoanPanel()
            MoneyMode.SAVE -> SavingsPanel()
        }
    }
}

@Composable
private fun SplitPanel() {
    var bill by rememberSaveable { mutableStateOf("100") }
    var tip by rememberSaveable { mutableIntStateOf(0) }
    var people by rememberSaveable { mutableIntStateOf(2) }
    val total = number(bill)?.takeIf { it >= 0 }
    val each = total?.let { FinancialMath.splitBill(it, tip.toDouble(), people) }
    Money(bill, "Total de la cuenta") { bill = it }
    SectionTitle("Propina")
    Picker(listOf(0, 5, 10, 15, 20), tip, label = { if (it == 0) "Sin propina" else "$it %" }) { tip = it }
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (people == 1) "1 persona" else "$people personas", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            IconAction(Ph.minus, "Una persona menos", filled = true, enabled = people > 1) { people-- }
            Spacer(Modifier.width(8.dp))
            IconAction(Ph.plus, "Una persona más", filled = true, enabled = people < 99) { people++ }
        }
    }
    Result("Cada uno paga", each, "Total S/ ${amount((each ?: 0.0) * people)}" +
        (each?.let { " · redondeado S/ ${ceil(it - 1e-9).toInt()}" } ?: ""))
}

@Composable
private fun LoanPanel() {
    var capital by rememberSaveable { mutableStateOf("5000") }
    var rate by rememberSaveable { mutableStateOf("35") }
    var months by rememberSaveable { mutableStateOf("12") }
    var effective by rememberSaveable { mutableStateOf(true) }
    val term = months.toIntOrNull()?.takeIf { it in 1..600 }
    val quota = runCatching {
        if (effective) FinancialMath.effectivePayment(number(capital)!!, number(rate)!!, term!!)
        else FinancialMath.monthlyPayment(number(capital)!!, number(rate)!!, term!!)
    }.getOrNull()
    Money(capital, "Monto del préstamo") { capital = it }
    Picker(listOf(true, false), effective, label = { if (it) "Tasa efectiva (TEA)" else "Tasa nominal (TNA)" }) { effective = it }
    Money(rate, "Tasa anual", "%") { rate = it }
    Money(months, "Plazo", "meses") { months = it.filter(Char::isDigit) }
    val total = quota?.let { it * (term ?: 0) }
    Result("Cuota mensual aproximada", quota, "Pagas en total S/ ${amount(total ?: 0.0)}, " +
        "de los cuales S/ ${amount((total ?: 0.0) - (number(capital) ?: 0.0))} son intereses")
    Note("No incluye seguros ni comisiones. Para comparar bancos, mira la TCEA.")
}

@Composable
private fun SavingsPanel() {
    var initial by rememberSaveable { mutableStateOf("500") }
    var monthly by rememberSaveable { mutableStateOf("200") }
    var rate by rememberSaveable { mutableStateOf("4") }
    var months by rememberSaveable { mutableStateOf("12") }
    val term = months.toIntOrNull()?.takeIf { it in 1..600 }
    val final = runCatching {
        FinancialMath.savings(number(initial)!!, number(monthly)!!, number(rate)!!, term!!)
    }.getOrNull()
    Money(initial, "Con cuánto empiezas") { initial = it }
    Money(monthly, "Aporte cada mes") { monthly = it }
    Money(rate, "Tasa efectiva anual", "%") { rate = it }
    Money(months, "Durante", "meses") { months = it.filter(Char::isDigit) }
    val own = (number(initial) ?: 0.0) + (number(monthly) ?: 0.0) * (term ?: 0)
    Result("Tendrías", final, "Pones S/ ${amount(own)} y ganas S/ ${amount((final ?: own) - own)}")
}

private enum class TaxMode(val title: String, val icon: Int) {
    ADD("Agregar IGV", Ph.plus), REMOVE("Quitar IGV", Ph.minus), DISCOUNT("Descuento", Ph.tag)
}

@Composable
fun TaxScreen() {
    var mode by rememberSaveable { mutableStateOf(TaxMode.ADD) }
    var price by rememberSaveable { mutableStateOf("100") }
    var tax by rememberSaveable { mutableStateOf("18") }
    var first by rememberSaveable { mutableStateOf("20") }
    var second by rememberSaveable { mutableStateOf("0") }
    val value = number(price)?.takeIf { it >= 0 }
    val percent = number(tax)?.takeIf { it in 0.0..100.0 }
    ToolColumn {
        Picker(TaxMode.entries, mode, label = { it.title }, icon = { it.icon }) { mode = it }
        when (mode) {
            TaxMode.ADD -> {
                Money(price, "Precio sin IGV") { price = it }
                Money(tax, "IGV", "%") { tax = it }
                val extra = if (value != null && percent != null) value * percent / 100 else null
                Result("Total con IGV", extra?.let { value!! + it }, "IGV: S/ ${amount(extra ?: 0.0)}")
            }
            TaxMode.REMOVE -> {
                Money(price, "Precio con IGV incluido") { price = it }
                Money(tax, "IGV", "%") { tax = it }
                val parts = if (value != null && percent != null) FinancialMath.withoutTax(value, percent) else null
                Result("Valor de venta", parts?.first, "IGV: S/ ${amount(parts?.second ?: 0.0)}")
            }
            TaxMode.DISCOUNT -> {
                Money(price, "Precio original") { price = it }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.weight(1f)) { Money(first, "Descuento", "%") { first = it } }
                    Box(Modifier.weight(1f)) { Money(second, "Adicional", "%") { second = it } }
                }
                val final = runCatching { FinancialMath.discounted(value!!, number(first)!!, number(second)!!) }.getOrNull()
                Result("Pagas", final, "Ahorras S/ ${amount((value ?: 0.0) - (final ?: 0.0))}" +
                    if (value != null && value > 0 && final != null) " (${"%.1f".format(java.util.Locale.ROOT, 100 - final / value * 100)} %)" else "")
            }
        }
        if (mode != TaxMode.DISCOUNT) Note("La tasa general es 18 %. Cámbiala si tu rubro tiene una tasa distinta.")
    }
}
