package com.pianopro.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pianopro.core.arrange.Arranger
import com.pianopro.core.curriculum.Piece
import com.pianopro.core.eval.Estrellas
import com.pianopro.core.model.Score
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Estrellas de dificultad de cada obra, con el arreglo que tenga puesto. Lo calculado se guarda para no leer otra vez las partituras. */
object Stars {
    /** Cambiarlo al tocar el cálculo de [Estrellas]: lo guardado con otro número no vale. */
    private const val VERSION = "5"
    private var prefs: android.content.SharedPreferences? = null
    private val known = mutableStateMapOf<String, Int>()
    /** De una en una: con la biblioteca llena no se cargan todas las partituras a la vez. */
    private val turn = Mutex()

    fun init(ctx: android.content.Context) {
        if (prefs != null) return
        val pr = ctx.getSharedPreferences("estrellas", android.content.Context.MODE_PRIVATE)
        prefs = pr
        if (pr.getString("version", null) != VERSION) pr.edit().clear().putString("version", VERSION).apply()
        for ((k, v) in pr.all) if (v is Int) known[k] = v
    }

    /** Las obras de los programas de conservatorio, para reconocerlas entre las canciones importadas. Se leen una vez y solo si hacen falta. */
    private var works: List<Pair<Estrellas.Firma, Int>>? = null
    private fun works(vm: MainViewModel) = works ?: Estrellas.conocidas.mapNotNull { (file, n) ->
        runCatching { Estrellas.firma(vm.scores.repertoire(file)) to n }.getOrNull()
    }.also { works = it }

    private fun key(p: Piece) = "${p.id}|" + if (Arrangements.isArranged(p)) Arrangements.get(p.id).toString() else ""

    /** Las estrellas de la obra, o null si no lleva o aún no se han calculado (ver [compute]). */
    fun of(p: Piece): Int? = when {
        !Estrellas.aplica(p) -> null
        !Arrangements.isArranged(p) -> Estrellas.delPrograma(p) ?: Estrellas.fijadas(p) ?: known[key(p)] ?: Estrellas.deLaEscuela(p)
        else -> known[key(p)]
    }

    /** El curso de los programas en que está la obra, también si es una canción importada que se ha reconocido. */
    fun ofProgram(p: Piece): Int? = Estrellas.delPrograma(p) ?: known["${key(p)}#programa"]

    /** Si falta calcularlas. Mientras, las de la Escuela salen con las de su curso. */
    fun isPending(p: Piece): Boolean = Estrellas.aplica(p) && key(p) !in known && (Arrangements.isArranged(p) || Estrellas.delPrograma(p) == null && Estrellas.fijadas(p) == null)

    /** Las calcula si faltan. Una partitura que aún no se ha descargado no se descarga por esto. */
    suspend fun compute(vm: MainViewModel, p: Piece) {
        if (!isPending(p) || !vm.scores.isCached(p)) return
        turn.withLock {
            if (!isPending(p)) return
            val k = key(p)
            val arr = if (Arrangements.isArranged(p)) Arrangements.get(p.id) else null
            val (n, found) = withContext(Dispatchers.Default) {
                runCatching {
                    val original = vm.scores.load(p, keep = false)
                    // Al tempo que se pide, si es menor que el escrito
                    val top = vm.scores.targetTempo(p, original)
                    fun value(s: Score) = Estrellas.valor(if (top < s.baseTempo) s.copy(tempos = s.tempos.map { it.copy(bpm = it.bpm * top / s.baseTempo) }) else s)
                    val v = value(original)
                    val school = Estrellas.deLaEscuela(p)
                    val found = if (school != null) null else Estrellas.firma(original).let { f -> works(vm).firstOrNull { it.first.esLaMisma(f) }?.second }
                    val whole = Estrellas.delPrograma(p) ?: Estrellas.fijadas(p) ?: school?.let { Estrellas.conCurso(it, v) } ?: found ?: Estrellas.redondear(v)
                    val n = if (arr == null) whole else Estrellas.conArreglo(whole, v, value(Arranger.arrange(original, arr)))
                    n to found
                }.getOrNull()
            } ?: return
            if (found != null) { known["$k#programa"] = found; prefs?.edit()?.putInt("$k#programa", found)?.apply() }
            known[k] = n
            prefs?.edit()?.putInt(k, n)?.apply()
        }
    }
}

