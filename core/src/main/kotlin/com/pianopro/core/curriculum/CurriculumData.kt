package com.pianopro.core.curriculum

import com.pianopro.core.technique.TechniqueHands
import com.pianopro.core.technique.TechniqueHands.MD
import com.pianopro.core.technique.TechniqueHands.MI
import com.pianopro.core.technique.TechniqueHands.MJ
import com.pianopro.core.technique.TechniqueSpec
import com.pianopro.core.technique.TechniqueType
import com.pianopro.core.technique.TechniqueType.ACORDES
import com.pianopro.core.technique.TechniqueType.ARPEGIO
import com.pianopro.core.technique.TechniqueType.CINCO_DEDOS
import com.pianopro.core.technique.TechniqueType.ESCALA
import com.pianopro.core.technique.TechniqueType.ESCALA_CONTRARIA

/**
 * Programa de PianoPRO, inspirado en las programaciones oficiales de piano de las Enseñanzas Básicas
 * de Andalucía (p. ej. Conservatorio Elemental de Montoro, curso 2025-26): en 2.º curso, 8 obras
 * (3 estudios, barroca, sonatina, romántica, moderna y española) más escalas, arpegios y acordes.
 * Todo el repertorio son partituras reales de dominio público: Mutopia Project (se descargan) y transcripciones
 * de MuseScore del conjunto PDMX (incluidas en la app). Solo los ejercicios de técnica se generan.
 */
object CurriculumData {

    // ------------------------------------------------------------------ piezas de Mutopia
    private fun mut(id: Int, title: String, composer: String, mid: String, pdf: String, maxTempo: Double? = null, note: String? = null) =
        Piece("mut-$id", title, composer, PieceSource.Mutopia(id, mid, pdf), maxTempo, note)

    private const val BACH = "J. S. Bach (Cuaderno de Ana Magdalena)"
    private const val CZERNY = "C. Czerny"
    private const val BURG = "J. F. F. Burgmüller"
    private const val SCHU = "R. Schumann"

    val czerny821 = (1..10).map { n ->
        val id = listOf(2060, 2061, 2062, 2063, 2066, 2067, 2068, 2069, 2072, 2073)[n - 1]
        val f = "Czerny_Op_821_No_%03d".format(n)
        mut(id, "Estudio de 8 compases n.º $n, Op. 821", CZERNY, "CzernyC/Op_821/$f/$f.mid", "CzernyC/Op_821/$f/$f-a4.pdf", 76.0)
    }
    val czerny840 = (1..3).map { n ->
        mut(listOf(2146, 2147, 2148)[n - 1], "Estudio melódico n.º $n, Op. 840", CZERNY, "CzernyC/O840/op840-$n/op840-$n.mid", "CzernyC/O840/op840-$n/op840-$n-a4.pdf", 84.0)
    }
    private fun burg(id: Int, n: Int, title: String, tempo: Double) =
        mut(id, "$title, Op. 100 n.º $n", BURG, "BurgmullerJFF/O100/25EF-%02d/25EF-%02d.mid".format(n, n), "BurgmullerJFF/O100/25EF-%02d/25EF-%02d-a4.pdf".format(n, n), tempo)
    val candeur = burg(202, 1, "La candeur (La franqueza)", 92.0)
    val arabesque = burg(203, 2, "L'arabesque", 116.0)
    val pastorale = burg(218, 3, "La pastorale", 90.0)
    val reunion = burg(219, 4, "La petite réunion", 108.0)
    val innocence = burg(214, 5, "Innocence (Inocencia)", 120.0)
    val progres = burg(215, 6, "Progrès (Progreso)", 100.0)

    private fun anh(id: Int, n: String, title: String, dir: String, file: String, tempo: Double) =
        mut(id, "$title, BWV Anh. $n", BACH, "BachJS/BWVAnh$n/$dir/$file.mid", "BachJS/BWVAnh$n/$dir/$file-a4.pdf", tempo)
    val anh113 = anh(74, "113", "Minueto en Fa mayor", "anna-magdalena-03", "anna-magdalena-03", 108.0)
    val anh114 = anh(75, "114", "Minueto en Sol mayor", "anna-magdalena-04", "anna-magdalena-04", 112.0)
    val anh115 = anh(76, "115", "Minueto en Sol menor", "anna-magdalena-05", "anna-magdalena-05", 104.0)
    val anh116 = anh(77, "116", "Minueto en Sol mayor", "anna-magdalena-07", "anna-magdalena-07", 108.0)
    val anh118 = anh(1014, "118", "Minueto en Si♭ mayor", "BWV-118", "BWV-118", 100.0)
    val anh120 = anh(1612, "120", "Minueto en La menor", "BWV-120", "BWV-120", 100.0)
    val anh121 = anh(1613, "121", "Minueto en Do menor", "BWV-121", "BWV-121", 100.0)
    val haendelMenuet = mut(161, "Minueto (Colección Aylesford)", "G. F. Händel", "HandelGF/Aylesford/12-menuet/12-menuet.mid", "HandelGF/Aylesford/12-menuet/12-menuet-a4.pdf", 108.0)

