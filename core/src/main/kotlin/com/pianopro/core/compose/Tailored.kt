package com.pianopro.core.compose

import com.pianopro.core.eval.EvaluationResult
import com.pianopro.core.eval.NoteStatus
import com.pianopro.core.model.Hand
import com.pianopro.core.model.Score
import com.pianopro.core.model.TempoChange
import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.random.Random

/** Destrezas que se miden en las evaluaciones y para las que se escriben ejercicios a medida. */
enum class Skill(val label: String, val focus: String) {
    NOTAS_MD("Notas de la mano derecha", "leer y acertar las notas de la derecha"),
    NOTAS_MI("Notas de la mano izquierda", "leer y acertar las notas de la izquierda"),
    SALTOS("Saltos", "los saltos de la melodía"),
    ACORDES("Acordes", "tocar varias notas a la vez"),
    CORCHEAS("Notas rápidas", "las corcheas y semicorcheas seguidas"),
    PUNTILLO("Ritmo con puntillo", "el ritmo de largo-corto"),
    COORDINACION("Manos juntas", "coordinar las dos manos"),
    ALTERACIONES("Teclas negras y alteraciones", "los sostenidos y bemoles"),
    RITMO("Pulso y ritmo", "tocar a tiempo, sin adelantarse ni atrasarse"),
    VELOCIDAD("Velocidad", "llegar al tempo de la obra"),
}

@Serializable
data class SkillStat(val rate: Double, val samples: Int)

/**
 * Lo que le cuesta a un alumno, aprendido de sus evaluaciones: para cada destreza, la proporción de fallos
 * en las notas que la piden (media móvil: lo reciente pesa más).
 */
@Serializable
data class WeaknessProfile(val stats: Map<String, SkillStat> = emptyMap(), val global: Double = 0.0, val evaluations: Int = 0) {

    fun stat(s: Skill) = stats[s.name]

    /** Añade una evaluación: [score] es la partitura evaluada (con las manos que se tocaron) y [r] su resultado. */
    fun update(score: Score, r: EvaluationResult): WeaknessProfile {
        val exp = score.notes.sortedWith(compareBy({ it.startBeat }, { it.pitch }))
        if (exp.isEmpty() || r.estadoNotas.size != exp.size || r.cobertura < 0.3) return this
        val count = HashMap<Skill, Int>(); val err = HashMap<Skill, Int>()
        fun add(s: Skill, bad: Boolean) { count[s] = (count[s] ?: 0) + 1; if (bad) err[s] = (err[s] ?: 0) + 1 }
        val byHand = exp.groupBy { it.hand }
        val onsetsByHand = byHand.mapValues { (_, l) -> l.map { it.startBeat }.distinct().sorted() }
        // Hasta donde llegó a tocar: lo que no tocó al final no cuenta como fallo
        val lastPlayed = exp.indices.lastOrNull { r.estadoNotas[it] != NoteStatus.OMITIDA }?.let { exp[it].startBeat } ?: 0.0
        for ((i, n) in exp.withIndex()) {
            if (n.startBeat > lastPlayed + 1e-6) break
            val bad = r.estadoNotas[i] != NoteStatus.CORRECTA && i !in r.perdonadas
            add(if (n.hand == Hand.RIGHT) Skill.NOTAS_MD else Skill.NOTAS_MI, bad)
            val same = byHand[n.hand].orEmpty()
            val chord = same.count { abs(it.startBeat - n.startBeat) < 1e-6 } >= 2
            if (chord) add(Skill.ACORDES, bad)
            val prevOnset = onsetsByHand[n.hand]?.lastOrNull { it < n.startBeat - 1e-6 }
            if (!chord && prevOnset != null) {
                val prev = same.filter { abs(it.startBeat - prevOnset) < 1e-6 }.maxOf { it.pitch }
                if (abs(n.pitch - prev) >= 5) add(Skill.SALTOS, bad)
            }
            if (n.durationBeats <= 0.5 + 1e-6) add(Skill.CORCHEAS, bad)
            if (listOf(0.75, 1.5, 3.0).any { abs(n.durationBeats - it) < 1e-3 }) add(Skill.PUNTILLO, bad)
            val other = if (n.hand == Hand.RIGHT) Hand.LEFT else Hand.RIGHT
            if (onsetsByHand[other]?.any { abs(it - n.startBeat) < 1e-6 } == true) add(Skill.COORDINACION, bad)
            if (n.pitch.mod(12) in listOf(1, 3, 6, 8, 10)) add(Skill.ALTERACIONES, bad)
        }
        // Ritmo: notas acertadas fuera de tiempo
        val ds = r.desfases.filterNotNull()
        if (ds.size >= 4) { count[Skill.RITMO] = ds.size; err[Skill.RITMO] = ds.count { abs(it) > 0.2 } }
        // Velocidad: lo que faltó para llegar al tempo
        val speedGap = if (r.tempoObjetivo > 0) (1 - r.tempoTocado / r.tempoObjetivo).coerceIn(0.0, 1.0) else 0.0
        val m = HashMap(stats)
        for ((s, c) in count) {
            if (c < 3) continue
            val rate = (err[s] ?: 0).toDouble() / c
            val old = m[s.name]
            m[s.name] = if (old == null) SkillStat(rate, c) else SkillStat(old.rate * 0.7 + rate * 0.3, old.samples + c)
        }
        val oldV = m[Skill.VELOCIDAD.name]
        m[Skill.VELOCIDAD.name] = if (oldV == null) SkillStat(speedGap, 1) else SkillStat(oldV.rate * 0.7 + speedGap * 0.3, oldV.samples + 1)
        val total = count[Skill.NOTAS_MD].orZero() + count[Skill.NOTAS_MI].orZero()
        val g = if (total == 0) global else (err[Skill.NOTAS_MD].orZero() + err[Skill.NOTAS_MI].orZero()).toDouble() / total
        return WeaknessProfile(m, if (evaluations == 0) g else global * 0.7 + g * 0.3, evaluations + 1)
    }

