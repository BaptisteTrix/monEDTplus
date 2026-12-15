package com.baptiste.monedt

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

private sealed interface UState {
    data object Checking : UState
    data object UpToDate : UState
    data class Available(val r: Updater.Release) : UState
    data class Downloading(val p: Float) : UState
    data object NeedPermission : UState
    data class Failed(val msg: String) : UState
}

/** Fenêtre « Mise à jour » : vérifie la dernière release, télécharge et lance l'installation. */
@Composable
fun UpdateDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var st by remember { mutableStateOf<UState>(UState.Checking) }
    var retry by remember { mutableIntStateOf(0) }

    LaunchedEffect(retry) {
        st = UState.Checking
        st = try {
            val r = Updater.latest()
            if (r != null && r.code > Updater.currentCode) UState.Available(r) else UState.UpToDate
        } catch (e: Exception) {
            UState.Failed(e.message ?: "Vérification impossible")
        }
    }

    AlertDialog(
        onDismissRequest = { if (st !is UState.Downloading) onDismiss() },
        title = { Text("Mise à jour") },
        text = {
            Column {
                when (val s = st) {
                    UState.Checking -> Text("Recherche d'une nouvelle version…")
                    UState.UpToDate -> Text("MonEDT+ est à jour (version ${Updater.currentName}).")
                    is UState.Available -> {
                        Text("Nouvelle version disponible : ${s.r.name}\nVersion installée : ${Updater.currentName}")
                        if (s.r.notes.isNotBlank()) Text("\n" + s.r.notes.trim().take(500))
                    }
                    is UState.Downloading -> {
                        Text("Téléchargement… ${(s.p * 100).toInt()} %")
                        LinearProgressIndicator(progress = { s.p }, modifier = Modifier.padding(top = 12.dp))
                    }
                    UState.NeedPermission ->
                        Text("Autorise MonEDT+ à installer des applications dans les réglages qui viennent de s'ouvrir, " +
                            "puis reviens ici et réessaie.")
                    is UState.Failed -> Text(s.msg)
                }
            }
        },
        confirmButton = {
            when (val s = st) {
                is UState.Available -> TextButton({
                    scope.launch {
                        st = UState.Downloading(0f)
                        st = try {
                            val f = Updater.download(ctx, s.r) { p -> st = UState.Downloading(p) }
                            if (Updater.install(ctx, f)) { onDismiss(); UState.UpToDate } else UState.NeedPermission
                        } catch (e: Exception) {
                            UState.Failed(e.message ?: "Téléchargement impossible")
                        }
                    }
                }) { Text("Télécharger et installer") }
                is UState.Failed, UState.NeedPermission -> TextButton({ retry++ }) { Text("Réessayer") }
                else -> TextButton(onDismiss) { Text("OK") }
            }
        },
        dismissButton = {
            if (st is UState.Available || st is UState.Failed || st is UState.NeedPermission) TextButton(onDismiss) { Text("Plus tard") }
        },
    )
}
