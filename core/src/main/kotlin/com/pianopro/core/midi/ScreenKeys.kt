package com.pianopro.core.midi

/**
 * Por dónde suena cada tecla de la pantalla. Con el piano conectado y elegido, por MIDI: así toca el propio piano y no hace
 * falta el audio por USB, que en algunas tablets acaba en ruido y silencio. Recuerda por dónde se encendió cada tecla
 * para apagarla por el mismo sitio aunque entre medias se conecte, se quite o se cambie la salida.
 */
class ScreenKeys<T>(private val app: T, private val piano: T) {
    private val on = HashMap<Int, T>()

    /** Se pulsa [key]: salida por la que tiene que sonar. Si ya estaba pulsada, sigue por la misma (si no, la primera quedaría colgada). */
    fun down(key: Int, toPiano: Boolean): T = on.getOrPut(key) { if (toPiano) piano else app }
    /** Se suelta [key]: salida por la que sonaba, o null si no estaba pulsada. */
    fun up(key: Int): T? = on.remove(key)
    /** Se cierra la pantalla: teclas que siguen sonando y por dónde. */
    fun clear(): Map<Int, T> = HashMap(on).also { on.clear() }
}
