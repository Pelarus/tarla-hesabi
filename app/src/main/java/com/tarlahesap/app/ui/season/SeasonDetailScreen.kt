package com.tarlahesap.app.ui.season

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tarlahesap.app.data.SeasonDetail
import com.tarlahesap.app.data.TarimRepository
import com.tarlahesap.app.domain.ExpenseSource
import com.tarlahesap.app.domain.Money
import com.tarlahesap.app.domain.Numbers
import com.tarlahesap.app.domain.PartnerResult
import com.tarlahesap.app.domain.SeasonReport
import com.tarlahesap.app.domain.SeasonResult
import com.tarlahesap.app.ui.ExpenseEditRoute
import com.tarlahesap.app.ui.IncomeEditRoute
import com.tarlahesap.app.ui.Navigator
import com.tarlahesap.app.ui.PaymentEditRoute
import com.tarlahesap.app.ui.SeasonEditRoute
import com.tarlahesap.app.ui.common.AppFab
import com.tarlahesap.app.ui.common.KeyValueRow
import com.tarlahesap.app.ui.common.SectionCard
import com.tarlahesap.app.ui.common.appViewModel
import com.tarlahesap.app.ui.common.formatDate
import com.tarlahesap.app.ui.common.money
import com.tarlahesap.app.ui.common.signedColor
import com.tarlahesap.app.ui.stock.qty
import kotlinx.coroutines.flow.combine

data class SeasonDetailUi(val detail: SeasonDetail, val names: Map<String, String>) {
    fun name(id: String) = names[id] ?: "?"
    val title get() = seasonTitle(detail.field, detail.season)
}

class SeasonDetailViewModel(repo: TarimRepository, id: String) : ViewModel() {
    // Silinmiş kişilerin adları da gerekebilir; kişi silme kullanımdaysa engelli olduğundan people() yeterli.
    val ui = combine(repo.seasonDetail(id), repo.people()) { d, ps ->
        SeasonDetailUi(d, ps.associate { it.id to it.name })
    }
}

private val TABS = listOf("Özet", "Masraflar", "Gelirler", "Ödemeler")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SeasonDetailScreen(id: String, nav: Navigator) {
    val vm = appViewModel { SeasonDetailViewModel(it, id) }
    val ui by vm.ui.collectAsStateWithLifecycle(null)
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val context = LocalContext.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(ui?.title ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onClick = nav::back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri") } },
                actions = {
                    IconButton(onClick = { ui?.let { share(context, it) } }) { Icon(Icons.Default.Share, "Paylaş") }
                    IconButton(onClick = { nav.go(SeasonEditRoute(id)) }) { Icon(Icons.Default.Edit, "Sezonu düzenle") }
                },
            )
        },
        floatingActionButton = {
            val (label, route) = when (tab) {
                2 -> "Gelir ekle" to IncomeEditRoute(id)
                3 -> "Ödeme ekle" to PaymentEditRoute(id)
                else -> "Masraf ekle" to ExpenseEditRoute(id)
            }
            AppFab(label) { nav.go(route) }
        },
    ) { padding ->
        val u = ui ?: return@Scaffold
        Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
            PrimaryTabRow(selectedTabIndex = tab) {
                TABS.forEachIndexed { i, t -> Tab(selected = tab == i, onClick = { tab = i }, text = { Text(t) }) }
            }
            LazyColumn(
                Modifier.fillMaxSize().consumeWindowInsets(padding),
                contentPadding = PaddingValues(
                    start = 16.dp, end = 16.dp, top = 12.dp,
                    bottom = padding.calculateBottomPadding() + 96.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (tab) {
                    0 -> summary(u, nav)
                    1 -> expenses(u, nav)
                    2 -> incomes(u, nav)
                    else -> payments(u, nav)
                }
            }
        }
    }
}

private fun share(context: Context, u: SeasonDetailUi) {
    val text = SeasonReport.build(u.title, u.detail.result, u.names)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, u.title)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(send, "Hesap özetini paylaş"))
}

