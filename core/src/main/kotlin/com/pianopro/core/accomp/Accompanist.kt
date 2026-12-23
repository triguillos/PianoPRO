package com.pianopro.core.accomp

import kotlin.math.abs
import kotlin.math.roundToInt

/** Estilos de acompañamiento. [meter] fuerza un compás (el vals siempre va en 3/4). */
enum class AccompStyle(val label: String, val description: String, val meter: Int? = null) {
    SOSTENIDO("Acordes largos", "Bajo y acorde que duran todo el compás. Lo más sencillo, como un colchón."),
    PULSO("Acorde en cada pulso", "Bajo al empezar el compás y el acorde en cada tiempo, como un pianista de pop."),
    BAJO_ACORDE("Bajo y acorde", "Bajo, acorde, quinta, acorde: el «um-pa» de las marchas y las canciones populares."),
    VALS("Vals", "Bajo en el primer tiempo y acorde en los otros dos, en 3/4.", meter = 3),
    ARPEGIO("Arpegio", "Las notas del acorde una a una, subiendo y bajando, en corcheas."),
    ALBERTI("Bajo Alberti", "Grave, agudo, medio, agudo, en corcheas: el acompañamiento de las sonatinas clásicas."),
    BALADA("Balada", "Bajo largo y el acorde desgranado por encima, tranquilo."),
    LIBRE("Libre (sin tempo)", "Sin ritmo fijo: cambia de acorde cuando tu melodía lo pide y lo deja sonar. Para tocar a tu aire."),
}

/** De dónde sale la armonía. */
enum class HarmonySource(val label: String) {
    AUTO("Tonalidad automática"),
    FIXED("Tonalidad fija"),
    LEFT_HAND("Acordes con la izquierda"),
}

/** Cada cuánto puede cambiar de acorde. */
enum class ChangeRate(val label: String) {
    BAR("Uno por compás"),
    HALF_BAR("Dos por compás"),
    FLEXIBLE("Cuando lo pida la melodía"),
}

data class AccompSettings(
    val style: AccompStyle = AccompStyle.PULSO,
    val beatsPerBar: Int = 4,
    val bpm: Double = 90.0,
    /** Ajusta el tempo y el pulso a lo que vas tocando. */
    val followTempo: Boolean = true,
    val source: HarmonySource = HarmonySource.AUTO,
    val fixedKey: MusicalKey = MusicalKey(0, false),
    val changeRate: ChangeRate = ChangeRate.FLEXIBLE,
    /** Compases sin tocar nada tras los que se calla y vuelve a esperar. */
    val silenceBars: Int = 2,
    /** Con acordes con la izquierda: las teclas por debajo de esta (Sol2 = 55) son el acorde. */
    val splitPoint: Int = 55,
    /** Con tonalidad automática: compases que escucha callado antes de entrar la primera vez (0 = entra con la primera nota). */
    val listenBars: Int = 0,
) {
    val meter: Int get() = style.meter ?: beatsPerBar
}

/** Nota que tiene que sonar o apagarse. */
data class AccOut(val on: Boolean, val pitch: Int, val velocity: Int = 0)

/** LISTENING = ya llevas tocando, pero aún busca la tonalidad y no suena. */
enum class AccState { WAITING, LISTENING, PLAYING }

data class AccStatus(
    val state: AccState = AccState.WAITING,
    val key: MusicalKey? = null,
    val chord: Chord? = null,
    /** Pulso del compás que suena (0 = primero). */
    val beat: Int = 0,
    val bpm: Double = 0.0,
)

