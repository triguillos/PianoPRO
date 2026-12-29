package com.pianopro.app.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pianopro.core.curriculum.Piece
import com.pianopro.core.curriculum.PieceSource
import com.pianopro.core.model.Score
import com.pianopro.core.practice.Known
import com.pianopro.core.practice.Phrase
import com.pianopro.core.practice.RehearsalTempo
import com.pianopro.core.practice.Tramo
import com.pianopro.core.practice.Tramos
import com.pianopro.core.tutor.Lesson
import com.pianopro.core.tutor.LessonKnown

/** Cómo va cada tramo de una obra y qué se sabe de ella por el Tutor: lo comparten el Tutor y el ensayo guiado. Por usuario y arreglo. */
object TramoStore {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("tutor", Context.MODE_PRIVATE)
    private fun key(uid: String?, piece: String) = "${uid ?: "-"}|$piece"
    fun today(): Long = java.time.LocalDate.now().toEpochDay()

    fun saved(ctx: Context, uid: String?, piece: String): Boolean = prefs(ctx).contains(key(uid, piece) + "|tramos")
    /** null en las piezas cortas, que caben en un tramo, y en los ejercicios técnicos: se aprenden de una vez. */
    fun load(ctx: Context, uid: String?, progKey: String, piece: Piece, itemId: String, score: Score, target: Double, phrases: List<Phrase>): Tramos? {
        if (piece.source is PieceSource.Tecnica) return null
        val t = Tramos.load(prefs(ctx).getString(key(uid, progKey) + "|tramos", null), phrases)?.link(phrases, score) ?: Tramos.split(phrases, score, RehearsalTempo(score, target))
        t.perDay = Tramos.perDay(com.pianopro.core.curriculum.UnitCourses.courseOfItem(itemId)?.dailyMinutes)
        return t.takeIf { it.list.size > 1 }
    }
    fun save(ctx: Context, uid: String?, piece: String, t: Tramos) {
        val day = today(); val (morning, now) = t.left(day)
        prefs(ctx).edit().putString(key(uid, piece) + "|tramos", t.save()).putString(key(uid, piece) + "|quedan", "$morning;$now;$day").apply()
    }

    /** Tramos que quedaban por aprender al empezar el día de hoy; null si la obra no se ha empezado. */
    fun left(ctx: Context, uid: String?, piece: String): Int? = prefs(ctx).getString(key(uid, piece) + "|quedan", null)?.split(";")
        ?.let { f -> (if (f.getOrNull(2)?.toLongOrNull() == today()) f[0] else f.getOrNull(1))?.toIntOrNull() }

    /** Evaluación superada: vale como comprobación de los tramos que tocaban hoy. */
    fun passed(ctx: Context, uid: String?, piece: String) {
        val t = Tramos.parse(prefs(ctx).getString(key(uid, piece) + "|tramos", null)) ?: return
        t.passedWhole(today()); prefs(ctx).edit().putString(key(uid, piece) + "|tramos", t.save()).apply()
    }

    /** Lo que se sabe de cada frase por el Tutor; null = aún no se ha mirado. */
    fun known(ctx: Context, uid: String?, piece: String): List<Known>? = prefs(ctx).getString(key(uid, piece) + "|sabe", null)
        ?.split(",")?.map { n -> Known.entries.firstOrNull { it.name == n } ?: Known.NADA }
    fun saveKnown(ctx: Context, uid: String?, piece: String, l: List<Known>) = prefs(ctx).edit().putString(key(uid, piece) + "|sabe", l.joinToString(",") { it.name }).apply()

    /** Lo aprendido ensayando queda superado en el Tutor. Cada tramo se pasa una vez: si luego quitas una marca, no vuelve sola. */
    fun toTutor(ctx: Context, uid: String?, piece: String, t: Tramos, lesson: Lesson) {
        val k = key(uid, piece) + "|pasados"; val before = prefs(ctx).getStringSet(k, null).orEmpty()
        val now = t.list.filter { it.learned != null }
        val new = now.filter { "${it.from}-${it.to}" !in before }
        if (new.isEmpty()) return
        TutorProgress.setDone(ctx, uid, piece, new.flatMap { LessonKnown.marks(lesson, it.bars) }.toSet(), true)
        prefs(ctx).edit().putStringSet(k, before + new.map { "${it.from}-${it.to}" }).apply()
    }

    /** «Olvidar el aprendizaje»: los tramos vuelven a ser nuevos y el ensayo empieza con cada mano. Las marcas del Tutor se quedan. */
    fun forget(ctx: Context, uid: String?, piece: String) {
        val k = key(uid, piece); prefs(ctx).edit().remove("$k|tramos").remove("$k|pasados").remove("$k|quedan").putString("$k|sabe", "").apply()
    }
}

/** «compases 1 a 8» o «compás 5». */
internal fun Tramo.text() = com.pianopro.core.teaching.Bars.text(bars.toList())

/** Los tramos de la obra y cómo va cada uno. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TramoStrip(tramos: List<Tramo>, current: Int) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        tramos.forEachIndexed { i, t ->
            val (back, front) = when (t.state) {
                Tramo.State.NUEVO -> Color(0xFFECEFF3) to Color(0xFF5A6270)
                Tramo.State.APRENDIDO, Tramo.State.REPARADO -> Color(0xFFFFF1D6) to Color(0xFF7A4E00)
                Tramo.State.SE_MANTIENE -> Color(0xFFE3F3E5) to Color(0xFF2E6B34)
                Tramo.State.ASENTADO -> Color(0xFF2E6B34) to Color.White
            }
            Text("${t.from}–${t.to} · ${t.state.etiqueta}", color = front, style = MaterialTheme.typography.bodySmall, fontWeight = if (i == current) FontWeight.Bold else FontWeight.Normal,
                modifier = Modifier.background(back, RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 6.dp))
        }
    }
}
