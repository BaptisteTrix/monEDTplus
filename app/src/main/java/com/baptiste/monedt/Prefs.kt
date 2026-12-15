package com.baptiste.monedt

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/** Réglages de l'utilisateur (thème, couleur, vue à l'ouverture, groupes suivis). */
object Prefs {
    private lateinit var sp: SharedPreferences

    /** 0 = système, 1 = clair, 2 = sombre */
    var themeMode by mutableIntStateOf(1)
    var dynamic by mutableStateOf(false)
    var seedIndex by mutableIntStateOf(1)
    var openWeek by mutableStateOf(false)
    var weekend by mutableStateOf(true)
    var bgVersion by mutableIntStateOf(0)
    /** Voile de lisibilité posé sur l'image d'arrière-plan (0 = image nette, 1 = fond uni). */
    var veil by mutableFloatStateOf(0.86f)
    var groups by mutableStateOf<List<Pair<Int, String>>>(emptyList())

    val palette: List<Pair<String, Color>> = listOf(
        "Bordeaux" to Color(0xFF722139),
        "Framboise" to Color(0xFFA33F5E),
        "Terracotta" to Color(0xFFB04E34),
        "Ambre" to Color(0xFFA0661F),
        "Olive" to Color(0xFF5E7A2E),
        "Vert" to Color(0xFF3F7F52),
        "Sarcelle" to Color(0xFF2E7D6E),
        "Bleu" to Color(0xFF2F62A3),
        "Indigo" to Color(0xFF3F4BA3),
        "Violet" to Color(0xFF6644AA),
        "Prune" to Color(0xFF72356E),
        "Ardoise" to Color(0xFF4A5A66),
    )
    val seed: Color get() = palette[seedIndex.coerceIn(0, palette.lastIndex)].second

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences("monedt", Context.MODE_PRIVATE)
        themeMode = sp.getInt("theme", 1)
        dynamic = sp.getBoolean("dynamic", false)
        seedIndex = sp.getInt("seed", 1)
        openWeek = sp.getBoolean("openWeek", false)
        weekend = sp.getBoolean("weekend", true)
        bgVersion = sp.getInt("bg", 0)
        veil = sp.getFloat("veil", 0.86f)
        groups = sp.getString("groups", "").orEmpty().split(";").mapNotNull {
            val i = it.indexOf(':')
            if (i > 0) it.substring(0, i).toIntOrNull()?.let { id -> id to it.substring(i + 1) } else null
        }
    }

    fun save() {
        sp.edit()
            .putInt("theme", themeMode).putBoolean("dynamic", dynamic).putInt("seed", seedIndex)
            .putBoolean("openWeek", openWeek).putBoolean("weekend", weekend).putInt("bg", bgVersion)
            .putFloat("veil", veil)
            .putString("groups", groups.joinToString(";") { "${it.first}:${it.second}" })
            .apply()
    }
}
