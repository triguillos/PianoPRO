package com.pianopro.app.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import com.caverock.androidsvg.SVG
import com.caverock.androidsvg.SVGExternalFileResolver
import com.pianopro.core.fingering.FingeringLevel
import com.pianopro.core.model.Score
import com.pianopro.core.musicxml.MusicXmlWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File

/**
 * Exportar la partitura a PDF: la misma partitura que se ve en la app (OpenSheetMusicDisplay), en hojas A4 con
 * título y compositor, con la digitación, los colores de las notas y los números de compás según los ajustes.
 * La WebView dibuja cada hoja como SVG ([assets/osmd/print.html]) y aquí se pasa a una página del PDF en vectores.
 */
object ScorePdf {
    /** Tamaño de A4 en puntos de PDF (1/72 de pulgada). */
    private const val W = 595
    private const val H = 842

    /** MusicXML para imprimir: sin los saltos de línea de la pantalla (en A4 se reparte solo) y con el compositor. */
    fun xml(score: Score, composer: String?, fingerLevel: FingeringLevel, letterColors: List<String?>?): String {
        val fingers = if (fingerLevel != FingeringLevel.NONE) FingeringCache.get(score, fingerLevel) else emptyMap()
        val x = MusicXmlWriter.write(score, emptyMap(), fingers, letterColors = letterColors,
            arpeggiated = com.pianopro.core.fingering.HandEase.of(score, FingeringCache.hands).arpeggiated)
        val c = composer?.trim().orEmpty()
        if (c.isEmpty() || c.equals("desconocido", true)) return x
        val esc = c.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        return x.replaceFirst("</work>", "</work><identification><creator type=\"composer\">$esc</creator></identification>")
    }

    /** Nombre de fichero a partir del título (sin caracteres que den problemas al guardar o compartir). */
    fun fileName(title: String): String {
        val clean = title.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), " ").replace(Regex("\\s+"), " ").trim().take(80)
        return (clean.ifEmpty { "Partitura" }) + ".pdf"
    }

    /** Escribe el PDF con las hojas (JSON [{w,h,svg}] de print.html) y un pie con el número de página. */
    fun write(ctx: Context, pagesJson: String, title: String): File {
        SVG.registerExternalFileResolver(SerifFonts)
        val pages = JSONArray(pagesJson)
        val dir = File(ctx.cacheDir, "partituras-pdf").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val out = File(dir, fileName(title))
        val doc = PdfDocument()
        val foot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 8f; color = android.graphics.Color.rgb(130, 130, 130); textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
        }
        try {
            for (i in 0 until pages.length()) {
                val p = pages.getJSONObject(i)
                val page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, i + 1).create())
                val svg = SVG.getFromString(p.getString("svg"))
                if (svg.documentViewBox == null) svg.setDocumentViewBox(0f, 0f, p.getDouble("w").toFloat(), p.getDouble("h").toFloat())
                svg.setDocumentWidth("100%"); svg.setDocumentHeight("100%")
                svg.renderToCanvas(page.canvas, RectF(0f, 0f, W.toFloat(), H.toFloat()))
                val n = pages.length()
                page.canvas.drawText(if (n > 1) "$title · ${i + 1} / $n" else title, W / 2f, H - 18f, foot)
                doc.finishPage(page)
            }
            out.outputStream().use { doc.writeTo(it) }
        } finally { doc.close() }
        return out
    }

    /** Los textos de la partitura (título, dedos, números de compás) piden «Times New Roman»: en Android, la serif. */
    private object SerifFonts : SVGExternalFileResolver() {
        override fun resolveFont(fontFamily: String?, fontWeight: Int, fontStyle: String?): Typeface {
            val bold = fontWeight >= 600
            val italic = fontStyle == "italic" || fontStyle == "oblique"
            val style = when { bold && italic -> Typeface.BOLD_ITALIC; bold -> Typeface.BOLD; italic -> Typeface.ITALIC; else -> Typeface.NORMAL }
            val fam = fontFamily?.lowercase().orEmpty()
            val base = if ("sans" in fam && "serif" !in fam.replace("sans-serif", "")) Typeface.SANS_SERIF else Typeface.SERIF
            return Typeface.create(base, style)
        }
    }

    fun share(ctx: Context, file: File) {
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, file.nameWithoutExtension)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(send, "Compartir partitura").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    }

    fun open(ctx: Context, file: File) {
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", file)
        val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/pdf").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        runCatching { ctx.startActivity(view) }.onFailure {
            android.widget.Toast.makeText(ctx, "No hay ninguna app para ver PDF: usa «Compartir» o «Guardar»", android.widget.Toast.LENGTH_LONG).show()
        }
    }
}