/**
 * Acompañador en tiempo real: escucha la melodía que improvisas y toca debajo un acompañamiento.
 *
 * - Espera callado hasta que tocas la primera nota; ahí empieza el primer compás.
 * - Si tiene que adivinar la tonalidad, escucha antes unos compases ([AccompSettings.listenBars]) y entra al empezar uno; si duda, espera
 *   hasta dos más. La tonalidad se recuerda: después de un silencio vuelve a entrar con la primera nota.
 * - En cada punto donde puede cambiar el acorde mira qué notas estás tocando y elige el acorde de la tonalidad que mejor les va
 *   (o el que marques con la izquierda). Si tocas un poco antes o un poco después del tiempo, se espera o se adelanta para ir contigo.
 * - Mide tu tempo con las primeras notas ([lockTempo]) y cuenta los compases desde la primera, aunque no sea el tempo elegido.
 * - Si dejas de tocar unos compases, se calla y vuelve a esperar.
 *
 * Lógica pura sin Android: la app le pasa las notas del piano y le llama a [tick] cada pocos milisegundos;
 * todos los tiempos son en milisegundos de un mismo reloj. No es seguro entre hilos.
 */
class Accompanist(settings: AccompSettings = AccompSettings()) {
    var settings: AccompSettings = settings
        set(v) {
            val restart = v.meter != field.meter || v.style != field.style
            field = v
            if (restart) pendingRestyle = true
            if (!v.followTempo || abs(periodBase - 60000.0 / v.bpm) > 0.5) { periodBase = 60000.0 / v.bpm; period = periodBase; center = periodBase }
        }

    private class MNote(val pitch: Int, val on: Double, val vel: Int) { var off = Double.NaN }

    private val keyDetector = KeyDetector()
    private val voicer = Voicer()
    private val recent = ArrayDeque<MNote>()
    private val held = HashMap<Int, MNote>()
    private val leftHeld = HashSet<Int>()
    private var leftChord: Chord? = null
    private var leftChanged = false

    private var state = AccState.WAITING
    private var listening = false
    private var keyKnown = false
    private var chord: Chord? = null
    private var voicing = IntArray(0)
    private var bassNote = 40
    private var periodBase = 60000.0 / settings.bpm
    private var period = periodBase
    /** Tempo de referencia de lo que tocas: el elegido hasta que se mide el tuyo (ver [lockTempo]). */
    private var center = periodBase
    /** Ataques desde que empezaste a tocar (los de un acorde, uno solo) y último pulso ya tocado, contado desde el principio. */
    private val onsets = ArrayList<Double>()
    private var startPeriod = periodBase
    private var lastFired = -1.0
    private var origin = 0.0                 // momento del primer tiempo del compás en curso
    private var steps: List<Step> = emptyList()
    private var stepIdx = 0
    private var barNo = 0
    private var decidedKey = -1
    private var lastOnset = Double.NEGATIVE_INFINITY
    private var lastDecision = Double.NEGATIVE_INFINITY
    private var melodyVel = 70.0
    private var pendingRestyle = false
    /** Notas del acompañamiento que suenan y cuándo hay que apagarlas. */
    private val sounding = HashMap<Int, Double>()

    @Volatile var status = AccStatus(); private set

    val key: MusicalKey?
        get() = when (settings.source) {
            HarmonySource.FIXED -> settings.fixedKey
            HarmonySource.AUTO -> keyDetector.current
            HarmonySource.LEFT_HAND -> null
        }

    /** Vuelve a empezar desde cero (olvida la tonalidad detectada). */
    fun reset(now: Double): List<AccOut> {
        val out = ArrayList<AccOut>()
        silence(out)
        keyKnown = false; listening = false
        keyDetector.reset(); voicer.reset(); recent.clear(); held.clear(); leftHeld.clear(); leftChord = null
        chord = null; state = AccState.WAITING; lastOnset = Double.NEGATIVE_INFINITY
        publish(now)
        return out
    }

    private fun isLeft(pitch: Int) = settings.source == HarmonySource.LEFT_HAND && pitch < settings.splitPoint

