package com.tarlahesap.app.domain

import java.math.BigDecimal
import java.math.RoundingMode

data class StockLot(val quantity: Double, val unitPrice: Kurus)

data class StockLevel(
    val purchased: Double,
    val used: Double,
    /** Ağırlıklı ortalama alış fiyatı (birim başına kuruş). */
    val avgUnitPrice: Kurus,
) {
    val onHand: Double get() = purchased - used
    val onHandValue: Kurus get() = if (onHand <= 0) 0 else Money.times(onHand, avgUnitPrice)
}

object StockMath {
    /**
     * Eldeki miktar her zaman girişlerden kullanımlar çıkarılarak hesaplanır (saklanan bir sayaç yok);
     * böylece bir masraf silinip düzenlendiğinde stok kendiliğinden düzelir.
     */
    fun level(purchases: List<StockLot>, usedQuantities: List<Double>): StockLevel {
        val qty = purchases.sumOf { it.quantity }
        val value = purchases.fold(BigDecimal.ZERO) { acc, l ->
            acc + BigDecimal(l.quantity.toString()) * BigDecimal.valueOf(l.unitPrice)
        }
        val avg = if (qty <= 0.0) 0L else value.divide(BigDecimal(qty.toString()), 0, RoundingMode.HALF_UP).toLong()
        return StockLevel(purchased = qty, used = usedQuantities.sum(), avgUnitPrice = avg)
    }
}