    val mozartKV2 = mut(1770, "Minueto en Fa mayor, KV 2", "W. A. Mozart", "MozartWA/KV2/menuet_k2/menuet_k2.mid", "MozartWA/KV2/menuet_k2/menuet_k2-a4.pdf", 100.0)
    val kuhlauAllegro = mut(232, "Sonatina Op. 20 n.º 1 (I. Allegro)", "F. Kuhlau", "KuhlauF/O20/sonatine-1-allegro/sonatine-1-allegro.mid", "KuhlauF/O20/sonatine-1-allegro/sonatine-1-allegro-a4.pdf", 116.0, "Algo más difícil: para quien quiera un reto.")
    val kuhlauAndante = mut(233, "Sonatina Op. 20 n.º 1 (II. Andante)", "F. Kuhlau", "KuhlauF/O20/sonatine-1-andante/sonatine-1-andante.mid", "KuhlauF/O20/sonatine-1-andante/sonatine-1-andante-a4.pdf", 76.0)
    val haendelSonatina = mut(98, "Sonatina en Si♭ mayor, HWV 585", "G. F. Händel", "HandelGF/HWV585/sonatina-in-b-flat-major/sonatina-in-b-flat-major.mid", "HandelGF/HWV585/sonatina-in-b-flat-major/sonatina-in-b-flat-major-a4.pdf", 100.0)
    val beethoven492 = mut(777, "Sonata Op. 49 n.º 2 (II. Tempo di Menuetto)", "L. van Beethoven", "BeethovenLv/O49/LVB_Sonate_49no2_2/LVB_Sonate_49no2_2.mid", "BeethovenLv/O49/LVB_Sonate_49no2_2/LVB_Sonate_49no2_2-a4.pdf", 116.0, "Algo más difícil: para quien quiera un reto.")

    private fun op68(id: Int, n: Int, slug: String, title: String, tempo: Double) =
        mut(id, "$title, Álbum para la juventud Op. 68 n.º $n", SCHU, "SchumannR/O68/schumann-op68-%02d-$slug/schumann-op68-%02d-$slug.mid".format(n, n), "SchumannR/O68/schumann-op68-%02d-$slug/schumann-op68-%02d-$slug-a4.pdf".format(n, n), tempo)
    val sch1 = op68(647, 1, "melodie", "Melodía", 96.0)
    val sch2 = op68(650, 2, "marche-militaire", "Marcha militar", 108.0)
    val sch3 = op68(651, 3, "chanson-fredonnee", "Canción tarareada", 96.0)
    val sch4 = op68(782, 4, "choral", "Coral", 72.0)
    val sch5 = op68(653, 5, "petite-piece", "Pequeña pieza", 100.0)
    val sch6 = op68(687, 6, "pauvre-orpheline", "Pobre huerfanita", 84.0)

    val bartok = mut(2162, "Danza popular rumana n.º 2 «Brâul»", "B. Bartók", "BartokB/rom_folk_dance_1_bartok/rom_folk_dance_1_bartok.mid", "BartokB/rom_folk_dance_1_bartok/rom_folk_dance_1_bartok-a4.pdf", 112.0)
    val satieEnf = mut(2132, "Enfantillages pittoresques", "E. Satie", "SatieE/enfantillages_pittoresques/enfantillages_pittoresques.mid", "SatieE/enfantillages_pittoresques/enfantillages_pittoresques-a4.pdf", 96.0)
    val gym1 = mut(37, "Gymnopédie n.º 1", "E. Satie", "SatieE/gymnopedie_1/gymnopedie_1.mid", "SatieE/gymnopedie_1/gymnopedie_1-a4.pdf", 76.0)
    val gym3 = mut(39, "Gymnopédie n.º 3", "E. Satie", "SatieE/gymnopedie_3/gymnopedie_3.mid", "SatieE/gymnopedie_3/gymnopedie_3-a4.pdf", 76.0)
    val danseMaigre = mut(2022, "Danse maigre (Croquis et agaceries)", "E. Satie", "SatieE/Croquis/Danse/Danse.mid", "SatieE/Croquis/Danse/Danse-a4.pdf", 100.0, "Algo más difícil: para quien quiera un reto.")

    // ------------------------------------------------------------------ más repertorio de Mutopia (2.º curso)
    val czerny821b = listOf(2076, 2077, 2078, 2079, 2081, 2082, 2083, 2084, 2085).mapIndexed { i, id ->
        val n = 11 + i
        val f = "Czerny_Op_821_No_%03d".format(n)
        mut(id, "Estudio de 8 compases n.º $n, Op. 821", CZERNY, "CzernyC/Op_821/$f/$f.mid", "CzernyC/Op_821/$f/$f-a4.pdf", 80.0)
    }
    val czerny840b = listOf(2149, 2150, 2151, 2152, 2153, 2154, 2177).mapIndexed { i, id ->
        val n = 4 + i
        mut(id, "Estudio melódico n.º $n, Op. 840", CZERNY, "CzernyC/O840/op840-$n/op840-$n.mid", "CzernyC/O840/op840-$n/op840-$n-a4.pdf", 84.0)
    }
    val courant = burg(216, 7, "Le courant limpide (El arroyo límpido)", 120.0)
    val gracieuse = burg(217, 8, "La gracieuse (La graciosa)", 100.0)
    val tendre = burg(221, 10, "Tendre fleur (Tierna flor)", 108.0)