    fun noteOn(pitch: Int, velocity: Int, now: Double): List<AccOut> {
        if (isLeft(pitch)) {
            leftHeld += pitch
            val c = Harmonizer.recognize(leftHeld)
            if (c != null && c != leftChord) { leftChord = c; leftChanged = true }
            lastOnset = now
        } else {
            val n = MNote(pitch, now, velocity)
            held[pitch] = n
            recent.addLast(n)
            while (recent.size > 64 || (recent.isNotEmpty() && recent.first().on < now - 12_000)) recent.removeFirst()
            if (settings.source == HarmonySource.AUTO) keyDetector.noteOn(pitch, now)
            melodyVel = melodyVel * 0.8 + velocity * 0.2
            if (state == AccState.PLAYING && settings.followTempo && settings.style != AccompStyle.LIBRE) {
                if (onsets.isNotEmpty() && now - onsets.last() > 60) onsets += now
                if (!lockTempo(now)) followTempo(now)
            }
            lastOnset = now
        }
        val out = ArrayList<AccOut>()
        if (state == AccState.WAITING) start(now, out)
        else if (settings.style == AccompStyle.LIBRE) freeOnset(now, out)
        out += tick(now)
        return out
    }

    fun noteOff(pitch: Int, now: Double): List<AccOut> {
        if (pitch in leftHeld) {
            leftHeld -= pitch
            return tick(now)
        }
        held.remove(pitch)?.let { n ->
            n.off = now
            if (settings.source == HarmonySource.AUTO) keyDetector.noteOff(pitch, now - n.on, now)
        }
        return tick(now)
    }

    /** Lo apaga todo y vuelve a esperar. */
    fun stop(now: Double): List<AccOut> {
        val out = ArrayList<AccOut>()
        silence(out)
        state = AccState.WAITING
        publish(now)
        return out
    }

    // ------------------------------------------------------------------ tiempo

    fun tick(now: Double): List<AccOut> {
        val out = ArrayList<AccOut>()
        releaseDue(now, out)
        if (state == AccState.PLAYING) {
            if (settings.style == AccompStyle.LIBRE) {
                if (leftChanged) { leftChanged = false; freeStrike(now, out, force = true) }
                if (held.isEmpty() && leftHeld.isEmpty() && now - lastOnset > 3000) { silence(out); state = AccState.WAITING }
            } else {
                val barMs = period * settings.meter
                if (held.isEmpty() && leftHeld.isEmpty() && now - lastOnset > settings.silenceBars * barMs + period * 0.5) {
                    silence(out); state = AccState.WAITING
                } else runSteps(now, out)
            }
        }
        publish(now)
        return out
    }

    private fun start(now: Double, out: MutableList<AccOut>) {
        state = AccState.PLAYING
        origin = now
        steps = buildSteps(settings.style, settings.meter)
        stepIdx = 0
        barNo = 0
        decidedKey = -1
        pendingRestyle = false
        lastDecision = Double.NEGATIVE_INFINITY
        if (!settings.followTempo) { period = periodBase; center = periodBase }
        onsets.clear(); onsets += now
        startPeriod = period
        lastFired = -1.0
        listening = settings.source == HarmonySource.AUTO && settings.listenBars > 0 && !keyKnown
        if (settings.style == AccompStyle.LIBRE) freeStrike(now, out, force = true)
    }

    /** Ha llegado el momento de entrar: ya no se escucha más y el acorde se elige de cero. */
    private fun enter() { listening = false; keyKnown = true; chord = null; voicer.reset() }

    private val early: Double get() = minOf(130.0, period * 0.28)
    private val grace: Double get() = minOf(80.0, period * 0.18)

