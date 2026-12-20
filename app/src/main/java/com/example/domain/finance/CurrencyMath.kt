package com.example.domain.finance

import com.example.domain.model.ConvertedMoney
import com.example.domain.model.CurrencyRecord
import com.example.domain.model.ExchangeRateRecord
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

class CurrencyMismatchException(
    val expectedCurrency: String,
    val actualCurrency: String
) : IllegalArgumentException(
    "Currency mismatch: cannot combine $expectedCurrency and $actualCurrency without an explicit exchange rate."
)

/**
 * Currency-precision-aware exact monetary arithmetic and identity normalization.
 * Uses Long minor units and BigDecimal only; Float and Double are strictly prohibited.
 */
object CurrencyMath {

    private val MAX_MINOR_UNITS = 900_000_000_000_000L

    fun defaultCurrencies(): List<CurrencyRecord> = listOf(
        CurrencyRecord("SAR", "ريال سعودي", "Saudi Riyal", "ر.س", "SAR", 2, enabled = true, sortOrder = 1),
        CurrencyRecord("USD", "دولار أمريكي", "US Dollar", "$", "USD", 2, enabled = true, sortOrder = 2),
        CurrencyRecord("EUR", "يورو", "Euro", "€", "EUR", 2, enabled = true, sortOrder = 3),
        CurrencyRecord("AED", "درهم إماراتي", "UAE Dirham", "د.إ", "AED", 2, enabled = true, sortOrder = 4),
        CurrencyRecord("KWD", "دينار كويتي", "Kuwaiti Dinar", "د.ك", "KWD", 3, enabled = true, sortOrder = 5),
        CurrencyRecord("BHD", "دينار بحريني", "Bahraini Dinar", "د.ب", "BHD", 3, enabled = true, sortOrder = 6),
        CurrencyRecord("OMR", "ريال عماني", "Omani Rial", "ر.ع", "OMR", 3, enabled = true, sortOrder = 7),
        CurrencyRecord("JOD", "دينار أردني", "Jordanian Dinar", "د.أ", "JOD", 3, enabled = true, sortOrder = 8),
        CurrencyRecord("EGP", "جنيه مصري", "Egyptian Pound", "ج.م", "EGP", 2, enabled = true, sortOrder = 9),
        CurrencyRecord("GBP", "جنيه إسترليني", "British Pound", "£", "GBP", 2, enabled = true, sortOrder = 10),
        CurrencyRecord("JPY", "ين ياباني", "Japanese Yen", "¥", "JPY", 0, enabled = false, sortOrder = 11)
    )

    fun factorForPrecision(minorUnitDigits: Int): BigDecimal {
        require(minorUnitDigits in 0..4) { "Unsupported currency minor unit precision: $minorUnitDigits" }
        return BigDecimal.TEN.pow(minorUnitDigits)
    }

