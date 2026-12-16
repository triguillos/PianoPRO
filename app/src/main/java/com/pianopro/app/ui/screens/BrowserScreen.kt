package com.pianopro.app.ui.screens

import android.annotation.SuppressLint
import android.util.Base64
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.pianopro.app.ui.MainViewModel
import com.pianopro.app.ui.PScaffold
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/** Página con la que se abre el navegador la próxima vez (p. ej. una obra de IMSLP elegida en el buscador). */
var browserStartUrl: String? = null

/** Webs de descarga libre y legal con MIDI o MusicXML (sobre todo de piano). */
private val SITES = listOf(
    "MuseScore" to "https://musescore.com/sheetmusic",
    "Mutopia" to "https://www.mutopiaproject.org/cgibin/make-table.cgi?Instrument=Piano",
    "piano-midi.de" to "http://piano-midi.de/midi_files.htm",
    "Kunst der Fuge" to "https://www.kunstderfuge.com/",
    "IMSLP" to "https://imslp.org/wiki/Main_Page",
    "Free-scores" to "https://www.free-scores.com/",
    "mfiles" to "https://www.mfiles.co.uk/sheet-music-classical.htm",
    "NinSheetMusic" to "https://www.ninsheetmusic.org/browse",
)

/**
 * Navegador dentro de la app: la barra busca a la vez en todas las webs de partituras y, al pulsar
 * su botón de descarga normal, el MIDI o MusicXML se añade directamente a la biblioteca del modo diversión.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserScreen(vm: MainViewModel) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var progress by remember { mutableIntStateOf(0) }
    var canGoBack by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf<String?>(null) }
    var found by remember { mutableStateOf<List<Found>>(emptyList()) }
    var foundOn by remember { mutableStateOf<String?>(null) }
    var showChooser by remember { mutableStateOf(false) }
    val askedFor = remember { mutableSetOf<String>() }
    var query by remember { mutableStateOf("") }
    var lastImported by remember { mutableStateOf<String?>(null) }
    var lastImportedAt by remember { mutableStateOf(0L) }
    var pendingPdf by remember { mutableStateOf<String?>(null) }
    // Búsqueda conjunta en todas las webs: navegadores ocultos dentro de [searchHolder].
    val searchHolder = remember { android.widget.FrameLayout(ctx) }
    val multi = remember { MultiSearch(ctx, searchHolder, scope) }
    var showResults by remember { mutableStateOf(false) }
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current

    fun handle(name: String, bytes: ByteArray) {
        val kind = ScoreFileKind.of(name, bytes)
        when (kind) {
            ScoreFileKind.SCORE -> {
                val id = vm.importFun(name, bytes)
                if (id != null) { lastImported = id; lastImportedAt = System.currentTimeMillis() }
            }
            ScoreFileKind.PDF -> {
                // El PDF se guarda en la app y se asocia a la canción recién descargada (o se pregunta a cuál).
                val uri = vm.savePdf(name, bytes)
                val recent = lastImported?.takeIf { System.currentTimeMillis() - lastImportedAt < 10 * 60_000 }
                if (uri == null) vm.toast = "No se pudo guardar el PDF."
                else if (recent != null && vm.funPieceTitle(recent) != null) {
                    vm.store.setFunPdf(recent, uri)
                    vm.toast = "PDF asociado a «${vm.funPieceTitle(recent)}»."
                } else pendingPdf = uri
            }
            ScoreFileKind.OTHER -> vm.toast = "«$name» no es un MIDI, un MusicXML ni un PDF; no se puede importar."
        }
    }

    val web = remember {
        WebView(ctx).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.loadWithOverviewMode = true
            settings.useWideViewPort = true
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView, newProgress: Int) { progress = newProgress }
            }
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val s = request.url.scheme ?: return true
                    return s != "http" && s != "https"   // enlaces a otras apps (intent:, market:...) se ignoran
                }
                override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                    canGoBack = view.canGoBack()
                    found = emptyList(); foundOn = null
                    // Las webs modernas cargan el contenido poco a poco: se revisa varias veces.
                    for (d in listOf(1500L, 4000L, 8000L)) view.postDelayed({ if (view.url == url) view.evaluateJavascript(SCAN_JS, null) }, d)
                }
                override fun onPageFinished(view: WebView, url: String?) { view.evaluateJavascript(SCAN_JS, null) }
            }
            // Descargas hechas con blob: o data: (las genera la propia página): se leen con JavaScript.
            addJavascriptInterface(object {
                @JavascriptInterface fun file(name: String, base64: String) {
                    val bytes = runCatching { Base64.decode(base64, Base64.DEFAULT) }.getOrNull() ?: return
                    post { busy = null; handle(name, bytes) }
                }
                @JavascriptInterface fun error(msg: String) { post { busy = null; vm.toast = "No se pudo descargar: $msg" } }
                @JavascriptInterface fun found(pageUrl: String, json: String) {
                    val list = parseFound(json)
                    post {
                        if (pageUrl != this@apply.url) return@post
                        found = list; foundOn = pageUrl
                        // Pregunta sola la primera vez que una página tiene descargas.
                        if (list.any { !it.isPdf } && askedFor.add(pageUrl)) showChooser = true
                    }
                }
                @JavascriptInterface fun clickFailed(msg: String) { post { busy = null; vm.toast = msg } }
            }, "PianoPRO")
            setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
                val name = URLUtil.guessFileName(url, contentDisposition, mimeType)
                busy = "Descargando $name…"
                if (url.startsWith("blob:") || url.startsWith("data:")) {
                    val js = """
                        (function(){fetch(${jsString(url)}).then(r=>r.blob()).then(b=>{var f=new FileReader();
                        f.onload=function(){PianoPRO.file(${jsString(name)}, f.result.split(',')[1]);};f.readAsDataURL(b);})
                        .catch(e=>PianoPRO.error(String(e)));})();
                    """.trimIndent()
                    evaluateJavascript(js, null)
                } else {
                    val referer = this.url
                    scope.launch {
                        val res = withContext(Dispatchers.IO) { runCatching { download(url, userAgent, referer) } }
                        busy = null
                        res.onSuccess { handle(name, it) }.onFailure { vm.toast = "No se pudo descargar: ${it.message}" }
                    }
                }
            }
            loadUrl(browserStartUrl ?: SITES.first().second)
            browserStartUrl = null
        }
    }
    DisposableEffect(Unit) { onDispose { multi.cancel(); web.stopLoading(); web.destroy() } }

    fun runSearch() {
        val q = query.trim()
        if (q.isEmpty()) return
        keyboard?.hide()
        multi.search(q)
        showResults = true
    }
    BackHandler(enabled = canGoBack) { web.goBack() }

    fun startDownload(f: Found) {
        showChooser = false
        busy = "Descargando ${f.label}…"
        if (f.museScoreFormat != null) {
            // Flujo normal de MuseScore: se pulsa su botón «Descargar» y luego el formato elegido.
            // Si la partitura requiere cuenta PRO o se ha llegado al límite diario, MuseScore lo indicará en la página.
            web.evaluateJavascript(clickMuseScoreJs(f.museScoreFormat), null)
            web.postDelayed({ if (busy?.startsWith("Descargando") == true) busy = null }, 15000)
        } else if (f.nav) {
            // Enlaces que pasan por una página intermedia de la web (aviso, espera...): se abren en el navegador
            // y la descarga final llega igual a PianoPRO.
            web.loadUrl(f.url)
            web.postDelayed({ if (busy?.startsWith("Descargando") == true) busy = null }, 15000)
        } else {
            val referer = web.url
            val ua = web.settings.userAgentString
            scope.launch {
                val res = withContext(Dispatchers.IO) { runCatching { download(f.url, ua, referer) } }
                busy = null
                res.onSuccess { handle(f.fileName, it) }.onFailure { vm.toast = "No se pudo descargar: ${it.message}" }
            }
        }
    }

    /** Descarga varias cosas seguidas: primero la partitura (MIDI/MusicXML) y después el PDF, que se asocia a ella. */
    fun startDownloads(list: List<Found>) {
        showChooser = false
        val ordered = list.sortedBy { if (it.isPdf) 1 else 0 }
        scope.launch {
            for ((k, f) in ordered.withIndex()) {
                startDownload(f)
                if (k < ordered.size - 1) {
                    // Espera a que termine esta descarga antes de la siguiente (máx. 20 s).
                    var waited = 0
                    kotlinx.coroutines.delay(600)
                    while (busy != null && waited < 20000) { kotlinx.coroutines.delay(250); waited += 250 }
                    kotlinx.coroutines.delay(800)
                }
            }
        }
    }

    PScaffold(vm, "Buscar partituras", scroll = false) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = query, onValueChange = { query = it }, singleLine = true, modifier = Modifier.weight(1f),
                placeholder = { Text("Buscar canción en todas las webs") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { runSearch() }))
            Button(onClick = { runSearch() }) { Text("Buscar") }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (multi.hits.isNotEmpty() || multi.running) {
                if (showResults) TextButton(onClick = { showResults = false }) { Text("Ver la web") }
                else Button(onClick = { showResults = true }) { Text("Resultados (${multi.hits.size})") }
            }
            TextButton(onClick = { showResults = false; if (web.canGoBack()) web.goBack() }, enabled = canGoBack) { Text("‹ Atrás") }
            TextButton(onClick = { showResults = false; web.reload() }) { Text("Recargar") }
            for ((label, url) in SITES) TextButton(onClick = { showResults = false; web.loadUrl(url) }) { Text(label) }
        }
        if (busy != null) Text(busy!!, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 4.dp))
        if (progress in 1..99 || busy != null) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (found.isNotEmpty()) Surface(color = Color(0xFFFFF3D6), modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (found.size == 1) "Esta página tiene 1 descarga: ${found[0].label}" else "Esta página tiene ${found.size} descargas para PianoPRO",
                    style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Button(onClick = { showChooser = true }) { Text("Descargar") }
            }
        }
        androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
            AndroidView(factory = { web }, modifier = Modifier.matchParentSize())
            // Navegadores ocultos de la búsqueda (no se ven; solo leen las páginas de resultados).
            AndroidView(factory = { searchHolder }, modifier = Modifier.size(1.dp).alpha(0f))
            if (showResults) SearchResults(multi, Modifier.matchParentSize()) { hit ->
                showResults = false
                web.loadUrl(hit.url)
            }
        }
    }

    if (showChooser && found.isNotEmpty()) {
        // Por defecto: la primera partitura (MIDI/MusicXML) y el primer PDF.
        val chosen = remember(found) {
            androidx.compose.runtime.mutableStateListOf<Int>().apply {
                found.indexOfFirst { !it.isPdf }.takeIf { it >= 0 }?.let { add(it) }
                found.indexOfFirst { it.isPdf }.takeIf { it >= 0 }?.let { add(it) }
            }
        }
        AlertDialog(onDismissRequest = { showChooser = false },
            title = { Text("¿Descargar a tu biblioteca?") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text("He encontrado esto en la página. Marca lo que quieres: el PDF se asocia a la canción que descargues con él.", style = MaterialTheme.typography.bodySmall)
                    found.forEachIndexed { i, f ->
                        fun toggle() { if (i in chosen) chosen.remove(i) else chosen.add(i) }
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { toggle() }) {
                            androidx.compose.material3.Checkbox(checked = i in chosen, onCheckedChange = { toggle() })
                            Column {
                                Text(f.label)
                                if (f.detail.isNotBlank()) Text(f.detail, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                            }
                        }
                    }
                    if (found.any { it.museScoreFormat != null })
                        Text("MuseScore pide haber iniciado sesión; algunas partituras son solo para cuentas PRO y hay un máximo de descargas al día.",
                            style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                }
            },
            confirmButton = { Button(enabled = chosen.isNotEmpty(), onClick = { startDownloads(chosen.sorted().map { found[it] }) }) { Text("Descargar") } },
            dismissButton = { TextButton(onClick = { showChooser = false }) { Text("Ahora no") } })
    }

    // PDF descargado sin canción reciente: se pregunta a cuál asociarlo.
    pendingPdf?.let { uri ->
        val pieces = vm.store.currentUser?.funPieces.orEmpty().sortedByDescending { it.addedAt }
        AlertDialog(onDismissRequest = { pendingPdf = null },
            title = { Text("¿A qué canción asocio este PDF?") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    if (pieces.isEmpty()) Text("Aún no tienes canciones en el modo diversión. Descarga primero el MIDI o el MusicXML.")
                    for (p in pieces.take(30)) TextButton(onClick = {
                        vm.store.setFunPdf(p.id, uri); vm.toast = "PDF asociado a «${p.title}»."; pendingPdf = null
                    }, modifier = Modifier.fillMaxWidth()) { Text(p.title, modifier = Modifier.fillMaxWidth()) }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { pendingPdf = null }) { Text("Cancelar") } })
    }
}