    private fun bachP(id: Int, title: String, mid: String, pdf: String, tempo: Double) = mut(id, title, BACH, mid, pdf, tempo)
    val pol117a = bachP(1013, "Polonesa en Fa mayor, BWV Anh. 117a", "BachJS/BWV117a/BWV-117a/BWV-117a.mid", "BachJS/BWV117a/BWV-117a/BWV-117a-a4.pdf", 92.0)
    val pol119 = bachP(1016, "Polonesa en Sol menor, BWV Anh. 119", "BachJS/BWVAnh119/BWV-119/BWV-119.mid", "BachJS/BWVAnh119/BWV-119/BWV-119-a4.pdf", 92.0)
    val musette = bachP(79, "Musette en Re mayor, BWV Anh. 126", "BachJS/BWVAnh126/anna-magdalena-22/anna-magdalena-22.mid", "BachJS/BWVAnh126/anna-magdalena-22/anna-magdalena-22-a4.pdf", 100.0)
    val march127 = bachP(1614, "Marcha en Mi♭ mayor, BWV Anh. 127", "BachJS/BWVAnh127/BWV-127/BWV-127.mid", "BachJS/BWVAnh127/BWV-127/BWV-127-a4.pdf", 96.0)
    val pol128 = bachP(1615, "Polonesa en Re menor, BWV Anh. 128", "BachJS/BWVAnh128/BWV-128/BWV-128.mid", "BachJS/BWVAnh128/BWV-128/BWV-128-a4.pdf", 92.0)
    val air131 = bachP(767, "Aria en Fa mayor, BWV Anh. 131", "BachJS/BWVAnh131/air/air.mid", "BachJS/BWVAnh131/air/air-a4.pdf", 80.0)

    val kuhlauRondo = mut(234, "Sonatina Op. 20 n.º 1 (III. Rondó)", "F. Kuhlau", "KuhlauF/O20/sonatine-1-rondo/sonatine-1-rondo.mid", "KuhlauF/O20/sonatine-1-rondo/sonatine-1-rondo-a4.pdf", 112.0, "Algo más difícil: para quien quiera un reto.")
    val sch7 = op68(691, 7, "chanson-du-chasseur", "Canción del cazador", 108.0)
    val sch9 = op68(675, 9, "chanson-populaire", "Canción popular", 100.0)
    val sch10 = op68(659, 10, "gai-laboureur", "El alegre campesino", 104.0)
    val sch14 = op68(786, 14, "petite-etude", "Pequeño estudio", 96.0)
    private const val TCH = "P. I. Chaikovski (Álbum para la juventud Op. 39)"
    val tchPrayer = mut(2032, "Oración de la mañana, Op. 39 n.º 1", TCH, "TchaikovskyPI/O39/01MorningPrayer/01MorningPrayer.mid", "TchaikovskyPI/O39/01MorningPrayer/01MorningPrayer-a4.pdf", 66.0)
    val tchSoldiers = mut(1806, "Marcha de los soldaditos de madera, Op. 39 n.º 5", TCH, "TchaikovskyPI/O39/05MarchOfTheWoodenSoldiers/05MarchOfTheWoodenSoldiers.mid", "TchaikovskyPI/O39/05MarchOfTheWoodenSoldiers/05MarchOfTheWoodenSoldiers-a4.pdf", 112.0, "Algo más difícil: para quien quiera un reto.")
    val tchFrench = mut(2080, "Canción francesa antigua, Op. 39 n.º 16", TCH, "TchaikovskyPI/O39/16OldFrenchSong/16OldFrenchSong.mid", "TchaikovskyPI/O39/16OldFrenchSong/16OldFrenchSong-a4.pdf", 76.0)
    val streabbog = mut(2092, "Las estrellas de oro n.º 1 (Vals)", "L. Streabbog", "GobbaertsL/Les_Etoiles_dOr_No1/Les_Etoiles_dOr_No1.mid", "GobbaertsL/Les_Etoiles_dOr_No1/Les_Etoiles_dOr_No1-a4.pdf", 132.0)

    // ------------------------------------------------------------------ repertorio incluido (PDMX, MuseScore dominio público / CC0)
    /** La misma obra sin el pedal escrito, para antes de la unidad que lo enseña. */
    internal fun sinPedal(p: Piece) = p.copy(source = (p.source as PieceSource.Repertorio).copy(noPedal = true))

    internal fun rep(file: String, title: String, composer: String, imslp: String, tempo: Double, note: String? = null, from: Double? = null, to: Double? = null, idSuffix: String = "") =
        Piece("rep-$file$idSuffix", title, composer, PieceSource.Repertorio("$file.mid", imslp, from, to), tempo, note)

