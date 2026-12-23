package com.pianopro.app.ui

import android.content.Context
import android.speech.tts.TextToSpeech
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.pianopro.core.model.Score
import com.pianopro.core.tutor.Lesson
import com.pianopro.core.tutor.SongTutor
import java.util.Locale

/** Progreso del tutor: pasos superados y último paso abierto, por usuario y obra (cada arreglo, aparte). */
object TutorProgress {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("tutor", Context.MODE_PRIVATE)
    private fun key(uid: String?, piece: String) = "${uid ?: "-"}|$piece"
    /** Cambia al guardar algo, para que la interfaz se redibuje. */
    var version by mutableIntStateOf(0); private set

    fun done(ctx: Context, uid: String?, piece: String): Set<String> = prefs(ctx).getStringSet(key(uid, piece) + "|hechos", null).orEmpty().toSet()
    fun setDone(ctx: Context, uid: String?, piece: String, step: String, on: Boolean) {
        val s = done(ctx, uid, piece)
        prefs(ctx).edit().putStringSet(key(uid, piece) + "|hechos", if (on) s + step else s - step).apply()
        version++
    }
    fun last(ctx: Context, uid: String?, piece: String): String? = prefs(ctx).getString(key(uid, piece) + "|paso", null)
    fun setLast(ctx: Context, uid: String?, piece: String, step: String) { prefs(ctx).edit().putString(key(uid, piece) + "|paso", step).apply() }

    fun voice(ctx: Context) = prefs(ctx).getBoolean("voz", true)
    fun setVoice(ctx: Context, on: Boolean) { prefs(ctx).edit().putBoolean("voz", on).apply() }
    fun sheet(ctx: Context) = prefs(ctx).getBoolean("partitura", true)
    fun setSheet(ctx: Context, on: Boolean) { prefs(ctx).edit().putBoolean("partitura", on).apply() }
}

/** Lecciones ya preparadas de las últimas obras (prepararlas tarda un poco en las muy largas). */
object TutorLessons {
    private val cache = object : LinkedHashMap<Any, Lesson>(4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Any, Lesson>?) = size > 3
    }
    fun get(score: Score, bpm: Double, errors: Map<Int, Int>, title: String, composer: String, reach: com.pianopro.core.tutor.Reach): Lesson {
        val hands = FingeringCache.hands ?: com.pianopro.core.fingering.HandProfile()
        val k = listOf(score, Math.round(bpm).toInt(), errors, reach, hands)
        synchronized(cache) { cache[k] }?.let { return it }
        val l = SongTutor.lesson(score, bpm, reach, errors, title = title, composer = composer,
            fingers = runCatching { FingeringCache.get(score) }.getOrNull(), hands = hands)
        synchronized(cache) { cache[k] = l }
        return l
    }
}

/** La voz del tutor: lee las explicaciones con la voz en español del aparato. */
class TutorVoice(ctx: Context) {
    /** null = aún no se sabe; false = el aparato no tiene voz en español. */
    var available by mutableStateOf<Boolean?>(null); private set
    var speaking by mutableStateOf(false); private set
    private var pending: String? = null
    private var tts: TextToSpeech? = null

    init {
        tts = TextToSpeech(ctx.applicationContext) { status ->
            val t = tts
            val ok = status == TextToSpeech.SUCCESS && t != null && runCatching {
                val r = t.setLanguage(Locale("es", "ES"))
                r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED
            }.getOrDefault(false)
            if (ok) t?.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
                override fun onStart(id: String?) { speaking = true }
                override fun onDone(id: String?) { speaking = false }
                @Deprecated("Deprecated in Java") override fun onError(id: String?) { speaking = false }
                override fun onStop(id: String?, interrupted: Boolean) { speaking = false }
            })
            available = ok
            pending?.let { if (ok) say(it) }
            pending = null
        }
    }

    fun say(text: String) {
        if (available == null) { pending = text; return }
        if (available != true) return
        runCatching { tts?.speak(readable(text), TextToSpeech.QUEUE_FLUSH, null, "tutor") }
    }
    fun stop() { pending = null; speaking = false; runCatching { tts?.stop() } }
    fun close() { stop(); runCatching { tts?.shutdown() }; tts = null }

    /** «Fa#–La» se lee «Fa sostenido, La». */
    private fun readable(t: String) = t.replace("#", " sostenido").replace("♭", " bemol").replace("–", ", ").replace("%", " por ciento").replace("«", "").replace("»", "")
}
