package com.pianopro.app.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.*
import com.pianopro.app.midi.MidiController
import com.pianopro.app.practice.*
import com.pianopro.core.model.Score
import com.pianopro.core.practice.PracticePlan
import kotlinx.coroutines.*
import java.io.File
import kotlin.random.Random

/** SOLO PARA PRUEBAS (no se publica): un pianista simulado que entra por el mismo camino que el cable USB. */
object TestBot {
    @Volatile var on = false; @Volatile var err = 0.0; @Volatile var jitter = 25.0; @Volatile var speed = 1.0; @Volatile var late = 0.0
    lateinit var midi: MidiController
    private val scope = CoroutineScope(Dispatchers.Default)
    private var job: Job? = null
    private val rnd = Random(7)
    private fun log(s: String) = DebugLog.log("robot", s)
    private fun jit() = (rnd.nextDouble() + rnd.nextDouble() - 1) * jitter
    fun down(p: Int, v: Int = 70 + rnd.nextInt(-8, 9)) = midi.testRaw(byteArrayOf(0x90.toByte(), p.toByte(), v.toByte()))
    fun up(p: Int) = midi.testRaw(byteArrayOf(0x80.toByte(), p.toByte(), 0))
    private fun tap(p: Int, ms: Long) { down(p); scope.launch { delay(ms); up(p) } }

    fun follow(plan: PracticePlan, mode: PracticeMode, pc: PracticeController, target: Double) {
        job?.cancel(); if (!on) return
        job = scope.launch {
            delay(300)
            while (isActive && pc.running) {
                val l0 = pc.loops
                if (mode == PracticeMode.WAIT) {
                    while (isActive && !pc.cursorHint) delay(20)
                    delay(700)
                    for (s in plan.steps) {
                        if (!pc.running) return@launch
                        while (PauseClock.isPausedNow) delay(20)
                        if (rnd.nextDouble() < err) { tap(s.pitches.max() + 1, 120); delay(250) }
                        for (p in s.pitches.shuffled(rnd)) { tap(p, 180); delay(rnd.nextLong(3, 20)) }
                        delay(260)
                    }
                } else {
                    val f = pc.speed * target / plan.score.baseTempo
                    val r = pc.follow.round
                    val t0 = if (pc.follow.clock == null) { delay(1700); PauseClock.ms() } else 0.0
                    val b0 = plan.score.beatToMs(plan.steps.first().beat, f)
                    // seguimiento: espera a la cuenta nueva
                    if (pc.follow.clock != null) { var n = 0; while (isActive && (pc.follow.clock?.beatAt(PauseClock.nanos()) ?: 0.0) > plan.startBeat && n++ < 400) delay(10) }
                    for (s in plan.steps) {
                        val w = jit() + late
                        while (isActive && pc.running) {
                            val c = pc.follow.clock
                            val dt = if (c != null) (s.beat - c.beatAt(PauseClock.nanos())) / c.rateAt(s.beat) + w
                                     else plan.score.beatToMs(s.beat, f) - b0 + w - (PauseClock.ms() - t0)
                            if (dt <= 0) break
                            delay(2)
                        }
                        if (!pc.running) return@launch
                        val wrong = rnd.nextDouble() < err
                        for (p in s.pitches) tap(if (wrong) p + 1 else p, 180)
                    }
                    log("vuelta tocada (ronda $r)")
                }
                var n = 0; while (isActive && pc.running && pc.loops == l0 && n++ < 1500) delay(10)
                if (pc.loops == l0) { log("la vuelta no acabó"); return@launch }
                if (mode == PracticeMode.TEMPO) delay(1300)
            }
        }
    }