    val czRec1 = rep("czerny-recreacion-1", "Recreación progresiva n.º 1", "C. Czerny (100 recreaciones progresivas)", "Czerny 100 progressive", 100.0)
    val czRec2 = rep("czerny-recreacion-2", "Recreación progresiva n.º 2", "C. Czerny (100 recreaciones progresivas)", "Czerny 100 progressive", 100.0)
    val czRec3 = rep("czerny-recreacion-3", "Recreación progresiva n.º 3", "C. Czerny (100 recreaciones progresivas)", "Czerny 100 progressive", 100.0)
    val gurlittSonatina = rep("gurlitt-sonatina", "Pequeña sonatina", "C. Gurlitt", "Gurlitt", 100.0)
    val beyer38 = rep("beyer-38", "Ejercicio n.º 38 (Escuela preparatoria Op. 101)", "F. Beyer", "Beyer Vorschule Op.101", 100.0)
    val cz139n1 = rep("czerny-139-1", "Estudio progresivo n.º 1, Op. 139", "C. Czerny", "Czerny Op.139", 100.0)
    val cz139n2 = rep("czerny-139-2", "Estudio progresivo n.º 2, Op. 139", "C. Czerny", "Czerny Op.139", 100.0)
    val lmBurlesca = rep("lmozart-burlesca", "Burlesca en Sol mayor (Cuaderno para Nannerl)", "L. Mozart", "Leopold Mozart Notenbuch Nannerl", 100.0)
    val lmMinueto = rep("lmozart-minueto-fa", "Minueto en Fa mayor", "L. Mozart", "Leopold Mozart Notenbuch Nannerl", 100.0)
    val wolfMinueto = rep("wolfgang-minueto-do", "Minueto en Do mayor (Cuaderno para Wolfgang)", "L. Mozart (atrib.)", "Notenbuch für Wolfgang", 100.0)
    val mozartKV3 = rep("mozart-kv3", "Allegro en Si♭ mayor, KV 3", "W. A. Mozart", "Mozart Allegro K.3", 108.0)
    val diabLandler = rep("diabelli-landler", "Ländler", "A. Diabelli", "Diabelli Ländler", 112.0)
    val streabbogVals = rep("streabbog-karussell", "Vals del tiovivo (Karussell-Walzer)", "L. Streabbog", "Streabbog", 120.0)
    val bfc1 = rep("bartok-pn-01", "Niños jugando, n.º 1", "B. Bartók (Para niños, vol. 1)", "Bartók For Children Sz.42", 92.0)
    val bfc2 = rep("bartok-pn-02", "Canción infantil, n.º 2", "B. Bartók (Para niños, vol. 1)", "Bartók For Children Sz.42", 74.0)
    val bfc9 = rep("bartok-pn-09", "Canción, n.º 9", "B. Bartók (Para niños, vol. 1)", "Bartók For Children Sz.42", 84.0)
    val bfc10 = rep("bartok-pn-10", "Danza infantil, n.º 10", "B. Bartók (Para niños, vol. 1)", "Bartók For Children Sz.42", 132.0)
    val bfc11 = rep("bartok-pn-11", "Lento, n.º 11", "B. Bartók (Para niños, vol. 1)", "Bartók For Children Sz.42", 66.0)
    val bfc15 = rep("bartok-pn-15", "Allegro moderato, n.º 15", "B. Bartók (Para niños, vol. 1)", "Bartók For Children Sz.42", 110.0)
    val bfc17 = rep("bartok-pn-17", "Danza en corro, n.º 17", "B. Bartók (Para niños, vol. 1)", "Bartók For Children Sz.42", 70.0)
    val bfc19 = rep("bartok-pn-19", "Allegretto, n.º 19", "B. Bartók (Para niños, vol. 1)", "Bartók For Children Sz.42", 112.0)
    val bfc22 = rep("bartok-pn-22", "Allegretto, n.º 22", "B. Bartók (Para niños, vol. 1)", "Bartók For Children Sz.42", 94.0)
    val bfc26 = rep("bartok-pn-26", "Moderato, n.º 26", "B. Bartók (Para niños, vol. 1)", "Bartók For Children Sz.42", 75.0)
    val bfc8 = rep("bartok-pn-08", "Juego de niños, n.º 8", "B. Bartók (Para niños, vol. 1)", "Bartók For Children Sz.42", 112.0)
    val bfc23 = rep("bartok-pn-23", "Canción de baile, n.º 23", "B. Bartók (Para niños, vol. 1)", "Bartók For Children Sz.42", 132.0)
    val bfc27 = rep("bartok-pn-27", "Broma, n.º 27", "B. Bartók (Para niños, vol. 1)", "Bartók For Children Sz.42", 120.0)
    val bfc4 = rep("bartok-pn-04", "Danza de la almohada, n.º 4", "B. Bartók (Para niños, vol. 1)", "Bartók For Children Sz.42", 120.0)
    val bfc18 = rep("bartok-pn-18", "Canción burlona, n.º 18", "B. Bartók (Para niños, vol. 1)", "Bartók For Children Sz.42", 80.0)
    val bartokEslovaca = rep("bartok-danza-eslovaca", "Danza de los mozos eslovacos (10 piezas fáciles)", "B. Bartók", "Bartók 10 Easy Pieces Sz.39", 112.0)
    val duv1 = rep("duvernoy-176-01", "Estudio n.º 1", "J.-B. Duvernoy (Estudios elementales Op. 176)", "Duvernoy Op.176", 100.0)
    val duv2 = rep("duvernoy-176-02", "Estudio n.º 2", "J.-B. Duvernoy (Estudios elementales Op. 176)", "Duvernoy Op.176", 100.0)
    val duv3 = rep("duvernoy-176-03", "Estudio n.º 3", "J.-B. Duvernoy (Estudios elementales Op. 176)", "Duvernoy Op.176", 100.0)
    val duv6 = rep("duvernoy-176-06", "Estudio n.º 6", "J.-B. Duvernoy (Estudios elementales Op. 176)", "Duvernoy Op.176", 88.0)
    val duv7 = rep("duvernoy-176-07", "Estudio n.º 7", "J.-B. Duvernoy (Estudios elementales Op. 176)", "Duvernoy Op.176", 100.0)
    val duv8 = rep("duvernoy-176-08", "Estudio n.º 8", "J.-B. Duvernoy (Estudios elementales Op. 176)", "Duvernoy Op.176", 88.0)
    val duv9 = rep("duvernoy-176-09", "Estudio n.º 9", "J.-B. Duvernoy (Estudios elementales Op. 176)", "Duvernoy Op.176", 100.0)
    val duv10 = rep("duvernoy-176-10", "Estudio n.º 10", "J.-B. Duvernoy (Estudios elementales Op. 176)", "Duvernoy Op.176", 88.0)
    val duv11 = rep("duvernoy-176-11", "Estudio n.º 11", "J.-B. Duvernoy (Estudios elementales Op. 176)", "Duvernoy Op.176", 112.0)
    val duv13 = rep("duvernoy-176-13", "Estudio n.º 13", "J.-B. Duvernoy (Estudios elementales Op. 176)", "Duvernoy Op.176", 120.0)
    val duv15 = rep("duvernoy-176-15", "Estudio n.º 15", "J.-B. Duvernoy (Estudios elementales Op. 176)", "Duvernoy Op.176", 94.0)
    val duv16 = rep("duvernoy-176-16", "Estudio n.º 16", "J.-B. Duvernoy (Estudios elementales Op. 176)", "Duvernoy Op.176", 108.0)
    val duv18 = rep("duvernoy-176-18", "Estudio n.º 18", "J.-B. Duvernoy (Estudios elementales Op. 176)", "Duvernoy Op.176", 112.0)
    val duv19 = rep("duvernoy-176-19", "Estudio n.º 19", "J.-B. Duvernoy (Estudios elementales Op. 176)", "Duvernoy Op.176", 94.0)
    val berens = rep("berens-70-01", "Estudio n.º 1", "H. Berens (Estudios Op. 70)", "Berens Op.70", 100.0)
    val hookMinueto = rep("hook-minueto-do", "Minueto en Do mayor", "J. Hook", "James Hook Minuet", 100.0,
        "J. Hook, compositor inglés contemporáneo de Mozart: un minueto en Do mayor. Las corcheas, ligadas; las negras, un poco separadas.")
    val hookGavota = rep("hook-gavota-do", "Gavota en Do mayor", "J. Hook", "James Hook Gavotte", 100.0,
        "J. Hook: una gavota en Do mayor. Las notas repetidas, cortas y ligeras.")
    val mozartKV1b = rep("mozart-kv1b", "Allegro en Do mayor, KV 1b", "W. A. Mozart", "Nannerl Notenbuch K.1b", 100.0)
    val beethovenAire = rep("beethoven-aire-ruso", "Aire ruso, tema de las Variaciones Op. 107 n.º 3", "L. van Beethoven", "Beethoven 10 National Airs Op.107", 88.0)
    val satieBerceuse = rep("satie-berceuse-infantil", "Berceuse (Enfantillages pittoresques)", "E. Satie", "Satie Enfantillages pittoresques", 92.0)
    val lem1 = rep("lemoine-37-01", "Estudio n.º 1", "H. Lemoine (Estudios infantiles Op. 37)", "Lemoine Op.37", 120.0)
    val lem2 = rep("lemoine-37-02", "Estudio n.º 2", "H. Lemoine (Estudios infantiles Op. 37)", "Lemoine Op.37", 120.0)
    val lem4 = rep("lemoine-37-04", "Estudio n.º 4", "H. Lemoine (Estudios infantiles Op. 37)", "Lemoine Op.37", 112.0)
    val lem5 = rep("lemoine-37-05", "Estudio n.º 5", "H. Lemoine (Estudios infantiles Op. 37)", "Lemoine Op.37", 112.0)
    val lem7 = rep("lemoine-37-07", "Estudio n.º 7", "H. Lemoine (Estudios infantiles Op. 37)", "Lemoine Op.37", 132.0)
    val lem14 = rep("lemoine-37-14", "Estudio n.º 14", "H. Lemoine (Estudios infantiles Op. 37)", "Lemoine Op.37", 144.0)
    val lem17 = rep("lemoine-37-17", "Estudio n.º 17", "H. Lemoine (Estudios infantiles Op. 37)", "Lemoine Op.37", 112.0)
    val anh132 = rep("bach-anh132", "Minueto en Re menor, BWV Anh. 132", "J. S. Bach (Cuaderno de Ana Magdalena)", "BWV Anh.132", 100.0)
    val anh122 = rep("bach-anh122", "Marcha en Re mayor, BWV Anh. 122", "C. P. E. Bach (Cuaderno de Ana Magdalena)", "BWV Anh.122", 100.0)
    val clementi36 = rep("clementi-36-1", "Sonatina Op. 36 n.º 1 (I. Spiritoso)", "M. Clementi", "Clementi 6 Sonatinas Op.36", 120.0)
    val spindlerCanc = rep("spindler-cancion", "Canción sin palabras", "F. Spindler", "Spindler", 90.0)
    // Partituras libres añadidas al ajustar el temario a los programas de los conservatorios
    val tch6 = rep("tchaikovsky-39-06", "La muñeca enferma, Op. 39 n.º 6", TCH, "Tchaikovsky Op.39", 50.0)
    val tch9 = rep("tchaikovsky-39-09", "La muñeca nueva, Op. 39 n.º 9", TCH, "Tchaikovsky Op.39", 110.0)
    val tch10 = rep("tchaikovsky-39-10", "Mazurca, Op. 39 n.º 10", TCH, "Tchaikovsky Op.39", 126.0)
    val tch18 = rep("tchaikovsky-39-18", "Canción napolitana, Op. 39 n.º 18", TCH, "Tchaikovsky Op.39", 76.0)
    val tch21 = rep("tchaikovsky-39-21", "Dulce ensueño, Op. 39 n.º 21", TCH, "Tchaikovsky Op.39", 76.0)
    val cz599n63 = rep("czerny-599-63", "Estudio Op. 599 n.º 63", "C. Czerny (El primer maestro de piano, Op. 599)", "Czerny Op.599", 84.0)
    val cz599n69 = rep("czerny-599-69", "Estudio Op. 599 n.º 69", "C. Czerny (El primer maestro de piano, Op. 599)", "Czerny Op.599", 76.0)
    val bwv933 = rep("bach-bwv933", "Pequeño preludio en Do mayor, BWV 933", "J. S. Bach", "BWV 933", 76.0)
    val bwv935 = rep("bach-bwv935", "Pequeño preludio en Re menor, BWV 935", "J. S. Bach", "BWV 935", 76.0)
    val bwv936 = rep("bach-bwv936", "Pequeño preludio en Re mayor, BWV 936", "J. S. Bach", "BWV 936", 96.0)
    val mozartKV1 = rep("mozart-kv1", "Minueto en Sol mayor, KV 1", "W. A. Mozart", "Mozart Minuet K.1", 104.0)
    val mozartKV5 = rep("mozart-kv5", "Minueto en Fa mayor, KV 5", "W. A. Mozart", "Mozart Minuet K.5", 92.0)
    val telemannTanz = rep("telemann-tanzchen", "Pequeña danza (Tänzchen) en Re mayor", "G. Ph. Telemann", "Telemann Tänzchen", 88.0)
    val attwood = rep("attwood-sonatina-sol", "Sonatina en Sol mayor (I. Allegro)", "Th. Attwood", "Attwood Sonatina G major", 104.0)
    val latourRondo = rep("latour-rondo", "Rondó de la Sonatina n.º 1", "T. Latour", "Latour Sonatina No.1", 80.0)
    val diabelli168 = rep("diabelli-168-1", "Sonatina Op. 168 n.º 1 en Fa mayor (I. Moderato cantabile)", "A. Diabelli", "Diabelli Op.168", 112.0)
    val clementi36iii = rep("clementi-36-1-vivace", "Sonatina Op. 36 n.º 1 (III. Vivace)", "M. Clementi", "Clementi 6 Sonatinas Op.36", 80.0)
    val lem12 = rep("lemoine-37-12", "Estudio n.º 12", "H. Lemoine (Estudios infantiles Op. 37)", "Lemoine Op.37", 100.0)
    val lem39 = rep("lemoine-37-39", "Estudio n.º 39", "H. Lemoine (Estudios infantiles Op. 37)", "Lemoine Op.37", 108.0)
    val lem50 = rep("lemoine-37-50", "Estudio n.º 50", "H. Lemoine (Estudios infantiles Op. 37)", "Lemoine Op.37", 88.0)
    val gurlitt82a = rep("gurlitt-82-a", "Estudio en La menor, Op. 82", "C. Gurlitt", "Gurlitt Op.82", 80.0)
    val gurlittSueno = rep("gurlitt-traumerei", "Ensueño (Träumerei)", "C. Gurlitt", "Gurlitt", 100.0)