    private fun Int?.orZero() = this ?: 0

    /** Destrezas de más floja a más fuerte, con un índice de dificultad (cuánto peor que su media). */
    fun ranked(): List<Pair<Skill, Double>> = Skill.entries.mapNotNull { s ->
        val st = stats[s.name] ?: return@mapNotNull null
        if (s != Skill.VELOCIDAD && st.samples < 6) return@mapNotNull null
        val w = when (s) {
            Skill.VELOCIDAD -> st.rate * 1.2
            Skill.RITMO -> st.rate * 0.9
            else -> (st.rate - global) + st.rate * 0.5
        }
        s to w
    }.sortedByDescending { it.second }
}

/** Un ejercicio escrito para el alumno. */
data class TailoredExercise(val skill: Skill, val title: String, val why: String, val tip: String, val score: Score)

/**
 * Ejercicios a medida: para las destrezas que más le cuestan al alumno, escribe estudios cortos (8 compases)
 * de su nivel, cada uno con un reto concreto y en una tonalidad nueva cada vez.
 */
object TailoredExercises {

    private val KEYS = listOf(
        listOf(Key(0, Scale.MAYOR), Key(7, Scale.MAYOR), Key(5, Scale.MAYOR), Key(9, Scale.MENOR)),
        listOf(Key(2, Scale.MAYOR), Key(10, Scale.MAYOR), Key(4, Scale.MENOR), Key(2, Scale.MENOR)),
        listOf(Key(9, Scale.MAYOR), Key(3, Scale.MAYOR), Key(11, Scale.MENOR), Key(7, Scale.MENOR)),
        listOf(Key(4, Scale.MAYOR), Key(8, Scale.MAYOR), Key(6, Scale.MENOR), Key(0, Scale.MENOR)),
        listOf(Key(11, Scale.MAYOR), Key(1, Scale.MAYOR), Key(6, Scale.MAYOR), Key(1, Scale.MENOR), Key(5, Scale.MENOR)),
    )