/** Una descarga encontrada en la página. */
data class Found(val label: String, val detail: String, val url: String, val fileName: String, val museScoreFormat: String?, val nav: Boolean = false) {
    val isPdf: Boolean get() = label.startsWith("PDF")
}

private fun parseFound(json: String): List<Found> = runCatching {
    val arr = org.json.JSONArray(json)
    (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        Found(o.optString("label"), o.optString("detail"), o.optString("url"), o.optString("file", "partitura"), o.optString("ms").ifBlank { null }, o.optBoolean("nav"))
    }
}.getOrDefault(emptyList())

/** Lista única con los resultados de todas las webs, intercalados (el primero de cada web, luego el segundo...). */
@Composable
private fun SearchResults(multi: MultiSearch, modifier: Modifier, onOpen: (SearchHit) -> Unit) {
    val names = SEARCH_SITE_NAMES
    val sorted = multi.hits.sortedWith(compareBy<SearchHit>({ it.rank }, { names.indexOf(it.site) }))
    Surface(modifier, color = MaterialTheme.colorScheme.background) {
        androidx.compose.foundation.lazy.LazyColumn(
            contentPadding = androidx.compose.foundation.layout.PaddingValues(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val answered = names.count { multi.status[it] != SiteState.SEARCHING }
                    if (multi.running) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        androidx.compose.material3.CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("Buscando «${multi.query}» en todas las webs… ($answered de ${names.size} han respondido)", style = MaterialTheme.typography.bodyMedium)
                    } else Text("${sorted.size} resultados para «${multi.query}»", style = MaterialTheme.typography.titleSmall)
                    Text(names.joinToString(" · ") { n ->
                        n + ": " + when (multi.status[n]) {
                            SiteState.SEARCHING -> "…"
                            SiteState.DONE -> "${multi.counts[n] ?: 0}"
                            SiteState.FAILED -> "sin respuesta"
                            null -> "-"
                        }
                    }, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                    if (!multi.running && sorted.isEmpty())
                        Text("No he encontrado nada. Prueba con otras palabras (por ejemplo el compositor y el título) o entra en una web con los botones de arriba.")
                    else Text("Toca un resultado para abrirlo; desde su página puedes descargar el MIDI, el MusicXML o el PDF a tu biblioteca.",
                        style = MaterialTheme.typography.bodySmall)
                }
            }
            items(sorted.size, key = { sorted[it].site + "|" + sorted[it].url }) { i ->
                val h = sorted[i]
                Surface(color = Color.White, shape = MaterialTheme.shapes.medium, tonalElevation = 1.dp, shadowElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth().clickable { onOpen(h) }) {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text(h.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2)
                        Text(listOf(h.site, h.detail).filter { it.isNotBlank() }.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall, color = Color.Gray, maxLines = 2)
                    }
                }
            }
        }
    }
}

