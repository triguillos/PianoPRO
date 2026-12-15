package com.pianopro.core.curriculum

import com.pianopro.core.notation.Arrangement
import com.pianopro.core.notation.SongBook
import com.pianopro.core.technique.TechniqueHands
import com.pianopro.core.technique.TechniqueSpec
import com.pianopro.core.technique.TechniqueType

/**
 * Un método de enseñanza: un recorrido desde cero, más sencillo que el programa de conservatorio,
 * dividido en lecciones. Cada lección es un [Step] (con [Step.courseId] = id del método), así que el progreso,
 * las pantallas de elección y la evaluación funcionan igual que en el programa.
 */
data class TeachingMethod(
    val id: String,
    val title: String,
    val subtitle: String,
    val description: String,
    /** Para quién es y qué se aprende, en una línea. */
    val forWhom: String,
    /** De dónde sale el material (todo de dominio público o propio). */
    val sources: String,
    val lessons: List<Step>,
)

/**
 * Métodos de enseñanza de la pestaña «Métodos». Para añadir uno nuevo: crea una función que devuelva un
 * [TeachingMethod] (con un id que empiece por "met-") y añádelo a [methods]. Todo el material tiene que ser
 * de dominio público, CC0 o generado por la app, y anotarse en assets/repertorio/CREDITOS.txt.
 */
object MethodsData {

    // ------------------------------------------------------------------ utilidades
    private class Builder(val methodId: String) {
        val lessons = mutableListOf<Step>()
        fun lesson(title: String, description: String, vararg items: (Int, Int) -> Item) {
            val n = lessons.size + 1
            lessons += Step(methodId, n, title, description, items.mapIndexed { i, f -> f(n, i + 1) })
        }
        /** Hueco en el que el alumno elige [required] de las [options]. */
        fun choose(kind: ItemKind, title: String, options: List<Piece>, required: Int = 1, note: String? = null): (Int, Int) -> Item = { l, i ->
            Item("$methodId-p$l-o$i", kind, if (options.size > required) "$title (elige $required de ${options.size})" else title, options, minOf(required, options.size), note = note)
        }
        fun tecnica(type: TechniqueType, key: String, hands: TechniqueHands, tempo: Double): (Int, Int) -> Item = { l, i ->
            val spec = TechniqueSpec(type, key, hands, 1, 1.0, tempo)
            val id = "$methodId-p$l-t$i"
            Item(id, ItemKind.TECNICA, spec.title, listOf(Piece("tec-$id", spec.title, "Ejercicio técnico", PieceSource.Tecnica(spec))))
        }
    }

    private fun method(id: String, title: String, subtitle: String, description: String, forWhom: String, sources: String, body: Builder.() -> Unit) =
        TeachingMethod(id, title, subtitle, description, forWhom, sources, Builder(id).apply(body).lessons.toList())

    private fun cancion(songId: String, arr: Arrangement, tempo: Double? = null): Piece {
        val s = SongBook.song(songId)
        return Piece("can-$songId-${arr.sufijo}", s.title, s.origin, PieceSource.Cancion(songId, arr), tempo, arr.descripcion)
    }

    /** Pieza del repertorio incluido (PDMX); si el tempo cambia respecto al original, el id lleva sufijo para no confundirlas. */
    private fun rep(file: String, title: String, composer: String, imslp: String, tempo: Double, note: String? = null) =
        CurriculumData.rep(file, title, composer, imslp, tempo, note)