    /** Ejercicios para las [count] destrezas más flojas (o generales del nivel si aún no hay evaluaciones). */
    fun make(profile: WeaknessProfile, difficulty: Int, seed: Long, count: Int = 3, only: Skill? = null): List<TailoredExercise> {
        val rnd = Random(seed)
        val d = difficulty.coerceIn(1, 5)
        val ranked = profile.ranked()
        val skills = when {
            only != null -> listOf(only)
            ranked.isEmpty() -> listOf(Skill.NOTAS_MD, Skill.COORDINACION, Skill.RITMO, Skill.NOTAS_MI).shuffled(rnd).take(count)
            else -> ranked.take(count).map { it.first }
        }
        return skills.map { s ->
            val st = profile.stat(s)
            val why = if (st == null || only != null && ranked.none { it.first == s }) "Ejercicio de tu nivel para trabajar ${s.focus}."
                else if (s == Skill.VELOCIDAD) "En tus evaluaciones te quedas de media al ${Math.round((1 - st.rate) * 100)} % del tempo pedido."
                else "En tus evaluaciones fallas el ${Math.round(st.rate * 100)} % de las notas de este tipo (tu media es ${Math.round(profile.global * 100)} %)."
            build(s, d, rnd, why)
        }
    }

    private fun build(s: Skill, d: Int, rnd: Random, why: String): TailoredExercise {
        val keys = if (s == Skill.ALTERACIONES) KEYS[minOf(4, d)] else KEYS.take(d).flatten()
        val key = rnd.pick(keys)
        val bpm = (56 + d * 8 + if (s == Skill.VELOCIDAD) 12 else 0).toDouble()
        val prog = Roman.seq(if (key.minor) "i iv V7 i iv i V7 i" else "I IV V7 I vi ii V7 I", key.tonic)
        val notes = ArrayList<N>()
        val bars = 8
        val barLen = 4.0
        fun harm(b: Int) = prog[b % prog.size]
        fun bass(h: Harm) = (43..54).first { it.mod(12) == h.bassPc }
        fun lhWhole() { for (b in 0 until bars) { val h = harm(b); val p = bass(h); notes += N(p, b * barLen, barLen, 60, Hand.LEFT); if (d >= 2) notes += N(p + ((h.root + 7 - p).mod(12)), b * barLen, barLen, 54, Hand.LEFT) } }
        fun lhHalves() { for (b in 0 until bars) { val h = harm(b); val p = bass(h); notes += N(p, b * barLen, 2.0, 62, Hand.LEFT); notes += N(p + ((h.root + 7 - p).mod(12)), b * barLen + 2, 2.0, 56, Hand.LEFT) } }
        fun lhQuarters() { for (b in 0 until bars) { val h = harm(b); val c = VoiceLeader.close(h, 52, 3); for (q in 0..3) notes += N(if (q % 2 == 0) bass(h) else c[q % 3], b * barLen + q, 1.0, 60, Hand.LEFT) } }
        /** Melodía por grados y saltos según el reto: [rhythm] por compás, saltos de [minLeap]..[maxLeap] grados. */
        fun melody(hand: Hand, low: Int, high: Int, rhythm: () -> DoubleArray, leapP: Double, minLeap: Int, maxLeap: Int, chromatic: Double = 0.0) {
            var p = Melody.nearestChordTone((low + high) / 2, harm(0), (low + high) / 2)
            for (b in 0 until bars) {
                val r = if (b == bars - 1) doubleArrayOf(4.0) else rhythm()
                var t = b * barLen
                for ((i, dur) in r.withIndex()) {
                    val h = harm(b)
                    if (dur < 0) { t += -dur; continue }
                    // En los ejercicios más fáciles la tónica puede quedar justo fuera del tramo de teclas: se busca un poco más allá
                    if (b == bars - 1) p = (low - 6..high + 6).filter { it.mod(12) == key.tonic }.minBy { abs(it - p) }
                    else if (!(b == 0 && i == 0)) {
                        val leap = rnd.nextDouble() < leapP
                        val size = if (leap) minLeap + rnd.nextInt(maxLeap - minLeap + 1) else 1
                        var dir = if (rnd.nextBoolean()) 1 else -1
                        var q = key.step(p, dir * size)
                        if (q > high || q < low) { dir = -dir; q = key.step(p, dir * size) }
                        if (Melody.isStrong(t - b * barLen, 1.0) && !h.has(q) && size <= 2) q = Melody.nearestChordTone(q, h, p)
                        p = q.coerceIn(low, high)
                    }
                    var out = p
                    if (chromatic > 0 && dur <= 1.0 && rnd.nextDouble() < chromatic && !Melody.isStrong(t - b * barLen, 1.0)) out = p + if (rnd.nextBoolean()) 1 else -1
                    notes += N(out, t, dur, 70, hand)
                    t += dur
                }
            }
        }
        val easy = listOf(doubleArrayOf(1.0, 1.0, 1.0, 1.0), doubleArrayOf(2.0, 1.0, 1.0), doubleArrayOf(1.0, 1.0, 2.0), doubleArrayOf(2.0, 2.0))
        val mid = easy + listOf(doubleArrayOf(1.0, 0.5, 0.5, 1.0, 1.0), doubleArrayOf(0.5, 0.5, 1.0, 2.0))
        val pool = if (d <= 2) easy else mid
        val span = 7 + d * 2
        val title: String; val tip: String
        when (s) {
            Skill.NOTAS_MD -> { melody(Hand.RIGHT, 64, 64 + span, { rnd.pick(pool) }, 0.25, 2, 2); lhWhole()
                title = "Lectura de la mano derecha"; tip = "Lee primero las notas sin tocar, nombrándolas; luego tócalo despacio sin parar." }
            Skill.NOTAS_MI -> { melody(Hand.LEFT, 43, 43 + span, { rnd.pick(pool) }, 0.25, 2, 2)
                for (b in 0 until bars) { val h = harm(b); VoiceLeader.close(h, 67, if (d >= 3) 3 else 2).forEach { notes += N(it, b * barLen, barLen, 54, Hand.RIGHT) } }
                title = "Lectura de la mano izquierda (clave de fa)"; tip = "Fíjate en la clave de fa: la nota de la cuarta línea es Fa. Nombra cada nota antes de tocarla." }
            Skill.SALTOS -> { melody(Hand.RIGHT, 62, 62 + span + 4, { rnd.pick(easy) }, 0.6, 3, if (d <= 2) 4 else 7); lhWhole()
                title = "Saltos en la melodía"; tip = "Mira la tecla de destino antes de saltar y mueve el brazo entero, no solo los dedos." }
            Skill.ACORDES -> {
                for (b in 0 until bars) for (half in 0..1) {
                    val h = harm(b); val n = if (d >= 4) 4 else 3
                    val center = 67 + (if (d >= 3) rnd.nextInt(-3, 4) else 0)
                    val c = if (d >= 3) VoiceLeader.close(h, center, n) else VoiceLeader.close(h, 67, 3)
                    c.forEach { notes += N(it, b * barLen + half * 2, 2.0, 66, Hand.RIGHT) }
                    if (half == 0) notes += N(bass(h), b * barLen, barLen, 60, Hand.LEFT)
                }
                title = if (d >= 3) "Acordes con inversiones" else "Acordes de tres notas"; tip = "Prepara la forma de la mano antes de cada acorde y baja todos los dedos a la vez." }
            Skill.CORCHEAS -> {
                val sub = if (d >= 4) 0.25 else 0.5
                for (b in 0 until bars) { val h = harm(b); var p = (64..71).first { h.has(it) }
                    val n = (barLen / sub).toInt()
                    for (k in 0 until n) { notes += N(p, b * barLen + k * sub, sub, 66 + (if (k % 4 == 0) 6 else 0), Hand.RIGHT); p = key.step(p, if ((k / 4) % 2 == 0) 1 else -1) } }
                lhHalves()
                title = if (sub == 0.25) "Semicorcheas iguales" else "Corcheas iguales"; tip = "Con metrónomo, empieza lento y súbelo 4 en 4. Todas las notas con el mismo volumen." }
            Skill.PUNTILLO -> {
                val dotted = if (d <= 2) listOf(doubleArrayOf(1.5, 0.5, 1.0, 1.0), doubleArrayOf(1.5, 0.5, 2.0), doubleArrayOf(1.0, 1.0, 1.5, 0.5))
                    else listOf(doubleArrayOf(0.75, 0.25, 0.75, 0.25, 2.0), doubleArrayOf(1.5, 0.5, 0.75, 0.25, 1.0), doubleArrayOf(0.75, 0.25, 1.0, 1.5, 0.5))
                melody(Hand.RIGHT, 64, 64 + span, { rnd.pick(dotted) }, 0.2, 2, 2); lhHalves()
                title = "Ritmo con puntillo"; tip = "Cuenta las subdivisiones en voz alta («un-y-dos-y»): la nota corta va pegada a la siguiente." }
            Skill.COORDINACION -> {
                // Movimiento contrario y ritmos distintos en cada mano
                var r = (62..73).first { it.mod(12) == key.tonic }; var l = (48..59).first { it.mod(12) == key.tonic }
                val rhSub = if (d >= 2) 0.5 else 1.0
                for (b in 0 until bars) {
                    val dir = if ((b / 2) % 2 == 0) 1 else -1
                    for (k in 0 until (barLen / rhSub).toInt()) { notes += N(r, b * barLen + k * rhSub, rhSub, 68, Hand.RIGHT); r = key.step(r, dir) }
                    for (k in 0 until 4) { notes += N(l, b * barLen + k, 1.0, 62, Hand.LEFT); l = key.step(l, -dir) }
                }
                title = "Manos juntas en movimiento contrario"; tip = "Primero cada mano sola; luego juntas muy despacio, pensando en la mano que hace las notas largas." }
            Skill.ALTERACIONES -> { melody(Hand.RIGHT, 64, 64 + span, { rnd.pick(pool) }, 0.25, 2, 3, chromatic = 0.15 + d * 0.04); lhWhole()
                title = "Teclas negras en ${key.name}"; tip = "Antes de empezar, toca la escala de ${key.name} para que la mano sepa dónde están las teclas negras." }
            Skill.RITMO -> {
                val sync = listOf(doubleArrayOf(1.0, 0.5, 1.0, 0.5, 1.0), doubleArrayOf(-0.5, 0.5, 1.0, -1.0, 1.0), doubleArrayOf(0.5, 1.0, 0.5, 2.0), doubleArrayOf(1.0, -1.0, 1.0, 1.0))
                melody(Hand.RIGHT, 64, 64 + span, { rnd.pick(if (d <= 2) easy + listOf(doubleArrayOf(1.0, -1.0, 1.0, 1.0)) else sync) }, 0.2, 2, 2); lhQuarters()
                title = "Pulso firme y síncopas"; tip = "La izquierda marca el pulso como un reloj: no la dejes correr cuando la derecha va a contratiempo." }
            Skill.VELOCIDAD -> {
                // Un dibujo corto en progresión: subiendo de grado en grado
                val sub = if (d >= 3) 0.25 else 0.5
                val cell = listOf(0, 1, 2, 1, 0, 2, 1, 0).take((2.0 / sub).toInt().coerceAtMost(8))
                var root = (60..71).first { it.mod(12) == key.tonic }
                var t = 0.0
                for (b in 0 until bars) {
                    for (rep in 0 until (barLen / (cell.size * sub)).toInt()) { for (c in cell) { notes += N(key.step(root, c), t, sub, 68, Hand.RIGHT); t += sub } }
                    root = key.step(root, if (b < bars / 2) 1 else -1)
                }
                lhHalves()
                title = "Velocidad: dibujo en progresión"; tip = "Toca 4 veces seguidas sin fallos y sube el metrónomo; si fallas, vuelve al tempo anterior." }
        }
        val sc = Score("A medida: $title (${key.name})", notes.sortedWith(compareBy({ it.start }, { it.pitch })).map { it.toScore() },
            listOf(TempoChange(0.0, bpm)), 4, 4, keyFifths = key.fifths, minor = key.minor)
        return TailoredExercise(s, "$title · ${key.name}", why, tip, sc)
    }
}

/** Para guardar el perfil de fallos del alumno en el móvil. */
object WeaknessJson {
    private val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
    fun encode(p: WeaknessProfile): String = json.encodeToString(WeaknessProfile.serializer(), p)
    fun decode(s: String?): WeaknessProfile =
        s?.let { runCatching { json.decodeFromString(WeaknessProfile.serializer(), it) }.getOrNull() } ?: WeaknessProfile()
}
