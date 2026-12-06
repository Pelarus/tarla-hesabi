package com.tarlahesap.app.ui.season

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.tarlahesap.app.data.ExpenseEntity
import com.tarlahesap.app.data.IncomeEntity
import com.tarlahesap.app.data.PaymentEntity
import com.tarlahesap.app.data.PersonEntity
import com.tarlahesap.app.data.PriceMode
import com.tarlahesap.app.data.StockRow
import com.tarlahesap.app.data.TarimRepository
import com.tarlahesap.app.domain.ExpenseCategory
import com.tarlahesap.app.domain.ExpenseSource
import com.tarlahesap.app.domain.Kurus
import com.tarlahesap.app.domain.Money
import com.tarlahesap.app.domain.Numbers
import com.tarlahesap.app.ui.Navigator
import com.tarlahesap.app.ui.PaymentEditRoute
import com.tarlahesap.app.ui.StockItemEditRoute
import com.tarlahesap.app.ui.common.DateField
import com.tarlahesap.app.ui.common.Dropdown
import com.tarlahesap.app.ui.common.FormScaffold
import com.tarlahesap.app.ui.common.FormViewModel
import com.tarlahesap.app.ui.common.KeyValueRow
import com.tarlahesap.app.ui.common.NumberField
import com.tarlahesap.app.ui.common.SectionCard
import com.tarlahesap.app.ui.common.TextInput
import com.tarlahesap.app.ui.common.appViewModel
import com.tarlahesap.app.ui.common.money
import com.tarlahesap.app.ui.common.today
import com.tarlahesap.app.ui.stock.UNITS
import com.tarlahesap.app.ui.stock.qty
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Sezona katılan kişiler (+ kayıtta geçen ama artık ortak olmayanlar). */
private suspend fun participants(repo: TarimRepository, seasonId: String, extra: List<String?>): List<PersonEntity> {
    val ids = repo.shares(seasonId).map { it.personId }.toMutableList()
    extra.filterNotNull().forEach { if (it !in ids) ids += it }
    val all = repo.people().first().associateBy { it.id }
    return ids.mapNotNull { all[it] }
}

enum class InputMode(val label: String) { AMOUNT("Tutar gir"), QTY_PRICE("Miktar × fiyat") }

// ======================= MASRAF =======================

class ExpenseEditViewModel(private val repo: TarimRepository, private val seasonId: String, private val id: String?) : FormViewModel() {
    var category by mutableStateOf(ExpenseCategory.GUBRE)
    var source by mutableStateOf(ExpenseSource.CASH)
    var description by mutableStateOf("")
    var contributorId by mutableStateOf<String?>(null)
    var date by mutableStateOf(today())
    var mode by mutableStateOf(InputMode.QTY_PRICE)
    var perDonum by mutableStateOf(false)
    var quantity by mutableStateOf("")
    var unit by mutableStateOf("kg")
    var unitPrice by mutableStateOf("")
    var amount by mutableStateOf("")
    var stockItemId by mutableStateOf<String?>(null)
    var priceMode by mutableStateOf(PriceMode.PURCHASE_AVG)
    var marketPrice by mutableStateOf("")
    var showErrors by mutableStateOf(false)

    var area by mutableStateOf(0.0)
    var people by mutableStateOf<List<PersonEntity>>(emptyList())
    val stockRows = repo.stockRows()
    val allPeople = repo.people()

    private var existing: ExpenseEntity? = null
    /** Düzenlenen kaydın alış fiyatı (değişmesin diye saklanır). */
    private var snapshotPrice: Kurus? = null

    init {
        viewModelScope.launch {
            area = repo.season(seasonId)?.areaDonum ?: 0.0
            val e = id?.let { repo.expense(it) }
            people = participants(repo, seasonId, listOf(e?.contributorId))
            if (e == null) {
                contributorId = repo.ensureSelf().id.takeIf { me -> people.any { it.id == me } } ?: people.firstOrNull()?.id
                return@launch
            }
            existing = e
            category = e.category; source = e.source; description = e.description; contributorId = e.contributorId
            date = e.date; stockItemId = e.stockItemId; unit = e.unit ?: unit
            perDonum = e.perDonumValue != null
            mode = if (e.quantity != null) InputMode.QTY_PRICE else InputMode.AMOUNT
            if (e.quantity != null) {
                quantity = Numbers.format(if (perDonum) e.perDonumValue!! else e.quantity, 4)
                e.unitPrice?.let { unitPrice = Money.formatPlain(it) }
            } else {
                amount = if (perDonum) Numbers.format(e.perDonumValue!!, 2) else Money.formatPlain(e.amount)
            }
            if (e.source == ExpenseSource.STOCK) {
                priceMode = e.priceMode ?: PriceMode.PURCHASE_AVG
                if (priceMode == PriceMode.MARKET) e.unitPrice?.let { marketPrice = Money.formatPlain(it) }
                else snapshotPrice = e.unitPrice
            }
        }
    }

