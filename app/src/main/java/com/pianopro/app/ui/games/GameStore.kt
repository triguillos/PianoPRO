package com.pianopro.app.ui.games

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.pianopro.core.game.GameHands
import com.pianopro.core.game.GameStars
import com.pianopro.core.game.ScaleHand
import com.pianopro.core.game.ZinnoExtras
import com.pianopro.core.sync.SyncState

/** Las estrellas de cada pantalla de los juegos, por usuario. Se comparten entre sus dispositivos y van en la copia de la nube. */
object GameStore {
    const val ZINNO = "zinno"; const val TRISTE = "triste"; const val CORRE = "corre"; const val REBOTA = "rebota"
    private var prefs: SharedPreferences? = null
    var version by mutableIntStateOf(0); private set

    fun init(ctx: Context) { if (prefs == null) prefs = ctx.applicationContext.getSharedPreferences(SyncState.GAMES, Context.MODE_PRIVATE) }
    /** Han llegado datos de otro dispositivo (ver CloudSync). */
    fun reload() { version++ }

    fun stars(uid: String, game: String): Map<Int, Int> { version; return GameStars.parse(prefs?.getString("${game}_$uid", null)) }
    fun save(uid: String, game: String, level: Int, stars: Int) {
        val now = stars(uid, game); if (stars <= (now[level] ?: 0)) return
        prefs?.edit()?.putString("${game}_$uid", GameStars.write(now + (level to stars)))?.apply(); version++
    }

    /** Con una mano o con dos, como en «Piano moderno». Es de este dispositivo. */
    var hands: GameHands
        get() { version; return if (prefs?.getBoolean("dos_manos", false) == true) GameHands.DOS else GameHands.UNA }
        set(v) { prefs?.edit()?.putBoolean("dos_manos", v == GameHands.DOS)?.apply(); version++ }

    /** Con qué mano se juega a los juegos de técnica, como «Triste» y «Corre, Hathor». Es de este dispositivo. */
    var scaleHand: ScaleHand
        get() { version; return ScaleHand.entries.getOrNull(prefs?.getInt("mano_escalas", 0) ?: 0) ?: ScaleHand.DERECHA }
        set(v) { prefs?.edit()?.putInt("mano_escalas", v.ordinal)?.apply(); version++ }

    /** Lo que se añade a «Zinno Kong». Empieza apagado y es de este dispositivo; las estrellas valen igual esté como esté. */
    var zinnoExtras: ZinnoExtras
        get() { version; return ZinnoExtras(prefs?.getBoolean("zinno_octavas", false) == true, prefs?.getBoolean("zinno_inversiones", false) == true) }
        set(v) { prefs?.edit()?.putBoolean("zinno_octavas", v.octaves)?.putBoolean("zinno_inversiones", v.inversions)?.apply(); version++ }

    /** true = la música sale por la tablet con sonido de consola antigua; false = la toca el piano conectado. Es de este dispositivo. */
    var retro: Boolean
        get() { version; return prefs?.getBoolean("retro", true) ?: true }
        set(v) { prefs?.edit()?.putBoolean("retro", v)?.apply(); version++ }
}
