package com.baptiste.monedt

import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.lerp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.IsoFields
import kotlin.math.abs
import kotlin.math.max

private val dayTitleFmt = DateTimeFormatter.ofPattern("EEEE d MMMM", FR)
private val monthFmt = DateTimeFormatter.ofPattern("LLLL yyyy", FR)
private val rangeFmt = DateTimeFormatter.ofPattern("d MMMM", FR)

private const val DAY_CENTER = 4000
private const val WEEK_CENTER = 600

private fun dayPageOf(d: LocalDate, today: LocalDate) = DAY_CENTER + (d.toEpochDay() - today.toEpochDay()).toInt()
private fun weekPageOf(d: LocalDate, today: LocalDate) =
    WEEK_CENTER + java.time.temporal.ChronoUnit.WEEKS.between(monday(today), monday(d)).toInt()

private fun cap(s: String) = s.replaceFirstChar { it.uppercase() }

// ------------------------------------------------------------ Données d'un planning

/** Cours d'une ressource (groupes, salle ou professeur), chargés semaine par semaine et gardés en mémoire. */
class PlanState(val load: suspend (LocalDate) -> List<Ade.Ev>) {
    val cache = mutableStateMapOf<LocalDate, List<Ade.Ev>>()
    var error by mutableStateOf<String?>(null)
    var lastRefresh by mutableStateOf<LocalDateTime?>(null)
    var retry by mutableIntStateOf(0)
    private val inflight = HashSet<LocalDate>()

    suspend fun ensure(mon: LocalDate) {
        if (cache.containsKey(mon) || !inflight.add(mon)) return
        try {
            cache[mon] = load(mon)
            lastRefresh = LocalDateTime.now()
            error = null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: "Erreur"
        } finally {
            inflight.remove(mon)
        }
    }

    fun refresh() {
        error = null
        cache.clear()
        retry++
    }
}

@Composable
private fun EnsureWeek(state: PlanState, mon: LocalDate) {
    val missing = state.cache[mon] == null
    LaunchedEffect(mon, missing, state.retry) { if (missing) state.ensure(mon) }
}

// ------------------------------------------------------------ Carte de cours

