package com.pianopro.app.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.pianopro.core.model.Score
import com.pianopro.core.tutor.Lesson
import com.pianopro.core.tutor.SongTutor
import java.io.File
import java.util.Locale

/** Progreso del tutor: pasos superados y último paso abierto, por usuario y obra (cada arreglo, aparte). */
object TutorProgress {
    internal fun prefs(ctx: Context) = ctx.getSharedPreferences("tutor", Context.MODE_PRIVATE)
    internal fun key(uid: String?, piece: String) = "${uid ?: "-"}|$piece"
    /** Cambia al guardar algo, para que la interfaz se redibuje. */
    var version by mutableIntStateOf(0); private set

    fun done(ctx: Context, uid: String?, piece: String): Set<String> = prefs(ctx).getStringSet(key(uid, piece) + "|hechos", null).orEmpty().toSet()
    /** [marks]: pasos y ejercicios (ver [com.pianopro.core.tutor.StepRules.key]). */
    fun setDone(ctx: Context, uid: String?, piece: String, marks: Set<String>, on: Boolean) {
        val s = done(ctx, uid, piece); val now = if (on) s + marks else s - marks
        if (now == s) return
        save(ctx, uid, piece, now, trouble(ctx, uid, piece) + if (on) TeacherErrors.get(ctx, piece).filterKeys { b -> marks.any { it.substringBefore('#') == "fallo-$b" } } else emptyMap())
    }
    /** Al abrir la lección: los compases de «Donde tropiezas» en los que se ha vuelto a fallar dejan de estar superados. */
    fun recheck(ctx: Context, uid: String?, piece: String, errors: Map<Int, Int>) {
        val s = done(ctx, uid, piece); val before = trouble(ctx, uid, piece)
        val (now, bars) = com.pianopro.core.tutor.StepRules.recheck(s, errors, before)
        if (now != s || bars != before) save(ctx, uid, piece, now, bars)
    }
    private fun trouble(ctx: Context, uid: String?, piece: String): Map<Int, Int> = prefs(ctx).getString(key(uid, piece) + "|fallos", null).orEmpty().split(",")
        .mapNotNull { e -> val p = e.split(":"); (p[0].toIntOrNull() ?: return@mapNotNull null) to (p.getOrNull(1)?.toIntOrNull() ?: return@mapNotNull null) }.toMap()
    private fun save(ctx: Context, uid: String?, piece: String, marks: Set<String>, bars: Map<Int, Int>) {
        prefs(ctx).edit().putStringSet(key(uid, piece) + "|hechos", marks).putString(key(uid, piece) + "|fallos", bars.entries.joinToString(",") { "${it.key}:${it.value}" }).apply()
        version++
    }
    /** Han llegado datos de otro dispositivo (ver CloudSync). */
    fun reload() { version++ }
    fun last(ctx: Context, uid: String?, piece: String): String? = prefs(ctx).getString(key(uid, piece) + "|paso", null)
    fun setLast(ctx: Context, uid: String?, piece: String, step: String) { prefs(ctx).edit().putString(key(uid, piece) + "|paso", step).apply() }

    fun voice(ctx: Context) = prefs(ctx).getBoolean("voz", true)
    fun setVoice(ctx: Context, on: Boolean) { prefs(ctx).edit().putBoolean("voz", on).apply() }
    /** Volumen de la voz (0-100), aparte del de la música y del piano. */
    fun voiceVolume(ctx: Context) = prefs(ctx).getInt("voz_volumen", 80).coerceIn(0, 100)
    fun setVoiceVolume(ctx: Context, v: Int) { prefs(ctx).edit().putInt("voz_volumen", v.coerceIn(0, 100)).apply() }
    /** La voz y los juegos. true = sale siempre por el altavoz de la tablet; false = por donde mande Android (el piano, si está conectado). */
    fun voiceOnTablet(ctx: Context) = prefs(ctx).getBoolean("voz_tablet", true)
    fun setVoiceOnTablet(ctx: Context, on: Boolean) { prefs(ctx).edit().putBoolean("voz_tablet", on).apply() }
    /** Decir el resultado en voz alta al terminar una evaluación. */
    fun resultVoice(ctx: Context) = prefs(ctx).getBoolean("voz_resultado", true)
    fun setResultVoice(ctx: Context, on: Boolean) { prefs(ctx).edit().putBoolean("voz_resultado", on).apply() }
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
        // Los dedos que has puesto tú: son los que enseña el tutor
        val applied = FingerOverrides.apply(score)
        val own = if (applied === score) emptyMap() else score.notes.withIndex().mapNotNull { (i, n) -> applied.notes[i].finger?.takeIf { it != n.finger }?.let { n to it } }.toMap()
        val k = listOf(applied, Math.round(bpm).toInt(), errors, reach, hands)
        synchronized(cache) { cache[k] }?.let { return it }
        val l = SongTutor.lesson(score, bpm, reach, errors, title = title, composer = composer,
            fingers = runCatching { FingeringCache.get(score) }.getOrNull(), hands = hands, own = own)
        synchronized(cache) { cache[k] = l }
        return l
    }
}

/**
 * La voz de la app (tutor, resultados y teoría): lee las explicaciones con la voz en español del aparato. Cada frase se prepara en un fichero y la
 * reproduce la app: así puede salir siempre por el altavoz de la tablet (con el piano conectado por USB, Android manda
 * todo el sonido al piano) y tener su propio volumen.
 */
class TutorVoice private constructor(private val ctx: Context) {
    companion object {
        /** Al girar la tablet la pantalla se crea de nuevo: la voz se guarda aquí para que siga hablando. */
        private var kept: TutorVoice? = null
        fun open(ctx: Context): TutorVoice = kept?.also { kept = null } ?: TutorVoice(ctx.applicationContext)
    }