    private fun runSteps(now: Double, out: MutableList<AccOut>) {
        var guard = 0
        while (guard++ < 64) {
            if (stepIdx >= steps.size) {
                origin += period * settings.meter
                stepIdx = 0
                barNo++
                if (listening && barNo >= settings.listenBars && (keyDetector.confident || barNo >= settings.listenBars + 2)) enter()
                if (pendingRestyle) { pendingRestyle = false; steps = buildSteps(settings.style, settings.meter) }
                continue
            }
            val s = steps[stepIdx]
            val te = origin + s.beat * period
            // Con acordes con la izquierda, un cambio de acorde se aplica en el momento
            if (leftChanged && now < te) {
                leftChanged = false
                if (leftChord != null && leftChord != chord) { applyChord(leftChord!!); restrike(now, out, s.beat) }
            }
            val dk = barNo * 100 + (s.beat * 2).toInt()
            if (isDecision(s.beat) && dk != decidedKey) {
                val onsetNear = lastOnset > lastDecision && lastOnset >= te - early && lastOnset <= now
                if (now < te && !onsetNear) break
                // En el primer tiempo, si no estás sosteniendo ninguna nota, se espera un instante por si entras un poco tarde
                if (now >= te && !onsetNear && s.beat == 0.0 && held.isEmpty() && now < te + grace) break
                val changed = decide(now, s.beat)
                lastDecision = now
                decidedKey = dk
                fire(s, now, out, changed && s.beat > 0)
            } else {
                if (now < te) break
                fire(s, now, out, false)
            }
            lastFired = barNo * settings.meter + s.beat
            stepIdx++
        }
    }

    /** Si tocas cerca de un tiempo, el pulso del acompañamiento se acerca al tuyo (y el tempo también, poco a poco). */
    private fun followTempo(t: Double) {
        val b = (t - origin) / period
        val k = b.roundToInt()
        val err = (b - k) * period
        if (abs(b - k) > 0.22) return
        origin += err * 0.35
        period = (period + err * 0.06).coerceIn(center * 0.75, center * 1.33)
    }

    /**
     * Las primeras notas dicen a qué tempo tocas de verdad. Se busca el pulso que mejor encaja con todos los ataques desde el
     * primero y se recoloca el compás contando desde tu primera nota, para no entrar a contratiempo. Solo al principio
     * ([LOCK_ONSETS] ataques); después basta con [followTempo]. Devuelve false si aún no está claro o ya no toca.
     */
    private fun lockTempo(now: Double): Boolean {
        if (onsets.size > LOCK_ONSETS) return false
        val (p, first) = estimateTempo(onsets, startPeriod) ?: return false
        period = p; center = p
        val meter = settings.meter
        val beat = (now - first) / p
        // Desde qué pulso queda por tocar: el de ahora, o el siguiente si ya sonó con el tempo anterior
        val from = if (listening) beat - 0.15 else maxOf(beat - 0.15, minOf(lastFired + 0.01, beat + 0.6))
        val bar = Math.floor(from / meter).toInt().coerceAtLeast(0)
        val i = steps.indexOfFirst { bar * meter + it.beat >= from }
        // El principio de compás se deja a [runSteps], que al pasar de compás decide si ya toca entrar
        if (i == 0 && bar > 0) { barNo = bar - 1; stepIdx = steps.size } else { barNo = bar; stepIdx = if (i < 0) steps.size else i }
        origin = first + barNo * meter * p
        return true
    }

    private fun isDecision(beat: Double): Boolean {
        if (beat != Math.floor(beat)) return false
        if (settings.source == HarmonySource.LEFT_HAND) return beat == 0.0
        return when (settings.changeRate) {
            ChangeRate.BAR -> beat == 0.0
            ChangeRate.HALF_BAR -> beat == 0.0 || (settings.meter == 4 && beat == 2.0)
            ChangeRate.FLEXIBLE -> true
        }
    }

    /** Elige el acorde del momento. Devuelve si ha cambiado. */
    private fun decide(now: Double, beat: Double): Boolean {
        val newChord: Chord = if (settings.source == HarmonySource.LEFT_HAND) {
            leftChanged = false
            leftChord ?: chord ?: Chord(recent.lastOrNull()?.pitch?.mod(12) ?: 0, ChordQuality.MAJ)
        } else {
            val k = key ?: MusicalKey(recent.lastOrNull()?.pitch?.mod(12) ?: 0, false)
            val stay = when {
                beat == 0.0 -> 0.12
                settings.changeRate == ChangeRate.HALF_BAR -> 0.12
                settings.meter == 4 && beat == 2.0 -> 0.32
                else -> 0.5
            }
            Harmonizer.choose(k, evidence(now), chord, if (chord == null) 0.0 else stay)
        }
        if (newChord == chord) return false
        applyChord(newChord)
        return true
    }