@Composable
fun EventCard(ev: Ade.Ev, now: LocalDateTime?, onClick: () -> Unit = {}) {
    val live = now != null && ev.date == now.toLocalDate() && now.toLocalTime() >= ev.start && now.toLocalTime() < ev.end
    val c = courseColor(ev.name)
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.Top) {
        Column(Modifier.width(54.dp).padding(top = 10.dp)) {
            Text(ev.start.format(hm), fontWeight = FontWeight.Bold)
            Text(ev.end.format(hm), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Card(
            Modifier.weight(1f).clickable(onClick = onClick),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            elevation = CardDefaults.cardElevation(3.dp),
        ) {
            Row(Modifier.height(IntrinsicSize.Min)) {
                Box(Modifier.width(6.dp).fillMaxHeight().background(if (live) MaterialTheme.colorScheme.primary else c))
                Column(Modifier.padding(12.dp)) {
                    if (live) Box(
                        Modifier.padding(bottom = 6.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.primary)
                            .padding(horizontal = 14.dp, vertical = 5.dp),
                    ) { Text("En cours", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelLarge) }
                    Text(ev.name, style = MaterialTheme.typography.titleMedium)
                    if (ev.rooms.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                        Icon(Icons.Default.LocationOn, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(8.dp))
                        Text(ev.rooms.joinToString(), style = MaterialTheme.typography.bodyMedium)
                    }
                    val who = (ev.groups + ev.profs).joinToString(" · ")
                    if (who.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                        Icon(Icons.Default.Person, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(8.dp))
                        Text(who, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (live && now != null) {
                        val total = max(1, ev.minutes())
                        val done = Duration.between(ev.start, now.toLocalTime()).toMinutes().toInt().coerceIn(0, total)
                        val p = (done.toFloat() / total).coerceIn(0.03f, 0.97f)
                        val primary = MaterialTheme.colorScheme.primary
                        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(p).height(6.dp).clip(RoundedCornerShape(3.dp)).background(primary))
                            Spacer(Modifier.width(4.dp))
                            Box(Modifier.weight(1f - p).height(6.dp).clip(RoundedCornerShape(3.dp)).background(primary.copy(alpha = .2f)))
                        }
                        Text(
                            "Encore ${fmtDur(total - done)} · fin à ${ev.end.format(hm)}",
                            color = primary, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PauseLabel(minutes: Int) {
    Text(
        "Pause · ${fmtDur(minutes)}", style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 54.dp, top = 2.dp, bottom = 2.dp),
    )
}

@Composable
fun EventDialog(ev: Ade.Ev, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onDismiss) { Text("Fermer") } },
        title = { Text(ev.name) },
        text = {
            Column {
                Text(cap(ev.date.format(dayTitleFmt)) + "\n${ev.start.format(hm)} – ${ev.end.format(hm)} (${fmtDur(ev.minutes())})")
                if (ev.rooms.isNotEmpty()) Text("\nSalle : ${ev.rooms.joinToString()}")
                if (ev.profs.isNotEmpty()) Text("\nEnseignant : ${ev.profs.joinToString()}")
                if (ev.groups.isNotEmpty()) Text("\nGroupes : ${ev.groups.joinToString()}")
            }
        },
    )
}

// ------------------------------------------------------------ Vue planning (mon EDT, salle ou professeur)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanningView(
    state: PlanState,
    subtitle: String?,
    changeLabel: String,
    onChange: () -> Unit,
    open: (Screen) -> Unit,
) {
    val ctx = LocalContext.current
    val today = remember { LocalDate.now() }
    var selected by remember { mutableStateOf(today) }
    var weekMode by remember { mutableStateOf(Prefs.openWeek) }
    var menu by remember { mutableStateOf(false) }
    var showPicker by remember { mutableStateOf(false) }
    var showUpdate by remember { mutableStateOf(false) }
    var detail by remember { mutableStateOf<Ade.Ev?>(null) }
    val mon = monday(selected)
    val dayPager = rememberPagerState(initialPage = dayPageOf(selected, today)) { DAY_CENTER * 2 }
    val weekPager = rememberPagerState(initialPage = weekPageOf(selected, today)) { WEEK_CENTER * 2 }
    val scope = rememberCoroutineScope()

    // Les pagers sont la source de vérité : « selected » les suit, et toute navigation (clic sur un jour,
    // date, « Aujourd'hui », flèches) fait défiler le pager au lieu de modifier « selected » directement.
    // Ainsi aucun glissement n'est interrompu en cours de route.
    LaunchedEffect(dayPager) {
        snapshotFlow { dayPager.currentPage }.collect { selected = today.plusDays((it - DAY_CENTER).toLong()) }
    }
    LaunchedEffect(weekPager) {
        snapshotFlow { weekPager.currentPage }.collect { p ->
            val m = monday(today).plusWeeks((p - WEEK_CENTER).toLong())
            if (monday(selected) != m) selected = m.plusDays((selected.dayOfWeek.value - 1).toLong())
        }
    }
    LaunchedEffect(weekMode) {
        // à chaque changement de vue, le pager affiché se recale sur la date choisie
        if (weekMode) { val p = weekPageOf(selected, today); if (weekPager.currentPage != p) weekPager.scrollToPage(p) }
        else { val p = dayPageOf(selected, today); if (dayPager.currentPage != p) dayPager.scrollToPage(p) }
    }
    fun go(d: LocalDate, smooth: Boolean = false) {
        scope.launch {
            val pager = if (weekMode) weekPager else dayPager
            val p = if (weekMode) weekPageOf(d, today) else dayPageOf(d, today)
            if (p != pager.currentPage) {
                if (abs(p - pager.currentPage) > 3 && !smooth) pager.scrollToPage(p) else pager.animateScrollToPage(p)
            }
        }
    }
    // Glisser sur le bandeau des jours : semaine suivante (vers la gauche) ou précédente (vers la droite),
    // en retombant sur le même jour de la semaine (jeudi → jeudi).
    val swipeThreshold = with(LocalDensity.current) { 40.dp.toPx() }
    val weekSwipe = Modifier.pointerInput(Unit) {
        var total = 0f
        detectHorizontalDragGestures(
            onDragStart = { total = 0f },
            onDragEnd = {
                if (total <= -swipeThreshold) go(selected.plusWeeks(1), smooth = true)
                else if (total >= swipeThreshold) go(selected.minusWeeks(1), smooth = true)
            },
            onDragCancel = { total = 0f },
            onHorizontalDrag = { _, dx -> total += dx },
        )
    }
    val week = state.cache[mon]
    val dayCount = if (Prefs.weekend || week?.any { it.date.dayOfWeek.value >= 6 } == true) 7 else 5

    detail?.let { EventDialog(it) { detail = null } }
    if (showUpdate) UpdateDialog { showUpdate = false }
    // Charge à l'avance les semaines voisines pour que le glissement ne montre jamais un écran vide
    LaunchedEffect(mon, state.retry) {
        state.ensure(mon)
        state.ensure(mon.plusWeeks(1))
        state.ensure(mon.minusWeeks(1))
    }

    if (showPicker) {
        // Sélecteur de date en français
        val cfg = Configuration(LocalConfiguration.current).apply { setLocale(FR) }
        val frCtx = ctx.createConfigurationContext(cfg)
        CompositionLocalProvider(LocalConfiguration provides cfg, LocalContext provides frCtx) {
            val st = rememberDatePickerState(
                initialSelectedDateMillis = selected.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            )
            DatePickerDialog(
                onDismissRequest = { showPicker = false },
                confirmButton = {
                    TextButton({
                        st.selectedDateMillis?.let { go(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                        showPicker = false
                    }) { Text("Afficher") }
                },
                dismissButton = { TextButton({ showPicker = false }) { Text("Annuler") } },
            ) { DatePicker(st) }
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            // ---- En-tête dégradé
            Column(Modifier.fillMaxWidth().background(headerBrush()).statusBarsPadding().padding(bottom = 6.dp)) {
                Row(Modifier.padding(start = 20.dp, end = 4.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).clickable { showPicker = true }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FitText(cap(selected.format(monthFmt)), Modifier.weight(1f, fill = false))
                            Icon(Icons.Default.ArrowDropDown, null, tint = Color.White)
                        }
                        val lr = state.lastRefresh
                        FitSubtitle(
                            subtitle ?: if (lr == null) "Chargement…" else "Actualisé " +
                                (if (lr.toLocalDate() == today) "aujourd'hui" else "le ${lr.format(DateTimeFormatter.ofPattern("d/MM"))}") +
                                " à ${lr.format(hm)}",
                        )
                    }
                    IconButton({ weekMode = !weekMode }) {
                        Icon(if (weekMode) Icons.Default.List else Icons.Default.DateRange, "Changer de vue", tint = Color.White)
                    }
                    IconButton({ state.refresh() }) { Icon(Icons.Default.Refresh, "Actualiser", tint = Color.White) }
                    Box {
                        IconButton({ menu = true }) { Icon(Icons.Default.MoreVert, "Menu", tint = Color.White) }
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem({ Text("Personnaliser") }, { menu = false; open(Screen.Settings) },
                                leadingIcon = { Icon(Icons.Default.Settings, null) })
                            HorizontalDivider()
                            DropdownMenuItem({ Text("Ouvrir le site ADE") }, {
                                menu = false
                                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Ade.PORTAL)))
                            }, leadingIcon = { Icon(Icons.Default.Share, null) })
                            DropdownMenuItem({ Text(changeLabel) }, { menu = false; onChange() },
                                leadingIcon = { Icon(Icons.Default.Create, null) })
                            DropdownMenuItem({ Text("Se reconnecter à ADE") }, { menu = false; Ade.reload() },
                                leadingIcon = { Icon(Icons.Default.Refresh, null) })
                            HorizontalDivider()
                            DropdownMenuItem({ Text("Mise à jour de l'application") }, { menu = false; showUpdate = true },
                                leadingIcon = { Icon(Icons.Default.Info, null) })
                        }
                    }
                }
                if (weekMode) {
                    val n = week?.size ?: 0
                    val mins = week?.sumOf { it.minutes() } ?: 0
                    Row(weekSwipe.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton({ go(selected.minusWeeks(1)) }) { Icon(Icons.Default.KeyboardArrowLeft, "Précédente", tint = Color.White) }
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Semaine ${mon.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)}", style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold, color = Color.White)
                            Text("${mon.dayOfMonth} – ${mon.plusDays(6).format(rangeFmt)} · $n cours · ${fmtDur(mins)}",
                                color = Color.White.copy(alpha = .85f), style = MaterialTheme.typography.bodyMedium)
                        }
                        IconButton({ go(selected.plusWeeks(1)) }) { Icon(Icons.Default.KeyboardArrowRight, "Suivante", tint = Color.White) }
                    }
                } else {
                    val f = dayPager.currentPage + dayPager.currentPageOffsetFraction
                    val idx = (today.toEpochDay() + (f - DAY_CENTER) - mon.toEpochDay()).toFloat()
                    Box(weekSwipe) { DayStrip(mon, dayCount, today, week, idx) { go(it) } }
                }
            }
            // ---- Corps : on glisse à gauche pour le jour (ou la semaine) suivant, à droite pour le précédent
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (weekMode) WeekPager(weekPager, today, state) { detail = it }
                else DayPager(dayPager, today, state) { detail = it }
            }
        }
        val showFab = if (weekMode) mon != monday(today) else selected != today
        if (showFab) ExtendedFloatingActionButton(
            onClick = { go(today) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ) {
            Icon(Icons.Default.DateRange, null)
            Spacer(Modifier.width(10.dp))
            Text(if (weekMode) "Cette semaine" else "Aujourd'hui", style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** Titre du mois : la police rétrécit jusqu'à ce que le texte tienne sur une ligne, sans jamais dépasser. */
@Composable
private fun FitText(text: String, modifier: Modifier = Modifier) {
    var size by remember(text) { mutableFloatStateOf(26f) }
    Text(
        text, modifier, fontSize = size.sp, fontWeight = FontWeight.Medium, color = Color.White,
        maxLines = 1, softWrap = true, overflow = TextOverflow.Clip,
        onTextLayout = { if (it.hasVisualOverflow && size > 14f) size = max(14f, size - 1f) },
    )
}

/** Sous-titre de l'en-tête (« Actualisé aujourd'hui à 19:42 ») : rétrécit pour s'afficher en entier au lieu d'être coupé par « … ». */
@Composable
private fun FitSubtitle(text: String) {
    var size by remember(text) { mutableFloatStateOf(14f) }
    Text(
        text, fontSize = size.sp, color = Color.White.copy(alpha = .85f),
        maxLines = 1, softWrap = false, overflow = TextOverflow.Clip,
        onTextLayout = { if (it.hasVisualOverflow && size > 9f) size = max(9f, size - 0.5f) },
    )
}

/**
 * Bande LUN–DIM de l'en-tête. Le cercle blanc glisse d'un jour à l'autre en suivant exactement le doigt
 * (idx = position fractionnaire du jour affiché) ; le jour d'aujourd'hui garde un cercle en contour.
 */
@Composable
private fun DayStrip(mon: LocalDate, dayCount: Int, today: LocalDate, week: List<Ade.Ev>?, idx: Float, onSelect: (LocalDate) -> Unit) {
    val accent = accentColor()
    val pos = idx.coerceIn(0f, (dayCount - 1).toFloat())
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
        val cell = maxWidth / dayCount
        Box(
            Modifier.offset(x = cell * pos + (cell - 40.dp) / 2, y = 20.dp).size(40.dp).clip(CircleShape).background(Color.White),
        )
        Row {
            for (i in 0 until dayCount) {
                val d = mon.plusDays(i.toLong())
                val has = week?.any { it.date == d } == true
                val near = (1f - abs(pos - i)).coerceIn(0f, 1f)
                Column(Modifier.width(cell).clickable { onSelect(d) }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.height(18.dp), contentAlignment = Alignment.Center) {
                        Text(d.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, FR).trimEnd('.').uppercase(),
                            style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = .85f))
                    }
                    Box(
                        Modifier.padding(top = 2.dp).size(40.dp).clip(CircleShape)
                            .then(if (d == today) Modifier.border(2.dp, Color.White, CircleShape) else Modifier),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("${d.dayOfMonth}", fontWeight = if (near > 0.5f) FontWeight.Bold else FontWeight.Normal, fontSize = 17.sp, color = lerp(Color.White, accent, near))
                    }
                    Box(Modifier.padding(top = 3.dp).size(5.dp).clip(CircleShape).background(if (has) Color.White else Color.Transparent))
                }
            }
        }
    }
}