/**
 * Busca en la página: enlaces directos a MIDI/MusicXML (Mutopia y otras webs) y, si es una partitura
 * de MuseScore, sus formatos MIDI y MusicXML (que se descargan con el botón propio de MuseScore).
 */
private const val SCAN_JS = """
(function(){
  try {
    var out = [], seen = {};
    var links = document.querySelectorAll('a[href]');
    for (var i = 0; i < links.length; i++) {
      var h = links[i].href; if (!h || seen[h]) continue;
      var m = h.split('#')[0].split('?')[0].match(/\.(mid|midi|kar|mxl|musicxml|xml|pdf)$/i);
      var file;
      if (m) file = decodeURIComponent(h.split('#')[0].split('?')[0].split('/').pop());
      else {
        // Webs que descargan con direcciones tipo /download/mid/123 (NinSheetMusic y otras).
        m = h.match(/\/download\/(mid|midi|mxl|musicxml|pdf)(\/|\?|$)/i);
        if (!m) continue;
        var row0 = links[i].closest('li,tr,article,div');
        var name0 = row0 ? ((row0.querySelector('h1,h2,h3,h4,strong,b') || {}).textContent || '') : '';
        name0 = (name0 || document.title.split(' - ')[0] || 'partitura').trim().replace(/\s+/g, ' ').slice(0, 70);
        file = name0 + (/mid/i.test(m[1]) ? '.mid' : /pdf/i.test(m[1]) ? '.pdf' : '.mxl');
      }
      if (/^xml$/i.test(m[1]) && /sitemap|feed|rss|atom|oembed|opensearch/i.test(h)) continue;
      seen[h] = 1;
      var ext = m[1].toLowerCase();
      var kind = (ext == 'mid' || ext == 'midi' || ext == 'kar') ? 'MIDI' : ext == 'pdf' ? 'PDF' : 'MusicXML';
      var txt = (links[i].textContent || '').trim().replace(/\s+/g, ' ').slice(0, 60);
      out.push({label: kind + ' · ' + file, detail: txt && txt != file ? txt : '', url: h, file: file});
      if (out.length >= 30) break;
    }
    // Enlaces cuyo texto es un fichero MIDI/MusicXML aunque la dirección no lo sea (IMSLP y similares).
    for (var j = 0; j < links.length && out.length < 40; j++) {
      var a = links[j], h2 = a.href; if (!h2 || seen[h2]) continue;
      var t2 = (a.textContent || '').trim().replace(/\s+/g, ' ');
      var m2 = t2.match(/([^\s\/]+\.(mid|midi|kar|mxl|musicxml))\b/i);
      var near = '';
      if (!m2) { var row = a.closest('div,li,tr,p'); near = row ? (row.textContent || '').replace(/\s+/g, ' ') : ''; if (near.length > 300) near = ''; }
      var isImslpFile = /imslp\.org/.test(location.hostname) && /Special:ImagefromIndex|\/images\//.test(h2);
      if (!m2 && !(isImslpFile && /\b(midi|musicxml|mxl)\b/i.test(near))) continue;
      seen[h2] = 1;
      var kind2 = m2 ? (/mid|kar/i.test(m2[2]) ? 'MIDI' : 'MusicXML') : (/midi/i.test(near) ? 'MIDI' : 'MusicXML');
      var file2 = m2 ? m2[1] : (document.title.split(' - ')[0] + (kind2 == 'MIDI' ? '.mid' : '.mxl'));
      out.push({label: kind2 + ' · ' + file2, detail: (near || t2).slice(0, 80), url: h2, file: file2, nav: true});
    }
    if (/(^|\.)musescore\.com$/.test(location.hostname) && /\/scores\/\d+/.test(location.pathname)) {
      var t = (document.querySelector('h1') || {}).textContent || document.title || 'Partitura';
      t = t.trim().replace(/\s+/g, ' ').slice(0, 80);
      out.unshift({label: 'PDF (MuseScore)', detail: t, url: location.href, file: t + '.pdf', ms: 'PDF'});
      out.unshift({label: 'MusicXML (MuseScore)', detail: t, url: location.href, file: t + '.mxl', ms: 'MusicXML'});
      out.unshift({label: 'MIDI (MuseScore)', detail: t, url: location.href, file: t + '.mid', ms: 'MIDI'});
    }
    PianoPRO.found(location.href, JSON.stringify(out));
  } catch (e) {}
})();
"""

