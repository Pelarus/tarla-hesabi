package com.tarlahesap.app.data

import androidx.room.withTransaction
import com.tarlahesap.app.domain.ExpenseInput
import com.tarlahesap.app.domain.IncomeInput
import com.tarlahesap.app.domain.PaymentInput
import com.tarlahesap.app.domain.SeasonCalculator
import com.tarlahesap.app.domain.SeasonInput
import com.tarlahesap.app.domain.SeasonResult
import com.tarlahesap.app.domain.ShareInput
import com.tarlahesap.app.domain.StockLevel
import com.tarlahesap.app.domain.StockLot
import com.tarlahesap.app.domain.StockMath
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull

data class StockRow(val item: StockItemEntity, val level: StockLevel)

data class SeasonRow(val season: SeasonEntity, val field: FieldEntity?, val result: SeasonResult)

data class SeasonDetail(
    val season: SeasonEntity,
    val field: FieldEntity?,
    val shares: List<SeasonShareEntity>,
    val expenses: List<ExpenseEntity>,
    val incomes: List<IncomeEntity>,
    val payments: List<PaymentEntity>,
    val result: SeasonResult,
)

/**
 * Uygulamanın tek veri kapısı. Ekranlar Room'u doğrudan görmez; ileride bulut senkronizasyonu
 * bu arayüzün arkasına eklenebilir.
 */
interface TarimRepository {
    fun people(): Flow<List<PersonEntity>>
    suspend fun person(id: String): PersonEntity?
    suspend fun savePerson(p: PersonEntity)
    /** Kullanılıyorsa silinmez; false döner. */
    suspend fun deletePerson(id: String): Boolean
    suspend fun ensureSelf(): PersonEntity

    fun fields(): Flow<List<FieldEntity>>
    suspend fun field(id: String): FieldEntity?
    suspend fun saveField(f: FieldEntity)
    suspend fun deleteField(id: String): Boolean

    fun seasonRows(): Flow<List<SeasonRow>>
    fun seasonDetail(id: String): Flow<SeasonDetail>
    suspend fun season(id: String): SeasonEntity?
    suspend fun shares(seasonId: String): List<SeasonShareEntity>
    suspend fun saveSeason(season: SeasonEntity, shares: List<SeasonShareEntity>)
    suspend fun deleteSeason(id: String)

    fun stockRows(): Flow<List<StockRow>>
    fun purchases(): Flow<List<StockPurchaseEntity>>
    suspend fun stockItem(id: String): StockItemEntity?
    suspend fun saveStockItem(i: StockItemEntity)
    suspend fun deleteStockItem(id: String): Boolean
    suspend fun purchase(id: String): StockPurchaseEntity?
    suspend fun savePurchase(p: StockPurchaseEntity)
    suspend fun deletePurchase(id: String)
    fun allExpenses(): Flow<List<ExpenseEntity>>

    suspend fun expense(id: String): ExpenseEntity?
    suspend fun saveExpense(e: ExpenseEntity)
    suspend fun deleteExpense(id: String)
    suspend fun income(id: String): IncomeEntity?
    suspend fun saveIncome(i: IncomeEntity)
    suspend fun deleteIncome(id: String)
    suspend fun payment(id: String): PaymentEntity?
    suspend fun savePayment(p: PaymentEntity)
    suspend fun deletePayment(id: String)
}

class RoomTarimRepository(private val db: AppDatabase) : TarimRepository {
    private val persons = db.personDao()
    private val fieldDao = db.fieldDao()
    private val seasons = db.seasonDao()
    private val stock = db.stockDao()
    private val ledger = db.ledgerDao()

    override fun people() = persons.observeAll()
    override suspend fun person(id: String) = persons.get(id)
    override suspend fun savePerson(p: PersonEntity) = persons.upsert(p.copy(updatedAt = now()))

    override suspend fun deletePerson(id: String): Boolean = db.withTransaction {
        val p = persons.get(id) ?: return@withTransaction true
        if (p.isSelf || persons.isUsed(id)) return@withTransaction false
        persons.upsert(p.copy(deleted = true, updatedAt = now()))
        true
    }

    override suspend fun ensureSelf(): PersonEntity = db.withTransaction {
        persons.self() ?: PersonEntity(name = "Ben", isSelf = true).also { persons.upsert(it) }
    }

    override fun fields() = fieldDao.observeAll()
    override suspend fun field(id: String) = fieldDao.get(id)
    override suspend fun saveField(f: FieldEntity) = fieldDao.upsert(f.copy(updatedAt = now()))

    override suspend fun deleteField(id: String): Boolean = db.withTransaction {
        val f = fieldDao.get(id) ?: return@withTransaction true
        if (fieldDao.isUsed(id)) return@withTransaction false
        fieldDao.upsert(f.copy(deleted = true, updatedAt = now()))
        true
    }

    override fun seasonRows(): Flow<List<SeasonRow>> = combine(
        combine(seasons.observeAll(), fieldDao.observeAll(), seasons.observeAllShares(), ::Triple),
        combine(ledger.observeAllExpenses(), ledger.observeAllIncomes(), ledger.observeAllPayments(), ::Triple),
    ) { (ss, fs, shares), (exps, incs, pays) ->
        val fieldMap = fs.associateBy { it.id }
        val sharesBySeason = shares.groupBy { it.seasonId }
        val expsBySeason = exps.groupBy { it.seasonId }
        val incsBySeason = incs.groupBy { it.seasonId }
        val paysBySeason = pays.groupBy { it.seasonId }
        ss.map { s ->
            SeasonRow(
                season = s,
                field = fieldMap[s.fieldId],
                result = calculate(
                    s,
                    sharesBySeason[s.id].orEmpty(),
                    expsBySeason[s.id].orEmpty(),
                    incsBySeason[s.id].orEmpty(),
                    paysBySeason[s.id].orEmpty(),
                ),
            )
        }
    }

