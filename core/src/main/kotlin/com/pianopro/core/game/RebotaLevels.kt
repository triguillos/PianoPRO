package com.pianopro.core.game

/** Lo que practica la mano sin moverse de cinco teclas. Los trocitos se escriben con dedos: «1 2 3 2», o «13 24» si van dos a la vez. */
class FingerPlace(val scale: GameScale, val title: String, val tip: String, /** Dedo que se queda apretado. */ val hold: Int?, vararg cells: String) {
    val cells: List<List<List<Int>>> = cells.map { c -> c.split(' ').map { n -> n.map { it.digitToInt() } } }
    /** En qué tecla de las cinco cae un dedo. A dos manos, los de la derecha mandan y las dos tocan lo mismo. */
    fun lane(finger: Int, hand: ScaleHand) = if (hand == ScaleHand.IZQUIERDA) 5 - finger else finger - 1
    fun keys(lanes: Collection<Int>, hand: ScaleHand) = scale.keys(lanes, hand)
}

/** Una pantalla de «Rebota, Zinna». */
class RebotaLevel(number: Int, speed: GameSpeed, val place: FingerPlace, phrases: Int, step: Double, bpm: Double) : BeatLevel(number, speed, phrases, step, bpm)

/** Las pantallas: de los dedos fuertes a los débiles, y luego mantener uno mientras tocan los demás. */
object RebotaLevels {
    private fun five(tonic: Int, minor: Boolean = false) = GameScale(tonic, minor, five = true)
    private val places = listOf(
        FingerPlace(five(0), "Los tres primeros dedos", "Cinco teclas, un dedo en cada una, y la mano no se mueve. Empiezan el pulgar, el índice y el corazón.", null, "1 2 3 2", "3 2 1 2", "1 3 2 1", "2 3 2 1", "3 1 2 3", "2 1 3 1"),
        FingerPlace(five(0), "Los cinco dedos", "Deja los cinco dedos apoyados sobre sus teclas. Baja solo el que toca y los demás esperan tranquilos.", null, "1 2 3 4", "5 4 3 2", "3 4 5 4", "2 4 3 1", "1 3 5 3", "4 2 3 5"),
        FingerPlace(five(7), "Los dedos 3, 4 y 5", "El anular y el meñique son los que menos se mueven solos. No los levantes mucho: basta con soltar la tecla.", null, "3 4 5 4", "5 4 3 4", "3 5 4 3", "4 5 4 3", "4 3 5 4", "5 3 4 5"),
        FingerPlace(five(5), "El 4 contra el 5", "Anular y meñique, uno tras otro. Si la muñeca se pone dura, para un momento y sacude la mano.", null, "4 5 4 5", "5 4 5 3", "3 4 5 4", "2 4 5 4", "5 4 3 5", "4 5 3 4"),
        FingerPlace(five(0), "El pulgar se queda quieto", "Aprieta el pulgar y no lo sueltes mientras tocan los demás. Que descanse en la tecla, sin apretar de más.", 1, "2 3 4 3", "5 4 3 2", "3 5 4 3", "2 4 3 5", "4 3 2 3", "3 4 5 4"),
        FingerPlace(five(7), "El meñique se queda quieto", "Ahora se queda apretado el meñique. El peso de la mano descansa en él, sin hundir la muñeca.", 5, "1 2 3 4", "4 3 2 1", "3 1 2 4", "2 4 3 1", "1 3 2 4", "4 2 3 1"),
        FingerPlace(five(0), "Dos dedos a la vez", "Uno sí y otro no: 1 y 3, 2 y 4, 3 y 5. Las dos notas tienen que sonar juntas, como si fueran una.", null, "13 24 35 24", "35 24 13 24", "13 35 24 13", "24 13 24 35", "35 13 24 35", "24 35 13 24"),
        FingerPlace(five(2), "Dedos que no son vecinos", "En Re, con el Fa♯ en el dedo del centro. Los dedos saltan, pero la mano sigue quieta.", null, "1 4 2 5", "5 2 4 1", "1 3 5 2", "4 1 5 3", "2 5 1 4", "3 1 4 2"),
        FingerPlace(five(9, minor = true), "El corazón se queda quieto", "El dedo 3 se queda apretado y los de los lados trabajan. Es de los más difíciles: despacio y sin fuerza.", 3, "1 2 4 5", "5 4 2 1", "2 4 1 5", "4 5 4 2", "1 5 2 4", "2 1 4 5"),
        FingerPlace(five(4, minor = true), "El índice se queda quieto", "El dedo 2, en Fa♯, se queda apretado. Los dedos 3, 4 y 5 tocan ligeros, como si no pesaran.", 2, "3 4 5 4", "5 4 3 1", "1 3 5 4", "4 3 5 3", "3 5 4 1", "1 4 3 5"),
        FingerPlace(five(5), "Dos a la vez y dedos sueltos", "Se mezclan notas dobles y dedos sueltos, con el Si♭ en el cuarto lugar. Las dobles, sin golpe.", null, "13 2 35 4", "35 4 24 3", "1 24 3 35", "5 24 1 13", "24 1 35 2", "4 13 5 24"),
        FingerPlace(five(4), "Los cinco dedos, a prueba", "En Mi mayor, con Fa♯ y Sol♯ en negra, que es donde la mano cae más natural. Todo mezclado, y la mano, quieta.", null, "1 5 2 4", "5 3 4 2", "3 1 4 5", "2 5 4 3", "4 1 3 5", "13 5 24 1"),
    )
    val all: List<RebotaLevel> = places.flatMapIndexed { w, p ->
        listOf(RebotaLevel(w * 3 + 1, GameSpeed.LENTA, p, 5, 1.0, 56.0 + w * 0.5), RebotaLevel(w * 3 + 2, GameSpeed.MEDIA, p, 7, 1.0, 84.0 + w), RebotaLevel(w * 3 + 3, GameSpeed.RAPIDA, p, 7, 0.5, 58.0 + w * 0.5))
    }
    fun level(n: Int) = all.getOrNull(n - 1)
}
