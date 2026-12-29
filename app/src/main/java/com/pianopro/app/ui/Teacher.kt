package com.pianopro.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.pianopro.core.analysis.PieceAnalysis
import com.pianopro.core.analysis.PieceAnalyzer
import com.pianopro.core.analysis.Point
import com.pianopro.core.analysis.Tone
import com.pianopro.core.model.Hand
import com.pianopro.core.model.Score
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Pasaje que el profesor manda ensayar desde la ficha de la obra: lo recoge la pantalla de ensayo al abrirse. */
object TeacherLink {
    data class Passage(val pieceId: String, val fromBar: Int, val toBar: Int, val hand: Hand?)
    var pending: Passage? = null
    fun take(pieceId: String): Passage? = pending?.takeIf { it.pieceId == pieceId }.also { if (it != null) pending = null }

    /** Compases que hay que abrir en el tutor: los recoge él al abrirse. */
    var pendingTutor: Pair<String, IntRange>? = null
    fun takeTutor(pieceId: String): IntRange? = pendingTutor?.takeIf { it.first == pieceId }?.second.also { pendingTutor = null }

    /** Obra que hay que abrir en el ensayo guiado (el Tutor manda allí a afianzar un tramo). */
    var pendingGuided: String? = null
    fun takeGuided(pieceId: String): Boolean = (pendingGuided == pieceId).also { pendingGuided = null }

    /** Ejercicios técnicos que propone el profesor (escala, arpegio, acordes), abiertos como una pieza más. */
    private val techPieces = HashMap<String, com.pianopro.core.curriculum.Piece>()
    fun techPiece(id: String) = techPieces[id]
    fun openExercise(spec: com.pianopro.core.technique.TechniqueSpec): String {
        val id = "tec-profesor-" + listOf(spec.type, spec.key, spec.hands, spec.octaves, spec.noteValue, spec.pattern, spec.mode, spec.staccato).joinToString("-")
        techPieces[id] = com.pianopro.core.curriculum.Piece(id, spec.title, "Ejercicio técnico", com.pianopro.core.curriculum.PieceSource.Tecnica(spec))
        return id
    }
}

/**
 * Compases donde se tropieza en los ensayos de cada obra (ver [com.pianopro.core.practice.TroubleBars]).
 * Hasta la 0.17.0 se guardaban en «profesor_fallos», pero esas cuentas no valen: los fallos de un ensayo se apuntaban otra
 * vez al abrir cualquier obra, aunque fuera otra, y no se borraban al tocar bien el compás.
 */
object TeacherErrors {
    private fun prefs(ctx: android.content.Context) = ctx.getSharedPreferences("profesor_tropiezos", android.content.Context.MODE_PRIVATE)
    fun get(ctx: android.content.Context, key: String): Map<Int, Int> =
        com.pianopro.core.practice.TroubleBars.shown(com.pianopro.core.practice.TroubleBars.decode(prefs(ctx).getString(key, null)))
    @Synchronized fun add(ctx: android.content.Context, key: String, passes: List<com.pianopro.core.practice.BarPass>, cleanCounts: Boolean) {
        val m = com.pianopro.core.practice.TroubleBars.update(com.pianopro.core.practice.TroubleBars.decode(prefs(ctx).getString(key, null)), passes, cleanCounts)
        com.pianopro.app.debug.DebugLog.log("tropiezos", "$key: ${passes.size} vueltas, fallos en ${passes.flatMap { it.failed }}, limpias ${passes.flatMap { it.clean }} (cuentan=$cleanCounts) -> $m")
        prefs(ctx).edit().putString(key, com.pianopro.core.practice.TroubleBars.encode(m)).apply()
    }
}

/** Análisis ya hecho de las últimas obras (para abrir el profesor al instante la segunda vez). */
private object AnalysisCache {
    private val cache = object : LinkedHashMap<Pair<Score, Int>, PieceAnalysis>(4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Pair<Score, Int>, PieceAnalysis>?) = size > 4
    }
    @Synchronized fun get(key: Pair<Score, Int>) = cache[key]
    @Synchronized fun put(key: Pair<Score, Int>, a: PieceAnalysis) { cache[key] = a }
}

