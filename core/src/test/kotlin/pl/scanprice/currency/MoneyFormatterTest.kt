package pl.scanprice.currency

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.math.BigDecimal

class MoneyFormatterTest {

    @Test
    fun `converts euro to zloty with half-up rounding`() {
        assertEquals(BigDecimal("14.92"), MoneyFormatter.toPln(BigDecimal("3.49"), BigDecimal("4.2741")))
        assertEquals(BigDecimal("5.51"), MoneyFormatter.toPln(BigDecimal("1.29"), BigDecimal("4.2741")))
        assertEquals(BigDecimal("0.34"), MoneyFormatter.toPln(BigDecimal("0.08"), BigDecimal("4.27")))
    }
}