    // Beyer, Escuela preparatoria Op. 101: los primeros números son para la mano derecha sola
    // (la otra línea del fichero es el acompañamiento del profesor, que no se usa).
    private fun beyerMD(n: Int, file: String) = rep(file, "Ejercicio n.º $n (Escuela preparatoria Op. 101)", "F. Beyer", "Beyer Vorschule Op.101", 66.0,
        "Solo para la mano derecha, en posición de Do: dedo 1 (pulgar) en el Do central.").let { mano(it, "R", 66.0, sufijo = false) }
        // El original está una octava más arriba: aquí se escribe en la posición en la que se empieza a leer
        .let { it.copy(source = (it.source as PieceSource.Repertorio).copy(transposeR = -12)) }
    val beyer8 = beyerMD(8, "beyer-08")
    val beyer9 = beyerMD(9, "beyer-09")
    val beyer10 = beyerMD(10, "beyer-10")

    /** La parte de una sola mano de una obra real: el primer paso antes de tocarla con las dos. */
    internal fun mano(p: Piece, h: String, tempo: Double? = null, sufijo: Boolean = true): Piece {
        val src = p.source as PieceSource.Repertorio
        val nombre = if (h == "R") "mano derecha" else "mano izquierda"
        return p.copy(
            id = p.id + if (h == "R") "-md" else "-mi",
            title = if (sufijo) "${p.title} · $nombre" else p.title,
            source = src.copy(hand = h),
            maxTempo = tempo ?: p.maxTempo,
            note = if (sufijo) "Primero cada mano por separado: aquí solo se toca y se evalúa la $nombre." else p.note,
        )
    }
    internal fun lento(p: Piece, tempo: Double) = p.copy(maxTempo = tempo)

