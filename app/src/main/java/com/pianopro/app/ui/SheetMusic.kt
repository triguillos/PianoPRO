package com.pianopro.app.ui

import android.annotation.SuppressLint
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import com.pianopro.core.fingering.AutoFingering
import com.pianopro.core.musicxml.MusicXmlWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Partitura en pentagrama dibujada con OpenSheetMusicDisplay (sin conexión, desde assets/osmd).
 * La altura se ajusta sola al contenido.
 *
 * @param colors color (#RRGGBB) de algunas notas, para marcar fallos.
 * @param fingering si es true y el interruptor «Digitación» está activado, escribe el dedo de cada nota (el de la
 *   partitura si lo trae y, si no, el calculado por [AutoFingering]).
 * @param bars el menú que sale al dejar pulsado un compás (ver [rememberBarMenu]); null = esta partitura no lo tiene.
 * @param edit edición rápida: se escriben solo los dedos que traen las notas y tocar una avisa.
 * @param cursorBeat si no es null, muestra el cursor de reproducción en ese pulso (en negras) y desplaza
 *   la pantalla para que se vea.
 */
@OptIn(ExperimentalFoundationApi::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SheetMusic(score: Score, zoom: Double = 0.75, colors: Map<ScoreNote, String> = emptyMap(), cursorBeat: Double? = null,
               cursorWrong: Boolean = false, cursorHint: Boolean = false, shadeBars: IntRange? = null, shadeHand: com.pianopro.core.model.HandSelection = com.pianopro.core.model.HandSelection.BOTH,
               fingering: Boolean = true, follow: com.pianopro.app.practice.FollowFeed? = null, followIdleBeat: Double = 0.0,
               recenter: Any? = null, /** false = la partitura sin ayudas (modo concierto): sin dedos, colores ni cursor; sigue pasando sola. */ aids: Boolean = true, /** Desplazamiento de la ventana en la que va la partitura (tutor): sigue al cursor dentro de ella, sin mover la pantalla. */ window: androidx.compose.foundation.ScrollState? = null,
               /** Alto (dp) que puede ocupar esa ventana: si algún sistema no cabe, la partitura se dibuja más pequeña. */ windowRoom: Int = 0,
               /** Lo que ocupa cada sistema, para dar a la ventana el alto que necesita. */ onSystems: (List<com.pianopro.core.notation.SystemBox>) -> Unit = {},
               bars: BarMenuState? = null, edit: FingerEdit? = null, /** Tapa los compases del principio hasta este (para leer sin mirar atrás). */ coverTo: Int = 0) {
    // Seguimiento (solo donde hay un reloj que lo mueva, p. ej. el ensayo): 1 = el cursor avanza, 2 = la partitura se mueve
    val followMode = if (follow != null) UiPrefs.followMode else 0
    val sentFollow = remember { arrayOf<Int?>(null) }
    val sentStaves = remember { arrayOf<String?>(null) }
    val sentFColors = remember { arrayOf<String?>(null) }
    val webRef = remember { arrayOf<WebView?>(null) }
    val idleNow by androidx.compose.runtime.rememberUpdatedState(followIdleBeat)
    val fingerLevel = if (edit != null) com.pianopro.core.fingering.FingeringLevel.FULL else if (fingering && aids) UiPrefs.fingeringLevel else com.pianopro.core.fingering.FingeringLevel.NONE
    val showFingers = fingerLevel != com.pianopro.core.fingering.FingeringLevel.NONE
    // Dedos corregidos a mano: al cambiar uno se vuelve a calcular y dibujar la digitación
    val overridesVersion = FingerOverrides.version
    // En un trozo de la obra no se corrige aquí: los dedos se guardan por obra, y para eso está el menú del compás
    val editAll = showFingers && UiPrefs.editFingers && edit == null && bars?.whole != false
    val editing = editAll || edit != null
    // Mientras haya una partitura editándose a la vista, la pantalla muestra el botón flotante «Terminar edición»
    androidx.compose.runtime.DisposableEffect(editAll) {
        if (editAll) UiPrefs.editingSheets++
        onDispose { if (editAll) UiPrefs.editingSheets-- }
    }
    // Dedos cambiados por ti: destellan solo mientras se editan
    val mineJson = remember(score, overridesVersion, editing, edit?.mine) {
        if (!editing) "null" else {
            val two = score.hasLeftHand && score.hasRightHand
            JSONObject.quote((edit?.mine ?: FingerOverrides.mine(score)).joinToString(",", "[", "]") { n ->
                "\"${if (two && n.hand == com.pianopro.core.model.Hand.LEFT) 1 else 0}:${n.pitch}:${Math.round(n.startBeat * 48)}\""
            })
        }
    }
    val sentMine = remember { arrayOf<String?>(null) }
    var tapped by remember { mutableStateOf<ScoreNote?>(null) }
    val scoreNow by androidx.compose.runtime.rememberUpdatedState(score)
    val barsNow by androidx.compose.runtime.rememberUpdatedState(bars)
    val editNow by androidx.compose.runtime.rememberUpdatedState(edit)
    val sentTap = remember { arrayOf<Boolean?>(null) }
    // Compases a sombrear: índices de compás en la partitura dibujada (la anacrusa, si la hay, es el 0 y va con el compás 1)
    val shadeJson = remember(score, shadeBars, shadeHand) {
        if (shadeBars == null) "null" else {
            val idx = com.pianopro.core.practice.BarMenu.drawn(shadeBars, score.pickupBeats > 0)
            val two = score.hasLeftHand && score.hasRightHand
            val staves = when {
                !two -> listOf(0)
                shadeHand == com.pianopro.core.model.HandSelection.RIGHT -> listOf(0)
                shadeHand == com.pianopro.core.model.HandSelection.LEFT -> listOf(1)
                else -> listOf(0, 1)
            }
            JSONObject.quote("{\"m\":[${idx.joinToString(",")}],\"s\":[${staves.joinToString(",")}]}")
        }
    }
    // Compases elegidos en el menú del compás
    val picked = bars?.marked(maxOf(1, score.totalMeasures()))
    val pickJson = if (picked == null) "null" else JSONObject.quote("{\"m\":[${com.pianopro.core.practice.BarMenu.drawn(picked, score.pickupBeats > 0).joinToString(",")}],\"s\":[0,1]}")
    val coverJson = if (coverTo <= 0) "null" else JSONObject.quote("{\"m\":[${com.pianopro.core.practice.BarMenu.drawn(1..coverTo, score.pickupBeats > 0).joinToString(",")}],\"s\":[0,1]}")
    val sentCover = remember { arrayOf<String?>(null) }
    val sentPick = remember { arrayOf<String?>(null) }
    val sentPress = remember { arrayOf<Boolean?>(null) }
    // Pentagramas cuyas notas tocas tú (se iluminan al llegar a la línea)
    val stavesJson = remember(score, shadeHand) {
        val two = score.hasLeftHand && score.hasRightHand
        JSONObject.quote(when {
            !two -> "[0]"
            shadeHand == com.pianopro.core.model.HandSelection.RIGHT -> "[0]"
            shadeHand == com.pianopro.core.model.HandSelection.LEFT -> "[1]"
            else -> "[0,1]"
        })
    }
    // Colores de la rejilla de pulsos del seguimiento (antes eran los del metrónomo visual, que ya no existe)
    val fColors = "'#1E88E5','#E53935'"
    val showCursor = UiPrefs.showCursor && aids
    val sentShade = remember { arrayOf<String?>(null) }
    val sentVis = remember { arrayOf<Boolean?>(null) }
    val sentWrong = remember { arrayOf<Boolean?>(null) }
    val sentHint = remember { arrayOf<Boolean?>(null) }
    val sentDur = remember { arrayOf<String?>(null) }
    val durSpec = "${UiPrefs.proportional},${UiPrefs.subdivision}"
    val keySpec = UiPrefs.keyByNote
    val numSpec = UiPrefs.measureNumbers
    val sentNum = remember { arrayOf<Boolean?>(null) }
    val sentKey = remember { arrayOf<Boolean?>(null) }
    val letterColors = if (aids) NoteColors.letterHex() else null
    var xml by remember(score, colors, fingerLevel, overridesVersion, letterColors) { mutableStateOf<String?>(null) }
    var heightPx by remember { mutableIntStateOf(0) }
    var ready by remember { mutableStateOf(false) }
    var rendered by remember { mutableIntStateOf(0) }
    var cursorTop by remember { mutableIntStateOf(-1) }
    var cursorH by remember { mutableIntStateOf(0) }
    var systems by remember { mutableStateOf(emptyList<com.pianopro.core.notation.SystemBox>()) }
    // En una ventana, el tamaño al que cabe entero el sistema más alto (solo baja; con otra partitura u otro hueco se empieza de nuevo)
    var fitZoom by remember(score, windowRoom) { mutableStateOf(zoom) }
    val requester = remember { BringIntoViewRequester() }
    val sent = remember { DoubleArray(1) { Double.NaN } }
    val density = LocalDensity.current
    val screenH = LocalConfiguration.current.screenHeightDp
    val barsPerLine = UiPrefs.barsPerLine
    val smartLines = UiPrefs.smartLines
    LaunchedEffect(score, colors, fingerLevel, barsPerLine, smartLines, overridesVersion, letterColors) {
        xml = withContext(Dispatchers.Default) {
            runCatching {
                // Compases por línea: automático, fijo o cortando por frases
                val breaks = runCatching { com.pianopro.core.notation.SystemBreaks.compute(score, barsPerLine, smartLines) }.getOrDefault(emptySet())
                // Digitación: la escrita en la partitura manda; el resto lo calcula AutoFingering
                // Todos los modos usan la misma digitación; solo cambia cuántos dedos se escriben
                val fingers = if (edit != null) score.notes.mapNotNull { n -> n.finger?.let { n to it } }.toMap() else if (showFingers) FingeringCache.get(score, fingerLevel) else emptyMap()
                MusicXmlWriter.write(score, colors, fingers, newSystemAt = breaks, letterColors = letterColors,
                    arpeggiated = com.pianopro.core.fingering.HandEase.of(score, FingeringCache.hands).arpeggiated)
            }.getOrNull()
        }
    }
    // Seguimiento: el reloj del ensayo se manda a la partitura, que se anima sola a 60 fps con su propio reloj.
    // Solo se vuelve a mandar cuando cambia algo (otro reloj, pausa, cambio de tempo o llegar a la nota que espera):
    // corregirlo a cada rato daba trompicones.
    LaunchedEffect(ready, follow, followMode) {
        if (!ready || follow == null || followMode == 0) return@LaunchedEffect
        var lastKey: Any? = null
        while (true) {
            val wv = webRef[0]
            val c = follow.clock
            if (wv != null) {
                if (c == null) {
                    val key = idleNow
                    if (key != lastKey) { lastKey = key; wv.evaluateJavascript("followClock($idleNow,0,$idleNow);", null) }
                } else {
                    val nowN = com.pianopro.app.practice.PauseClock.nanos()
                    val epoch = System.currentTimeMillis()
                    // Si va a arrancar más tarde (esperando el golpe del metrónomo), se manda ya con su hora de salida
                    val ref = if (c.minBeat > -1e9 && nowN < c.anchorNanos) c.anchorNanos else nowN
                    val at = epoch + (ref - nowN) / 1_000_000
                    val b = c.beatAt(ref)
                    val paused = com.pianopro.app.practice.PauseClock.isPausedNow
                    val held = c.beatAt(nowN) >= c.hold - 1e-9
                    val r = if (paused || held) 0.0 else c.rateAt(b)
                    val key = listOf(c, paused, held, r)
                    if (key != lastKey) {
                        lastKey = key
                        val h = if (c.hold >= 1e11) "null" else c.hold.toString()
                        val lo = if (c.minBeat > -1e9) c.minBeat.toString() else "null"
                        wv.evaluateJavascript("followClock($b,$r,$h,$at,$lo);", null)
                    }
                }
            }
            kotlinx.coroutines.delay(50)
        }
    }
    // Notas acertadas (verde) y falladas (rojo)
    val sentMarks = remember { intArrayOf(0, -1) }   // cuántas marcas se han mandado y de qué vuelta
    LaunchedEffect(ready, follow, followMode, follow?.version) {
        val wv = webRef[0]
        if (!ready || follow == null || followMode == 0 || wv == null) return@LaunchedEffect
        if (sentMarks[1] != follow.round) { sentMarks[1] = follow.round; sentMarks[0] = 0; wv.evaluateJavascript("followClear();", null) }
        val news = follow.marksFrom(sentMarks[0])
        if (news.isNotEmpty()) {
            sentMarks[0] += news.size
            wv.evaluateJavascript(news.joinToString("") { "followMark(${it.beat},${it.pitch},${it.ok});" }, null)
        }
    }
    // Sigue al cursor: desplaza la pantalla cuando cambia de sistema
    // (también al empezar cada vuelta del seguimiento: al empezar el ensayo cambia lo de encima y la partitura se descoloca,
    // y cuando cambia [recenter], p. ej. con la primera nota al evaluar). Si ya se ve, no se mueve.
    LaunchedEffect(systems, windowRoom) {
        if (window == null || systems.isEmpty()) return@LaunchedEffect
        if (windowRoom > 0) com.pianopro.core.notation.ScoreWindow.smallerZoom(systems, fitZoom, windowRoom)?.let { fitZoom = it }
        onSystems(systems)
    }
    LaunchedEffect(cursorTop, follow?.round, recenter, if (window != null) systems else null) {
        if (followMode == 1) kotlinx.coroutines.delay(300)
        if (window != null) {
            if (cursorTop >= 0) window.animateScrollTo(with(density) { com.pianopro.core.notation.ScoreWindow.scroll(systems, cursorTop, cursorH).dp.roundToPx() })
            return@LaunchedEffect
        }
        if (cursorTop >= 0 && (cursorBeat != null || followMode == 1)) with(density) {
            // Deja el sistema actual arriba y los siguientes pentagramas a la vista
            val top = maxOf(0f, (cursorTop - 16).dp.toPx())
            val span = maxOf((cursorH + 32).dp.toPx(), screenH.dp.toPx() * 0.6f)
            requester.bringIntoView(Rect(0f, top, 1f, top + span))
        }
    }
    // Al elegir compases arrastrando: con el dedo cerca del borde de arriba o de abajo la pantalla avanza sola, y lo que pasa por debajo del dedo se marca
    val scroller = window ?: LocalPageScroll.current
    val place = remember { arrayOf<androidx.compose.ui.layout.LayoutCoordinates?>(null) }
    val finger = remember { FloatArray(2) }   // dónde está el dedo: x en la partitura (dp) e y en la ventana (px)
    val dragging = bars?.dragging == true
    LaunchedEffect(dragging) {
        if (!dragging || scroller == null) return@LaunchedEffect
        val edge = with(density) { 72.dp.toPx() }; val speed = with(density) { 420.dp.toPx() }   // por segundo, sea cual sea el refresco de la pantalla
        var last = 0L
        while (true) {
            val now = androidx.compose.runtime.withFrameNanos { it }
            val secs = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(0.05f)
            last = now
            val c = place[0]?.takeIf { it.isAttached } ?: continue
            val seen = c.boundsInWindow()
            val step = com.pianopro.core.practice.BarMenu.edgeStep(finger[1], seen.top, seen.bottom, edge, speed * secs)
            // Con el principio o el final de la partitura ya a la vista no hay más compases que enseñar: la página no sigue
            val y0 = c.positionInWindow().y
            if (step > 0f && y0 + c.size.height <= seen.bottom + 1f || step < 0f && y0 >= seen.top - 1f) continue
            if (step == 0f || scroller.scrollBy(step) == 0f) continue
            webRef[0]?.evaluateJavascript("dragTo(${finger[0]}, ${(finger[1] - c.positionInWindow().y) / density.density});", null)
        }
    }
    val hDp = if (heightPx > 0) (heightPx + 8).dp else 220.dp
    androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth()) {
    AndroidView(
        modifier = Modifier.fillMaxWidth().height(hDp).bringIntoViewRequester(requester).onGloballyPositioned { place[0] = it },
        factory = { ctx ->
            WebView(ctx).apply {
                webRef[0] = this
                settings.javaScriptEnabled = true
                settings.allowFileAccess = true
                isVerticalScrollBarEnabled = false
                isHorizontalScrollBarEnabled = false
                // La pulsación larga es del menú del compás: que no salga la de la WebView (seleccionar texto)
                setOnLongClickListener { true }; isHapticFeedbackEnabled = false
                addJavascriptInterface(object {
                    @JavascriptInterface fun onHeight(h: Int) { post { heightPx = h; rendered++ } }
                    @JavascriptInterface fun onSystems(s: String) { val b = com.pianopro.core.notation.ScoreWindow.parse(s); post { systems = b } }
                    @JavascriptInterface fun onCursor(top: Int, h: Int) { post { cursorH = h; cursorTop = top } }
                    @JavascriptInterface fun log(m: String) { com.pianopro.app.debug.DebugLog.log("partitura", m) }
                    @JavascriptInterface fun onNoteTap(midi: Int, beat: Double, staff: Int) { post {
                        val n = findTappedNote(scoreNow, midi, beat, staff)
                        val e = editNow
                        if (e == null) tapped = n else if (n != null) e.onNote(n)
                    } }
                    private fun tick(kind: Int) { isHapticFeedbackEnabled = true; performHapticFeedback(kind); isHapticFeedbackEnabled = false }
                    private fun at(x: Float, y: Float) { finger[0] = x; place[0]?.takeIf { it.isAttached }?.let { finger[1] = it.positionInWindow().y + y * resources.displayMetrics.density } }
                    @JavascriptInterface fun onBarPress(index: Int, x: Float, y: Float) { post {
                        val b = barsNow ?: return@post
                        at(x, y)
                        // Mientras se eligen compases, el dedo no desplaza la pantalla
                        if (b.begin(index, scoreNow.pickupBeats > 0)) { parent?.requestDisallowInterceptTouchEvent(true); tick(android.view.HapticFeedbackConstants.LONG_PRESS) }
                    } }
                    @JavascriptInterface fun onDragMove(x: Float, y: Float) { post { at(x, y) } }
                    @JavascriptInterface fun onBarDrag(index: Int) { post { if (barsNow?.drag(index, scoreNow.pickupBeats > 0) == true) tick(android.view.HapticFeedbackConstants.CLOCK_TICK) } }
                    @JavascriptInterface fun onBarDrop(x: Int, top: Int, bottom: Int) { post { barsNow?.drop(x, top, bottom) } }
                }, "Android")
                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, url: String?) { ready = true }
                }
                loadUrl("file:///android_asset/osmd/index.html")
            }
        },
        update = { wv ->
            val x = xml
            // El modo de seguimiento va antes que la partitura: cambia cómo se dibuja (una sola línea, notas en su pulso)
            if (ready && sentFollow[0] != followMode) { sentFollow[0] = followMode; wv.evaluateJavascript("setFollow($followMode);", null); if (followMode == 0) cursorTop = -1 }
            if (ready && sentStaves[0] != stavesJson) { sentStaves[0] = stavesJson; wv.evaluateJavascript("followStaves($stavesJson);", null) }
            if (ready && sentFColors[0] != fColors) { sentFColors[0] = fColors; wv.evaluateJavascript("followColors($fColors);", null) }
            if (ready && x != null && wv.tag != x.hashCode() to fitZoom) {
                wv.tag = x.hashCode() to fitZoom
                sent[0] = Double.NaN
                if (window != null) systems = emptyList()   // las medidas de antes ya no valen
                wv.evaluateJavascript("render(${JSONObject.quote(x)}, $fitZoom);", null)
                sentShade[0] = null
            }
            if (ready && sentPick[0] != pickJson) { sentPick[0] = pickJson; wv.evaluateJavascript("pickBars($pickJson);", null) }
            if (ready && sentCover[0] != coverJson) { sentCover[0] = coverJson; wv.evaluateJavascript("coverBars($coverJson);", null) }
            if (ready && sentPress[0] != (bars != null)) { sentPress[0] = bars != null; wv.evaluateJavascript("setPressEnabled(${bars != null});", null) }
            if (ready && sentShade[0] != shadeJson) { sentShade[0] = shadeJson; wv.evaluateJavascript("shade($shadeJson);", null) }
            if (ready && sentMine[0] != mineJson) { sentMine[0] = mineJson; wv.evaluateJavascript("setMine($mineJson);", null) }
            if (ready && sentWrong[0] != cursorWrong) { sentWrong[0] = cursorWrong; wv.evaluateJavascript("setCursorWrong($cursorWrong);", null) }
            if (ready && sentHint[0] != cursorHint) { sentHint[0] = cursorHint; wv.evaluateJavascript("setCursorHint($cursorHint);", null) }
            if (ready && sentDur[0] != durSpec) { sentDur[0] = durSpec; wv.evaluateJavascript("setDurations($durSpec);", null) }
            if (ready && sentNum[0] != numSpec) { sentNum[0] = numSpec; wv.evaluateJavascript("setMeasureNumbers($numSpec);", null) }
            if (ready && sentKey[0] != keySpec) { sentKey[0] = keySpec; wv.evaluateJavascript("setKeyNotes($keySpec);", null) }
            if (ready && sentTap[0] != editing) { sentTap[0] = editing; wv.evaluateJavascript("setTapEnabled($editing);", null) }
            if (ready && sentVis[0] != showCursor) { sentVis[0] = showCursor; wv.evaluateJavascript("setCursorVisible($showCursor);", null) }
            // Cursor: solo se envía cuando cambia de semicorchea, para no saturar la WebView
            @Suppress("UNUSED_EXPRESSION") rendered
            // Con seguimiento la línea del seguimiento hace de cursor
            val q = if (followMode > 0) -1.0 else cursorBeat?.let { Math.floor(it * 4 + 1e-6) / 4 } ?: -1.0
            if (ready && sent[0] != q) {
                if (q < 0 && !(sent[0] < 0)) com.pianopro.app.debug.DebugLog.log("partitura", "cursor oculto (no hay pulso que marcar)")
                else if (q >= 0 && (sent[0].isNaN() || sent[0] < 0)) com.pianopro.app.debug.DebugLog.log("partitura", "cursor visible en pulso $q")
                sent[0] = q
                wv.evaluateJavascript("cursorTo($q);", null)
                if (q < 0) cursorTop = -1
            }
        },
    )
    bars?.Content()
    }
    tapped?.let { n -> FingerDialog(score, n) { tapped = null } }
}

