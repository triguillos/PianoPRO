package com.pianopro.core.game

import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** El juego «Zinno Kong»: reglas, pantallas, música que encaja y dibujos. */
class ZinnoKongTest {
    /** Juega solo: toca cada acorde [late] del camino (0 a 1) y falla los de [miss]. */
    private fun play(run: ZinnoRun, miss: Set<Int> = emptySet(), late: Double = 0.5, step: Double = 0.03, look: (ZinnoRun) -> Unit = {}): List<Pair<GameCue, Double>> {
        val cues = ArrayList<Pair<GameCue, Double>>(); var b = 0.0; var done = -1
        while (!run.over && b < 400) {
            b += step; run.update(b)
            val n = run.now
            if (n != null && n.index != done && n.index !in miss && b >= n.from + run.beatsPerChord * late) {
                done = n.index
                val keys = n.chord.fingering(n.octave, run.hands).keys; keys.forEach { run.keyDown(it, b) }; keys.forEach { run.keyUp(it, b) }
            }
            cues += run.takeCues(); look(run)
        }
        return cues
    }
    private val base = ZinnoLevels.of(); private val octaves = ZinnoLevels.of(ZinnoExtras(octaves = true)); private val slash = ZinnoLevels.of(ZinnoExtras(inversions = true)); private val full = ZinnoLevels.of(ZinnoExtras(true, true))
    private fun level(n: Int) = base.level(n)!!

    @Test fun lasPantallasSubenComoSePidio() {
        for (w in base.all.chunked(3) + full.all.chunked(3)) {
            assertEquals(GameSpeed.entries, w.map { it.speed }, "Lenta, media y rápida")
            assertTrue(w[0].secondsPerChord > w[1].secondsPerChord && w[1].secondsPerChord > w[2].secondsPerChord)
            assertTrue(w[0].fresh.isNotEmpty() && w[1].fresh.isEmpty() && w[2].fresh.isEmpty(), "El acorde nuevo se enseña antes de la lenta")
            for (f in w[0].fresh) assertTrue(w.all { l -> f.symbol in l.pool.map { it.symbol } }, "$f se enseña y no sale")
        }
        assertEquals(listOf(1, 2, 3), listOf(1, 4, 7).map { level(it).pool.size })
        // Nada sale sin haberse enseñado
        val known = HashSet<String>()
        for (set in listOf(base, full)) { known.clear(); for (l in set.all) { known += l.fresh.map { it.symbol }; for (c in l.pool) assertTrue(c.symbol in known, "Pantalla ${l.number}: $c no se ha enseñado") } }
    }

    @Test fun elOrdenCambiaEnCadaPartida() {
        for (l in (base.all + full.all)) {
            val runs = List(40) { l.order(Random(it)).map { c -> c.symbol } }
            for (o in runs) {
                assertEquals(l.length, o.size); assertEquals(l.pool[0].symbol, o[0]); assertEquals(l.pool.map { it.symbol }.toSet(), o.toSet())
                if (l.pool.size > 1) assertTrue(o.windowed(3).none { it.toSet().size == 1 }, "Tres seguidos en la ${l.number}: $o")
            }
            if (l.pool.size > 1) {
                assertTrue(runs.toSet().size > 10, "Pantalla ${l.number}: casi siempre igual")
                val per = l.pool.associate { c -> c.symbol to runs.sumOf { o -> o.count { it == c.symbol } } }
                for (s in l.star) for (c in l.pool - l.star.toSet() - l.pool[0]) assertTrue(per.getValue(s.symbol) > per.getValue(c.symbol), "$s debería salir más que $c en la ${l.number}")
            }
        }
    }

    @Test fun losAcordes() {
        assertEquals(setOf(5, 9, 0), GameChord.of("F").notes); assertEquals("Fa mayor", GameChord.of("F").name)
        assertEquals(listOf("Si♭", "Re", "Fa"), GameChord.of("Bb").noteNames); assertEquals(listOf("La", "Do♯", "Mi"), GameChord.of("A").noteNames)
        assertEquals("La menor séptima", GameChord.of("Am7").name); assertEquals(listOf(1, 2, 3, 5), GameChord.of("G7").fingersRight)
        for (l in (base.all + full.all)) for (c in l.pool) assertTrue(c.keys.first() >= 55 && c.keys.last() <= 77, "$c cae fuera del centro del teclado")
    }

