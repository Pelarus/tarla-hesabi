package com.tarlahesap.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Upsert
import com.tarlahesap.app.domain.ExpenseCategory
import com.tarlahesap.app.domain.ExpenseSource
import kotlinx.coroutines.flow.Flow

class Converters {
    @TypeConverter fun catToString(v: ExpenseCategory): String = v.name
    @TypeConverter fun stringToCat(v: String): ExpenseCategory = ExpenseCategory.valueOf(v)
    @TypeConverter fun srcToString(v: ExpenseSource): String = v.name
    @TypeConverter fun stringToSrc(v: String): ExpenseSource = ExpenseSource.valueOf(v)
    @TypeConverter fun pmToString(v: PriceMode?): String? = v?.name
    @TypeConverter fun stringToPm(v: String?): PriceMode? = v?.let { PriceMode.valueOf(it) }
}

@Dao
interface PersonDao {
    @Query("SELECT * FROM person WHERE deleted = 0 ORDER BY isSelf DESC, name COLLATE NOCASE")
    fun observeAll(): Flow<List<PersonEntity>>

    @Query("SELECT * FROM person WHERE id = :id")
    suspend fun get(id: String): PersonEntity?

    @Query("SELECT * FROM person WHERE isSelf = 1 AND deleted = 0 LIMIT 1")
    suspend fun self(): PersonEntity?

    @Query(
        """SELECT EXISTS(
            SELECT 1 FROM season_share WHERE personId = :id AND deleted = 0
            UNION ALL SELECT 1 FROM stock_item WHERE ownerId = :id AND deleted = 0
            UNION ALL SELECT 1 FROM expense WHERE contributorId = :id AND deleted = 0
            UNION ALL SELECT 1 FROM income WHERE receiverId = :id AND deleted = 0
            UNION ALL SELECT 1 FROM payment WHERE (fromId = :id OR toId = :id) AND deleted = 0
        )"""
    )
    suspend fun isUsed(id: String): Boolean

    @Upsert suspend fun upsert(p: PersonEntity)
}

@Dao
interface FieldDao {
    @Query("SELECT * FROM field WHERE deleted = 0 ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<FieldEntity>>

    @Query("SELECT * FROM field WHERE id = :id")
    suspend fun get(id: String): FieldEntity?

    @Query("SELECT EXISTS(SELECT 1 FROM season WHERE fieldId = :id AND deleted = 0)")
    suspend fun isUsed(id: String): Boolean

    @Upsert suspend fun upsert(f: FieldEntity)
}

@Dao
interface SeasonDao {
    @Query("SELECT * FROM season WHERE deleted = 0 ORDER BY closed, year DESC, updatedAt DESC")
    fun observeAll(): Flow<List<SeasonEntity>>

    @Query("SELECT * FROM season WHERE id = :id")
    fun observe(id: String): Flow<SeasonEntity?>

    @Query("SELECT * FROM season WHERE id = :id")
    suspend fun get(id: String): SeasonEntity?

    @Upsert suspend fun upsert(s: SeasonEntity)

    @Query("SELECT * FROM season_share WHERE deleted = 0")
    fun observeAllShares(): Flow<List<SeasonShareEntity>>

    @Query("SELECT * FROM season_share WHERE seasonId = :seasonId AND deleted = 0")
    fun observeShares(seasonId: String): Flow<List<SeasonShareEntity>>

    @Query("SELECT * FROM season_share WHERE seasonId = :seasonId AND deleted = 0")
    suspend fun shares(seasonId: String): List<SeasonShareEntity>

    @Upsert suspend fun upsertShare(s: SeasonShareEntity)

    @Query("UPDATE season_share SET deleted = 1, updatedAt = :at WHERE seasonId = :seasonId AND deleted = 0")
    suspend fun deleteShares(seasonId: String, at: Long)
}

@Dao
interface StockDao {
    @Query("SELECT * FROM stock_item WHERE deleted = 0 ORDER BY name COLLATE NOCASE")
    fun observeItems(): Flow<List<StockItemEntity>>

