package com.tarlahesap.app.domain

import java.util.EnumMap

/** Masraf kategorisi. */
enum class ExpenseCategory(val label: String) {
    GUBRE("Gübre"),
    TOHUM("Tohum / Fide"),
    ILAC("İlaç"),
    MAZOT("Mazot / Yakıt"),
    SULAMA("Sulama / Elektrik"),
    ISCILIK("İşçilik"),
    MAKINE("Makine / Traktör"),
    KIRA("Tarla kirası"),
    NAKLIYE("Nakliye / Hasat"),
    DIGER("Diğer"),
}

/** Masrafın nereden karşılandığı. */
enum class ExpenseSource(val label: String, val description: String) {
    CASH("Cepten (nakit)", "Kişi parayı kendi cebinden ödedi"),
    STOCK("Stoktan", "Kişinin kendi deposundaki malzeme kullanıldı"),
    IN_KIND("Emek / Makine", "Kişi kendi emeği veya makinesiyle iş yaptı"),
}

/** Bir sezona katılan kişinin masraf ve gelir payı (baz puan). */
data class ShareInput(val personId: String, val expenseBp: Int, val incomeBp: Int)

data class ExpenseInput(
    val amount: Kurus,
    val contributorId: String,
    val source: ExpenseSource,
    val category: ExpenseCategory,
)

data class IncomeInput(val amount: Kurus, val receiverId: String)

/** fromId kişisi toId kişisine para ödedi. */
data class PaymentInput(val fromId: String, val toId: String, val amount: Kurus)

data class SeasonInput(
    val areaDonum: Double,
    val shares: List<ShareInput>,
    val expenses: List<ExpenseInput>,
    val incomes: List<IncomeInput>,
    val payments: List<PaymentInput>,
)

data class PartnerResult(
    val personId: String,
    val expenseBp: Int,
    val incomeBp: Int,
    /** Cepten ödediği masraf. */
    val paidCash: Kurus,
    /** Kendi stoğundan koyduğu malzemenin değeri. */
    val paidStock: Kurus,
    /** Emek / makine katkısının değeri. */
    val paidInKind: Kurus,
    /** Toplam masraftan payına düşen. */
    val expenseShare: Kurus,
    /** Toplam gelirden payına düşen. */
    val incomeShare: Kurus,
    /** Eline geçen gelir (satış parasını alan kişi). */
    val incomeReceived: Kurus,
    val paymentsSent: Kurus,
    val paymentsReceived: Kurus,
) {
    val totalContribution: Kurus get() = paidCash + paidStock + paidInKind

    /** Bu kişinin sezondan kâr / zarar payı. */
    val profit: Kurus get() = incomeShare - expenseShare

    /**
     * Hesaplaşma bakiyesi. Pozitif: diğerleri bu kişiye borçlu. Negatif: bu kişi borçlu.
     * Katkı − masraf payı + gelir payı − eline geçen gelir + gönderdiği ödemeler − aldığı ödemeler.
     */
    val balance: Kurus
        get() = totalContribution - expenseShare + incomeShare - incomeReceived + paymentsSent - paymentsReceived
}

data class Transfer(val fromId: String, val toId: String, val amount: Kurus)

data class SeasonResult(
    val areaDonum: Double,
    val totalExpense: Kurus,
    val totalIncome: Kurus,
    val expenseByCategory: Map<ExpenseCategory, Kurus>,
    val expenseBySource: Map<ExpenseSource, Kurus>,
    val partners: List<PartnerResult>,
    /** Hesabı kapatmak için yapılması gereken ödemeler. */
    val transfers: List<Transfer>,
    val errors: List<String>,
) {
    val net: Kurus get() = totalIncome - totalExpense
    val expensePerDonum: Kurus get() = Money.perDonum(totalExpense, areaDonum)
    val incomePerDonum: Kurus get() = Money.perDonum(totalIncome, areaDonum)
    val netPerDonum: Kurus get() = Money.perDonum(net, areaDonum)
    val isValid: Boolean get() = errors.isEmpty()
}

object SeasonCalculator {

