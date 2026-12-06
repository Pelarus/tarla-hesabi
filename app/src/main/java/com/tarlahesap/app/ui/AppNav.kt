package com.tarlahesap.app.ui

import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Agriculture
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.tarlahesap.app.ui.fields.FieldEditScreen
import com.tarlahesap.app.ui.fields.FieldListScreen
import com.tarlahesap.app.ui.people.PersonEditScreen
import com.tarlahesap.app.ui.people.PersonListScreen
import com.tarlahesap.app.ui.season.ExpenseEditScreen
import com.tarlahesap.app.ui.season.IncomeEditScreen
import com.tarlahesap.app.ui.season.PaymentEditScreen
import com.tarlahesap.app.ui.season.SeasonDetailScreen
import com.tarlahesap.app.ui.season.SeasonEditScreen
import com.tarlahesap.app.ui.season.SeasonListScreen
import com.tarlahesap.app.ui.stock.PurchaseEditScreen
import com.tarlahesap.app.ui.stock.StockItemEditScreen
import com.tarlahesap.app.ui.stock.StockItemScreen
import com.tarlahesap.app.ui.stock.StockListScreen
import kotlinx.serialization.Serializable

// ---- Rotalar (Navigation 3 NavKey) ----
@Serializable data object SeasonsTab : NavKey
@Serializable data object StockTab : NavKey
@Serializable data object FieldsTab : NavKey
@Serializable data object PeopleTab : NavKey

@Serializable data class SeasonDetailRoute(val id: String) : NavKey
@Serializable data class SeasonEditRoute(val id: String? = null) : NavKey
@Serializable data class ExpenseEditRoute(val seasonId: String, val id: String? = null) : NavKey
@Serializable data class IncomeEditRoute(val seasonId: String, val id: String? = null) : NavKey
@Serializable data class PaymentEditRoute(
    val seasonId: String,
    val id: String? = null,
    val fromId: String? = null,
    val toId: String? = null,
    val amount: Long? = null,
) : NavKey
@Serializable data class StockItemRoute(val id: String) : NavKey
@Serializable data class StockItemEditRoute(val id: String? = null) : NavKey
@Serializable data class PurchaseEditRoute(val itemId: String, val id: String? = null) : NavKey
@Serializable data class FieldEditRoute(val id: String? = null) : NavKey
@Serializable data class PersonEditRoute(val id: String? = null) : NavKey

private data class Tab(val key: NavKey, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab(SeasonsTab, "Sezonlar", Icons.Default.Agriculture),
    Tab(StockTab, "Stok", Icons.Default.Inventory2),
    Tab(FieldsTab, "Tarlalar", Icons.Default.Landscape),
    Tab(PeopleTab, "Kişiler", Icons.Default.Group),
)

class Navigator(val backStack: NavBackStack<NavKey>) {
    fun go(key: NavKey) { backStack.add(key) }
    fun back() { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) }
    fun switchTab(key: NavKey) {
        backStack.clear()
        backStack.add(key)
    }
    /** Formu kapatıp yerine başka bir ekran açar (ör. yeni sezon → sezon detayı). */
    fun replace(key: NavKey) {
        back()
        go(key)
    }
}

@Composable
fun TarlaHesapNav() {
    val backStack = rememberNavBackStack(SeasonsTab)
    val nav = remember(backStack) { Navigator(backStack) }
    val current = backStack.lastOrNull()
    val showBar = tabs.any { it.key == current }
    val provider = remember(nav) {
        entryProvider<NavKey> {
            entry<SeasonsTab> { SeasonListScreen(nav) }
            entry<StockTab> { StockListScreen(nav) }
            entry<FieldsTab> { FieldListScreen(nav) }
            entry<PeopleTab> { PersonListScreen(nav) }
            entry<SeasonDetailRoute> { SeasonDetailScreen(it.id, nav) }
            entry<SeasonEditRoute> { SeasonEditScreen(it.id, nav) }
            entry<ExpenseEditRoute> { ExpenseEditScreen(it.seasonId, it.id, nav) }
            entry<IncomeEditRoute> { IncomeEditScreen(it.seasonId, it.id, nav) }
            entry<PaymentEditRoute> { PaymentEditScreen(it, nav) }
            entry<StockItemRoute> { StockItemScreen(it.id, nav) }
            entry<StockItemEditRoute> { StockItemEditScreen(it.id, nav) }
            entry<PurchaseEditRoute> { PurchaseEditScreen(it.itemId, it.id, nav) }
            entry<FieldEditRoute> { FieldEditScreen(it.id, nav) }
            entry<PersonEditRoute> { PersonEditScreen(it.id, nav) }
        }
    }

    Scaffold(
        bottomBar = {
            if (showBar) BottomBar(current) { nav.switchTab(it) }
        },
    ) { inner ->
        NavDisplay(
            backStack = backStack,
            onBack = { nav.back() },
            modifier = Modifier.fillMaxSize().padding(inner).consumeWindowInsets(inner),
            entryDecorators = listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                rememberViewModelStoreNavEntryDecorator(),
            ),
            entryProvider = provider,
        )
    }
}

@Composable
private fun BottomBar(current: NavKey?, onSelect: (NavKey) -> Unit) {
    NavigationBar {
        tabs.forEach { t ->
            NavigationBarItem(
                selected = current == t.key,
                onClick = { if (current != t.key) onSelect(t.key) },
                icon = { Icon(t.icon, null) },
                label = { Text(t.label) },
            )
        }
    }
}
