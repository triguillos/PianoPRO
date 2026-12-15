package com.pianopro.core.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Motor del modo orquesta: hace sonar el instrumento elegido con lo que se toca en el piano.
 * Mezcla en estéreo y coloca cada nota según su tecla (graves a la izquierda, agudos a la derecha), como el piano.
 * Lógica pura (sin Android): la app le pide bloques de audio desde su hilo de sonido; aquí también se prueba y se renderiza a WAV.
 * No es seguro entre hilos: todas las llamadas deben venir del mismo hilo (el de audio).
 */
class Orchestra(val rate: Int) {
    var instrument: LoadedInstrument? = null
        private set
    /** Anchura del estéreo por tecla: 0 = todo al centro, 1 = la tecla más grave a la izquierda del todo. */
    var panWidth = 0.75f
    /** Transposición en semitonos (p. ej. +12 para la ocarina). */
    var transpose = 0
    var gain = 1f

    private val voices = ArrayList<OVoice>()
    private val down = BooleanArray(128)
    private var pedal = false
    private val reverb = Reverb(rate)
    private val revBuf = FloatArray(4096)
    // Modo monofónico (arpegiador o deslizamiento)
    private val stack = ArrayList<Int>()
    private var monoVoice: SynthVoice? = null
    private var arpIndex = 0
    private var arpCountdown = 0

    fun setInstrument(i: LoadedInstrument?) {
        voices.forEach { it.kill() }
        stack.clear(); monoVoice = null
        reverb.reset()
        instrument = i
        transpose = i?.def?.transpose ?: 0
    }

    private fun keyPan(key: Int): Float = (((key - 64.5f) / 43.5f) * panWidth).coerceIn(-1f, 1f)

    fun noteOn(key0: Int, vel: Int) {
        val inst = instrument ?: return
        val key = (key0 + transpose).coerceIn(0, 127)
        down[key0] = true
        val patch = inst.patch
        if (patch != null && (patch.arpeggio || patch.glideMs > 0)) {
            stack.remove(key); stack += key
            val mv = monoVoice
            if (mv == null || mv.done || mv.released) {
                val v = SynthVoice(patch, key, vel, rate, keyPan(key), inst.def.gain)
                monoVoice = v; voices += v; arpIndex = 0; arpCountdown = arpSamples(patch)
            } else if (!patch.arpeggio) mv.glideTo(key, keyPan(key))
            return
        }
        // La misma tecla vuelve a sonar: la nota anterior se apaga deprisa (sin chasquido)
        voices.forEach { if (it.key == key && !it.done) it.release(fast = true) }
        if (patch != null) voices += SynthVoice(patch, key, vel, rate, keyPan(key), inst.def.gain)
        else inst.bank?.let { bank ->
            for (r in bank.regionsFor(key, vel)) voices += SampleVoice(bank, r, key, vel, rate, keyPan(key), inst.def)
        }
        // Límite de polifonía: se apagan las más antiguas
        val alive = voices.count { !it.done && !it.fading }
        if (alive > MAX_VOICES) voices.filter { !it.done && !it.fading }.take(alive - MAX_VOICES).forEach { it.kill() }
    }

    fun noteOff(key0: Int) {
        down[key0] = false
        val inst = instrument ?: return
        val key = (key0 + transpose).coerceIn(0, 127)
        val patch = inst.patch
        if (patch != null && (patch.arpeggio || patch.glideMs > 0)) {
            stack.remove(key)
            val mv = monoVoice ?: return
            if (stack.isEmpty()) { if (!pedal) mv.release() }
            else if (!patch.arpeggio) mv.glideTo(stack.last(), keyPan(stack.last()))
            return
        }
        for (v in voices) if (v.key == key && !v.released) { if (pedal) v.sustained = true else v.release() }
    }

    fun setPedal(on: Boolean) {
        pedal = on
        if (!on) {
            for (v in voices) if (v.sustained) { v.sustained = false; v.release() }
            if (stack.isEmpty()) monoVoice?.release()
        }
    }