    // ------------------------------------------------------------------ técnica (escalas, arpegios y acordes: ejercicios estándar generados)
    private fun tec(courseId: String, step: Int, n: Int, type: TechniqueType, key: String, hands: TechniqueHands, oct: Int = 1, value: Double = 1.0, tempo: Double = 80.0, staccato: Boolean = false): Item {
        val spec = TechniqueSpec(type, key, hands, oct, value, tempo, staccato)
        val id = "$courseId-p$step-t$n"
        return Item(id, ItemKind.TECNICA, spec.title, listOf(Piece("tec-$id", spec.title, "Ejercicio técnico", PieceSource.Tecnica(spec))))
    }

    private fun slot(courseId: String, step: Int, n: Int, kind: ItemKind, options: List<Piece>, required: Int = 1, title: String? = null, optional: Boolean = false, note: String? = null) =
        Item("$courseId-p$step-o$n", kind, (title ?: kind.etiqueta) + " (elige $required de ${options.size})", options, required, optional, note)

    private fun repaso(courseId: String, step: Int) =
        Item("$courseId-p$step-repaso", ItemKind.REPASO, "Prueba de fin de curso: vuelve a tocar 3 obras ya superadas", emptyList(), required = 3)

    // ------------------------------------------------------------------ 1.º curso (EB)
    // Programaciones oficiales de 1.º de Enseñanzas Básicas (p. ej. CPM de Getafe, Guadalajara, Montoro):
    // curso dividido en tres trimestres, con técnica (posiciones fijas, escala de Do, acordes), estudios
    // (Czerny, Beyer, Duvernoy, Lemoine) y obras (Para niños de Bartók, Cuadernos de los Mozart...).
    private val c1 = "eb1"
    private val curso1 = Course(c1, Course.ETAPA_BASICAS, 1, true, listOf(
        Step(c1, 1, "1.er trimestre", "De los ejercicios de cinco dedos a las primeras obras, poco a poco: primero piezas reales con la mano derecha sola, luego con la izquierda y al final las dos manos juntas: melodía con acompañamiento. Nunca hay que mover la mano.", listOf(
            tec(c1, 1, 1, CINCO_DEDOS, "C", MD, tempo = 60.0),
            slot(c1, 1, 1, ItemKind.METODO, listOf(beyer8, beyer9, beyer10, mano(czRec1, "R", 72.0), mano(czRec2, "R", 72.0), mano(beyer38, "R", 72.0)), 4, "Paso 1 · Mano derecha sola"),
            tec(c1, 1, 2, CINCO_DEDOS, "C", MI, tempo = 60.0),
            slot(c1, 1, 2, ItemKind.METODO, listOf(mano(czRec1, "L", 72.0), mano(czRec2, "L", 72.0), mano(beyer38, "L", 72.0), mano(gurlittSonatina, "L", 72.0)), 3, "Paso 2 · Mano izquierda sola"),
            tec(c1, 1, 3, CINCO_DEDOS, "C", MJ, tempo = 60.0),
            slot(c1, 1, 4, ItemKind.ESTUDIO, listOf(lento(czRec1, 84.0), lento(czRec2, 84.0), lento(beyer38, 84.0), gurlittSonatina), 2, "Paso 3 · Las dos manos: melodía y acompañamiento"),
        )),
        Step(c1, 2, "2.º trimestre", "Cambios de posición, primeras extensiones y paso del pulgar. Escala de Do y posición de Sol. Primeras danzas.", listOf(
            tec(c1, 2, 1, CINCO_DEDOS, "G", MD, tempo = 76.0),
            tec(c1, 2, 2, CINCO_DEDOS, "G", MI, tempo = 76.0),
            tec(c1, 2, 3, ESCALA, "C", MD, tempo = 72.0),
            tec(c1, 2, 4, ESCALA, "C", MI, tempo = 72.0),
            slot(c1, 2, 1, ItemKind.ESTUDIO, listOf(czRec3, cz139n2, cz139n1), 2, "Estudios"),
            slot(c1, 2, 2, ItemKind.CLASICA, listOf(lmBurlesca, diabLandler, streabbogVals, mozartKV2), 2, "Obras clásicas y danzas"),
            slot(c1, 2, 3, ItemKind.MODERNA, listOf(bfc1, bfc26, bfc9), 1, "Obra moderna"),
        )),
        Step(c1, 3, "3.er trimestre", "Escala de Do a manos juntas y en movimiento contrario, primer arpegio y acordes. Estudios y obras de distintos estilos, y prueba de fin de curso.", listOf(
            tec(c1, 3, 1, ESCALA, "C", MJ, tempo = 72.0),
            tec(c1, 3, 2, ESCALA_CONTRARIA, "C", MJ, tempo = 72.0),
            tec(c1, 3, 3, ARPEGIO, "C", MD, tempo = 72.0),
            tec(c1, 3, 4, ACORDES, "C", MJ, tempo = 72.0),
            tec(c1, 3, 5, ESCALA, "G", MD, tempo = 76.0),
            slot(c1, 3, 1, ItemKind.ESTUDIO, listOf(duv2, duv3, duv6, duv16, lem1, lem2), 2, "Estudios"),
            slot(c1, 3, 2, ItemKind.CLASICA, listOf(lmMinueto, wolfMinueto, mozartKV3, anh114), 2, "Obras barrocas y clásicas"),
            slot(c1, 3, 3, ItemKind.MODERNA, listOf(bfc2, bfc17, bfc1, bfc26, bfc9), 2, "Obras modernas (Bartók, Para niños)"),
            repaso(c1, 3),
        )),
    ))