    @Test fun lasOctavasCabenEnElTecladoDeLaPantalla() {
        // Las mismas teclas que gameKeys en la app: de Do3 a Sol6, y desde Do2 a dos manos
        for (l in octaves.all + full.all) for (c in l.pool) for (o in l.octaves) for (h in GameHands.entries)
            assertTrue(c.fingering(o, h).keys.all { it in (if (h == GameHands.DOS) 36 else 48)..91 }, "$c en la octava $o ($h) se sale del teclado")
    }

    @Test fun oyeElAcordeEnCualquierPosicion() {
        val c = GameChord.of("C"); val ear = ChordEar()
        fun chord(vararg p: Int): Boolean { ear.clear(); p.forEach { ear.down(it, 1.0) }; return ear.plays(c, 0.5) }
        assertTrue(chord(60, 64, 67)); assertTrue(chord(64, 67, 72), "Invertido"); assertTrue(chord(36, 60, 64, 67), "Con el bajo en la izquierda")
        assertFalse(chord(60, 64)); assertFalse(chord(60, 64, 67, 69), "Con una nota de más"); assertFalse(chord(60, 63, 67))
        ear.clear(); listOf(60, 64, 67).forEach { ear.down(it, 0.0) }
        assertFalse(ear.plays(c, 0.5), "Dejarlo apretado no vale para el siguiente")
        ear.clear(); listOf(60, 64, 65, 67).forEach { ear.down(it, 1.0) }; assertFalse(ear.plays(c, 0.5)); ear.up(65); assertTrue(ear.plays(c, 0.5), "Al soltar la que sobraba")
    }

    @Test fun tocarBienSalvaAZinna() {
        for (l in (base.all + full.all)) for (late in listOf(0.02, 0.5, 0.97)) for (h in GameHands.entries) {
            val r = ZinnoRun(l, hands = h); val cues = play(r, late = late)
            assertEquals(ZinnoRun.State.GANADA, r.state, "Pantalla ${l.number}"); assertEquals(3, r.stars)
            assertEquals(l.length, cues.count { it.first == GameCue.SALTO })
            assertEquals(ZinnoPath.LENGTH, r.hathorAt(), 0.01)
        }
    }

    @Test fun elSaltoCaeEnElPulsoYPronto() {
        for (late in listOf(0.03, 0.31, 0.62, 0.9)) {
            val r = ZinnoRun(level(10)); play(r, late = late)
            for (t in r.throws) { assertEquals(0.0, abs(t.meet - Math.round(t.meet)), 1e-6, "Salta a contrapié"); assertTrue(t.meet - t.solved!! < 1.45 && t.meet <= t.until) }
        }
    }

    @Test fun fallarQuitaHuesosSinCastigar() {
        val one = ZinnoRun(level(4)); play(one, miss = setOf(2)); val failed = one.throws[2].chord.symbol
        assertEquals(ZinnoRun.State.GANADA, one.state); assertEquals(2, one.stars); assertEquals(3, one.bones, "Cuatro seguidos devuelven el hueso"); assertEquals(setOf(failed), one.missed)
        val all = ZinnoRun(level(4)); val cues = play(all, miss = (0..99).toSet())
        assertEquals(ZinnoRun.State.PERDIDA, all.state); assertEquals(3, all.hits); assertEquals(0, all.stars)
        assertEquals(listOf(GameCue.GOLPE, GameCue.GOLPE, GameCue.DERROTA), cues.map { it.first })
    }

    @Test fun aDosManosHaceFaltaElBajo() {
        val c = GameChord.of("F"); val ear = ChordEar()
        fun say(hands: GameHands, vararg p: Int): ChordEar.Verdict { ear.clear(); p.forEach { ear.down(it, 1.0) }; return ear.judge(c, 0.0, null, hands) }
        assertEquals(ChordEar.Verdict.FALTA_BAJO, say(GameHands.DOS, 65, 69, 72)); assertEquals(ChordEar.Verdict.BIEN, say(GameHands.DOS, 41, 65, 69, 72))
        assertEquals(ChordEar.Verdict.BIEN, say(GameHands.DOS, 41, 60, 65, 69), "Con la derecha invertida"); assertEquals(ChordEar.Verdict.FALTA_BAJO, say(GameHands.DOS, 45, 65, 69, 72), "El bajo es la nota del acorde")
        assertEquals(ChordEar.Verdict.BIEN, say(GameHands.UNA, 41, 65, 69, 72)); assertEquals(mapOf(65 to 1, 69 to 3, 72 to 5, 41 to 5), c.fingering(4, GameHands.DOS))
    }