    private fun applyChord(c: Chord) {
        chord = c
        voicing = voicer.voice(c, melodyLow())
        bassNote = voicer.bass(c)
    }

    /** Notas de la melodía que cuentan para elegir el acorde, con su peso. */
    private fun evidence(now: Double): Map<Int, Double> {
        val ev = HashMap<Int, Double>()
        for (n in recent) {
            val w = when {
                n.on >= now - early * 1.6 && n.on > lastDecision -> 2.0                // la nota que cae en este tiempo
                n.off.isNaN() -> 1.0                                                    // la que sigue sonando
                n.on > lastDecision -> 0.5 * ((n.off - n.on) / period).coerceIn(0.3, 1.5)
                n.on > now - period * 1.5 -> 0.12
                else -> 0.0
            }
            if (w > 0) ev.merge(n.pitch.mod(12), w, Double::plus)
        }
        return ev
    }

    private fun melodyLow(): Int = recent.takeLast(8).minOfOrNull { it.pitch } ?: 67

    // ------------------------------------------------------------------ sonido

    private fun vel(accent: Float, bass: Boolean = false): Int =
        ((melodyVel * 0.78 * accent) + if (bass) 6 else 0).roundToInt().coerceIn(28, 112)

    private fun pitchesFor(r: Role): List<Int> {
        val c = chord ?: return emptyList()
        val v = voicing
        return when (r) {
            Role.BASS -> listOf(bassNote)
            Role.FIFTH -> listOf(bassNote + c.fifth)
            Role.OCTAVE -> listOf(bassNote + 12)
            Role.TENTH -> listOf(bassNote + 12 + c.third)
            Role.TWELFTH -> listOf(bassNote + 12 + c.fifth)
            Role.CHORD -> v.toList()
            Role.C1 -> listOfNotNull(v.getOrNull(0))
            Role.C2 -> listOfNotNull(v.getOrNull(1))
            Role.C3 -> listOfNotNull(v.getOrNull(2))
            Role.CTOP -> listOfNotNull(v.lastOrNull())
        }
    }

    private fun fire(s: Step, now: Double, out: MutableList<AccOut>, changedMidBar: Boolean) {
        if (listening) return
        val endBar = origin + settings.meter * period
        if (changedMidBar) {
            // Cambio de acorde a mitad de compás: se apaga lo anterior y entra el bajo nuevo (y el acorde si el estilo es de acordes largos)
            silence(out)
            if (Role.BASS !in s.roles) play(listOf(bassNote), now, endBar - now - 15, vel(0.95f, true), out)
            if (settings.style == AccompStyle.SOSTENIDO && Role.CHORD !in s.roles) play(voicing.toList(), now, endBar - now - 15, vel(0.85f), out)
        }
        for (r in s.roles) {
            val dur = if (s.dur <= 0) endBar - now - 15 else s.dur * period * 0.95
            play(pitchesFor(r), now, dur, vel(s.accent, r == Role.BASS), out)
        }
    }

    /** Cambio de acorde inmediato (acordes con la izquierda): suena el bajo y el acorde nuevos hasta el siguiente paso. */
    private fun restrike(now: Double, out: MutableList<AccOut>, beatUntil: Double) {
        silence(out)
        val until = origin + beatUntil * period
        val d = (until - now).coerceAtLeast(period * 0.5)
        play(listOf(bassNote), now, d, vel(0.9f, true), out)
        if (settings.style == AccompStyle.SOSTENIDO || settings.style == AccompStyle.PULSO) play(voicing.toList(), now, d, vel(0.8f), out)
    }

