package com.pianopro.core.audio

/** Aviso de que lo que suena por la app no se va a oír, o casi. Solo mira el volumen: no sabe por dónde sale el sonido. */
enum class VolumeNotice(val text: String) {
    APAGADO("El sonido de la tablet está apagado"),
    BAJO("El volumen de la tablet está muy bajo");

    companion object {
        /** Hasta este tanto por ciento del máximo, el volumen cuenta como muy bajo. */
        const val LOW_PCT = 15

        /** Qué avisar con el volumen multimedia en [volume] de [max], o null si no hace falta. [toPiano] = lo toca el piano por MIDI. */
        fun of(volume: Int, max: Int, muted: Boolean, toPiano: Boolean): VolumeNotice? = when {
            toPiano || max <= 0 -> null
            muted || volume <= 0 -> APAGADO
            volume * 100 <= max * LOW_PCT -> BAJO
            else -> null
        }
    }
}