@Composable
private fun PageState(state: PlanState, mon: LocalDate, content: @Composable (List<Ade.Ev>) -> Unit) {
    EnsureWeek(state, mon)
    val week = state.cache[mon]
    when {
        week != null -> content(week)
        state.error != null -> ErrorText(state.error!!) { state.error = null; state.retry++ }
        else -> Loading()
    }
}

// ------------------------------------------------------------ Vue jour (une page par jour)

@Composable
fun DayPager(pager: PagerState, today: LocalDate, state: PlanState, onClick: (Ade.Ev) -> Unit) {
    val center = DAY_CENTER
    HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1, key = { it }) { page ->
        val d = today.plusDays((page - center).toLong())
        PageState(state, monday(d)) { week -> DayList(d, week, onClick) }
    }
}

@Composable
fun DayList(day: LocalDate, week: List<Ade.Ev>, onClick: (Ade.Ev) -> Unit) {
    val list = week.filter { it.date == day }
    val now by produceState(LocalDateTime.now()) {
        while (true) {
            delay(20_000)
            value = LocalDateTime.now()
        }
    }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        item {
            Text(cap(day.format(dayTitleFmt)), style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp))
            val prefix = if (day == now.toLocalDate()) "Aujourd'hui · " else ""
            Text(
                if (list.isEmpty()) "${prefix}Aucun cours" else "$prefix${list.size} cours · ${fmtDur(list.sumOf { it.minutes() })}",
                style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 12.dp),
            )
        }
        list.forEachIndexed { i, ev ->
            if (i > 0) {
                val gap = Duration.between(list[i - 1].end, ev.start).toMinutes().toInt()
                if (gap > 0) item { PauseLabel(gap) }
            }
            item { EventCard(ev, now) { onClick(ev) } }
        }
        // Repère de l'heure actuelle une fois le dernier cours terminé
        if (list.isNotEmpty() && day == now.toLocalDate() && now.toLocalTime() >= list.last().end) item {
            val c = MaterialTheme.colorScheme.primary
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.primaryContainer).padding(horizontal = 10.dp, vertical = 4.dp)) {
                    Text(now.toLocalTime().format(hm), color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
                Spacer(Modifier.width(8.dp))
                Box(Modifier.size(10.dp).clip(CircleShape).background(c))
                Box(Modifier.width(22.dp).height(2.dp).background(c))
                Spacer(Modifier.width(8.dp))
                // le texte rétrécit jusqu'à tenir en entier sur la ligne
                var size by remember { mutableFloatStateOf(14f) }
                Text("Fin des cours pour aujourd'hui", color = c, fontSize = size.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Clip, modifier = Modifier.weight(1f),
                    onTextLayout = { if (it.hasVisualOverflow && size > 9f) size = max(9f, size - 0.5f) })
            }
        }
        item { Spacer(Modifier.height(96.dp)) }
    }
}

