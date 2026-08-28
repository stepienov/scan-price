package pl.scanprice.ocr

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import pl.scanprice.currency.MoneyFormatter
import java.math.BigDecimal

class PriceParserTest {

    @Test
    fun `reads euro price with symbol after amount`() {
        val result = PriceParser.parse(
            """
            Mleko UHT 3,2%
            1 l
            1,29 €
            """.trimIndent(),
        )
        assertNotNull(result)
        assertEquals("Mleko UHT 3,2%", result!!.name)
        assertEquals("1 l", result.quantity)
        assertEquals(BigDecimal("1.29"), result.priceEur)
        assertTrue(result.rawPriceText.contains("1,29"))
    }

    @Test
    fun `reads euro price with symbol before amount`() {
        val result = PriceParser.parse(
            """
            Kawa ziarnista
            1 kg
            € 12,99
            """.trimIndent(),
        )
        assertNotNull(result)
        assertEquals(BigDecimal("12.99"), result!!.priceEur)
        assertEquals("Kawa ziarnista", result.name)
        assertEquals("1 kg", result.quantity)
    }

    @Test
    fun `reads EUR marker on its own line`() {
        val result = PriceParser.parse(
            """
            Chleb żytni
            500 g
            2.49
            EUR
            """.trimIndent(),
        )
        assertNotNull(result)
        assertEquals(BigDecimal("2.49"), result!!.priceEur)
        assertEquals("Chleb żytni", result.name)
        assertEquals("500 g", result.quantity)
    }

    @Test
    fun `ignores barcode-like numbers`() {
        val result = PriceParser.parse(
            """
            Jogurt naturalny
            400 g
            5901234567890
            0,89 €
            """.trimIndent(),
        )
        assertNotNull(result)
        assertEquals(BigDecimal("0.89"), result!!.priceEur)
        assertEquals("Jogurt naturalny", result.name)
    }

    @Test
    fun `ignores Polish zloty prices`() {
        val result = PriceParser.parse(
            """
            Masło extra
            200 g
            8,99 zł
            """.trimIndent(),
        )
        assertNull(result)
    }

    @Test
    fun `does not treat fat percentage as price`() {
        val result = PriceParser.parse(
            """
            Mleko 3,2%
            1,19 €
            """.trimIndent(),
        )
        assertNotNull(result)
        assertEquals(BigDecimal("1.19"), result!!.priceEur)
    }

    @Test
    fun `does not treat year as price without currency`() {
        val result = PriceParser.parse(
            """
            Wino czerwone
            750 ml
            2024
            """.trimIndent(),
        )
        assertNull(result)
    }

    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        value = [
            "3,49 €|3.49",
            "8,49 EUR|8.49",
            "€0.79|0.79",
            "12.50 euro|12.50",
        ],
    )
    fun `parses typical supermarket formats`(text: String, expected: String) {
        val result = PriceParser.parse("Produkt testowy\n$text")
        assertNotNull(result)
        assertEquals(BigDecimal(expected), result!!.priceEur)
    }

    @Test
    fun `formats original euro and converted zloty for the dialog`() {
        val eur = BigDecimal("1.29")
        val rate = BigDecimal("4.2741")
        assertEquals("1,29 €", MoneyFormatter.eur(eur))
        assertEquals("5,51 zł", MoneyFormatter.pln(MoneyFormatter.toPln(eur, rate)))
        assertEquals("1 EUR = 4,2741 zł", MoneyFormatter.rate(rate))
    }

    @Test
    fun `reads milliliters`() {
        val result = PriceParser.parse("Cola\n330 ml\n0,89 €")
        assertNotNull(result)
        assertEquals("330 ml", result!!.quantity)
        assertEquals(BigDecimal("0.89"), result.priceEur)
    }

    @Test
    fun `reads decimal price even without euro symbol`() {
        val result = PriceParser.parse("Mleko UHT\n1 l\n1,29")
        assertNotNull(result)
        assertEquals(BigDecimal("1.29"), result!!.priceEur)
        assertEquals("Mleko UHT", result.name)
    }

    @Test
    fun `merges split euro and cents from two ocr lines`() {
        val result = PriceParser.parse("Chleb żytni\n1\n49")
        assertNotNull(result)
        assertEquals(BigDecimal("1.49"), result!!.priceEur)
    }

    @Test
    fun `reads space-separated cents`() {
        val result = PriceParser.parse("Jogurt\n1 99")
        assertNotNull(result)
        assertEquals(BigDecimal("1.99"), result!!.priceEur)
    }

    @Test
    fun `interprets 3-digit integer with euro as euros and cents`() {
        val result = PriceParser.parse("Kawa\n149\n€")
        assertNotNull(result)
        assertEquals(BigDecimal("1.49"), result!!.priceEur)
    }

    @Test
    fun `keeps original OCR snippet so 3 vs 8 can be verified`() {
        val result = PriceParser.parse("Ser żółty\n250 g\n3,49 €")
        assertNotNull(result)
        assertEquals(BigDecimal("3.49"), result!!.priceEur)
        assertTrue(result.rawPriceText.contains("3,49"))
        assertTrue(result.rawPriceText.contains("€"))
    }
}
