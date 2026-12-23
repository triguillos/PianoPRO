package com.pianopro.core.audio

enum class Wave { SINE, SAW, SQUARE, PULSE_8BIT, TRIANGLE, NES_TRIANGLE, GB_WAVE, NOISE }

/** Receta de un sonido sintetizado. Tiempos en segundos, frecuencias en Hz. */
data class SynthPatch(
    val wave: Wave,
    val wave2: Wave? = null, val wave2Mix: Float = 0.5f, val wave2Ratio: Double = 1.0,
    val octave: Int = 0,
    val unison: Int = 1, val unisonCents: Float = 0f,
    val pulseWidth: Float = 0.5f, val pwmDepth: Float = 0f, val pwmHz: Float = 0f,
    val attack: Float = 0.005f, val decay: Float = 0.2f, val sustain: Float = 0.8f, val release: Float = 0.15f,
    val cutoff: Float = 0f, val resonance: Float = 0.7f, val keyTrack: Float = 0.5f, val envAmount: Float = 0f,
    val fAttack: Float = 0.005f, val fDecay: Float = 0.3f, val fSustain: Float = 0.5f, val fRelease: Float = 0.3f,
    val vibCents: Float = 0f, val vibHz: Float = 5.5f, val vibDelay: Float = 0.3f,
    val pitchEnvCents: Float = 0f, val pitchEnvTime: Float = 0.05f,
    val bits: Int = 0, val crushHz: Float = 0f,
    val arpeggio: Boolean = false, val arpMs: Float = 50f,
    val glideMs: Float = 0f,
    val gain: Float = 0.35f,
    /** Síntesis modal: si hay parciales, se usan en lugar de la forma de onda. */
    val partials: List<Partial>? = null,
    val malletNoise: Float = 0f,
)

/** Un parcial de la síntesis modal: múltiplo de la frecuencia, volumen y tiempo de caída (s). */
data class Partial(val ratio: Double, val amp: Float, val decay: Float, val velScaled: Boolean = false)

/**
 * Un instrumento del modo orquesta. Si tiene [file] suena con muestras (assets/orquesta/<file>.psf);
 * si no, con la receta [patch].
 */
data class InstrumentDef(
    val id: String,
    val name: String,
    val group: String,
    val description: String,
    val file: String? = null,
    val patch: SynthPatch? = null,
    val gain: Float = 1f,
    val transpose: Int = 0,
    val reverb: Float = 0.3f,
    val vibratoCents: Float = 0f, val vibratoHz: Float = 5.5f, val vibratoDelay: Float = 0.35f,
)

object InstrumentCatalog {
    /** Los más usados: los que se ven sin buscar. */
    val favourites: List<InstrumentDef> by lazy { listOf("cuerdas", "violin", "chelo", "pizzicato", "flauta", "clarinete", "saxo", "trompeta", "acordeon", "guitarra", "guitarra-acero",
        "arpa", "organo", "hammond", "clave", "rhodes", "celesta", "vibrafono", "coro", "warmpad", "handpan").map { id -> all.first { it.id == id } } }

    const val G_VIENTO = "Viento"
    const val G_CUERDA = "Cuerda"
    const val G_TECLADOS = "Teclados"
    const val G_PERCUSION = "Percusión afinada"
    const val G_MUNDO = "Instrumentos del mundo"
    const val G_RETRO = "Videojuegos retro"
    const val G_80 = "Sintetizadores y películas de los 80"
    const val G_EFECTOS = "Efectos"

    private fun s(id: String, name: String, group: String, desc: String, gain: Float = 1f, transpose: Int = 0, reverb: Float = 0.3f,
                  vib: Float = 0f, vibHz: Float = 5.5f, vibDelay: Float = 0.35f) =
        InstrumentDef(id, name, group, desc, file = id, gain = gain, transpose = transpose, reverb = reverb, vibratoCents = vib, vibratoHz = vibHz, vibratoDelay = vibDelay)