    // ------------------------------------------------------------------ 1. Canciones
    private val canciones = method(
        "met-canciones", "Piano fácil con canciones",
        "Canciones conocidas desde el primer día",
        "Sin exámenes ni teoría: empiezas tocando melodías que conoces con una mano, luego con la otra, y poco a poco " +
            "les añades un acompañamiento cada vez más completo. Los arreglos los genera PianoPRO.",
        "Para quien quiere tocar canciones sin complicarse.",
        "Melodías tradicionales de dominio público. Arreglos propios de PianoPRO y transcripciones libres (PDMX, CC0 / dominio público).",
    ) {
        lesson("Primeras notas con la derecha",
            "Pon el pulgar derecho en el Do central y un dedo en cada tecla blanca: Do, Re, Mi, Fa, Sol. Estas canciones no necesitan mover la mano.",
            tecnica(TechniqueType.CINCO_DEDOS, "C", TechniqueHands.MD, 60.0),
            choose(ItemKind.CANCION, "Canciones con la derecha", listOf(
                cancion("bollos", Arrangement.MD, 80.0), cancion("corderito", Arrangement.MD, 84.0), cancion("himno-alegria", Arrangement.MD, 84.0),
                cancion("tia-rhody", Arrangement.MD, 84.0), cancion("patitos", Arrangement.MD, 84.0), cancion("estrellita", Arrangement.MD, 84.0)), 3))
        lesson("La izquierda también canta",
            "Las mismas canciones una octava más grave con la mano izquierda: ahora el meñique va en el Do y el pulgar en el Sol.",
            tecnica(TechniqueType.CINCO_DEDOS, "C", TechniqueHands.MI, 60.0),
            choose(ItemKind.CANCION, "Canciones con la izquierda", listOf(
                cancion("bollos", Arrangement.MI, 76.0), cancion("corderito", Arrangement.MI, 80.0), cancion("himno-alegria", Arrangement.MI, 80.0),
                cancion("martinillo", Arrangement.MI, 80.0)), 2))
        lesson("Manos juntas: melodía y bajo",
            "La derecha toca la melodía y la izquierda una sola nota larga de vez en cuando. Primer paso para coordinar las dos manos.",
            tecnica(TechniqueType.CINCO_DEDOS, "C", TechniqueHands.MJ, 60.0),
            choose(ItemKind.CANCION, "Canciones con bajo", listOf(
                cancion("corderito", Arrangement.MJ_BAJO, 80.0), cancion("himno-alegria", Arrangement.MJ_BAJO, 80.0), cancion("estrellita", Arrangement.MJ_BAJO, 80.0),
                cancion("tia-rhody", Arrangement.MJ_BAJO, 80.0), cancion("juanito", Arrangement.MJ_BAJO, 84.0), cancion("bollos", Arrangement.MJ_BAJO, 76.0)), 3))
        lesson("Canciones del mundo",
            "Melodías populares de varios países para la mano derecha. Algunas obligan a mover un poco la mano: fíjate en la digitación.",
            choose(ItemKind.CANCION, "Melodías populares", listOf(
                rep("pop-avignon", "Sobre el puente de Aviñón", "Canción popular francesa", "Sur le pont d'Avignon", 96.0),
                rep("pop-frere-jacques", "Frère Jacques (Martinillo)", "Canción popular francesa", "Frère Jacques", 96.0),
                rep("pop-himno-alegria", "Himno de la alegría", "L. van Beethoven (melodía)", "Ode an die Freude", 96.0),
                rep("pop-sakura", "Sakura", "Canción popular japonesa", "Sakura sakura", 84.0),
                rep("pop-alouette", "Alouette", "Canción popular canadiense", "Alouette", 96.0),
                rep("pop-carnaval-venecia", "El carnaval de Venecia", "Melodía popular italiana", "Carnival of Venice", 96.0),
                rep("pop-joshua", "Joshua fought the battle of Jericho", "Espiritual afroamericano", "Joshua fit the battle of Jericho", 96.0)), 3))
        lesson("Acompañar con quintas",
            "La izquierda toca dos notas a la vez (la nota del acorde y su quinta). Suena mucho más lleno sin ser difícil.",
            choose(ItemKind.CANCION, "Canciones con quintas", listOf(
                cancion("martinillo", Arrangement.MJ_QUINTAS, 84.0), cancion("luz-luna-corta", Arrangement.MJ_QUINTAS, 84.0), cancion("puente-londres", Arrangement.MJ_QUINTAS, 84.0),
                cancion("granja", Arrangement.MJ_QUINTAS, 88.0), cancion("aura-lee", Arrangement.MJ_QUINTAS, 76.0)), 3))
        lesson("Melodía y acordes",
            "Ahora la izquierda toca bajo y acorde, como un pianista acompañando. Al final, dos canciones populares con su arreglo a dos manos.",
            choose(ItemKind.CANCION, "Canciones con acordes", listOf(
                cancion("himno-alegria-completo", Arrangement.MJ_ACORDES, 88.0), cancion("cascabel", Arrangement.MJ_ACORDES, 96.0), cancion("santos", Arrangement.MJ_ACORDES, 92.0),
                cancion("largo", Arrangement.MJ_ACORDES, 60.0), cancion("patitos", Arrangement.MJ_ACORDES, 88.0), cancion("juanito", Arrangement.MJ_ACORDES, 88.0)), 3),
            choose(ItemKind.CANCION, "Canciones a dos manos", listOf(
                rep("pop-oh-susana", "Oh, Susana", "S. Foster", "Oh! Susanna Foster", 96.0),
                rep("pop-can-can", "Can-can", "J. Offenbach (Orfeo en los infiernos)", "Offenbach Orphée aux enfers galop", 100.0)), 1))
        lesson("Bajo Alberti",
            "El acompañamiento de las sonatinas clásicas: la izquierda toca las notas del acorde una tras otra (abajo, arriba, medio, arriba).",
            choose(ItemKind.CANCION, "Canciones con bajo Alberti", listOf(
                cancion("aura-lee", Arrangement.MJ_ALBERTI, 72.0), cancion("largo", Arrangement.MJ_ALBERTI, 60.0), cancion("luz-luna", Arrangement.MJ_ALBERTI, 80.0),
                cancion("himno-alegria-completo", Arrangement.MJ_ALBERTI, 84.0)), 2))
    }