/** Pulsa el botón «Descargar» de MuseScore y, en la ventana que abre, el formato pedido. */
private fun clickMuseScoreJs(format: String) = """
(function(){
  var want = ${jsString(format)};
  function vis(e){ var r = e.getBoundingClientRect(); return r.width > 0 && r.height > 0; }
  function txt(e){ return (e.textContent || e.getAttribute('aria-label') || '').trim().replace(/\s+/g,' '); }
  function clickables(){ return Array.prototype.slice.call(document.querySelectorAll('button,a,[role=button],[role=menuitem],label,div[tabindex]')).filter(vis); }
  var dl = clickables().filter(function(e){ var s = txt(e).toLowerCase(); return s == 'download' || s == 'descargar' || /^(download|descargar)\b/.test(s) && s.length < 30; })[0];
  if (!dl) { PianoPRO.clickFailed('No encuentro el botón «Descargar» de MuseScore. Pulsa tú en Descargar y elige ' + want + ': PianoPRO lo importará igualmente.'); return; }
  dl.click();
  var tries = 0;
  var iv = setInterval(function(){
    tries++;
    var re = want == 'MIDI' ? /^midi\b/i : want == 'PDF' ? /^pdf\b/i : /^musicxml\b/i;
    var opt = clickables().filter(function(e){ return re.test(txt(e)) && txt(e).length < 40; });
    if (opt.length) { clearInterval(iv); opt[opt.length - 1].click(); return; }
    if (tries > 25) { clearInterval(iv); PianoPRO.clickFailed('MuseScore no ofrece ' + want + ' para esta partitura (puede que sea solo para cuentas PRO o que hayas llegado al límite diario). Mira la ventana de MuseScore.'); }
  }, 300);
})();
"""

