package com.pianopro.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pianopro.app.PianoProApp
import com.pianopro.app.data.FingerLog
import com.pianopro.core.curriculum.CurriculumData
import com.pianopro.core.curriculum.ItemKind
import com.pianopro.core.model.Score
import com.pianopro.core.model.ScoreNote
import com.pianopro.core.practice.BarAction
import com.pianopro.core.practice.BarMenu
import com.pianopro.core.practice.BarPick
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** De qué obra es la partitura que se ve y qué cambia de una pantalla a otra. */
internal class BarSource(
    val pieceId: String, val itemId: String,
    /** Compás de la obra en el que empieza la partitura que se ve; null si es un ejercicio inventado (entonces vale [around]). */
    val first: Int? = 1,
    /** Los compases de la obra de los que sale un ejercicio inventado. */
    val around: IntRange? = null,
    /** La partitura que se ve es la obra entera, tal cual: sirve también para «Corregir dedos». */
    val whole: Boolean = true,
    /** Congela lo que está sonando y devuelve cómo seguir. */
    val hold: () -> (() -> Unit),
    /** Qué hacer al elegir «Ensayar» o «Tutor» si no es abrir esa pantalla (porque ya se está en ella). false = no ha cambiado nada: sigue lo que sonaba. */
    val onRehearse: ((IntRange) -> Boolean)? = null,
    val onTutor: ((IntRange) -> Boolean)? = null,
    /** Se han cambiado dedos. */
    val onFingers: () -> Unit = {},
    /** Algo que haya que saber al cambiar un dedo desde aquí. */
    val fingerHint: String? = null,
)

/** El menú que sale al dejar pulsado un compás. Uno por partitura: ver [rememberBarMenu]. */
class BarMenuState internal constructor(private val vm: MainViewModel, private val scope: CoroutineScope) {
    internal class Press(val x: Int, val top: Int, val bottom: Int)
    private enum class Stage { MENU, FINGERS, HOMEWORK, REASON }

    internal var source: BarSource? = null
    /** Compases dibujados en los que se dejó el dedo y al que ha llegado arrastrándolo; null = no hay nada elegido. */
    private var start by mutableStateOf<Int?>(null)
    private var reached = 0
    /** El dedo sigue puesto: aún se están eligiendo compases. */
    internal var dragging by mutableStateOf(false)
        private set
    private var press by mutableStateOf<Press?>(null)
    private var pick by mutableStateOf<BarPick?>(null)
    private var full: Score? = null
    private var stage by mutableStateOf(Stage.MENU)
    private var resume: (() -> Unit)? = null
    /** Desde que se deja pulsado un compás hasta que se cierra el menú y lo que se abre desde él: la pantalla espera para seguir con lo suyo. */
    val isOpen: Boolean get() = start != null
    internal val whole: Boolean get() = source?.whole != false

    /** Se ha dejado pulsado el compás dibujado [index]. El menú sale al levantar el dedo ([drop]). false = no se puede elegir ahora. */
    internal fun begin(index: Int, pickup: Boolean): Boolean {
        val s = source ?: return false
        if (isOpen || s.first == null && s.around == null) return false
        val piece = vm.piece(s.pieceId) ?: return false
        start = BarMenu.barAt(index, pickup); reached = start!!; dragging = true
        resume = s.hold()
        scope.launch {
            try {
                val score = vm.loadScore(piece)
                if (!isOpen) return@launch
                full = score; stage = Stage.MENU; choosing()
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                com.pianopro.app.debug.DebugLog.log("menú compás", "no se pudo abrir: $e"); close()
            }
        }
        return true
    }

    /** El dedo está ahora sobre el compás dibujado [index]. true si cambia lo elegido. */
    internal fun drag(index: Int, pickup: Boolean): Boolean {
        val at = BarMenu.barAt(index, pickup)
        // En un ejercicio inventado se eligen los compases de los que sale: arrastrar por él no dice nada
        if (!dragging || at == reached || source?.first == null) return false
        reached = at; choosing()
        return true
    }

    /** Se ha levantado el dedo: sale el menú junto al último compás. [x], [top] y [bottom], dónde está dentro de la partitura (en dp). */
    internal fun drop(x: Int, top: Int, bottom: Int) { if (dragging) { dragging = false; press = Press(x, top, bottom) } }

    private fun choosing() {
        val s = source ?: return; val a = start ?: return; val total = full?.totalMeasures() ?: return
        pick = s.first?.let { f -> BarPick.dragged(a + f - 1, reached + f - 1, total) } ?: s.around?.let { BarPick.of(it, total) }
    }

    /** Se cierra y sigue lo que estuviera sonando. */
    internal fun close() { start = null; dragging = false; press = null; pick = null; full = null; resume?.invoke(); resume = null }
    /** Se cierra; si se ha ido a otra cosa ([gone]), lo que sonaba no sigue. */
    private fun away(gone: Boolean) { if (gone) resume = null; close() }

    /** Los compases que se marcan en una partitura que se ve, de [shown] compases. */
    internal fun marked(shown: Int): IntRange? {
        val a = start ?: return null; val p = pick ?: return null
        val first = source?.first ?: return a..a
        return BarMenu.visible(p.bars, first, shown)
    }