/**
 * «El profesor recomienda»: ejercicios técnicos relacionados con la obra (su escala, su posición, su dificultad rítmica…),
 * con un botón para hacer cada uno. Sale en la ficha de la obra y en el ensayo, también fuera de los cursos.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecommendedExercises(piece: com.pianopro.core.curriculum.Piece, score: Score, targetBpm: Double, onExercise: (com.pianopro.core.technique.TechniqueSpec) -> Unit) {
    val src = piece.source
    if (src is com.pianopro.core.curriculum.PieceSource.Tecnica || src is com.pianopro.core.curriculum.PieceSource.Oido || src is com.pianopro.core.curriculum.PieceSource.Escrita) return
    val key = score to Math.round(targetBpm).toInt()
    val recs by produceState<List<com.pianopro.core.analysis.Recommendation>?>(null, score, targetBpm) {
        value = withContext(Dispatchers.Default) {
            runCatching {
                val a = AnalysisCache.get(key) ?: PieceAnalyzer.analyze(score, targetBpm).also { AnalysisCache.put(key, it) }
                com.pianopro.core.analysis.ExerciseAdvisor.recommend(score, a, targetBpm)
            }.getOrNull()
        }
    }
    val list = recs ?: return
    if (list.isEmpty()) return
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFFFFF8E1)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("🎓  Ejercicios recomendados antes de tocarla", fontWeight = FontWeight.Bold, color = Navy)
        for (r in list) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text(r.spec.title, fontWeight = FontWeight.Medium, fontSize = 15.sp)
                Text(r.why, fontSize = 13.sp, color = Color(0xFF555555))
            }
            androidx.compose.material3.OutlinedButton(onClick = { onExercise(r.spec) }) { Text("Hacerlo") }
        }
    }
}

/** Botón «Consejos» de la barra de arriba. */
@Composable
fun TeacherButton(onClick: () -> Unit) {
    Box(Modifier.padding(horizontal = 4.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick)
        .semantics { contentDescription = "Consejos: qué tiene de difícil la obra" }
        .padding(horizontal = 8.dp, vertical = 4.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("🎓", fontSize = 16.sp, lineHeight = 17.sp)
            Text("Consejos", color = Color.White, fontSize = 10.sp, lineHeight = 11.sp)
        }
    }
}

private fun toneColor(t: Tone) = when (t) {
    Tone.KEY -> Color(0xFF2E6FB5)
    Tone.CRITICAL -> Color(0xFFC0392B)
    Tone.TIP -> Color(0xFF2E8B57)
    Tone.INFO -> Color(0xFFB0A898)
}