private fun jsString(s: String) = "'" + s.replace("\\", "\\\\").replace("'", "\\'") + "'"

/** Descarga con las cookies de la sesión del navegador (la sesión iniciada en MuseScore). */
private fun download(url: String, userAgent: String, referer: String?): ByteArray {
    var u = url
    repeat(5) {
        val c = URL(u).openConnection() as HttpURLConnection
        c.instanceFollowRedirects = false
        c.connectTimeout = 20000; c.readTimeout = 60000
        c.setRequestProperty("User-Agent", userAgent)
        CookieManager.getInstance().getCookie(u)?.let { c.setRequestProperty("Cookie", it) }
        if (referer != null) c.setRequestProperty("Referer", referer)
        val code = c.responseCode
        if (code in 300..399) {
            val loc = c.getHeaderField("Location") ?: error("redirección sin destino")
            u = URL(URL(u), loc).toString(); c.disconnect(); return@repeat
        }
        if (code != 200) error("el servidor respondió $code")
        val bytes = c.inputStream.use { it.readBytes() }
        c.disconnect()
        if (bytes.size > 20_000_000) error("fichero demasiado grande")
        return bytes
    }
    error("demasiadas redirecciones")
}

/** Qué tipo de fichero es una descarga, por su contenido. */
enum class ScoreFileKind {
    SCORE, PDF, OTHER;
    companion object {
        fun of(name: String, b: ByteArray): ScoreFileKind {
            val head = String(b, 0, minOf(b.size, 400), Charsets.ISO_8859_1)
            return when {
                head.startsWith("MThd") || head.startsWith("RIFF") -> SCORE
                com.pianopro.core.musicxml.MscxReader.looksLikeMuseScore(b) -> SCORE
                head.startsWith("PK") && (name.lowercase().endsWith(".mxl") || String(b, 0, minOf(b.size, 2000), Charsets.ISO_8859_1).contains("META-INF")) -> SCORE
                head.startsWith("%PDF") -> PDF
                head.contains("<?xml") || head.contains("<score-partwise") || head.contains("<!DOCTYPE score") ->
                    if (String(b, 0, minOf(b.size, 4000), Charsets.UTF_8).contains("score-partwise") || String(b, 0, minOf(b.size, 4000), Charsets.UTF_8).contains("score-timewise")) SCORE else OTHER
                else -> OTHER
            }
        }
    }
}
