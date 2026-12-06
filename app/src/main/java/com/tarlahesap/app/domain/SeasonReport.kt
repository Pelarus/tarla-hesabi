package com.tarlahesap.app.domain

/** WhatsApp / SMS ile paylaşılabilecek düz metin sezon özeti. */
object SeasonReport {
    fun build(title: String, result: SeasonResult, names: Map<String, String>): String = buildString {
        fun n(id: String) = names[id] ?: "?"
        val m = Money::format
        appendLine("🌾 $title")
        appendLine("Alan: ${Numbers.format(result.areaDonum)} dönüm")
        appendLine()
        appendLine("Toplam masraf: ${m(result.totalExpense)} (dönüm başı ${m(result.expensePerDonum)})")
        result.expenseByCategory.forEach { (c, v) ->
            appendLine("  • ${c.label}: ${m(v)} (dönüm başı ${m(Money.perDonum(v, result.areaDonum))})")
        }
        appendLine("Toplam gelir: ${m(result.totalIncome)}")
        appendLine("Net ${if (result.net >= 0) "kâr" else "zarar"}: ${m(result.net)} (dönüm başı ${m(result.netPerDonum)})")

        if (result.partners.size > 1) {
            appendLine()
            appendLine("👥 Ortaklar")
            result.partners.forEach { p ->
                appendLine("${n(p.personId)} — masraf payı ${Numbers.percent(p.expenseBp)}, gelir payı ${Numbers.percent(p.incomeBp)}")
                val parts = buildList {
                    if (p.paidCash != 0L) add("cepten ${m(p.paidCash)}")
                    if (p.paidStock != 0L) add("stoktan ${m(p.paidStock)}")
                    if (p.paidInKind != 0L) add("emek/makine ${m(p.paidInKind)}")
                }
                appendLine("  Katkısı: ${m(p.totalContribution)}" + if (parts.isNotEmpty()) " (${parts.joinToString(", ")})" else "")
                appendLine("  Masraf payı: ${m(p.expenseShare)}")
                if (result.totalIncome != 0L) {
                    appendLine("  Gelir payı: ${m(p.incomeShare)}, eline geçen: ${m(p.incomeReceived)}")
                }
                if (p.paymentsSent != 0L || p.paymentsReceived != 0L) {
                    appendLine("  Ödemeler: verdiği ${m(p.paymentsSent)}, aldığı ${m(p.paymentsReceived)}")
                }
                appendLine("  Kâr/zarar payı: ${m(p.profit)}")
            }
            appendLine()
            if (result.transfers.isEmpty()) {
                appendLine("✅ Ortaklar arasında borç yok.")
            } else {
                appendLine("💸 Hesaplaşma")
                result.transfers.forEach { t -> appendLine("  ${n(t.fromId)} → ${n(t.toId)}: ${m(t.amount)}") }
            }
        }
        if (result.errors.isNotEmpty()) {
            appendLine()
            result.errors.forEach { appendLine("⚠️ $it") }
        }
        appendLine()
        append("— Tarla Hesabı")
    }
}
