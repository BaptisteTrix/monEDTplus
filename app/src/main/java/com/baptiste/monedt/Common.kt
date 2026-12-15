package com.baptiste.monedt

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.text.Normalizer
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

val FR: Locale = Locale.FRANCE
val hm: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

fun norm(s: String) =
    Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase()

fun List<Ade.Leaf>.search(q: String): List<Ade.Leaf> {
    val n = norm(q.trim())
    return if (n.isEmpty()) this else filter { norm(it.name).contains(n) || it.path.any { p -> norm(p).contains(n) } }
}

fun monday(d: LocalDate): LocalDate = d.with(DayOfWeek.MONDAY)

fun fmtDur(minutes: Int): String {
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h == 0 -> "$m min"
        m == 0 -> "$h h"
        else -> "$h h ${m.toString().padStart(2, '0')}"
    }
}

fun Ade.Ev.minutes() = java.time.Duration.between(start, end).toMinutes().toInt()

fun Modifier.gradient(): Modifier = this

/** Bandeau dégradé en haut des écrans secondaires. */
@Composable
fun ScreenFrame(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().background(headerBrush()).statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) IconButton(onBack) {
                Icon(Icons.Default.ArrowBack, "Retour", tint = Color.White)
            } else Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.headlineSmall, color = Color.White)
                if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = .85f))
            }
            actions()
        }
        content()
    }
}

@Composable
fun Loading() = Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }

@Composable
fun ErrorText(msg: String, onRetry: (() -> Unit)? = null) {
    Column(Modifier.padding(16.dp)) {
        Text(msg, color = MaterialTheme.colorScheme.error)
        if (onRetry != null) TextButton(onRetry) { Text("Réessayer") }
    }
}

@Composable
fun rememberLeaves(category: String): Pair<List<Ade.Leaf>?, String?> {
    var leaves by remember(category) { mutableStateOf<List<Ade.Leaf>?>(null) }
    var err by remember(category) { mutableStateOf<String?>(null) }
    LaunchedEffect(category) {
        try {
            leaves = Ade.leaves(category)
        } catch (e: Exception) {
            err = e.message ?: "Erreur"
        }
    }
    return leaves to err
}

@Composable
fun DateButton(d: LocalDate, modifier: Modifier = Modifier, onChange: (LocalDate) -> Unit) {
    val ctx = LocalContext.current
    OutlinedButton(
        {
            DatePickerDialog(ctx, { _, y, m, day -> onChange(LocalDate.of(y, m + 1, day)) }, d.year, d.monthValue - 1, d.dayOfMonth).show()
        },
        modifier, contentPadding = PaddingValues(horizontal = 8.dp),
    ) { Text(d.format(DateTimeFormatter.ofPattern("EEE d MMM", FR)), maxLines = 1, softWrap = false) }
}

@Composable
fun TimeButton(t: LocalTime, modifier: Modifier = Modifier, onChange: (LocalTime) -> Unit) {
    val ctx = LocalContext.current
    OutlinedButton(
        {
            TimePickerDialog(ctx, { _, h, m -> onChange(LocalTime.of(h, m)) }, t.hour, t.minute, true).show()
        },
        modifier, contentPadding = PaddingValues(horizontal = 8.dp),
    ) { Text(t.format(hm), maxLines = 1, softWrap = false) }
}
