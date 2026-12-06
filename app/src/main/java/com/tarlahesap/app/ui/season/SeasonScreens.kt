package com.tarlahesap.app.ui.season

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.tarlahesap.app.data.FieldEntity
import com.tarlahesap.app.data.PersonEntity
import com.tarlahesap.app.data.SeasonEntity
import com.tarlahesap.app.data.SeasonShareEntity
import com.tarlahesap.app.data.TarimRepository
import com.tarlahesap.app.domain.FULL_BP
import com.tarlahesap.app.domain.Numbers
import com.tarlahesap.app.domain.SeasonCalculator
import com.tarlahesap.app.domain.ShareInput
import com.tarlahesap.app.ui.FieldEditRoute
import com.tarlahesap.app.ui.Navigator
import com.tarlahesap.app.ui.PersonEditRoute
import com.tarlahesap.app.ui.SeasonDetailRoute
import com.tarlahesap.app.ui.SeasonEditRoute
import com.tarlahesap.app.ui.SeasonsTab
import com.tarlahesap.app.ui.common.Dropdown
import com.tarlahesap.app.ui.common.EmptyState
import com.tarlahesap.app.ui.common.FormScaffold
import com.tarlahesap.app.ui.common.FormViewModel
import com.tarlahesap.app.ui.common.AppFab
import com.tarlahesap.app.ui.common.KeyValueRow
import com.tarlahesap.app.ui.common.NumberField
import com.tarlahesap.app.ui.common.SectionCard
import com.tarlahesap.app.ui.common.TextInput
import com.tarlahesap.app.ui.common.appViewModel
import com.tarlahesap.app.ui.common.money
import com.tarlahesap.app.ui.common.signedColor
import kotlinx.coroutines.launch
import java.time.LocalDate

fun seasonTitle(field: FieldEntity?, s: SeasonEntity) = "${field?.name ?: "Tarla"} – ${s.crop} ${s.year}"

// ---------------- Sezon listesi ----------------

