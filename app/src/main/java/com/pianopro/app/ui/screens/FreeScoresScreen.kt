package com.pianopro.app.ui.screens

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.pianopro.app.ui.MainViewModel
import com.pianopro.app.ui.PScaffold
import com.pianopro.app.ui.Screen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.Normalizer
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream

/** Una partitura encontrada en el buscador de partituras libres. */
data class FreeHit(
    val source: String,          // "PDMX", "Mutopia", "IMSLP"
    val title: String,
    val detail: String,
    val piano: Boolean,
    val key: String,             // PDMX: número; Mutopia/IMSLP: dirección de la ficha
    val rank: Double,
)

/**
 * Catálogo de partituras libres de PDMX (dominio público o CC0).
 * Cada MIDI va dentro de un zip de 500; se baja solo el zip que hace falta.
 */
object PdmxCatalog {
    private const val BASE = "https://github.com/triguillos/PianoPRO/releases/download/catalogo-pdmx-1/"
    private const val PER_ZIP = 500

    class Entry(val n: Int, val title: String, val author: String, val piano: Boolean, val difficulty: Int,
                val bars: Int, val seconds: Int, val pop: Double, val license: String, val genre: String, val norm: String)

    @Volatile private var entries: List<Entry>? = null

    private fun dir(ctx: Context) = File(ctx.filesDir, "pdmx").apply { mkdirs() }

    fun load(ctx: Context): List<Entry> {
        entries?.let { return it }
        // El índice (títulos y autores, ≈1 MB) va dentro de la app; las partituras se descargan al elegirlas.
        val list = ArrayList<Entry>(33000)
        // Al compilar, Android descomprime los .gz de assets y les quita la extensión: se acepta cualquiera de las dos formas.
        val input = runCatching { ctx.assets.open("catalogo-pdmx/catalogo.tsv") }.getOrNull()
            ?: GZIPInputStream(ctx.assets.open("catalogo-pdmx/catalogo.tsv.gz"))
        input.bufferedReader(Charsets.UTF_8).useLines { lines ->
            for (line in lines.drop(1)) {
                val c = line.split('\t')
                if (c.size < 10) continue
                list += Entry(c[0].toInt(), c[1], c[2], c[3] == "1", c[4].toIntOrNull() ?: 0, c[5].toIntOrNull() ?: 0,
                    c[6].toIntOrNull() ?: 0, c[7].toDoubleOrNull() ?: 0.0, c[8], c[9], normalize(c[1] + " " + c[2] + " " + c[9].replace('-', ' ')))
            }
        }
        entries = list
        return list
    }

    fun search(ctx: Context, q: String, onlyPiano: Boolean): List<FreeHit> {
        val groups = queryGroups(q)
        if (groups.isEmpty()) return emptyList()
        return load(ctx).asSequence()
            .filter { !onlyPiano || it.piano }
            .filter { e -> groups.all { g -> g.any { t -> e.norm.contains(t) } } }
            .map { e ->
                val inTitle = groups.count { g -> g.any { normalize(e.title).contains(it) } }
                FreeHit("PDMX", e.title, listOfNotNull(e.author.ifBlank { null }, level(e.difficulty), duration(e.seconds),
                    if (e.license == "CC0") "CC0" else "dominio público").joinToString(" · "),
                    e.piano, e.n.toString(), e.pop + inTitle * 3 + (if (e.piano) 2 else 0))
            }
            .sortedByDescending { it.rank }
            .take(150).toList()
    }

    /** Descarga (o toma de la caché) el zip que contiene la partitura [n] y devuelve su MIDI. */
    fun midi(ctx: Context, n: Int): ByteArray {
        val zipName = "pdmx-%03d.zip".format(n / PER_ZIP)
        val zf = File(dir(ctx), zipName)
        if (!zf.exists() || zf.length() < 100) {
            val tmp = File(dir(ctx), "$zipName.tmp")
            val bytes = runCatching { fetch(BASE + zipName) }.getOrElse { e ->
                if (e.message?.contains("404") == true) error("las partituras de PDMX todavía no están disponibles en el servidor; prueba más tarde")
                throw e
            }
            tmp.writeBytes(bytes)
            tmp.renameTo(zf)
        }
        ZipInputStream(zf.inputStream()).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                if (e.name == "$n.mid") return z.readBytes()
            }
        }
        zf.delete()
        error("la partitura no está en el catálogo")
    }

    /** Nivel que puso quien la subió a MuseScore (0 = sin indicar). */
    private fun level(d: Int) = when (d) { 1 -> "fácil"; 2 -> "media"; 3 -> "difícil"; else -> null }
    private fun duration(s: Int) = if (s <= 0) null else "%d:%02d".format(s / 60, s % 60)
}

