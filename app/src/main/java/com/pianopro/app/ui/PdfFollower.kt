package com.pianopro.app.ui

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pianopro.core.model.Score
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File

/** Caja de un compás en una página del PDF (posiciones relativas 0-1). */
data class BarBox(val bar: Int, val page: Int, val x: Float, val y: Float, val w: Float, val h: Float)

/** Lo que se sabe del PDF de una pieza: en qué compás empieza cada página y, si se ha analizado, dónde está cada compás. */
class PdfMap(private val dir: File, private val key: String) {
    private val startsFile = File(dir, "$key.paginas")
    private val boxesFile = File(dir, "$key.compases.json")

    fun loadStarts(pages: Int, firstBar: Int, totalBars: Int): List<Int> {
        val saved = runCatching { startsFile.readText().split(',').map { it.trim().toInt() } }.getOrNull()
        if (saved != null && saved.size == pages) return saved
        boxes()?.let { b -> val st = (0 until pages).map { p -> b.filter { it.page == p }.minOfOrNull { it.bar } ?: -1 }
            if (st.none { it < 0 }) return st }
        // Sin datos: reparte los compases a partes iguales entre las páginas.
        return (0 until pages).map { i -> firstBar + Math.round(i * (totalBars - firstBar + 1).toDouble() / pages).toInt() }
    }
    fun saveStarts(st: List<Int>) { dir.mkdirs(); startsFile.writeText(st.joinToString(",")) }

    fun boxes(): List<BarBox>? = runCatching {
        val a = JSONArray(boxesFile.readText())
        (0 until a.length()).map { i -> a.getJSONObject(i).let { o ->
            BarBox(o.getInt("bar"), o.getInt("page"), o.getDouble("x").toFloat(), o.getDouble("y").toFloat(), o.getDouble("w").toFloat(), o.getDouble("h").toFloat()) } }
    }.getOrNull()

    /** Guarda el análisis del lector: el compás i (en orden) es el compás [firstBar + i] de la pieza. */
    fun saveBoxes(json: String, firstBar: Int) {
        val a = JSONArray(json)
        val out = JSONArray()
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            o.put("bar", firstBar + o.getInt("i"))
            out.put(o)
        }
        dir.mkdirs(); boxesFile.writeText(out.toString())
        startsFile.delete()
    }
}

/**
 * Muestra el PDF asociado dentro de la app y pasa las páginas solo siguiendo a la música (o a lo que tocas).
 * Si hay un análisis de compases guardado para el PDF, además resalta el compás actual.
 */
@Composable
fun PdfFollower(vm: MainViewModel, pieceKey: String, uri: String, score: Score, beat: Double?) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val map = remember(pieceKey) { PdfMap(File(ctx.filesDir, "pdf"), pieceKey.replace(Regex("[^A-Za-z0-9_-]"), "_")) }
    val firstBar = if (score.pickupBeats > 0) 0 else 1
    val totalBars = maxOf(1, score.totalMeasures())
    val lock = remember { Mutex() }
    var renderer by remember(uri) { mutableStateOf<PdfRenderer?>(null) }
    var error by remember(uri) { mutableStateOf<String?>(null) }
    DisposableEffect(uri) {
        var fd: ParcelFileDescriptor? = null
        runCatching {
            fd = ctx.contentResolver.openFileDescriptor(Uri.parse(uri), "r")
            renderer = PdfRenderer(fd!!)
        }.onFailure { error = "No se pudo abrir el PDF: ${it.message}" }
        onDispose { val r = renderer; scope.launch(Dispatchers.IO) { lock.withLock { runCatching { r?.close() }; runCatching { fd?.close() } } } }
    }
    val r = renderer
    if (r == null) { error?.let { Text(it, color = BadRed) }; return }
    val pages = r.pageCount
    var boxes by remember(pieceKey) { mutableStateOf(map.boxes()) }
    var starts by remember(pieceKey, pages, boxes) { mutableStateOf(map.loadStarts(pages, firstBar, totalBars)) }
    var follow by remember { mutableStateOf(true) }
    var manualPage by remember(uri) { mutableIntStateOf(0) }

    val curBar = beat?.let { score.measureOf(it) }
    val autoPage = curBar?.let { b -> starts.indexOfLast { it <= b }.coerceAtLeast(0) }
    val page = if (follow && autoPage != null) autoPage else manualPage
    LaunchedEffect(autoPage) { if (autoPage != null && follow) manualPage = autoPage }

    var bmp by remember(uri) { mutableStateOf<Pair<Int, Bitmap>?>(null) }
    LaunchedEffect(r, page) {
        if (bmp?.first == page) return@LaunchedEffect
        val b = withContext(Dispatchers.IO) {
            lock.withLock {
                runCatching {
                    r.openPage(page).use { pg ->
                        val w = 1400
                        val h = (w.toFloat() * pg.height / pg.width).toInt()
                        val bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        bm.eraseColor(android.graphics.Color.WHITE)
                        pg.render(bm, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bm
                    }
                }.getOrNull()
            }
        }
        if (b != null) bmp = page to b
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = { follow = false; manualPage = (page - 1).coerceAtLeast(0) }, enabled = page > 0) { Text("◀") }
            Text("Página ${page + 1} de $pages" + (curBar?.let { " · compás ${maxOf(1, it)}" } ?: ""), fontWeight = FontWeight.Medium)
            OutlinedButton(onClick = { follow = false; manualPage = (page + 1).coerceAtMost(pages - 1) }, enabled = page < pages - 1) { Text("▶") }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Pasar las páginas solo", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
            Switch(checked = follow, onCheckedChange = { follow = it })
        }
        val cur = bmp
        if (cur == null) CircularProgressIndicator() else {
            val (bp, bitmap) = cur
            Box(Modifier.fillMaxWidth().aspectRatio(bitmap.width.toFloat() / bitmap.height).background(Color.White)) {
                Image(bitmap.asImageBitmap(), "Página ${bp + 1}", contentScale = ContentScale.FillWidth, modifier = Modifier.matchParentSize())
                val box = if (curBar != null) boxes?.firstOrNull { it.bar == curBar && it.page == bp } else null
                if (box != null) Canvas(Modifier.matchParentSize()) {
                    val tl = Offset(box.x * size.width, box.y * size.height)
                    val sz = Size(box.w * size.width, box.h * size.height)
                    drawRect(Gold.copy(alpha = 0.22f), tl, sz)
                    drawRect(Gold, tl, sz, style = Stroke(width = 3.dp.toPx()))
                }
            }
        }
        // Corrección a mano de dónde empieza cada página
        if (page in starts.indices) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Esta página empieza en el compás", style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = {
                val st = starts.toMutableList(); st[page] = (st[page] - 1).coerceAtLeast(if (page == 0) firstBar else st[page - 1] + 1)
                starts = st; map.saveStarts(st)
            }) { Text("−") }
            Text("${starts[page]}", fontWeight = FontWeight.Bold)
            OutlinedButton(onClick = {
                val st = starts.toMutableList(); st[page] = (st[page] + 1).coerceAtMost(if (page + 1 < st.size) st[page + 1] - 1 else totalBars)
                starts = st; map.saveStarts(st)
            }) { Text("+") }
        }
    }
}
