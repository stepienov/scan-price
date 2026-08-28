package pl.scanprice.model

import java.math.BigDecimal

data class ScannedProduct(
    val name: String?,
    val quantity: String?,
    val priceEur: BigDecimal,
    val rawPriceText: String,
    val labelLines: List<String>,
)
