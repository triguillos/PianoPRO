package com.pianopro.core.notation

/**
 * Más canciones para «Piano moderno»: melodías de dominio público (con la armonía puesta por PianoPRO)
 * y canciones originales de PianoPRO pensadas para cada unidad (un acorde nuevo, un ritmo, un estilo).
 * Las anacrusas se escriben como un primer compás con silencios delante.
 */
object ModernSongs {
    private const val ORIG = "PianoPRO (original)"

    val songs: List<Song> = listOf(
        // ---------------------------------------------------------------- originales
        Song("pm-campanas", "Campanas", ORIG,
            "C5w | G4w | E4h G4h | C5w | E5h D5h | C5h G4h | E4h D4h | C4w",
            "C | C | C | C | C | C | C | C", 72.0),
        Song("pm-pasos", "Pasos", ORIG,
            "C4q C4q E4h | G4q rq G4h | E4q E4q C4q rq | G4w | C5q C5q G4h | E4q rq E4h | G4q E4q D4q rq | C4w",
            "C | C | C | C | C | C | C | C", 80.0),
        Song("pm-cometa", "La cometa", ORIG,
            "C5q G4q E4q G4q | A4q F4q A4q C5q | B4q G4q D5q B4q | C5h G4h | E5q D5q C5q E5q | F5q E5q D5q C5q | B4q D5q G4q B4q | C5w",
            "C | F | G | C | C | F | G | C", 96.0),
        Song("pm-lluvia", "Lluvia", ORIG,
            "A4h C5q B4q | A4w | F4h A4q G4q | F4w | E4q G4q C5q E5q | D5h C5h | B4q G4q B4q D5q | D5h B4h | " +
                "A4h C5q B4q | A4h E4h | F4q A4q C5q A4q | G4h F4h | E4q G4q C5h | B4q G4q D5h | C5q B4q A4q G4q | A4w",
            "Am | Am | F | F | C | C | G | G | Am | Am | F | F | C | G | Am G | Am", 76.0, minor = true),
        Song("pm-domingo", "Domingo", ORIG,
            "E4q G4q C5q G4q | A4q F4q C4h | D4q G4q B4q G4q | C5w | A4q C5q E5q C5q | F4q A4q C5h | B4q G4q D4q B3q | C4w",
            "C | F | G | C | Am | F | G | C", 88.0),
        Song("pm-nubes", "Nubes", ORIG,
            "G4q E4q G4q C5q | B4h G4h | A4q C5q E5q C5q | F4h A4h | G4q C5q E5q G4q | D5h B4h | C5w | C5h. rq",
            "C | Em | Am | F | C | G | C | C", 76.0),
        Song("pm-paseo", "Paseo", ORIG,
            "E4q G4q C5h | B4q G4q E4h | F4q A4q C5h | D5q B4q G4h | A4q C5q E5h | D5q A4q F4h | G4q B4q D5q B4q | C5w | " +
                "C5q B4q A4q G4q | E4q G4q B4h | A4q G4q F4q A4q | G4h. rq | E5q D5q C5q A4q | F4q A4q D5h | D5q C5q B4q D5q | C5w",
            "C | Em | F | G | Am | Dm | G | C | C | Em | F | G | Am | Dm | G | C", 84.0),
        Song("pm-ventana", "La ventana", ORIG,
            "C5q C5q B4q A4q | A4h. F4q | G4q G4q E4q C4q | D4h. rq | C5q C5q B4q A4q | A4q C5q F5h | E5q D5q C5q G4q | B4h. rq | " +
                "A4q A4q E5q E5q | F5q E5q C5h | E5q D5q C5q E5q | D5w | C5q A4q F4q A4q | B4q G4q D5h | C5w | C5h. rq",
            "Am | F | C | G | Am | F | C | G | Am | F | C | G | F | G | C | C", 84.0),
        Song("pm-gramola", "Gramola", ORIG,
            "G4h E4q G4q | A4h E4h | F4q A4q C5q A4q | G4w | G4q G4q E4q G4q | A4q C5q E5h | D5q C5q A4q F4q | D5w | " +
                "E5h C5q E5q | E5q D5q C5h | C5q A4q F4q A4q | B4h G4h | A4q C5q F5q C5q | D5q B4q G4h | C5w | C5h. rq",
            "C | Am | F | G | C | Am | F | G | C | Am | F | G | F | G | C | C", 88.0),
        Song("pm-luces", "Luces de ciudad", ORIG,
            "E4q G4q C5q D5q | D5h B4h | C5q B4q A4q E4q | F4h. rq | E4q G4q C5q E5q | D5h. B4q | A4q C5q A4q F4q | G4w | " +
                "A4q C5q E5h | E5q D5q B4h | C5q A4q F4q A4q | G4h. rq | F4q A4q D5h | D5q C5q B4q D5q | C5w | C5h. rq",
            "C | G | Am | F | C | G | F | G | Am | Em | F | C | Dm | G | C | C", 68.0),
        Song("pm-motor", "Motor", ORIG,
            "G4q G4e A4e G4q E4q | C5h G4h | A4q A4e C5e A4q F4q | C5h A4h | G4q G4e A4e G4q E4q | C5q. B4e C5h | D5q B4q G4q D5q | C5q A4q F4h | " +
                "E5q E5e D5e C5q G4q | E5h C5h | F5q F5e E5e C5q A4q | F5h C5h | D5q D5e C5e B4q G4q | C5q A4q F4q A4q | G4q E4q C4h | C4h. rq",
            "C | C | F | F | C | C | G | F | C | C | F | F | G | F | C | C", 100.0),
        Song("pm-blues-noche", "Blues de medianoche", ORIG,
            "G4q Bb4q G4q E4q | F4q A4q C5h | G4q Bb4q G4q Eb4q | C4h. rq | F4q Ab4q F4q Eb4q | C4q Eb4q F4h | G4q Bb4q G4q E4q | C4h. rq | " +
                "D4q F4q G4q B4q | C5q A4q F4q Eb4q | E4q G4q C5q G4q | B4h G4h | C5w",
            "C7 | F7 | C7 | C7 | F7 | F7 | C7 | C7 | G7 | F7 | C7 | G7 | C7", 80.0),
        Song("pm-isla", "La isla", ORIG,
            "E4q G4q rq G4q | A4q C5q A4h | G4q B4q rq D5q | C5q A4q F4h | E4q G4q rq C5q | C5q A4q F4h | D5q B4q G4q B4q | C5h. rq | " +
                "C5q C5q E5q C5q | A4q C5q A4h | G4q E4q C4q E4q | D4h. rq | A4q C5q E5q C5q | F4q A4q C5q A4q | B4q D5q B4q G4q | C5w",
            "C | F | G | F | C | F | G | C | Am | F | C | G | Am | F | G | C", 80.0),
        Song("pm-habanera", "Habanera del sur", ORIG,
            "E5q. D5e C5q B4q | A4h. rq | B4q. C5e D5q E5q | B4h. rq | D5q. C5e B4q A4q | G#4h. rq | A4q. B4e C5q E5q | A4h. rq | " +
                "F4q. A4e D5q F5q | E5q. D5e C5q A4q | B4q. G#4e B4q D5q | A4w",
            "Am | Am | E7 | E7 | E7 | E7 | Am | Am | Dm | Am | E7 | Am", 84.0, minor = true),
        Song("pm-vals-otono", "Vals de otoño", ORIG,
            "E5h C5q | A4h. | F5h D5q | A4h. | D5h B4q | G4h. | E5h C5q | G4h. | A4q C5q F5q | E5h C5q | D5q F5q D5q | B4h G#4q | " +
                "A4q C5q E5q | F5h D5q | B4q G#4q B4q | A4h.",
            "Am | Am | Dm | Dm | G | G | C | C | F | C | Dm | E7 | Am | Dm | E7 | Am", 120.0, beatsPerMeasure = 3, minor = true),
        Song("pm-bossa", "Bossa del puerto", ORIG,
            "E4q G4q B4h | B4q A4q G4h | F4q A4q C5h | B4h. rq | G4q B4q D5h | C5q B4q A4q E4q | F4q A4q C5q E5q | D5h B4h | " +
                "E5h D5q B4q | C5q A4q E4h | A4q C5q E5h | E5q D5q C5q A4q | F4q A4q C5q A4q | D5q B4q G4q F4q | E4w | E4h. rq",
            "Cmaj7 | Cmaj7 | Dm7 | G7 | Em7 | Am7 | Dm7 | G7 | Cmaj7 | Am7 | Fmaj7 | Fmaj7 | Dm7 | G7 | Cmaj7 | Cmaj7", 84.0),
        Song("pm-jazz-noche", "Noche de jazz", ORIG,
            "F4q A4q C5q E5q | D5q B4q G4q F4q | E4h. G4q | B4w | A4q F4q D4q F4q | G4q F4q D4q B3q | C4q E4q G4q B4q | C#5h. rq | " +
                "D5q C5q A4q F4q | B4q G4q F4q D4q | E4q G4q B4q D5q | C#5q A4q G4q E4q | F4q A4q C5q E5q | D5q B4q G4q F4q | E4w | E4h. rq",
            "Dm7 | G7 | Cmaj7 | Cmaj7 | Dm7 | G7 | Cmaj7 | A7 | Dm7 | G7 | Em7 | A7 | Dm7 | G7 | Cmaj7 | Cmaj7", 88.0),
        Song("pm-sol-tarde", "Sol de tarde", ORIG,
            "B4q B4q D5q B4q | A4h F#4h | G4q B4q E5q B4q | C5h. rq | B4q G4q D5q B4q | A4q F#4q D4h | G4q B4q D5q B4q | G4w",
            "G | D | Em | C | G | D | G | G", 84.0, keyFifths = 1),
        Song("pm-brisa", "Brisa", ORIG,
            "A4q C5q F5q C5q | G4h E4h | F4q A4q D5q A4q | Bb4h. rq | A4q F4q C5q A4q | G4q E4q C4h | F4q A4q C5q A4q | F4w",
            "F | C | Dm | Bb | F | C | F | F", 84.0, keyFifths = -1),
        Song("pm-camino", "Camino", ORIG,
            "F#4q A4q D5q A4q | E4h C#5h | D5q B4q F#4q B4q | G4h. rq | F#4q A4q D5q F#5q | E5q C#5q A4h | B4q G4q E4q C#4q | D4w",
            "D | A | Bm | G | D | A | G A | D", 84.0, keyFifths = 2),

        // ---------------------------------------------------------------- dominio público
        Song("oh-susanna", "Oh! Susanna", "S. Foster (1848)",
            "rh. C4e D4e | E4q G4q G4q. A4e | G4q E4q C4q. D4e | E4q E4q D4q C4q | D4h. C4e D4e | E4q G4q G4q. A4e | G4q E4q C4q. D4e | E4q E4q D4q D4q | C4h. rq | " +
                "F4h F4h | A4q A4h A4q | G4q G4q E4q C4q | D4h. C4e D4e | E4q G4q G4q. A4e | G4q E4q C4q. D4e | E4q E4q D4q D4q | C4w",
            "C | C | C | C | G | C | C | C G | C | F | F | C | G | C | C | C G | C", 100.0),
        Song("yankee-doodle", "Yankee Doodle", "Canción tradicional estadounidense (s. XVIII)",
            "C4q C4q D4q E4q | C4q E4q D4q G3q | C4q C4q D4q E4q | C4h B3h | C4q C4q D4q E4q | F4q E4q D4q C4q | B3q G3q A3q B3q | C4h C4h",
            "C | C G | C | C G | C | F | G | C", 112.0),
        Song("marinero", "El marinero borracho", "Canción marinera tradicional (Drunken Sailor)",
            "A4q A4e A4e A4q A4e A4e | A4q D4q F4q A4q | G4q G4e G4e G4q G4e G4e | G4q C4q E4q G4q | A4q A4e A4e A4q A4e A4e | A4q B4q C5q D5q | C5q A4q G4q E4q | D4h D4h | " +
                "A4q A4e A4e A4q A4e A4e | A4q D4q F4q A4q | G4q G4e G4e G4q G4e G4e | G4q C4q E4q G4q | A4q A4e A4e A4q A4e A4e | A4q B4q C5q D5q | C5q A4q G4q E4q | D4w",
            "Dm | Dm | C | C | Dm | Dm | C | Dm | Dm | Dm | C | C | Dm | Dm | C | Dm", 104.0, keyFifths = -1, minor = true),
        Song("auld-lang-syne", "Auld Lang Syne (El vals de las velas)", "Melodía tradicional escocesa",
            "rh. G3q | C4q. C4e C4q E4q | D4q. C4e D4q E4q | C4q. C4e E4q G4q | A4h. A4q | G4q. E4e E4q C4q | D4q. C4e D4q E4q | C4q. A3e A3q G3q | C4h. rq",
            "C | C | G | C | F | C | G | F | C", 80.0),
        Song("canon", "Canon (tema)", "J. Pachelbel, Canon en Re (tema y progresión; arreglo de PianoPRO)",
            "E5w | D5w | C5w | B4w | A4w | G4w | A4w | B4w | " +
                "C5q E4q G4q C5q | B4q D4q G4q B4q | A4q C5q E5q C5q | G4q B4q E5q B4q | A4q F4q C5q A4q | G4q E4q C5q G4q | A4q C5q F5q C5q | B4q G4q D5q B4q | C5w",
            "C | G | Am | Em | F | C | F | G | C | G | Am | Em | F | C | F | G | C", 72.0),
        Song("korobeiniki", "Korobéiniki", "Canción popular rusa (s. XIX)",
            "E4q B3e C4e D4q C4e B3e | A3q A3e C4e E4q D4e C4e | B3q. C4e D4q E4q | C4q A3q A3h | D4q. F4e A4q G4e F4e | E4q. C4e E4q D4e C4e | B3q B3e C4e D4q E4q | C4q A3q A3h",
            "E | Am | E | Am | Dm | C | E | Am", 112.0, minor = true),
        Song("greensleeves", "Greensleeves", "Melodía tradicional inglesa (s. XVI)",
            "rh A4q | C5h D5q | E5q. F5e E5q | D5h B4q | G4q. A4e B4q | C5h A4q | A4q. G#4e A4q | B4h G#4q | E4h A4q | " +
                "C5h D5q | E5q. F5e E5q | D5h B4q | G4q. A4e B4q | C5q. B4e A4q | G#4q. F#4e G#4q | A4h. | A4h.",
            "Am | Am | C | G | Em | Am | E | E | Am | Am | C | G | Em | Am | E | Am | Am", 96.0, beatsPerMeasure = 3, minor = true),
        Song("noche-paz", "Noche de paz", "F. X. Gruber (1818)",
            "G4q. A4e G4q | E4h. | G4q. A4e G4q | E4h. | D5h D5q | B4h. | C5h C5q | G4h. | A4h A4q | C5q. B4e A4q | G4q. A4e G4q | E4h. | " +
                "A4h A4q | C5q. B4e A4q | G4q. A4e G4q | E4h. | D5h D5q | F5q. D5e B4q | C5h. | E5h. | C5q. G4e E4q | G4q. F4e D4q | C4h. | C4h.",
            "C | C | C | C | G | G | C | C | F | F | C | C | F | F | C | C | G | G7 | C | C | C | G7 | C | C", 96.0, beatsPerMeasure = 3),
        Song("navidad", "Os deseamos feliz Navidad", "Villancico tradicional inglés (We Wish You a Merry Christmas)",
            "rh G3q | C4q C4e D4e C4e B3e | A3q A3q A3q | D4q D4e E4e D4e C4e | B3q G3q G3q | E4q E4e F4e E4e D4e | C4q A3q G3e G3e | A3q D4q B3q | C4h.",
            "C | C | F | D7 | G | E7 | Am | G | C", 116.0, beatsPerMeasure = 3),
        Song("cumpleanos", "Cumpleaños feliz", "M. J. y P. S. Hill (1893)",
            "rh G3e. G3s | A3q G3q C4q | B3h G3e. G3s | A3q G3q D4q | C4h G3e. G3s | G4q E4q C4q | B3q A3q F4e. F4s | E4q C4q D4q | C4h.",
            "C | C | G | G | C | C7 | F | C | C", 100.0, beatsPerMeasure = 3),
        Song("minueto-sol", "Minueto en Sol", "C. Petzold, del Cuaderno de Anna Magdalena Bach (1725)",
            "D5q G4e A4e B4e C5e | D5q G4q G4q | E5q C5e D5e E5e F#5e | G5q G4q G4q | C5q D5e C5e B4e A4e | B4q C5e B4e A4e G4e | F#4q G4e A4e B4e G4e | A4h. | " +
                "D5q G4e A4e B4e C5e | D5q G4q G4q | E5q C5e D5e E5e F#5e | G5q G4q G4q | C5q D5e C5e B4e A4e | B4q C5e B4e A4e G4e | A4q B4e A4e G4e F#4e | G4h.",
            "G | G | C | G | C | G | D | D | G | G | C | G | C | G | D | G", 100.0, beatsPerMeasure = 3, keyFifths = 1),
    )
}
