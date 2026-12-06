package com.tarlahesap.app

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToString
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Kullanıcının örnek senaryosunu uçtan uca gerçek ekranlar ve gerçek Room veritabanı ile yürütür:
 * Ben'in deposundaki gübre kullanılır, ortak Veli tohumu cepten öder, uygulama Veli'nin Ben'e
 * ne kadar borçlu olduğunu hesaplar.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class AppFlowTest {

    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun waitText(text: String, substring: Boolean = false) {
        try {
            rule.waitUntil(5_000) { rule.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty() }
        } catch (e: Throwable) {
            println("=== EKRAN (\"$text\" bulunamadı) ===\n" + rule.onRoot(useUnmergedTree = false).printToString())
            throw e
        }
    }

    private fun click(text: String) {
        waitText(text)
        rule.onAllNodesWithText(text)[0].scrollIfPossible().performClick()
        rule.waitForIdle()
    }

    private fun type(label: String, value: String) {
        val m = hasSetTextAction() and hasText(label)
        rule.waitUntil(5_000) { rule.onAllNodes(m).fetchSemanticsNodes().isNotEmpty() }
        rule.onAllNodes(m)[0].scrollIfPossible().performTextInput(value)
    }

    /** Açılır listeden seçim. */
    private fun choose(label: String, option: String, optionSubstring: Boolean = false) {
        click(label)
        waitText(option, optionSubstring)
        val nodes = rule.onAllNodesWithText(option, substring = optionSubstring)
        nodes[nodes.fetchSemanticsNodes().size - 1].performClick()
        rule.waitForIdle()
    }

    private fun fab(desc: String) {
        rule.waitUntil(5_000) { rule.onAllNodes(androidx.compose.ui.test.hasContentDescription(desc)).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithContentDescription(desc).performClick()
        rule.waitForIdle()
    }

    private fun scrollListTo(text: String) {
        rule.onNode(androidx.compose.ui.test.hasScrollToNodeAction())
            .performScrollToNode(hasText(text))
        rule.waitForIdle()
    }

    @Test
    fun ortaklik_senaryosu() {
        // Tarla
        click("Tarlalar")
        fab("Tarla ekle")
        type("Tarla adı (ör. Dere yanı)", "Dere")
        type("Alan", "20")
        click("Kaydet")
        waitText("Dere")

        // Ortak
        click("Kişiler")
        fab("Kişi ekle")
        type("Ad soyad", "Veli")
        click("Kaydet")
        waitText("Veli")

        // Depodaki gübre: 500 kg, 30 ₺/kg, sahibi Ben
        click("Stok")
        fab("Malzeme ekle")
        type("Malzeme adı (ör. DAP gübresi)", "DAP")
        type("Miktar", "500")
        type("Birim alış fiyatı", "30")
        click("Kaydet")
        waitText("500 kg")

        // Sezon: Ben + Veli %50/%50
        click("Sezonlar")
        click("Yeni sezon")
        choose("Tarla", "Dere (20 dönüm)")
        type("Ürün (ör. Buğday)", "Buğday")
        choose("Ortak ekle", "Veli")
        click("Kaydet")
        waitText("Dere – Buğday", substring = true)

        // Masraf 1: stoktan, dönüm başı 20 kg → 400 kg × 30 ₺ = 12.000 ₺ (Ben'in katkısı)
        click("Masraf ekle")
        click("Stoktan")
        choose("Depodan malzeme", "DAP", optionSubstring = true)
        rule.onNode(androidx.compose.ui.test.isToggleable()).scrollIfPossible().performClick()
        type("Miktar / dönüm", "20")
        waitText("400 kg")
        click("Kaydet")

        // Masraf 2: Veli tohumu cepten aldı, 4.000 ₺
        waitText("Masraf ekle")
        click("Masraf ekle")
        choose("Kategori", "Tohum / Fide")
        choose("Kim ödedi?", "Veli")
        click("Tutar gir")
        type("Tutar", "4000")
        click("Kaydet")

        // Özet: toplam 16.000; herkesin payı 8.000; Veli, Ben'e 4.000 ₺ borçlu.
        waitText("₺16.000,00")
        scrollListTo("Hesaplaşma")
        waitText("Veli → Ben")
        check(rule.onAllNodesWithText("₺4.000,00").fetchSemanticsNodes().isNotEmpty())
        scrollListTo("Masraftan payına düşen")
        rule.onAllNodesWithText("₺8.000,00").fetchSemanticsNodes().let { check(it.isNotEmpty()) { "pay 8.000 bekleniyordu" } }
        scrollListTo("Hesaplaşma")

        // Ödeme kaydedilince hesap kapanır
        click("Ödendi")
        click("Kaydet")
        waitText("Hesaplaşma")
        scrollListTo("✅ Ortaklar arasında borç yok.")
        waitText("✅ Ortaklar arasında borç yok.")

        // Listede açık hesap uyarısı kalmamalı
        rule.onNodeWithContentDescription("Geri").performClick()
        waitText("Dere – Buğday", substring = true)
        check(rule.onAllNodesWithText("açık hesap", substring = true).fetchSemanticsNodes().isEmpty()) { "ödeme sonrası açık hesap kalmamalı" }

        // Stok: 500 - 400 = 100 kg kaldı
        click("Stok")
        waitText("100 kg")
    }
}

private fun androidx.compose.ui.test.SemanticsNodeInteraction.scrollIfPossible() = apply {
    try { performScrollTo() } catch (_: AssertionError) { }
}