/**
 * El informe del profesor a pantalla completa. [onPractice], si se da, añade a cada pasaje un botón para ensayarlo.
 * [errorsByBar]: fallos del ensayo en curso, para comentarlos.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TeacherDialog(
    score: Score,
    targetBpm: Double,
    title: String,
    composer: String? = null,
    errorsKey: String? = null,
    errorsByBar: Map<Int, Int> = emptyMap(),
    onPractice: ((fromBar: Int, toBar: Int, hand: Hand?) -> Unit)? = null,
    onExercise: ((com.pianopro.core.technique.TechniqueSpec) -> Unit)? = null,
    /** Abre el tutor, que enseña la obra paso a paso. */
    onTutor: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val history = remember(errorsKey) { errorsKey?.let { TeacherErrors.get(ctx, it) }.orEmpty() }
    val noErrors = errorsByBar.isEmpty() && history.isEmpty()
    val key = score to Math.round(targetBpm).toInt()
    var failed by remember { mutableStateOf<String?>(null) }
    val analysis by produceState(AnalysisCache.get(key)?.takeIf { noErrors }, score, targetBpm, errorsByBar) {
        value = withContext(Dispatchers.Default) {
            runCatching {
                val fingers = runCatching { FingeringCache.get(score) }.getOrDefault(emptyMap())
                PieceAnalyzer.analyze(score, targetBpm, fingers, errorsByBar, history, title, composer).also { if (noErrors) AnalysisCache.put(key, it) }
            }.onFailure { failed = it.toString(); com.pianopro.app.debug.DebugLog.log("profesor", "error al analizar: $it") }.getOrNull()
        }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().background(Navy).padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("🎓", fontSize = 22.sp, modifier = Modifier.padding(horizontal = 8.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Consejos para tocarla", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text(title, color = Color(0xCCFFFFFF), fontSize = 13.sp, maxLines = 1)
                    }
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, "Cerrar", tint = Color.White) }
                }
                val a = analysis
                if (a == null && failed != null) Text("No he podido analizar esta partitura ($failed).", modifier = Modifier.padding(24.dp), color = BadRed)
                else if (a == null) Row(Modifier.padding(24.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(Modifier.size(24.dp)); Text("Analizando la partitura…")
                } else {
                    var showChords by remember { mutableStateOf(false) }
                    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        item {
                            Column(Modifier.padding(top = 14.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFFFFF4DC)).padding(14.dp)) {
                                Text(a.keyName, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = Navy)
                                Text(a.summary, fontSize = 14.sp)
                                Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text("Dificultad:", fontSize = 13.sp)
                                    for (i in 1..5) Box(Modifier.size(width = 22.dp, height = 8.dp).clip(RoundedCornerShape(4.dp))
                                        .background(if (i <= a.level) Gold else Color(0xFFE6E0D4)))
                                    Text(a.levelName, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                }
                                Text("Análisis automático a partir de las notas: tómalo como la opinión de un profesor, no como una verdad absoluta.",
                                    fontSize = 11.sp, color = Color.Gray, modifier = Modifier.padding(top = 4.dp))
                            }
                        }
                        if (onTutor != null) item(key = "tutor") {
                            androidx.compose.material3.Button(onClick = onTutor, modifier = Modifier.fillMaxWidth()) { Text("👩‍🏫  Enséñame a tocarla, paso a paso") }
                        }
                        for (sec in a.sections) {
                            item(key = "t-" + sec.title) {
                                Column(Modifier.padding(top = 8.dp)) {
                                    Label(sec.title)
                                    sec.intro?.let { Text(it, fontSize = 12.sp, color = Color.Gray) }
                                }
                            }
                            items(sec.points) { p -> PointCard(p, onPractice, onExercise) }
                            if (sec.title.startsWith("Acordes")) item(key = "chords") {
                                Column {
                                    TextButton(onClick = { showChords = !showChords }) {
                                        Text(if (showChords) "Ocultar los acordes compás a compás" else "Ver los acordes compás a compás")
                                    }
                                    if (showChords) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        for (b in a.chordChart) Column(Modifier.widthIn(min = 64.dp).clip(RoundedCornerShape(8.dp)).background(Color.White)
                                            .border(1.dp, Color(0xFFE6E0D4), RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 4.dp)) {
                                            Text(if (b.bar == 0) "anacrusa" else "c. ${b.bar}", fontSize = 10.sp, color = Color.Gray)
                                            if (b.chords.isEmpty()) Text("—", fontSize = 15.sp)
                                            for (c in b.chords) Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Text(c.name, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Navy)
                                                Text(c.roman, fontSize = 11.sp, color = Color(0xFF2E6FB5))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        item { Box(Modifier.height(32.dp)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun PointCard(p: Point, onPractice: ((Int, Int, Hand?) -> Unit)?, onExercise: ((com.pianopro.core.technique.TechniqueSpec) -> Unit)?) {
    Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min).clip(RoundedCornerShape(10.dp)).background(Color.White)) {
        Box(Modifier.width(5.dp).fillMaxHeight().background(toneColor(p.tone)))
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(p.text, fontSize = 15.sp, fontWeight = if (p.tone == Tone.CRITICAL || p.tone == Tone.KEY) FontWeight.SemiBold else FontWeight.Normal)
            p.advice?.let { Text("Consejo: $it", fontSize = 13.sp, fontStyle = FontStyle.Italic, color = Color(0xFF555555)) }
            val from = p.fromBar; val to = p.toBar
            if (onPractice != null && from != null && to != null && p.practice)
                TextButton(onClick = { onPractice(maxOf(1, from), maxOf(1, to), p.hand) }, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                    Text("▶ Practicar " + (if (from == to) "el compás ${maxOf(1, from)}" else "los compases ${maxOf(1, from)}–$to") +
                        (p.hand?.let { " (${it.etiqueta})" } ?: ""), fontWeight = FontWeight.Bold)
                }
            val ex = p.exercise
            if (onExercise != null && ex != null)
                TextButton(onClick = { onExercise(ex) }, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                    Text("▶ Practicar: ${ex.title}", fontWeight = FontWeight.Bold)
                }
        }
    }
}