    fun allOff() { voices.forEach { it.release() }; stack.clear(); pedal = false; java.util.Arrays.fill(down, false) }
    fun panic() { voices.forEach { it.kill() }; stack.clear(); pedal = false }

    val active: Boolean get() = voices.isNotEmpty() || reverb.tail > 0
    /** Veces que se ha detectado un valor no válido (NaN o desbordado) y se ha reiniciado el sonido. */
    var faults = 0
        private set

    private fun arpSamples(p: SynthPatch) = (p.arpMs / 1000f * rate).toInt().coerceAtLeast(1)

    /** Suma [n] muestras del instrumento en [l] y [r] (no borra lo que ya haya). */
    fun render(l: FloatArray, r: FloatArray, n: Int) {
        val inst = instrument
        val rv = revBuf
        java.util.Arrays.fill(rv, 0, n, 0f)
        // Arpegiador: cambia de nota cada pocos milisegundos entre las teclas pulsadas (como los chips de los 80)
        val patch = inst?.patch
        val mv = monoVoice
        if (patch != null && patch.arpeggio && mv != null && !mv.released && stack.size > 1) {
            arpCountdown -= n
            if (arpCountdown <= 0) {
                arpCountdown += arpSamples(patch)
                val sorted = stack.sorted()
                arpIndex = (arpIndex + 1) % sorted.size
                mv.glideTo(sorted[arpIndex], keyPan(sorted[arpIndex]), instant = true)
            }
        }
        val g = gain
        for (v in voices) v.render(l, r, rv, n, g)
        voices.removeAll { it.done }
        if (monoVoice?.done == true) monoVoice = null
        reverb.process(rv, l, r, n, inst?.def?.reverb ?: 0.25f)
        // Protección: un NaN o un valor desbocado dejaría la reverb (y todo el sonido) muda para siempre
        var ok = true
        for (i in 0 until n) { val a = l[i]; val b = r[i]; if (!(a < 64f && a > -64f && b < 64f && b > -64f)) { ok = false; break } }
        if (!ok) {
            faults++
            java.util.Arrays.fill(l, 0, n, 0f); java.util.Arrays.fill(r, 0, n, 0f)
            voices.forEach { it.kill() }; voices.clear(); monoVoice = null
            reverb.reset()
        }
    }

    companion object { const val MAX_VOICES = 40 }
}

/** Instrumento listo para sonar. */
class LoadedInstrument(val def: InstrumentDef, val bank: SampleBank?, val patch: SynthPatch?)

// ---------------------------------------------------------------- voces

internal abstract class OVoice(val key: Int) {
    var done = false; protected set
    var released = false; protected set
    var fading = false; protected set
    var sustained = false
    abstract fun release(fast: Boolean = false)
    fun kill() = release(fast = true)
    abstract fun render(l: FloatArray, r: FloatArray, rev: FloatArray, n: Int, gain: Float)

    protected fun panGains(pan: Float): Pair<Float, Float> {
        val a = (pan.coerceIn(-1f, 1f) + 1f) * (PI / 4).toFloat()
        return (cos(a) * SQRT2) to (sin(a) * SQRT2)
    }
    companion object { val SQRT2 = sqrt(2f) }
}

/** Filtro paso bajo de dos polos (RBJ). */
internal class LowPass {
    // En doble precisión: con frecuencias de corte muy graves los coeficientes en float pueden volver inestable el filtro
    private var b0 = 1.0; private var b1 = 0.0; private var b2 = 0.0; private var a1 = 0.0; private var a2 = 0.0
    private var x1 = 0.0; private var x2 = 0.0; private var y1 = 0.0; private var y2 = 0.0
    fun set(fc: Float, q: Float, rate: Int) {
        val f = (if (fc.isNaN()) 20000f else fc).coerceIn(30f, rate * 0.45f).toDouble()
        val w = 2 * PI * f / rate
        val alpha = sin(w) / (2 * q.coerceIn(0.3f, 20f))
        val c = cos(w)
        val a0 = 1 + alpha
        b0 = (1 - c) / 2 / a0; b1 = (1 - c) / a0; b2 = b0
        a1 = -2 * c / a0; a2 = (1 - alpha) / a0
    }
    fun tick(x: Float): Float {
        val y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
        x2 = x1; x1 = x.toDouble(); y2 = y1; y1 = if (y.isFinite()) y else 0.0
        return y.toFloat()
    }
}

