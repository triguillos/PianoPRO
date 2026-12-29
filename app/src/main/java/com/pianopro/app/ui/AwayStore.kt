package com.pianopro.app.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.pianopro.core.away.AwayState

/** Lo aprendido en el modo «Sin piano», por usuario. Va en la copia de la nube con los demás ajustes. */
object AwayStore {
    const val FILE = "sin_piano"
    private var prefs: SharedPreferences? = null
    var version by mutableIntStateOf(0); private set
    /** Nombres escritos en las teclas (para quien empieza). */
    var keyNames by mutableStateOf(false); private set

    fun init(ctx: Context) {
        if (prefs != null) return
        prefs = ctx.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        keyNames = prefs!!.getBoolean("nombres_teclas", false)
    }
    /** Han llegado datos de otro dispositivo (ver CloudSync). */
    fun reload() { version++ }
    fun get(uid: String): AwayState = AwayState.decode(prefs?.getString("estado_$uid", null))
    fun save(uid: String, s: AwayState) { prefs?.edit()?.putString("estado_$uid", s.encode())?.apply(); version++ }
    fun changeKeyNames(v: Boolean) { keyNames = v; prefs?.edit()?.putBoolean("nombres_teclas", v)?.apply() }
    fun today(): Long = java.time.LocalDate.now().toEpochDay()
}