/** Edición rápida de unos compases: [mine] son las notas cuyo dedo ha puesto el alumno y [onNote], qué hacer al tocar una. */
class FingerEdit(val mine: Set<ScoreNote>, val onNote: (ScoreNote) -> Unit)

/** Nota de la partitura que corresponde a un toque en el pentagrama (altura, pulso y pentagrama). */
private fun findTappedNote(score: Score, midi: Int, beat: Double, staff: Int): ScoreNote? {
    val two = score.hasLeftHand && score.hasRightHand
    val hand = if (two) (if (staff == 0) com.pianopro.core.model.Hand.RIGHT else com.pianopro.core.model.Hand.LEFT)
        else if (score.hasRightHand) com.pianopro.core.model.Hand.RIGHT else com.pianopro.core.model.Hand.LEFT
    val same = score.notes.filter { it.pitch == midi && it.hand == hand }.ifEmpty { score.notes.filter { it.pitch == midi } }
    // La nota que empieza ahí; si es la continuación de una ligadura, la nota que sigue sonando
    return same.minByOrNull { Math.abs(it.startBeat - beat) }?.takeIf { Math.abs(it.startBeat - beat) < 0.06 }
        ?: same.firstOrNull { it.startBeat <= beat + 0.06 && beat < it.startBeat + it.durationBeats }
}

