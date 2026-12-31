package com.pianopro.app.ui.screens

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Un resultado de la búsqueda conjunta: una página (o fichero) de una de las webs de partituras. */
data class SearchHit(val site: String, val title: String, val detail: String, val url: String, val rank: Int)

enum class SiteState { SEARCHING, DONE, FAILED }

private data class Raw(val title: String, val detail: String, val url: String)

/**
 * Cómo se busca en cada web:
 *  - http: se llama directamente a su buscador (Mutopia) o a su API (IMSLP).
 *  - list: se abre su página de resultados en un navegador oculto y se recogen los enlaces que cumplen [pattern] (MuseScore).
 *  - match: se abre una página índice y se recogen los enlaces cuyo texto contiene las palabras buscadas (mfiles).
 *  - crawl: como match, pero además se leen las subpáginas del índice (todas, o las que coinciden con alguna palabra).
 *  - fill: se abre la web, se escribe la búsqueda en su propio buscador y se recogen los resultados.
 */
private class SiteSearch(
    val name: String,
    val host: String,
    val url: (String) -> String,
    val mode: String,
    val pattern: String? = null,
    val crawl: String? = null,
    val crawlMax: Int = 0,
    val http: ((String, String) -> List<Raw>)? = null,
)

private fun enc(q: String) = URLEncoder.encode(q, "UTF-8")

/** Mismo orden que las webs seleccionables del navegador. */
private val SEARCH_SITES = listOf(
    SiteSearch("MuseScore", "musescore.com", { "https://musescore.com/sheetmusic?text=" + enc(it) }, "list", pattern = "/scores/\\d+/?$"),
    SiteSearch("Mutopia", "mutopiaproject.org", { "" }, "http", http = ::searchMutopia),
    SiteSearch("piano-midi.de", "piano-midi.de", { "http://piano-midi.de/midi_files.htm" }, "crawl", crawl = "all", crawlMax = 40),
    SiteSearch("Kunst der Fuge", "kunstderfuge.com", { "https://www.kunstderfuge.com/" }, "crawl", crawl = "any", crawlMax = 6),
    SiteSearch("IMSLP", "imslp.org", { "" }, "http", http = ::searchImslp),
    SiteSearch("Free-scores", "free-scores.com", { "https://www.free-scores.com/" }, "fill"),
    SiteSearch("mfiles", "mfiles.co.uk", { "https://www.mfiles.co.uk/sheet-music-classical.htm" }, "match"),
    SiteSearch("NinSheetMusic", "ninsheetmusic.org", { "https://www.ninsheetmusic.org/browse" }, "fill"),
)

val SEARCH_SITE_NAMES: List<String> get() = SEARCH_SITES.map { it.name }

/**
 * Busca a la vez en todas las webs de partituras y junta los enlaces en una sola lista.
 * Las webs que solo funcionan en un navegador de verdad (protección anti-robots, páginas hechas con JavaScript)
 * se abren en navegadores ocultos dentro de [holder].
 */
class MultiSearch(private val ctx: Context, private val holder: FrameLayout, private val scope: CoroutineScope) {
    val hits = mutableStateListOf<SearchHit>()
    val status = mutableStateMapOf<String, SiteState>()
    val counts = mutableStateMapOf<String, Int>()
    var query by mutableStateOf("")
        private set
    private var gen = 0
    private val webs = mutableListOf<WebView>()
    private val jobs = mutableListOf<Job>()
    private val userAgent by lazy { runCatching { WebSettings.getDefaultUserAgent(ctx) }.getOrDefault("Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36") }

    val running: Boolean get() = status.values.any { it == SiteState.SEARCHING }

    fun search(q: String) {
        cancel()
        val g = gen
        query = q
        hits.clear(); status.clear(); counts.clear()
        for (s in SEARCH_SITES) {
            status[s.name] = SiteState.SEARCHING
            val http = s.http
            if (http != null) {
                jobs += scope.launch {
                    val r = withContext(Dispatchers.IO) { runCatching { http(q, userAgent) } }
                    finish(g, s.name, r.getOrDefault(emptyList()), r.isFailure)
                }
            } else startWeb(s, q, g)
        }
    }

    /** Detiene la búsqueda en curso (los resultados ya encontrados se quedan). */
    fun cancel() {
        gen++
        jobs.forEach { it.cancel() }; jobs.clear()
        webs.toList().forEach { destroy(it) }
        for ((k, v) in status.toMap()) if (v == SiteState.SEARCHING) status[k] = SiteState.FAILED
    }