// ------------------------------------------------------------ Vue semaine (une page par semaine)

@Composable
fun WeekPager(pager: PagerState, today: LocalDate, state: PlanState, onClick: (Ade.Ev) -> Unit) {
    val center = WEEK_CENTER
    val base = monday(today)
    HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1, key = { it }) { page ->
        val m = base.plusWeeks((page - center).toLong())
        PageState(state, m) { week ->
            WeekGrid(m, if (Prefs.weekend || week.any { it.date.dayOfWeek.value >= 6 }) 7 else 5, week, onClick)
        }
    }
}

@Composable
fun WeekGrid(mon: LocalDate, dayCount: Int, evs: List<Ade.Ev>, onClick: (Ade.Ev) -> Unit) {
    val startH = minOf(8, evs.minOfOrNull { it.start.hour } ?: 8)
    val endH = maxOf(18, (evs.maxOfOrNull { it.end.hour + if (it.end.minute > 0) 1 else 0 } ?: 18))
    val hourH = 56.dp
    val line = MaterialTheme.colorScheme.outlineVariant
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 40.dp, end = 2.dp, top = 8.dp, bottom = 6.dp)) {
            for (i in 0 until dayCount) {
                val d = mon.plusDays(i.toLong())
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(d.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, FR).trimEnd('.').uppercase(),
                        fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${d.dayOfMonth}", fontWeight = FontWeight.Bold, fontSize = 20.sp,
                        color = if (d == LocalDate.now()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                }
            }
        }
        HorizontalDivider()
        Row(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 96.dp)) {
            Column(Modifier.width(40.dp)) {
                for (h in startH until endH) {
                    Box(Modifier.height(hourH)) {
                        Text("%02d:00".format(h), fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, top = 0.dp))
                    }
                }
            }
            for (i in 0 until dayCount) {
                val d = mon.plusDays(i.toLong())
                Box(
                    Modifier.weight(1f).height(hourH * (endH - startH)).drawBehind {
                        val hp = hourH.toPx()
                        for (k in 0..(endH - startH)) drawLine(line, Offset(0f, k * hp), Offset(size.width, k * hp), 1f)
                        drawLine(line, Offset(0f, 0f), Offset(0f, size.height), 1f)
                    },
                ) {
                    evs.filter { it.date == d }.forEach { ev ->
                        val top = hourH * ((ev.start.hour * 60 + ev.start.minute - startH * 60) / 60f)
                        val h = hourH * (ev.minutes() / 60f)
                        Column(
                            Modifier.offset(y = top).height(h).fillMaxWidth().padding(1.dp)
                                .clip(RoundedCornerShape(7.dp)).background(courseColor(ev.name))
                                .clickable { onClick(ev) }.padding(horizontal = 4.dp, vertical = 3.dp),
                        ) {
                            val lines = max(1, ((h.value - 8f) / 14f).toInt() - (if (ev.rooms.isNotEmpty()) 1 else 0))
                            Text(ev.name, color = Color.White, fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold,
                                maxLines = lines, overflow = TextOverflow.Ellipsis)
                            if (ev.rooms.isNotEmpty()) Text(ev.rooms.first(), color = Color.White.copy(alpha = .92f), fontSize = 12.sp,
                                lineHeight = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}