/** Elegir el dedo de una nota (o volver al automático). La digitación de alrededor se recalcula sola. */
@Composable
internal fun FingerDialog(score: Score, note: ScoreNote, hint: String? = null, onDone: () -> Unit) {
    val shown = FingeringCache.get(score)
    val current = shown[note]
    val mine = FingerOverrides.get(score, note)
    val name = com.pianopro.core.fingering.FingerLogData.noteName(note.pitch)
    val hand = note.hand.etiqueta
    // Cada cambio queda apuntado en el registro de digitación
    fun choose(f: Int?) {
        com.pianopro.app.data.FingerLog.record(score, note, shown, FingerOverrides.sourceOf(score, note), f)
        FingerOverrides.set(score, note, f); onDone()
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDone,
        title = { androidx.compose.material3.Text("Dedo para $name ($hand)") },
        text = {
            androidx.compose.foundation.layout.Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.Text(when {
                    mine != null -> "Ahora: $mine (puesto por ti)"
                    FingerOverrides.isCopied(score, note) -> "Ahora: ${current ?: "-"} (copiado de otra vez que sale este pasaje, que corregiste)"
                    else -> "Ahora: ${current ?: "-"} (automático)"
                })
                androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) {
                    for (f in 1..5) androidx.compose.material3.FilledTonalButton(onClick = { choose(f) },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp), modifier = Modifier.width(44.dp)) {
                        androidx.compose.material3.Text("$f")
                    }
                }
                androidx.compose.material3.Text("El resto de dedos se recalcula para que encajen con el que elijas, y las demás veces que salga el mismo pasaje llevarán el mismo.",
                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                if (hint != null) androidx.compose.material3.Text(hint, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { androidx.compose.material3.TextButton(onClick = onDone) { androidx.compose.material3.Text("Cancelar") } },
        dismissButton = {
            if (mine != null) androidx.compose.material3.TextButton(onClick = { choose(null) }) {
                androidx.compose.material3.Text("Volver al automático")
            }
        },
    )
}

/**
 * Dedos que has corregido tú en la app. Se guardan por mano y por obra (la obra se reconoce por sus notas, así que
 * valen también cuando practicas una sola mano) y la digitación automática los respeta como si vinieran escritos.
 */
object FingerOverrides {
    private var prefs: android.content.SharedPreferences? = null
    /** Cambia cada vez que se corrige un dedo (para volver a dibujar). */
    var version by mutableIntStateOf(0); private set

    fun init(ctx: android.content.Context) {
        if (prefs == null) prefs = ctx.getSharedPreferences("dedos_corregidos", android.content.Context.MODE_PRIVATE)
    }
    /** Han llegado datos de otro dispositivo (ver CloudSync). */
    fun reload() { version++ }

    private fun handKey(score: Score, hand: com.pianopro.core.model.Hand): String =
        hand.name + ":" + Integer.toHexString(score.notes.filter { it.hand == hand }
            .map { Triple(it.pitch, Math.round(it.startBeat * 48), Math.round(it.durationBeats * 48)) }.hashCode())
    private fun noteKey(n: ScoreNote) = "${n.pitch}@${Math.round(n.startBeat * 48)}"

    private fun read(key: String): Map<String, Int> = prefs?.getString(key, null)?.split(';')?.mapNotNull { e ->
        val i = e.indexOf('='); if (i <= 0) null else e.take(i) to (e.drop(i + 1).toIntOrNull() ?: return@mapNotNull null)
    }?.toMap() ?: emptyMap()

    fun get(score: Score, note: ScoreNote): Int? = read(handKey(score, note.hand))[noteKey(note)]

    fun set(score: Score, note: ScoreNote, finger: Int?) {
        val key = handKey(score, note.hand)
        val m = read(key).toMutableMap()
        if (finger == null) m.remove(noteKey(note)) else m[noteKey(note)] = finger
        prefs?.edit()?.apply { if (m.isEmpty()) remove(key) else putString(key, m.entries.joinToString(";") { "${it.key}=${it.value}" }) }?.apply()
        com.pianopro.app.debug.DebugLog.log("digitación", "dedo corregido: ${noteKey(note)} ${note.hand} -> ${finger ?: "automático"}")
        version++
    }

    /** Notas de la partitura cuyo dedo has cambiado tú. */
    fun mine(score: Score): List<ScoreNote> {
        val byHand = com.pianopro.core.model.Hand.entries.associateWith { read(handKey(score, it)) }
        return score.notes.filter { byHand[it.hand]?.containsKey(noteKey(it)) == true }
    }

    /** Borra tus dedos de esta obra (las dos manos de esta partitura); las demás obras y arreglos no se tocan. */
    fun clear(score: Score) {
        val keys = com.pianopro.core.model.Hand.entries.map { handKey(score, it) }
        prefs?.edit()?.apply { keys.forEach { remove(it) } }?.apply()
        com.pianopro.app.debug.DebugLog.log("digitación", "redigitar: borradas las correcciones de esta obra")
        version++
    }

    /** Tus dedos por posición de la nota en la partitura. */
    private fun byIndex(score: Score): Map<Int, Int> {
        val byHand = com.pianopro.core.model.Hand.entries.associateWith { read(handKey(score, it)) }
        if (byHand.values.all { it.isEmpty() }) return emptyMap()
        return score.notes.withIndex().mapNotNull { (i, n) -> byHand[n.hand]?.get(noteKey(n))?.let { i to it } }.toMap()
    }

    /** true si el dedo de esta nota viene de haber corregido otra vez que sale el mismo pasaje. */
    fun isCopied(score: Score, note: ScoreNote): Boolean =
        score.notes.indexOf(note) in com.pianopro.core.fingering.FingerRepeats.extend(score, byIndex(score))

    /** De dónde sale el dedo que se ve ahora en esta nota. */
    fun sourceOf(score: Score, note: ScoreNote): com.pianopro.core.fingering.FingerSource = when {
        get(score, note) != null -> com.pianopro.core.fingering.FingerSource.TUYO
        isCopied(score, note) -> com.pianopro.core.fingering.FingerSource.COPIADO
        note.finger != null -> com.pianopro.core.fingering.FingerSource.PARTITURA
        else -> com.pianopro.core.fingering.FingerSource.AUTOMATICO
    }

    /**
     * La partitura con tus dedos puestos como digitación escrita (mismas notas, en el mismo orden). Lo que corriges en un
     * pasaje vale también las demás veces que sale ([com.pianopro.core.fingering.FingerRepeats]) donde no hayas puesto nada.
     */
    fun apply(score: Score): Score {
        val mine = byIndex(score)
        if (mine.isEmpty()) return score
        val all = com.pianopro.core.fingering.FingerRepeats.extend(score, mine) + mine
        return score.copy(notes = score.notes.mapIndexed { i, n -> all[i]?.let { n.copy(finger = it) } ?: n })
    }
}

/** Preferencias de pantalla que valen para toda la app. */
object UiPrefs {
    private var prefs: android.content.SharedPreferences? = null
    /** Mostrar el cursor que marca la nota que suena en la partitura. */
    var showCursor by mutableStateOf(true); private set

    fun init(ctx: android.content.Context) {
        if (prefs != null) return
        prefs = ctx.getSharedPreferences("ajustes", android.content.Context.MODE_PRIVATE)
        FingerOverrides.init(ctx)
        NoteColors.init(ctx)
        showCursor = prefs!!.getBoolean("cursor", true)
        measureNumbers = prefs!!.getBoolean("numeros_compas", true)
        virtuoso = prefs!!.getBoolean("pianista_virtuoso", false)
        virtuosoPro = prefs!!.getBoolean("pianista_virtuoso_pro", false)
        proStyle = prefs!!.getString("virtuoso_estilo", "auto") ?: "auto"
        proPianist = prefs!!.getString("virtuoso_pianista", "auto") ?: "auto"
        proPassion = prefs!!.getFloat("virtuoso_expresion", defaultPassion(proPianist))
        proPassionAuto = prefs!!.getBoolean("virtuoso_expresion_auto", true)
        proportional = prefs!!.getBoolean("proporcional", false)
        subdivision = prefs!!.getInt("subdivision", 0)
        barsPerLine = prefs!!.getInt("compases_linea", 0)
        smartLines = prefs!!.getBoolean("compases_inteligentes", false)
        keyByNote = prefs!!.getBoolean("armadura_nota_a_nota", false)
        followMode = prefs!!.getInt("seguimiento", 0).coerceIn(0, 2)
        metroVolume = prefs!!.getInt("metro_volumen", 100)
        pianoVolumeOn = prefs!!.getBoolean("piano_volumen_on", false)
        pianoVolume = prefs!!.getInt("piano_volumen", 100).coerceIn(10, com.pianopro.core.midi.PianoVolume.MAX_PCT)
        accompAutoLevel = prefs!!.getBoolean("acomp_autonivel", true)
        // 0.14.21: el equilibrio de serie pasa del 90 al 115 %; quien tuviera el 90 de antes sube una sola vez
        if (!prefs!!.getBoolean("acomp_equilibrio_v2", false)) {
            val e = prefs!!.edit().putBoolean("acomp_equilibrio_v2", true)
            if (prefs!!.getInt("acomp_equilibrio", 90) == 90) e.putInt("acomp_equilibrio", 115)
            e.apply()
        }
        accompBalance = prefs!!.getInt("acomp_equilibrio", 115).coerceIn(50, 160)
        metroAccentTone = prefs!!.getBoolean("metro_doble_tono", true)
        metroSound = prefs!!.getString("metro_sonido", "agudo") ?: "agudo"
        fingeringLevel = prefs!!.getString("digitacion_nivel", null)
            ?.let { n -> com.pianopro.core.fingering.FingeringLevel.entries.firstOrNull { it.name == n } }
            ?: if (prefs!!.getBoolean("digitacion", true)) com.pianopro.core.fingering.FingeringLevel.FULL else com.pianopro.core.fingering.FingeringLevel.NONE
    }

    /**
     * «Pianista virtuoso»: al escuchar una obra o la playlist, la app no la toca con exactitud de máquina
     * sino como un pianista (fraseo, rubato, matices, pedal y pequeñas imprecisiones), distinta cada vez.
     */
    var virtuoso by mutableStateOf(false); private set
    fun changeVirtuoso(v: Boolean) { virtuoso = v; prefs?.edit()?.putBoolean("pianista_virtuoso", v)?.apply() }

    /** Nivel del virtuoso: false = Normal (el de siempre), true = PRO (forma, armonía, estilo, personalidad y detalles). */
    var virtuosoPro by mutableStateOf(false); private set
    fun changeVirtuosoPro(v: Boolean) { virtuosoPro = v; prefs?.edit()?.putBoolean("pianista_virtuoso_pro", v)?.apply() }
    /** Estilo del PRO (id de ProStyle; «auto» = lo elige según la obra). */
    var proStyle by mutableStateOf("auto"); private set
    fun changeProStyle(id: String) { proStyle = id; prefs?.edit()?.putString("virtuoso_estilo", id)?.apply() }
    /** Pianista del PRO (id de Pianists, o «auto» = el que mejor encaja con el estilo de la obra). Al cambiarlo, la expresión vuelve a la suya. */
    var proPianist by mutableStateOf("auto"); private set
    private fun defaultPassion(id: String) = if (id == "auto") 0.5f else com.pianopro.core.perform.Pianists.byId(id).passion.toFloat()
    fun changeProPianist(id: String) {
        proPianist = id
        proPassion = defaultPassion(id)
        prefs?.edit()?.putString("virtuoso_pianista", id)?.putFloat("virtuoso_expresion", proPassion)?.apply()
    }
    /** Expresión del PRO: 0 contenido, 1 apasionado. */
    var proPassion by mutableFloatStateOf(0.45f); private set
    fun changeProPassion(v: Float) { proPassion = v.coerceIn(0f, 1f); prefs?.edit()?.putFloat("virtuoso_expresion", proPassion)?.apply() }
    /** Expresión automática: la ajusta el pianista según la obra (la barra no cuenta). */
    var proPassionAuto by mutableStateOf(true); private set
    fun changeProPassionAuto(v: Boolean) { proPassionAuto = v; prefs?.edit()?.putBoolean("virtuoso_expresion_auto", v)?.apply() }

    /** Configuración del PRO si está elegido (si no, null = virtuoso normal). */
    fun proConfig(): com.pianopro.core.perform.ProConfig? = if (!virtuosoPro) null else com.pianopro.core.perform.ProConfig(
        style = com.pianopro.core.perform.ProStyle.byId(proStyle),
        passion = proPassion.toDouble(),
        pianist = com.pianopro.core.perform.Pianists.byId(proPianist),
        autoPianist = proPianist == "auto",
        autoPassion = proPassionAuto,
    )

    /** Notas proporcionales: cada nota lleva una barra tan larga como lo que dura (como en el rollo de piano). */
    var proportional by mutableStateOf(false); private set
    /** Líneas de color que dividen cada compás: 0 = no; 1 redonda, 2 blanca, 4 negra, 8 corchea, 16 semicorchea. */
    var subdivision by mutableIntStateOf(0); private set

    fun toggleProportional() { proportional = !proportional; prefs?.edit()?.putBoolean("proporcional", proportional)?.apply() }
    fun changeSubdivision(n: Int) { subdivision = n; prefs?.edit()?.putInt("subdivision", n)?.apply() }

    /** Seguimiento en el ensayo: 0 = no, 1 = las notas quietas y el cursor avanza, 2 = las notas se mueven hacia una línea fija. */
    var followMode by mutableIntStateOf(0); private set
    fun changeFollowMode(m: Int) { followMode = m.coerceIn(0, 2); prefs?.edit()?.putInt("seguimiento", followMode)?.apply() }

    /** Armadura nota a nota: (b) o (#) entre paréntesis junto a cada nota que altera la armadura. */
    var keyByNote by mutableStateOf(false); private set
    fun toggleKeyByNote() { keyByNote = !keyByNote; prefs?.edit()?.putBoolean("armadura_nota_a_nota", keyByNote)?.apply() }

    /** Volumen del clic del metrónomo en %: 0 = silencio, 100 = el de siempre, 200 = el doble. */
    var metroVolume by mutableIntStateOf(100); private set
    fun changeMetroVolume(v: Int) { metroVolume = v.coerceIn(0, 200); prefs?.edit()?.putInt("metro_volumen", metroVolume)?.apply() }
    /** Controlar desde la app el volumen del piano conectado (ver MidiController.masterVolume). */
    var pianoVolumeOn by mutableStateOf(false); private set
    fun changePianoVolumeOn(v: Boolean) { pianoVolumeOn = v; prefs?.edit()?.putBoolean("piano_volumen_on", v)?.apply() }
    /** Volumen general del piano en % (10-125; 100 = el de fábrica) cuando lo controla la app. */
    var pianoVolume by mutableIntStateOf(100); private set
    fun changePianoVolume(v: Int) { pianoVolume = v.coerceIn(10, com.pianopro.core.midi.PianoVolume.MAX_PCT); prefs?.edit()?.putInt("piano_volumen", pianoVolume)?.apply() }
    /**
     * Autonivel del acompañamiento en el ensayo: la app toca la otra mano (o la banda) con una fuerza que sigue
     * a la tuya (media de tus últimas notas), en vez de con un volumen fijo. [accompBalance] = cuánto, en % de
     * tu fuerza (90 % = un poco por debajo de ti, para que se oiga tu melodía; 100 % = igual que tú).
     */
    var accompAutoLevel by mutableStateOf(true); private set
    fun changeAccompAutoLevel(v: Boolean) { accompAutoLevel = v; prefs?.edit()?.putBoolean("acomp_autonivel", v)?.apply() }
    var accompBalance by mutableIntStateOf(115); private set
    fun changeAccompBalance(v: Int) { accompBalance = v.coerceIn(50, 160); prefs?.edit()?.putInt("acomp_equilibrio", accompBalance)?.apply() }
    /** Doble tono: el primer pulso del compás suena distinto (acento). Si no, tono simple: todos iguales. */
    var metroAccentTone by mutableStateOf(true); private set
    /** Sonido del clic por el piano (ver [com.pianopro.app.audio.MetroSound]). */
    var metroSound by mutableStateOf("agudo"); private set
    fun changeMetroSound(id: String) { metroSound = id; prefs?.edit()?.putString("metro_sonido", id)?.apply() }
    fun changeMetroAccentTone(v: Boolean) { metroAccentTone = v; prefs?.edit()?.putBoolean("metro_doble_tono", v)?.apply() }

    /** Números de compás en la partitura (se pueden ocultar). */
    var measureNumbers by mutableStateOf(true); private set
    fun toggleMeasureNumbers() { measureNumbers = !measureNumbers; prefs?.edit()?.putBoolean("numeros_compas", measureNumbers)?.apply() }
    fun toggleCursor() { showCursor = !showCursor; prefs?.edit()?.putBoolean("cursor", showCursor)?.apply() }

    /** Compases por línea de la partitura (0 = automático, según el ancho de la pantalla). */
    var barsPerLine by mutableStateOf(0); private set
    /** Cortar las líneas por frases completas (con [barsPerLine] como máximo por línea). */
    var smartLines by mutableStateOf(false); private set

    fun changeBarsPerLine(n: Int) { barsPerLine = n.coerceIn(0, 16); prefs?.edit()?.putInt("compases_linea", barsPerLine)?.apply() }
    fun toggleSmartLines() { smartLines = !smartLines; prefs?.edit()?.putBoolean("compases_inteligentes", smartLines)?.apply() }

    /** Cuánta digitación (número de dedo) se escribe sobre las notas: no, básica, media o completa. */
    var fingeringLevel by mutableStateOf(com.pianopro.core.fingering.FingeringLevel.FULL); private set

    /** Modo «Corregir dedos»: tocar una nota de la partitura para elegir su dedo (no se guarda al salir). */
    var editFingers by mutableStateOf(false)
    /** Termina de corregir dedos y pregunta el motivo de los que se han cambiado. */
    fun endEditing() { editFingers = false; com.pianopro.app.data.FingerLog.run { ask(pending) } }
    /** Partituras a la vista que se están editando (si hay alguna, sale el botón flotante «Terminar edición»). */
    var editingSheets by mutableIntStateOf(0)

    fun nextFingeringLevel() = changeFingeringLevel(fingeringLevel.next())
    fun changeFingeringLevel(l: com.pianopro.core.fingering.FingeringLevel) {
        fingeringLevel = l
        prefs?.edit()?.putString("digitacion_nivel", fingeringLevel.name)?.apply()
    }
}

/** Botón para mostrar u ocultar el cursor de notas (vale para toda la app). */
@Composable
fun CursorToggle() {
    androidx.compose.material3.FilterChip(selected = UiPrefs.showCursor, onClick = { UiPrefs.toggleCursor() },
        label = { androidx.compose.material3.Text(if (UiPrefs.showCursor) "Cursor: sí" else "Cursor: no") })
    // Va junto al cursor en todas las barras de la partitura
    androidx.compose.material3.FilterChip(selected = UiPrefs.measureNumbers, onClick = { UiPrefs.toggleMeasureNumbers() },
        label = { androidx.compose.material3.Text(if (UiPrefs.measureNumbers) "Nº de compás: sí" else "Nº de compás: no") })
}

/** «Redigitar»: borra (con confirmación) los dedos que has cambiado en esta obra y vuelve a los automáticos. */
@Composable
private fun RedigitarButton(score: Score) {
    val version = FingerOverrides.version
    val count = remember(score, version) { FingerOverrides.mine(score).size }
    var ask by remember { mutableStateOf(false) }
    androidx.compose.material3.AssistChip(onClick = { ask = true }, enabled = count > 0,
        label = { androidx.compose.material3.Text("Redigitar") })
    if (ask) androidx.compose.material3.AlertDialog(
        onDismissRequest = { ask = false },
        title = { androidx.compose.material3.Text("Redigitar") },
        text = { androidx.compose.material3.Text("¿Borrar tus cambios de dedos en esta obra y volver a digitarla? " +
            if (count == 1) "Has cambiado 1 dedo." else "Has cambiado $count dedos.") },
        confirmButton = { androidx.compose.material3.TextButton(onClick = {
            ask = false
            val shown = FingeringCache.get(score)
            for (n in FingerOverrides.mine(score)) com.pianopro.app.data.FingerLog.record(score, n, shown, com.pianopro.core.fingering.FingerSource.TUYO, null)
            FingerOverrides.clear(score)
        }) { androidx.compose.material3.Text("Redigitar") } },
        dismissButton = { androidx.compose.material3.TextButton(onClick = { ask = false }) { androidx.compose.material3.Text("Cancelar") } },
    )
}

/** Botón que cambia el modo de digitación de la partitura (vale para toda la app). */
@Composable
fun FingeringToggle(score: Score? = null) {
    // Cada toque pasa al modo siguiente: no → básica → media → completa → no
    val lv = UiPrefs.fingeringLevel
    androidx.compose.material3.FilterChip(selected = lv != com.pianopro.core.fingering.FingeringLevel.NONE, onClick = { UiPrefs.nextFingeringLevel() },
        label = { androidx.compose.material3.Text("Digitación: ${lv.etiqueta}") })
    if (lv != com.pianopro.core.fingering.FingeringLevel.NONE)
        androidx.compose.material3.FilterChip(selected = UiPrefs.editFingers, onClick = { if (UiPrefs.editFingers) UiPrefs.endEditing() else UiPrefs.editFingers = true },
            label = { androidx.compose.material3.Text(if (UiPrefs.editFingers) "Toca una nota para cambiar su dedo" else "Corregir dedos") })
    if (score != null && lv != com.pianopro.core.fingering.FingeringLevel.NONE && UiPrefs.editFingers) RedigitarButton(score)
}

/**
 * Control de compases por línea: deslizador (Auto, 1…16) y casilla «Compases inteligentes»,
 * que hace que cada línea empiece y acabe con frases completas (las líneas pueden tener distinto número de compases).
 * Con menos compases por línea, la partitura reparte las notas en todo el ancho y se ve más grande y holgada.
 */
@Composable
fun BarsPerLineControl(modifier: Modifier = Modifier) {
    var v by remember { mutableStateOf(UiPrefs.barsPerLine.toFloat()) }
    androidx.compose.foundation.layout.Row(modifier, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
        val n = v.toInt()
        androidx.compose.material3.Text(if (n == 0) "Compases por línea: auto" else "Compases por línea: $n",
            style = androidx.compose.material3.MaterialTheme.typography.bodySmall, modifier = Modifier.width(150.dp))
        androidx.compose.material3.Slider(value = v, onValueChange = { v = Math.round(it).toFloat() },
            onValueChangeFinished = { UiPrefs.changeBarsPerLine(v.toInt()) },
            valueRange = 0f..16f, steps = 15, modifier = Modifier.weight(1f))
        androidx.compose.material3.FilterChip(selected = UiPrefs.smartLines, enabled = n > 0, onClick = { UiPrefs.toggleSmartLines() },
            label = { androidx.compose.material3.Text("Compases inteligentes") })
    }
}

/** Digitación ya calculada de las últimas partituras (para no repetir el cálculo al cambiar de pantalla). */
object FingeringCache {
    private val cache = object : LinkedHashMap<Score, Map<ScoreNote, Int>>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Score, Map<ScoreNote, Int>>?) = size > 6
    }

    /** Manos del alumno actual: al cambiar, los dedos ya calculados dejan de valer. */
    var hands: com.pianopro.core.fingering.HandProfile? = null
        @Synchronized set(v) { if (field != v) { field = v; cache.clear() } }

    /** Digitación completa de una partitura con tus correcciones ya puestas como dedos escritos. */
    @Synchronized private fun full(applied: Score): Map<ScoreNote, Int> = cache.getOrPut(applied) {
        val auto = AutoFingering.compute(applied, hands?.right ?: com.pianopro.core.fingering.HandSize(), hands?.left ?: com.pianopro.core.fingering.HandSize())
        applied.notes.associateWith { n -> n.finger ?: auto[n] }.filterValues { it != null }.mapValues { it.value!! }
    }

    /** Digitación completa: la escrita en la partitura, tus correcciones y, donde no hay, la calculada. */
    fun get(score: Score): Map<ScoreNote, Int> {
        val applied = FingerOverrides.apply(score)
        val f = full(applied)
        return if (applied === score) f else back(score, applied, f)
    }

    /** Los dedos que se escriben en un modo: siempre un subconjunto de la digitación completa (mismos dedos). */
    fun get(score: Score, level: com.pianopro.core.fingering.FingeringLevel): Map<ScoreNote, Int> {
        val applied = FingerOverrides.apply(score)
        val sel = com.pianopro.core.fingering.FingeringSelector.select(applied, full(applied), level)
        return if (applied === score) sel else back(score, applied, sel)
    }

    /** Pasa un mapa de dedos de la partitura con correcciones a las notas originales (mismo orden). */
    private fun back(score: Score, applied: Score, m: Map<ScoreNote, Int>): Map<ScoreNote, Int> {
        val out = HashMap<ScoreNote, Int>()
        score.notes.forEachIndexed { i, n -> m[applied.notes[i]]?.let { out[n] = it } }
        return out
    }
}
