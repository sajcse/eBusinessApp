package com.example.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Decimal-safe monetary arithmetic & BDT (৳) formatting utilities.
 * All currency amounts are persisted as Long paisa (100 paisa = 1.00 BDT)
 * to eliminate IEEE-754 floating-point precision drift in accounting ledgers.
 */
object MoneyUtils {
    val DHAKA_TZ: TimeZone = TimeZone.getTimeZone("Asia/Dhaka")
    private val HUNDRED = BigDecimal(100)
    private val TEN_THOUSAND = BigDecimal(10000)

    fun bdtToPaisa(input: String): Long {
        val cleaned = input.trim().replace(",", "").replace("৳", "")
        if (cleaned.isEmpty()) return 0L
        return try {
            BigDecimal(cleaned)
                .multiply(HUNDRED)
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact()
        } catch (_: Exception) {
            0L
        }
    }

    fun paisaToEditableBdt(paisa: Long): String {
        val bd = BigDecimal(paisa).divide(HUNDRED, 2, RoundingMode.HALF_UP)
        return bd.stripTrailingZeros().toPlainString()
    }

    fun computeLineSubtotalPaisa(quantity: Long, unitPricePaisa: Long): Long {
        if (quantity <= 0L || unitPricePaisa <= 0L) return 0L
        return BigDecimal(quantity).multiply(BigDecimal(unitPricePaisa)).longValueExact()
    }

    fun computeVatPaisa(taxableAmountPaisa: Long, vatRateBps: Int): Long {
        if (taxableAmountPaisa <= 0L || vatRateBps <= 0) return 0L
        return BigDecimal(taxableAmountPaisa)
            .multiply(BigDecimal(vatRateBps))
            .divide(TEN_THOUSAND, 0, RoundingMode.HALF_UP)
            .longValueExact()
    }

    fun formatBdt(
        paisa: Long,
        language: AppLanguage = AppLanguage.EN,
        includeSymbol: Boolean = true,
        compact: Boolean = false
    ): String {
        val negative = paisa < 0L
        val absPaisa = kotlin.math.abs(paisa)
        val formatted = if (compact && absPaisa >= 10_000_000L) {
            val lakh = BigDecimal(absPaisa).divide(BigDecimal(10_000_000L), 2, RoundingMode.HALF_UP)
            "${lakh.toPlainString()}L"
        } else if (compact && absPaisa >= 100_000L) {
            val k = BigDecimal(absPaisa).divide(BigDecimal(100_000L), 1, RoundingMode.HALF_UP)
            "${k.toPlainString()}k"
        } else {
            val whole = absPaisa / 100L
            val fraction = absPaisa % 100L
            val groupedWhole = formatSouthAsianGrouping(whole)
            if (compact && fraction == 0L) {
                groupedWhole
            } else {
                "$groupedWhole.${fraction.toString().padStart(2, '0')}"
            }
        }
        val sign = if (negative) "-" else ""
        val prefix = if (includeSymbol) "৳" else ""
        val raw = "$sign$prefix$formatted"
        return if (language == AppLanguage.BN) toBanglaDigits(raw) else raw
    }

    private fun formatSouthAsianGrouping(value: Long): String {
        val s = value.toString()
        if (s.length <= 3) return s
        val lastThree = s.takeLast(3)
        var rest = s.dropLast(3)
        val parts = mutableListOf<String>()
        while (rest.length > 2) {
            parts.add(0, rest.takeLast(2))
            rest = rest.dropLast(2)
        }
        if (rest.isNotEmpty()) parts.add(0, rest)
        return parts.joinToString(",") + "," + lastThree
    }

    fun toBanglaDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            sb.append(
                when (ch) {
                    '0' -> '০'
                    '1' -> '১'
                    '2' -> '২'
                    '3' -> '৩'
                    '4' -> '৪'
                    '5' -> '৫'
                    '6' -> '৬'
                    '7' -> '৭'
                    '8' -> '৮'
                    '9' -> '৯'
                    else -> ch
                }
            )
        }
        return sb.toString()
    }

    fun formatDate(epochMs: Long, pattern: String = "dd MMM yyyy"): String {
        val sdf = SimpleDateFormat(pattern, Locale.US)
        sdf.timeZone = DHAKA_TZ
        return sdf.format(Date(epochMs))
    }

    fun formatDateTime(epochMs: Long): String = formatDate(epochMs, "dd MMM, hh:mm a")

    fun dateRangeForPeriod(
        period: DashboardPeriod,
        nowMs: Long = System.currentTimeMillis(),
        customStartMs: Long = nowMs - 7L * 86_400_000L,
        customEndMs: Long = nowMs
    ): Pair<Long, Long> {
        val cal = Calendar.getInstance(DHAKA_TZ).apply { timeInMillis = nowMs }
        fun startOfDay(c: Calendar): Long {
            val copy = c.clone() as Calendar
            copy.set(Calendar.HOUR_OF_DAY, 0)
            copy.set(Calendar.MINUTE, 0)
            copy.set(Calendar.SECOND, 0)
            copy.set(Calendar.MILLISECOND, 0)
            return copy.timeInMillis
        }

        fun endOfDay(c: Calendar): Long {
            val copy = c.clone() as Calendar
            copy.set(Calendar.HOUR_OF_DAY, 23)
            copy.set(Calendar.MINUTE, 59)
            copy.set(Calendar.SECOND, 59)
            copy.set(Calendar.MILLISECOND, 999)
            return copy.timeInMillis
        }

        return when (period) {
            DashboardPeriod.TODAY -> startOfDay(cal) to endOfDay(cal)
            DashboardPeriod.YESTERDAY -> {
                cal.add(Calendar.DAY_OF_YEAR, -1)
                startOfDay(cal) to endOfDay(cal)
            }
            DashboardPeriod.LAST_7_DAYS -> {
                val end = endOfDay(cal)
                cal.add(Calendar.DAY_OF_YEAR, -6)
                startOfDay(cal) to end
            }
            DashboardPeriod.THIS_MONTH -> {
                val end = endOfDay(cal)
                cal.set(Calendar.DAY_OF_MONTH, 1)
                startOfDay(cal) to end
            }
            DashboardPeriod.LAST_MONTH -> {
                cal.set(Calendar.DAY_OF_MONTH, 1)
                cal.add(Calendar.DAY_OF_MONTH, -1)
                val end = endOfDay(cal)
                cal.set(Calendar.DAY_OF_MONTH, 1)
                startOfDay(cal) to end
            }
            DashboardPeriod.CUSTOM -> {
                val s = minOf(customStartMs, customEndMs)
                val e = maxOf(customStartMs, customEndMs)
                s to e
            }
        }
    }
}