/** Las estrellas de [p], calculándolas si faltan. */
@Composable
fun starsOf(vm: MainViewModel, p: Piece): Int? {
    val n = Stars.of(p)
    val pending = Stars.isPending(p)
    LaunchedEffect(p.id, pending) { if (pending) Stars.compute(vm, p) }
    return n
}

private val StarText = Color(0xFF8A6116)   // dorado más oscuro: se lee bien en letra pequeña

/** «★ 6» para las listas, detrás de [before] (formato, autor…). */
@Composable
fun StarLine(vm: MainViewModel, p: Piece?, before: String = "", onDark: Boolean = false) {
    val n = p?.let { starsOf(vm, it) }
    if (n == null) { if (before.isNotEmpty()) Text(before, style = MaterialTheme.typography.bodySmall); return }
    Text(buildAnnotatedString {
        if (before.isNotEmpty()) append("$before · ")
        withStyle(SpanStyle(color = if (onDark) Gold else StarText, fontWeight = FontWeight.Bold)) { append("★ $n") }
    }, style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.clearAndSetSemantics { contentDescription = (if (before.isNotEmpty()) "$before, " else "") + "dificultad $n de ${Estrellas.MAX}" })
}

/** Las diez estrellas de la ficha, el curso al que equivalen y, al tocarlas, el porqué. */
@Composable
fun StarRating(vm: MainViewModel, p: Piece, score: Score) {
    val n = starsOf(vm, p) ?: return
    var open by rememberSaveable(p.id) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clickable(onClickLabel = "Ver por qué") { open = !open }.padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(buildAnnotatedString {
                withStyle(SpanStyle(color = Gold)) { append("★".repeat(n)) }
                withStyle(SpanStyle(color = Color(0xFFD8D2C6))) { append("★".repeat(Estrellas.MAX - n)) }
            }, fontSize = 24.sp, letterSpacing = 2.sp, maxLines = 1, modifier = Modifier.clearAndSetSemantics { contentDescription = "Dificultad" })
            Text("$n de ${Estrellas.MAX}", style = MaterialTheme.typography.bodyMedium)
        }
        val arranged = Arrangements.isArranged(p)
        Text("Como ${Estrellas.curso(n)}" + (if (arranged) ", con el arreglo" else "") + " · ¿Por qué? " + if (open) "▴" else "▾",
            style = MaterialTheme.typography.bodySmall, color = Color(0xFF5A6270))
    }
    if (open) SectionCard {
        Text("¿Por qué $n ${if (n == 1) "estrella" else "estrellas"}?", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        val school = Estrellas.deLaEscuela(p)
        val program = Stars.ofProgram(p)
        if (program != null) Text("En los conservatorios se estudia hacia ${Estrellas.curso(program)}.", style = MaterialTheme.typography.bodyMedium)
        if (school != null) Text("Aquí se empieza en ${Estrellas.curso(school)} de la Escuela PianoPRO.", style = MaterialTheme.typography.bodyMedium)
        for (m in remember(score) { Estrellas.motivos(score) }) Text("• $m", style = MaterialTheme.typography.bodyMedium)
        Text("Cada estrella equivale, más o menos, a un curso de conservatorio." + when {
            program != null -> ""
            Estrellas.fijadas(p) != null && !Arrangements.isArranged(p) -> " Esta lleva la del curso en que se estudia aquí."
            else -> " Aquí la calcula la app con las notas y la velocidad: puede variar un curso arriba o abajo."
        },
            style = MaterialTheme.typography.bodySmall, color = Color(0xFF5A6270))
    }
}