    /** null = aún no se sabe; false = el aparato no tiene voz en español. */
    var available by mutableStateOf<Boolean?>(null); private set
    var speaking by mutableStateOf(false); private set
    /** Qué se está leyendo, si quien llama lo distingue (en la teoría, qué apartado). */
    var saying by mutableStateOf<String?>(null); private set
    private var pending: Pair<String, String?>? = null
    private var tts: TextToSpeech? = null
    private val main = Handler(Looper.getMainLooper())
    private val dir = File(ctx.cacheDir, "voz-tutor-${System.nanoTime()}").apply { mkdirs() }

    // Lo que se está diciendo (todo en el hilo principal). [turn] cambia en cada explicación: lo que llegue tarde de otra se ignora
    private var turn = 0
    private var total = 0
    private var next = 0
    private val ready = HashSet<Int>()
    private val failed = HashSet<Int>()
    private var player: MediaPlayer? = null

    init {
        tts = TextToSpeech(ctx.applicationContext) { status -> main.post { onInit(status) } }
    }

    private fun onInit(status: Int) {
        val t = tts ?: return
        val ok = status == TextToSpeech.SUCCESS && runCatching {
            val r = t.setLanguage(Locale("es", "ES"))
            r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED
        }.getOrDefault(false)
        if (ok) t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {}
            override fun onDone(id: String?) = arrived(id, true)
            @Deprecated("Deprecated in Java") override fun onError(id: String?) = arrived(id, false)
            override fun onError(id: String?, code: Int) = arrived(id, false)
        })
        available = ok
        val p = pending; pending = null
        if (ok && p != null) say(p.first, p.second)
    }

    fun say(text: String, id: String? = null) {
        if (available == null) { pending = text to id; return }
        if (available != true) return
        stop()
        val parts = com.pianopro.core.voice.SpokenText.sentences(text)
        if (parts.isEmpty()) return
        total = parts.size; speaking = true; saying = id
        parts.forEachIndexed { i, s ->
            val r = runCatching { tts?.synthesizeToFile(s, Bundle(), file(turn, i), "$turn:$i") }.getOrNull()
            if (r != TextToSpeech.SUCCESS) failed += i
        }
        playNext()
    }

    fun stop() {
        pending = null; turn++; speaking = false; held = false
        total = 0; next = 0; ready.clear(); failed.clear()
        runCatching { tts?.stop() }
        player?.let { p -> runCatching { p.stop() }; p.release() }; player = null
        dir.listFiles()?.forEach { it.delete() }
    }

    /** Se calla un momento y luego sigue por donde iba. */
    private var held = false
    fun hold() { held = true; runCatching { player?.pause() } }
    fun release() { if (!held) return; held = false; if (player != null) runCatching { player?.start() } else playNext() }

    /** Al salir de la pantalla; [rotating] = solo se está girando la tablet y vuelve enseguida. */
    fun leave(rotating: Boolean) { if (rotating) { kept?.close(); kept = this } else close() }
    private fun close() { stop(); runCatching { tts?.shutdown() }; tts = null; dir.deleteRecursively() }

    /** Cambia de altavoz sin cortar lo que está sonando. */
    fun outputChanged() { runCatching { player?.setPreferredDevice(if (TutorProgress.voiceOnTablet(ctx)) speaker() else null) } }
    /** Aplica el volumen elegido a lo que está sonando. */
    fun volumeChanged() { val g = gain(); runCatching { player?.setVolume(g, g) } }

    private fun file(turn: Int, i: Int) = File(dir, "$turn-$i.wav")
    /** El oído no es lineal: al 50 % tiene que sonar a la mitad. */
    private fun gain(): Float = (TutorProgress.voiceVolume(ctx) / 100f).let { it * it }

    private fun arrived(id: String?, ok: Boolean) {
        val t = id?.substringBefore(':')?.toIntOrNull() ?: return
        val i = id.substringAfter(':').toIntOrNull() ?: return
        main.post { if (t == turn) { if (ok) ready += i else failed += i; playNext() } }
    }

    private fun playNext() {
        if (player != null || !speaking || held) return
        while (next in failed) next++
        if (next >= total) { speaking = false; return }
        if (next !in ready) return
        val f = file(turn, next); val mine = turn
        val p = MediaPlayer()
        val ok = runCatching {
            p.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            p.setDataSource(f.path)
            if (TutorProgress.voiceOnTablet(ctx)) speaker()?.let { p.setPreferredDevice(it) }
            val g = gain(); p.setVolume(g, g)
            p.setOnCompletionListener { done(it, mine) }
            p.setOnErrorListener { m, _, _ -> done(m, mine); true }
            p.prepare(); p.start()
        }.onFailure { com.pianopro.app.debug.DebugLog.log("tutor", "no se pudo reproducir la voz: $it") }.isSuccess
        if (ok) player = p else { p.release(); next++; playNext() }
    }

    private fun done(p: MediaPlayer, mine: Int) {
        if (mine != turn || p !== player) return
        com.pianopro.app.debug.DebugLog.log("tutor", "voz por ${p.routedDevice?.let { "${it.productName} (tipo ${it.type})" } ?: "la salida normal"}")
        p.release(); player = null
        file(mine, next).delete(); next++
        playNext()
    }

    private fun speaker() = tabletSpeaker(ctx)
}

/** El altavoz de la propia tablet o móvil. */
fun tabletSpeaker(ctx: Context): AudioDeviceInfo? = (ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager)
    .getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
