package com.pianopro.app.social

import com.pianopro.app.PianoProApp
import com.pianopro.core.curriculum.CurriculumData
import com.pianopro.core.curriculum.ItemKind
import com.pianopro.core.curriculum.Piece
import com.pianopro.core.curriculum.PieceSource
import com.pianopro.core.eval.EvalKind
import com.pianopro.core.eval.Evaluator
import com.pianopro.core.fingering.HandEase
import com.pianopro.core.model.HandSelection
import com.pianopro.core.progress.EvalRecord
import com.pianopro.core.progress.UserProfile
import com.pianopro.core.teaching.EvalDetail
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File

/**
 * En qué falló cada evaluación reciente, para el profesor. Sale de volver a corregir su grabación, también las de antes de la 0.34.0,
 * y se guarda (filesDir/clase/detalles_{usuario}.json) para no repetirlo cada vez que se manda el resumen.
 */
object EvalDetailStore {
    private val json = Json { ignoreUnknownKeys = true }
    private val format = MapSerializer(Long.serializer(), EvalDetail.serializer())

    /** Por la hora de la evaluación. Las que no se pueden corregir ahora no están. */
    suspend fun of(app: PianoProApp, user: UserProfile, records: List<EvalRecord>): Map<Long, EvalDetail> {
        val file = File(app.filesDir, "clase/detalles_${user.id}.json")
        val old = runCatching { json.decodeFromString(format, file.readText()) }.getOrDefault(emptyMap())
        val out = HashMap<Long, EvalDetail>()
        for (r in records) (old[r.timestamp] ?: make(app, user, r))?.let { out[r.timestamp] = it }
        if (out != old) runCatching {
            file.parentFile?.mkdirs()
            val tmp = File(file.path + ".tmp")
            tmp.writeText(json.encodeToString(format, out)); tmp.renameTo(file)
        }
        return out
    }

    private suspend fun make(app: PianoProApp, user: UserProfile, r: EvalRecord): EvalDetail? = runCatching {
        // Con un arreglo no se sabe qué partitura tenía delante
        if (r.arreglo != null) return null
        val piece = CurriculumData.allPieces[r.pieceId] ?: com.pianopro.core.curriculum.SightReading.piece(r.pieceId)
            ?: user.funPieces.firstOrNull { "fun-${it.id}" == r.pieceId }?.let { Piece(r.pieceId, it.title, "", PieceSource.Importada(it.fileName, null)) } ?: return null
        if (piece.source is PieceSource.Oido || !app.scores.isCached(piece)) return null
        val perf = app.takes.read(r.grabacion ?: return null) ?: return null
        val score = app.scores.load(piece)
        val hands = HandSelection.values().firstOrNull { it.etiqueta == r.manos } ?: HandSelection.BOTH
        val kind = when {
            piece.source is PieceSource.Tecnica -> EvalKind.TECNICA
            com.pianopro.core.curriculum.SightReading.isReading(r.itemId, r.pieceId) -> EvalKind.PRIMERA_VISTA
            else -> EvalKind.PIEZA
        }
        // El tempo que se le pidió aquel día, por si la obra ha cambiado después
        val target = r.tempoObjetivo.takeIf { it > 0 } ?: app.scores.targetTempo(piece, score)
        val d = EvalDetail.of(Evaluator.evaluate(score.filterHands(hands), perf, kind, target, ease = HandEase.of(score, user.hands)))
        when {
            r.superado || com.pianopro.core.curriculum.SightReading.isReading(r.itemId, r.pieceId) -> d.copy(why = emptyList())
            hands != HandSelection.BOTH && score.hasLeftHand && score.hasRightHand -> d.copy(why = d.why + "Solo ha evaluado la ${hands.etiqueta.lowercase()}.")
            else -> d
        }
    }.getOrNull()
}