private fun tri(ph: Double): Float { val p = ph - kotlin.math.floor(ph); return (if (p < 0.25) 4 * p else if (p < 0.75) 2 - 4 * p else 4 * p - 4).toFloat() }

/** Voz de un instrumento de muestras (SoundFont 2 simplificado). */
internal class SampleVoice(
    private val bank: SampleBank, private val r: SampleBank.Region, key: Int, vel: Int,
    private val rate: Int, keyPan: Float, private val def: InstrumentDef,
) : OVoice(key) {
    private val pcm = bank.pcm
    private var pos = r.start.toDouble()
    private val loops = (r.loopMode == 1 || r.loopMode == 3) && r.loopEnd - r.loopStart > 4 && r.loopEnd <= r.end && r.loopStart >= r.start
    private val baseCents = (key - r.root) * r.scaleTuning + r.tuneCents
    private val rateRatio = r.rate.toDouble() / rate
    private val ampBase: Float
    private val gl: Float; private val gr: Float
    private val sendRev = 0.25f + 0.75f * r.reverbSend
    private val k = 32
    private val dt = k.toFloat() / rate
    private var t = 0f
    // envolvente de volumen
    private var stage = 0          // 0 retardo, 1 ataque, 2 mantenimiento, 3 caída, 4 sostenido, 5 liberación
    private var stageT = 0f
    private var amp = 0f           // amplitud lineal 0-1
    private var attCb = 1440f      // atenuación en cB (para caída y liberación)
    private val holdT = r.volHold * 2f.pow(r.keyToHold * (60 - key) / 1200f)
    private val decayT = r.volDecay * 2f.pow(r.keyToDecay * (60 - key) / 1200f)
    private var relRate = 0f
    // envolvente de modulación
    private var mStage = 0; private var mT = 0f; private var mVal = 0f; private var mRel = 0f
    private val mHold = r.modHold * 2f.pow(r.keyToModHold * (60 - key) / 1200f)
    private val mDecay = r.modDecay * 2f.pow(r.keyToModDecay * (60 - key) / 1200f)
    // filtro
    private val velFc = if (r.filterFcCents < 13400f) -2400f * (1f - vel / 127f) else 0f
    private val filterOn = r.filterFcCents + velFc < 13400f || r.modEnvToFc != 0f || r.modLfoToFc != 0f
    private val lp = LowPass()
    private val q = (10f.pow(r.filterQCb / 200f) * 0.7071f).coerceAtLeast(0.5f)
    private var lastAmp = 0f

    init {
        val v = vel / 127f
        ampBase = 10f.pow(-r.attenuationCb * 0.4f / 200f) * v * v
        // El estéreo propio de la muestra se estrecha para que mande la posición de la tecla
        val p = panGains((keyPan + r.pan * 0.35f).coerceIn(-1f, 1f))
        gl = p.first; gr = p.second
    }

    override fun release(fast: Boolean) {
        if (released && !fast) return
        released = true
        if (fast) fading = true
        if (stage < 5) {
            if (stage <= 1) attCb = if (amp > 1e-5f) (-200f * log10(amp)) else 1440f
            stage = 5
        }
        val relT = if (fast) 0.008f else r.volRelease.coerceAtLeast(0.03f)
        relRate = 1000f / (relT * rate)   // cB por muestra (SF2: 100 dB en el tiempo de liberación)
        if (fast) relRate = maxOf(relRate, 1000f / (0.008f * rate))
        mStage = 5; mRel = if (r.modRelease > 0f) 1f / (r.modRelease * rate) else 1f
    }

    private fun stepEnvelope(nS: Int): Float {
        val s = nS.toFloat() / rate
        when (stage) {
            0 -> { stageT += s; if (stageT >= r.volDelay) { stage = 1; stageT = 0f } }
            1 -> { stageT += s; amp = if (r.volAttack <= 0.001f) 1f else min(1f, stageT / r.volAttack); if (amp >= 1f) { stage = 2; stageT = 0f; attCb = 0f } }
            2 -> { stageT += s; amp = 1f; if (stageT >= holdT) { stage = 3; stageT = 0f } }
            3 -> {
                attCb += 1000f * s / decayT.coerceAtLeast(0.001f)
                if (attCb >= r.volSustainCb) { attCb = r.volSustainCb; stage = 4 }
                amp = 10f.pow(-attCb / 200f)
            }
            4 -> amp = 10f.pow(-attCb / 200f)
            5 -> { attCb += relRate * nS; amp = 10f.pow(-attCb / 200f); if (attCb > 960f) done = true }
        }
        if (stage == 4 && r.volSustainCb >= 960f) done = true
        // envolvente de modulación (lineal)
        when (mStage) {
            0 -> { mT += s; if (mT >= r.modDelay) { mStage = 1; mT = 0f } }
            1 -> { mT += s; mVal = if (r.modAttack <= 0.001f) 1f else min(1f, mT / r.modAttack); if (mVal >= 1f) { mStage = 2; mT = 0f } }
            2 -> { mT += s; if (mT >= mHold) mStage = 3 }
            3 -> { mVal -= s / mDecay.coerceAtLeast(0.001f); if (mVal <= r.modSustain) { mVal = r.modSustain; mStage = 4 } }
            5 -> { mVal = (mVal - mRel * nS).coerceAtLeast(0f) }
        }
        return amp
    }

    override fun render(l: FloatArray, r0: FloatArray, rev: FloatArray, n: Int, gain: Float) {
        var i = 0
        while (i < n && !done) {
            val m = min(k, n - i)
            t += m.toFloat() / rate
            val env = stepEnvelope(m)
            // modulación de tono
            var cents = baseCents + mVal * r.modEnvToPitch
            val modLfo = if (t > r.modLfoDelay) tri(((t - r.modLfoDelay) * r.modLfoHz).toDouble()) else 0f
            if (t > r.vibLfoDelay && r.vibLfoToPitch != 0f) cents += tri(((t - r.vibLfoDelay) * r.vibLfoHz).toDouble()) * r.vibLfoToPitch
            cents += modLfo * r.modLfoToPitch
            if (def.vibratoCents > 0f && t > def.vibratoDelay) {
                val fade = min(1f, (t - def.vibratoDelay) / 0.5f)
                cents += def.vibratoCents * fade * sin(2 * PI * def.vibratoHz * t).toFloat()
            }
            val inc = 2.0.pow(cents / 1200.0) * rateRatio
            if (filterOn) {
                val fcC = r.filterFcCents + velFc + mVal * r.modEnvToFc + modLfo * r.modLfoToFc
                lp.set(8.176f * 2f.pow(fcC / 1200f), q, rate)
            }
            var target = ampBase * env * gain * def.gain
            if (r.modLfoToVolCb != 0f) target *= 10f.pow(-modLfo * r.modLfoToVolCb / 200f)
            val a0 = lastAmp; val da = (target - a0) / m
            var a = a0
            for (j in 0 until m) {
                val ip = pos.toInt()
                if (ip + 1 >= r.end) { done = true; break }
                val fr = (pos - ip).toFloat()
                var x = (pcm[ip] + (pcm[ip + 1] - pcm[ip]) * fr) / 32768f
                if (filterOn) x = lp.tick(x)
                a += da
                val y = x * a
                if (!(y < 16f && y > -16f)) { done = true; break }
                l[i + j] += y * gl; r0[i + j] += y * gr; rev[i + j] += y * sendRev
                pos += inc
                if (loops && (r.loopMode == 1 || !released) && pos >= r.loopEnd) pos -= (r.loopEnd - r.loopStart)
            }
            lastAmp = target
            i += m
        }
    }
}

