package com.tarlahesap.app.domain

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
        val ids = LinkedHashSet<String>().apply {
            shares.forEach { add(it.personId) }
            input.expenses.forEach { add(it.contributorId) }
            input.incomes.forEach { add(it.receiverId) }
            input.payments.forEach { add(it.fromId); add(it.toId) }
        }

        val partners = ids.map { id ->
            val idx = shares.indexOfFirst { it.personId == id }
            val mine = input.expenses.filter { it.contributorId == id }
            PartnerResult(
                personId = id,
                expenseBp = if (idx >= 0) shares[idx].expenseBp else 0,
                incomeBp = if (idx >= 0) shares[idx].incomeBp else 0,
                paidCash = mine.filter { it.source == ExpenseSource.CASH }.sumOf { it.amount },
                paidStock = mine.filter { it.source == ExpenseSource.STOCK }.sumOf { it.amount },
                paidInKind = mine.filter { it.source == ExpenseSource.IN_KIND }.sumOf { it.amount },
                expenseShare = if (idx >= 0) expenseAlloc[idx] else 0,
                incomeShare = if (idx >= 0) incomeAlloc[idx] else 0,
                incomeReceived = input.incomes.filter { it.receiverId == id }.sumOf { it.amount },
                paymentsSent = input.payments.filter { it.fromId == id }.sumOf { it.amount },
                paymentsReceived = input.payments.filter { it.toId == id }.sumOf { it.amount },
            )
        }

        return SeasonResult(
            areaDonum = input.areaDonum,
            totalExpense = totalExpense,
            totalIncome = totalIncome,
            expenseByCategory = input.expenses.groupBy { it.category }
                .mapValues { (_, v) -> v.sumOf { it.amount } }
                .toSortedMap(compareBy { it.ordinal }),
            expenseBySource = input.expenses.groupBy { it.source }
                .mapValues { (_, v) -> v.sumOf { it.amount } }
                .toSortedMap(compareBy { it.ordinal }),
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
        if (weights.isEmpty()) return emptyList()
        val sumW = weights.sumOf { it.toLong() }
        if (sumW <= 0L) return weights.map { 0L }
        val sign = if (total < 0) -1L else 1L
        val abs = kotlin.math.abs(total)
        val base = weights.map { abs * it / sumW }
        val remainders = weights.map { (abs * it) % sumW }
        var left = abs - base.sum()
        val result = base.toMutableList()
        val order = remainders.indices.sortedWith(compareByDescending<Int> { remainders[it] }.thenBy { it })
        for (i in order) {
            if (left == 0L) break
            if (weights[i] == 0) continue
            result[i] += 1
            left--
        }
        return result.map { it * sign }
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