/** Botón «PDF» de la barra de arriba (junto a «Profesor»). */
@Composable
fun PdfButton(onClick: () -> Unit) {
    Box(Modifier.padding(horizontal = 4.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick)
        .semantics { contentDescription = "Exportar la partitura a PDF" }
        .padding(horizontal = 8.dp, vertical = 4.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("📄", fontSize = 16.sp, lineHeight = 17.sp)
            Text("PDF", color = Color.White, fontSize = 10.sp, lineHeight = 11.sp)
        }
    }
}

/**
 * Prepara el PDF de la partitura y deja compartirlo, guardarlo donde elijas o abrirlo.
 * La WebView que dibuja las hojas va dentro del diálogo, diminuta e invisible (así funciona igual que la de la pantalla).
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PdfExportDialog(score: Score, title: String, composer: String?, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var file by remember { mutableStateOf<File?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var xml by remember { mutableStateOf<String?>(null) }
    val fingerLevel = UiPrefs.fingeringLevel
    val numbers = UiPrefs.measureNumbers
    val letterColors = NoteColors.letterHex()
    LaunchedEffect(score) {
        xml = withContext(Dispatchers.Default) {
            runCatching { ScorePdf.xml(score, composer, fingerLevel, letterColors) }.onFailure { error = "No se pudo preparar la partitura: ${it.message}" }.getOrNull()
        }
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        val f = file ?: return@rememberLauncherForActivityResult
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { ctx.contentResolver.openOutputStream(uri)?.use { o -> f.inputStream().use { it.copyTo(o) } } != null }.getOrDefault(false)
            }
            android.widget.Toast.makeText(ctx, if (ok) "PDF guardado" else "No se pudo guardar el PDF", android.widget.Toast.LENGTH_SHORT).show()
            if (ok) onDismiss()
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Partitura en PDF") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when {
                    error != null -> Text(error!!, color = BadRed)
                    file == null -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator(Modifier.size(24.dp)); Text("Preparando las páginas…")
                    }
                    else -> {
                        Text("«${file!!.nameWithoutExtension}» está lista en hojas A4.")
                        Text("Lleva la digitación (${fingerLevel.etiqueta.lowercase()}) y los números de compás (${if (numbers) "sí" else "no"}) como los tienes en la partitura.",
                            fontSize = 13.sp, color = Color(0xFF5A6270))
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick = { ScorePdf.share(ctx, file!!) }) { Text("Compartir") }
                            TextButton(onClick = { save.launch(file!!.name) }) { Text("Guardar en…") }
                            TextButton(onClick = { ScorePdf.open(ctx, file!!) }) { Text("Abrir") }
                        }
                    }
                }
                val x = xml
                if (x != null && file == null && error == null) AndroidView(modifier = Modifier.size(2.dp).alpha(0f), factory = { c ->
                    WebView(c).apply {
                        settings.javaScriptEnabled = true
                        settings.allowFileAccess = true
                        addJavascriptInterface(object {
                            @JavascriptInterface fun onPages(json: String) {
                                scope.launch {
                                    val r = withContext(Dispatchers.IO) { runCatching { ScorePdf.write(ctx, json, title) } }
                                    r.onSuccess { file = it; com.pianopro.app.debug.DebugLog.log("pdf", "partitura exportada: ${it.name} (${it.length() / 1024} KB)") }
                                        .onFailure { error = "No se pudo crear el PDF: ${it.message}"; com.pianopro.app.debug.DebugLog.log("pdf", "error al crear el PDF: $it") }
                                }
                            }
                            @JavascriptInterface fun onError(m: String) { post { error = "No se pudo dibujar la partitura: $m" } }
                        }, "Android")
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView?, url: String?) {
                                view?.evaluateJavascript("renderPdf(${org.json.JSONObject.quote(x)}, $numbers, 0.9);", null)
                            }
                        }
                        loadUrl("file:///android_asset/osmd/print.html")
                    }
                })
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } },
    )
}
