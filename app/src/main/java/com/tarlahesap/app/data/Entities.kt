package com.tarlahesap.app.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.tarlahesap.app.domain.ExpenseCategory
import com.tarlahesap.app.domain.ExpenseSource
import com.tarlahesap.app.domain.Kurus
import java.util.UUID

/*
 * Bulut senkronizasyonuna hazırlık: her kayıtta UUID kimlik, updatedAt ve silme işareti (deleted) var.
 * Kayıtlar fiziksel olarak silinmez; ileride sunucuya "silindi" bilgisi de gönderilebilir.
 */

fun newId(): String = UUID.randomUUID().toString()
fun now(): Long = System.currentTimeMillis()

@Entity(tableName = "person")
data class PersonEntity(
    @PrimaryKey val id: String = newId(),
    val name: String,
    val phone: String = "",
    val isSelf: Boolean = false,
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
)

@Entity(tableName = "field")
data class FieldEntity(
    @PrimaryKey val id: String = newId(),
    val name: String,
    val areaDonum: Double,
    val location: String = "",
    val note: String = "",
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
)

/** Bir tarlada bir ürün dönemi (ör. "Kuzey tarla – Buğday 2026"). */
@Entity(tableName = "season", indices = [Index("fieldId")])
data class SeasonEntity(
    @PrimaryKey val id: String = newId(),
    val fieldId: String,
    val crop: String,
    val year: Int,
    /** Bu sezonda ekilen alan; varsayılan tarlanın alanıdır. */
    val areaDonum: Double,
    val note: String = "",
    val closed: Boolean = false,
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
)

@Entity(tableName = "season_share", indices = [Index("seasonId"), Index("personId")])
data class SeasonShareEntity(
    @PrimaryKey val id: String = newId(),
    val seasonId: String,
    val personId: String,
    /** Baz puan, 10000 = %100 */
    val expenseBp: Int,
    val incomeBp: Int,
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
)

@Entity(tableName = "stock_item", indices = [Index("ownerId")])
data class StockItemEntity(
    @PrimaryKey val id: String = newId(),
    val name: String,
    val category: ExpenseCategory,
    val unit: String,
    /** Malzemenin sahibi (kimin deposunda). */
    val ownerId: String,
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
)

/** Stoğa giriş (satın alma ya da elde olanın ilk kaydı). Sezon masrafı DEĞİLDİR. */
@Entity(tableName = "stock_purchase", indices = [Index("itemId")])
data class StockPurchaseEntity(
    @PrimaryKey val id: String = newId(),
    val itemId: String,
    val quantity: Double,
    val unitPrice: Kurus,
    val date: Long,
    val note: String = "",
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
)

enum class PriceMode(val label: String) {
    PURCHASE_AVG("Alış fiyatı (ortalama)"),
    MARKET("Güncel piyasa fiyatı"),
}

@Entity(
    tableName = "expense",
    indices = [Index("seasonId"), Index("contributorId"), Index("stockItemId")],
)
data class ExpenseEntity(
    @PrimaryKey val id: String = newId(),
    val seasonId: String,
    val category: ExpenseCategory,
    val source: ExpenseSource,
    val description: String,
    /** Masrafı karşılayan kişi: parayı ödeyen, stoğu koyan ya da emeği veren. */
    val contributorId: String,
    /** Toplam tutar; hesaplamada esas alınan değer. */
    val amount: Kurus,
    /** Miktar girildiyse toplam miktar (ör. 400 kg). */
    val quantity: Double? = null,
    val unit: String? = null,
    /** Kullanım anındaki birim fiyat; sonradan değişmez. */
    val unitPrice: Kurus? = null,
    /** Dönüm başına girildiyse girilen değer (miktar ya da tutar). */
    val perDonumValue: Double? = null,
    val stockItemId: String? = null,
    val priceMode: PriceMode? = null,
    val date: Long,
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
)

@Entity(tableName = "income", indices = [Index("seasonId")])
data class IncomeEntity(
    @PrimaryKey val id: String = newId(),
    val seasonId: String,
    val description: String,
    /** Satış parasını teslim alan kişi. */
    val receiverId: String,
    val amount: Kurus,
    val quantity: Double? = null,
    val unit: String? = null,
    val unitPrice: Kurus? = null,
    val date: Long,
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
)

/** Ortaklar arası ödeme: fromId, toId'ye para verdi. */
@Entity(tableName = "payment", indices = [Index("seasonId")])
data class PaymentEntity(
    @PrimaryKey val id: String = newId(),
    val seasonId: String,
    val fromId: String,
    val toId: String,
    val amount: Kurus,
    val date: Long,
    val note: String = "",
    val updatedAt: Long = now(),
    val deleted: Boolean = false,
)
