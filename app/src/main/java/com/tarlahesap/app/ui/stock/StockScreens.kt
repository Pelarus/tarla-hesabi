package com.tarlahesap.app.ui.stock

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.tarlahesap.app.data.PersonEntity
import com.tarlahesap.app.data.StockItemEntity
import com.tarlahesap.app.data.StockPurchaseEntity
import com.tarlahesap.app.data.TarimRepository
import com.tarlahesap.app.domain.ExpenseCategory
import com.tarlahesap.app.domain.Money
import com.tarlahesap.app.domain.Numbers
import com.tarlahesap.app.ui.Navigator
import com.tarlahesap.app.ui.PurchaseEditRoute
import com.tarlahesap.app.ui.SeasonDetailRoute
import com.tarlahesap.app.ui.StockItemEditRoute
import com.tarlahesap.app.ui.StockItemRoute
import com.tarlahesap.app.ui.common.DateField
import com.tarlahesap.app.ui.common.Dropdown
import com.tarlahesap.app.ui.common.EmptyState
import com.tarlahesap.app.ui.common.FormScaffold
import com.tarlahesap.app.ui.common.FormViewModel
import com.tarlahesap.app.ui.common.InfoDialog
import com.tarlahesap.app.ui.common.AppFab
import com.tarlahesap.app.ui.common.KeyValueRow
import com.tarlahesap.app.ui.common.NumberField
import com.tarlahesap.app.ui.common.SectionCard
import com.tarlahesap.app.ui.common.TextInput
import com.tarlahesap.app.ui.common.appViewModel
import com.tarlahesap.app.ui.common.formatDate
import com.tarlahesap.app.ui.common.money
import com.tarlahesap.app.ui.common.today
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

val UNITS = listOf("kg", "çuval", "ton", "lt", "adet", "paket", "kutu")

fun qty(v: Double, unit: String) = "${Numbers.format(v)} $unit"