    // ------------------------------------------------------------------ 2. Clásico desde cero
    private const val BEYER = "Beyer Vorschule Op.101"
    private const val GURLITT = "Gurlitt Die ersten Schritte Op.82"
    private val clasico = method(
        "met-clasico", "Primeros pasos clásicos",
        "Beyer, Czerny y Gurlitt: el camino de los métodos de siempre",
        "Las piezas con las que se ha empezado a tocar el piano durante 150 años, en orden: primero la mano derecha sola, " +
            "luego la izquierda, después las dos, y al final minuetos y piezas cortas de compositores clásicos.",
        "Para quien quiere leer partitura y tocar música clásica sencilla, sin el ritmo del conservatorio.",
        "Transcripciones de dominio público o CC0 (conjunto PDMX) y partituras del Mutopia Project.",
    ) {
        val cd = CurriculumData
        lesson("La mano derecha sola (Beyer)",
            "Los primeros ejercicios de la Escuela preparatoria de Beyer: la mano derecha en posición de Do sin moverse.",
            tecnica(TechniqueType.CINCO_DEDOS, "C", TechniqueHands.MD, 60.0),
            choose(ItemKind.ESTUDIO, "Ejercicios de Beyer", listOf(cd.beyer8, cd.beyer9, cd.beyer10), 2))
        lesson("La mano izquierda",
            "La parte de la izquierda de piezas fáciles, sola. Así aprendes a leer la clave de fa.",
            tecnica(TechniqueType.CINCO_DEDOS, "C", TechniqueHands.MI, 60.0),
            choose(ItemKind.ESTUDIO, "Mano izquierda", listOf(cd.mano(cd.beyer38, "L", 72.0), cd.mano(cd.czRec1, "L", 72.0), cd.mano(cd.czRec2, "L", 72.0)), 2))
        lesson("Las dos manos",
            "Melodía en la derecha y acompañamiento sencillo en la izquierda.",
            tecnica(TechniqueType.CINCO_DEDOS, "C", TechniqueHands.MJ, 60.0),
            choose(ItemKind.ESTUDIO, "Estudios a dos manos", listOf(cd.lento(cd.beyer38, 84.0), cd.lento(cd.czRec1, 84.0), cd.lento(cd.czRec2, 84.0), cd.czRec3), 2))
        lesson("Los primeros pasos de Gurlitt",
            "Piezas de «Los primeros pasos del joven pianista» y otras miniaturas de Cornelius Gurlitt, pensadas para principiantes.",
            choose(ItemKind.METODO, "Piezas de Gurlitt", listOf(
                rep("gurlitt-sonatina", "Pequeña sonatina", "C. Gurlitt", "Gurlitt", 100.0),
                rep("gurlitt-82-b", "Vals (Los primeros pasos, Op. 82)", "C. Gurlitt", GURLITT, 132.0),
                rep("gurlitt-lied-meer", "Canción del mar (Lied vom Meer)", "C. Gurlitt", "Gurlitt", 100.0)), 2))
        lesson("Danzas y minuetos",
            "Las danzas cortas que los Mozart, Telemann o Diabelli escribían para sus alumnos.",
            choose(ItemKind.CLASICA, "Danzas y minuetos", listOf(
                cd.lmMinueto, cd.wolfMinueto, cd.lmBurlesca,
                rep("telemann-gavota", "Gavota", "G. Ph. Telemann", "Telemann Gavotte", 100.0),
                rep("schytte-op160", "Estudio melódico, Op. 160", "L. Schytte", "Schytte Op.160", 100.0),
                cd.diabLandler, cd.mozartKV2), 3))
        lesson("Piezas para lucirse",
            "Para cerrar el método, piezas algo más largas de distintos estilos.",
            choose(ItemKind.METODO, "Piezas finales", listOf(
                cd.gurlittSueno,
                rep("gurlitt-82-a", "Pieza en 2/4 (Los primeros pasos, Op. 82)", "C. Gurlitt", GURLITT, 84.0),
                rep("gurlitt-nordische", "Sonidos nórdicos (Nordische Klänge)", "C. Gurlitt", "Gurlitt", 100.0),
                rep("hummel-dialogo", "Diálogo juguetón", "J. N. Hummel", "Hummel", 100.0),
                rep("beethoven-escocesa", "Escocesa en Sol mayor, WoO 23", "L. van Beethoven", "Beethoven Ecossaise WoO 23", 100.0),
                rep("haydn-danza-alemana", "Danza alemana en Re mayor", "J. Haydn", "Haydn Deutsche Tänze", 132.0),
                rep("handel-gavota-sol", "Gavota en Sol mayor", "G. F. Händel", "Handel Gavotte G major HWV 491", 100.0),
                cd.streabbogVals), 2))
    }

