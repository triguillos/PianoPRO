package com.pianopro.app.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.pianopro.core.curriculum.Item
import com.pianopro.core.curriculum.ItemKind
import com.pianopro.core.curriculum.LessonNav
import com.pianopro.core.curriculum.Piece
import com.pianopro.core.curriculum.StudyUnit
import com.pianopro.core.curriculum.UnitCourses
import com.pianopro.core.progress.Lessons

/**
 * Ficha «Qué hay que hacer» en la pantalla de un ejercicio de una lección: dónde estás (unidad y número de ejercicio),
 * qué se pide en este ejercicio y un botón para releer la teoría de la unidad sin salir.
 * En un repaso ([review]) solo se pide tocarla, sin las instrucciones de cuando era nueva.
 * Sale desplegada la primera vez que se abre cada ejercicio y plegada las siguientes.
 */
@Composable
fun ExerciseBrief(vm: MainViewModel, piece: Piece, itemId: String, review: Boolean = false) {
    val item = vm.item(itemId) ?: return
    val step = remember(itemId) { LessonNav.stepOfItem(itemId) } ?: return
    val unit = remember(step.id) { UnitCourses.unit(step.id) }
    val ctx = LocalContext.current
    var open by rememberSaveable(itemId) { mutableStateOf(BriefSeen.firstTime(ctx, itemId)) }
    var theory by remember { mutableStateOf(false) }
    val fresh = remember(vm.store.currentUser, itemId, piece.id) { NextStep.freshToday(vm, itemId, piece.id) }
    val where = "${Lessons.label(step).replaceFirstChar { it.uppercase() }} · ejercicio ${Lessons.exerciseNumber(step, item)} de ${step.items.size} · ${item.kind.etiqueta}"
    SectionCard(container = Color(0xFFFFF8EA)) {
        Row(Modifier.fillMaxWidth().clickable { open = !open }, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Label("Qué hay que hacer")
                Text(where, style = MaterialTheme.typography.bodySmall, color = Color(0xFF5A6270))
            }
            Text(if (open) "Ocultar ▴" else "Ver ▾", style = MaterialTheme.typography.labelLarge, color = Navy)
        }
        if (open) {
            if (fresh) Text("Es lo nuevo de tu repaso: ensáyala un rato y evalúala una vez, salga como salga.")
            if (review) Text("Ya es tuya: tócala de principio a fin para que no se te olvide. Con tocarla ya cuenta, salga como salga.")
            else for (line in ExerciseHints.lines(item, piece)) ExerciseHints.inReview(line, fresh)?.let { Text(it) }
            if (!review) unit?.lesson?.goals?.takeIf { it.isNotEmpty() }?.let { goals ->
                Text("En esta unidad: " + goals.joinToString("; ") { it.replaceFirstChar { c -> c.lowercase() } } + ".",
                    style = MaterialTheme.typography.bodySmall, color = Color(0xFF5A6270))
            }
        }
        if (unit != null) OutlinedButton(onClick = { theory = true }, modifier = Modifier.fillMaxWidth()) {
            Text("📖  Teoría de la unidad: ${unit.step.title}", maxLines = 1)
        }
    }
    if (theory && unit != null) UnitTheoryDialog(vm, unit) { theory = false }
}

/** La clase de la unidad (objetivos, teoría, cómo estudiarla) a pantalla completa, para leerla sin salir del ejercicio. */
@Composable
fun UnitTheoryDialog(vm: MainViewModel, unit: StudyUnit, onDismiss: () -> Unit) {
    val lesson = unit.lesson
    val voice = rememberVoice(keepOnRotate = false)   // al girar, esta ventana se cierra
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().background(Navy).padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("📖", fontSize = 22.sp, modifier = Modifier.padding(horizontal = 8.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Teoría de la unidad", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text(UnitCourses.heading(unit.step), color = Color(0xCCFFFFFF), fontSize = 13.sp, maxLines = 1)
                    }
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, "Cerrar", tint = Color.White) }
                }
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Column(Modifier.widthIn(max = MaxContentWidth), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (lesson.goals.isNotEmpty()) SectionCard {
                            Label("Al terminar sabrás")
                            for (g in lesson.goals) Text("• $g")
                        }
                        LessonVoiceBar(vm, voice, lesson)
                        val figures = remember(lesson) { com.pianopro.core.curriculum.TheoryFigures.forLesson(lesson) }
                        lesson.sections.forEachIndexed { i, s -> SectionCard {
                            SpokenTitle(vm, voice, s)
                            Text(s.text)
                            for (f in figures[i]) TheoryFigure(f.id)
                        } }
                        SectionCard(container = MaterialTheme.colorScheme.secondaryContainer) {
                            Label("Cómo estudiarla")
                            Text(lesson.practice)
                        }
                        lesson.after?.let { SectionCard { Label("Y después"); Text(it) } }
                    }
                }
            }
        }
    }
}