    private fun handpan(id: String, name: String, desc: String, partials: List<Partial>, mallet: Float, reverb: Float) =
        InstrumentDef(id, name, G_MUNDO, desc, patch = SynthPatch(Wave.SINE, attack = 0.002f, decay = 8f, sustain = 1f, release = 1.2f,
            partials = partials, malletNoise = mallet, gain = 0.42f), reverb = reverb)

    val all: List<InstrumentDef> = listOf(
        // ---- Viento (muestras de GeneralUser GS, S. Christian Collins)
        s("ocarina", "Ocarina", G_VIENTO, "Aire suave de barro. Suena una octava más aguda que la tecla.", 1.0f, 12, 0.45f, 7f, 5f, 0.45f),
        s("flauta-dulce", "Flauta dulce", G_VIENTO, "La del colegio, pero bien tocada. Una octava por encima.", 1.4f, 12, 0.35f, 5f, 5.2f, 0.5f),
        s("flauta", "Flauta travesera", G_VIENTO, "Flauta de orquesta, con vibrato.", 1.14f, 0, 0.4f, 8f, 5.3f, 0.4f),
        s("flauta-pan", "Flauta de pan", G_VIENTO, "Cañas andinas con mucho aire.", 1.23f, 0, 0.5f, 6f, 5f, 0.4f),
        s("silbato", "Silbato irlandés", G_VIENTO, "Tin whistle: muy agudo y alegre. Una octava por encima.", 1.57f, 12, 0.35f),
        s("shakuhachi", "Shakuhachi", G_VIENTO, "Flauta japonesa de bambú, con soplo.", 1.37f, 0, 0.55f),
        s("clarinete", "Clarinete", G_VIENTO, "Cálido y redondo.", 1.51f, 0, 0.35f, 4f),
        s("oboe", "Oboe", G_VIENTO, "Nasal y expresivo.", 1.19f, 0, 0.35f, 7f),
        s("saxo", "Saxo alto", G_VIENTO, "De jazz.", 1.49f, 0, 0.3f, 10f, 5.5f, 0.3f),
        s("trompeta", "Trompeta", G_VIENTO, "Brillante, de fanfarria.", 1.73f, 0, 0.35f, 6f),
        s("trompa", "Trompas", G_VIENTO, "Metal suave de banda sonora épica.", 2.71f, 0, 0.5f),
        s("tuba", "Tuba", G_VIENTO, "El bajo de la banda. Una octava por debajo.", 1.46f, -12, 0.3f),
        s("armonica", "Armónica", G_VIENTO, "De blues.", 1.78f, 0, 0.25f, 10f, 6f, 0.25f),
        s("acordeon", "Acordeón", G_VIENTO, "De verbena francesa.", 2.24f, 0, 0.3f),
        s("gaita", "Gaita", G_VIENTO, "Gaita con su zumbido.", 1.34f, 0, 0.35f),
        s("flautin", "Flautín", G_VIENTO, "Piccolo: la flauta más aguda de la orquesta. Una octava por encima.", 0.77f, 12, 0.4f, 6f),
        s("corno-ingles", "Corno inglés", G_VIENTO, "Primo grave y melancólico del oboe.", 1.38f, 0, 0.4f, 6f),
        s("fagot", "Fagot", G_VIENTO, "Madera grave, un poco cómica. Una octava por debajo.", 1.07f, -12, 0.35f, 5f),
        s("saxo-soprano", "Saxo soprano", G_VIENTO, "Agudo y meloso.", 1.59f, 0, 0.3f, 9f),
        s("saxo-tenor", "Saxo tenor", G_VIENTO, "El saxo del rock and roll. Una octava por debajo.", 2.41f, -12, 0.3f, 9f),
        s("saxo-baritono", "Saxo barítono", G_VIENTO, "Muy grave y rasposo. Una octava por debajo.", 1.91f, -12, 0.25f),
        s("trombon", "Trombón", G_VIENTO, "Metal grave de banda y de jazz. Una octava por debajo.", 1.62f, -12, 0.35f),
        s("trompeta-sordina", "Trompeta con sordina", G_VIENTO, "Trompeta apagada, de jazz de club.", 3.25f, 0, 0.3f),
        s("metales", "Sección de metales", G_VIENTO, "Trompetas, trombones y trompas a la vez.", 1.81f, 0, 0.4f),
        s("maderas", "Coro de maderas", G_VIENTO, "Flautas, oboes y clarinetes juntos.", 1.24f, 0, 0.45f),
        s("botella", "Soplar una botella", G_VIENTO, "El sonido de soplar por el cuello de una botella.", 1.43f, 0, 0.4f),
        s("silbido", "Silbido", G_VIENTO, "Alguien silbando la melodía. Una octava por encima.", 0.54f, 12, 0.35f, 10f),
        s("acordeon-italiano", "Acordeón italiano", G_VIENTO, "Con las lengüetas desafinadas, de verbena.", 2.00f, 0, 0.3f),
        s("bandoneon", "Bandoneón", G_VIENTO, "El del tango.", 1.49f, 0, 0.3f),
        // ---- Cuerda
        s("violin", "Violín", G_CUERDA, "Cuerda frotada con vibrato. Mejor en melodías por encima del Do central.", 1.6f, 0, 0.45f, 14f, 5.6f, 0.3f),
        s("viola", "Viola", G_CUERDA, "Hermana grave del violín.", 1.81f, 0, 0.45f, 12f, 5.4f, 0.3f),
        s("fiddle", "Violín folk", G_CUERDA, "Violín de música celta y country.", 1.13f, 0, 0.3f, 8f),
        s("chelo", "Violonchelo", G_CUERDA, "Grave y cantabile. Una octava por debajo.", 1.12f, -12, 0.45f, 12f, 5.2f, 0.3f),
        s("contrabajo", "Contrabajo", G_CUERDA, "El más grave de la orquesta. Dos octavas por debajo.", 1.46f, -24, 0.4f, 8f),
        s("cuerdas", "Orquesta de cuerda", G_CUERDA, "Sección de cuerdas lenta, para acordes.", 1.57f, 0, 0.55f),
        s("tremolo", "Cuerdas en trémolo", G_CUERDA, "Arco muy rápido, de escena de suspense.", 2.00f, 0, 0.55f),
        s("cuerdas-sint", "Cuerdas sintéticas", G_CUERDA, "Cuerdas de sintetizador de los 70.", 1.73f, 0, 0.5f),
        s("orquesta-completa", "Orquesta completa", G_CUERDA, "Cuerdas, maderas y metales a la vez.", 0.98f, 0, 0.55f),
        s("golpe-orquesta", "Golpe de orquesta", G_CUERDA, "¡Tachán! Toda la orquesta de golpe.", 1.29f, 0, 0.4f),
        s("pizzicato", "Pizzicato", G_CUERDA, "Cuerdas punteadas con el dedo.", 2.54f, 0, 0.4f),
        s("arpa", "Arpa", G_CUERDA, "Arpa de concierto.", 1.20f, 0, 0.5f),
        s("guitarra", "Guitarra española", G_CUERDA, "Cuerdas de nailon. Suena una octava más grave, como en la partitura de guitarra.", 2.0f, -12, 0.3f),
        s("guitarra-acero", "Guitarra acústica", G_CUERDA, "Cuerdas de acero, de cantautor. Una octava por debajo.", 3.17f, -12, 0.3f),
        s("guitarra-12", "Guitarra de 12 cuerdas", G_CUERDA, "Cuerdas dobles que brillan. Una octava por debajo.", 3.25f, -12, 0.3f),
        s("guitarra-jazz", "Guitarra de jazz", G_CUERDA, "Eléctrica suave. Una octava por debajo.", 1.48f, -12, 0.3f),
        s("guitarra-limpia", "Guitarra eléctrica limpia", G_CUERDA, "Sin distorsión, con brillo. Una octava por debajo.", 2.28f, -12, 0.3f),
        s("guitarra-apagada", "Guitarra apagada", G_CUERDA, "Cuerdas apagadas con la mano, de funk. Una octava por debajo.", 2.35f, -12, 0.2f),
        s("guitarra-overdrive", "Guitarra con overdrive", G_CUERDA, "Distorsión suave de rock clásico. Una octava por debajo.", 1.55f, -12, 0.2f),
        s("armonicos", "Armónicos de guitarra", G_CUERDA, "Notas de campanita rozando la cuerda.", 1.49f, 0, 0.4f),
        s("guitarra-elec", "Guitarra eléctrica", G_CUERDA, "Con distorsión, para riffs. Una octava por debajo.", 1.73f, -12, 0.2f),
        s("bajo-fretless", "Bajo eléctrico", G_CUERDA, "Bajo sin trastes. Dos octavas por debajo.", 0.88f, -24, 0.15f),
        s("contrabajo-jazz", "Contrabajo de jazz", G_CUERDA, "Pizzicato de contrabajo. Dos octavas por debajo.", 1.25f, -24, 0.2f),
        s("bajo-dedo", "Bajo eléctrico con dedos", G_CUERDA, "El bajo de toda la vida. Dos octavas por debajo.", 1.24f, -24, 0.15f),
        s("bajo-slap", "Bajo slap", G_CUERDA, "Bajo golpeado, de funk. Dos octavas por debajo.", 1.41f, -24, 0.15f),
        s("banjo", "Banjo", G_CUERDA, "Country.", 2.54f, 0, 0.25f),
        s("ukelele", "Ukelele", G_CUERDA, "Hawaiano.", 2.39f, 0, 0.25f),
        s("mandolina", "Mandolina", G_CUERDA, "Con trémolo napolitano.", 2.36f, 0, 0.3f),
        s("salterio", "Salterio", G_CUERDA, "Cuerdas golpeadas con macillos, como un dulcimer.", 2.71f, 0, 0.4f),
        // ---- Teclados
        s("organo", "Órgano de iglesia", G_TECLADOS, "Tubos y catedral.", 1.78f, 0, 0.7f),
        s("hammond", "Órgano Hammond", G_TECLADOS, "Órgano de rock y soul.", 1.53f, 0, 0.2f),
        s("organo-perc", "Órgano percusivo", G_TECLADOS, "Hammond con ataque de percusión.", 1.65f, 0, 0.2f),
        s("organo-rock", "Órgano de rock", G_TECLADOS, "Órgano saturado, de rock de los 70.", 1.49f, 0, 0.25f),
        s("armonio", "Armonio", G_TECLADOS, "Órgano de fuelle, de capilla pequeña.", 1.59f, 0, 0.4f),
        s("clave", "Clave", G_TECLADOS, "Clavecín barroco: perfecto para Bach.", 3.33f, 0, 0.3f),
        s("rhodes", "Piano eléctrico", G_TECLADOS, "El piano eléctrico de los 70.", 3.50f, 0, 0.3f),
        s("dx7", "Piano FM", G_TECLADOS, "El piano eléctrico de sintetizador de los 80.", 1.86f, 0, 0.35f),
        s("clavinet", "Clavinet", G_TECLADOS, "Funk.", 3.50f, 0, 0.2f),
        s("celesta", "Celesta", G_TECLADOS, "La del hada de azúcar.", 1.65f, 0, 0.5f),
        // ---- Percusión afinada
        s("cajamusica", "Caja de música", G_PERCUSION, "Como un joyero antiguo.", 1.39f, 12, 0.5f),
        s("vibrafono", "Vibráfono", G_PERCUSION, "Jazz suave.", 2.20f, 0, 0.4f),
        s("marimba", "Marimba", G_PERCUSION, "Láminas de madera.", 1.65f, 0, 0.35f),
        s("xilofono", "Xilófono", G_PERCUSION, "Seco y brillante.", 3.50f, 12, 0.3f),
        s("glockenspiel", "Carillón", G_PERCUSION, "Láminas metálicas muy agudas.", 3.50f, 12, 0.45f),
        s("campanas-tubulares", "Campanas tubulares", G_PERCUSION, "Las campanas de la orquesta.", 2.20f, 0, 0.6f),
        s("campanas-iglesia", "Campanas de iglesia", G_PERCUSION, "Campanario.", 2.00f, 0, 0.7f),
        s("campanilla", "Campanilla de hada", G_PERCUSION, "Tintineo mágico.", 2.36f, 0, 0.6f),
        s("timbales", "Timbales", G_PERCUSION, "Timbales de orquesta. Una octava por debajo.", 1.94f, -12, 0.5f),
        s("taiko", "Taiko", G_PERCUSION, "Gran tambor japonés.", 1.21f, -12, 0.5f),
        s("toms", "Toms", G_PERCUSION, "Tambores afinados de batería.", 1.90f, -12, 0.3f),
        s("agogo", "Agogó", G_PERCUSION, "Campanas de samba.", 2.58f, 0, 0.3f),
        s("caja-china", "Caja china", G_PERCUSION, "Golpe de madera.", 2.16f, 0, 0.3f),
        // ---- Instrumentos del mundo
        handpan("handpan", "Handpan", "Platillo de acero afinado, tocado con los dedos. Resuena largo.",
            listOf(Partial(1.0, 0.55f, 3.2f), Partial(1.004, 0.25f, 2.6f), Partial(2.0, 0.35f, 1.6f, true), Partial(3.0, 0.18f, 0.9f, true), Partial(4.05, 0.05f, 0.35f, true)), 0.05f, 0.6f),
        handpan("lenguas", "Tambor de lengüetas", "Tambor de acero con lengüetas: más puro y suave que el handpan.",
            listOf(Partial(1.0, 0.7f, 2.4f), Partial(2.76, 0.08f, 0.5f, true), Partial(5.4, 0.04f, 0.2f, true)), 0.03f, 0.55f),
        handpan("cuenco", "Cuenco tibetano", "Cuenco de metal que vibra mucho rato, de meditación.",
            listOf(Partial(1.0, 0.5f, 7f), Partial(1.006, 0.35f, 6f), Partial(2.71, 0.25f, 3.5f, true), Partial(2.725, 0.15f, 3f, true), Partial(5.15, 0.08f, 1.5f, true), Partial(8.1, 0.03f, 0.6f, true)), 0.02f, 0.7f),
        handpan("gamelan", "Gamelán", "Metalófono de Bali y Java, con su batido metálico.",
            listOf(Partial(1.0, 0.5f, 2.5f), Partial(1.012, 0.4f, 2.5f), Partial(2.76, 0.2f, 1.2f, true), Partial(5.4, 0.1f, 0.5f, true), Partial(8.93, 0.05f, 0.25f, true)), 0.06f, 0.5f),
        s("kalimba", "Kalimba", G_MUNDO, "Piano de pulgar africano.", 1.52f, 12, 0.45f),
        s("steeldrum", "Steel drum", G_MUNDO, "Bidón caribeño.", 2.03f, 0, 0.35f),
        s("sitar", "Sitar", G_MUNDO, "India, con su zumbido.", 2.10f, 0, 0.4f),
        s("koto", "Koto", G_MUNDO, "Cítara japonesa.", 2.62f, 0, 0.45f),
        s("shamisen", "Shamisen", G_MUNDO, "Laúd japonés de tres cuerdas.", 3.20f, 0, 0.35f),
        s("shenai", "Shehnai", G_MUNDO, "Oboe de la India.", 1.23f, 0, 0.4f, 10f),

        // ---- Sonidos sintetizados (sin muestras)
        InstrumentDef("8bits", "Consola de 8 bits", G_RETRO, "Onda cuadrada estrecha, como los plataformas de los 80.",
            patch = SynthPatch(Wave.PULSE_8BIT, pulseWidth = 0.25f, attack = 0.002f, decay = 0.1f, sustain = 0.7f, release = 0.05f, vibCents = 18f, vibHz = 6f, vibDelay = 0.35f, gain = 0.25f), reverb = 0.1f),
        InstrumentDef("gameboy", "Consola portátil", G_RETRO, "El canal de onda de 4 bits de las portátiles de pantalla verde.",
            patch = SynthPatch(Wave.GB_WAVE, attack = 0.002f, decay = 0.25f, sustain = 0.6f, release = 0.08f, bits = 4, crushHz = 16000f, vibCents = 12f, vibHz = 5.5f, gain = 0.5f), reverb = 0.08f),
        InstrumentDef("arpegios", "Arpegios de 8 bits", G_RETRO, "Pulsa un acorde y las notas se alternan muy rápido, como en los ordenadores de 8 bits.",
            patch = SynthPatch(Wave.SQUARE, pulseWidth = 0.35f, pwmDepth = 0.2f, pwmHz = 0.6f, attack = 0.002f, decay = 0.3f, sustain = 0.8f, release = 0.1f,
                cutoff = 3500f, resonance = 1.2f, keyTrack = 0.6f, arpeggio = true, arpMs = 45f, gain = 0.3f), reverb = 0.12f),
        InstrumentDef("triangulo", "Bajo de 8 bits", G_RETRO, "Triángulo escalonado de 4 bits, el bajo de las consolas de los 80.",
            patch = SynthPatch(Wave.NES_TRIANGLE, attack = 0.002f, decay = 0.2f, sustain = 0.9f, release = 0.04f, gain = 0.36f), reverb = 0.05f),
        InstrumentDef("supersaw", "Supersierra", G_80, "Siete sierras desafinadas, enorme. Para acordes de música electrónica.",
            patch = SynthPatch(Wave.SAW, unison = 7, unisonCents = 22f, attack = 0.01f, decay = 0.5f, sustain = 0.9f, release = 0.5f,
                cutoff = 5000f, resonance = 0.8f, keyTrack = 0.3f, gain = 0.3f), reverb = 0.5f),
        InstrumentDef("salto", "Moneda y salto", G_RETRO, "Cada nota sube de golpe, como el sonido de coger una moneda.",
            patch = SynthPatch(Wave.PULSE_8BIT, pulseWidth = 0.5f, attack = 0.001f, decay = 0.25f, sustain = 0.0f, release = 0.05f, pitchEnvCents = -1200f, pitchEnvTime = 0.03f, gain = 0.6f), reverb = 0.1f),
        s("laser", "Láser", G_RETRO, "Disparos de nave espacial.", 1.88f, 0, 0.2f),
        InstrumentDef("pad80", "Pad de sintetizador", G_80, "Colchón de sierras desafinadas que se abre poco a poco, de banda sonora ochentera.",
            patch = SynthPatch(Wave.SAW, unison = 5, unisonCents = 14f, attack = 0.6f, decay = 1.5f, sustain = 0.85f, release = 1.6f,
                cutoff = 700f, resonance = 0.9f, keyTrack = 0.4f, envAmount = 2.2f, fAttack = 1.4f, fDecay = 2.5f, fSustain = 0.6f, fRelease = 1.5f, gain = 0.45f), reverb = 0.7f),
        InstrumentDef("metales80", "Metales sintéticos", G_80, "Sierras con filtro que se abre y vibrato lento, como en las películas futuristas de los 80.",
            patch = SynthPatch(Wave.SAW, unison = 2, unisonCents = 9f, attack = 0.08f, decay = 0.8f, sustain = 0.8f, release = 0.9f,
                cutoff = 500f, resonance = 1.0f, keyTrack = 0.5f, envAmount = 2.8f, fAttack = 0.18f, fDecay = 0.9f, fSustain = 0.45f, fRelease = 0.8f,
                vibCents = 10f, vibHz = 4.5f, vibDelay = 0.5f, gain = 0.36f), reverb = 0.6f),
        InstrumentDef("synthlead", "Solista de sintetizador", G_80, "Sierra brillante con deslizamiento entre notas, para melodías.",
            patch = SynthPatch(Wave.SAW, wave2 = Wave.SQUARE, wave2Mix = 0.5f, wave2Ratio = 1.003, attack = 0.005f, decay = 0.4f, sustain = 0.8f, release = 0.2f,
                cutoff = 1800f, resonance = 2.0f, keyTrack = 0.7f, envAmount = 1.5f, fDecay = 0.35f, fSustain = 0.4f, glideMs = 60f, vibCents = 15f, vibHz = 5.5f, vibDelay = 0.4f, gain = 0.36f), reverb = 0.35f),
        InstrumentDef("bajo80", "Bajo de sintetizador", G_80, "Bajo de sierra con filtro que muerde. Una octava por debajo.",
            patch = SynthPatch(Wave.SAW, wave2 = Wave.SQUARE, wave2Mix = 0.6f, wave2Ratio = 0.5, attack = 0.002f, decay = 0.3f, sustain = 0.7f, release = 0.08f,
                cutoff = 300f, resonance = 2.5f, keyTrack = 0.5f, envAmount = 3f, fDecay = 0.18f, fSustain = 0.2f, gain = 0.24f), transpose = -12, reverb = 0.08f),
        InstrumentDef("bajo-acido", "Bajo ácido", G_80, "Sierra con filtro muy resonante que chilla, como en el acid house. Una octava por debajo.",
            patch = SynthPatch(Wave.SAW, attack = 0.002f, decay = 0.25f, sustain = 0.6f, release = 0.06f,
                cutoff = 350f, resonance = 7f, keyTrack = 0.6f, envAmount = 3.5f, fDecay = 0.2f, fSustain = 0.1f, gain = 0.22f), transpose = -12, reverb = 0.1f),
        s("fantasia", "Fantasía", G_80, "Campanitas mágicas sobre un colchón suave.", 1.21f, 0, 0.6f),
        s("crystal", "Cristal", G_80, "Notas de cristal que brillan.", 1.81f, 0, 0.6f),
        s("startheme", "Tema espacial", G_80, "Pad de ciencia ficción.", 0.77f, 0, 0.6f),
        InstrumentDef("theremin", "Theremín", G_80, "Sonido de platillo volante: una sola nota que se desliza a la siguiente con vibrato.",
            patch = SynthPatch(Wave.SINE, wave2 = Wave.TRIANGLE, wave2Mix = 0.15f, attack = 0.12f, decay = 0.5f, sustain = 1f, release = 0.4f, glideMs = 140f, vibCents = 30f, vibHz = 6f, vibDelay = 0.15f, gain = 0.34f), reverb = 0.6f),
        InstrumentDef("copas", "Copas de cristal", G_80, "Como frotar el borde de una copa con el dedo mojado.",
            patch = SynthPatch(Wave.SINE, wave2 = Wave.SINE, wave2Mix = 0.08f, wave2Ratio = 2.0, attack = 0.35f, decay = 1f, sustain = 0.9f, release = 1.2f, vibCents = 4f, vibHz = 4f, vibDelay = 0.2f, gain = 0.4f), reverb = 0.7f),
        s("synthbrass", "Metales de sintetizador", G_80, "Metales de sintetizador analógico.", 1.55f, 0, 0.4f),
        s("polysynth", "Polisintetizador", G_80, "Acordes de sintetizador polifónico.", 2.03f, 0, 0.4f),
        s("sierras", "Pila de sierras", G_80, "Sierras brillantes apiladas.", 2.24f, 0, 0.4f),
        s("stab", "Golpe de sierra", G_80, "Acorde corto de house.", 2.91f, 0, 0.3f),
        s("quintas", "Sierra en quintas", G_80, "Cada tecla suena con su quinta, muy épico.", 1.65f, 0, 0.35f),
        s("bajo-lead", "Bajo y solista", G_80, "Sierra gorda para melodías graves.", 0.70f, 0, 0.25f),
        s("caliope", "Calíope", G_80, "Órgano de vapor de feria.", 0.75f, 0, 0.35f),
        s("chiffer", "Solista con soplo", G_80, "Sintetizador con ataque de aire.", 1.38f, 0, 0.35f),
        s("charang", "Charang", G_80, "Solista de sintetizador con distorsión.", 1.88f, 0, 0.3f),
        s("solovox", "Voz solista sintética", G_80, "Voz de sintetizador.", 0.98f, 0, 0.4f),
        s("doctor", "Solista del doctor", G_80, "Solista de sintetizador de serie de ciencia ficción.", 2.45f, 0, 0.4f),
        s("bajosint1", "Bajo sintetizado 1", G_80, "Bajo analógico. Una octava por debajo.", 1.07f, -12, 0.1f),
        s("bajosint2", "Bajo sintetizado 2", G_80, "Bajo con filtro. Una octava por debajo.", 2.41f, -12, 0.1f),
        s("bajo-sierra", "Bajo de sierra", G_80, "Bajo de sierra agresivo. Una octava por debajo.", 1.82f, -12, 0.1f),
        s("warmpad", "Pad cálido", G_80, "Colchón suave y cálido.", 1.97f, 0, 0.6f),
        s("halo", "Pad de halo", G_80, "Coro celestial de sintetizador.", 1.31f, 0, 0.65f),
        s("barrido", "Pad con barrido", G_80, "El filtro va y viene.", 2.55f, 0, 0.6f),
        s("metalpad", "Pad metálico", G_80, "Colchón con brillo metálico.", 1.60f, 0, 0.6f),
        s("cristal-frotado", "Cristal frotado", G_80, "Pad de cristal con arco.", 2.41f, 0, 0.6f),
        s("vozespacial", "Voz espacial", G_80, "Coro de otro planeta.", 1.35f, 0, 0.65f),
        s("vozsint", "Coro sintético", G_80, "Coro de sintetizador.", 1.91f, 0, 0.6f),
        s("viento-solar", "Viento solar", G_80, "Pad que respira.", 3.10f, 0, 0.65f),
        s("vision-nocturna", "Visión nocturna", G_80, "Pad oscuro de película.", 3.33f, 0, 0.6f),
        s("misterio", "Misterio", G_80, "Pad inquietante.", 1.33f, 0, 0.6f),
        s("lluvia-hielo", "Lluvia de hielo", G_80, "Gotas de cristal sobre un colchón.", 1.40f, 0, 0.6f),
        s("bandasonora", "Banda sonora", G_80, "Pad de película épica.", 1.16f, 0, 0.6f),
        s("atmosfera", "Atmósfera", G_80, "Colchón con guitarra lejana.", 1.02f, 0, 0.6f),
        s("brillo", "Brillo", G_80, "Pad muy brillante.", 1.25f, 0, 0.6f),
        s("duende", "Duende", G_80, "Sonido raro de cueva encantada.", 1.60f, 0, 0.6f),
        s("gotas-eco", "Gotas con eco", G_80, "Gotas que rebotan.", 1.23f, 0, 0.6f),
        s("campanillas-sint", "Campanillas sintéticas", G_80, "Campanitas de sintetizador.", 1.60f, 0, 0.6f),
        s("coro", "Coro", G_80, "Coro de concierto cantando «aah».", 1.86f, 0, 0.6f),
        s("voces", "Voces «uuh»", G_80, "Coro cantando con la boca cerrada.", 1.29f, 0, 0.55f),
        // ---- Efectos (cada tecla cambia el tono del efecto)
        s("pajaros", "Pájaros", G_EFECTOS, "Pajaritos cantando.", 2.60f, 0, 0.3f),
        s("olas", "Olas del mar", G_EFECTOS, "Mantén las teclas pulsadas.", 2.95f, 0, 0.3f),
        s("helicoptero", "Helicóptero", G_EFECTOS, "Mantén las teclas pulsadas.", 3.50f, 0, 0.2f),
        s("aplausos", "Aplausos", G_EFECTOS, "Para el final de tu actuación.", 3.50f, 0, 0.3f),
    )

    fun byId(id: String?): InstrumentDef? = all.firstOrNull { it.id == id }
}