    // ------------------------------------------------------------------ 3. Bartók
    private const val MK = "B. Bartók (Mikrokosmos)"
    private const val MKS = "Mikrokosmos Bartók"
    private val bartok = method(
        "met-bartok", "Bartók para empezar",
        "Mikrokosmos y Para niños",
        "Bartók escribió el Mikrokosmos para enseñar a su hijo: empieza con las dos manos tocando la misma melodía y " +
            "va soltándolas poco a poco. Se completa con canciones populares húngaras y eslovacas de «Para niños».",
        "Para quien quiere un camino moderno y con sonidos distintos a los clásicos.",
        "Transcripciones CC0 del conjunto PDMX (Bartók es de dominio público en España desde 2016).",
    ) {
        val cd = CurriculumData
        lesson("Melodías al unísono",
            "Las dos manos tocan la misma melodía a una octava de distancia, sin mover la posición.",
            tecnica(TechniqueType.CINCO_DEDOS, "C", TechniqueHands.MJ, 60.0),
            choose(ItemKind.MODERNA, "Melodías al unísono", cd.mkMelodias.map { cd.lento(it, 72.0) }, 3))
        lesson("Las manos se separan",
            "Cada mano empieza a hacer algo distinto: puntillos, terceras, síncopas.",
            choose(ItemKind.MODERNA, "Mikrokosmos", listOf(
                cd.mkPuntillo, cd.mkTerceras, cd.mkGaitas,
                rep("bartok-mk-sincopa", "Síncopa", MK, MKS, 88.0),
                rep("bartok-mk-danza34", "Danza en 3/4", MK, MKS, 112.0)), 3))
        lesson("Para niños (I)",
            "Canciones populares húngaras armonizadas por Bartók, de las más sencillas.",
            choose(ItemKind.MODERNA, "Para niños", listOf(cd.bfc1, cd.bfc2, cd.bfc9, cd.bfc26, cd.bfc17), 2))
        lesson("Mikrokosmos: más independencia",
            "Piezas un poco más largas, con más movimiento y algún cromatismo.",
            choose(ItemKind.MODERNA, "Mikrokosmos", listOf(
                rep("bartok-mk-intermezzo", "Intermezzo", MK, MKS, 100.0),
                rep("bartok-mk-variaciones", "Variaciones", MK, MKS, 96.0),
                rep("bartok-mk-cromatica", "Invención cromática", MK, MKS, 66.0)), 2))
        lesson("Para niños (II)",
            "Para terminar, danzas y canciones más vivas.",
            choose(ItemKind.MODERNA, "Para niños", listOf(cd.bfc10, cd.bfc11, cd.bfc15, cd.bfc19, cd.bfc22, cd.bfc8, cd.bfc23), 2))
    }

    /** Lista de métodos, en el orden en que aparecen en la pestaña. */
    val methods: List<TeachingMethod> = listOf(canciones, clasico, bartok)

    val allLessons: List<Step> get() = methods.flatMap { it.lessons }

    fun method(id: String): TeachingMethod = methods.first { it.id == id }
    fun methodOrNull(id: String): TeachingMethod? = methods.firstOrNull { it.id == id }
    fun isMethodItem(itemId: String) = itemId.startsWith("met-")
    fun methodOfItem(itemId: String): TeachingMethod? = methods.firstOrNull { itemId.startsWith(it.id + "-p") }
}