    fun parseDecimalToMinorUnits(
        rawInput: String,
        minorUnitDigits: Int,
        roundingMode: RoundingMode = RoundingMode.HALF_UP
    ): Long? {
        val normalized = FinancialCalculator.normalizeDigits(rawInput)
        if (normalized.isEmpty()) return null
        return try {
            val decimal = BigDecimal(normalized)
            if (decimal.signum() < 0) return null
            val scaled = decimal.multiply(factorForPrecision(minorUnitDigits))
                .setScale(0, roundingMode)
            val result = scaled.longValueExact()
            if (result > MAX_MINOR_UNITS) null else result
        } catch (_: NumberFormatException) {
            null
        } catch (_: ArithmeticException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    fun formatMinorUnits(
        minorUnits: Long,
        currency: CurrencyRecord,
        arabicLocaleLabel: Boolean = true,
        showExplicitPositiveSign: Boolean = false,
        includeCurrency: Boolean = true
    ): String = formatMinorUnits(
        minorUnits = minorUnits,
        minorUnitDigits = currency.minorUnitDigits,
        currencyLabel = if (arabicLocaleLabel) currency.symbolAr else currency.symbolEn,
        showExplicitPositiveSign = showExplicitPositiveSign,
        includeCurrency = includeCurrency
    )

    fun formatMinorUnits(
        minorUnits: Long,
        minorUnitDigits: Int,
        currencyLabel: String,
        showExplicitPositiveSign: Boolean = false,
        includeCurrency: Boolean = true
    ): String {
        val absMinor = if (minorUnits < 0L) -minorUnits else minorUnits
        val factor = factorForPrecision(minorUnitDigits)
        val decimal = BigDecimal(absMinor).divide(factor, minorUnitDigits, RoundingMode.UNNECESSARY)
        val hasFraction = if (minorUnitDigits == 0) {
            false
        } else {
            val unitLong = factor.longValueExact()
            absMinor % unitLong != 0L
        }
        val pattern = if (hasFraction && minorUnitDigits > 0) {
            "#,##0.${"0".repeat(minorUnitDigits)}"
        } else {
            "#,##0"
        }
        val formatter = DecimalFormat(pattern, DecimalFormatSymbols(Locale.US))
        val numberStr = formatter.format(decimal)
        val prefix = when {
            minorUnits < 0L -> "- "
            minorUnits > 0L && showExplicitPositiveSign -> "+ "
            else -> ""
        }
        return if (includeCurrency) "$prefix$numberStr $currencyLabel" else "$prefix$numberStr"
    }

    /**
     * Guard against accidental cross-currency arithmetic without an explicit exchange rate.
     */
    fun assertSameCurrency(expectedCode: String, actualCode: String) {
        if (!expectedCode.equals(actualCode, ignoreCase = true)) {
            throw CurrencyMismatchException(expectedCode.uppercase(Locale.US), actualCode.uppercase(Locale.US))
        }
    }

    /**
     * Exact BigDecimal conversion between currencies using an explicit ExchangeRateRecord.
     * Prevents silent conversions: fails immediately if the rate does not match the pair.
     */
    fun convertExplicitly(
        amountMinor: Long,
        sourceCurrency: CurrencyRecord,
        targetCurrency: CurrencyRecord,
        exchangeRate: ExchangeRateRecord
    ): Result<ConvertedMoney> {
        val src = sourceCurrency.code.uppercase(Locale.US)
        val dst = targetCurrency.code.uppercase(Locale.US)
        val base = exchangeRate.baseCurrencyCode.uppercase(Locale.US)
        val quote = exchangeRate.quoteCurrencyCode.uppercase(Locale.US)

        if (src == dst) {
            return Result.success(
                ConvertedMoney(
                    sourceMinor = amountMinor,
                    sourceCurrencyCode = src,
                    sourcePrecision = sourceCurrency.minorUnitDigits,
                    targetMinor = amountMinor,
                    targetCurrencyCode = dst,
                    targetPrecision = targetCurrency.minorUnitDigits,
                    rateUsed = BigDecimal.ONE,
                    roundingMode = exchangeRate.roundingMode,
                    exchangeRateId = exchangeRate.id
                )
            )
        }
        if (base != src || quote != dst) {
            return Result.failure(
                IllegalArgumentException("Exchange rate $base->$quote does not match requested conversion $src->$dst")
            )
        }
        if (exchangeRate.rate.signum() <= 0) {
            return Result.failure(IllegalArgumentException("Exchange rate must be strictly positive"))
        }

        return try {
            val sourceMajor = BigDecimal(amountMinor)
                .divide(factorForPrecision(sourceCurrency.minorUnitDigits), sourceCurrency.minorUnitDigits + 6, RoundingMode.UNNECESSARY)
            val targetMajor = sourceMajor.multiply(exchangeRate.rate)
            val targetMinor = targetMajor
                .multiply(factorForPrecision(targetCurrency.minorUnitDigits))
                .setScale(0, exchangeRate.roundingMode)
                .longValueExact()

            Result.success(
                ConvertedMoney(
                    sourceMinor = amountMinor,
                    sourceCurrencyCode = src,
                    sourcePrecision = sourceCurrency.minorUnitDigits,
                    targetMinor = targetMinor,
                    targetCurrencyCode = dst,
                    targetPrecision = targetCurrency.minorUnitDigits,
                    rateUsed = exchangeRate.rate.stripTrailingZeros(),
                    roundingMode = exchangeRate.roundingMode,
                    exchangeRateId = exchangeRate.id
                )
            )
        } catch (e: ArithmeticException) {
            Result.failure(e)
        }
    }

    /**
     * Produces a canonical identity key for a person within a ledger to prevent duplicate or split
     * identities across receivable/payable debt directions.
     * Prefers normalized phone digits when available; otherwise uses normalized Arabic/English name.
     */
    fun normalizePersonIdentityKey(name: String, phone: String?): String {
        val phoneDigits = phone
            ?.let { FinancialCalculator.normalizeDigits(it) }
            ?.filter { it.isDigit() }
            .orEmpty()
        if (phoneDigits.length >= 7) {
            return "ph:$phoneDigits"
        }
        val normalizedName = normalizeArabicAndLatinText(name)
        return "nm:$normalizedName"
    }

    fun normalizeArabicAndLatinText(raw: String): String {
        val cleaned = buildString(raw.length) {
            for (ch in raw.trim().lowercase(Locale.US)) {
                when (ch) {
                    // Arabic Alef normalization
                    'أ', 'إ', 'آ', 'ٱ' -> append('ا')
                    // Taa marbuta / alef maqsura normalization
                    'ة' -> append('ه')
                    'ى' -> append('ي')
                    // Strip diacritics (tashkeel) and tatweel
                    '\u0640', in '\u064B'..'\u065F', '\u0670' -> Unit
                    else -> if (ch.isLetterOrDigit()) append(ch) else append(' ')
                }
            }
        }
        return cleaned.replace(Regex("\\s+"), " ").trim()
    }
}