    private fun destroy(w: WebView) {
        webs.remove(w)
        runCatching { w.stopLoading(); holder.removeView(w); w.destroy() }
    }

    private fun finish(g: Int, site: String, list: List<Raw>, failed: Boolean) {
        if (g != gen || status[site] != SiteState.SEARCHING) return
        val seen = HashSet<String>()
        val clean = list.filter { it.url.isNotBlank() && it.title.isNotBlank() && seen.add(it.url) }.take(MAX_PER_SITE)
        clean.forEachIndexed { i, r -> hits += SearchHit(site, r.title, r.detail, r.url, i) }
        counts[site] = clean.size
        status[site] = if (failed && clean.isEmpty()) SiteState.FAILED else SiteState.DONE
    }

    @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
    private fun startWeb(s: SiteSearch, q: String, g: Int) {
        val w = WebView(ctx)
        w.settings.javaScriptEnabled = true
        w.settings.domStorageEnabled = true
        w.settings.loadWithOverviewMode = true
        w.settings.useWideViewPort = true
        w.settings.blockNetworkImage = s.mode != "fill"   // sin imágenes va más rápido (las webs con comprobación anti-robots las necesitan)
        holder.addView(w, FrameLayout.LayoutParams(1080, 1800))
        webs += w
        var phase = if (s.mode == "fill") "fill" else s.mode
        var best: List<Raw> = emptyList()
        var lastSize = -1
        var done = false
        fun end(failed: Boolean) {
            if (done) return
            done = true
            finish(g, s.name, best, failed)
            w.post { destroy(w) }
        }
        w.addJavascriptInterface(object {
            @JavascriptInterface fun log(msg: String) { android.util.Log.d("PianoSearch", "${s.name}: $msg") }
            @JavascriptInterface fun filled() { w.post { if (phase == "fill") phase = "match" } }
            @JavascriptInterface fun results(json: String, last: Boolean) {
                val list = parseRaw(json)
                w.post {
                    if (done) return@post
                    if (list.size >= best.size) best = list
                    // Se termina cuando la web ha dicho su última palabra o los resultados ya no cambian.
                    if (last || (list.isNotEmpty() && list.size == lastSize)) end(false)
                    lastSize = list.size
                }
            }
        }, "PianoSearch")
        w.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val sc = request.url.scheme ?: return true
                return sc != "http" && sc != "https"
            }
            override fun onPageFinished(view: WebView, url: String?) {
                if (done) return
                val cfg = JSONObject()
                    .put("q", q).put("host", s.host).put("mode", phase).put("max", MAX_PER_SITE)
                    .put("pattern", s.pattern ?: "").put("crawl", s.crawl ?: "").put("crawlMax", s.crawlMax)
                view.evaluateJavascript("($SEARCH_JS)($cfg);", null)
            }
        }
        w.loadUrl(s.url(q))
        jobs += scope.launch { delay(SITE_TIMEOUT_MS); if (g == gen) end(true) }
    }

    companion object {
        const val MAX_PER_SITE = 15
        const val SITE_TIMEOUT_MS = 25_000L
    }
}

private fun parseRaw(json: String): List<Raw> = runCatching {
    val arr = JSONArray(json)
    (0 until arr.length()).map { i -> arr.getJSONObject(i).let { Raw(it.optString("title"), it.optString("detail"), it.optString("url")) } }
}.getOrDefault(emptyList())

private fun httpGet(url: String, userAgent: String): String {
    val c = URL(url).openConnection() as HttpURLConnection
    c.connectTimeout = 15000; c.readTimeout = 20000
    c.setRequestProperty("User-Agent", userAgent)
    c.setRequestProperty("Accept-Language", "es-ES,es;q=0.9,en;q=0.8")
    try {
        if (c.responseCode != 200) error("respuesta ${c.responseCode}")
        val bytes = c.inputStream.use { it.readBytes() }
        // Algunas webs dicen UTF-8 pero mandan Latin-1 (Mutopia): si no es UTF-8 válido se lee como Windows-1252.
        return runCatching {
            Charsets.UTF_8.newDecoder().onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                .decode(java.nio.ByteBuffer.wrap(bytes)).toString()
        }.getOrElse { String(bytes, charset("windows-1252")) }
    } finally { c.disconnect() }
}

