package com.baptiste.monedt

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Accès à ADE (Adesoft) via la WebView : l'utilisateur se connecte lui-même (CAS), puis l'application
 * appelle l'API du portail depuis la page, avec sa propre session. Aucun mot de passe ni jeton n'est stocké.
 */
object Ade {
    const val HOST = "ade25-edt.ut-capitole.fr"
    const val PORTAL = "https://$HOST/portal/planning/calendar"

    lateinit var web: WebView
    val loggedIn = MutableStateFlow(false)

    private val pending = ConcurrentHashMap<String, CompletableDeferred<Pair<Int, String>>>()
    private val counter = AtomicInteger()
    private val main = Handler(Looper.getMainLooper())

    @Volatile
    private var projectId = "8"

    /** Ressources enregistrées par l'utilisateur dans le portail (sélection par défaut). */
    @Volatile
    var defaultResources: List<Int> = emptyList()

    private const val LOGIN_JS = """
(async()=>{try{
 const r=await fetch('/portal/RestApi/portal/ssologin',{method:'POST',credentials:'include',headers:{'Content-Type':'application/json'},body:'{}'});
 const j=await r.json();
 if(j&&j.data&&j.data.authData){window.__tok=j.data.authData.accessToken;Android.login(true,String(j.data.authData.projectId||'8'),JSON.stringify(j.data.authData.resources||[]))}
 else{Android.login(false,'','[]')}
}catch(e){Android.login(false,'','[]')}})()
"""

    private class Bridge {
        @JavascriptInterface
        fun login(ok: Boolean, pid: String, resources: String) {
            if (ok) {
                if (pid.isNotBlank()) projectId = pid
                defaultResources = try {
                    val a = JSONArray(resources)
                    (0 until a.length()).mapNotNull { i ->
                        val v = a.get(i)
                        if (v is Number) v.toInt() else (v as? JSONObject)?.optInt("id", -1)?.takeIf { it >= 0 }
                    }
                } catch (e: Exception) { emptyList() }
                loggedIn.value = true
            }
        }

