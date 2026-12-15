package com.baptiste.monedt

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// ------------------------------------------------------------ Choix des groupes suivis

@Composable
fun GroupsScreen(first: Boolean, onDone: () -> Unit) {
    val (leaves, err) = rememberLeaves("trainee")
    var q by remember { mutableStateOf("") }
    var sel by remember { mutableStateOf(Prefs.groups.map { it.first }.toSet()) }
    var init by remember { mutableStateOf(false) }
    LaunchedEffect(leaves) {
        if (leaves != null && !init) {
            init = true
            if (sel.isEmpty()) sel = Ade.defaultResources.filter { id -> leaves.any { it.id == id } }.toSet()
        }
    }
    ScreenFrame(
        "Mes groupes", "Coche ton CM, ton TD et ton TP",
        onBack = if (first) null else onDone,
    ) {
        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            OutlinedTextField(q, { q = it }, label = { Text("Rechercher (ex. B3INFO)") }, singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
            when {
                err != null -> ErrorText(err)
                leaves == null -> Loading()
                else -> {
                    val shown = leaves.search(q).sortedWith(compareByDescending<Ade.Leaf> { it.id in sel }.thenBy { it.name })
                    LazyColumn(Modifier.weight(1f)) {
                        items(shown, key = { it.id }) { l ->
                            ListItem(
                                headlineContent = { Text(l.name) },
                                supportingContent = { Text(l.path.joinToString(" › ")) },
                                leadingContent = {
                                    Checkbox(l.id in sel, { c -> sel = if (c) sel + l.id else sel - l.id })
                                },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                modifier = Modifier.clickable { sel = if (l.id in sel) sel - l.id else sel + l.id },
                            )
                        }
                    }
                    Button(
                        {
                            Prefs.groups = leaves.filter { it.id in sel }.map { it.id to it.name }
                            Prefs.save()
                            onDone()
                        },
                        enabled = sel.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).navigationBarsPadding(),
                    ) { Text("Valider (${sel.size})") }
                }
            }
        }
    }
}