internal fun unhtml(s: String) = android.text.Html.fromHtml(s, android.text.Html.FROM_HTML_MODE_LEGACY).toString().replace(Regex("\\s+"), " ").trim()

/** Buscador de Mutopia: tabla con título, compositor, instrumento y enlace a la ficha (con MIDI y PDF). Primero las de piano. */
private fun searchMutopia(q: String, ua: String): List<Raw> {
    val html = httpGet("https://www.mutopiaproject.org/cgibin/make-table.cgi?searchingfor=" + enc(q), ua)
    // Cada pieza va en su propia tabla «result-table».
    return html.split("result-table").drop(1).mapNotNull { chunk ->
        val title = Regex("<td>([^<]+)</td>").find(chunk)?.groupValues?.get(1) ?: return@mapNotNull null
        val id = Regex("piece-info\\.cgi\\?id=(\\d+)").find(chunk)?.groupValues?.get(1) ?: return@mapNotNull null
        val by = Regex("<td>by ([^<]*)</td>").find(chunk)?.groupValues?.get(1)?.let { unhtml(it) }.orEmpty()
        val instr = Regex("<td>(for [^<]*)</td>").find(chunk)?.groupValues?.get(1)?.let { unhtml(it) }.orEmpty()
        Raw(unhtml(title), listOf(by, instr).filter { it.isNotBlank() }.joinToString(" · "),
            "https://www.mutopiaproject.org/cgibin/piece-info.cgi?id=$id")
    }.sortedBy { if (it.detail.contains("piano", ignoreCase = true)) 0 else 1 }
}

/** API de IMSLP (MediaWiki): obras cuyo título o ficha contiene la búsqueda. */
private fun searchImslp(q: String, ua: String): List<Raw> {
    val json = JSONObject(httpGet("https://imslp.org/api.php?action=query&list=search&format=json&srnamespace=0&srlimit=20&srsearch=" + enc(q), ua))
    val arr = json.optJSONObject("query")?.optJSONArray("search") ?: return emptyList()
    return (0 until arr.length()).map { arr.getJSONObject(it) }.map { o ->
        val snippet = unhtml(o.optString("snippet"))
        val redirect = Regex("#REDIRECT \\[\\[([^\\]]+)]]").find(snippet)?.groupValues?.get(1)
        val title = redirect ?: o.optString("title")
        Raw(title, "Partituras en PDF (algunas con MIDI)", "https://imslp.org/wiki/" + android.net.Uri.encode(title.replace(' ', '_'), "_(),'"))
    }
}

