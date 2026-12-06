package com.tarlahesap.app.domain

import org.junit.Assert.assertTrue
import org.junit.Test

class SeasonReportTest {
    @Test
    fun `paylasim metni hesaplasmayi icerir`() {
        val r = SeasonCalculator.calculate(
            SeasonInput(
                areaDonum = 20.0,
                shares = listOf(ShareInput("a", 5000, 5000), ShareInput("v", 5000, 5000)),
                expenses = listOf(
                    ExpenseInput(1_200_000, "a", ExpenseSource.STOCK, ExpenseCategory.GUBRE),
                    ExpenseInput(400_000, "v", ExpenseSource.CASH, ExpenseCategory.TOHUM),
                ),
                incomes = emptyList(), payments = emptyList(),
            )
        )
        val text = SeasonReport.build("Dere – Buğday 2026", r, mapOf("a" to "Ali", "v" to "Veli"))
        assertTrue(text, text.contains("Veli → Ali: ₺4.000,00"))
        assertTrue(text, text.contains("stoktan ₺12.000,00"))
        assertTrue(text, text.contains("dönüm başı ₺800,00"))
    }
}