    fun selectStock(row: StockRow) {
        stockItemId = row.item.id
        category = row.item.category
        unit = row.item.unit
        contributorId = row.item.ownerId
        if (description.isBlank() || existing == null) description = row.item.name
        if (row.item.id != existing?.stockItemId) snapshotPrice = null
    }

    val multiplier: Double get() = if (perDonum) area else 1.0
    val qtyInput: Double? get() = Numbers.parse(quantity)?.takeIf { it > 0 }
    val totalQty: Double? get() = qtyInput?.let { it * multiplier }

    fun effectiveUnitPrice(row: StockRow?): Kurus? = when (source) {
        ExpenseSource.STOCK -> when (priceMode) {
            PriceMode.PURCHASE_AVG -> snapshotPrice ?: row?.level?.avgUnitPrice
            PriceMode.MARKET -> Money.parse(marketPrice)
        }
        else -> Money.parse(unitPrice)
    }

    fun total(row: StockRow?): Kurus? {
        val m = if (source == ExpenseSource.STOCK) InputMode.QTY_PRICE else mode
        return when (m) {
            InputMode.AMOUNT -> Money.parse(amount)?.let { Money.times(multiplier, it) }
            InputMode.QTY_PRICE -> {
                val q = totalQty ?: return null
                val p = effectiveUnitPrice(row) ?: return null
                Money.times(q, p)
            }
        }
    }

    /** Stokta kullanılabilir miktar (düzenlenen kaydın kendi kullanımı geri eklenir). */
    fun available(row: StockRow): Double =
        row.level.onHand + if (existing?.stockItemId == row.item.id) existing?.quantity ?: 0.0 else 0.0

    fun save(row: StockRow?, done: () -> Unit) {
        showErrors = true
        if (perDonum && area <= 0) return
        val total = total(row) ?: return
        if (total <= 0) return
        val isStock = source == ExpenseSource.STOCK
        if (isStock && row == null) return
        val contributor = (if (isStock) row?.item?.ownerId else contributorId) ?: return
        val useQty = isStock || mode == InputMode.QTY_PRICE
        val e = (existing ?: ExpenseEntity(seasonId = seasonId, category = category, source = source,
            description = "", contributorId = contributor, amount = 0, date = date)).copy(
            category = category,
            source = source,
            description = description.trim().ifBlank { if (isStock) row!!.item.name else category.label },
            contributorId = contributor,
            amount = total,
            quantity = if (useQty) totalQty else null,
            unit = if (useQty) unit else null,
            unitPrice = if (useQty) effectiveUnitPrice(row) else null,
            perDonumValue = if (!perDonum) null else if (useQty) qtyInput else Numbers.parse(amount),
            stockItemId = if (isStock) row!!.item.id else null,
            priceMode = if (isStock) priceMode else null,
            date = date,
        )
        launchOnce { repo.saveExpense(e); done() }
    }

    fun delete(done: () -> Unit) = viewModelScope.launch { id?.let { repo.deleteExpense(it) }; done() }
}

