package com.pianopro.app.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pianopro.app.audio.Output
import com.pianopro.app.practice.PracticeMode
import com.pianopro.app.ui.TramoStore
import com.pianopro.core.model.HandSelection
import kotlin.math.roundToInt

/** Todo lo que no hace falta para empezar: se abre solo si se quiere cambiar algo. */
@Composable
internal fun Rehearsal.SettingsFold(open: Boolean, onOpen: (Boolean) -> Unit) {
    val speedText = if (guided) (if (tailored) "velocidad a medida" else "la misma velocidad en todas las obras")
        else "al ${((if (mode == PracticeMode.WAIT) pr.waitSpeed else pr.speed) * 100).roundToInt()} % del tempo"
    val followText = listOf("seguimiento normal", "cursor que avanza", "notas que se mueven").getOrElse(com.pianopro.app.ui.UiPrefs.followMode) { "seguimiento normal" }
    if (!session) Fold("Ajustes del ensayo", listOfNotNull(speedText, if (guided && twoHands) (if (guideWithAccomp) "con acompañamiento" else "sin acompañamiento") else null, followText,
        com.pianopro.app.ui.Arrangements.get(piece.id).takeIf { com.pianopro.app.ui.Arrangements.applies(piece) && !it.isOriginal }?.let { com.pianopro.app.ui.Arrangements.describe(it) }).joinToString(" · "), open, onOpen) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            com.pianopro.app.ui.ArrangerSelector(piece, vm = vm)
            if (guided) GuidedSettings() else FreeSettings()
            FollowModes()
        }
    }
    else Fold("Seguimiento", followText.removePrefix("seguimiento ")) { FollowModes(label = false) }
}