    // ------------------------------------------------------------------ 2.º curso (EB)
    // Programaciones oficiales de 2.º (Montoro: 8 obras de estilos distintos; Guadalajara: 2 estudios y 4 obras
    // por curso como mínimo; Getafe: Czerny, Ana Magdalena, Schumann...): escalas en dos octavas, arpegios y
    // acordes; estudios; obras barroca, clásica, romántica y moderna; prueba final.
    private val c2 = "eb2"
    private val curso2 = Course(c2, Course.ETAPA_BASICAS, 2, true, listOf(
        Step(c2, 1, "1.er trimestre", "Escalas de Do y Sol en dos octavas. Estudios de Czerny, Lemoine y Duvernoy. Danzas barrocas del Cuaderno de Ana Magdalena y una obra moderna.", listOf(
            tec(c2, 1, 1, ESCALA, "C", MD, oct = 2, tempo = 80.0),
            tec(c2, 1, 2, ESCALA, "C", MI, oct = 2, tempo = 80.0),
            tec(c2, 1, 3, ESCALA, "G", MJ, oct = 1, tempo = 76.0),
            tec(c2, 1, 4, ACORDES, "G", MJ, tempo = 72.0),
            slot(c2, 1, 1, ItemKind.ESTUDIO, czerny821 + listOf(lem4, lem5, duv1, duv9, duv10), 3, "Estudios"),
            slot(c2, 1, 2, ItemKind.BARROCA, listOf(anh114, anh113, anh116, anh115, anh132, haendelMenuet, pol117a), 2, "Obras barrocas"),
            slot(c2, 1, 3, ItemKind.MODERNA, listOf(bfc10, bfc11, bfc15, bfc19, bfc22), 1, "Obra moderna (Bartók, Para niños)"),
        )),
        Step(c2, 2, "2.º trimestre", "Escalas de Sol, Fa y La menor; arpegios en dos octavas. Estudios, una sonatina u obra clásica y obras románticas.", listOf(
            tec(c2, 2, 1, ESCALA, "G", MD, oct = 2, tempo = 80.0),
            tec(c2, 2, 2, ESCALA, "G", MI, oct = 2, tempo = 80.0),
            tec(c2, 2, 3, ESCALA, "Am", MJ, oct = 1, tempo = 72.0),
            tec(c2, 2, 4, ESCALA, "F", MD, oct = 2, tempo = 80.0),
            tec(c2, 2, 5, ARPEGIO, "C", MD, oct = 2, tempo = 72.0),
            tec(c2, 2, 6, ARPEGIO, "C", MI, oct = 2, tempo = 72.0),
            slot(c2, 2, 1, ItemKind.ESTUDIO, czerny821b + czerny840 + listOf(duv7, duv8, duv11, duv13, duv15), 3, "Estudios"),
            slot(c2, 2, 2, ItemKind.CLASICA, listOf(mozartKV2, kuhlauAndante, haendelSonatina, clementi36, kuhlauAllegro, beethoven492, kuhlauRondo), 1, "Sonatina u obra clásica"),
            slot(c2, 2, 3, ItemKind.ROMANTICA, listOf(sch1, sch2, sch3, sch4, sch5, sch6, sch10, tchPrayer, tchFrench, spindlerCanc, gurlittSueno), 2, "Obras románticas"),
        )),
        Step(c2, 3, "3.er trimestre", "Escalas de Re y Mi menor, escala en corcheas y en movimiento contrario. Estudios de Burgmüller, Lemoine y Duvernoy, danza barroca, obra moderna y prueba de fin de curso.", listOf(
            tec(c2, 3, 1, ESCALA, "D", MJ, oct = 1, tempo = 76.0),
            tec(c2, 3, 2, ESCALA, "Em", MD, oct = 2, tempo = 76.0),
            tec(c2, 3, 3, ESCALA, "C", MJ, oct = 2, value = 0.5, tempo = 66.0),
            tec(c2, 3, 4, ESCALA_CONTRARIA, "C", MJ, oct = 1, tempo = 80.0),
            tec(c2, 3, 5, ARPEGIO, "G", MD, oct = 2, tempo = 72.0),
            slot(c2, 3, 1, ItemKind.ESTUDIO, listOf(candeur, pastorale, innocence, progres, arabesque, sch14) + czerny840b + listOf(lem7, lem14, lem17, duv18, duv19), 2, "Estudios"),
            slot(c2, 3, 2, ItemKind.BARROCA, listOf(pol119, pol128, march127, air131, musette, anh122), 1, "Danza barroca"),
            slot(c2, 3, 3, ItemKind.MODERNA, listOf(bartok, bfc8, bfc23, bfc27, bfc4, bfc18, bartokEslovaca, satieEnf, gym1, gym3, danseMaigre, streabbog), 1, "Obra moderna"),
            repaso(c2, 3),
            Item("$c2-p3-o4", ItemKind.ESPANOLA, "Obra española (próximamente)", emptyList(), optional = true,
                note = "Todavía no he encontrado obras españolas de este nivel con partitura libre y fiable. Puedes usar el modo diversión mientras tanto."),
        )),
    ))

    /**
     * Primer programa (1.º y 2.º por trimestres). Ya no se muestra: lo sustituyen los 10 cursos de la Escuela
     * (Conservatorio). Se conserva solo para que el historial guardado siga encontrando sus elementos y piezas.
     */
    val courses: List<Course> = listOf(curso1, curso2)

    /** Trimestres del programa y lecciones de los métodos de enseñanza (para buscar elementos y piezas por id). */
    val allSteps: List<Step> get() = courses.flatMap { it.steps } + MethodsData.allLessons + UnitCourses.allSteps

    fun course(id: String) = courses.first { it.id == id }
    fun step(id: String) = allSteps.first { it.id == id }
    fun item(id: String) = allSteps.flatMap { it.items }.first { it.id == id }

    /** Todas las piezas conocidas (para buscarlas por id). */
    val allPieces: Map<String, Piece> by lazy {
        allSteps.flatMap { s -> s.items.flatMap { it.options } }.associateBy { it.id }
    }
}
