package com.baptiste.monedt

import android.graphics.Color as AColor
import android.os.Bundle
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

enum class Screen { Planning, Groups, Rooms, FreeRoom, Profs, Settings }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(AColor.TRANSPARENT))
        Prefs.init(this)
        Ade.init(this)
        setContent { AppTheme { App() } }
    }
}

@Composable
fun App() {
    val ok by Ade.loggedIn.collectAsState()
    val ctx = LocalContext.current
    val bg = remember(Prefs.bgVersion) {
        bgFile(ctx).takeIf { it.exists() }?.let { android.graphics.BitmapFactory.decodeFile(it.path) }
    }
    Box(Modifier.fillMaxSize()) {
        // La WebView sert à se connecter à ADE puis, cachée, à interroger son API avec la session de l'utilisateur.
        AndroidView(
            factory = {
                (Ade.web.parent as? ViewGroup)?.removeView(Ade.web)
                Ade.web
            },
            modifier = if (ok) Modifier.size(1.dp) else Modifier.fillMaxSize().systemBarsPadding(),
        )
        if (ok) {
            Box(Modifier.fillMaxSize()) {
                if (bg != null) Image(bg.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                Surface(
                    Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background.copy(alpha = if (bg != null) Prefs.veil else 1f),
                ) { Root() }
            }
        }
    }
}

@Composable
fun Root() {
    var screen by remember { mutableStateOf(Screen.Planning) }
    var room by remember { mutableStateOf<Ade.Leaf?>(null) }
    var prof by remember { mutableStateOf<String?>(null) }
    val mine = remember(Prefs.groups) {
        PlanState { mon -> Ade.events(Prefs.groups.map { it.first }, mon, mon.plusDays(6)).merged() }
    }
    val back = { screen = Screen.Planning }
    val isSection = screen in listOf(Screen.Planning, Screen.Rooms, Screen.FreeRoom, Screen.Profs)

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            when (screen) {
                Screen.Planning ->
                    if (Prefs.groups.isEmpty()) GroupsScreen(first = true, onDone = {})
                    else PlanningView(mine, null, "Changer de planning", { screen = Screen.Groups }) { screen = it }
                Screen.Groups -> { BackHandler(onBack = back); GroupsScreen(first = false, onDone = back) }
                Screen.Rooms -> {
                    val r = room
                    if (r == null) RoomsScreen { room = it }
                    else {
                        BackHandler { room = null }
                        val st = remember(r.id) { PlanState { mon -> Ade.events(listOf(r.id), mon, mon.plusDays(6)).merged() } }
                        PlanningView(st, r.name, "Changer de salle", { room = null }) { screen = it }
                    }
                }
                Screen.FreeRoom -> FreeRoomScreen()
                Screen.Profs -> {
                    val p = prof
                    if (p == null) ProfsScreen { prof = it }
                    else {
                        BackHandler { prof = null }
                        val st = remember(p) { PlanState { mon -> InfoData.week(mon).filter { p in it.profs }.merged() } }
                        PlanningView(st, p, "Changer de professeur", { prof = null }) { screen = it }
                    }
                }
                Screen.Settings -> SettingsScreen(back)
            }
        }
        if (isSection) NavigationBar {
            listOf(
                Triple(Screen.Planning, "Mon EDT", Icons.Default.DateRange),
                Triple(Screen.Rooms, "Salles", Icons.Default.Home),
                Triple(Screen.FreeRoom, "Salle info", Icons.Default.Search),
                Triple(Screen.Profs, "Profs", Icons.Default.Person),
            ).forEach { (s, label, icon) ->
                NavigationBarItem(selected = screen == s, onClick = { screen = s }, icon = { Icon(icon, label) }, label = { Text(label) })
            }
        }
    }
}