@Composable
fun ExpenseEditScreen(seasonId: String, id: String?, nav: Navigator) {
    val vm = appViewModel { ExpenseEditViewModel(it, seasonId, id) }
    val stockRows by vm.stockRows.collectAsStateWithLifecycle(emptyList())
    val allPeople by vm.allPeople.collectAsStateWithLifecycle(emptyList())
    val names = allPeople.associate { it.id to it.name }
    val stockRow = stockRows.firstOrNull { it.item.id == vm.stockItemId }
    val isStock = vm.source == ExpenseSource.STOCK

    FormScaffold(
        title = if (id == null) "Masraf ekle" else "Masrafı düzenle",
        onBack = nav::back,
        onDelete = if (id != null) ({ vm.delete(nav::back) }) else null,
    ) {
        // 1) Masraf nereden karşılandı?
        Text("Masraf nereden karşılandı?", style = MaterialTheme.typography.titleSmall)
        ExpenseSource.entries.forEach { s ->
            Row(
                Modifier.fillMaxWidth().selectable(selected = vm.source == s, role = Role.RadioButton, onClick = { vm.source = s }),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = vm.source == s, onClick = null)
                Column2(s.label, s.description)
            }
        }

        // 2) Stok seçimi
        if (isStock) {
            if (stockRows.isEmpty()) {
                SectionCard {
                    Text("Depoda malzeme yok. Önce Stok sekmesinden elinizdekini ekleyin.")
                    Button(onClick = { nav.go(StockItemEditRoute()) }) { Text("Malzeme ekle") }
                }
            } else {
                Dropdown("Depodan malzeme", stockRows, stockRow,
                    { "${it.item.name} — ${names[it.item.ownerId] ?: "?"} (${qty(it.level.onHand, it.item.unit)})" },
                    vm::selectStock, isError = vm.showErrors && stockRow == null)
            }
            if (stockRow != null) {
                val owner = names[stockRow.item.ownerId] ?: "?"
                val partner = vm.people.any { it.id == stockRow.item.ownerId }
                Text(
                    "Bu malzeme $owner'ın deposundan. Değeri $owner'ın katkısı olarak yazılır." +
                        if (!partner) " ($owner bu sezonda ortak değil; yine de alacaklı olarak hesaba eklenir.)" else "",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            Dropdown("Kategori", ExpenseCategory.entries, vm.category, { it.label }, { vm.category = it })
        }

        // 3) Kim?
        if (!isStock) {
            Dropdown(
                if (vm.source == ExpenseSource.CASH) "Kim ödedi?" else "Emeği / makineyi kim verdi?",
                vm.people, vm.people.firstOrNull { it.id == vm.contributorId }, { it.name }, { vm.contributorId = it.id },
                isError = vm.showErrors && vm.contributorId == null,
            )
            if (vm.source == ExpenseSource.IN_KIND) Text(
                "İşin piyasa değerini girin (ör. dönüm başı sürüm ücreti ya da günlük işçi yevmiyesi).",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        TextInput(vm.description, { vm.description = it }, "Açıklama")

        // 4) Miktar / tutar
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column2("Dönüm başına gir", if (vm.area > 0) "${Numbers.format(vm.area)} dönüm ile çarpılır" else "Sezon alanı yok", Modifier.weight(1f))
            Switch(checked = vm.perDonum, onCheckedChange = { vm.perDonum = it }, enabled = vm.area > 0)
        }
        if (!isStock) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                InputMode.entries.forEachIndexed { i, m ->
                    SegmentedButton(
                        selected = vm.mode == m, onClick = { vm.mode = m },
                        shape = SegmentedButtonDefaults.itemShape(i, InputMode.entries.size),
                    ) { Text(m.label) }
                }
            }
        }
        val per = if (vm.perDonum) " / dönüm" else ""
        if (isStock || vm.mode == InputMode.QTY_PRICE) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField(vm.quantity, { vm.quantity = it }, "Miktar$per", Modifier.weight(1.4f),
                    suffix = vm.unit, isError = vm.showErrors && vm.qtyInput == null)
                if (!isStock) Dropdown("Birim", UNITS, vm.unit, { it }, { vm.unit = it }, Modifier.weight(1f))
            }
            if (isStock) {
                Text("Ortak hesabına hangi fiyatla yazılsın?", style = MaterialTheme.typography.titleSmall)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PriceMode.entries.forEach { pm ->
                        FilterChip(selected = vm.priceMode == pm, onClick = { vm.priceMode = pm }, label = { Text(pm.label) })
                    }
                }
                if (vm.priceMode == PriceMode.PURCHASE_AVG) {
                    vm.effectiveUnitPrice(stockRow)?.let { KeyValueRow("Birim fiyat", "${money(it)} / ${vm.unit}") }
                } else {
                    NumberField(vm.marketPrice, { vm.marketPrice = it }, "Bugünkü piyasa fiyatı", suffix = "₺ / ${vm.unit}",
                        isError = vm.showErrors && Money.parse(vm.marketPrice) == null)
                }
            } else {
                NumberField(vm.unitPrice, { vm.unitPrice = it }, "Birim fiyat", suffix = "₺ / ${vm.unit}",
                    isError = vm.showErrors && Money.parse(vm.unitPrice) == null)
            }
        } else {
            NumberField(vm.amount, { vm.amount = it }, "Tutar$per", suffix = "₺",
                isError = vm.showErrors && Money.parse(vm.amount) == null)
        }

        // 5) Sonuç
        SectionCard {
            val total = vm.total(stockRow)
            if (vm.perDonum && vm.totalQty != null && (isStock || vm.mode == InputMode.QTY_PRICE)) {
                KeyValueRow("Toplam miktar", qty(vm.totalQty!!, vm.unit))
            }
            KeyValueRow("Toplam masraf", total?.let { money(it) } ?: "—", emphasize = true)
            if (total != null && vm.area > 0) KeyValueRow("Dönüm başı", money(Money.perDonum(total, vm.area)))
            if (isStock && stockRow != null) {
                val avail = vm.available(stockRow)
                val need = vm.totalQty ?: 0.0
                if (need > avail) Text(
                    "Uyarı: depoda ${qty(avail, vm.unit)} var, ${qty(need, vm.unit)} kullanılıyor. Stok eksiye düşecek.",
                    color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        DateField("Tarih", vm.date) { vm.date = it }
        Button(onClick = { vm.save(stockRow, nav::back) }, modifier = Modifier.fillMaxWidth()) { Text("Kaydet") }
    }
}

@Composable
private fun Column2(title: String, subtitle: String, modifier: Modifier = Modifier) {
    androidx.compose.foundation.layout.Column(modifier) {
        Text(title)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ======================= GELİR =======================

class IncomeEditViewModel(private val repo: TarimRepository, private val seasonId: String, private val id: String?) : FormViewModel() {
    var description by mutableStateOf("Ürün satışı")
    var receiverId by mutableStateOf<String?>(null)
    var mode by mutableStateOf(InputMode.QTY_PRICE)
    var quantity by mutableStateOf("")
    var unit by mutableStateOf("kg")
    var unitPrice by mutableStateOf("")
    var amount by mutableStateOf("")
    var date by mutableStateOf(today())
    var showErrors by mutableStateOf(false)
    var people by mutableStateOf<List<PersonEntity>>(emptyList())
    var area by mutableStateOf(0.0)
    private var existing: IncomeEntity? = null

    init {
        viewModelScope.launch {
            area = repo.season(seasonId)?.areaDonum ?: 0.0
            val i = id?.let { repo.income(it) }
            people = participants(repo, seasonId, listOf(i?.receiverId))
            if (i == null) {
                receiverId = repo.ensureSelf().id.takeIf { me -> people.any { it.id == me } } ?: people.firstOrNull()?.id
                return@launch
            }
            existing = i; description = i.description; receiverId = i.receiverId; date = i.date
            if (i.quantity != null) {
                mode = InputMode.QTY_PRICE; quantity = Numbers.format(i.quantity, 4); unit = i.unit ?: unit
                i.unitPrice?.let { unitPrice = Money.formatPlain(it) }
            } else {
                mode = InputMode.AMOUNT; amount = Money.formatPlain(i.amount)
            }
        }
    }

    val q get() = Numbers.parse(quantity)?.takeIf { it > 0 }
    val total: Kurus?
        get() = when (mode) {
            InputMode.AMOUNT -> Money.parse(amount)
            InputMode.QTY_PRICE -> q?.let { qv -> Money.parse(unitPrice)?.let { Money.times(qv, it) } }
        }

    fun save(done: () -> Unit) {
        showErrors = true
        val t = total?.takeIf { it > 0 } ?: return
        val r = receiverId ?: return
        val qp = mode == InputMode.QTY_PRICE
        val i = (existing ?: IncomeEntity(seasonId = seasonId, description = "", receiverId = r, amount = 0, date = date)).copy(
            description = description.trim().ifBlank { "Gelir" }, receiverId = r, amount = t,
            quantity = if (qp) q else null, unit = if (qp) unit else null,
            unitPrice = if (qp) Money.parse(unitPrice) else null, date = date,
        )
        launchOnce { repo.saveIncome(i); done() }
    }

    fun delete(done: () -> Unit) = viewModelScope.launch { id?.let { repo.deleteIncome(it) }; done() }
}

@Composable
fun IncomeEditScreen(seasonId: String, id: String?, nav: Navigator) {
    val vm = appViewModel { IncomeEditViewModel(it, seasonId, id) }
    FormScaffold(
        title = if (id == null) "Gelir ekle" else "Geliri düzenle",
        onBack = nav::back,
        onDelete = if (id != null) ({ vm.delete(nav::back) }) else null,
    ) {
        TextInput(vm.description, { vm.description = it }, "Açıklama (ör. Buğday satışı – TMO)")
        Dropdown("Parayı kim aldı?", vm.people, vm.people.firstOrNull { it.id == vm.receiverId }, { it.name },
            { vm.receiverId = it.id }, isError = vm.showErrors && vm.receiverId == null)
        Text(
            "Satış parasını kim teslim aldıysa onu seçin; ortağın payı hesaplaşmada otomatik çıkar.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            InputMode.entries.forEachIndexed { i, m ->
                SegmentedButton(selected = vm.mode == m, onClick = { vm.mode = m },
                    shape = SegmentedButtonDefaults.itemShape(i, InputMode.entries.size)) { Text(m.label) }
            }
        }
        if (vm.mode == InputMode.QTY_PRICE) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField(vm.quantity, { vm.quantity = it }, "Miktar", Modifier.weight(1.4f), suffix = vm.unit,
                    isError = vm.showErrors && vm.q == null)
                Dropdown("Birim", UNITS, vm.unit, { it }, { vm.unit = it }, Modifier.weight(1f))
            }
            NumberField(vm.unitPrice, { vm.unitPrice = it }, "Birim fiyat", suffix = "₺ / ${vm.unit}",
                isError = vm.showErrors && Money.parse(vm.unitPrice) == null)
        } else {
            NumberField(vm.amount, { vm.amount = it }, "Tutar", suffix = "₺", isError = vm.showErrors && Money.parse(vm.amount) == null)
        }
        SectionCard {
            val t = vm.total
            KeyValueRow("Toplam gelir", t?.let { money(it) } ?: "—", emphasize = true)
            if (t != null && vm.area > 0) KeyValueRow("Dönüm başı", money(Money.perDonum(t, vm.area)))
            val q = vm.q
            if (q != null && vm.area > 0 && vm.mode == InputMode.QTY_PRICE) KeyValueRow("Verim", "${Numbers.format(q / vm.area)} ${vm.unit} / dönüm")
        }
        DateField("Tarih", vm.date) { vm.date = it }
        Button(onClick = { vm.save(nav::back) }, modifier = Modifier.fillMaxWidth()) { Text("Kaydet") }
    }
}