    @Test fun lasOctavasLleganPocoAPoco() {
        assertTrue(base.all.all { it.octaves.isEmpty() }); assertTrue((1..10).all { octaves.level(it)!!.octaves.isEmpty() })
        assertEquals(listOf(4, 5), octaves.level(11)!!.octaves); assertEquals(listOf(3, 4, 5), octaves.level(20)!!.octaves); assertEquals(listOf(11, 20), octaves.all.filter { it.newOctave }.map { it.number })
        val c = GameChord.of("A"); val ear = ChordEar()
        fun at(o: Int, vararg p: Int): ChordEar.Verdict { ear.clear(); p.forEach { ear.down(it, 1.0) }; return ear.judge(c, 0.0, o) }
        assertEquals(ChordEar.Verdict.BIEN, at(4, 69, 73, 76)); assertEquals(ChordEar.Verdict.BIEN, at(4, 61, 64, 69), "Invertido, dentro de la octava 4"); assertEquals(ChordEar.Verdict.OTRA_OCTAVA, at(4, 57, 61, 64))
        assertEquals(ChordEar.Verdict.BIEN, at(4, 45, 69, 73, 76), "El bajo no cuenta para la octava")
        for (l in full.all) for (x in l.pool) for (o in l.octaves) for (h in GameHands.entries) { ear.clear(); x.fingering(o, h).keys.forEach { ear.down(it, 1.0) }; assertTrue(ear.plays(x, 0.0, o, h), "$x en la octava $o") }
        assertEquals(4, ZinnoRun(octaves.level(20)!!).throws[0].octave)
    }

    @Test fun lasInversionesLleganDeUnaEnUna() {
        assertTrue((base.all + octaves.all).all { l -> l.pool.all { it.inversion == 0 } })
        val news = full.all.flatMap { l -> l.fresh.filter { it.inversion > 0 }.map { l to it } }
        assertEquals(listOf("C/E", "G/B", "C/G", "F/C", "D/F#", "Am/C"), news.map { it.second.symbol }); assertEquals(listOf(13, 16, 22, 25, 37, 43), news.map { it.first.number })
        val both = full.all.filter { l -> l.octaves.isNotEmpty() && l.pool.any { it.inversion > 0 } }; assertEquals(listOf(39, 45), both.map { it.number })
        assertTrue(full.all.none { l -> l.newOctave && l.pool.any { it.inversion > 0 } }, "Las dos novedades, nunca a la vez")
        for ((l, c) in news) { assertEquals(1, l.fresh.size); assertTrue(full.all.take(l.number - 1).any { p -> p.fresh.any { it.symbol == c.plain.symbol } }, "$c antes que ${c.plain}") }
    }

    @Test fun activarloYQuitarloNoTocaLasEstrellas() {
        assertEquals((1..39).toList(), base.all.map { it.id }, "Las de la 0.50.0"); assertEquals(base.all.map { it.id }, octaves.all.map { it.id })
        assertEquals(57, slash.count); assertEquals(57, slash.all.map { it.id }.toSet().size); assertEquals((1..57).toList(), slash.all.map { it.number })
        for (l in base.all) { val same = slash.all.first { it.id == l.id }; assertEquals(l.pool.map { it.symbol }, same.pool.map { it.symbol }); assertEquals(l.bpm, same.bpm) }
        val stars = (1..15).associateWith { 3 }
        assertEquals(16, base.next(stars)); assertEquals(13, slash.next(stars), "Al activarlas se va a la primera"); assertEquals(16, base.next(stars + (101 to 2)))
        assertEquals(1, base.next(emptyMap())); assertEquals(3, base.next(mapOf(1 to 3, 2 to 1, 5 to 2))); assertEquals(39, base.next((1..39).associateWith { 1 }))
    }

