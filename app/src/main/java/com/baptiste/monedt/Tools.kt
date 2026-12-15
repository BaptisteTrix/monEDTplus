package com.baptiste.monedt

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private val GREEN = Color(0xFF2E7D32)
private val RED = Color(0xFFC62828)

// ------------------------------------------------------------ Salles : libre / occupée

@Composable
fun RoomsScreen(onSelect: (Ade.Leaf) -> Unit) {
    val (rooms, err) = rememberLeaves("classroom")
    var group by remember { mutableStateOf<String?>(null) }
    var date by remember { mutableStateOf(LocalDate.now()) }
    var time by remember { mutableStateOf(LocalTime.now().withSecond(0).withNano(0)) }
    ScreenFrame("Salles", "Libre ou occupée à l'heure choisie") {
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            when {
                err != null -> ErrorText(err)
                rooms == null -> Loading()
                else -> {
                    val groups = rooms.map { it.group }.distinct().sorted()
                    val g = group ?: groups.firstOrNull { norm(it).contains("informatique") } ?: groups.firstOrNull()
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp)) {
                        groups.forEach { name ->
                            FilterChip(g == name, { group = name }, label = { Text(name.ifBlank { "Autres" }) },
                                modifier = Modifier.padding(end = 6.dp))
                        }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DateButton(date, Modifier.weight(1.5f)) { date = it }
                        TimeButton(time, Modifier.weight(1f)) { time = it }
                        TextButton(
                            { date = LocalDate.now(); time = LocalTime.now().withSecond(0).withNano(0) },
                            contentPadding = PaddingValues(horizontal = 6.dp),
                        ) { Text("Maintenant", maxLines = 1, softWrap = false) }
                    }
                    val list = rooms.filter { it.group == g }.sortedBy { it.name }
                    var evs by remember { mutableStateOf<List<Ade.Ev>?>(null) }
                    var e2 by remember { mutableStateOf<String?>(null) }
                    var retry by remember { mutableIntStateOf(0) }
                    LaunchedEffect(g, date, retry) {
                        evs = null; e2 = null
                        try { evs = Ade.events(list.map { it.id }, date, date) } catch (e: Exception) { e2 = e.message ?: "Erreur" }
                    }
                    val ev = evs
                    when {
                        e2 != null -> ErrorText(e2!!) { retry++ }
                        ev == null -> Loading()
                        else -> LazyColumn(Modifier.fillMaxSize()) {
                            items(list, key = { it.id }) { r ->
                                val mine = ev.filter { it.resId == r.id }
                                val busy = mine.firstOrNull { time >= it.start && time < it.end }
                                val next = mine.filter { it.start > time }.minByOrNull { it.start }
                                ListItem(
                                    headlineContent = { Text(r.name) },
                                    supportingContent = {
                                        Text(
                                            if (busy != null) "Occupée jusqu'à ${busy.end.format(hm)} — ${busy.name}"
                                            else if (next != null) "Libre jusqu'à ${next.start.format(hm)}"
                                            else "Libre toute la journée"
                                        )
                                    },
                                    trailingContent = {
                                        Text(if (busy != null) "OCCUPÉE" else "LIBRE", fontWeight = FontWeight.Bold,
                                            color = if (busy != null) RED else GREEN)
                                    },
                                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                    modifier = Modifier.clickable { onSelect(r) },
                                )
                                HorizontalDivider()
                            }
                        }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------ Salle informatique libre sur une plage

@Composable
fun FreeRoomScreen() {
    val (rooms, err) = rememberLeaves("classroom")
    var date by remember { mutableStateOf(LocalDate.now()) }
    var from by remember { mutableStateOf(LocalTime.now().plusHours(1).withMinute(0).withSecond(0).withNano(0)) }
    var to by remember { mutableStateOf(from.plusHours(2)) }
    var result by remember { mutableStateOf<Pair<List<Ade.Leaf>, List<Pair<Ade.Leaf, Ade.Ev>>>?>(null) }
    var loading by remember { mutableStateOf(false) }
    var e2 by remember { mutableStateOf<String?>(null) }
    var trigger by remember { mutableIntStateOf(0) }

    LaunchedEffect(trigger) {
        if (trigger == 0 || rooms == null) return@LaunchedEffect
        loading = true; e2 = null
        try {
            val info = rooms.filter { r -> r.path.any { norm(it).contains("informatique") } || norm(r.name).startsWith("info") }
            if (info.isEmpty()) throw IllegalStateException("Aucune salle informatique trouvée dans l'arbre ADE.")
            val evs = Ade.events(info.map { it.id }, date, date)
            val free = ArrayList<Ade.Leaf>()
            val busy = ArrayList<Pair<Ade.Leaf, Ade.Ev>>()
            for (r in info.sortedBy { it.name }) {
                val clash = evs.firstOrNull { it.resId == r.id && it.start < to && it.end > from }
                if (clash == null) free += r else busy += r to clash
            }
            result = free to busy
        } catch (e: Exception) {
            e2 = e.message ?: "Erreur"
        }
        loading = false
    }

    ScreenFrame("Salle informatique libre", "Choisis un créneau") {
        Column(Modifier.weight(1f).padding(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DateButton(date, Modifier.weight(1.5f)) { date = it }
                TimeButton(from, Modifier.weight(1f)) { from = it; if (to <= it) to = it.plusHours(1) }
                Text("→")
                TimeButton(to, Modifier.weight(1f)) { to = it }
            }
            Button({ trigger++ }, enabled = rooms != null && !loading && to > from, modifier = Modifier.padding(vertical = 8.dp)) {
                Text("Chercher une salle libre")
            }
            if (to <= from) Text("L'heure de fin doit être après le début.", color = MaterialTheme.colorScheme.error)
            when {
                err != null -> ErrorText(err)
                e2 != null -> ErrorText(e2!!)
                rooms == null || loading -> Loading()
                result != null -> {
                    val (free, busy) = result!!
                    LazyColumn(Modifier.fillMaxSize()) {
                        item {
                            Text(
                                if (free.isEmpty()) "Aucune salle informatique libre sur ce créneau."
                                else "${free.size} salle(s) libre(s) de ${from.format(hm)} à ${to.format(hm)}",
                                style = MaterialTheme.typography.titleMedium, color = if (free.isEmpty()) RED else GREEN,
                            )
                        }
                        items(free, key = { "f" + it.id }) { r ->
                            ListItem(headlineContent = { Text(r.name) }, supportingContent = { Text(r.path.joinToString(" › ")) },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent))
                            HorizontalDivider()
                        }
                        if (busy.isNotEmpty()) item {
                            Text("Occupées", style = MaterialTheme.typography.titleMedium, color = RED,
                                modifier = Modifier.padding(top = 16.dp))
                        }
                        items(busy, key = { "b" + it.first.id }) { (r, ev) ->
                            ListItem(
                                headlineContent = { Text(r.name) },
                                supportingContent = { Text("${ev.start.format(hm)}–${ev.end.format(hm)} ${ev.name}") },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            )
                            HorizontalDivider()
                        }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------ Professeurs du BUT informatique

/**
 * ADE n'expose pas l'arbre des enseignants aux étudiants. On reconstitue donc les professeurs et leur emploi du temps
 * à partir des cours de tous les groupes du département Informatique.
 */
object InfoData {
    private var ids: List<Int>? = null
    private val weeks = HashMap<LocalDate, List<Ade.Ev>>()
    private var names: List<String>? = null

    suspend fun groupIds(): List<Int> = ids ?: Ade.leaves("trainee")
        .filter { l -> l.path.any { norm(it).contains("informatique") } }
        .map { it.id }
        .also {
            if (it.isEmpty()) throw IllegalStateException("Groupes du département Informatique introuvables dans ADE.")
            ids = it
        }

    suspend fun week(mon: LocalDate): List<Ade.Ev> =
        weeks[mon] ?: Ade.events(groupIds(), mon, mon.plusDays(6)).also { weeks[mon] = it }

    suspend fun profNames(): List<String> {
        names?.let { return it }
        val mon = monday(LocalDate.now())
        val all = Ade.events(groupIds(), mon.minusWeeks(1), mon.plusWeeks(4))
        return all.flatMap { it.profs }.map { it.trim() }.filter { it.isNotBlank() }.distinct().sorted()
            .also { if (it.isNotEmpty()) names = it }
    }
}

@Composable
fun ProfsScreen(onSelect: (String) -> Unit) {
    var q by remember { mutableStateOf("") }
    var names by remember { mutableStateOf<List<String>?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    LaunchedEffect(retry) {
        err = null
        try { names = InfoData.profNames() } catch (e: Exception) { err = e.message ?: "Erreur" }
    }
    ScreenFrame("Professeurs", "BUT Informatique") {
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            OutlinedTextField(q, { q = it }, label = { Text("Rechercher un professeur") }, singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
            val n = names
            when {
                err != null -> ErrorText(err!!) { retry++ }
                n == null -> Loading()
                n.isEmpty() -> Text("Aucun professeur trouvé sur les prochaines semaines.", modifier = Modifier.padding(8.dp))
                else -> {
                    val f = norm(q.trim())
                    val shown = if (f.isEmpty()) n else n.filter { norm(it).contains(f) }
                    Text("${shown.size} professeur(s)", style = MaterialTheme.typography.labelMedium)
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(shown, key = { it }) { name ->
                            ListItem(
                                headlineContent = { Text(name) },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                modifier = Modifier.clickable { onSelect(name) },
                            )
                            HorizontalDivider()
                        }
                    }
                }
            }
        }
    }
}