/** Se ejecuta en cada página de los navegadores ocultos; recibe la configuración de la web y la búsqueda. */
private const val SEARCH_JS = """
function(cfg){
  try {
    var STOP = {de:1,la:1,el:1,los:1,las:1,del:1,y:1,en:1,the:1,of:1,and:1,for:1,a:1,'in':1,le:1,les:1,des:1,et:1,der:1,die:1,das:1,und:1,von:1};
    function norm(s){ return (s||'').normalize('NFD').replace(/[̀-ͯ]/g,'').toLowerCase().replace(/ß/g,'ss').replace(/[^a-z0-9]+/g,' ').trim(); }
    var toks = norm(cfg.q).split(' ').filter(function(t){ return t && !STOP[t]; });
    if (!toks.length) toks = norm(cfg.q).split(' ').filter(Boolean);
    function all(t){ t = ' ' + t + ' '; for (var i = 0; i < toks.length; i++) if (t.indexOf(toks[i]) < 0) return false; return toks.length > 0; }
    function any(t){ for (var i = 0; i < toks.length; i++) if (toks[i].length > 2 && t.indexOf(toks[i]) >= 0) return true; return false; }
    function clean(s){ return (s||'').replace(/\s+/g,' ').trim(); }
    function txt(e){ return clean(e ? (e.innerText || e.textContent) : ''); }
    PianoSearch.log('page ' + cfg.mode + ' ' + location.href + ' title=' + document.title);
    function challenge(){
      return /just a moment|un momento|attention required|checking your|verify you|verificaci|captcha/i.test(document.title) ||
        !!document.querySelector('#challenge-form,.cf-turnstile,#cf-wrapper,iframe[src*="challenges.cloudflare"],#turnstile-form');
    }
    function send(out, last){ PianoSearch.results(JSON.stringify(out), !!last); }
    function heading(el){
      for (var up = 0; el && up < 5; up++, el = el.parentElement) {
        var s = el.previousElementSibling, n = 0;
        while (s && n < 40) { if (/^H[1-4]$/.test(s.tagName)) return clean(s.textContent).slice(0, 80); s = s.previousElementSibling; n++; }
      }
      return '';
    }
    function kindOf(path){
      var m = path.match(/\.(mid|midi|kar|mxl|musicxml|xml|pdf|zip)$/i);
      if (!m) return '';
      var e = m[1].toLowerCase();
      return (e == 'mid' || e == 'midi' || e == 'kar') ? 'MIDI' : e == 'pdf' ? 'PDF' : e == 'zip' ? 'ZIP' : 'MusicXML';
    }
    var re = cfg.pattern ? new RegExp(cfg.pattern, 'i') : null;
    // Texto más largo de los enlaces que llevan al mismo sitio (en MuseScore el título está en uno de ellos).
    function longest(doc, base){
      var m = {}, as = doc.querySelectorAll('a[href]');
      for (var i = 0; i < as.length; i++) {
        var h; try { var u = new URL(as[i].getAttribute('href'), base); u.hash = ''; h = u.href; } catch (e) { continue; }
        var t = txt(as[i]) || clean(as[i].getAttribute('title') || as[i].getAttribute('aria-label'));
        if (t.length <= 150 && (!m[h] || t.length > m[h].length)) m[h] = t;
      }
      return m;
    }
    function extract(doc, base, out, st, ctx){
      ctx = ctx || '';
      var as = doc.querySelectorAll('a[href]');
      var lt = re ? longest(doc, base) : {};
      for (var i = 0; i < as.length && out.length < cfg.max; i++) {
        var a = as[i], raw = a.getAttribute('href');
        if (!raw || /^(#|javascript:|mailto:)/i.test(raw)) continue;
        var u; try { u = new URL(raw, base); } catch (e) { continue; }
        if (!/^https?:$/.test(u.protocol) || !(u.hostname == cfg.host || u.hostname.slice(-cfg.host.length - 1) == '.' + cfg.host)) continue;
        u.hash = ''; var href = u.href;
        if (href == base || st.seen[href]) continue;
        if (/search|buscar|recherche|login|signin|register|account|cart|basket/i.test(u.pathname + u.search) && !re) continue;
        if (re && !re.test(u.pathname)) continue;
        var text = txt(a) || clean(a.getAttribute('title') || a.getAttribute('aria-label'));
        var path = ''; try { path = decodeURIComponent(u.pathname.split('/').pop()); } catch (e) { path = u.pathname; }
        var kind = kindOf(path);
        var box = re ? (a.closest('article,li,[class*=result],[class*=score]') || a.parentElement) : a.closest('li,tr,dd,article,p');
        var boxText = box ? txt(box) : '';
        var title, detail;
        if (re) {
          var hd = a.querySelector('h1,h2,h3,h4') || (box && box.querySelector('h1,h2,h3,h4'));
          title = lt[href] || clean(hd ? hd.textContent : '') || text;
          if (!title || title.length < 2) continue;
          detail = boxText.replace(title, '').trim().slice(0, 90);
        } else {
          if (boxText.length > 250) boxText = '';
          var head = heading(box || a);
          if (!all(norm(ctx + ' ' + text + ' ' + boxText + ' ' + path.replace(/[-_.]/g, ' ') + ' ' + head))) continue;
          if (/^["\u201c\u00ab].*["\u201d\u00bb]$/.test(text) || norm(text) == norm(cfg.q)) continue;
          var fromLink = text.length > 2 && !/^(details|print|download|descargar|more|info|here|aqui|\u266b)$/i.test(text);
          var base0 = fromLink ? text : (boxText || text || path);
          base0 = base0.replace(/\s*(Details|Print|Download|Descargar)\b.*$/i, '').trim() || text || path;
          if (fromLink && head && base0.length < 25 && norm(head).indexOf(norm(base0)) >= 0) title = head;
          else if (fromLink && head && base0.length < 25) title = head + ' \u00b7 ' + base0;
          else title = base0;
          title = title.slice(0, 110);
          detail = [ctx.replace(/[,;:]+$/, ''), head && title.indexOf(head) < 0 ? head : '', kind].filter(Boolean).join(' \u00b7 ');
        }
        st.seen[href] = 1;
        // Un resultado por fila: mejor la ficha o el MIDI/MusicXML que el PDF.
        var k = box ? st.boxes.indexOf(box) : -1;
        if (k >= 0) {
          if (st.kinds[k] == 'PDF' && kind != 'PDF') { out[k].url = href; out[k].detail = detail; st.kinds[k] = kind; }
          continue;
        }
        st.boxes.push(box); st.kinds.push(kind);
        out.push({title: title, detail: detail, url: href});
      }
    }
    function state(){ return {seen: {}, boxes: [], kinds: []}; }
    function loop(){
      var ticks = [0, 1500, 3500, 6500, 10000];
      ticks.forEach(function(t, i){
        setTimeout(function(){
          if (challenge()) return;
          var out = []; extract(document, location.href, out, state()); send(out, i == ticks.length - 1);
        }, t);
      });
    }
    function decode(buf){
      try { return new TextDecoder('utf-8', {fatal: true}).decode(buf); } catch (e) { return new TextDecoder('windows-1252').decode(buf); }
    }
    function crawl(){
      if (challenge()) return;
      var out = [], st = state(), links = [], seenL = {};
      extract(document, location.href, out, st);
      var as = document.querySelectorAll('a[href]');
      for (var i = 0; i < as.length && links.length < cfg.crawlMax; i++) {
        var u; try { u = new URL(as[i].getAttribute('href'), location.href); } catch (e) { continue; }
        u.hash = '';
        if (u.hostname != location.hostname || !/\.html?$/i.test(u.pathname) || u.href == location.href || seenL[u.href]) continue;
        var name = ''; try { name = decodeURIComponent(u.pathname.split('/').pop()); } catch (e) {}
        if (cfg.crawl == 'any' && !any(norm(as[i].textContent + ' ' + name.replace(/[-_.]/g, ' ')))) continue;
        seenL[u.href] = 1; links.push({u: u.href, t: clean(as[i].textContent)});
      }
      var pending = links.length;
      PianoSearch.log('crawl ' + location.href + ' title=' + document.title + ' anchors=' + as.length + ' links=' + links.length);
      if (!pending) { send(out, true); return; }
      links.forEach(function(lk){
        var l = lk.u;
        fetch(l, {credentials: 'include'}).then(function(r){ return r.arrayBuffer(); }).then(function(b){
          var d = new DOMParser().parseFromString(decode(b), 'text/html');
          var n0 = out.length; extract(d, l, out, st, lk.t);
          PianoSearch.log('page ' + l + ' anchors=' + d.querySelectorAll('a[href]').length + ' found=' + (out.length - n0));
        }).catch(function(e){ PianoSearch.log('fail ' + l + ' ' + e); }).then(function(){ if (--pending == 0) send(out, true); });
      });
    }
    function vis(e){ var r = e.getBoundingClientRect(); return r.width > 0 && r.height > 0; }
    function fill(){
      if (challenge()) return;
      var sel = 'input[type=search],input[name=q],input[name=search],input[name=s],input[name=query],input[name=keyword],input[name=keywords],input[name=searchtext],input[placeholder*="earch"],input[placeholder*="usca"],input[aria-label*="earch"]';
      var ins = Array.prototype.slice.call(document.querySelectorAll(sel)).filter(function(e){ return e.type != 'hidden'; });
      var inp = ins.filter(vis)[0] || ins[0];
      if (!inp) { loop(); return; }
      PianoSearch.filled();
      var setter = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value').set;
      inp.focus(); setter.call(inp, cfg.q);
      inp.dispatchEvent(new Event('input', {bubbles: true})); inp.dispatchEvent(new Event('change', {bubbles: true}));
      setTimeout(function(){
        var f = inp.form;
        if (f) { try { if (f.requestSubmit) f.requestSubmit(); else f.submit(); } catch (e) { f.submit(); } }
        else ['keydown', 'keypress', 'keyup'].forEach(function(t){ inp.dispatchEvent(new KeyboardEvent(t, {key: 'Enter', code: 'Enter', keyCode: 13, which: 13, bubbles: true})); });
        setTimeout(loop, 2500);
      }, 400);
    }
    if (cfg.mode == 'fill') fill();
    else if (cfg.mode == 'crawl') crawl();
    else loop();
  } catch (e) { try { PianoSearch.results('[]', false); } catch (e2) {} }
}
"""