// ---------------- Özet ----------------

private fun LazyListScope.summary(u: SeasonDetailUi, nav: Navigator) {
    val r = u.detail.result
    if (r.errors.isNotEmpty()) item {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
            Column(Modifier.padding(16.dp)) {
                r.errors.forEach { Text(it, color = MaterialTheme.colorScheme.onErrorContainer) }
                Text("Sezonu düzenleyip oranları düzeltin.", color = MaterialTheme.colorScheme.onErrorContainer)
            }
        }
    }
    item { GeneralCard(r) }
    if (r.expenseByCategory.isNotEmpty()) item {
        SectionCard("Masraf dağılımı (dönüm başı)") {
            r.expenseByCategory.forEach { (c, v) ->
                KeyValueRow(c.label, "${money(v)}  ·  ${money(Money.perDonum(v, r.areaDonum))}")
            }
        }
    }
    if (r.expenseBySource.size > 1 || r.expenseBySource.keys.any { it != ExpenseSource.CASH }) item {
        SectionCard("Masraf nereden karşılandı?") {
            ExpenseSource.entries.forEach { s -> r.expenseBySource[s]?.let { KeyValueRow(s.label, money(it)) } }
            Text(
                "Cepten çıkan para ile stoktan/emekle konan katkı ayrı gösterilir; hepsi gerçek maliyete dahildir.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    if (r.partners.size > 1) {
        item { SettlementCard(u, r, nav) }
        items(r.partners, key = { it.personId }) { p -> PartnerCard(u.name(p.personId), p, r.totalIncome != 0L) }
    }
}

@Composable
private fun GeneralCard(r: SeasonResult) {
    SectionCard("Genel") {
        KeyValueRow("Alan", "${Numbers.format(r.areaDonum)} dönüm")
        KeyValueRow("Toplam masraf", money(r.totalExpense))
        KeyValueRow("Toplam gelir", money(r.totalIncome))
        KeyValueRow(if (r.net >= 0) "Net kâr" else "Net zarar", money(r.net), emphasize = true, valueColor = signedColor(r.net))
        HorizontalDivider()
        Text("Dönüm başına", style = MaterialTheme.typography.titleSmall)
        KeyValueRow("Masraf", money(r.expensePerDonum))
        KeyValueRow("Gelir", money(r.incomePerDonum))
        KeyValueRow("Kâr / zarar", money(r.netPerDonum), valueColor = signedColor(r.netPerDonum))
    }
}

@Composable
private fun SettlementCard(u: SeasonDetailUi, r: SeasonResult, nav: Navigator) {
    SectionCard("Hesaplaşma") {
        if (r.transfers.isEmpty()) {
            Text("✅ Ortaklar arasında borç yok.")
        } else {
            Text("Hesabın kapanması için:", color = MaterialTheme.colorScheme.onSurfaceVariant)
            r.transfers.forEach { t ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${u.name(t.fromId)} → ${u.name(t.toId)}", fontWeight = FontWeight.SemiBold)
                        Text(money(t.amount), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    }
                    FilledTonalButton(onClick = {
                        nav.go(PaymentEditRoute(u.detail.season.id, fromId = t.fromId, toId = t.toId, amount = t.amount))
                    }) { Text("Ödendi") }
                }
            }
        }
    }
}