/** Voz sintetizada (sonidos retro y de sintetizador, sin muestras). */
internal class SynthVoice(
    private val p: SynthPatch, key: Int, vel: Int, private val rate: Int, keyPan: Float, private val instGain: Float,
) : OVoice(key) {
    private var curKey = key.toFloat()
    private var targetKey = key.toFloat()
    private var glideCoef = 0f
    private var pan = keyPan; private var targetPan = keyPan
    private val n = p.unison.coerceAtLeast(1)
    private val phases = DoubleArray(n) { if (n == 1) 0.0 else it * 0.37 % 1.0 }
    private val spread = FloatArray(n) { if (n == 1) 0f else (it / (n - 1f) * 2 - 1) * p.unisonCents }
    private val velAmp = 0.35f + 0.65f * (vel / 127f) * (vel / 127f)
    private var env = 0f; private var envStage = 0
    private var fEnv = 0f; private var fStage = 0
    private var t = 0f
    private var noise = 0x1234567
    private var lfsr = 1
    private var held = 0f
    private var holdCount = 0
    private val lp = LowPass()
    private val k = 32
    private var lastAmp = 0f
    // Síntesis modal (handpan, tambor de lengüeta…): cada parcial es un seno con su propia caída
    private val parts = p.partials
    private val partPhase = DoubleArray(parts?.size ?: 0)
    private val partEnv = FloatArray(parts?.size ?: 0) { parts!![it].amp * (if (parts[it].velScaled) (0.4f + 0.6f * vel / 127f) else 1f) }
    private val partMul = FloatArray(parts?.size ?: 0) { exp(-1.0 / (parts!![it].decay * rate)).toFloat() }
    private var mallet = p.malletNoise * (0.4f + 0.6f * vel / 127f)
    private val malletMul = exp(-1.0 / (0.004 * rate)).toFloat()

    fun glideTo(key: Int, keyPan: Float, instant: Boolean = false) {
        targetKey = key.toFloat(); targetPan = keyPan
        if (instant || p.glideMs <= 0f) { curKey = targetKey; pan = keyPan }
        glideCoef = if (p.glideMs > 0f) exp(-k / (p.glideMs / 1000f * rate)) else 0f
    }

    override fun release(fast: Boolean) {
        if (fast) { fading = true; released = true; envStage = 4 }
        if (released) return
        released = true; envStage = 3; fStage = 3
    }

    private fun wave(w: Wave, ph: Double, inc: Double, pw: Float): Float {
        val p0 = ph - kotlin.math.floor(ph)
        return when (w) {
            Wave.SINE -> sin(2 * PI * p0).toFloat()
            Wave.SAW -> (2 * p0 - 1 - blep(p0, inc)).toFloat()
            Wave.SQUARE -> {
                var v = if (p0 < pw) 1.0 else -1.0
                v += blep(p0, inc); v -= blep((p0 + 1 - pw) % 1.0, inc)
                v.toFloat()
            }
            Wave.PULSE_8BIT -> if (p0 < pw) 1f else -1f     // sin suavizar: sonido de consola
            Wave.TRIANGLE -> tri(p0 + 0.25)
            Wave.NES_TRIANGLE -> { val s = (tri(p0 + 0.25) * 7.5f + 7.5f).toInt(); (s / 7.5f) - 1f }   // triángulo de 4 bits
            Wave.GB_WAVE -> { val idx = (p0 * 32).toInt() and 31; GB_TABLE[idx] / 7.5f - 1f }
            Wave.NOISE -> { noise = noise * 1103515245 + 12345; ((noise ushr 16) and 0x7FFF) / 16384f - 1f }
        }
    }

    private fun blep(t0: Double, dt: Double): Double = when {
        t0 < dt -> { val x = t0 / dt; x + x - x * x - 1 }
        t0 > 1 - dt -> { val x = (t0 - 1) / dt; x * x + x + x + 1 }
        else -> 0.0
    }

    private fun adsr(stage: Int, v: Float, a: Float, d: Float, s: Float, rel: Float, dts: Float): Pair<Int, Float> = when (stage) {
        0 -> { val nv = v + dts / a.coerceAtLeast(0.001f); if (nv >= 1f) 1 to 1f else 0 to nv }
        1 -> { val nv = s + (v - s) * exp(-dts / d.coerceAtLeast(0.001f) * 4f); if (abs(nv - s) < 0.001f) 2 to s else 1 to nv }
        2 -> 2 to s
        3 -> { val nv = v * exp(-dts / rel.coerceAtLeast(0.005f) * 5f); 3 to nv }
        else -> { val nv = v * exp(-dts / 0.006f); 4 to nv }
    }

    override fun render(l: FloatArray, r: FloatArray, rev: FloatArray, nS: Int, gain: Float) {
        var i = 0
        while (i < nS && !done) {
            val m = min(k, nS - i)
            val dts = m.toFloat() / rate
            t += dts
            adsr(envStage, env, p.attack, p.decay, p.sustain, p.release, dts).let { envStage = it.first; env = it.second }
            adsr(fStage, fEnv, p.fAttack, p.fDecay, p.fSustain, p.fRelease, dts).let { fStage = it.first; fEnv = it.second }
            if (envStage >= 3 && env < 0.0003f) done = true
            if (parts != null && partEnv.all { it < 0.0002f }) done = true
            if (glideCoef > 0f) { curKey = targetKey + (curKey - targetKey) * glideCoef; pan = targetPan + (pan - targetPan) * glideCoef }
            var semis = curKey + p.octave * 12
            if (t > p.vibDelay && p.vibCents > 0f) semis += p.vibCents / 100f * min(1f, (t - p.vibDelay) / 0.4f) * sin(2 * PI * p.vibHz * t).toFloat()
            if (p.pitchEnvCents != 0f) semis += p.pitchEnvCents / 100f * exp(-t / p.pitchEnvTime.coerceAtLeast(0.001f))
            val freq = 440.0 * 2.0.pow((semis - 69) / 12.0)
            val pw = (p.pulseWidth + p.pwmDepth * sin(2 * PI * p.pwmHz * t).toFloat()).coerceIn(0.05f, 0.95f)
            if (p.cutoff > 0f) {
                val fc = p.cutoff * 2f.pow(p.keyTrack * (curKey - 60) / 12f + p.envAmount * fEnv)
                lp.set(fc, p.resonance, rate)
            }
            val target = env * velAmp * p.gain * instGain * gain
            val da = (target - lastAmp) / m
            var a = lastAmp
            val (gl, gr) = panGains(pan)
            val crushStep = if (p.crushHz > 0f) (rate / p.crushHz).toInt().coerceAtLeast(1) else 1
            for (j in 0 until m) {
                var x = 0f
                if (parts != null) {
                    var sum = 0f
                    for (q in parts.indices) {
                        partPhase[q] += freq * parts[q].ratio / rate
                        if (partPhase[q] > 1e6) partPhase[q] -= kotlin.math.floor(partPhase[q])
                        sum += sin(2 * PI * partPhase[q]).toFloat() * partEnv[q]
                        partEnv[q] *= partMul[q]
                    }
                    if (mallet > 1e-4f) { noise = noise * 1103515245 + 12345; sum += (((noise ushr 16) and 0x7FFF) / 16384f - 1f) * mallet; mallet *= malletMul }
                    held = sum; holdCount = 1
                } else if (holdCount <= 0) {
                    for (u in 0 until n) {
                        val f = freq * 2.0.pow(spread[u] / 1200.0)
                        val inc = f / rate * crushStep
                        x += wave(p.wave, phases[u], inc, pw)
                        if (p.wave2 != null) x += p.wave2Mix * wave(p.wave2, phases[u] * p.wave2Ratio, inc * p.wave2Ratio, pw)
                        phases[u] += inc
                        if (phases[u] > 1e6) phases[u] -= kotlin.math.floor(phases[u])
                    }
                    x /= sqrt(n.toFloat())
                    if (p.bits > 0) { val q = (1 shl p.bits) / 2f; x = kotlin.math.round(x * q) / q }
                    held = x; holdCount = crushStep
                }
                holdCount--
                x = held
                if (p.cutoff > 0f) x = lp.tick(x)
                a += da
                val y = x * a
                if (!(y < 16f && y > -16f)) { done = true; break }
                l[i + j] += y * gl; r[i + j] += y * gr; rev[i + j] += y * 0.6f
            }
            lastAmp = target
            i += m
        }
    }

    companion object {
        /** Forma de onda de 4 bits típica del canal de onda de la Game Boy. */
        private val GB_TABLE = intArrayOf(0, 2, 5, 8, 11, 13, 15, 15, 14, 12, 10, 9, 8, 8, 9, 10, 11, 12, 12, 11, 9, 6, 3, 1, 0, 1, 3, 6, 9, 11, 12, 8)
    }
}