    private fun play(pitches: List<Int>, now: Double, durMs: Double, velocity: Int, out: MutableList<AccOut>) {
        for (p in pitches) {
            if (sounding.containsKey(p)) out += AccOut(false, p)
            out += AccOut(true, p, velocity)
            sounding[p] = now + durMs.coerceAtLeast(40.0)
        }
    }

    private fun releaseDue(now: Double, out: MutableList<AccOut>) {
        if (sounding.isEmpty()) return
        val it = sounding.entries.iterator()
        while (it.hasNext()) { val e = it.next(); if (e.value <= now) { out += AccOut(false, e.key); it.remove() } }
    }

    private fun silence(out: MutableList<AccOut>) {
        for (p in sounding.keys) out += AccOut(false, p)
        sounding.clear()
    }

    // ------------------------------------------------------------------ estilo libre

    private fun freeOnset(now: Double, out: MutableList<AccOut>) { freeStrike(now, out, force = false) }

    private fun freeStrike(now: Double, out: MutableList<AccOut>, force: Boolean) {
        // Sin compases, escucha hasta tener notas bastantes para saber la tonalidad
        if (listening) { if (keyDetector.notes < 6 || (!keyDetector.confident && keyDetector.notes < 14)) return else enter() }
        val before = chord
        if (settings.source == HarmonySource.LEFT_HAND) {
            leftChord?.let { if (it != chord) applyChord(it) }
            if (chord == null) applyChord(Chord(recent.lastOrNull()?.pitch?.mod(12) ?: 0, ChordQuality.MAJ))
        } else {
            val k = key ?: MusicalKey(recent.lastOrNull()?.pitch?.mod(12) ?: 0, false)
            val c = Harmonizer.choose(k, evidence(now), chord, if (chord == null) 0.0 else 0.35)
            if (c != chord) applyChord(c)
        }
        lastDecision = now
        if (force || chord != before || sounding.isEmpty()) {
            silence(out)
            play(listOf(bassNote) + voicing.toList(), now, 60_000.0, vel(0.85f), out)
        }
    }

    private fun publish(now: Double) {
        val beat = if (state == AccState.PLAYING && settings.style != AccompStyle.LIBRE)
            (((now - origin) / period).toInt()).coerceIn(0, settings.meter - 1) else 0
        status = AccStatus(if (listening && state == AccState.PLAYING) AccState.LISTENING else state, key, if (listening) null else chord, beat, if (settings.style == AccompStyle.LIBRE) 0.0 else 60000.0 / period)
    }

    // ------------------------------------------------------------------ patrones

    enum class Role { BASS, FIFTH, OCTAVE, TENTH, TWELFTH, CHORD, C1, C2, C3, CTOP }

    /** Un golpe del patrón: en qué pulso del compás, qué notas, cuánto dura (en pulsos; 0 = hasta el final del compás). */
    data class Step(val beat: Double, val roles: List<Role>, val dur: Double, val accent: Float = 1f)