private fun normalize(s: String): String =
    Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase()
        .replace('ß', 's').replace(Regex("[^a-z0-9]+"), " ").trim()

/** Palabras en español y sus equivalentes en inglés y otros idiomas (casi todos los títulos de PDMX están en inglés). */
private val SYNONYMS = mapOf(
    "vals" to listOf("waltz", "valse", "walzer"), "nocturno" to listOf("nocturne"), "preludio" to listOf("prelude", "preludium"),
    "fuga" to listOf("fugue"), "estudio" to listOf("etude", "study"), "villancico" to listOf("carol", "christmas", "navidad"),
    "navidad" to listOf("christmas", "xmas", "noel"), "himno" to listOf("hymn", "anthem"), "marcha" to listOf("march", "marche"),
    "minueto" to listOf("minuet", "menuet"), "invencion" to listOf("invention"), "rapsodia" to listOf("rhapsody"),
    "mazurca" to listOf("mazurka"), "polonesa" to listOf("polonaise"), "balada" to listOf("ballade", "ballad"),
    "fantasia" to listOf("fantasy", "fantasie"), "cancion" to listOf("song"), "canon" to listOf("kanon"),
    "sonatina" to listOf("sonatine"), "nana" to listOf("lullaby", "berceuse", "wiegenlied"), "danza" to listOf("dance", "tanz"),
    "tango" to listOf("tango"), "bso" to listOf("soundtrack", "ost"), "pelicula" to listOf("film", "movie", "soundtrack"),
    "facil" to listOf("easy", "beginner"), "principiante" to listOf("easy", "beginner"), "tradicional" to listOf("traditional", "folk"),
    "infantil" to listOf("children", "kids", "nursery"), "boda" to listOf("wedding"), "ave" to listOf("ave"),
    "claro" to listOf("clair"), "luna" to listOf("moon", "lune"),
)

private val STOP = setOf("de", "la", "el", "los", "las", "del", "y", "en", "the", "of", "and", "for", "a", "in", "op", "no")

/** Cada palabra buscada da un grupo de alternativas; una partitura vale si contiene alguna alternativa de cada grupo. */
private fun queryGroups(q: String): List<List<String>> {
    val words = normalize(q).split(' ').filter { it.isNotBlank() }
    val useful = words.filter { it !in STOP }.ifEmpty { words }
    return useful.map { w -> listOf(w) + SYNONYMS[w].orEmpty().map { normalize(it) } + SYNONYMS.entries.filter { w in it.value }.map { it.key } }
}

private fun fetch(url: String): ByteArray {
    var u = url
    repeat(6) {
        val c = URL(u).openConnection() as HttpURLConnection
        c.instanceFollowRedirects = false
        c.connectTimeout = 15000; c.readTimeout = 60000
        c.setRequestProperty("User-Agent", "PianoPRO (Android)")
        val code = c.responseCode
        if (code in 300..399) { u = URL(URL(u), c.getHeaderField("Location") ?: error("redirección sin destino")).toString(); c.disconnect(); return@repeat }
        if (code != 200) { c.disconnect(); error("el servidor respondió $code") }
        return c.inputStream.use { it.readBytes() }.also { c.disconnect() }
    }
    error("demasiadas redirecciones")
}

private fun fetchText(url: String): String {
    val b = fetch(url)
    return runCatching {
        Charsets.UTF_8.newDecoder().onMalformedInput(java.nio.charset.CodingErrorAction.REPORT).decode(java.nio.ByteBuffer.wrap(b)).toString()
    }.getOrElse { String(b, charset("windows-1252")) }
}

private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
private fun unhtml(s: String) = android.text.Html.fromHtml(s, android.text.Html.FROM_HTML_MODE_LEGACY).toString().replace(Regex("\\s+"), " ").trim()

