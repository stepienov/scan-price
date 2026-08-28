package pl.scanprice.currency

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

object MoneyFormatter {
    private val polish = Locale.forLanguageTag("pl-PL")
    private val dateFormat = DateTimeFormatter.ofPattern("d.MM.yyyy")

    fun eur(amount: BigDecimal): String = "${decimal(amount, 2)} €"

    fun pln(amount: BigDecimal): String = "${decimal(amount, 2)} zł"

    fun rate(plnPerEur: BigDecimal): String = "1 EUR = ${decimal(plnPerEur, 4)} zł"

    fun date(date: LocalDate): String = date.format(dateFormat)

    fun toPln(eur: BigDecimal, plnPerEur: BigDecimal): BigDecimal =
        eur.multiply(plnPerEur).setScale(2, RoundingMode.HALF_UP)

    fun decimal(amount: BigDecimal, scale: Int): String {
        val symbols = DecimalFormatSymbols(polish).apply {
            groupingSeparator = ' '
            decimalSeparator = ','
        }
        val pattern = if (scale <= 2) "#,##0.00" else "#,##0.0000"
        return DecimalFormat(pattern, symbols).format(amount.setScale(scale, RoundingMode.HALF_UP))
    }
}
