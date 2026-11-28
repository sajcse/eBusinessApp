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
    private val LAKH_DIVISOR = BigDecimal(10_000_000L)
    private val THOUSAND_DIVISOR = BigDecimal(100_000L)

    private val dateFormatCache = object : ThreadLocal<HashMap<String, SimpleDateFormat>>() {
        override fun initialValue(): HashMap<String, SimpleDateFormat> = HashMap(8)
    }

    private val calendarCache = object : ThreadLocal<Calendar>() {
        override fun initialValue(): Calendar = Calendar.getInstance(DHAKA_TZ)
    }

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
            val lakh = BigDecimal(absPaisa).divide(LAKH_DIVISOR, 2, RoundingMode.HALF_UP)
            "${lakh.toPlainString()}L"
        } else if (compact && absPaisa >= 100_000L) {
            val k = BigDecimal(absPaisa).divide(THOUSAND_DIVISOR, 1, RoundingMode.HALF_UP)
            "${k.toPlainString()}k"
        } else {
            val whole = absPaisa / 100L
            val fraction = (absPaisa % 100L).toInt()
            val groupedWhole = formatSouthAsianGrouping(whole)
            if (compact && fraction == 0) {
                groupedWhole
            } else {
                StringBuilder(groupedWhole.length + 3)
                    .append(groupedWhole)
                    .append('.')
                    .append(('0'.code + fraction / 10).toChar())
                    .append(('0'.code + fraction % 10).toChar())
                    .toString()
            }
        }
        val sb = StringBuilder(formatted.length + 2)
        if (negative) sb.append('-')
        if (includeSymbol) sb.append('৳')
        sb.append(formatted)
        val raw = sb.toString()
        return if (language == AppLanguage.BN) toBanglaDigits(raw) else raw
    }

    private fun formatSouthAsianGrouping(value: Long): String {
        val s = value.toString()
        val len = s.length
        if (len <= 3) return s
        val prefixLen = len - 3
        val commaCount = 1 + (prefixLen - 1) / 2
        val sb = StringBuilder(len + commaCount)
        var i = 0
        if (prefixLen % 2 == 1) {
            sb.append(s[0])
            i = 1
            if (i < prefixLen) sb.append(',')
        }
        while (i < prefixLen) {
            sb.append(s[i]).append(s[i + 1])
            i += 2
            if (i < prefixLen) sb.append(',')
        }
        sb.append(',')
        sb.append(s, prefixLen, len)
        return sb.toString()
    }

    fun toBanglaDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (i in 0 until input.length) {
            val ch = input[i]
            sb.append(
                if (ch in '0'..'9') ('০'.code + (ch - '0')).toChar() else ch
            )
        }
        return sb.toString()
    }

    fun formatDate(epochMs: Long, pattern: String = "dd MMM yyyy"): String {
        val map = dateFormatCache.get()!!
        val sdf = map.getOrPut(pattern) {
            SimpleDateFormat(pattern, Locale.US).apply { timeZone = DHAKA_TZ }
        }
        return sdf.format(Date(epochMs))
    }

    fun formatDateTime(epochMs: Long): String = formatDate(epochMs, "dd MMM, hh:mm a")

    fun dateRangeForPeriod(
        period: DashboardPeriod,
        nowMs: Long = System.currentTimeMillis(),
        customStartMs: Long = nowMs - 7L * 86_400_000L,
        customEndMs: Long = nowMs
    ): Pair<Long, Long> {
        if (period == DashboardPeriod.CUSTOM) {
            return minOf(customStartMs, customEndMs) to maxOf(customStartMs, customEndMs)
        }
        val cal = calendarCache.get()!!
        cal.timeInMillis = nowMs

        fun setStartOfDay(c: Calendar): Long {
            c.set(Calendar.HOUR_OF_DAY, 0)
            c.set(Calendar.MINUTE, 0)
            c.set(Calendar.SECOND, 0)
            c.set(Calendar.MILLISECOND, 0)
            return c.timeInMillis
        }

        fun setEndOfDay(c: Calendar): Long {
            c.set(Calendar.HOUR_OF_DAY, 23)
            c.set(Calendar.MINUTE, 59)
            c.set(Calendar.SECOND, 59)
            c.set(Calendar.MILLISECOND, 999)
            return c.timeInMillis
        }

        return when (period) {
            DashboardPeriod.TODAY -> {
                val start = setStartOfDay(cal)
                val end = setEndOfDay(cal)
                start to end
            }
            DashboardPeriod.YESTERDAY -> {
                cal.add(Calendar.DAY_OF_YEAR, -1)
                val start = setStartOfDay(cal)
                val end = setEndOfDay(cal)
                start to end
            }
            DashboardPeriod.LAST_7_DAYS -> {
                val end = setEndOfDay(cal)
                cal.add(Calendar.DAY_OF_YEAR, -6)
                val start = setStartOfDay(cal)
                start to end
            }
            DashboardPeriod.THIS_MONTH -> {
                val end = setEndOfDay(cal)
                cal.set(Calendar.DAY_OF_MONTH, 1)
                val start = setStartOfDay(cal)
                start to end
            }
            DashboardPeriod.LAST_MONTH -> {
                cal.set(Calendar.DAY_OF_MONTH, 1)
                cal.add(Calendar.DAY_OF_MONTH, -1)
                val end = setEndOfDay(cal)
                cal.set(Calendar.DAY_OF_MONTH, 1)
                val start = setStartOfDay(cal)
                start to end
            }
            DashboardPeriod.CUSTOM -> minOf(customStartMs, customEndMs) to maxOf(customStartMs, customEndMs)
        }
    }
}
