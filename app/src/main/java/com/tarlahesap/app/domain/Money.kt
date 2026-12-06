package com.tarlahesap.app.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale

/** Para tutarları her yerde kuruş cinsinden Long olarak tutulur (kayan nokta hatası olmasın diye). */
typealias Kurus = Long

/** Oranlar baz puan (10000 = %100) olarak tutulur; böylece %33,33 gibi oranlar da kesin olur. */
const val FULL_BP = 10_000

val TR: Locale = Locale.forLanguageTag("tr-TR")

object Money {
    private val currencyFmt: ThreadLocal<NumberFormat> = ThreadLocal.withInitial {
        NumberFormat.getCurrencyInstance(TR).apply {
            minimumFractionDigits = 2
            maximumFractionDigits = 2
        }
    }

    private val plainFmt: ThreadLocal<NumberFormat> = ThreadLocal.withInitial {
        NumberFormat.getNumberInstance(TR).apply {
            minimumFractionDigits = 2
            maximumFractionDigits = 2
        }
    }

    fun format(kurus: Kurus): String = currencyFmt.get()!!.format(BigDecimal.valueOf(kurus, 2))

    fun formatPlain(kurus: Kurus): String = plainFmt.get()!!.format(BigDecimal.valueOf(kurus, 2))

    fun toKurus(value: Double): Kurus {
        if (!value.isFinite()) return 0L
        return BigDecimal.valueOf(value).movePointRight(2).setScale(0, RoundingMode.HALF_UP).toLong()
    }

    /** "1.250,50" / "1250,5" / "1250.5" / "1.500" → kuruş. Geçersizse null. */
    fun parse(text: String): Kurus? = Numbers.parse(text)?.let { toKurus(it) }

    /** Miktar × birim fiyat (kuruş), yuvarlanmış. */
    fun times(quantity: Double, unitPrice: Kurus): Kurus {
        if (!quantity.isFinite()) return 0L
        return BigDecimal.valueOf(quantity).multiply(BigDecimal.valueOf(unitPrice))
            .setScale(0, RoundingMode.HALF_UP).toLong()
    }

    /** Tutarı dönüm sayısına böler. */
    fun perDonum(kurus: Kurus, donum: Double): Kurus =
        if (!donum.isFinite() || donum <= 0.0) 0 else BigDecimal.valueOf(kurus)
            .divide(BigDecimal.valueOf(donum), 0, RoundingMode.HALF_UP).toLong()
}

object Numbers {
    private val numberFmt: ThreadLocal<NumberFormat> = ThreadLocal.withInitial {
        NumberFormat.getNumberInstance(TR).apply {
            minimumFractionDigits = 0
        }
    }

    /**
     * Türkçe sayı girişini çözer. Virgül ondalık ayırıcıdır, nokta binlik ayırıcıdır.
     * Virgül yoksa tek nokta ve arkasında tam 3 hane değilse nokta ondalık sayılır ("12.5").
     */
    fun parse(text: String): Double? {
        var s = text.trim().replace(" ", "").replace("₺", "").replace("TL", "", ignoreCase = true)
        if (s.isEmpty()) return null
        s = when {
            s.contains(',') -> s.replace(".", "").replace(',', '.')
            s.count { it == '.' } > 1 -> s.replace(".", "")
            s.contains('.') && s.substringAfter('.').length == 3 && s.substringBefore('.').trimStart('-').trimStart('0').isNotEmpty() -> s.replace(".", "")
            else -> s
        }
        return s.toDoubleOrNull()?.takeIf { it.isFinite() }
    }

    fun format(value: Double, maxDecimals: Int = 2): String {
        val fmt = numberFmt.get()!!
        fmt.maximumFractionDigits = maxDecimals
        return fmt.format(value)
    }

    /** Baz puanı "%33,33" biçimine çevirir. */
    fun percent(bp: Int): String = "%" + format(bp / 100.0)

    /** "33,33" → 3333 baz puan. */
    fun parsePercent(text: String): Int? = parse(text.replace("%", ""))?.let {
        BigDecimal.valueOf(it).movePointRight(2).setScale(0, RoundingMode.HALF_UP).toInt()
    }
}