    private fun choose(a: BarAction) {
        val s = source ?: return; val bars = pick?.bars ?: return
        when (a) {
            BarAction.EDITAR_DIGITOS -> stage = Stage.FINGERS
            BarAction.DEBERES -> stage = Stage.HOMEWORK
            BarAction.ENSAYAR -> away(s.onRehearse?.invoke(bars) ?: goTo(Screen.PracticeS(s.pieceId, s.itemId)) { TeacherLink.pending = TeacherLink.Passage(s.pieceId, bars.first, bars.last, null) })
            BarAction.TUTOR -> away(s.onTutor?.invoke(bars) ?: goTo(Screen.TutorS(s.pieceId, s.itemId)) { TeacherLink.pendingTutor = s.pieceId to bars })
        }
    }
    /** Si la pieza está bloqueada, «go» lo explica y los compases no se quedan pendientes para otra vez. */
    private fun goTo(s: Screen, prepare: () -> Unit): Boolean { val free = vm.lockOf(s) == null; if (free) prepare(); vm.go(s); return free }

    @Composable
    internal fun Content() {
        val p = pick ?: return; val at = press ?: return; val s = source ?: return
        when (stage) {
            Stage.MENU -> Popup(remember(at) { Beside(at, density = 0f) }.also { it.density = LocalDensity.current.density }, onDismissRequest = ::close, properties = PopupProperties(focusable = true)) { Menu(s, p) }
            Stage.FINGERS -> full?.let { score -> BarFingers(score, p, s.fingerHint) { changed ->
                if (changed) { s.onFingers(); stage = Stage.REASON; FingerLog.ask(FingerLog.pending) } else close()
            } }
            // Con el motivo contestado (o sin nada que preguntar), sigue lo que estaba sonando
            Stage.REASON -> { val asking = FingerLog.asking; LaunchedEffect(asking) { if (asking == null) close() } }
            Stage.HOMEWORK -> com.pianopro.app.ui.screens.SendPassage(vm, s.pieceId, s.itemId, p.bars, ::close)
        }
    }

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    private fun Menu(s: BarSource, p: BarPick) {
        val app = LocalContext.current.applicationContext as PianoProApp
        val students by app.classroom.students.collectAsStateWithLifecycle()
        val signedIn = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser != null
        val sight = vm.item(s.itemId)?.kind == ItemKind.PRIMERA_VISTA
        val options = BarMenu.options(s.pieceId, practice = !sight, students = if (signedIn) students.count { it.active } else 0)
        Surface(shape = RoundedCornerShape(16.dp), shadowElevation = 10.dp, tonalElevation = 2.dp, color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.width(360.dp).heightIn(max = (LocalConfiguration.current.screenHeightDp - 24).dp).verticalScroll(rememberScrollState()).padding(vertical = 12.dp)) {
                Text(p.text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Navy, modifier = Modifier.padding(horizontal = 16.dp))
                if (s.first == null) Text("De estos compases de la obra sale el ejercicio.", style = MaterialTheme.typography.bodySmall, color = Color.Gray, modifier = Modifier.padding(horizontal = 16.dp))
                if (p.total > 1) FlowRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Stepper("Del", p.from, p.canStartEarlier, p.canStartLater, "un compás antes", "un compás después", { pick = p.startEarlier() }) { pick = p.startLater() }
                    Stepper("al", p.to, p.canEndEarlier, p.canEndLater, "un compás antes", "un compás después", { pick = p.endEarlier() }) { pick = p.endLater() }
                }
                if (s.first != null && p.size < p.total) TextButton(onClick = { pick = p.all() }, modifier = Modifier.padding(horizontal = 8.dp)) { Text("Toda la obra (${p.total} compases)") }
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                for (o in options) Text(when (o) {
                    BarAction.EDITAR_DIGITOS -> "Editar dígitos"
                    BarAction.ENSAYAR -> "Ensayar"
                    BarAction.TUTOR -> "Tutor"
                    BarAction.DEBERES -> "Mandar a un alumno como deberes"
                }, style = MaterialTheme.typography.titleMedium, modifier = Modifier.fillMaxWidth().clickable { choose(o) }.padding(horizontal = 16.dp, vertical = 14.dp))
            }
        }
    }

    @Composable
    private fun Stepper(label: String, n: Int, less: Boolean, more: Boolean, lessText: String, moreText: String, onLess: () -> Unit, onMore: () -> Unit) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            FilledTonalIconButton(onClick = onLess, enabled = less, modifier = Modifier.semantics { contentDescription = "$label: $lessText" }) { Text("−", style = MaterialTheme.typography.titleLarge) }
            Text("$n", Modifier.widthIn(min = 28.dp), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold)
            FilledTonalIconButton(onClick = onMore, enabled = more, modifier = Modifier.semantics { contentDescription = "$label: $moreText" }) { Text("+", style = MaterialTheme.typography.titleLarge) }
        }
    }

    /** Debajo del compás; si no cabe, encima, y si tampoco, a un lado. */
    private class Beside(private val at: Press, var density: Float) : PopupPositionProvider {
        override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
            fun px(dp: Int) = Math.round(dp * density)
            val gap = px(8); val w = popupContentSize.width; val h = popupContentSize.height
            val x = anchorBounds.left + px(at.x); val top = anchorBounds.top + px(at.top); val bottom = anchorBounds.top + px(at.bottom)
            val maxX = maxOf(0, windowSize.width - w); val maxY = maxOf(0, windowSize.height - h)
            if (bottom + gap in 0..maxY) return IntOffset((x - w / 2).coerceIn(0, maxX), bottom + gap)
            if (top - gap - h in 0..maxY) return IntOffset((x - w / 2).coerceIn(0, maxX), top - gap - h)
            val side = px(56)
            return IntOffset((if (x + side + w <= windowSize.width) x + side else x - side - w).coerceIn(0, maxX), (top - h / 3).coerceIn(0, maxY))
        }
    }
}