/** Mutopia: música clásica en dominio público o con licencia libre, con MIDI de descarga directa. */
private fun searchMutopia(q: String): List<FreeHit> {
    val html = fetchText("https://www.mutopiaproject.org/cgibin/make-table.cgi?searchingfor=" + enc(q))
    return html.split("result-table").drop(1).mapIndexedNotNull { i, chunk ->
        val title = Regex("<td>([^<]+)</td>").find(chunk)?.groupValues?.get(1) ?: return@mapIndexedNotNull null
        val id = Regex("piece-info\\.cgi\\?id=(\\d+)").find(chunk)?.groupValues?.get(1) ?: return@mapIndexedNotNull null
        val by = Regex("<td>by ([^<]*)</td>").find(chunk)?.groupValues?.get(1)?.let { unhtml(it) }.orEmpty()
        val instr = Regex("<td>(for [^<]*)</td>").find(chunk)?.groupValues?.get(1)?.let { unhtml(it) }.orEmpty()
        val piano = instr.contains("piano", ignoreCase = true)
        FreeHit("Mutopia", unhtml(title), listOf(by, instr).filter { it.isNotBlank() }.joinToString(" · "), piano,
            "https://www.mutopiaproject.org/cgibin/piece-info.cgi?id=$id", (if (piano) 13.0 else 8.0) - i * 0.4)
    }
}

/** Los MIDI de una ficha de Mutopia (uno, o un zip con varios movimientos). */
private fun mutopiaFiles(pageUrl: String): List<Pair<String, ByteArray>> {
    val html = fetchText(pageUrl)
    val links = Regex("href=\"([^\"]+\\.(?:mid|midi|zip))\"", RegexOption.IGNORE_CASE).findAll(html).map { it.groupValues[1] }
        .map { URL(URL(pageUrl), it).toString() }.distinct().toList()
    val mid = links.firstOrNull { it.endsWith(".mid", true) || it.endsWith(".midi", true) }
    if (mid != null) return listOf(mid.substringAfterLast('/') to fetch(mid))
    val zip = links.firstOrNull { it.contains("mid", true) && it.endsWith(".zip", true) } ?: error("esta obra no tiene MIDI")
    val out = ArrayList<Pair<String, ByteArray>>()
    ZipInputStream(fetch(zip).inputStream()).use { z ->
        while (true) {
            val e = z.nextEntry ?: break
            if (!e.isDirectory && (e.name.endsWith(".mid", true) || e.name.endsWith(".midi", true))) out += e.name.substringAfterLast('/') to z.readBytes()
        }
    }
    return out.sortedBy { it.first }
}

/** IMSLP: se buscan las obras; sus ficheros se descargan desde la propia web (con su aviso y su espera). */
private fun searchImslp(q: String): List<FreeHit> {
    val json = JSONObject(fetchText("https://imslp.org/api.php?action=query&list=search&format=json&srnamespace=0&srlimit=15&srsearch=" + enc(q)))
    val arr = json.optJSONObject("query")?.optJSONArray("search") ?: return emptyList()
    return (0 until arr.length()).map { arr.getJSONObject(it) }.mapIndexed { i, o ->
        val title = o.optString("title")
        FreeHit("IMSLP", title, "Se abre en el navegador: elige el MIDI en la ficha", false,
            "https://imslp.org/wiki/" + android.net.Uri.encode(title.replace(' ', '_'), "_(),'"), 9.0 - i * 0.4)
    }
}

