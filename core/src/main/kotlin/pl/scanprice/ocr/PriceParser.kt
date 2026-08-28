package pl.scanprice.ocr

import pl.scanprice.model.ScannedProduct
import java.math.BigDecimal
import java.math.RoundingMode

object PriceParser {

    private val quantityRegex = Regex(
        """(?i)(\d+(?:[.,]\d+)?)\s*(kg|ml|cl|sztuk|szt\.?|g|l)(?:\b|\.|$)""",
    )
    private val percentRegex = Regex("""\d+[.,]\d+\s*%""")
    private val barcodeRegex = Regex("""^\d{8,14}$""")
    private val yearRegex = Regex("""^(19|20)\d{2}$""")
    private val plnRegex = Regex("""(?i)(złoty|zloty|zł|\bpln\b|\bzl\b)""")
    private val eurMarkerRegex = Regex("""(?i)(?:€|\beur\b|\beuro\b)""")
    private val amountRegex = Regex(
        """(?<![\d])(\d{1,4}(?:[ .]\d{3})*|\d{1,4})([.,]\d{1,2})?(?!\d)""",
    )

    fun parse(fullText: String): ScannedProduct? =
        parse(fullText.lines().map { it.trim() }.filter { it.isNotEmpty() })

    fun parse(lines: List<String>): ScannedProduct? {
        val cleaned = lines.map { normalizeOcr(it) }.filter { it.isNotBlank() }
        if (cleaned.isEmpty()) return null

        val price = findPrice(cleaned) ?: return null
        val quantity = findQuantity(cleaned)
        val name = findName(cleaned, price.lineIndex, quantity?.lineIndex)

        return ScannedProduct(
            name = name,
            quantity = quantity?.text,
            priceEur = price.amount,
            rawPriceText = price.raw,
            labelLines = cleaned,
        )
    }

    internal fun normalizeOcr(line: String): String =
        line
            .replace('\u00A0', ' ')
            .replace('Ο', '0')
            .replace('О', '0')
            .replace(',', ',')
            .trim()

    private fun findPrice(lines: List<String>): PriceHit? {
        if (lines.none { eurMarkerRegex.containsMatchIn(it) }) return null

        val currencyNearby = BooleanArray(lines.size) { index ->
            lines.indices.any { other ->
                kotlin.math.abs(other - index) <= 1 && eurMarkerRegex.containsMatchIn(lines[other])
            }
        }

        val hits = lines.flatMapIndexed { index, line ->
            extractAmounts(line).mapNotNull { candidate ->
                score(candidate, line, index, currencyNearby[index])
            }
        }

        return hits.maxByOrNull { it.score }?.takeIf { it.score >= 8 }
    }

    private fun extractAmounts(line: String): List<AmountCandidate> {
        return amountRegex.findAll(line).mapNotNull { match ->
            val whole = match.groupValues[1].replace(" ", "").replace(".", "")
            val fraction = match.groupValues[2]
            val raw = match.value.trim()
            if (whole.isEmpty()) return@mapNotNull null
            if (barcodeRegex.matches(raw.replace("[.,\\s]".toRegex(), ""))) return@mapNotNull null

            val amount = runCatching {
                if (fraction.isBlank()) {
                    BigDecimal(whole)
                } else {
                    val decimals = fraction.drop(1)
                    val scaled = BigDecimal(whole + decimals)
                        .movePointLeft(decimals.length)
                    scaled
                }
            }.getOrNull() ?: return@mapNotNull null

            AmountCandidate(
                amount = amount.setScale(2, RoundingMode.HALF_UP),
                raw = raw,
                hasDecimals = fraction.isNotBlank(),
            )
        }.toList()
    }

    private fun score(
        candidate: AmountCandidate,
        line: String,
        lineIndex: Int,
        currencyNearby: Boolean,
    ): PriceHit? {
        val value = candidate.amount
        if (value < BigDecimal("0.05") || value > BigDecimal("9999.99")) return null
        if (percentRegex.containsMatchIn(line) && !eurMarkerRegex.containsMatchIn(line)) return null
        if (quantityRegex.containsMatchIn(line) && !eurMarkerRegex.containsMatchIn(line)) return null
        if (plnRegex.containsMatchIn(line)) return null
        if (yearRegex.matches(candidate.raw)) return null

        var points = 0
        if (candidate.hasDecimals) points += 6
        if (candidate.raw.contains(',') || candidate.raw.contains('.')) points += 2
        if (currencyNearby || eurMarkerRegex.containsMatchIn(line)) points += 10
        if (value in BigDecimal("0.20")..BigDecimal("200.00")) points += 3
        if (value.scale() == 2 && value.remainder(BigDecimal.ONE) != BigDecimal.ZERO) points += 1
        if (line.length <= 12 && candidate.hasDecimals) points += 2
        if (!candidate.hasDecimals && !currencyNearby) points -= 6
        if (value >= BigDecimal("1000") && !currencyNearby) points -= 4

        return PriceHit(
            amount = value,
            raw = decorateRaw(candidate.raw, line),
            lineIndex = lineIndex,
            score = points,
        )
    }

    private fun decorateRaw(raw: String, line: String): String {
        val compact = line.replace("\\s+".toRegex(), " ").trim()
        return if (compact.length <= 24) compact else raw
    }

    private fun findQuantity(lines: List<String>): QuantityHit? {
        lines.forEachIndexed { index, line ->
            val match = quantityRegex.find(line) ?: return@forEachIndexed
            val number = match.groupValues[1].replace('.', ',')
            val unit = match.groupValues[2].lowercase().trimEnd('.')
            val normalizedUnit = when (unit) {
                "sztuk", "szt" -> "szt."
                else -> unit
            }
            return QuantityHit("$number $normalizedUnit", index)
        }
        return null
    }

    private fun findName(lines: List<String>, priceLine: Int, quantityLine: Int?): String? {
        val candidates = lines.mapIndexedNotNull { index, line ->
            if (index == priceLine) return@mapIndexedNotNull null
            if (eurMarkerRegex.containsMatchIn(line) && line.length < 8) return@mapIndexedNotNull null
            if (plnRegex.containsMatchIn(line)) return@mapIndexedNotNull null
            val source = if (index == quantityLine) {
                quantityRegex.replace(line, "").trim()
            } else {
                line
            }
            if (quantityRegex.matches(source)) return@mapIndexedNotNull null
            val letters = source.count { it.isLetter() }
            if (letters < 3) return@mapIndexedNotNull null
            val cleaned = source
                .replace(eurMarkerRegex, "")
                .replace(Regex("""\s{2,}"""), " ")
                .trim()
                .trimStart(*"•-–—".toCharArray())
                .trim()
            if (cleaned.length < 3) return@mapIndexedNotNull null
            NameHit(cleaned, letters, index)
        }
        return candidates.maxWithOrNull(compareBy<NameHit> { it.letters }.thenBy { it.text.length })?.text
    }

    private data class AmountCandidate(
        val amount: BigDecimal,
        val raw: String,
        val hasDecimals: Boolean,
    )

    private data class PriceHit(
        val amount: BigDecimal,
        val raw: String,
        val lineIndex: Int,
        val score: Int,
    )

    private data class QuantityHit(val text: String, val lineIndex: Int)

    private data class NameHit(val text: String, val letters: Int, val index: Int)
}
