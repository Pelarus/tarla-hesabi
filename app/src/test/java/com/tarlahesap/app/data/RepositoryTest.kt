package com.tarlahesap.app.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.tarlahesap.app.domain.ExpenseCategory
import com.tarlahesap.app.domain.ExpenseSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Gerçek Room (bellek içi) ile stok, düzenleme, silme ve sezon silme davranışı. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class RepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: TarimRepository

    private lateinit var ben: PersonEntity
    private lateinit var veli: PersonEntity
    private lateinit var dap: StockItemEntity
    private lateinit var season: SeasonEntity

    @Before
    fun setUp() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        repo = RoomTarimRepository(db)
        ben = repo.ensureSelf()
        veli = PersonEntity(name = "Veli").also { repo.savePerson(it) }
        dap = StockItemEntity(name = "DAP", category = ExpenseCategory.GUBRE, unit = "kg", ownerId = ben.id)
        repo.saveStockItem(dap)
        repo.savePurchase(StockPurchaseEntity(itemId = dap.id, quantity = 500.0, unitPrice = 3_000, date = 0))
        val field = FieldEntity(name = "Dere", areaDonum = 20.0).also { repo.saveField(it) }
        season = SeasonEntity(fieldId = field.id, crop = "Buğday", year = 2026, areaDonum = 20.0)
        repo.saveSeason(season, listOf(
            SeasonShareEntity(seasonId = season.id, personId = ben.id, expenseBp = 5000, incomeBp = 5000),
            SeasonShareEntity(seasonId = season.id, personId = veli.id, expenseBp = 5000, incomeBp = 5000),
        ))
    }

    @After
    fun tearDown() = db.close()

    private suspend fun onHand() = repo.stockRows().first().single { it.item.id == dap.id }.level.onHand

    private fun usage(qty: Double, price: Long = 3_000) = ExpenseEntity(
        seasonId = season.id, category = ExpenseCategory.GUBRE, source = ExpenseSource.STOCK,
        description = "DAP", contributorId = ben.id, amount = (qty * price).toLong(), quantity = qty,
        unit = "kg", unitPrice = price, stockItemId = dap.id, priceMode = PriceMode.PURCHASE_AVG, date = 0,
    )

    @Test
    fun stok_kullanimi_duzenleme_ve_silme() = runBlocking {
        val e = usage(400.0)
        repo.saveExpense(e)
        assertEquals(100.0, onHand(), 0.0)

        // Düzenleme: 300 kg'a indir → stok 200
        repo.saveExpense(e.copy(quantity = 300.0, amount = 900_000))
        assertEquals(200.0, onHand(), 0.0)
        // Fiyat anlık görüntüsü korunur
        assertEquals(3_000L, repo.expense(e.id)!!.unitPrice)

        // Kullanımda olan malzeme silinemez
        assertFalse(repo.deleteStockItem(dap.id))

        // Masraf silinince stok geri gelir ve malzeme silinebilir
        repo.deleteExpense(e.id)
        assertEquals(500.0, onHand(), 0.0)
        assertTrue(repo.deleteStockItem(dap.id))
    }

    @Test
    fun sezon_silinince_kayitlari_da_silinir_ve_stok_geri_gelir() = runBlocking {
        repo.saveExpense(usage(400.0))
        repo.savePayment(PaymentEntity(seasonId = season.id, fromId = veli.id, toId = ben.id, amount = 100, date = 0))
        assertEquals(100.0, onHand(), 0.0)
        assertFalse(repo.deletePerson(veli.id))

        repo.deleteSeason(season.id)

        assertEquals(500.0, onHand(), 0.0)
        assertTrue(repo.seasonRows().first().isEmpty())
        assertTrue(repo.deleteStockItem(dap.id))
        assertTrue(repo.deletePerson(veli.id))
    }

    @Test
    fun sezon_listesi_odemeleri_hesaba_katar() = runBlocking {
        repo.saveExpense(usage(400.0)) // Ben 12.000 koydu; Veli 6.000 borçlu
        assertEquals(1, repo.seasonRows().first().single().result.transfers.size)
        repo.savePayment(PaymentEntity(seasonId = season.id, fromId = veli.id, toId = ben.id, amount = 600_000, date = 0))
        assertTrue(repo.seasonRows().first().single().result.transfers.isEmpty())
    }
}
