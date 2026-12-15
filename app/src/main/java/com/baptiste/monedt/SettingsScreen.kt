package com.baptiste.monedt

import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Create
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.app.Activity
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import java.io.File
import kotlin.math.roundToInt

fun bgFile(ctx: android.content.Context) = File(ctx.filesDir, "background.jpg")

@Composable
fun SectionTitle(t: String) =
    Text(t, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 24.dp, bottom = 8.dp))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val ctx = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            try {
                val bmp = decodeScaled(ctx, uri, 1400)
                if (bmp != null) {
                    bgFile(ctx).outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 88, it) }
                    Prefs.bgVersion++
                    Prefs.save()
                }
            } catch (_: Exception) {
            }
        }
    }
    val view = LocalView.current
    val lightBg = MaterialTheme.colorScheme.background.luminance() > 0.5f
    DisposableEffect(lightBg) {
        val ctrl = WindowCompat.getInsetsController((view.context as Activity).window, view)
        ctrl.isAppearanceLightStatusBars = lightBg
        onDispose { ctrl.isAppearanceLightStatusBars = false }
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().height(64.dp).padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Icon(Icons.Default.ArrowBack, "Retour") }
            Spacer(Modifier.width(8.dp))
            Text("Personnaliser", style = MaterialTheme.typography.titleLarge)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            // Aperçu
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            ) {
                Column {
                    Column(Modifier.fillMaxWidth().background(headerBrush()).padding(horizontal = 14.dp, vertical = 14.dp)) {
                        Text("Aperçu", style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Bold)
                        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            listOf(10, 11, 12, 13, 14).forEach { d ->
                                Box(
                                    Modifier.size(32.dp).clip(CircleShape)
                                        .background(if (d == 12) Color.White else Color.White.copy(alpha = .2f)),
                                    contentAlignment = Alignment.Center,
                                ) { Text("$d", color = if (d == 12) Prefs.seed else Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp) }
                            }
                        }
                    }
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(4.dp).height(34.dp).clip(RoundedCornerShape(2.dp)).background(MaterialTheme.colorScheme.primary))
                        Column(Modifier.padding(start = 12.dp).weight(1f)) {
                            Text("Cours magistral", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text("08:30 – 10:00 · Amphi A", fontSize = 13.sp)
                        }
                        Box(
                            Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.primaryContainer)
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                        ) { Text("Bouton", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onPrimaryContainer) }
                    }
                }
            }

            SectionTitle("Thème")
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf("Système", "Clair", "Sombre").forEachIndexed { i, t ->
                    SegmentedButton(
                        selected = Prefs.themeMode == i,
                        onClick = { Prefs.themeMode = i; Prefs.save() },
                        shape = SegmentedButtonDefaults.itemShape(i, 3),
                    ) { Text(t) }
                }
            }
            Text("« Système » suit le mode sombre ou clair réglé sur ton téléphone.",
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp))

            SectionTitle("Couleur principale")
            if (Build.VERSION.SDK_INT >= 31) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Couleurs dynamiques", style = MaterialTheme.typography.titleMedium)
                        Text("Reprend les couleurs de ton fond d'écran Android (Material You)", fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(Prefs.dynamic, { Prefs.dynamic = it; Prefs.save() })
                }
                Spacer(Modifier.height(16.dp))
            }
            Prefs.palette.chunked(6).forEachIndexed { row, items ->
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    items.forEachIndexed { k, (_, color) ->
                        val idx = row * 6 + k
                        val on = !Prefs.dynamic && Prefs.seedIndex == idx
                        Box(
                            Modifier.size(44.dp).clip(CircleShape)
                                .then(if (on) Modifier.border(BorderStroke(2.5.dp, MaterialTheme.colorScheme.onSurface), CircleShape) else Modifier)
                                .clickable { Prefs.seedIndex = idx; Prefs.dynamic = false; Prefs.save() },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(Modifier.size(36.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
                                if (on) Icon(Icons.Default.Check, null, tint = Color.White)
                            }
                        }
                    }
                }
            }
            Text(Prefs.palette[Prefs.seedIndex].first, fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant)

            SectionTitle("Image d'arrière-plan")
            val bg = remember(Prefs.bgVersion) { bgFile(ctx).takeIf { it.exists() }?.let { android.graphics.BitmapFactory.decodeFile(it.path) } }
            Box(
                Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(24.dp))
                    .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), RoundedCornerShape(24.dp)),
                contentAlignment = Alignment.Center,
            ) {
                if (bg != null) {
                    // Aperçu : l'image sous le voile, avec un texte d'exemple pour juger la lisibilité.
                    Image(bg.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background.copy(alpha = Prefs.veil)))
                    Text("Texte d'exemple", fontWeight = FontWeight.Bold, fontSize = 20.sp, color = MaterialTheme.colorScheme.onBackground)
                } else Text("Aucune image : fond uni", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton({ picker.launch("image/*") }) {
                    Icon(Icons.Default.Create, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Choisir une image")
                }
                if (bg != null) TextButton({ bgFile(ctx).delete(); Prefs.bgVersion++; Prefs.save() }) { Text("Retirer") }
            }
            if (bg != null) {
                Text("Voile de lisibilité : ${(Prefs.veil * 100).roundToInt()} %", Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleMedium)
                Slider(Prefs.veil, { Prefs.veil = it }, onValueChangeFinished = { Prefs.save() })
                Text("Plus le voile est fort, plus le texte reste lisible sur l'image.",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            SectionTitle("Emploi du temps")
            Text("Vue à l'ouverture", style = MaterialTheme.typography.titleMedium)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                listOf("Jour", "Semaine").forEachIndexed { i, t ->
                    SegmentedButton(
                        selected = Prefs.openWeek == (i == 1),
                        onClick = { Prefs.openWeek = i == 1; Prefs.save() },
                        shape = SegmentedButtonDefaults.itemShape(i, 2),
                    ) { Text(t) }
                }
            }
            Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Toujours afficher le week-end", style = MaterialTheme.typography.titleMedium)
                    Text("Sinon, samedi et dimanche n'apparaissent dans la vue semaine que s'il y a cours",
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(Prefs.weekend, { Prefs.weekend = it; Prefs.save() })
            }
            Spacer(Modifier.height(32.dp).navigationBarsPadding())
        }
    }
}

fun decodeScaled(ctx: android.content.Context, uri: Uri, max: Int): android.graphics.Bitmap? {
    val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
    ctx.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (bounds.outWidth / sample > max * 2 || bounds.outHeight / sample > max * 2) sample *= 2
    val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
    return ctx.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, opts) }
}
