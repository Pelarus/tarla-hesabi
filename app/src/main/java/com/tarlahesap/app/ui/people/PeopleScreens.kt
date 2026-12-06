package com.tarlahesap.app.ui.people

import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Person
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import com.tarlahesap.app.data.PersonEntity
import com.tarlahesap.app.data.TarimRepository
import com.tarlahesap.app.ui.Navigator
import com.tarlahesap.app.ui.PersonEditRoute
import com.tarlahesap.app.ui.common.EmptyState
import com.tarlahesap.app.ui.common.FormScaffold
import com.tarlahesap.app.ui.common.FormViewModel
import com.tarlahesap.app.ui.common.InfoDialog
import com.tarlahesap.app.ui.common.TextInput
import com.tarlahesap.app.ui.common.appViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonListScreen(nav: Navigator) {
    val vm = appViewModel { PersonListViewModel(it) }
    val people by vm.people.collectAsStateWithLifecycle(emptyList())
    Scaffold(
        topBar = { TopAppBar(title = { Text("Kişiler / Ortaklar") }) },
        floatingActionButton = {
            FloatingActionButton(onClick = { nav.go(PersonEditRoute()) }) { Icon(Icons.Default.Add, "Kişi ekle") }
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().consumeWindowInsets(padding),
            contentPadding = padding,
        ) {
            items(people, key = { it.id }) { p ->
                ListItem(
                    headlineContent = { Text(if (p.isSelf) "${p.name} (siz)" else p.name) },
                    supportingContent = p.phone.takeIf { it.isNotBlank() }?.let { { Text(it) } },
                    leadingContent = { Icon(Icons.Default.Person, null) },
                    modifier = Modifier.fillMaxWidth().clickable { nav.go(PersonEditRoute(p.id)) },
                )
                HorizontalDivider()
            }
            if (people.size <= 1) item {
                EmptyState(
                    "Ortak ekleyin",
                    "Tarlayı birlikte işlediğiniz ortakları, toprak sahibini ya da işçiyi buraya ekleyin. " +
                        "Tek başınıza çalışıyorsanız ortak eklemeniz gerekmez.",
                )
            }
        }
    }
}

class PersonListViewModel(repo: TarimRepository) : ViewModel() {
    val people = repo.people()
}

class PersonEditViewModel(private val repo: TarimRepository, private val id: String?) : FormViewModel() {
    var name by mutableStateOf("")
    var phone by mutableStateOf("")
    var showErrors by mutableStateOf(false)
    var message by mutableStateOf<String?>(null)
    private var existing: PersonEntity? = null

    init {
        if (id != null) viewModelScope.launch {
            repo.person(id)?.let { existing = it; name = it.name; phone = it.phone }
        }
    }

    fun save(done: () -> Unit) {
        showErrors = true
        if (name.isBlank()) return
        launchOnce {
            repo.savePerson(
                existing?.copy(name = name.trim(), phone = phone.trim())
                    ?: PersonEntity(name = name.trim(), phone = phone.trim())
            )
            done()
        }
    }

    fun delete(done: () -> Unit) = launchChecked {
        if (id == null || repo.deletePerson(id)) {
            done()
            true
        } else {
            message = "Bu kişi bir sezonda ortak olarak kayıtlı (ya da sizsiniz), bu yüzden silinemez."
            false
        }
    }
}

@Composable
fun PersonEditScreen(id: String?, nav: Navigator) {
    val vm = appViewModel { PersonEditViewModel(it, id) }
    FormScaffold(
        title = if (id == null) "Yeni kişi" else "Kişiyi düzenle",
        onBack = nav::back,
        onDelete = if (id != null) ({ vm.delete(nav::back) }) else null,
    ) {
        TextInput(vm.name, { vm.name = it }, "Ad soyad", isError = vm.showErrors && vm.name.isBlank())
        TextInput(vm.phone, { vm.phone = it }, "Telefon (isteğe bağlı)")
        Button(onClick = { vm.save(nav::back) }, modifier = Modifier.fillMaxWidth()) { Text("Kaydet") }
    }
    vm.message?.let { InfoDialog(it) { vm.message = null } }
}
