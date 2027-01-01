package com.pianopro.app.ui.games

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import com.pianopro.app.ui.Navy
import com.pianopro.app.ui.OkGreen
import com.pianopro.app.ui.SectionCard
import com.pianopro.app.ui.screens.OptionSwitch
import com.pianopro.core.game.ChordEar
import com.pianopro.core.game.GameChord
import com.pianopro.core.game.GameHands
import com.pianopro.core.game.GameNote
import com.pianopro.core.game.GameRun
import com.pianopro.core.game.GameSpeed
import com.pianopro.core.game.ZinnoLevel
import com.pianopro.core.game.ZinnoLevels
import com.pianopro.core.game.ZinnoMusic
import com.pianopro.core.game.ZinnoRun
import com.pianopro.core.game.ZinnoScene
import kotlinx.coroutines.delay

/** «Zinno Kong»: los acordes. */
object ZinnoGame : GameDef("Zinno Kong", GameStore.ZINNO,
    "Para los acordes. Toca a tiempo el del cartel para que Hathor salte lo que le tira Zinno y rescate a Zinna. El juego te enseña cada acorde nuevo.", "Hathor tiene que rescatar a Zinna") {
    private val levels get() = ZinnoLevels.of(GameStore.zinnoExtras)
    override val settings get() = GameStore.zinnoExtras to GameStore.hands
    override val rows get() = levels.all.chunked(3).map { w ->
        GameRow(w[0].fresh.joinToString(" y ") { "${it.symbol} · ${it.name}" + if (it.inversion > 0) " con ${it.bassName} en el bajo" else "" },
            w.map { l -> GameItem(l.number, l.id, l.speed, l.pool.joinToString(", ") { it.symbol }, l.fresh.isNotEmpty()) })
    }
    override fun sample() = ZinnoScene(ZinnoRun(ZinnoLevels.of().all[3], rnd = kotlin.random.Random(1)).apply { update(9.2) }).draw()

    @Composable override fun Options() {
        val extras = GameStore.zinnoExtras
        SectionCard {
            Text("Para ir más allá", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Navy)
            OptionSwitch("Cambio de octava", "Desde la pantalla 11 el cartel puede decir en qué octava: primero la 4 y la 5, y más adelante también la 3.", extras.octaves) { GameStore.zinnoExtras = extras.copy(octaves = it) }
            OptionSwitch("Inversiones", "Añade 18 pantallas, repartidas desde La menor, con seis acordes con otra nota en el bajo, como C/E. Cada una se explica antes.", extras.inversions) { GameStore.zinnoExtras = extras.copy(inversions = it) }
            Text("Puedes activarlos y quitarlos cuando quieras: las estrellas que ya tienes no se pierden.", style = MaterialTheme.typography.bodySmall, color = Color(0xFF5A6270))
        }
    }
    override fun stage(number: Int): Stage? = levels.level(number)?.let { ZinnoStage(it, GameStore.hands, last = number == levels.count) }
}

private class ZinnoStage(private val level: ZinnoLevel, private val hands: GameHands, private val last: Boolean) : Stage {
    override val id get() = level.id
    override val speed get() = level.speed
    override val fresh get() = level.fresh.isNotEmpty()
    override val keys = gameKeys(level.octaves.isNotEmpty(), hands == GameHands.DOS)
    override fun run(calm: Double) = ZinnoRun(level, calm, hands)
    override fun score(run: GameRun) = ZinnoMusic(run as ZinnoRun)
    override fun scene(run: GameRun) = ZinnoScene(run as ZinnoRun)
    override val review = "Repasar los acordes"
    override fun wonText(run: GameRun) = if (last) "¡Zinna está a salvo y te sabes todos los acordes!" else if (level.speed == GameSpeed.RAPIDA) "¡Zinna está a salvo! Hasta que Zinno vuelva a las andadas…" else "¡Bien! Zinno se ha escapado en globo con Zinna. ¡A por él!"
    override fun lostText(run: GameRun) = "Hathor recupera el aliento. Has saltado ${(run as ZinnoRun).throws.count { it.solved != null }}, y se resiste ${run.missed.joinToString(", ")}."

    @Composable override fun Lesson(on: LessonKeys, only: Set<String>?, onDone: () -> Unit) {
        val chords = remember(only) { if (only == null) level.fresh else only.map { GameChord.of(it) }.ifEmpty { level.pool } }
        ChordLesson(on, chords, hands, onDone)
    }