    @Query("SELECT * FROM stock_item WHERE id = :id")
    suspend fun getItem(id: String): StockItemEntity?

    @Upsert suspend fun upsertItem(i: StockItemEntity)

    @Query("SELECT * FROM stock_purchase WHERE deleted = 0 ORDER BY date DESC")
    fun observePurchases(): Flow<List<StockPurchaseEntity>>

    @Query("SELECT * FROM stock_purchase WHERE id = :id")
    suspend fun getPurchase(id: String): StockPurchaseEntity?

    @Upsert suspend fun upsertPurchase(p: StockPurchaseEntity)
}

@Dao
interface LedgerDao {
    @Query("SELECT * FROM expense WHERE deleted = 0 ORDER BY date DESC, updatedAt DESC")
    fun observeAllExpenses(): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expense WHERE seasonId = :seasonId AND deleted = 0 ORDER BY date DESC, updatedAt DESC")
    fun observeExpenses(seasonId: String): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expense WHERE id = :id")
    suspend fun getExpense(id: String): ExpenseEntity?

    @Upsert suspend fun upsertExpense(e: ExpenseEntity)

    @Query("SELECT * FROM income WHERE deleted = 0")
    fun observeAllIncomes(): Flow<List<IncomeEntity>>

    @Query("SELECT * FROM income WHERE seasonId = :seasonId AND deleted = 0 ORDER BY date DESC, updatedAt DESC")
    fun observeIncomes(seasonId: String): Flow<List<IncomeEntity>>

    @Query("SELECT * FROM income WHERE id = :id")
    suspend fun getIncome(id: String): IncomeEntity?

    @Upsert suspend fun upsertIncome(i: IncomeEntity)

    @Query("SELECT * FROM payment WHERE deleted = 0")
    fun observeAllPayments(): Flow<List<PaymentEntity>>

    @Query("UPDATE expense SET deleted = 1, updatedAt = :at WHERE seasonId = :seasonId AND deleted = 0")
    suspend fun deleteExpensesOf(seasonId: String, at: Long)

    @Query("UPDATE income SET deleted = 1, updatedAt = :at WHERE seasonId = :seasonId AND deleted = 0")
    suspend fun deleteIncomesOf(seasonId: String, at: Long)

    @Query("UPDATE payment SET deleted = 1, updatedAt = :at WHERE seasonId = :seasonId AND deleted = 0")
    suspend fun deletePaymentsOf(seasonId: String, at: Long)

    @Query("SELECT * FROM payment WHERE seasonId = :seasonId AND deleted = 0 ORDER BY date DESC, updatedAt DESC")
    fun observePayments(seasonId: String): Flow<List<PaymentEntity>>

    @Query("SELECT * FROM payment WHERE id = :id")
    suspend fun getPayment(id: String): PaymentEntity?

    @Upsert suspend fun upsertPayment(p: PaymentEntity)

    @Query("SELECT COUNT(*) FROM expense WHERE stockItemId = :itemId AND deleted = 0")
    suspend fun countUsagesOf(itemId: String): Int
}

@Database(
    entities = [
        PersonEntity::class, FieldEntity::class, SeasonEntity::class, SeasonShareEntity::class,
        StockItemEntity::class, StockPurchaseEntity::class,
        ExpenseEntity::class, IncomeEntity::class, PaymentEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun personDao(): PersonDao
    abstract fun fieldDao(): FieldDao
    abstract fun seasonDao(): SeasonDao
    abstract fun stockDao(): StockDao
    abstract fun ledgerDao(): LedgerDao

    companion object {
        // Mali veri: şema değişirse Migration yazılmalı; fallbackToDestructiveMigration KULLANILMAZ.
        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "tarla_hesap.db").build()
    }
}
