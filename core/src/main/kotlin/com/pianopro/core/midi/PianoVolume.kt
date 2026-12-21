package com.pianopro.core.midi

/** Órdenes MIDI que cambian el volumen del piano conectado. */
object PianoVolume {
    /** Volumen de fábrica del piano de cola en el YDP-145 cuando suena una sola voz (con «dual» usa 88): el 100 % del deslizador. */
    const val YAMAHA_FACTORY = 100
    /** Tope del deslizador, en %: el formato de Yamaha no pasa de 127. */
    const val MAX_PCT = 125

    /** Pregunta estándar «¿quién eres?»: la app de Yamaha también la hace al conectar. */
    val IDENTITY_REQUEST = byteArrayOf(0xF0.toByte(), 0x7E, 0x7F, 0x06, 0x01, 0xF7.toByte())

    fun yamahaValue(fraction: Float): Int = Math.round(YAMAHA_FACTORY * fraction).coerceIn(0, 127)

    /**
     * La orden de Smart Pianist (ARIUS, Clavinova…) para el volumen de las teclas:
     * cabecera de Yamaha, 01 01 = pedir un cambio, 0C 00 00 = volumen, 01 00 = parte principal del teclado,
     * 01 00 = sin segunda parte, 00 01 = un byte de datos, y el valor (0-127).
     */
    fun yamahaKeyboard(fraction: Float): ByteArray = byteArrayOf(
        0xF0.toByte(), 0x43, 0x73, 0x01, 0x52, 0x25, 0x26,
        0x01, 0x01, 0x0C, 0x00, 0x00, 0x01, 0x00, 0x01, 0x00, 0x00, 0x01,
        yamahaValue(fraction).toByte(), 0xF7.toByte())

    /** Pregunta el volumen de las teclas (01 00 = leer): el piano contesta con el valor que tiene. Queda en el registro. */
    val YAMAHA_READ = byteArrayOf(0xF0.toByte(), 0x43, 0x73, 0x01, 0x52, 0x25, 0x26,
        0x01, 0x00, 0x0C, 0x00, 0x00, 0x01, 0x00, 0x01, 0x00, 0xF7.toByte())

    /** «Master Volume» universal, para otras marcas. No pasa del 100 %. */
    fun universal(fraction: Float): ByteArray {
        val v = Math.round(fraction.coerceIn(0f, 1f) * 16383)
        return byteArrayOf(0xF0.toByte(), 0x7F, 0x7F, 0x04, 0x01, (v and 0x7F).toByte(), ((v shr 7) and 0x7F).toByte(), 0xF7.toByte())
    }
}