    @Test fun enUnaInversionMandaElBajo() {
        val c = GameChord.of("C/E"); val ear = ChordEar()
        fun say(x: GameChord, hands: GameHands, vararg p: Int): ChordEar.Verdict { ear.clear(); p.forEach { ear.down(it, 1.0) }; return ear.judge(x, 0.0, null, hands) }
        assertEquals(listOf("Mi", "Sol", "Do"), c.noteNames); assertEquals(listOf(1, 2, 5), c.fingersRight); assertEquals("Do mayor", c.name)
        assertEquals(listOf(59, 62, 67), GameChord.of("G/B").keys); assertEquals(listOf(60, 65, 69), GameChord.of("F/C").keys); assertEquals("Fa♯", GameChord.of("D/F#").bassName)
        assertEquals(ChordEar.Verdict.BIEN, say(c, GameHands.UNA, 64, 67, 72)); assertEquals(ChordEar.Verdict.OTRO_BAJO, say(c, GameHands.UNA, 60, 64, 67)); assertEquals(ChordEar.Verdict.OTRO_BAJO, say(c, GameHands.UNA, 67, 72, 76))
        assertEquals(ChordEar.Verdict.BIEN, say(c, GameHands.DOS, 40, 60, 64, 67)); assertEquals(ChordEar.Verdict.FALTA_BAJO, say(c, GameHands.DOS, 36, 60, 64, 67))
        assertEquals(ChordEar.Verdict.BIEN, say(GameChord.of("C"), GameHands.UNA, 64, 67, 72), "Sin barra vale cualquier posición")
        assertEquals(mapOf(60 to 1, 64 to 3, 67 to 5, 40 to 5), c.fingering(4, GameHands.DOS))
    }

    @Test fun tocarOtroAcordeNoCuestaUnHueso() {
        val r = ZinnoRun(level(4)); r.update(5.0)
        listOf(62, 65, 69).forEach { r.keyDown(it, 5.0) }
        assertEquals(5.0, r.wrongAt); assertEquals(3, r.bones)
        listOf(62, 65, 69).forEach { r.keyUp(it, 5.5) }; listOf(60, 64, 67).forEach { r.keyDown(it, 6.0) }
        assertTrue(r.now!!.solved != null)
    }

    @Test fun unPeloTardeTodaviaVale() {
        val r = ZinnoRun(level(4)); val t = r.throws[0]
        r.update(t.until + 0.2); listOf(60, 64, 67).forEach { r.keyDown(it, t.until + 0.2) }
        assertTrue(t.solved != null); assertEquals(3, r.bones)
        r.update(t.until + 1); assertEquals(0, r.hits)
    }

    @Test fun lasTeclasSeEnseñanAlPrincipioYTrasUnFallo() {
        val hints = HashMap<Int, Boolean>(); val r5 = ZinnoRun(level(5))
        play(r5, miss = setOf(1)) { r -> r.now?.let { if (r.beat > it.from + 0.5) hints.putIfAbsent(it.index, r.hint) } }
        val order = r5.throws.map { it.chord.symbol }; val again = (2 until order.size).first { order[it] == order[1] }
        assertEquals(false, hints[0]); assertEquals(true, hints[again], "${order[1]} falló: la siguiente vez se ven sus teclas")
        assertTrue((0 until order.size).none { it != again && hints[it] == true }, "Solo ese, y solo hasta que sale")
        val fresh = HashMap<Int, Boolean>(); play(ZinnoRun(level(1))) { r -> r.now?.let { fresh.putIfAbsent(it.index, r.hint) } }
        assertEquals(listOf(true, true, false), (0..2).map { fresh[it] })
    }

    /** Lo que pidió Javier: que los sonidos del juego y los acordes que hay que tocar encajen. */
    @Test fun laMusicaEncajaConElAcordeQueSePide() {
        for (l in (base.all + full.all)) {
            val r = ZinnoRun(l); val m = ZinnoMusic(r)
            val key = listOf(0, 2, 4, 5, 7, 9, 11).map { (it + l.key) % 12 }.toSet()
            for (t in r.throws) assertEquals(t.chord.symbol, m.chordAt(t.from).symbol)
            for (n in m.notes) {
                if (n.part == GameNote.Part.BATERIA) continue
                val c = m.chordAt(n.beat); val strong = n.beat % 1.0 < 1e-6
                if (n.part != GameNote.Part.MELODIA || strong) assertTrue(n.pitch % 12 in c.notes, "Pantalla ${l.number}, pulso ${n.beat}: ${n.pitch} no es de $c (${n.part})")
                else assertTrue(n.pitch % 12 in c.notes || n.pitch % 12 in key, "Pantalla ${l.number}: ${n.pitch} fuera de la tonalidad")
                // Nada se queda sonando encima del acorde siguiente
                assertTrue(m.chordAt(n.beat + n.beats - 0.01).symbol == c.symbol, "Pantalla ${l.number}: una nota de $c pisa el acorde siguiente en ${n.beat}")
            }
            for (q in GameCue.entries) for (t in r.throws) for (n in m.cue(q, t.from + 1)) if (n.part != GameNote.Part.BATERIA && q != GameCue.VICTORIA) assertTrue(n.pitch % 12 in t.chord.notes, "$q desentona con ${t.chord}")
        }
    }