/** Qué se pide en cada tipo de ejercicio, para la ficha «Qué hay que hacer». */
object ExerciseHints {
    fun lines(item: Item, piece: Piece): List<String> {
        val own = item.note?.takeIf { it.isNotBlank() && it != piece.note }
        val stage = when {
            piece.id.endsWith("-t60") -> "Primer escalón: al 60 % del tempo. Hay que superar los tres (60 %, 80 % y a tempo) en orden."
            piece.id.endsWith("-t80") -> "Segundo escalón: al 80 % del tempo. Después viene a tempo."
            item.options.size > 1 && item.required >= item.options.size && item.options.last().id == piece.id -> "Último escalón: a tempo (100 %)."
            else -> null
        }
        return listOfNotNull(own ?: kind(item.kind), stage)
    }

    /** En el repaso ([fresh]) no se dice que un ejercicio es opcional. */
    fun inReview(note: String, fresh: Boolean): String? = if (!fresh) note else
        note.replace("Es opcional: no hace falta para pasar de unidad.", "").replace("Opcionales: no hace falta tocarlas para pasar de unidad.", "").trim().ifEmpty { null }

    private fun kind(k: ItemKind): String = when (k) {
        ItemKind.TECNICA -> "Calentamiento: despacio y sin tensión. Antes de subir el tempo, que todas las notas suenen igual de fuertes y regulares."
        ItemKind.ACORDES -> "Ejercicio de la unidad: aquí se practica lo nuevo de la clase. Cuenta el pulso en voz alta y no te pares aunque falles una nota."
        ItemKind.CANCION -> "Canción para aplicar lo de la unidad. Escúchala primero, ensaya los pasajes difíciles y evalúala de principio a fin sin perder el pulso."
        ItemKind.OIDO -> "Ejercicio de oído y ritmo: escucha con atención y responde. No hay partitura: lo importante es el oído."
        ItemKind.LECTURA -> "Lectura: antes de tocar, mira la clave, el compás, la armadura y el ritmo. Luego tócala despacio, leyendo, sin memorizar."
        ItemKind.PRIMERA_VISTA -> "Lectura a primera vista: mírala el tiempo que quieras y tócala despacio, sin pararte. Es práctica: no lleva nota ni cierra el paso."
        ItemKind.TU_CANCION -> "Aplica lo de la unidad a una canción tuya del modo diversión."
        ItemKind.EXAMEN -> "Simulacro: prepárala como para un concierto, de principio a fin, sin pararte y a tempo."
        ItemKind.REPASO -> "Repaso: vuelve a una obra que ya superaste y tócala mejor que la primera vez."
        else -> "Obra: trabájala por frases con «Ensayar», manos separadas si hace falta, y evalúala cuando te salga entera."
    }
}

/** Ejercicios cuya ficha ya se ha visto desplegada (las siguientes veces sale plegada). */
private object BriefSeen {
    private const val KEY = "ficha_ejercicio_vista"
    fun firstTime(ctx: Context, itemId: String): Boolean {
        val prefs = ctx.getSharedPreferences("ajustes", Context.MODE_PRIVATE)
        val seen = prefs.getStringSet(KEY, emptySet()).orEmpty()
        if (itemId in seen) return false
        prefs.edit().putStringSet(KEY, seen + itemId).apply()
        return true
    }
}
