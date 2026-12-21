package com.pianopro.app.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.pianopro.app.audio.ImproviseMode
import com.pianopro.app.audio.Player
import com.pianopro.core.compose.ClassicalForm
import com.pianopro.core.compose.Composition
import com.pianopro.core.compose.Idea
import com.pianopro.core.compose.PieceLength
import com.pianopro.core.compose.PlayedNote
import com.pianopro.core.compose.Skill
import com.pianopro.core.compose.TailoredExercise
import com.pianopro.core.compose.WeaknessJson
import com.pianopro.core.compose.WeaknessProfile
import com.pianopro.core.eval.EvaluationResult
import com.pianopro.core.model.Score

/**
 * Estado del «Compositor» (lo que se eligió y lo último que se compuso en cada apartado), para que no se pierda
 * al ir a tocar una pieza guardada y volver. También guarda el perfil de fallos de cada alumno, que alimenta
 * los ejercicios a medida.
 */
class ComposeLab(private val ctx: Context, player: Player) {
    val improvise = ImproviseMode(player)

    var tab by mutableStateOf(ComposeTab.ESTILOS)
    var busy by mutableStateOf(false)
    var virtuoso by mutableStateOf(false)

    // Por estilos
    var family by mutableStateOf<String?>(null)
    var styleId by mutableStateOf<String?>(null)          // null = Automático
    var tonic by mutableStateOf<Int?>(null)
    var minor by mutableStateOf<Boolean?>(null)
    var bpm by mutableStateOf<Int?>(null)
    var length by mutableStateOf(PieceLength.MEDIA)
    var styleResult by mutableStateOf<Composition?>(null)

    // Clásico
    var form by mutableStateOf<ClassicalForm?>(null)       // null = Automático
    var cTonic by mutableStateOf<Int?>(null)
    var cMinor by mutableStateOf<Boolean?>(null)
    var cLength by mutableStateOf(PieceLength.MEDIA)
    var classicResult by mutableStateOf<Composition?>(null)

    // Terminar mi idea
    val ideaNotes = mutableStateListOf<PlayedNote>()
    var ideaMeter by mutableStateOf<Int?>(null)
    var ideaFamily by mutableStateOf<String?>(null)
    var ideaStyleId by mutableStateOf<String?>(null)
    var ideaLength by mutableStateOf(PieceLength.MEDIA)
    /** true = la idea es solo la semilla de una obra nueva; false = la obra empieza con la idea tal cual. */
    var ideaAsSeed by mutableStateOf(true)
    var ideaBpm by mutableStateOf<Int?>(null)
    var idea by mutableStateOf<Idea?>(null)
    var ideaResult by mutableStateOf<Composition?>(null)

    // Improvisar
    var impFamily by mutableStateOf<String?>(null)
    var impStyleId by mutableStateOf("jazz")
    var impTonic by mutableStateOf<Int?>(null)
    var impMinor by mutableStateOf(false)
    var impBpm by mutableStateOf<Int?>(null)
    var impEnergy by mutableStateOf(1)

    // A medida
    var exSkill by mutableStateOf<Skill?>(null)
    var exDifficulty by mutableStateOf<Int?>(null)
    var exercises by mutableStateOf<List<TailoredExercise>>(emptyList())

    // ---------------- perfil de fallos
    private val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun profile(userId: String): WeaknessProfile = WeaknessJson.decode(prefs.getString(userId, null))

    /** Aprende de una evaluación: qué notas falló el alumno y en qué situaciones. */
    fun recordEvaluation(userId: String, score: Score, result: EvaluationResult) {
        runCatching {
            val p = profile(userId).update(score, result)
            prefs.edit().putString(userId, WeaknessJson.encode(p)).apply()
        }
    }

    companion object { const val PREFS = "a_medida" }
}

enum class ComposeTab(val label: String, val emoji: String) {
    ESTILOS("Por estilos", "🎨"),
    CLASICO("Clásico", "🏛️"),
    IDEA("Desde mi idea", "💡"),
    IMPROVISAR("Improvisar", "🎷"),
    MEDIDA("Ejercicios a medida", "🎯"),
}
