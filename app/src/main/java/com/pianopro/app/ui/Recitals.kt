package com.pianopro.app.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateMapOf
import com.pianopro.core.concert.Recital
import com.pianopro.core.curriculum.Piece
import com.pianopro.core.curriculum.PieceSource

/** Recitales de cada usuario: listas de obras para tocarlas seguidas. Van en «ajustes», así que entran en la copia en la nube. */
object Recitals {
    /** Cómo se llaman en toda la app (nombre masculino: «un recital», «nuevo recital»). */
    const val ONE = "Recital"
    const val MANY = "Recitales"

    private var prefs: SharedPreferences? = null
    private val lists = mutableStateMapOf<String, List<Recital>>()

    fun init(ctx: Context) {
        if (prefs != null) return
        read(ctx.applicationContext.getSharedPreferences("ajustes", Context.MODE_PRIVATE))
    }
    /** Vuelve a leerlos cuando llega algo de otro dispositivo (ver CloudSync). */
    fun reload() { val p = prefs ?: return; lists.clear(); read(p) }

    private fun read(p: SharedPreferences) {
        prefs = p
        for ((k, v) in p.all) if (k.startsWith(KEY) && v is String) lists[k.removePrefix(KEY)] = runCatching { Recital.decode(v) }.getOrDefault(emptyList())
    }

    private fun save(uid: String, l: List<Recital>) {
        lists[uid] = l
        prefs?.edit()?.putString(KEY + uid, Recital.encode(l))?.apply()
    }

    fun all(uid: String): List<Recital> = lists[uid].orEmpty()
    fun get(uid: String?, id: String): Recital? = uid?.let { all(it) }?.firstOrNull { it.id == id }

    fun create(uid: String, name: String): Recital {
        val r = Recital(java.util.UUID.randomUUID().toString(), name.trim().ifEmpty { "$ONE ${all(uid).size + 1}" })
        save(uid, all(uid) + r)
        return r
    }
    fun edit(uid: String, id: String, f: (Recital) -> Recital) = save(uid, all(uid).map { if (it.id == id) f(it) else it })
    fun rename(uid: String, id: String, name: String) = edit(uid, id) { it.copy(name = name.trim().ifEmpty { it.name }) }
    fun delete(uid: String, id: String) = save(uid, all(uid).filter { it.id != id })

    /** Obras que se pueden tocar en un recital: con partitura propia y las dos manos (no los ejercicios ni lo que lleva banda). */
    fun playable(p: Piece): Boolean = when (val s = p.source) {
        is PieceSource.Importada, is PieceSource.Cancion, is PieceSource.Mutopia, is PieceSource.Escrita -> true
        is PieceSource.Repertorio -> s.hand == null
        else -> false
    }

    private const val KEY = "recitales_"
}