    @Test fun losEfectosDeUnaPartidaDeVerdadTambienEncajan() {
        for (l in (base.all + full.all)) { val r = ZinnoRun(l); val m = ZinnoMusic(r)
            for ((q, at) in play(r, miss = setOf(1), late = 0.7)) for (n in m.cue(q, at)) if (n.part != GameNote.Part.BATERIA) assertTrue(n.pitch % 12 in m.chordAt(n.beat).notes, "Pantalla ${l.number}: $q en $at") }
    }

    @Test fun elSonidoSaleALaHoraYSinSaturar() {
        val rate = 48000; val chip = ChipSynth(rate); val l = FloatArray(rate); val r = FloatArray(rate); val block = 256
        val a = FloatArray(block); val b = FloatArray(block); var now = 1_000_000_000L
        chip.play(GameNote.Part.MELODIA, 72, 0.75f, now + 500_000_000, 200_000_000)
        for (k in 0 until rate / block) { a.fill(0f); b.fill(0f); chip.render(a, b, block, now); a.copyInto(l, k * block); b.copyInto(r, k * block); now += block * 1_000_000_000L / rate }
        val first = l.indexOfFirst { abs(it) > 0.001f }
        assertTrue(abs(first - rate / 2) < 100, "Empieza en la muestra $first")
        assertTrue(l.all { it.isFinite() && abs(it) < 0.5f }); assertFalse(chip.active, "Debe callarse sola")
        fun rms(from: Int) = sqrt(l.copyOfRange(from, from + 2000).sumOf { it.toDouble() * it } / 2000)
        assertTrue(rms(rate / 2 + 1000) > 0.02 && rms(rate * 9 / 10) < 0.001)
    }

    /** Al salir de un juego no queda nada por sonar: si no, se abriría otra salida de audio, muda, hacia el piano. */
    @Test fun alCallarseNoQuedaNadaPorSonar() {
        val chip = ChipSynth(48000); val a = FloatArray(256); val b = FloatArray(256); val now = 1_000_000_000L
        assertFalse(chip.pending)
        chip.play(GameNote.Part.EFECTO, 60, 0.5f, now, 6_000_000_000); assertTrue(chip.pending)
        chip.render(a, b, 256, now); assertTrue(chip.pending, "Está sonando")
        chip.clear(); assertFalse(chip.pending, "Recién callado")
        chip.render(a, b, 256, now + 5_333_333); assertFalse(chip.pending, "Apagándose")
        chip.clear(); chip.play(GameNote.Part.EFECTO, 60, 0.5f, now, 1_000_000); assertTrue(chip.pending, "Lo que se pide después sí suena")
    }

    @Test fun lasEstrellasSeGuardanYSeSigueDondeSeIba() {
        assertEquals(mapOf(1 to 3, 2 to 1), GameStars.parse("1=3;2=1;x;4=")); assertEquals("1=3;2=1", GameStars.write(mapOf(2 to 1, 1 to 3)))
    }

    @Test fun todoSeDibujaDentroYSeEntiende() {
        for (s in listOf(ZinnoScene.BUILDING, ZinnoScene.BLOCK) + (base.all + full.all).flatMap { l -> l.pool.flatMap { listOf(it.symbol, it.name.uppercase()) } })
            for (ch in s) assertTrue(PixelFont.has(ch) || PixelFont.has(ch.uppercaseChar()), "«$s»: falta dibujar la letra $ch")
        // El nombre completo del acorde cabe en el cartel
        for (l in (base.all + full.all)) for (c in l.pool) assertTrue(PixelCanvas.textWidth(c.name.uppercase()) <= 96, "«${c.name}» no cabe")
        for (l in full.all) for (c in l.pool) for (o in l.octaves + null) ZinnoScene.where(c, o)?.let { w ->
            assertTrue(PixelCanvas.textWidth(w) <= 98, "«$w» no cabe"); for (ch in w) assertTrue(PixelFont.has(ch), "«$w»: falta dibujar la letra $ch") }
        for (n in listOf(1, 39)) { val r = ZinnoRun(level(n)); val scene = ZinnoScene(r); var frames = 0
            play(r, miss = setOf(3), step = 0.21) { val c = scene.draw(); frames++; assertTrue(c.pixels.all { it ushr 24 == 255 }, "Queda un hueco sin pintar") }
            assertTrue(frames > 100) }
    }
}