    override fun seasonDetail(id: String): Flow<SeasonDetail> = combine(
        combine(seasons.observe(id).filterNotNull(), fieldDao.observeAll(), seasons.observeShares(id), ::Triple),
        combine(ledger.observeExpenses(id), ledger.observeIncomes(id), ledger.observePayments(id), ::Triple),
    ) { (s, fs, shares), (exps, incs, pays) ->
        SeasonDetail(
            season = s,
            field = fs.firstOrNull { it.id == s.fieldId },
            shares = shares,
            expenses = exps,
            incomes = incs,
            payments = pays,
            result = calculate(s, shares, exps, incs, pays),
        )
    }

    private fun calculate(
        s: SeasonEntity, shares: List<SeasonShareEntity>, exps: List<ExpenseEntity>,
        incs: List<IncomeEntity>, pays: List<PaymentEntity>,
    ): SeasonResult = SeasonCalculator.calculate(
        SeasonInput(
            areaDonum = s.areaDonum,
            shares = shares.map { ShareInput(it.personId, it.expenseBp, it.incomeBp) },
            expenses = exps.map { ExpenseInput(it.amount, it.contributorId, it.source, it.category) },
            incomes = incs.map { IncomeInput(it.amount, it.receiverId) },
            payments = pays.map { PaymentInput(it.fromId, it.toId, it.amount) },
        )
    )

    override suspend fun season(id: String) = seasons.get(id)
    override suspend fun shares(seasonId: String) = seasons.shares(seasonId)

    override suspend fun saveSeason(season: SeasonEntity, shares: List<SeasonShareEntity>) = db.withTransaction {
        val t = now()
        seasons.upsert(season.copy(updatedAt = t))
        seasons.deleteShares(season.id, t)
        shares.forEach { seasons.upsertShare(it.copy(seasonId = season.id, updatedAt = t, deleted = false)) }
    }

    /** Sezonla birlikte masraf, gelir, ödeme ve paylar da silinir; stok kullanımları geri döner. */
    override suspend fun deleteSeason(id: String) = db.withTransaction {
        val s = seasons.get(id) ?: return@withTransaction
        val t = now()
        seasons.upsert(s.copy(deleted = true, updatedAt = t))
        seasons.deleteShares(id, t)
        ledger.deleteExpensesOf(id, t)
        ledger.deleteIncomesOf(id, t)
        ledger.deletePaymentsOf(id, t)
    }

    override fun stockRows(): Flow<List<StockRow>> = combine(
        stock.observeItems(), stock.observePurchases(), ledger.observeAllExpenses(),
    ) { items, purchases, exps ->
        val purchasesByItem = purchases.groupBy { it.itemId }
        val usagesByItem = HashMap<String, MutableList<Double>>()
        for (e in exps) {
            val sid = e.stockItemId ?: continue
            usagesByItem.getOrPut(sid) { mutableListOf() }.add(e.quantity ?: 0.0)
        }
        items.map { item ->
            StockRow(
                item = item,
                level = StockMath.level(
                    purchasesByItem[item.id].orEmpty().map { StockLot(it.quantity, it.unitPrice) },
                    usagesByItem[item.id].orEmpty(),
                ),
            )
        }
    }

    override fun purchases() = stock.observePurchases()
    override suspend fun stockItem(id: String) = stock.getItem(id)
    override suspend fun saveStockItem(i: StockItemEntity) = stock.upsertItem(i.copy(updatedAt = now()))

    override suspend fun deleteStockItem(id: String): Boolean = db.withTransaction {
        val i = stock.getItem(id) ?: return@withTransaction true
        if (ledger.countUsagesOf(id) > 0) return@withTransaction false
        stock.upsertItem(i.copy(deleted = true, updatedAt = now()))
        true
    }

    override suspend fun purchase(id: String) = stock.getPurchase(id)
    override suspend fun savePurchase(p: StockPurchaseEntity) = stock.upsertPurchase(p.copy(updatedAt = now()))
    override suspend fun deletePurchase(id: String) {
        db.withTransaction {
            stock.getPurchase(id)?.let { stock.upsertPurchase(it.copy(deleted = true, updatedAt = now())) }
        }
    }

    override fun allExpenses() = ledger.observeAllExpenses()

    override suspend fun expense(id: String) = ledger.getExpense(id)
    override suspend fun saveExpense(e: ExpenseEntity) = ledger.upsertExpense(e.copy(updatedAt = now()))
    override suspend fun deleteExpense(id: String) {
        db.withTransaction {
            ledger.getExpense(id)?.let { ledger.upsertExpense(it.copy(deleted = true, updatedAt = now())) }
        }
    }

    override suspend fun income(id: String) = ledger.getIncome(id)
    override suspend fun saveIncome(i: IncomeEntity) = ledger.upsertIncome(i.copy(updatedAt = now()))
    override suspend fun deleteIncome(id: String) {
        db.withTransaction {
            ledger.getIncome(id)?.let { ledger.upsertIncome(it.copy(deleted = true, updatedAt = now())) }
        }
    }

    override suspend fun payment(id: String) = ledger.getPayment(id)
    override suspend fun savePayment(p: PaymentEntity) = ledger.upsertPayment(p.copy(updatedAt = now()))
    override suspend fun deletePayment(id: String) {
        db.withTransaction {
            ledger.getPayment(id)?.let { ledger.upsertPayment(it.copy(deleted = true, updatedAt = now())) }
        }
    }
}
