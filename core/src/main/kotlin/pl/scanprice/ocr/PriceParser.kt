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
    private val eurMarkerRegex = Regex("""(?i)(?:€|eur|euro|euo|еur)""")
    private val decimalPriceRegex = Regex(
        """(?<![\d])(\d{1,3})([.,\s])(\d{2})(?!\d)""",
    )
    private val integerRegex = Regex("""(?<![\d])(\d{1,4})(?!\d)""")
    private val twoDigitLine = Regex("""^\d{2}$""")
    private val oneToThreeDigitLine = Regex("""^\d{1,3}$""")

    fun parse(fullText: String): ScannedProduct? =
        parse(fullText.lines().map { it.trim() }.filter { it.isNotEmpty() })

    fun parse(lines: List<String>): ScannedProduct? {
        val cleaned = mergeSplitPrices(
            lines.map { normalizeOcr(it) }.filter { it.isNotBlank() },
        )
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
            .replace('є', '€')
            .replace('€', '€')
            .trim()

    internal fun mergeSplitPrices(lines: List<String>): List<String> {
        if (lines.isEmpty()) return lines
        val merged = mutableListOf<String>()
        var index = 0
        while (index < lines.size) {
            val current = lines[index]
            val next = lines.getOrNull(index + 1)
            if (next != null && oneToThreeDigitLine.matches(current) && twoDigitLine.matches(next)) {
                merged += "$current,$next"
                index += 2
            } else {
                merged += current
                index += 1
            }
        }
        return merged
    }

    private fun findPrice(lines: List<String>): PriceHit? {
        val hasEur = lines.any { eurMarkerRegex.containsMatchIn(it) }
        val hasPln = lines.any { plnRegex.containsMatchIn(it) }
        if (hasPln && !hasEur) return null

        val currencyNearby = BooleanArray(lines.size) { index ->
            lines.indices.any { other ->
                kotlin.math.abs(other - index) <= 1 && eurMarkerRegex.containsMatchIn(lines[other])
            }
        }

        val hits = lines.flatMapIndexed { index, line ->
            extractAmounts(line, hasEur || currencyNearby[index]).mapNotNull { candidate ->
                score(candidate, line, index, currencyNearby[index] || hasEur)
            }
        }

        return hits.maxByOrNull { it.score }?.takeIf { it.score >= 6 }
    }

    private fun extractAmounts(line: String, allowCentsHeuristic: Boolean): List<AmountCandidate> {
        val decimalHits = decimalPriceRegex.findAll(line).map { match ->
            val whole = match.groupValues[1]
            val cents = match.groupValues[3]
            AmountCandidate(
                amount = BigDecimal("$whole.$cents").setScale(2, RoundingMode.HALF_UP),
                raw = match.value.trim(),
                hasDecimals = true,
            )
        }.toList()

        if (decimalHits.isNotEmpty()) return decimalHits

        return integerRegex.findAll(line).mapNotNull { match ->
            val raw = match.value
            if (barcodeRegex.matches(raw) || yearRegex.matches(raw)) return@mapNotNull null
            val whole = raw.toIntOrNull() ?: return@mapNotNull null
            val asCents = allowCentsHeuristic && whole in 10..999 && line.length <= 8
            val amount = if (asCents) {
                BigDecimal(whole).movePointLeft(2)
            } else {
                BigDecimal(whole)
            }
            AmountCandidate(
                amount = amount.setScale(2, RoundingMode.HALF_UP),
                raw = raw,
                hasDecimals = asCents,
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
        if (value < BigDecimal("0.10") || value > BigDecimal("999.99")) return null
        if (percentRegex.containsMatchIn(line) && !eurMarkerRegex.containsMatchIn(line)) return null
        if (quantityRegex.containsMatchIn(line) && !candidate.hasDecimals) return null
        if (plnRegex.containsMatchIn(line)) return null
        if (yearRegex.matches(candidate.raw)) return null

        var points = 0
        if (candidate.hasDecimals) points += 8
        if (candidate.raw.contains(',') || candidate.raw.contains('.') || candidate.raw.contains(' ')) points += 3
        if (currencyNearby || eurMarkerRegex.containsMatchIn(line)) points += 10
        if (value in BigDecimal("0.20")..BigDecimal("80.00")) points += 3
        if (line.length <= 12) points += 2
        if (!candidate.hasDecimals) points -= 8
        if (value >= BigDecimal("200") && !currencyNearby) points -= 6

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