    fun eval(score: Score) {
        job?.cancel(); if (!on) return
        job = scope.launch {
            delay(2500); log("evaluación: ${score.notes.size} notas, velocidad $speed, fallos $err")
            val ev = ArrayList<Triple<Double, Boolean, Int>>()
            for (n in score.notes) {
                val a = score.beatToMs(n.startBeat, speed) + jit(); val b = score.beatToMs(n.startBeat + n.durationBeats * 0.92, speed)
                val p = if (rnd.nextDouble() < err) n.pitch + 1 else n.pitch
                ev += Triple(a, true, p); ev += Triple(maxOf(b, a + 60), false, p)
            }
            play(ev)
        }
    }
    private suspend fun play(ev: List<Triple<Double, Boolean, Int>>, vel: Int? = null) {
        val e = ev.sortedWith(compareBy({ it.first }, { if (it.second) 1 else 0 })); val m = e.first().first; val t0 = System.nanoTime()
        for (x in e) { while (System.nanoTime() - t0 < (x.first - m) * 1e6) delay(1); if (x.second) { if (vel == null) down(x.third) else down(x.third, vel) } else up(x.third) }
        log("fin de lo tocado")
    }
    /** pitch:inicioMs:duraciónMs,… */
    fun melody(s: String, reps: Int) { job?.cancel(); job = scope.launch {
        val ev = ArrayList<Triple<Double, Boolean, Int>>(); val n = s.split(',').map { it.split(':').map(String::toInt) }
        val len = n.maxOf { it[1] + it[2] }
        for (r in 0 until reps) for (x in n) { ev += Triple(r * len + x[1] + jit(), true, x[0]); ev += Triple(r * len + x[1] + x[2] * 0.9, false, x[0]) }
        play(ev)
    } }
    fun quiet() { job?.cancel(); for (p in 21..108) up(p) }

    /** Graba SOLO la entrada de audio USB del piano (nunca el micrófono): si no está o se desvía, no graba. */
    @Suppress("MissingPermission")
    fun record(ctx: Context, secs: Int, name: String) { scope.launch(Dispatchers.IO) {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val usb = am.getDevices(AudioManager.GET_DEVICES_INPUTS).firstOrNull { it.type == AudioDeviceInfo.TYPE_USB_DEVICE || it.type == AudioDeviceInfo.TYPE_USB_HEADSET }
        if (usb == null) { log("grabación: no hay entrada USB"); return@launch }
        val sr = 44100
        val r = AudioRecord.Builder().setAudioSource(MediaRecorder.AudioSource.UNPROCESSED)
            .setAudioFormat(AudioFormat.Builder().setSampleRate(sr).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_IN_STEREO).build())
            .setBufferSizeInBytes(sr * 4).build()
        r.preferredDevice = usb; r.startRecording()
        val buf = ShortArray(8820); r.read(buf, 0, buf.size)
        if (r.routedDevice?.type != usb.type) { log("grabación: iba a ${r.routedDevice?.type}, no al piano; cancelada"); r.stop(); r.release(); return@launch }
        log("grabación $name empieza (${usb.productName})")
        File(ctx.filesDir, name).outputStream().buffered().use { o ->
            val t0 = System.nanoTime()
            while (System.nanoTime() - t0 < secs * 1_000_000_000L) {
                val n = r.read(buf, 0, buf.size); if (r.routedDevice?.type != usb.type) { log("grabación: desvío, corto"); break }
                for (i in 0 until n) { o.write(buf[i].toInt()); o.write(buf[i].toInt() shr 8) }
            }
        }
        r.stop(); r.release(); log("grabación $name acaba")
    } }
}

class TestBotReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        i.getStringExtra("on")?.let { TestBot.on = it == "1" }
        i.getStringExtra("err")?.let { TestBot.err = it.toDouble() }
        i.getStringExtra("jit")?.let { TestBot.jitter = it.toDouble() }
        i.getStringExtra("late")?.let { TestBot.late = it.toDouble() }
        i.getStringExtra("speed")?.let { TestBot.speed = it.toDouble() }
        i.getStringExtra("mel")?.let { TestBot.melody(it, i.getStringExtra("reps")?.toInt() ?: 1) }
        i.getStringExtra("rec")?.let { TestBot.record(c.applicationContext, it.toInt(), i.getStringExtra("file") ?: "rec.pcm") }
        if (i.hasExtra("quiet")) TestBot.quiet()
        DebugLog.log("robot", "on=${TestBot.on} err=${TestBot.err} jit=${TestBot.jitter} speed=${TestBot.speed}")
    }
}