@Composable
private fun PartnerCard(name: String, p: PartnerResult, hasIncome: Boolean) {
    SectionCard(name) {
        Text(
            "Masraf payı ${Numbers.percent(p.expenseBp)} · Gelir payı ${Numbers.percent(p.incomeBp)}",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (p.paidCash != 0L) KeyValueRow("Cepten ödediği", money(p.paidCash))
        if (p.paidStock != 0L) KeyValueRow("Stoğundan koyduğu", money(p.paidStock))
        if (p.paidInKind != 0L) KeyValueRow("Emek / makine", money(p.paidInKind))
        KeyValueRow("Toplam katkısı", money(p.totalContribution))
        KeyValueRow("Masraftan payına düşen", money(p.expenseShare))
        if (hasIncome) {
            KeyValueRow("Gelirden payına düşen", money(p.incomeShare))
            KeyValueRow("Eline geçen satış parası", money(p.incomeReceived))
        }
        if (p.paymentsSent != 0L) KeyValueRow("Ortağa ödediği", money(p.paymentsSent))
        if (p.paymentsReceived != 0L) KeyValueRow("Ortaktan aldığı", money(p.paymentsReceived))
        KeyValueRow("Kâr / zarar payı", money(p.profit), valueColor = signedColor(p.profit))
        HorizontalDivider()
        val b = p.balance
        KeyValueRow(
            when {
                b > 0 -> "Alacaklı"
                b < 0 -> "Borçlu"
                else -> "Hesap"
            },
            if (b == 0L) "Kapalı" else money(kotlin.math.abs(b)),
            emphasize = true, valueColor = signedColor(b),
        )
    }
}

// ---------------- Listeler ----------------

private fun LazyListScope.emptyNote(text: String) = item {
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
}

private fun LazyListScope.expenses(u: SeasonDetailUi, nav: Navigator) {
    val list = u.detail.expenses
    if (list.isEmpty()) emptyNote("Henüz masraf yok. Gübre, tohum, ilaç, mazot, işçilik gibi masrafları ekleyin.")
    items(list, key = { it.id }) { e ->
        val detail = buildList {
            add(e.source.label + " · " + u.name(e.contributorId))
            if (e.quantity != null && e.unit != null) add(qty(e.quantity, e.unit) + (e.unitPrice?.let { " × ${money(it)}" } ?: ""))
            add(formatDate(e.date))
        }
        ListItem(
            overlineContent = { Text(e.category.label) },
            headlineContent = { Text(e.description) },
            supportingContent = { Text(detail.joinToString("\n")) },
            trailingContent = { Text(money(e.amount), style = MaterialTheme.typography.titleSmall) },
            modifier = Modifier.fillMaxWidth().clickable { nav.go(ExpenseEditRoute(e.seasonId, e.id)) },
        )
        HorizontalDivider()
    }
}

private fun LazyListScope.incomes(u: SeasonDetailUi, nav: Navigator) {
    val list = u.detail.incomes
    if (list.isEmpty()) emptyNote("Henüz gelir yok. Ürün satışı, destek/teşvik ödemesi gibi gelirleri ekleyin.")
    items(list, key = { it.id }) { i ->
        val detail = buildList {
            add("Parayı alan: " + u.name(i.receiverId))
            if (i.quantity != null && i.unit != null) add(qty(i.quantity, i.unit) + (i.unitPrice?.let { " × ${money(it)}" } ?: ""))
            add(formatDate(i.date))
        }
        ListItem(
            headlineContent = { Text(i.description) },
            supportingContent = { Text(detail.joinToString("\n")) },
            trailingContent = { Text(money(i.amount), style = MaterialTheme.typography.titleSmall) },
            modifier = Modifier.fillMaxWidth().clickable { nav.go(IncomeEditRoute(i.seasonId, i.id)) },
        )
        HorizontalDivider()
    }
}

private fun LazyListScope.payments(u: SeasonDetailUi, nav: Navigator) {
    val list = u.detail.payments
    if (list.isEmpty()) emptyNote("Ortaklar arasında yapılan ödemeler burada görünür. Özet sekmesindeki \"Ödendi\" düğmesiyle de ekleyebilirsiniz.")
    items(list, key = { it.id }) { p ->
        ListItem(
            headlineContent = { Text("${u.name(p.fromId)} → ${u.name(p.toId)}") },
            supportingContent = { Text(formatDate(p.date) + if (p.note.isNotBlank()) " · ${p.note}" else "") },
            trailingContent = { Text(money(p.amount), style = MaterialTheme.typography.titleSmall) },
            modifier = Modifier.fillMaxWidth().clickable { nav.go(PaymentEditRoute(p.seasonId, p.id)) },
        )
        HorizontalDivider()
    }
}
