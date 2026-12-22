package com.pianopro.app.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.pianopro.core.arrange.ArrangePreset
import com.pianopro.core.arrange.Arrangement as Arr
import com.pianopro.core.arrange.Arranger
import com.pianopro.core.arrange.LeftLevel
import com.pianopro.core.arrange.RightLevel
import com.pianopro.core.curriculum.Piece
import com.pianopro.core.curriculum.PieceSource
import com.pianopro.core.model.Score

/**
 * Arreglo elegido para cada pieza (se guarda por pieza): grado de cada mano y tonalidad fácil. La partitura arreglada
 * sustituye a la original en toda la app: partitura, digitación, reproducción, modo ensayo y evaluación.
 */
object Arrangements {
    private var prefs: android.content.SharedPreferences? = null
    private val arrs = mutableStateMapOf<String, Arr>()

    fun init(ctx: android.content.Context) {
        if (prefs != null) return
        prefs = ctx.getSharedPreferences("arreglos", android.content.Context.MODE_PRIVATE)
        for ((k, v) in prefs!!.all) parse(v as? String)?.let { arrs[k] = it }
    }

    /** "DERECHA,IZQUIERDA,tonalidad" o, de la 0.13.21, el nombre del grado general. */
    private fun parse(v: String?): Arr? {
        if (v == null) return null
        val p = v.split(',')
        if (p.size == 3) return Arr(
            RightLevel.entries.firstOrNull { it.name == p[0] } ?: RightLevel.ORIGINAL,
            LeftLevel.entries.firstOrNull { it.name == p[1] } ?: LeftLevel.ORIGINAL,
            p[2] == "1")
        return ArrangePreset.entries.firstOrNull { it.name == v }?.arrangement
    }

    /** Los ejercicios técnicos generados no se arreglan. */
    fun applies(p: Piece): Boolean = p.source !is PieceSource.Tecnica

    fun get(pieceId: String): Arr = arrs[pieceId] ?: Arr()

    /** true si la pieza se está tocando con algún arreglo. */
    fun isArranged(p: Piece): Boolean = applies(p) && !get(p.id).isOriginal

    fun set(pieceId: String, a: Arr) {
        if (a.isOriginal) arrs.remove(pieceId) else arrs[pieceId] = a
        prefs?.edit()?.apply {
            if (a.isOriginal) remove(pieceId) else putString(pieceId, "${a.right.name},${a.left.name},${if (a.easyKey) 1 else 0}")
        }?.apply()
    }

    /**
     * Clave con la que se guarda el aprendizaje del modo ensayo: la obra original y cada arreglo (incluida cada
     * combinación por manos y la tonalidad fácil) cuentan como canciones distintas. La original conserva la clave
     * de siempre (el id de la pieza), así no se pierde lo aprendido antes de esta versión.
     */
    fun progressKey(p: Piece): String {
        // Los escalones del 60 y el 80 % son la misma obra: comparten el ensayo
        val id = com.pianopro.core.curriculum.stageBase(p.id)
        if (!isArranged(p)) return id
        val a = get(p.id)
        return "$id#arreglo:${a.right.name},${a.left.name},${if (a.easyKey) 1 else 0}"
    }

    /** «la obra original» o «el arreglo medio», para los textos del modo ensayo. */
    fun versionName(p: Piece): String = if (!isArranged(p)) "la obra original" else "el arreglo ${describe(get(p.id))}"

    fun apply(p: Piece, score: Score): Score = if (!applies(p)) score else Arranger.arrange(score, get(p.id))

    /** Texto corto para la nota de evaluación, p. ej. «medio» o «derecha solo melodía, izquierda original». */
    fun describe(a: Arr): String = a.preset?.takeIf { it != ArrangePreset.NONE }?.etiqueta
        ?: if (a.right == RightLevel.ORIGINAL && a.left == LeftLevel.ORIGINAL) "con tonalidad fácil"
        else "derecha ${a.right.etiqueta}, izquierda ${a.left.etiqueta}"
}

private fun cap(s: String) = s.replaceFirstChar { it.uppercase() }

/**
 * Selector del Arreglador: grados generales (sin arreglo, ligero, intermedio, medio, profundo), «Por manos» para
 * elegir el grado de cada mano por separado y «Tonalidad fácil».
 */
@Composable
fun ArrangerSelector(piece: Piece, twoHands: Boolean = true) {
    if (!Arrangements.applies(piece)) return
    val a = Arrangements.get(piece.id)
    var byHands by remember(piece.id) { mutableStateOf(a.preset == null) }
    fun set(n: Arr) = Arrangements.set(piece.id, n)
    Column {
        Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Arreglo:", style = MaterialTheme.typography.labelLarge)
            for (p in ArrangePreset.entries)
                FilterChip(selected = !byHands && a.preset == p, onClick = { byHands = false; set(p.arrangement.copy(easyKey = a.easyKey)) },
                    label = { Text(cap(p.etiqueta)) })
            if (twoHands) FilterChip(selected = byHands, onClick = { byHands = !byHands }, label = { Text("Por manos") })
            FilterChip(selected = a.easyKey, onClick = { set(a.copy(easyKey = !a.easyKey)) }, label = { Text("Tonalidad fácil") })
        }
        if (byHands && twoHands) {
            HandRow("Derecha", RightLevel.entries.map { it to it.etiqueta }, a.right) { set(a.copy(right = it)) }
            HandRow("Izquierda", LeftLevel.entries.map { it to it.etiqueta }, a.left) { set(a.copy(left = it)) }
        }
        if (!a.isOriginal) {
            val txt = buildString {
                if (a.right != RightLevel.ORIGINAL) append(if (twoHands) "Derecha: ${a.right.explicacion}. " else "${cap(a.right.explicacion)}. ")
                if (twoHands && a.left != LeftLevel.ORIGINAL) append("Izquierda: ${a.left.explicacion}. ")
                if (a.easyKey) append("Transportada a Do, Sol o Fa (La m, Mi m o Re m).")
            }.trim()
            if (txt.isNotEmpty()) Text(txt, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
        }
    }
}

@Composable
private fun <T> HandRow(label: String, options: List<Pair<T, String>>, selected: T, onPick: (T) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(72.dp))
        for ((v, t) in options) FilterChip(selected = v == selected, onClick = { onPick(v) }, label = { Text(cap(t)) })
    }
}
