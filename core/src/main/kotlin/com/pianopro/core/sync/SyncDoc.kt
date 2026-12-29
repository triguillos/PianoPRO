package com.pianopro.core.sync

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Un dato compartido entre los dispositivos de una misma cuenta. [v] = su valor (null = borrado), [at] = cuándo cambió y [by] = en qué
 * dispositivo. [seen] = de cada dispositivo, hasta qué cambio suyo tenía delante quien lo escribió: solo lo llevan los datos que se pueden
 * juntar (ver [SyncKind.joins]), para saber si dos cambios se hicieron sin conocerse.
 */
@Serializable
data class SyncEntry(val v: String?, val at: Long, val by: String, val seen: Map<String, Long>? = null)

/** Todo lo compartido que conoce un dispositivo. Es lo que sube y lo que lee de los demás. */
@Serializable
data class SyncDoc(val version: Int = VERSION, val entries: Map<String, SyncEntry> = emptyMap()) {
    /** Siempre igual para los mismos datos: así se sabe si algo ha cambiado. */
    fun encode(): String = json.encodeToString(serializer(), copy(entries = entries.toSortedMap()))

    companion object {
        /**
         * Hay que subirlo cada vez que cambie el formato de algo que se comparte (un campo nuevo en una evaluación, por ejemplo): un
         * dispositivo sin actualizar perdería lo que no conoce y lo daría por cambiado. Con un número mayor que el suyo no lo lee.
         */
        const val VERSION = 1
        private val json = Json { ignoreUnknownKeys = true }
        fun decode(s: String): SyncDoc = json.decodeFromString(serializer(), s)
    }
}

/**
 * Junta lo de varios dispositivos sin que ninguno pise a otro. Cada uno escribe solo su [SyncDoc], y al leer los de los demás se queda
 * con lo último de cada dato. El orden en que se junten da igual.
 */
object Sync {
    /** Un tipo de dato con al menos tantos guardados que aparece vacío de golpe se ha perdido: no se ha borrado a mano. */
    private const val LOST = 10

    /**
     * Pone al día [doc] con lo que hay ahora en este dispositivo ([now]): lo nuevo y lo cambiado llevan la hora [at], y lo que falta queda
     * como borrado. Lo de [pending] (recibido, pero que aún no se ha podido poner aquí) no cuenta como borrado.
     *
     * La primera vez que se comparte a un usuario no se sabe cuándo cambió cada cosa: vale la última vez que estudió ([lastUse]), así el
     * dispositivo que no se usa no gana al que sí.
     */
    fun stamp(doc: SyncDoc, now: Map<String, String>, users: Set<String>, at: Long, device: String, pending: Set<String> = emptySet(), lastUse: (String) -> Long): SyncDoc {
        val scopes = doc.entries.keys.mapTo(HashSet()) { SyncKind.scope(it) }
        val out = HashMap<String, SyncEntry>(now.size * 2)
        for ((k, v) in now) {
            val e = doc.entries[k]
            out[k] = when {
                e == null -> (if (SyncKind.scope(k) in scopes) at else lastUse(SyncKind.scope(k))).let { t -> SyncEntry(v, t, device, seen(k, null, device, t)) }
                e.v == v || k in pending -> e
                else -> maxOf(at, e.at + 1).let { t -> SyncEntry(v, t, device, seen(k, e, device, t)) }
            }
        }
        val here = now.keys.groupingBy { SyncKind.group(it) }.eachCount()
        val before = doc.entries.filterValues { it.v != null }.keys.groupingBy { SyncKind.group(it) }.eachCount()
        for ((k, e) in doc.entries) {
            if (k in now) continue
            val scope = SyncKind.scope(k)
            // Quitar a un usuario de este dispositivo no borra su progreso en los demás
            if (scope.isNotEmpty() && scope !in users) continue
            val g = SyncKind.group(k)
            out[k] = if (e.v == null || k in pending || SyncKind.of(k)?.forever == true || (before[g] ?: 0) >= LOST && g !in here) e
                else maxOf(at, e.at + 1).let { t -> SyncEntry(null, t, device, seen(k, e, device, t)) }
        }
        return SyncDoc(entries = out)
    }

    private fun seen(key: String, before: SyncEntry?, device: String, at: Long): Map<String, Long>? =
        if (SyncKind.of(key)?.joins == true) (before?.seen.orEmpty() + (device to at)).toSortedMap() else null

    /** Junta [mine] con lo de otro dispositivo. De los usuarios que no están aquí ([users]) no se coge nada. */
    fun merge(mine: SyncDoc, other: SyncDoc, users: Set<String>): SyncDoc {
        val out = HashMap(mine.entries)
        for ((k, e) in other.entries) {
            val scope = SyncKind.scope(k)
            if (SyncKind.of(k) == null || scope.isNotEmpty() && scope !in users) continue
            out[k] = out[k]?.let { join(k, it, e) } ?: e
        }
        return SyncDoc(entries = out)
    }

    internal fun join(key: String, a: SyncEntry, b: SyncEntry): SyncEntry {
        if (a == b) return a
        val kind = SyncKind.of(key) ?: return a
        val (old, new) = if (ORDER.compare(a, b) <= 0) a to b else b to a
        if (kind.forever) {
            val best = kind.join(old.v ?: return new, new.v ?: return old)
            return if (best == new.v) new else if (best == old.v) old else new.copy(v = best)
        }
        if (!kind.joins) return new
        val so = old.seen.orEmpty(); val sn = new.seen.orEmpty()
        fun knows(x: Map<String, Long>, y: Map<String, Long>) = y.all { (d, t) -> (x[d] ?: Long.MIN_VALUE) >= t }
        if (knows(sn, so)) return new
        if (knows(so, sn)) return old
        // Cambiado en los dos sin saber el uno del otro
        val all = (so.keys + sn.keys).associateWith { maxOf(so[it] ?: Long.MIN_VALUE, sn[it] ?: Long.MIN_VALUE) }.toSortedMap()
        val v = if (old.v == null || new.v == null) new.v else runCatching { kind.join(old.v, new.v) }.getOrDefault(new.v)
        return new.copy(v = v, seen = all)
    }

    private val ORDER = compareBy<SyncEntry>({ it.at }, { it.by }, { it.v })

    /** Lo que hay que cambiar en este dispositivo para que quede como [doc]: clave -> valor nuevo, o null si hay que quitarlo. */
    fun changes(doc: SyncDoc, now: Map<String, String>): Map<String, String?> =
        doc.entries.filter { (k, e) -> now[k] != e.v }.mapValues { it.value.v }
}
