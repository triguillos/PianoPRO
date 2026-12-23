package com.pianopro.core.curriculum

/**
 * Piezas obligatorias que cambiaron por otras al revisar el orden de las obras: quien ya superó la antigua tiene superada la nueva
 * (con su mismo escalón de tempo), y así nadie se encuentra cerrada una unidad que ya había pasado.
 * Solo vale lo superado antes de [HASTA]: desde entonces cada pieza se supera tocándola.
 */
object Substitutions {
    /** 1 de enero de 2027, en milisegundos: la versión con el orden nuevo se publicó a finales de diciembre de 2026. */
    const val HASTA = 1_798_761_600_000L

    /** Pieza nueva a pieza antigua (ids sin el escalón de tempo). */
    private val OLD = mapOf(
        // Iniciación
        "esc-can-bollos-alternas-72" to "esc-can-bollos-mj-bajo-72",
        "esc-can-luz-luna-corta-alternas-76" to "esc-rep-beyer-10-md-72",
        "esc-can-corderito-mj-bajo-92" to "esc-rep-pop-carnaval-venecia-96",
        "esc-can-cucu-mj-bajo-84" to "esc-rep-gurlitt-sonatina-80",
        "esc-can-santos-mj-bajo-88" to "esc-rep-pop-can-can-84",
        "esc-can-largo-mj-bajo-66" to "esc-rep-telemann-gavota-80",
        "esc-can-himno-alegria-md-tr7-84" to "esc-rep-pop-himno-alegria-84",
        "esc-can-juanito-mj-quintas-84" to "esc-rep-streabbog-karussell-96",
        "esc-can-cascabel-mj-bajo-100" to "esc-rep-streabbog-karussell-108",
        "esc-can-santos-mj-bajo-100" to "esc-rep-czerny-139-2-92",
        "esc-can-largo-mj-bajo-72" to "esc-rep-telemann-gavota-96",
        "esc-can-paso-gato-mj-bajo-72" to "esc-rep-lmozart-burlesca-84",
        "esc-can-corderito-mj-bajo-tr2-84" to "esc-rep-pop-oh-susana-84",
        "esc-can-greensleeves-mj-acordes-88" to "esc-rep-bartok-pn-02-66",
        // 1.º de Enseñanzas Básicas
        "esc1-rep-lmozart-minueto-fa-84" to "esc1-rep-handel-gavota-sol-96",
        "esc1-rep-gurlitt-sonatina-100" to "esc1-rep-beethoven-escocesa-104",
    )
    private val NEW = OLD.entries.associate { (new, old) -> old to new }
    val all: Map<String, String> get() = OLD

    /** Ids de piezas que cuentan como superadas por haber superado [pieceId] en la fecha [timestamp]. */
    fun passedBy(pieceId: String, timestamp: Long): List<String> {
        if (timestamp >= HASTA) return listOf(pieceId)
        val base = stageBase(pieceId)
        val new = NEW[base] ?: return listOf(pieceId)
        return listOf(pieceId, new + pieceId.removePrefix(base))
    }
}