// ======================= ORTAKLAR ARASI ÖDEME =======================

class PaymentEditViewModel(private val repo: TarimRepository, private val route: PaymentEditRoute) : FormViewModel() {
    var fromId by mutableStateOf(route.fromId)
    var toId by mutableStateOf(route.toId)
    var amount by mutableStateOf(route.amount?.let { Money.formatPlain(it) } ?: "")
    var date by mutableStateOf(today())
    var note by mutableStateOf("")
    var showErrors by mutableStateOf(false)
    var people by mutableStateOf<List<PersonEntity>>(emptyList())
    private var existing: PaymentEntity? = null

    init {
        viewModelScope.launch {
            val p = route.id?.let { repo.payment(it) }
            people = participants(repo, route.seasonId, listOf(p?.fromId, p?.toId, route.fromId, route.toId))
            if (p != null) {
                existing = p; fromId = p.fromId; toId = p.toId; amount = Money.formatPlain(p.amount); date = p.date; note = p.note
            }
        }
    }

    fun save(done: () -> Unit) {
        showErrors = true
        val f = fromId ?: return
        val t = toId ?: return
        if (f == t) return
        val a = Money.parse(amount)?.takeIf { it > 0 } ?: return
        val p = (existing ?: PaymentEntity(seasonId = route.seasonId, fromId = f, toId = t, amount = a, date = date))
            .copy(fromId = f, toId = t, amount = a, date = date, note = note.trim())
        launchOnce { repo.savePayment(p); done() }
    }