/** Ajustes del ensayo guiado. */
@Composable
private fun Rehearsal.GuidedSettings() {
    if (twoHands) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = !guideWithAccomp, onClick = { guideWithAccomp = false; guidePrefs.edit().putBoolean("acompañar", false).apply() },
            label = { Text("Sin acompañamiento") })
        FilterChip(selected = guideWithAccomp, onClick = { guideWithAccomp = true; guidePrefs.edit().putBoolean("acompañar", true).apply() },
            label = { Text("Con acompañamiento") })
    }
    if (twoHands) Text(if (guideWithAccomp) "Cuando ensayas una mano, la app toca la otra." else "La app no toca nada: te dice qué ensayar, te escucha y te evalúa.",
        style = MaterialTheme.typography.bodySmall, color = Color.Gray)
    // Tempos del ensayo guiado (valen para todas las obras)
    var startPct by remember { mutableIntStateOf(guidePrefs.getInt("inicio", 40)) }
    var goalPct by remember { mutableIntStateOf(guidePrefs.getInt("objetivo", 60)) }
    fun refreshTempos() { coach.retune(); saveCoach(); coachMsg = coach.instruction(); coachTick++ }
    fun saveTempos() {
        guidePrefs.edit().putInt("inicio", startPct).putInt("objetivo", goalPct).apply()
        coach.startSpeed = maxOf(startPct / 100.0, minSpeed); coach.phraseSpeed = maxOf(goalPct / 100.0, minSpeed); refreshTempos()
    }
    if (minSpeed > 0) Text("En Piano moderno el ritmo es parte de lo que se aprende: este ejercicio se ensaya como mínimo al ${(minSpeed * 100).roundToInt()} % del tempo (${(target * minSpeed).roundToInt()} negras por minuto).",
        style = MaterialTheme.typography.bodySmall, color = Color.Gray)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Velocidad a medida de la obra", modifier = Modifier.weight(1f))
        Switch(checked = tailored, onCheckedChange = {
            tailored = it; guidePrefs.edit().putBoolean("aMedida", it).apply()
            coach.tempoOf = if (it) this@GuidedSettings::tempoFor else null; refreshTempos()
        })
    }
    if (tailored) {
        // Lo que se ensaya ahora, con las dos manos y al ritmo: es lo que se ve y se ajusta
        val now = remember(coachTick, startShift, goalShift) { coach.task.let { tempoFor(it.fromBar, it.toBar, HandSelection.BOTH) } }
        val s = (now.start * 100).roundToInt(); val g = (now.goal * 100).roundToInt()
        Text("Calculo la velocidad de cada pasaje según lo rápido que va, los saltos${if (twoHands) ", los acordes y lo que cuesta juntar las manos" else " y los acordes"}. Compases ${task.fromBar}–${task.toBar}${if (twoHands) ", manos juntas" else ""}: ${if (s == g) "al $s %" else "del $s % al $g %"}. Si no te va bien, cámbiala: el ajuste vale para todos los pasajes de esta obra.",
            style = MaterialTheme.typography.bodySmall)
        fun shift(start: Int, goal: Int) {
            val p = measured.plan(task.fromBar, task.toBar, HandSelection.BOTH)
            val moved = start != s
            startShift = start - (p.start * 100).roundToInt(); goalShift = maxOf(start, goal) - (p.goal * 100).roundToInt(); saveShifts()
            if (moved) refreshTempos() else { coachMsg = coach.instruction(); coachTick++ }
        }
        val lowest = maxOf(20, (minSpeed * 100).roundToInt())
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Empieza al")
            OutlinedButton(onClick = { shift(maxOf(lowest, s - 5), g) }) { Text("−") }
            Text("$s %", fontWeight = FontWeight.Bold)
            OutlinedButton(onClick = { shift(minOf(100, s + 5), g) }) { Text("+") }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Pasa al")
            OutlinedButton(onClick = { shift(s, maxOf(s, g - 5)) }) { Text("−") }
            Text("$g %", fontWeight = FontWeight.Bold)
            OutlinedButton(onClick = { shift(s, minOf(100, g + 5)) }) { Text("+") }
        }
        if (startShift != 0 || goalShift != 0 || waitShift != 0) TextButton(onClick = {
            startShift = 0; goalShift = 0; waitShift = 0; saveShifts(); refreshTempos()
        }) { Text("Volver a la velocidad recomendada") }
    } else Text("Tempo de cada frase: empieza al $startPct % y la doy por buena al $goalPct %. Con la obra completa al $goalPct %, subimos hasta el 100 %.",
        style = MaterialTheme.typography.bodySmall)
    if (!tailored) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Empieza al")
        OutlinedButton(onClick = { startPct = maxOf(25, startPct - 5); saveTempos() }) { Text("−") }
        Text("$startPct %", fontWeight = FontWeight.Bold)
        OutlinedButton(onClick = { startPct = minOf(goalPct, startPct + 5); saveTempos() }) { Text("+") }
    }
    if (!tailored) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Pasa al")
        OutlinedButton(onClick = { goalPct = maxOf(startPct, goalPct - 5); saveTempos() }) { Text("−") }
        Text("$goalPct %", fontWeight = FontWeight.Bold)
        OutlinedButton(onClick = { goalPct = minOf(100, goalPct + 5); saveTempos() }) { Text("+") }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Bajar la velocidad al fallar", modifier = Modifier.weight(1f)); Switch(checked = slowDown, onCheckedChange = { changeSlowDown(it) })
    }
    Text(if (slowDown) "Si una vuelta al ritmo sale mal (menos del 70 %), bajo el tempo un 5 %."
        else "Aunque falles, no bajo el tempo: se queda igual hasta que vuelva a salir bien, y entonces sigue subiendo.",
        style = MaterialTheme.typography.bodySmall, color = Color.Gray)
    Text("Aprendizaje de ${com.pianopro.app.ui.Arrangements.versionName(piece)} (cada arreglo lleva el suyo)",
        style = MaterialTheme.typography.bodySmall, color = Color.Gray)
    OutlinedButton(onClick = { confirmForget = true }) { Text("Olvidar el aprendizaje y empezar de cero") }
    if (confirmForget) androidx.compose.material3.AlertDialog(
        onDismissRequest = { confirmForget = false },
        title = { Text("¿Olvidar el aprendizaje?") },
        text = { Text("Se borra lo que llevas aprendido de ${com.pianopro.app.ui.Arrangements.versionName(piece)} en el ensayo guiado y vuelves a empezar por la primera frase. Las notas de tus evaluaciones y lo superado en el Tutor no se borran.") },
        confirmButton = { TextButton(onClick = {
            confirmForget = false
            GuidedStore.forget(guidePrefs, progKey)
            known = emptyList(); TramoStore.forget(ctx, uid, progKey)
            coach.reset()
            coachMsg = coach.instruction(); coachTick++; guideOn = false
        }) { Text("Olvidar") } },
        dismissButton = { TextButton(onClick = { confirmForget = false }) { Text("Cancelar") } })
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = vm.output == Output.ALTAVOZ, onClick = { vm.output = Output.ALTAVOZ }, label = { Text("Metrónomo por el altavoz") })
        FilterChip(selected = vm.output == Output.PIANO, onClick = { if (canSend) vm.output = Output.PIANO else vm.toast = "Conecta el piano por USB" }, label = { Text("Por mi piano") })
    }
    // Mismos controles que en el ensayo libre; sin acompañamiento, solo el volumen general del piano
    if (twoHands && guideWithAccomp) AccompLevelControls(vm) else PianoVolumeControls(vm)
}

