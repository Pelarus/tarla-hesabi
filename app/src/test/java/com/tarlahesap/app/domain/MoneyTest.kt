package com.tarlahesap.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyTest {
    @Test
    fun `turkce sayi girisi`() {
        assertEquals(12.5, Numbers.parse("12,5")!!, 0.0)
        assertEquals(1250.5, Numbers.parse("1.250,50")!!, 0.0)
        assertEquals(1500.0, Numbers.parse("1.500")!!, 0.0)
        assertEquals(12.5, Numbers.parse("12.5")!!, 0.0)
        assertEquals(1_250_000.0, Numbers.parse("1.250.000")!!, 0.0)
        assertEquals(800.0, Numbers.parse(" 800 ₺")!!, 0.0)
        // İlaç dozları: 0.125 lt binlik değil ondalıktır
        assertEquals(0.125, Numbers.parse("0.125")!!, 0.0)
        assertEquals(0.25, Numbers.parse("0.250")!!, 0.0)
        assertEquals(0.125, Numbers.parse("0,125")!!, 0.0)
        assertEquals(0.125, Numbers.parse(".125")!!, 0.0)
        assertNull(Numbers.parse(""))
        assertNull(Numbers.parse("abc"))
    }

    @Test
    fun `kurus donusumu ve carpim`() {
        assertEquals(125_050L, Money.parse("1.250,50"))
        assertEquals(10L, Money.toKurus(0.1))
        assertEquals(37_500L, Money.times(12.5, 3_000)) // 12,5 kg × 30 ₺
        assertEquals(3333, Numbers.parsePercent("33,33"))
        assertEquals(5000, Numbers.parsePercent("%50"))
    }

    @Test
    fun `donum basi`() {
        assertEquals(70_000L, Money.perDonum(1_400_000, 20.0))
        assertEquals(0L, Money.perDonum(1_400_000, 0.0))
    }
}