    @Composable override fun ColumnScope.Ready() {
        Text("Acordes: " + level.pool.joinToString(", ") { it.symbol }, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text("Toca el del cartel antes de que se acabe la barra, con las notas en el orden que quieras." + if (level.octaves.isEmpty()) " Vale en cualquier octava." else "", textAlign = TextAlign.Center)
        if (level.pool.any { it.inversion > 0 }) Text("Si lleva barra, la nota de detrás tiene que ser la más grave. Sin barra, vale cualquier posición.", textAlign = TextAlign.Center, color = Navy)
        if (level.octaves.isNotEmpty()) Text((if (level.newOctave) "Novedad: el" else "El") + " cartel dice en qué octava. La 4 empieza en el Do central" + (if (3 in level.octaves) ", la 3 está debajo" else "") + " y la 5, encima. Cuenta la nota más baja del acorde.", textAlign = TextAlign.Center, color = Navy, fontWeight = if (level.newOctave) FontWeight.Bold else FontWeight.Normal)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((h, label) in listOf(GameHands.UNA to "Una mano", GameHands.DOS to "Dos manos"))
                androidx.compose.material3.FilterChip(selected = hands == h, onClick = { GameStore.hands = h }, label = { Text(label) })
        }
        if (hands == GameHands.DOS) Text("Como en Piano moderno: el acorde con la derecha y, a la vez, el bajo con la izquierda (la nota que da nombre al acorde o, si lleva barra, la de detrás).", style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
    }
}

/** Enseña los acordes de uno en uno: qué notas son, con qué dedos, cómo suena, y tres veces sin prisa. */
@Composable
private fun ChordLesson(on: LessonKeys, chords: List<GameChord>, hands: GameHands, onDone: () -> Unit) {
    val vm = on.vm; val pressed = on.pressed
    var index by remember(chords) { mutableIntStateOf(0) }
    val chord = chords.getOrNull(index) ?: return
    var times by remember(chords, index) { mutableIntStateOf(0) }
    var released by remember(chords, index) { mutableStateOf(false) }
    val next = { if (index < chords.lastIndex) index++ else onDone() }
    fun listen() {
        chord.keys.forEachIndexed { i, p -> vm.synth.game(GameNote.Part.MELODIA, p, 0.9f, System.nanoTime() + i * 350_000_000L, 320_000_000) }
        chord.keys.forEach { p -> vm.synth.game(GameNote.Part.MELODIA, p, 0.8f, System.nanoTime() + chord.keys.size * 350_000_000L + 100_000_000, 1_400_000_000) }
    }
    LaunchedEffect(chords, index) { delay(500); listen() }
    LaunchedEffect(pressed, index) {
        if (pressed.isEmpty()) { released = true; return@LaunchedEffect }
        val ear = ChordEar().apply { pressed.forEach { down(it, 1.0) } }
        if (released && times < 3 && ear.plays(chord, 0.0, null, hands)) { released = false; times++ }
    }
    LaunchedEffect(times) { if (times >= 3) { delay(900); next() } }
    Column(on.modifier.fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(if (chords.size > 1) "Acorde ${index + 1} de ${chords.size}" else if (chord.inversion > 0) "Tu inversión" else "Tu acorde", color = Color(0xFF5A6270))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(chord.symbol, fontSize = 64.sp, fontWeight = FontWeight.Bold, color = Navy)
            Column {
                Text(chord.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Navy)
                Text(chord.noteNames.joinToString(" – "), style = MaterialTheme.typography.titleMedium)
            }
        }
        Text(chord.how, Modifier.widthIn(max = 640.dp), textAlign = TextAlign.Center)
        Text(if (hands == GameHands.DOS) "La derecha toca el acorde con los dedos ${chord.plain.fingersRight.joinToString("-")} y la izquierda, a la vez, el bajo (${chord.bassName}) con el 5."
            else "Dedos: derecha ${chord.fingersRight.joinToString("-")}, izquierda ${chord.fingersLeft.joinToString("-")}. En el juego vale con cualquiera de las dos.", Modifier.widthIn(max = 640.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
        Text(if (times >= 3) "¡Ya lo tienes!" else "Tócalo tres veces, sin prisa: $times de 3", fontWeight = FontWeight.Bold, color = if (times > 0) OkGreen else Navy, style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { listen() }) { Text("Escuchar") }
            TextButton(onClick = { next() }) { Text("Ya me lo sé") }
        }
    }
    GameKeyboard(chord.fingering(hands = hands), pressed, (LocalConfiguration.current.screenHeightDp * 0.27f).coerceIn(90f, 210f).dp, keys = gameKeys(false, hands == GameHands.DOS), onKey = on.onKey)
}