/** Ajustes del ensayo libre. */
@Composable
private fun Rehearsal.FreeSettings() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Repetir en bucle", modifier = Modifier.weight(1f)); Switch(checked = loop, onCheckedChange = { loop = it })
    }
    if (twoHands && hand != HandSelection.BOTH) Row(verticalAlignment = Alignment.CenterVertically) {
        Text("La app toca la ${if (hand == HandSelection.RIGHT) "mano izquierda" else "mano derecha"}", modifier = Modifier.weight(1f))
        Switch(checked = accompany, onCheckedChange = { accompany = it })
    }
    else if (score.backing.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically) {
        Text("La app toca la banda (la melodía) mientras tú acompañas", modifier = Modifier.weight(1f))
        Switch(checked = accompany, onCheckedChange = { accompany = it })
    }
    if (mode == PracticeMode.WAIT) Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Si fallo una nota, seguir adelante", modifier = Modifier.weight(1f)); Switch(checked = keepGoing, onCheckedChange = { keepGoing = it })
    }
    Text(if (mode == PracticeMode.WAIT) {
        if (keepGoing) "La partitura te espera, sin prisa. Si fallas una nota, se apunta el fallo y sigues con la siguiente, como al tocar una obra."
        else "La partitura no avanza hasta que tocas la nota (o el acorde) correcta. Ideal para aprender las notas de un pasaje difícil."
    } else "Un compás de cuenta y a tocar a tempo. Al terminar cada vuelta te digo el porcentaje de acierto.",
        style = MaterialTheme.typography.bodySmall)
    val waitMode = mode == PracticeMode.WAIT
    val sp = if (waitMode) pr.waitSpeed else pr.speed
    Text("${if (waitMode) "Velocidad" else "Tempo"}: ${(sp * 100).roundToInt()} % (${(target * sp).roundToInt()} negras/min)")
    Slider(value = sp.toFloat(), onValueChange = { val v = (it * 20).roundToInt() / 20.0; if (waitMode) setWaitSpeed(v) else pr.speed = v }, valueRange = 0.3f..1.2f, steps = 17)
    val advised = remember(score, fromBar, toBar, hand) { measured.plan(fromBar, toBar, hand).start.coerceAtLeast(maxOf(0.3, minSpeed)) }
    if (kotlin.math.abs(sp - advised) > 0.01) TextButton(onClick = { if (waitMode) setWaitSpeed(advised) else pr.speed = advised }) {
        Text("Recomendada para empezar estos compases: ${(advised * 100).roundToInt()} %") }
    if (mode == PracticeMode.TEMPO) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Subir el tempo cuando aciertes (+5 % con 90 % o más)", modifier = Modifier.weight(1f)); Switch(checked = ramp, onCheckedChange = { ramp = it })
        }
        if (ramp) Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Bajar la velocidad al fallar", modifier = Modifier.weight(1f)); Switch(checked = slowDown, onCheckedChange = { changeSlowDown(it) })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Metrónomo mientras tocas", modifier = Modifier.weight(1f)); Switch(checked = clicks, onCheckedChange = { clicks = it })
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = vm.output == Output.ALTAVOZ, onClick = { vm.output = Output.ALTAVOZ }, label = { Text("Acompañamiento por el altavoz") })
        FilterChip(selected = vm.output == Output.PIANO, onClick = { if (canSend) vm.output = Output.PIANO else vm.toast = "Conecta el piano por USB" }, label = { Text("Por mi piano") })
    }
    AccompLevelControls(vm)
}

/** Cómo se sigue la partitura al ensayar: parada, con el cursor que avanza o con las notas que se mueven. */
@Composable
private fun FollowModes(label: Boolean = true) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    // La partitura marca cuándo tocar cada nota (las notas van hacia una línea fija o el cursor avanza)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (label) Text("Seguimiento", fontWeight = FontWeight.Medium)
        for ((m, name) in listOf(0 to "Normal", 1 to "Cursor que avanza", 2 to "Notas que se mueven"))
            FilterChip(selected = com.pianopro.app.ui.UiPrefs.followMode == m, onClick = { com.pianopro.app.ui.UiPrefs.changeFollowMode(m) }, label = { Text(name) })
    }
    if (com.pianopro.app.ui.UiPrefs.followMode > 0) Text(
        (if (com.pianopro.app.ui.UiPrefs.followMode == 2) "Las notas avanzan hacia la línea azul: tócalas justo cuando la crucen. "
            else "El cursor se desliza por la partitura al tempo: toca cada nota cuando la alcance. ") +
            "Se encienden al acercarse; verde si aciertas, rojo si fallas o llegas tarde. «Al ritmo» empieza con un compás de cuenta; " +
            "con «Esperar mis notas» la partitura se para en cada nota hasta que la tocas.",
        style = MaterialTheme.typography.bodySmall, color = Color.Gray)
    }
}