// ---------------------------------------------------------------- reverb

/** Reverb sencilla tipo Freeverb (8 peines + 4 pasatodo), suficiente para dar sala al instrumento. */
internal class Reverb(rate: Int) {
    private val scale = rate / 44100f
    private val combL = intArrayOf(1116, 1188, 1277, 1356).map { Comb((it * scale).toInt()) }
    private val combR = intArrayOf(1139, 1211, 1300, 1379).map { Comb((it * scale).toInt()) }
    private val apL = intArrayOf(556, 441).map { AllPass((it * scale).toInt()) }
    private val apR = intArrayOf(579, 464).map { AllPass((it * scale).toInt()) }
    var tail = 0

    fun process(input: FloatArray, l: FloatArray, r: FloatArray, n: Int, wet: Float) {
        var energy = 0f
        for (i in 0 until n) { energy += abs(input[i]) }
        if (energy > 1e-6f) tail = (3 * 44100 * scale).toInt() else if (tail > 0) tail -= n else return
        for (i in 0 until n) {
            val x = input[i] * 0.03f
            var yl = 0f; var yr = 0f
            for (c in combL) yl += c.tick(x)
            for (c in combR) yr += c.tick(x)
            for (a in apL) yl = a.tick(yl)
            for (a in apR) yr = a.tick(yr)
            l[i] += yl * wet; r[i] += yr * wet
        }
    }

    fun reset() { combL.forEach { it.reset() }; combR.forEach { it.reset() }; apL.forEach { it.reset() }; apR.forEach { it.reset() }; tail = 0 }

    private class Comb(size: Int) {
        private val buf = FloatArray(size); private var idx = 0; private var store = 0f
        fun reset() { java.util.Arrays.fill(buf, 0f); store = 0f }
        fun tick(x: Float): Float {
            val y = buf[idx]
            store = y * 0.75f + store * 0.25f
            buf[idx] = x + store * 0.84f
            idx = (idx + 1) % buf.size
            return y
        }
    }
    private class AllPass(size: Int) {
        private val buf = FloatArray(size); private var idx = 0
        fun reset() { java.util.Arrays.fill(buf, 0f) }
        fun tick(x: Float): Float {
            val b = buf[idx]
            val y = -x + b
            buf[idx] = x + b * 0.5f
            idx = (idx + 1) % buf.size
            return y
        }
    }
}

@Suppress("unused") private fun dbToAmp(db: Float) = 10f.pow(db / 20f)
@Suppress("unused") private fun ampToDb(a: Float) = 20f * ln(a) / ln(10f)
