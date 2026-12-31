package com.pianopro.app.ui.games

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pianopro.app.ui.KeyRange
import com.pianopro.app.ui.Navy
import com.pianopro.app.ui.OkGreen
import com.pianopro.core.game.GameNote
import com.pianopro.core.game.ScaleHand
import kotlinx.coroutines.delay

/** Teclas que se ven para tocar de [low] a [high]: casi dos octavas como poco, y con los extremos en tecla blanca que no deje media negra fuera. */
fun handKeys(low: Int, high: Int): KeyRange {
    var lo = low - 1; var hi = high + 1
    while (hi - lo < 19) { lo--; hi++ }
    while (lo % 12 != 0 && lo % 12 != 5) lo--
    while (hi % 12 != 4 && hi % 12 != 11) hi++
    return KeyRange(lo, hi)
}

fun fingerText(hand: ScaleHand, right: String, left: String) = when (hand) {
    ScaleHand.DERECHA -> "Dedos de la derecha: $right"; ScaleHand.IZQUIERDA -> "Dedos de la izquierda: $left"; ScaleHand.DOS -> "Derecha: $right\nIzquierda: $left"
}

/** Con qué mano se juega a los juegos de técnica. */
@Composable
fun HandChips() = Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    for (h in ScaleHand.entries) FilterChip(selected = GameStore.scaleHand == h, onClick = { GameStore.scaleHand = h }, label = { Text(h.label) })
}

/** Enseña unas notas antes de jugar: se escuchan y se tocan de una en una, sin prisa. [path] son las teclas de cada nota, con su dedo; [say], lo que se dice en cada una. */
@Composable
fun PathLesson(on: LessonKeys, kind: String, title: String, notes: String, tip: String, fingers: String, path: List<Map<Int, Int>>, keys: KeyRange, millis: Int, say: (Int) -> String, onDone: () -> Unit, /** Lo que suena al escuchar, si no es la nota de arriba de cada una. */ sound: List<List<Int>>? = null) {
    var at by remember(path) { mutableIntStateOf(0) }
    var before by remember { mutableStateOf(on.pressed) }
    /** A cuántas teclas de su sitio se está tocando: vale en cualquier octava, pero siempre en la misma. */
    var shift by remember(path) { mutableIntStateOf(0) }
    fun listen() = (sound ?: path.map { listOf(it.keys.max()) }).forEachIndexed { i, ks -> for (k in ks) on.vm.synth.game(GameNote.Part.MELODIA, k, 0.8f, System.nanoTime() + i * millis * 1_000_000L, (millis - 20) * 1_000_000L) }
    LaunchedEffect(path) { delay(500); listen() }
    LaunchedEffect(on.pressed) {
        val fresh = on.pressed - before; before = on.pressed
        val want = path.getOrNull(at)?.keys ?: return@LaunchedEffect
        // A dos manos, con las dos teclas apretadas a la vez
        val s = if (at > 0) shift else fresh.firstNotNullOfOrNull { k -> want.firstNotNullOfOrNull { w -> (k - w).takeIf { d -> d % 12 == 0 && want.all { it + d in on.pressed } } } } ?: return@LaunchedEffect
        if (fresh.any { it - s in want } && want.all { it + s in on.pressed }) { shift = s; at++ }
    }
    LaunchedEffect(at) { if (at >= path.size) { delay(900); onDone() } }
    Column(on.modifier.fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(kind, color = Color(0xFF5A6270))
        Text(title, fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold, color = Navy, textAlign = TextAlign.Center)
        Text(notes, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(tip, Modifier.widthIn(max = 640.dp), textAlign = TextAlign.Center)
        Text(fingers, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Text(if (at >= path.size) "¡Ya la tienes!" else say(at), fontWeight = FontWeight.Bold, color = if (at > 0) OkGreen else Navy, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { listen() }) { Text("Escuchar") }
            TextButton(onClick = onDone) { Text("Ya me la sé") }
        }
    }
    GameKeyboard(path.getOrNull(at).orEmpty(), on.pressed, (LocalConfiguration.current.screenHeightDp * 0.27f).coerceIn(90f, 210f).dp, keys = keys, onKey = on.onKey)
}