@Composable
fun FreeScoresScreen(vm: MainViewModel) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var onlyPiano by remember { mutableStateOf(true) }
    var sources by remember { mutableStateOf(setOf("PDMX", "Mutopia", "IMSLP")) }
    var hits by remember { mutableStateOf<List<FreeHit>>(emptyList()) }
    var busy by remember { mutableStateOf<String?>(null) }
    var searched by remember { mutableStateOf(false) }
    fun webs() { browserStartQuery = query.trim().ifEmpty { null }; vm.go(Screen.Browser) }
    var failures by remember { mutableStateOf<List<String>>(emptyList()) }
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current

    fun runSearch() {
        val q = query.trim()
        if (q.isEmpty()) return
        keyboard?.hide()
        busy = "Buscando «$q»…"
        scope.launch {
            val jobs = sources.map { s ->
                s to async(Dispatchers.IO) {
                    runCatching {
                        when (s) {
                            "PDMX" -> PdmxCatalog.search(ctx, q, onlyPiano)
                            "Mutopia" -> searchMutopia(q).filter { !onlyPiano || it.piano }
                            else -> searchImslp(q)
                        }
                    }
                }
            }
            val res = jobs.map { (s, j) -> s to j.await() }
            failures = res.filter { it.second.isFailure }.map { it.first }
            hits = res.flatMap { it.second.getOrDefault(emptyList()) }
            searched = true; busy = null
        }
    }

    fun open(h: FreeHit) {
        when (h.source) {
            "IMSLP" -> { browserStartUrl = h.key; vm.go(Screen.Browser) }
            else -> {
                busy = "Descargando «${h.title}»…"
                scope.launch {
                    val r = withContext(Dispatchers.IO) {
                        runCatching {
                            if (h.source == "PDMX") listOf("${h.title}.mid" to PdmxCatalog.midi(ctx, h.key.toInt()))
                            else mutopiaFiles(h.key)
                        }
                    }
                    busy = null
                    r.onSuccess { files ->
                        when {
                            files.isEmpty() -> vm.toast = "Esta obra no tiene MIDI."
                            files.size == 1 -> vm.importFun(files[0].first, files[0].second, forcedTitle = h.title)
                            else -> vm.importFunMany(files.map { (n, b) -> "${h.title} - ${n.substringBeforeLast('.')}.mid" to b })
                        }
                    }.onFailure { vm.toast = "No se pudo descargar: ${it.message}" }
                }
            }
        }
    }

    PScaffold(vm, "Buscar partituras", scroll = false) {
        Text("Busca entre miles de partituras gratuitas y legales: PDMX (más de 32 000 de dominio público o CC0, subidas a MuseScore), Mutopia (clásica) e IMSLP (clásica, se abre en el navegador). Pulsa una y entra directamente en Diversión.",
            style = MaterialTheme.typography.bodySmall)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = query, onValueChange = { query = it }, singleLine = true, modifier = Modifier.weight(1f),
                placeholder = { Text("Ej.: vals, Chopin, villancico, Beethoven") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { runSearch() }))
            Button(onClick = { runSearch() }, enabled = busy == null) { Text("Buscar") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            FilterChip(selected = onlyPiano, onClick = { onlyPiano = !onlyPiano }, label = { Text("Solo piano") })
            for (s in listOf("PDMX", "Mutopia", "IMSLP")) FilterChip(selected = s in sources,
                onClick = { sources = if (s in sources) sources - s else sources + s }, label = { Text(s) })
        }
        androidx.compose.material3.OutlinedButton(onClick = { webs() }, modifier = Modifier.fillMaxWidth()) {
            Text(if (query.isBlank()) "Buscar en las webs de partituras (MuseScore, NinSheetMusic…)" else "Buscar «${query.trim()}» también en las webs de partituras") }
        busy?.let { Text(it, style = MaterialTheme.typography.bodySmall); LinearProgressIndicator(Modifier.fillMaxWidth()) }
        if (failures.isNotEmpty()) Text("No se pudo buscar en: ${failures.joinToString(", ")} (¿sin conexión?).",
            style = MaterialTheme.typography.bodySmall, color = Color(0xFFB00020))
        if (searched && hits.isEmpty() && busy == null) Text("Nada encontrado. Prueba con el título en inglés o el nombre del compositor" +
            (if (onlyPiano) ", o quita «Solo piano»." else "."))
        val sorted = remember(hits) { hits.sortedByDescending { it.rank } }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(sorted, key = { it.source + "|" + it.key }) { h ->
                Card(onClick = { if (busy == null) open(h) }, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(10.dp)) {
                        Text(h.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(h.source + (if (h.detail.isNotBlank()) " · " + h.detail else ""), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if (sorted.isNotEmpty()) item {
                Text("PDMX: Long et al., 2024 (CC BY 4.0). La licencia de cada obra es la que declaró quien la subió.",
                    style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            }
        }
    }
}
