package com.pianopro.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pianopro.core.analysis.Playability
import com.pianopro.core.curriculum.Piece
import com.pianopro.core.curriculum.PieceSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Resultado del análisis de una canción: la original, el grado del Arreglador que la deja tocable y el arreglo actual. */
private data class PlayCheck(val original: Playability.Report, val suggestion: Playability.Suggestion?, val current: Playability.Report?)

/** Los análisis ya hechos (por pieza y arreglo), para no repetirlos cada vez que se entra en la pantalla. */
private val cache = HashMap<String, PlayCheck>()

private fun keyName(p: Int): String {
    val names = listOf("Do", "Do#", "Re", "Mib", "Mi", "Fa", "Fa#", "Sol", "Sol#", "La", "Sib", "Si")
    return names[((p % 12) + 12) % 12] + (p / 12 - 1)
}

/**
 * «¿Se puede tocar con un piano?»: para las canciones importadas (MIDI, MusicXML…), dice si un solo pianista puede
 * tocarlas tal cual y, si no, ofrece simplificarlas con el grado del Arreglador que las deja tocables.
 */
@Composable
fun PlayabilityCard(vm: MainViewModel, piece: Piece) {
    if (piece.source !is PieceSource.Importada) return
    val arr = Arrangements.get(piece.id)
    val hands = vm.store.currentUser?.hands
    val key = "${piece.id}|${arr.right}|${arr.left}|${arr.easyKey}|${hands?.left}|${hands?.right}"
    var check by remember(key) { mutableStateOf(cache[key]) }
    var open by rememberSaveable(piece.id) { mutableStateOf(false) }
    LaunchedEffect(key) {
        if (check != null) return@LaunchedEffect
        check = runCatching {
            withContext(Dispatchers.Default) {
                val original = vm.scores.load(piece)
                val r0 = Playability.analyze(original, hands)
                val sug = Playability.suggest(original, r0, hands)
                val cur = if (arr.isOriginal) null else Playability.analyze(Arrangements.apply(piece, original), hands)
                PlayCheck(r0, sug, cur)
            }
        }.getOrNull()?.also { cache[key] = it }
    }
    val c = check ?: return
    val shown = c.current ?: c.original
    val color = when (shown.verdict) {
        Playability.Verdict.PLAYABLE -> OkGreen
        Playability.Verdict.HARD -> Gold
        else -> BadRed
    }
    val mark = if (shown.verdict.ok) "✓" else "✗"
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("$mark ${shown.verdict.titulo}" + if (c.current != null) " (con el arreglo ${Arrangements.describe(arr)})" else "",
                color = color, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleSmall)
            TextButton(onClick = { open = !open }) { Text(if (open) "Ocultar" else "Detalles") }
        }
        if (c.current != null && !c.original.verdict.ok)
            Text("La original: ${c.original.verdict.titulo.replaceFirstChar { it.lowercase() }}.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
        if (!shown.verdict.ok || open) Text(shown.summary, style = MaterialTheme.typography.bodyMedium)
        if (open) {
            Text("Notas de ${keyName(shown.lowest)} a ${keyName(shown.highest)}, como mucho ${shown.maxTogether} a la vez.",
                style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            for (i in shown.issues.take(6)) {
                val sev = when (i.severity) { Playability.Severity.IMPOSSIBLE -> "No se puede"; Playability.Severity.HARD -> "Difícil"; else -> "Aviso" }
                Text("• $sev: ${i.kind.texto} (${i.barsText})", style = MaterialTheme.typography.bodySmall)
            }
            if (shown.issues.isEmpty()) Text("Todas las notas caben en el teclado y en dos manos, sin saltos ni pasajes imposibles.", style = MaterialTheme.typography.bodySmall)
        }
        // Si no se puede tocar, ofrecer el grado del Arreglador que la deja tocable
        val sug = c.suggestion
        if (!shown.verdict.ok && sug != null) {
            val better = sug.report.verdict.ok
            val same = arr == sug.preset.arrangement.copy(easyKey = arr.easyKey)
            if (!same) {
                Text(if (better) "Con el arreglo «${sug.preset.etiqueta}» ya se puede tocar con un piano."
                    else "Ni el arreglo más fuerte la deja del todo tocable, pero el «${sug.preset.etiqueta}» quita casi todos los problemas.",
                    style = MaterialTheme.typography.bodyMedium)
                Button(onClick = { Arrangements.set(piece.id, sug.preset.arrangement.copy(easyKey = arr.easyKey)) }) {
                    Text("Simplificar (arreglo ${sug.preset.etiqueta})")
                }
            }
        } else if (c.current != null && c.current.verdict.ok && !c.original.verdict.ok) {
            Text("El arreglo la deja tocable. Puedes volver a la original en «Opciones» > «Arreglo», encima de la partitura.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
        }
    }
}