/**
 * El menú de los compases de una partitura (ver [SheetMusic]). [first] es el compás de la obra en el que empieza lo que se ve y
 * [rehearsing] dice si hay un ensayo en marcha, también entre dos vueltas.
 */
@Composable
internal fun rememberBarMenu(vm: MainViewModel, pieceId: String, itemId: String = barItem(vm, pieceId), first: Int? = 1, around: IntRange? = null, whole: Boolean = first == 1,
                             rehearsing: () -> Boolean = { vm.practice.running }, voice: TutorVoice? = null, onRehearse: ((IntRange) -> Boolean)? = null, onTutor: ((IntRange) -> Boolean)? = null,
                             onFingers: () -> Unit = {}, fingerHint: String? = null): BarMenuState {
    val scope = rememberCoroutineScope()
    val menu = remember(pieceId) { BarMenuState(vm, scope) }
    val source = BarSource(pieceId, itemId, first, around, whole, { hold(vm, rehearsing(), voice) }, onRehearse, onTutor, onFingers, fingerHint)
    SideEffect { menu.source = source }
    DisposableEffect(menu) { onDispose { menu.close() } }
    return menu
}

/** Congela lo que esté sonando, sin tocar lo que ya estaba en pausa, y devuelve cómo seguir. */
private fun hold(vm: MainViewModel, rehearsing: Boolean, voice: TutorVoice?): () -> Unit {
    val song = vm.player.state.value.playing && !vm.player.paused
    val rehearsal = rehearsing && !vm.practice.paused
    if (song) vm.player.paused = true
    if (rehearsal) vm.practice.togglePause()
    voice?.hold()
    return {
        if (song) vm.player.paused = false
        if (rehearsal && vm.practice.paused) vm.practice.togglePause()
        voice?.release()
    }
}

/** El ejercicio del curso al que pertenece la pieza, para las pantallas que solo saben qué pieza es. */
private fun barItem(vm: MainViewModel, pieceId: String): String = vm.stack.asReversed().firstNotNullOfOrNull { s -> (s as? Screen.PieceS)?.takeIf { it.pieceId == pieceId }?.itemId }
    ?: CurriculumData.allSteps.asSequence().flatMap { it.items }.firstOrNull { i -> i.options.any { it.id == pieceId } }?.id ?: MainViewModel.FUN_ITEM

/** Edición rápida: los compases elegidos en grande, con todos sus dedos; al tocar una nota se cambia el suyo. Vale para toda la app. */
@Composable
private fun BarFingers(full: Score, pick: BarPick, hint: String?, onDone: (changed: Boolean) -> Unit) {
    val version = FingerOverrides.version
    val before = remember { version }
    class Shown(val passage: BarMenu.FingerPassage, val mine: Set<ScoreNote>)
    val shown by produceState<Shown?>(null, version) {
        value = withContext(Dispatchers.Default) {
            val p = BarMenu.fingerPassage(full, pick.bars, FingeringCache.get(full))
            val mine = FingerOverrides.mine(full).toSet()
            Shown(p, p.score.notes.filterIndexedTo(HashSet()) { i, _ -> p.notes[i] in mine })
        }
    }
    var tapped by remember { mutableStateOf<ScoreNote?>(null) }
    val done = { onDone(version != before) }
    Dialog(onDismissRequest = done, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxWidth(0.96f), shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.padding(16.dp).heightIn(max = (LocalConfiguration.current.screenHeightDp - 72).dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("Editar dígitos · ${pick.text.replaceFirstChar { it.lowercase() }}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Navy)
                        Text("Toca una nota para cambiar su dedo.", style = MaterialTheme.typography.bodyMedium)
                    }
                    Button(onClick = done) { Text("Listo") }
                }
                val s = shown
                if (s == null) CircularProgressIndicator()
                else Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    SheetMusic(s.passage.score, zoom = 1.0, edit = FingerEdit(s.mine) { n -> tapped = s.passage.notes[s.passage.score.notes.indexOf(n)] })
                }
            }
        }
        tapped?.let { n -> FingerDialog(full, n, hint) { tapped = null } }
    }
}