    companion object {
        /** Ataques del principio con los que se mide el tempo. */
        private const val LOCK_ONSETS = 24

        /**
         * Duración del pulso y momento del primero, según los ataques [t] (ms), o null si no está claro. Cada ataque debe caer en un
         * pulso o en su mitad; entre los que encajan gana el que deja más notas en el pulso y se parece más a [guess].
         */
        fun estimateTempo(t: List<Double>, guess: Double): Pair<Double, Double>? {
            if (t.size < 5) return null
            var best: Pair<Double, Double>? = null
            var bestCost = Double.MAX_VALUE
            var f = 0.62
            while (f <= 1.6) {
                val p0 = guess * f
                f *= 1.004
                if (p0 < 300 || p0 > 1700 || t.last() - t.first() < 3 * p0) continue
                val k = t.map { Math.round((it - t[0]) / p0 * 2) / 2.0 }
                val mk = k.average(); val mt = t.average()
                val den = k.sumOf { (it - mk) * (it - mk) }
                if (den == 0.0) continue
                val p = k.indices.sumOf { (k[it] - mk) * (t[it] - mt) } / den
                if (p <= 0) continue
                val a = mt - p * mk
                val ms = k.indices.sumOf { val r = (t[it] - a) / p - k[it]; r * r } / k.size
                if (ms > 0.08 * 0.08) continue
                val off = k.count { it != Math.floor(it) } / k.size.toDouble()
                val far = Math.log(p / guess) / Math.log(2.0)
                val cost = ms + 0.02 * off + 0.02 * far * far
                if (cost < bestCost) { bestCost = cost; best = p to a }
            }
            return best
        }

        fun buildSteps(style: AccompStyle, meter: Int): List<Step> {
            fun st(b: Double, d: Double, a: Float, vararg r: Role) = Step(b, r.toList(), d, a)
            val list: List<Step> = when (style) {
                AccompStyle.SOSTENIDO -> listOf(st(0.0, 0.0, 1f, Role.BASS, Role.CHORD))
                AccompStyle.PULSO -> listOf(st(0.0, 0.0, 1f, Role.BASS)) + (0 until meter).map { st(it.toDouble(), 0.9, if (it == 0) 0.95f else 0.8f, Role.CHORD) }
                AccompStyle.BAJO_ACORDE, AccompStyle.VALS ->
                    if (meter == 3) listOf(st(0.0, 1.0, 1f, Role.BASS), st(1.0, 0.8, 0.75f, Role.CHORD), st(2.0, 0.8, 0.75f, Role.CHORD))
                    else listOf(st(0.0, 1.0, 1f, Role.BASS), st(1.0, 0.8, 0.75f, Role.CHORD), st(2.0, 1.0, 0.9f, Role.FIFTH), st(3.0, 0.8, 0.75f, Role.CHORD))
                AccompStyle.ARPEGIO -> {
                    val seq = if (meter == 3) listOf(Role.BASS, Role.FIFTH, Role.OCTAVE, Role.TENTH, Role.OCTAVE, Role.FIFTH)
                    else listOf(Role.BASS, Role.FIFTH, Role.OCTAVE, Role.TENTH, Role.TWELFTH, Role.TENTH, Role.OCTAVE, Role.FIFTH)
                    seq.mapIndexed { i, r -> st(i * 0.5, if (i == 0) 0.0 else 1.0, if (i == 0) 1f else 0.72f, r) }
                }
                AccompStyle.ALBERTI -> {
                    val seq = listOf(Role.C1, Role.CTOP, Role.C2, Role.CTOP)
                    (0 until meter * 2).map { i -> st(i * 0.5, 0.5, if (i % 4 == 0) 0.9f else 0.68f, seq[i % 4]) } +
                        listOf(st(0.0, 0.0, 0.9f, Role.BASS))
                }
                AccompStyle.BALADA -> {
                    val seq = if (meter == 3) listOf(Role.C1, Role.C2, Role.C3, Role.C2, Role.C1)
                    else listOf(Role.C1, Role.C2, Role.C3, Role.C2, Role.C1, Role.C2, Role.C3)
                    listOf(st(0.0, 0.0, 1f, Role.BASS)) + seq.mapIndexed { i, r -> st((i + 1) * 0.5, 1.2, 0.65f, r) }
                }
                AccompStyle.LIBRE -> emptyList()
            }
            // Se agrupan los golpes del mismo momento y se añaden pulsos vacíos (puntos donde puede cambiar el acorde)
            val byBeat = list.groupBy { it.beat }.toSortedMap()
            for (b in 0 until meter) byBeat.putIfAbsent(b.toDouble(), emptyList())
            return byBeat.flatMap { (b, ss) -> if (ss.isEmpty()) listOf(Step(b, emptyList(), 1.0)) else ss }
        }
    }
}
