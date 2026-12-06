package com.tarlahesap.app.ui.fields

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.tarlahesap.app.data.FieldEntity
import com.tarlahesap.app.data.TarimRepository
import com.tarlahesap.app.domain.Numbers
import com.tarlahesap.app.ui.FieldEditRoute
import com.tarlahesap.app.ui.Navigator
import com.tarlahesap.app.ui.common.EmptyState
import com.tarlahesap.app.ui.common.FormScaffold
import com.tarlahesap.app.ui.common.FormViewModel
import com.tarlahesap.app.ui.common.InfoDialog
import com.tarlahesap.app.ui.common.NumberField
import com.tarlahesap.app.ui.common.TextInput
import com.tarlahesap.app.ui.common.appViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FieldListScreen(nav: Navigator) {
    val vm = appViewModel { FieldListViewModel(it) }
    val fields by vm.fields.collectAsStateWithLifecycle(emptyList())
    Scaffold(
        topBar = { TopAppBar(title = { Text("Tarlalar") }) },
        floatingActionButton = {
            FloatingActionButton(onClick = { nav.go(FieldEditRoute()) }) { Icon(Icons.Default.Add, "Tarla ekle") }
        },
    ) { padding ->
        if (fields.isEmpty()) {
            EmptyState("Henüz tarla yok", "Tarlanızı adı ve dönüm bilgisiyle ekleyin.", padding)
        } else {
            LazyColumn(Modifier.fillMaxSize().consumeWindowInsets(padding), contentPadding = padding) {
                items(fields, key = { it.id }) { f ->
                    ListItem(
                        headlineContent = { Text(f.name) },
                        supportingContent = {
                            Text(listOf("${Numbers.format(f.areaDonum)} dönüm", f.location).filter { it.isNotBlank() }.joinToString(" · "))
                        },
                        leadingContent = { Icon(Icons.Default.Landscape, null) },
                        modifier = Modifier.fillMaxWidth().clickable { nav.go(FieldEditRoute(f.id)) },
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}

class FieldListViewModel(repo: TarimRepository) : ViewModel() {
    val fields = repo.fields()
}

class FieldEditViewModel(private val repo: TarimRepository, private val id: String?) : FormViewModel() {
    var name by mutableStateOf("")
    var area by mutableStateOf("")
    var location by mutableStateOf("")
    var note by mutableStateOf("")
    var showErrors by mutableStateOf(false)
    var message by mutableStateOf<String?>(null)
    private var existing: FieldEntity? = null

    init {
        if (id != null) viewModelScope.launch {
            repo.field(id)?.let {
                existing = it; name = it.name; area = Numbers.format(it.areaDonum, 4)
                location = it.location; note = it.note
            }
        }
    }

    val areaValue get() = Numbers.parse(area)?.takeIf { it > 0 }

    fun save(done: () -> Unit) {
        showErrors = true
        val a = areaValue ?: return
        if (name.isBlank()) return
        launchOnce {
            val base = existing ?: FieldEntity(name = "", areaDonum = 0.0)
            repo.saveField(base.copy(name = name.trim(), areaDonum = a, location = location.trim(), note = note.trim()))
            done()
        }
    }

    fun delete(done: () -> Unit) = launchChecked {
        if (id == null || repo.deleteField(id)) {
            done()
            true
        } else {
            message = "Bu tarlaya bağlı sezon var. Önce sezonları silin."
            false
        }
    }
}

@Composable
fun FieldEditScreen(id: String?, nav: Navigator) {
    val vm = appViewModel { FieldEditViewModel(it, id) }
    FormScaffold(
        title = if (id == null) "Yeni tarla" else "Tarlayı düzenle",
        onBack = nav::back,
        onDelete = if (id != null) ({ vm.delete(nav::back) }) else null,
    ) {
        TextInput(vm.name, { vm.name = it }, "Tarla adı (ör. Dere yanı)", isError = vm.showErrors && vm.name.isBlank())
        NumberField(vm.area, { vm.area = it }, "Alan", suffix = "dönüm",
            isError = vm.showErrors && vm.areaValue == null,
            supportingText = "1 dönüm = 1.000 m²")
        TextInput(vm.location, { vm.location = it }, "Konum / ada-parsel (isteğe bağlı)")
        TextInput(vm.note, { vm.note = it }, "Not (isteğe bağlı)")
        Button(onClick = { vm.save(nav::back) }, modifier = Modifier.fillMaxWidth()) { Text("Kaydet") }
    }
    vm.message?.let { InfoDialog(it) { vm.message = null } }
}
