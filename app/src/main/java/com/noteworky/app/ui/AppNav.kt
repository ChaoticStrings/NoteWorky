package com.noteworky.app.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.automirrored.outlined.StickyNote2
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.noteworky.app.ui.buyagain.BuyAgainScreen
import com.noteworky.app.ui.home.HomeScreen
import com.noteworky.app.ui.item.ItemScreen
import com.noteworky.app.ui.note.NoteScreen
import com.noteworky.app.ui.stores.StoresScreen
import com.noteworky.app.ui.theme.NW

object Routes {
    const val HOME = "home"
    const val BUY_AGAIN = "buyagain"
    const val STORES = "stores"
    const val SETTINGS = "settings"
    fun note(id: String) = "note/$id"
    fun item(id: String) = "item/$id"
    fun buyAgainFor(noteId: String) = "buyagain?note=$noteId"
    fun prices(storeId: String? = null) = if (storeId == null) "prices" else "prices?store=$storeId"
}

@Composable
fun AppNav(openNote: String?, onOpened: () -> Unit) {
    val nav = rememberNavController()
    LaunchedEffect(openNote) {
        if (openNote != null) {
            nav.navigate(Routes.note(openNote)) { launchSingleTop = true }
            onOpened()
        }
    }
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route.orEmpty()
    val tab = when {
        route == Routes.HOME -> 0
        route.startsWith(Routes.BUY_AGAIN) -> 1
        route == Routes.STORES -> 2
        else -> -1
    }
    Scaffold(
        containerColor = NW.Ground,
        bottomBar = { if (tab >= 0) BottomBar(tab, nav) },
    ) { pad ->
        NavHost(nav, startDestination = Routes.HOME, modifier = Modifier.padding(bottom = if (tab >= 0) pad.calculateBottomPadding() else 0.dp)) {
            composable(Routes.HOME) {
                HomeScreen(onOpenNote = { nav.navigate(Routes.note(it)) }, onSettings = { nav.navigate(Routes.SETTINGS) })
            }
            composable(
                "note/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType }),
            ) { e ->
                NoteScreen(
                    noteId = e.arguments!!.getString("id")!!,
                    onBack = { nav.popBackStack() },
                    onOpenItem = { nav.navigate(Routes.item(it)) },
                    onBuyAgain = { nav.navigate(Routes.buyAgainFor(it)) },
                    onOpenNote = { nav.navigate(Routes.note(it)) { popUpTo(Routes.HOME) } },
                )
            }
            composable(
                "buyagain?note={note}",
                arguments = listOf(navArgument("note") { type = NavType.StringType; nullable = true; defaultValue = null }),
            ) { e ->
                BuyAgainScreen(
                    targetNoteId = e.arguments?.getString("note"),
                    onDone = { noteId -> nav.navigate(Routes.note(noteId)) { popUpTo(Routes.HOME) } },
                    onBack = if (e.arguments?.getString("note") != null) ({ nav.popBackStack() }) else null,
                )
            }
            composable("item/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) { e ->
                ItemScreen(itemId = e.arguments!!.getString("id")!!, onBack = { nav.popBackStack() })
            }
            composable(Routes.SETTINGS) { com.noteworky.app.ui.settings.SettingsScreen(onBack = { nav.popBackStack() }) }
            composable(Routes.STORES) {
                StoresScreen(onOpenItem = { nav.navigate(Routes.item(it)) }, onOpenNote = { nav.navigate(Routes.note(it)) }, onPrices = { nav.navigate(Routes.prices(it)) })
            }
            composable(
                "prices?store={store}",
                arguments = listOf(navArgument("store") { type = NavType.StringType; nullable = true; defaultValue = null }),
            ) { e ->
                com.noteworky.app.ui.prices.PricesScreen(startStore = e.arguments?.getString("store"), onBack = { nav.popBackStack() })
            }
        }
    }
}

@Composable
private fun BottomBar(selected: Int, nav: NavHostController) {
    NavigationBar(containerColor = NW.Card) {
        val colors = NavigationBarItemDefaults.colors(indicatorColor = NW.TealSoft, selectedIconColor = NW.TealInk, selectedTextColor = NW.TealInk)
        listOf(
            Triple("Notes", Icons.AutoMirrored.Outlined.StickyNote2, Routes.HOME),
            Triple("Buy again", Icons.Outlined.History, Routes.BUY_AGAIN),
            Triple("Stores", Icons.Outlined.Storefront, Routes.STORES),
        ).forEachIndexed { i, (label, icon, route) ->
            NavigationBarItem(
                selected = selected == i,
                onClick = {
                    if (selected != i) nav.navigate(route) {
                        popUpTo(Routes.HOME) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                icon = { Icon(icon, null) },
                label = { Text(label) },
                colors = colors,
            )
        }
    }
}