// ---------------- Stok listesi ----------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StockListScreen(nav: Navigator) {
    val vm = appViewModel { StockListViewModel(it) }
    val rows by vm.rows.collectAsStateWithLifecycle(emptyList())
    val people by vm.people.collectAsStateWithLifecycle(emptyList())
    val names = remember(people) { people.associate { it.id to it.name } }
    Scaffold(
        topBar = { TopAppBar(title = { Text("Stok / Depo") }) },
        floatingActionButton = {
            FloatingActionButton(onClick = { nav.go(StockItemEditRoute()) }) { Icon(Icons.Default.Add, "Malzeme ekle") }
        },
    ) { padding ->
        if (rows.isEmpty()) {
            EmptyState(
                "Depo boş",
                "Elinizdeki gübre, tohum, ilaç gibi malzemeleri ekleyin. Sezonda kullandığınızda " +
                    "masraf olarak yazılır ve ortağınızla hesapta sizin katkınız sayılır.",
                padding,
            )
        } else {
            LazyColumn(Modifier.fillMaxSize().consumeWindowInsets(padding), contentPadding = padding) {
                items(rows, key = { it.item.id }) { r ->
                    ListItem(
                        headlineContent = { Text(r.item.name) },
                        overlineContent = { Text("${r.item.category.label} · ${names[r.item.ownerId] ?: "?"}") },
                        supportingContent = {
                            Text("Ort. alış: ${money(r.level.avgUnitPrice)} / ${r.item.unit}")
                        },
                        trailingContent = {
                            Text(
                                qty(r.level.onHand, r.item.unit),
                                style = MaterialTheme.typography.titleMedium,
                                color = if (r.level.onHand < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                            )
                        },
                        modifier = Modifier.fillMaxWidth().clickable { nav.go(StockItemRoute(r.item.id)) },
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}

class StockListViewModel(repo: TarimRepository) : ViewModel() {
    val rows = repo.stockRows()
    val people = repo.people()
}

// ---------------- Malzeme detayı ----------------

data class UsageRow(val expenseId: String, val seasonId: String, val date: Long, val quantity: Double, val unitPrice: Long?, val amount: Long, val description: String)

data class StockItemUi(
    val row: com.tarlahesap.app.data.StockRow?,
    val ownerName: String,
    val purchases: List<StockPurchaseEntity>,
    val usages: List<UsageRow>,
)

class StockItemViewModel(repo: TarimRepository, id: String) : ViewModel() {
    val ui = combine(repo.stockRows(), repo.purchases(), repo.allExpenses(), repo.people()) { rows, ps, exps, people ->
        val row = rows.firstOrNull { it.item.id == id }
        StockItemUi(
            row = row,
            ownerName = people.firstOrNull { it.id == row?.item?.ownerId }?.name ?: "",
            purchases = ps.filter { it.itemId == id },
            usages = exps.filter { it.stockItemId == id }.map {
                UsageRow(it.id, it.seasonId, it.date, it.quantity ?: 0.0, it.unitPrice, it.amount, it.description)
            },
        )
    }.distinctUntilChanged()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StockItemScreen(id: String, nav: Navigator) {
    val vm = appViewModel { StockItemViewModel(it, id) }
    val ui by vm.ui.collectAsStateWithLifecycle(null)
    val row = ui?.row
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(row?.item?.name ?: "") },
                navigationIcon = { IconButton(onClick = nav::back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri") } },
                actions = { IconButton(onClick = { nav.go(StockItemEditRoute(id)) }) { Icon(Icons.Default.Edit, "Düzenle") } },
            )
        },
        floatingActionButton = {
            AppFab("Stok girişi") { nav.go(PurchaseEditRoute(id)) }
        },
    ) { padding ->
        val u = ui ?: return@Scaffold
        val r = row ?: return@Scaffold
        val unit = r.item.unit
        LazyColumn(
            Modifier.fillMaxSize().consumeWindowInsets(padding),
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp,
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 88.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                SectionCard("Durum") {
                    KeyValueRow("Sahibi", u.ownerName)
                    KeyValueRow("Giren", qty(r.level.purchased, unit))
                    KeyValueRow("Kullanılan", qty(r.level.used, unit))
                    KeyValueRow("Eldeki", qty(r.level.onHand, unit), emphasize = true)
                    KeyValueRow("Ortalama alış fiyatı", "${money(r.level.avgUnitPrice)} / $unit")
                    KeyValueRow("Eldekinin değeri", money(r.level.onHandValue))
                }
            }
            item { Text("Stok girişleri", style = MaterialTheme.typography.titleMedium) }
            if (u.purchases.isEmpty()) item { Text("Henüz giriş yok.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            items(u.purchases, key = { "p" + it.id }) { p ->
                ListItem(
                    headlineContent = { Text(qty(p.quantity, unit)) },
                    supportingContent = { Text("${formatDate(p.date)} · ${money(p.unitPrice)} / $unit" + if (p.note.isNotBlank()) " · ${p.note}" else "") },
                    trailingContent = { Text(money(Money.times(p.quantity, p.unitPrice))) },
                    modifier = Modifier.clickable { nav.go(PurchaseEditRoute(id, p.id)) },
                )
            }
            item { Text("Sezonlarda kullanım", style = MaterialTheme.typography.titleMedium) }
            if (u.usages.isEmpty()) item {
                Text("Bu malzeme henüz bir sezonda kullanılmadı. Sezon ekranından \"Masraf ekle → Stoktan\" ile kullanabilirsiniz.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(u.usages, key = { "u" + it.expenseId }) { us ->
                ListItem(
                    headlineContent = { Text(qty(us.quantity, unit)) },
                    supportingContent = { Text("${formatDate(us.date)} · ${us.unitPrice?.let { money(it) } ?: "-"} / $unit · ${us.description}") },
                    trailingContent = { Text(money(us.amount)) },
                    modifier = Modifier.clickable { nav.go(SeasonDetailRoute(us.seasonId)) },
                )
            }
        }
    }
}

// ---------------- Malzeme ekle / düzenle ----------------

class StockItemEditViewModel(private val repo: TarimRepository, private val id: String?) : FormViewModel() {
    var name by mutableStateOf("")
    var category by mutableStateOf(ExpenseCategory.GUBRE)
    var unit by mutableStateOf("kg")
    var ownerId by mutableStateOf<String?>(null)
    var initialQty by mutableStateOf("")
    var initialPrice by mutableStateOf("")
    var showErrors by mutableStateOf(false)
    var message by mutableStateOf<String?>(null)
    val people = repo.people()
    private var existing: StockItemEntity? = null

    init {
        viewModelScope.launch {
            if (id != null) repo.stockItem(id)?.let {
                existing = it; name = it.name; category = it.category; unit = it.unit; ownerId = it.ownerId
            } else ownerId = repo.ensureSelf().id
        }
    }

    fun save(done: () -> Unit) {
        showErrors = true
        val owner = ownerId ?: return
        if (name.isBlank() || unit.isBlank()) return
        val q = Numbers.parse(initialQty)
        val p = Money.parse(initialPrice)?.takeIf { it >= 0L }
        if (id == null && initialQty.isNotBlank() && (q == null || q <= 0 || p == null)) return
        launchOnce {
            val item = (existing ?: StockItemEntity(name = "", category = category, unit = unit, ownerId = owner))
                .copy(name = name.trim(), category = category, unit = unit.trim(), ownerId = owner)
            repo.saveStockItem(item)
            if (id == null && q != null && q > 0 && p != null) {
                repo.savePurchase(StockPurchaseEntity(itemId = item.id, quantity = q, unitPrice = p, date = today(), note = "Elde olan"))
            }
            done()
        }
    }

    fun delete(done: () -> Unit) = launchChecked {
        if (id == null || repo.deleteStockItem(id)) {
            done()
            true
        } else {
            message = "Bu malzeme sezon masraflarında kullanılmış. Önce o masrafları silin."
            false
        }
    }
}

@Composable
fun StockItemEditScreen(id: String?, nav: Navigator) {
    val vm = appViewModel { StockItemEditViewModel(it, id) }
    val people by vm.people.collectAsStateWithLifecycle(emptyList<PersonEntity>())
    FormScaffold(
        title = if (id == null) "Yeni malzeme" else "Malzemeyi düzenle",
        onBack = nav::back,
        onDelete = if (id != null) ({ vm.delete { nav.back(); nav.back() } }) else null,
    ) {
        TextInput(vm.name, { vm.name = it }, "Malzeme adı (ör. DAP gübresi)", isError = vm.showErrors && vm.name.isBlank())
        Dropdown("Tür", ExpenseCategory.entries, vm.category, { it.label }, { vm.category = it })
        Dropdown("Birim", UNITS, vm.unit, { it }, { vm.unit = it })
        Dropdown("Kimin deposunda?", people, people.firstOrNull { it.id == vm.ownerId }, { it.name }, { vm.ownerId = it.id })
        if (id == null) {
            Text("Elinizde şu an olan miktar (isteğe bağlı)", style = MaterialTheme.typography.titleSmall)
            NumberField(vm.initialQty, { vm.initialQty = it }, "Miktar", suffix = vm.unit)
            NumberField(
                vm.initialPrice, { vm.initialPrice = it }, "Birim alış fiyatı", suffix = "₺ / ${vm.unit}",
                isError = vm.showErrors && vm.initialQty.isNotBlank() && Money.parse(vm.initialPrice) == null,
                supportingText = "Ortağa hesap yaparken varsayılan olarak bu fiyat kullanılır",
            )
        }
        Button(onClick = { vm.save(nav::back) }, modifier = Modifier.fillMaxWidth()) { Text("Kaydet") }
    }
    vm.message?.let { InfoDialog(it) { vm.message = null } }
}

// ---------------- Stok girişi ----------------

class PurchaseEditViewModel(private val repo: TarimRepository, private val itemId: String, private val id: String?) : FormViewModel() {
    var quantity by mutableStateOf("")
    var unitPrice by mutableStateOf("")
    var date by mutableStateOf(today())
    var note by mutableStateOf("")
    var unit by mutableStateOf("")
    var showErrors by mutableStateOf(false)
    private var existing: StockPurchaseEntity? = null

    init {
        viewModelScope.launch {
            unit = repo.stockItem(itemId)?.unit ?: ""
            if (id != null) repo.purchase(id)?.let {
                existing = it; quantity = Numbers.format(it.quantity, 4)
                unitPrice = Money.formatPlain(it.unitPrice); date = it.date; note = it.note
            }
        }
    }

    val q get() = Numbers.parse(quantity)?.takeIf { it > 0 }
    val p get() = Money.parse(unitPrice)?.takeIf { it >= 0L }

    fun save(done: () -> Unit) {
        showErrors = true
        val qv = q ?: return
        val pv = p ?: return
        launchOnce {
            val base = existing ?: StockPurchaseEntity(itemId = itemId, quantity = 0.0, unitPrice = 0, date = date)
            repo.savePurchase(base.copy(quantity = qv, unitPrice = pv, date = date, note = note.trim()))
            done()
        }
    }

    fun delete(done: () -> Unit) = launchOnce { id?.let { repo.deletePurchase(it) }; done() }
}

@Composable
fun PurchaseEditScreen(itemId: String, id: String?, nav: Navigator) {
    val vm = appViewModel { PurchaseEditViewModel(it, itemId, id) }
    FormScaffold(
        title = if (id == null) "Stok girişi" else "Stok girişini düzenle",
        onBack = nav::back,
        onDelete = if (id != null) ({ vm.delete(nav::back) }) else null,
    ) {
        Text(
            "Stok alımı sezon masrafı sayılmaz. Malzeme bir sezonda kullanıldığında masraf olarak yazılır.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        NumberField(vm.quantity, { vm.quantity = it }, "Miktar", suffix = vm.unit, isError = vm.showErrors && vm.q == null)
        NumberField(vm.unitPrice, { vm.unitPrice = it }, "Birim fiyat", suffix = "₺ / ${vm.unit}", isError = vm.showErrors && vm.p == null)
        val q = vm.q
        val p = vm.p
        if (q != null && p != null) KeyValueRow("Toplam", money(Money.times(q, p)), emphasize = true)
        DateField("Tarih", vm.date) { vm.date = it }
        TextInput(vm.note, { vm.note = it }, "Not (ör. bayi adı)")
        Button(onClick = { vm.save(nav::back) }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) { Text("Kaydet") }
    }
}
