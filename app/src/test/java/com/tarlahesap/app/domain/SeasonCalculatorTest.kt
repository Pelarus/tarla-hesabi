package com.tarlahesap.app.domain

import com.tarlahesap.app.domain.ExpenseCategory.GUBRE
import com.tarlahesap.app.domain.ExpenseCategory.ILAC
import com.tarlahesap.app.domain.ExpenseCategory.MAKINE
import com.tarlahesap.app.domain.ExpenseCategory.TOHUM
import com.tarlahesap.app.domain.ExpenseSource.CASH
import com.tarlahesap.app.domain.ExpenseSource.IN_KIND
import com.tarlahesap.app.domain.ExpenseSource.STOCK
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SeasonCalculatorTest {

    private val half = ShareInput("ali", 5000, 5000)
    private val halfV = ShareInput("veli", 5000, 5000)

    private fun SeasonResult.p(id: String) = partners.first { it.personId == id }

    private fun assertZeroSum(r: SeasonResult) =
        assertEquals("bakiyeler sıfır toplamlı olmalı", 0L, r.partners.sumOf { it.balance })

    @Test
    fun `kullanıcının örneği - stoktaki gübre ortağa katkı olarak yazılır`() {
        // Ali kendi deposundaki 10.000 ₺'lik gübreyi kullandı, Veli 4.000 ₺ tohumu cepten aldı.
        val r = SeasonCalculator.calculate(
            SeasonInput(
                areaDonum = 20.0,
                shares = listOf(half, halfV),
                expenses = listOf(
                    ExpenseInput(1_000_000, "ali", STOCK, GUBRE),
                    ExpenseInput(400_000, "veli", CASH, TOHUM),
                ),
                incomes = emptyList(),
                payments = emptyList(),
            )
        )
        assertEquals(1_400_000L, r.totalExpense)
        assertEquals(1_000_000L, r.p("ali").paidStock)
        assertEquals(0L, r.p("ali").paidCash)
        assertEquals(700_000L, r.p("ali").expenseShare)
        assertEquals(300_000L, r.p("ali").balance)   // Ali 3.000 ₺ alacaklı
        assertEquals(-300_000L, r.p("veli").balance)
        assertEquals(listOf(Transfer("veli", "ali", 300_000)), r.transfers)
        assertEquals(1_000_000L, r.expenseBySource[STOCK])
        assertEquals(400_000L, r.expenseBySource[CASH])
        assertEquals(70_000L, r.expensePerDonum) // 14.000 ₺ / 20 dönüm = 700 ₺
        assertZeroSum(r)
    }

    @Test
    fun `gelir ve kar paylasimi`() {
        val r = SeasonCalculator.calculate(
            SeasonInput(
                areaDonum = 10.0,
                shares = listOf(half, halfV),
                expenses = listOf(ExpenseInput(1_000_000, "ali", CASH, GUBRE)),
                incomes = listOf(IncomeInput(3_000_000, "ali")), // satış parasını Ali aldı
                payments = emptyList(),
            )
        )
        assertEquals(2_000_000L, r.net)
        assertEquals(1_000_000L, r.p("ali").profit)
        assertEquals(1_000_000L, r.p("veli").profit)
        // Ali 10.000 koydu, 30.000 aldı; Veli'ye kendi payı olan 10.000 ₺ kârı ödemeli.
        assertEquals(listOf(Transfer("ali", "veli", 1_000_000)), r.transfers)
        assertZeroSum(r)
    }

    @Test
    fun `odeme yonu - Veli Aliye odeyince borc kapanir`() {
        val base = SeasonInput(
            areaDonum = 20.0,
            shares = listOf(half, halfV),
            expenses = listOf(ExpenseInput(600_000, "ali", CASH, ILAC)),
            incomes = emptyList(),
            payments = emptyList(),
        )
        val before = SeasonCalculator.calculate(base)
        assertEquals(listOf(Transfer("veli", "ali", 300_000)), before.transfers)

        val partial = SeasonCalculator.calculate(base.copy(payments = listOf(PaymentInput("veli", "ali", 100_000))))
        assertEquals(listOf(Transfer("veli", "ali", 200_000)), partial.transfers)
        assertZeroSum(partial)

        val done = SeasonCalculator.calculate(base.copy(payments = listOf(PaymentInput("veli", "ali", 300_000))))
        assertTrue(done.transfers.isEmpty())
        assertEquals(0L, done.p("ali").balance)
        assertEquals(0L, done.p("veli").balance)
    }

    @Test
    fun `masraf ve gelirde farkli oranlar - toprak sahibi`() {
        // Toprak sahibi masrafa katılmıyor, gelirin %30'unu alıyor. Çiftçi tüm masrafı karşılıyor.
        val r = SeasonCalculator.calculate(
            SeasonInput(
                areaDonum = 50.0,
                shares = listOf(ShareInput("ciftci", 10_000, 7_000), ShareInput("sahip", 0, 3_000)),
                expenses = listOf(ExpenseInput(2_000_000, "ciftci", CASH, GUBRE)),
                incomes = listOf(IncomeInput(10_000_000, "ciftci")),
                payments = emptyList(),
            )
        )
        assertTrue(r.isValid)
        assertEquals(0L, r.p("sahip").expenseShare)
        assertEquals(3_000_000L, r.p("sahip").incomeShare)
        assertEquals(5_000_000L, r.p("ciftci").profit)
        assertEquals(listOf(Transfer("ciftci", "sahip", 3_000_000)), r.transfers)
        assertZeroSum(r)
    }

    @Test
    fun `emek ve makine katkisi alacak olarak yazilir`() {
        val r = SeasonCalculator.calculate(
            SeasonInput(
                areaDonum = 20.0,
                shares = listOf(half, halfV),
                expenses = listOf(ExpenseInput(400_000, "veli", IN_KIND, MAKINE)),
                incomes = emptyList(),
                payments = emptyList(),
            )
        )
        assertEquals(400_000L, r.p("veli").paidInKind)
        assertEquals(listOf(Transfer("ali", "veli", 200_000)), r.transfers)
    }

    @Test
    fun `tek ciftci - ortak yok`() {
        val r = SeasonCalculator.calculate(
            SeasonInput(
                areaDonum = 12.5,
                shares = listOf(ShareInput("ben", FULL_BP, FULL_BP)),
                expenses = listOf(ExpenseInput(250_000, "ben", CASH, TOHUM), ExpenseInput(125_000, "ben", STOCK, GUBRE)),
                incomes = listOf(IncomeInput(1_000_000, "ben")),
                payments = emptyList(),
            )
        )
        assertTrue(r.isValid)
        assertTrue(r.transfers.isEmpty())
        assertEquals(30_000L, r.expensePerDonum) // 3.750 / 12,5 = 300 ₺
        assertEquals(625_000L, r.p("ben").profit)
        assertEquals(0L, r.p("ben").balance)
    }

    @Test
    fun `kurus artiklari kaybolmaz - uc esit ortak`() {
        val third = listOf(
            ShareInput("a", 3334, 3334), ShareInput("b", 3333, 3333), ShareInput("c", 3333, 3333),
        )
        val r = SeasonCalculator.calculate(
            SeasonInput(
                areaDonum = 3.0, shares = third,
                expenses = listOf(ExpenseInput(100, "a", CASH, GUBRE), ExpenseInput(1, "b", CASH, GUBRE)),
                incomes = listOf(IncomeInput(1_001, "c")), payments = emptyList(),
            )
        )
        assertEquals(101L, r.partners.sumOf { it.expenseShare })
        assertEquals(1_001L, r.partners.sumOf { it.incomeShare })
        assertZeroSum(r)
        assertEquals(0L, r.transfers.sumOf { it.amount } - r.partners.filter { it.balance > 0 }.sumOf { it.balance })
    }

    @Test
    fun `oran toplami yuzde yuz degilse hata verir ama yine sifir toplamli kalir`() {
        val r = SeasonCalculator.calculate(
            SeasonInput(
                areaDonum = 1.0,
                shares = listOf(ShareInput("a", 6000, 5000), ShareInput("b", 3000, 5000)),
                expenses = listOf(ExpenseInput(1000, "a", CASH, GUBRE)),
                incomes = emptyList(), payments = emptyList(),
            )
        )
        assertEquals(1, r.errors.size)
        assertZeroSum(r)
    }

    @Test
    fun `allocate toplami korur`() {
        listOf(0L, 1L, 7L, 99_999L, 123_457L).forEach { total ->
            assertEquals(total, SeasonCalculator.allocate(total, listOf(3333, 3333, 3334)).sum())
            assertEquals(total, SeasonCalculator.allocate(total, listOf(1, 0, 2)).sum())
        }
        assertEquals(listOf(0L, 7L), SeasonCalculator.allocate(7, listOf(0, 10_000)))
    }
}