        @JavascriptInterface
        fun result(id: String, status: Int, body: String) {
            pending.remove(id)?.complete(status to body)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun init(ctx: Context) {
        if (::web.isInitialized) return
        web = WebView(ctx).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            addJavascriptInterface(Bridge(), "Android")
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String) {
                    if (Uri.parse(url).host == HOST) eval(LOGIN_JS)
                }
            }
            loadUrl(PORTAL)
        }
    }

    private fun eval(js: String) {
        main.post { web.evaluateJavascript(js, null) }
    }

    fun reload() {
        loggedIn.value = false
        main.post { web.loadUrl(PORTAL) }
    }

    private suspend fun get(path: String, retry: Boolean = true): String {
        val id = counter.incrementAndGet().toString()
        val d = CompletableDeferred<Pair<Int, String>>()
        pending[id] = d
        val url = "/portal/RestApi/portal/projects/$projectId/$path"
        eval(
            "(async()=>{try{const r=await fetch(${JSONObject.quote(url)},{credentials:'include'," +
                "headers:{'Authorization':'Bearer '+window.__tok,'clientTimezone':'Europe/Paris'}});" +
                "const t=await r.text();Android.result('$id',r.status,t)}" +
                "catch(e){Android.result('$id',0,String(e))}})()"
        )
        val (status, body) = try {
            withTimeout(40_000) { d.await() }
        } finally {
            pending.remove(id)
        }
        if (status == 401 && retry) {
            eval(LOGIN_JS)
            delay(2000)
            return get(path, false)
        }
        if (status !in 200..299) throw IllegalStateException("Erreur ADE ($status)")
        return body
    }

    // ---------- Arbre des ressources ----------

    data class Leaf(val id: Int, val name: String, val path: List<String>) {
        val group: String get() = path.lastOrNull() ?: ""
    }

    private var treeCache: Map<String, List<Leaf>>? = null

    suspend fun leaves(category: String): List<Leaf> {
        val t = treeCache ?: parseTree(get("resourcestree")).also { treeCache = it }
        return t[category] ?: throw IllegalStateException(
            "Catégorie « $category » introuvable (disponibles : ${t.keys.joinToString()})"
        )
    }

    private fun parseTree(body: String): Map<String, List<Leaf>> {
        val cats = JSONObject(body).getJSONObject("data").getJSONArray("category")
        val res = HashMap<String, List<Leaf>>()
        for (i in 0 until cats.length()) {
            val c = cats.getJSONObject(i)
            val out = ArrayList<Leaf>()
            walk(c, emptyList(), out, top = true)
            res[c.optString("category")] = out
        }
        return res
    }

    private fun walk(o: JSONObject, path: List<String>, out: MutableList<Leaf>, top: Boolean = false) {
        val p = if (top) path else path + o.optString("name")
        o.optJSONArray("leaf")?.let { a ->
            for (i in 0 until a.length()) {
                val l = a.getJSONObject(i)
                out += Leaf(l.getInt("id"), l.optString("name"), p)
            }
        }
        o.optJSONArray("branch")?.let { a ->
            for (i in 0 until a.length()) walk(a.getJSONObject(i), p, out)
        }
    }

    // ---------- Événements ----------

    data class Ev(
        val resId: Int,
        val date: LocalDate,
        val start: LocalTime,
        val end: LocalTime,
        val name: String,
        val rooms: List<String>,
        val profs: List<String>,
        val groups: List<String>,
    )

    private val dayFmt = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    private val pathFmt = DateTimeFormatter.ofPattern("MMddyyyy")

    suspend fun events(ids: List<Int>, from: LocalDate, to: LocalDate): List<Ev> {
        val all = ArrayList<Ev>()
        for (chunk in ids.distinct().chunked(30)) {
            val path = "resourcesEventsPortal/resources;${chunk.joinToString(";")}" +
                "/startdate;${from.format(pathFmt)}/enddate;${to.format(pathFmt)}" +
                "/level;=8/field;Nom;CODEZ_RESOURCE;OWNER;"
            val data = JSONObject(get(path)).optJSONArray("data") ?: JSONArray()
            for (i in 0 until data.length()) {
                val r = data.getJSONObject(i)
                val rid = r.getInt("id")
                val evs = r.optJSONArray("events") ?: continue
                for (j in 0 until evs.length()) {
                    val e = evs.getJSONObject(j)
                    val parts = e.optJSONArray("eventParticipants") ?: JSONArray()
                    fun names(cat: String) = (0 until parts.length())
                        .map { parts.getJSONObject(it) }
                        .filter { it.optString("category") == cat }
                        .map { it.optString("name") }
                    all += Ev(
                        resId = rid,
                        date = LocalDate.parse(e.getString("date"), dayFmt),
                        start = LocalTime.parse(e.getString("startHour").take(5)),
                        end = LocalTime.parse(e.getString("endHour").take(5)),
                        name = e.optString("name"),
                        rooms = names("classroom"),
                        profs = names("instructor"),
                        groups = names("trainee"),
                    )
                }
            }
        }
        return all.distinctBy { listOf(it.resId, it.date, it.start, it.end, it.name) }
            .sortedWith(compareBy({ it.date }, { it.start }))
    }
}

/** Regroupe les événements identiques vus depuis plusieurs ressources (groupes, salles, profs). */
fun List<Ade.Ev>.merged(): List<Ade.Ev> =
    groupBy { listOf(it.date, it.start, it.end, it.name) }.values.map { l ->
        val f = l.first()
        f.copy(
            resId = 0,
            rooms = l.flatMap { it.rooms }.distinct(),
            profs = l.flatMap { it.profs }.distinct(),
            groups = l.flatMap { it.groups }.distinct(),
        )
    }.sortedWith(compareBy({ it.date }, { it.start }))