    fun delete(done: () -> Unit) = viewModelScope.launch { route.id?.let { repo.deletePayment(it) }; done() }
}

@Composable
fun PaymentEditScreen(route: PaymentEditRoute, nav: Navigator) {
    val vm = appViewModel { PaymentEditViewModel(it, route) }
    FormScaffold(
        title = if (route.id == null) "Ortaklar arası ödeme" else "Ödemeyi düzenle",
        onBack = nav::back,
        onDelete = if (route.id != null) ({ vm.delete(nav::back) }) else null,
    ) {
        Dropdown("Ödeyen", vm.people, vm.people.firstOrNull { it.id == vm.fromId }, { it.name }, { vm.fromId = it.id },
            isError = vm.showErrors && vm.fromId == null)
        Dropdown("Alan", vm.people, vm.people.firstOrNull { it.id == vm.toId }, { it.name }, { vm.toId = it.id },
            isError = vm.showErrors && (vm.toId == null || vm.toId == vm.fromId))
        if (vm.fromId != null && vm.fromId == vm.toId) {
            Text("Ödeyen ve alan aynı kişi olamaz.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        NumberField(vm.amount, { vm.amount = it }, "Tutar", suffix = "₺",
            isError = vm.showErrors && Money.parse(vm.amount)?.takeIf { it > 0 } == null)
        DateField("Tarih", vm.date) { vm.date = it }
        TextInput(vm.note, { vm.note = it }, "Not (ör. elden, havale)")
        Button(onClick = { vm.save(nav::back) }, modifier = Modifier.fillMaxWidth()) { Text("Kaydet") }
    }
}