class SeasonListViewModel(repo: TarimRepository) : ViewModel() {
    val rows = repo.seasonRows()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SeasonListScreen(nav: Navigator) {
    val vm = appViewModel { SeasonListViewModel(it) }
    val rows by vm.rows.collectAsStateWithLifecycle(emptyList())
    Scaffold(
        topBar = { TopAppBar(title = { Text("Tarla Hesabı") }) },
        floatingActionButton = {
            AppFab("Yeni sezon") { nav.go(SeasonEditRoute()) }
        },
    ) { padding ->
        if (rows.isEmpty()) {
            EmptyState(
                "Hoş geldiniz",
                "1. Tarlalar sekmesinden tarlanızı ekleyin.\n" +
                    "2. Ortağınız varsa Kişiler sekmesinden ekleyin.\n" +
                    "3. \"Yeni sezon\" ile ekimi başlatıp masrafları girin.\n\n" +
                    "Dönüm başı maliyet, kâr ve ortaklar arası hesap otomatik çıkar.",
                padding,
            )
        } else {
            LazyColumn(
                Modifier.fillMaxSize().consumeWindowInsets(padding),
                contentPadding = PaddingValues(
                    start = 16.dp, end = 16.dp,
                    top = padding.calculateTopPadding() + 8.dp,
                    bottom = padding.calculateBottomPadding() + 88.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(rows, key = { it.season.id }) { row ->
                    val r = row.result
                    Card(onClick = { nav.go(SeasonDetailRoute(row.season.id)) }, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(seasonTitle(row.field, row.season), style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                if (row.season.closed) AssistChip(onClick = {}, label = { Text("Kapandı") })
                            }
                            Text("${Numbers.format(row.season.areaDonum)} dönüm", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            KeyValueRow("Masraf", "${money(r.totalExpense)}  (${money(r.expensePerDonum)}/dönüm)")
                            KeyValueRow("Gelir", money(r.totalIncome))
                            KeyValueRow("Net", money(r.net), emphasize = true, valueColor = signedColor(r.net))
                            if (r.transfers.isNotEmpty()) {
                                Text("Ortaklar arasında ${r.transfers.size} açık hesap var",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------- Sezon ekle / düzenle ----------------

class ShareRowState(personId: String, expense: String, income: String) {
    var personId by mutableStateOf(personId)
    var expense by mutableStateOf(expense)
    var income by mutableStateOf(income)
}

class SeasonEditViewModel(private val repo: TarimRepository, private val id: String?) : FormViewModel() {
    val fields = repo.fields()
    val people = repo.people()

    var fieldId by mutableStateOf<String?>(null)
    var crop by mutableStateOf("")
    var year by mutableStateOf(LocalDate.now().year.toString())
    var area by mutableStateOf("")
    var note by mutableStateOf("")
    var closed by mutableStateOf(false)
    var separateIncome by mutableStateOf(false)
    val shares = mutableStateListOf<ShareRowState>()
    var showErrors by mutableStateOf(false)
    private var existing: SeasonEntity? = null

    init {
        viewModelScope.launch {
            if (id != null) {
                repo.season(id)?.let {
                    existing = it; fieldId = it.fieldId; crop = it.crop; year = it.year.toString()
                    area = Numbers.format(it.areaDonum, 4); note = it.note; closed = it.closed
                }
                val ss = repo.shares(id)
                shares += ss.map { ShareRowState(it.personId, pct(it.expenseBp), pct(it.incomeBp)) }
                separateIncome = ss.any { it.expenseBp != it.incomeBp }
            } else {
                shares += ShareRowState(repo.ensureSelf().id, "100", "100")
            }
        }
    }

    private fun pct(bp: Int) = Numbers.format(bp / 100.0)

    fun onFieldSelected(f: FieldEntity) {
        fieldId = f.id
        if (area.isBlank() || existing == null) area = Numbers.format(f.areaDonum, 4)
    }

    fun addPartner(p: PersonEntity) {
        shares += ShareRowState(p.id, "0", "0")
        splitEqually()
    }

    fun remove(row: ShareRowState) { shares.remove(row) }

    fun splitEqually() {
        val n = shares.size
        if (n == 0) return
        val parts = SeasonCalculator.allocate(FULL_BP.toLong(), List(n) { 1 })
        shares.forEachIndexed { i, r -> r.expense = pct(parts[i].toInt()); r.income = pct(parts[i].toInt()) }
    }

    fun shareInputs(): List<ShareInput> = shares.map {
        val e = Numbers.parsePercent(it.expense) ?: -1
        ShareInput(it.personId, e, if (separateIncome) Numbers.parsePercent(it.income) ?: -1 else e)
    }

    val shareErrors get() = SeasonCalculator.validateShares(shareInputs())
    val areaValue get() = Numbers.parse(area)?.takeIf { it > 0 }
    val yearValue get() = year.toIntOrNull()?.takeIf { it in 1950..2200 }

    fun save(done: (String) -> Unit) {
        showErrors = true
        val f = fieldId ?: return
        val a = areaValue ?: return
        val y = yearValue ?: return
        if (crop.isBlank() || shareErrors.isNotEmpty()) return
        launchOnce {
            val s = (existing ?: SeasonEntity(fieldId = f, crop = "", year = y, areaDonum = a))
                .copy(fieldId = f, crop = crop.trim(), year = y, areaDonum = a, note = note.trim(), closed = closed)
            repo.saveSeason(s, shareInputs().map {
                SeasonShareEntity(seasonId = s.id, personId = it.personId, expenseBp = it.expenseBp, incomeBp = it.incomeBp)
            })
            done(s.id)
        }
    }

    fun delete(done: () -> Unit) = launchOnce { id?.let { repo.deleteSeason(it) }; done() }
}

val CROPS = listOf("Buğday", "Arpa", "Mısır", "Pamuk", "Ayçiçeği", "Şeker pancarı", "Nohut", "Mercimek", "Domates", "Patates")

@Composable
fun SeasonEditScreen(id: String?, nav: Navigator) {
    val vm = appViewModel { SeasonEditViewModel(it, id) }
    val fields by vm.fields.collectAsStateWithLifecycle(emptyList())
    val people by vm.people.collectAsStateWithLifecycle(emptyList())
    val names = remember(people) { people.associate { it.id to it.name } }

    FormScaffold(
        title = if (id == null) "Yeni sezon" else "Sezonu düzenle",
        onBack = nav::back,
        onDelete = if (id != null) ({ vm.delete { nav.switchTab(SeasonsTab) } }) else null,
    ) {
        if (fields.isEmpty()) {
            SectionCard {
                Text("Önce bir tarla eklemelisiniz.")
                Button(onClick = { nav.go(FieldEditRoute()) }) { Text("Tarla ekle") }
            }
        } else {
            Dropdown("Tarla", fields, fields.firstOrNull { it.id == vm.fieldId },
                { "${it.name} (${Numbers.format(it.areaDonum)} dönüm)" }, vm::onFieldSelected,
                isError = vm.showErrors && vm.fieldId == null)
            OutlinedButton(onClick = { nav.go(FieldEditRoute()) }) { Text("+ Yeni tarla") }
        }
        TextInput(vm.crop, { vm.crop = it }, "Ürün (ör. Buğday)", isError = vm.showErrors && vm.crop.isBlank())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            CROPS.forEach { c -> AssistChip(onClick = { vm.crop = c }, label = { Text(c) }) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField(vm.year, { vm.year = it.filter(Char::isDigit) }, "Yıl", Modifier.weight(1f),
                isError = vm.showErrors && vm.yearValue == null)
            NumberField(vm.area, { vm.area = it }, "Ekilen alan", Modifier.weight(1f), suffix = "dönüm",
                isError = vm.showErrors && vm.areaValue == null)
        }

        SectionCard("Ortaklık") {
            Text(
                "Tek başınıza çalışıyorsanız sadece siz %100 kalın. Ortak eklerseniz masraf ve gelir paylarını girin.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Gelir payı masraf payından farklı", Modifier.weight(1f))
                Switch(checked = vm.separateIncome, onCheckedChange = { vm.separateIncome = it })
            }
            if (vm.separateIncome) {
                Text(
                    "Örn. toprak sahibi masrafa katılmaz (%0) ama gelirden %30 alır.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            vm.shares.forEach { row ->
                HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(names[row.personId] ?: "?", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                    if (vm.shares.size > 1) IconButton(onClick = { vm.remove(row) }) { Icon(Icons.Default.Close, "Çıkar") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField(row.expense, { row.expense = it }, if (vm.separateIncome) "Masraf payı" else "Pay",
                        Modifier.weight(1f), suffix = "%")
                    if (vm.separateIncome) {
                        NumberField(row.income, { row.income = it }, "Gelir payı", Modifier.weight(1f), suffix = "%")
                    }
                }
            }
            val candidates = people.filter { p -> vm.shares.none { it.personId == p.id } }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (candidates.isNotEmpty()) {
                    Dropdown("Ortak ekle", candidates, null, { it.name }, vm::addPartner, Modifier.weight(1f))
                } else {
                    OutlinedButton(onClick = { nav.go(PersonEditRoute()) }, Modifier.weight(1f)) { Text("+ Yeni kişi") }
                }
                if (vm.shares.size > 1) OutlinedButton(onClick = vm::splitEqually) { Text("Eşit böl") }
            }
            val errs = vm.shareErrors
            if (errs.isNotEmpty() && (vm.showErrors || vm.shares.size > 1)) {
                errs.forEach { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        }

        TextInput(vm.note, { vm.note = it }, "Not (isteğe bağlı)")
        if (id != null) Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Sezon kapandı (hasat bitti, hesap görüldü)", Modifier.weight(1f))
            Switch(checked = vm.closed, onCheckedChange = { vm.closed = it })
        }
        Button(
            onClick = { vm.save { newId -> if (id == null) nav.replace(SeasonDetailRoute(newId)) else nav.back() } },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Kaydet") }
    }
}