    fun calculate(input: SeasonInput): SeasonResult {
        val errors = validateShares(input.shares)

        // Paylara göre dağıtım; oranlar hatalıysa eşit böl (bakiyeler yine de sıfır toplamlı kalsın).
        val shares = input.shares.ifEmpty { emptyList() }
        val expenseWeights = if (errors.isEmpty()) shares.map { it.expenseBp } else shares.map { 1 }
        val incomeWeights = if (errors.isEmpty()) shares.map { it.incomeBp } else shares.map { 1 }

        val totalExpense = input.expenses.sumOf { it.amount }
        val totalIncome = input.incomes.sumOf { it.amount }
        val expenseAlloc = allocate(totalExpense, expenseWeights)
        val incomeAlloc = allocate(totalIncome, incomeWeights)

        // Katılımcı olmayan biri para/stok koyduysa da hesaba dahil edilir (payı 0).
        val shareIndex = HashMap<String, Int>(shares.size * 2)
        val ids = LinkedHashSet<String>()
        shares.forEachIndexed { idx, sh ->
            shareIndex.putIfAbsent(sh.personId, idx)
            ids.add(sh.personId)
        }

        val paidCashBy = HashMap<String, Kurus>()
        val paidStockBy = HashMap<String, Kurus>()
        val paidInKindBy = HashMap<String, Kurus>()
        val catTotals = EnumMap<ExpenseCategory, Kurus>(ExpenseCategory::class.java)
        val srcTotals = EnumMap<ExpenseSource, Kurus>(ExpenseSource::class.java)
        for (e in input.expenses) {
            ids.add(e.contributorId)
            val targetMap = when (e.source) {
                ExpenseSource.CASH -> paidCashBy
                ExpenseSource.STOCK -> paidStockBy
                ExpenseSource.IN_KIND -> paidInKindBy
            }
            targetMap[e.contributorId] = (targetMap[e.contributorId] ?: 0L) + e.amount
            catTotals[e.category] = (catTotals[e.category] ?: 0L) + e.amount
            srcTotals[e.source] = (srcTotals[e.source] ?: 0L) + e.amount
        }

        val incomeBy = HashMap<String, Kurus>()
        for (inc in input.incomes) {
            ids.add(inc.receiverId)
            incomeBy[inc.receiverId] = (incomeBy[inc.receiverId] ?: 0L) + inc.amount
        }

        val sentBy = HashMap<String, Kurus>()
        val receivedBy = HashMap<String, Kurus>()
        for (p in input.payments) {
            ids.add(p.fromId)
            ids.add(p.toId)
            sentBy[p.fromId] = (sentBy[p.fromId] ?: 0L) + p.amount
            receivedBy[p.toId] = (receivedBy[p.toId] ?: 0L) + p.amount
        }

        val partners = ids.map { id ->
            val idx = shareIndex[id] ?: -1
            PartnerResult(
                personId = id,
                expenseBp = if (idx >= 0) shares[idx].expenseBp else 0,
                incomeBp = if (idx >= 0) shares[idx].incomeBp else 0,
                paidCash = paidCashBy[id] ?: 0L,
                paidStock = paidStockBy[id] ?: 0L,
                paidInKind = paidInKindBy[id] ?: 0L,
                expenseShare = if (idx >= 0) expenseAlloc[idx] else 0,
                incomeShare = if (idx >= 0) incomeAlloc[idx] else 0,
                incomeReceived = incomeBy[id] ?: 0L,
                paymentsSent = sentBy[id] ?: 0L,
                paymentsReceived = receivedBy[id] ?: 0L,
            )
        }

        return SeasonResult(
            areaDonum = input.areaDonum,
            totalExpense = totalExpense,
            totalIncome = totalIncome,
            expenseByCategory = catTotals,
            expenseBySource = srcTotals,
            partners = partners,
            transfers = settle(partners.associate { it.personId to it.balance }),
            errors = errors,
        )
    }

    fun validateShares(shares: List<ShareInput>): List<String> = buildList {
        if (shares.isEmpty()) add("Sezonda en az bir kişi olmalı.")
        if (shares.any { it.expenseBp < 0 || it.incomeBp < 0 }) add("Oranlar negatif olamaz.")
        val e = shares.sumOf { it.expenseBp }
        val i = shares.sumOf { it.incomeBp }
        if (shares.isNotEmpty() && e != FULL_BP) add("Masraf oranlarının toplamı %100 değil (${Numbers.percent(e)}).")
        if (shares.isNotEmpty() && i != FULL_BP) add("Gelir oranlarının toplamı %100 değil (${Numbers.percent(i)}).")
        if (shares.map { it.personId }.toSet().size != shares.size) add("Aynı kişi iki kez eklenmiş.")
    }

    /**
     * [total] tutarını ağırlıklara göre kuruşu kuruşuna dağıtır. Artan kuruşlar en büyük
     * kesirli paya sahip olanlara (eşitlikte listede önce gelene) verilir; toplam her zaman [total]'dır.
     */
    fun allocate(total: Kurus, weights: List<Int>): List<Kurus> {
        val n = weights.size
        if (n == 0) return emptyList()
        var sumW = 0L
        for (w in weights) sumW += w.toLong()
        if (sumW <= 0L) return List(n) { 0L }
        val sign = if (total < 0) -1L else 1L
        val abs = kotlin.math.abs(total)
        val result = LongArray(n)
        val remainders = LongArray(n)
        var baseSum = 0L
        for (i in 0 until n) {
            val num = abs * weights[i]
            val q = num / sumW
            result[i] = q
            remainders[i] = num % sumW
            baseSum += q
        }
        var left = abs - baseSum
        if (left > 0L) {
            val order = (0 until n).sortedWith(compareByDescending<Int> { remainders[it] }.thenBy { it })
            for (i in order) {
                if (left == 0L) break
                if (weights[i] == 0) continue
                result[i] += 1L
                left--
            }
        }
        return List(n) { result[it] * sign }
    }

    /** Bakiyeleri en az sayıda ödemeyle kapatır (büyük borçlu → büyük alacaklı). */
    fun settle(balances: Map<String, Kurus>): List<Transfer> {
        val creditors = balances.filter { it.value > 0 }.map { it.key to it.value }
            .sortedByDescending { it.second }.toMutableList()
        val debtors = balances.filter { it.value < 0 }.map { it.key to -it.value }
            .sortedByDescending { it.second }.toMutableList()
        val transfers = mutableListOf<Transfer>()
        var c = 0
        var d = 0
        while (c < creditors.size && d < debtors.size) {
            val (cid, camt) = creditors[c]
            val (did, damt) = debtors[d]
            val amt = minOf(camt, damt)
            if (amt > 0) transfers += Transfer(fromId = did, toId = cid, amount = amt)
            creditors[c] = cid to camt - amt
            debtors[d] = did to damt - amt
            if (creditors[c].second == 0L) c++
            if (debtors[d].second == 0L) d++
        }
        return transfers
    }
}
