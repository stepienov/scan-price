package pl.scanprice.model

import java.math.BigDecimal
import java.time.LocalDate

data class ExchangeRate(
    val plnPerEur: BigDecimal,
    val effectiveDate: LocalDate,
    val tableNo: String,
)
