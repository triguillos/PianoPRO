package com.pianopro.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pianopro.app.ui.MainViewModel
import com.pianopro.app.ui.Navy
import com.pianopro.app.ui.PScaffold
import com.pianopro.app.ui.SectionCard

/** Un apartado de la ayuda: qué hace la función y dónde se activa. */
private class HelpTopic(val title: String, val what: String, val how: String)

private val HELP = listOf(
    HelpTopic("Usuarios",
        "Varios alumnos en el mismo aparato, cada uno con su progreso, su última actividad y su historial.",
        "Inicio > icono de persona. El historial se exporta e importa (JSON) en Configuración > Usuarios e historial."),
    HelpTopic("Métodos de enseñanza y Conservatorio",
        "Todos los cursos en un sitio: Iniciación (desde cero), Piano moderno y Conservatorio, con los 10 cursos oficiales (1.º a 4.º de Enseñanzas Básicas y 1.º a 6.º de Profesionales). Cada curso tiene unidades con su clase, técnica, lectura, oído y obras por escalones de tempo, la sesión de cada día y un examen por trimestre. Además, métodos complementarios más cortos (Piano clásico, Bartók).",
        "Inicio > Métodos de enseñanza. En Conservatorio eliges el curso. El primer programa por trimestres sigue en Conservatorio > Archivo si lo llegaste a usar."),
    HelpTopic("Escuchar una pieza",
        "La app toca la partitura por el altavoz o por tu piano conectado, con un cursor que la sigue. Velocidad, manos separadas y volumen ajustables.",
        "En la ficha de cualquier pieza, apartado Escuchar. «Mi piano» o «Altavoz» elige por dónde suena. Con «Pianista virtuoso» en Normal la toca como un pianista, con matices y algo de imprecisión humana, distinta cada vez (también en la playlist). En PRO además entiende la forma, la armonía y el estilo, y puedes elegir pianista, estilo y expresión."),
    HelpTopic("Evaluar tu interpretación",
        "Con el piano conectado por USB, la app puntúa de 0 a 10 (en pasos de 0,25): notas, pulso, tempo, articulación, coordinación, dinámica y pedal. Marca los fallos compás a compás y dice qué te falta para superar la pieza (nota 7 o más y al menos el 80 % del tempo).",
        "Ficha de la pieza > Evaluar. Empieza a grabar al tocar la primera nota y termina sola al acabar."),
    HelpTopic("Modo ensayo",
        "Ensaya por manos y compases o frases detectadas. «Esperar mis notas» espera a que aciertes; «Al tempo» va a ritmo y puede subir la velocidad cuando aciertas. Repite en bucle y propone los compases donde más fallas.",
        "Ficha de la pieza > Modo ensayo. Elige mano, compases o frase y el modo."),
    HelpTopic("Ensayo guiado",
        "La app te lleva paso a paso por cada frase: mano derecha, izquierda, juntas despacio, juntas al ritmo y encadenada con la anterior. Con «⏸ Pausa» se congela todo. Puedes impedir que baje la velocidad cuando fallas.",
        "Modo ensayo > pestaña Ensayo guiado. «Progresar» aparece al superar un paso."),
    HelpTopic("Partitura en movimiento",
        "En el ensayo, la partitura te marca el momento exacto de cada nota, de dos formas: «Notas que se mueven» (la partitura va en una sola línea y avanza hacia una línea azul fija) o «Cursor que avanza» (las notas quietas y el cursor de siempre se desliza por la partitura al tempo). Las notas van en su pulso (el doble de distancia es el doble de tiempo), con una barra que dura lo que la nota y una rejilla de pulsos. Cada nota que te toca se enciende al acercarse, destella al llegar a la línea y se queda verde si la tocas bien o roja si fallas o llegas tarde. «Al ritmo» empieza con un compás de cuenta; con «Esperar mis notas» la partitura se para en cada nota hasta que la tocas. La velocidad se cambia en plena vuelta con − / + (esperando tus notas, al momento).",
        "Modo ensayo > «Seguimiento», encima de la partitura: Normal, Cursor que avanza o Notas que se mueven."),
    HelpTopic("Metrónomo",
        "Metrónomo de 5 en 5 que empieza al tempo de la obra. Puedes ajustar su volumen, elegir doble tono (el primer pulso del compás suena distinto) o tono simple, y el sonido del clic cuando suena por el piano.",
        "Tarjeta Metrónomo en la ficha de la pieza o en el modo ensayo: interruptor, −5 / +5, Volumen y Tono. Solo suena uno a la vez: si el ejercicio trae el suyo, manda ese."),
    HelpTopic("Configuración",
        "Todo lo que se puede ajustar, en un solo sitio: volúmenes, metrónomo, partitura, cómo toca la app, ensayo, playlists, modo orquesta y acompañador, además del piano, los usuarios y la copia en la nube. Son los mismos ajustes que hay en cada pantalla: si cambias uno aquí, cambia allí.",
        "Botón «Configuración» arriba en Inicio, y la rueda dentada arriba en las demás pantallas."),
    HelpTopic("Leer la partitura",
        "Cursor que sigue lo que suena, digitación automática (puedes corregir dedos tocando una nota), compases por línea, colores por nota (Do a Si), notas proporcionales a su duración, líneas de subdivisión que cruzan las dos manos y armadura nota a nota.",
        "Botones encima de la partitura: Cursor, Nº de compás (ocultar los números de compás), Digitación, botón de colores (puntitos) y botón «Duración» (proporcionales, subdivisión y armadura nota a nota)."),
    HelpTopic("Profesor (análisis de la obra)",
        "Analiza la obra como un profesor: dificultad y técnica que pide (velocidad, saltos, acordes, pasos del pulgar, independencia de manos); contexto del compositor y del tipo de pieza, carácter y plan de matices; tonalidad, escala y modulaciones; acordes compás a compás con su grado (I, IV, V7…) y las cadencias; frases y forma (qué se repite: A A B A); ritmo, textura y lectura; escalas, arpegios y acordes que aparecen, con su ejercicio técnico; puntos clave y críticos con su consejo; dónde fallas más en tus ensayos; y un plan de estudio con el orden de las secciones (de la más difícil a la más fácil) y los tempos de partida y objetivo.",
        "Botón 🎓 «Profesor» arriba, en la ficha de cualquier pieza (Formación o Diversión) y en el modo ensayo. «▶ Practicar» abre esos compases en el ensayo libre (o el ejercicio técnico). Los fallos se recogen solos cada vez que ensayas."),
    HelpTopic("Arreglador",
        "Simplifica una canción en varios grados (de sin arreglo a profundo) o mano por mano, y puede pasarla a una tonalidad fácil. La partitura, la digitación y la evaluación usan el arreglo, pero tocar con arreglo no cuenta para superar la pieza.",
        "Selector «Arreglo» en la ficha de la pieza."),
    HelpTopic("Modo diversión",
        "Tu biblioteca de canciones en MIDI, MusicXML (.musicxml, .mxl) o MuseScore (.mscz, .mscx). Se reproducen, ensayan y evalúan igual que las del programa. Se ordenan por fecha o alfabéticamente. Arriba del todo sale la última que abriste, y con la chincheta 📌 puedes fijar las que quieras.",
        "Inicio > Modo diversión > «Importar MIDI, MusicXML o MuseScore»: puedes marcar varias canciones a la vez."),
    HelpTopic("Compartir con PianoPRO",
        "Desde el navegador, la carpeta de Descargas o cualquier app, una partitura MIDI, MusicXML o MuseScore se manda a PianoPRO con «Compartir» o «Abrir con», y entra sola en tu modo diversión (puedes mandar varias a la vez).",
        "En la otra app: Compartir (o Abrir con) > PianoPRO."),
    HelpTopic("Partituras libres",
        "Buscador de partituras gratuitas y legales con descarga directa: PDMX (más de 32 000 subidas a MuseScore como dominio público o CC0, casi 10 000 de piano), Mutopia (clásica) e IMSLP (clásica; la obra se abre en el navegador de la app y allí eliges el fichero). Acepta palabras en español (vals, nocturno, villancico, nana...) y las busca también en inglés. Pulsa un resultado y la canción entra en tu biblioteca.",
        "Modo diversión > «Buscar partituras libres»."),
    HelpTopic("Buscar y descargar partituras",
        "Buscador que mira a la vez en varias webs de partituras (Mutopia, MuseScore, NinSheetMusic, IMSLP...) y lo junta en una lista. Lo que descargas entra solo en tu biblioteca.",
        "Modo diversión > «Navegar por webs de partituras»."),
    HelpTopic("Playlist",
        "Toca seguidas las canciones que elijas, tal cual vienen en el MIDI (sin arreglos), con un descanso entre ellas. Reproducción aleatoria y continua (al acabar vuelve a empezar), volumen y «Reiniciar canción», que la vuelve a tocar con otra interpretación (otro estilo, pianista y matices si el Pianista virtuoso PRO está en Automático).",
        "Inicio > Playlists, o Modo diversión > Playlists. Añade canciones con «Añadir a playlist». Los interruptores Aleatoria y Continua y el volumen están arriba; Pausa, Siguiente y Reiniciar, en la tarjeta de lo que suena."),
    HelpTopic("Retomar",
        "La app recuerda la última unidad, ejercicio u obra en la que estuviste en cualquier curso, para volver a ella de un toque (con «Atrás» llevándote a su unidad y a su curso).",
        "Tarjeta «Retomar» arriba en Inicio y en Métodos de enseñanza."),
    HelpTopic("Modo orquesta",
        "Tu piano suena como otro instrumento: 145 sonidos con buscador (cuerdas, vientos, sintes, retro...). Puede silenciar el sonido propio del piano.",
        "Inicio > Modo orquesta. Si se corta el sonido, «Reiniciar sonido»."),
    HelpTopic("Acompañador",
        "Improvisa y la app te acompaña: detecta la tonalidad, elige acordes y toca con el estilo, tempo y compás que quieras. Si dejas de tocar, espera a que vuelvas.",
        "Inicio > Acompañador."),
    HelpTopic("Piano por USB",
        "Conecta el piano (USB TO HOST) con un cable OTG. La app lo detecta sola, puede sonar por él y evaluarte. Con el piano conectado la pantalla no se apaga.",
        "Configuración > Piano (MIDI por USB): Buscar, Conectar y «Probar sonido en el piano»."),
    HelpTopic("Actualizaciones",
        "La app puede buscar si hay una versión nueva publicada en GitHub y ofrecerte instalarla.",
        "Configuración > «Buscar actualizaciones»."),
)

/** Novedades de cada versión, de la más reciente a la más antigua (resumidas). */
private val CHANGES = listOf(
    "0.14.21" to "Volumen del piano desde la app: ahora usa la misma orden que Smart Pianist de Yamaha (ARIUS/Clavinova). 100 % = volumen de fábrica del piano; puede subir hasta 125 %. Lo que toca la app en el piano sube y baja contigo, y también el metrónomo cuando suena por el piano.",
    "0.14.20" to "Nuevo botón «Configuración» (arriba en Inicio, y la rueda dentada en las demás pantallas) con todo lo configurable junto: volúmenes, metrónomo, partitura, cómo toca la app, ensayo, playlists, modo orquesta y acompañador. Metrónomo único: si un ejercicio trae el suyo ya no suena a la vez el de la tarjeta, y si lo tienes encendido sigue marcando el pulso junto a la banda. La cuenta del metrónomo tampoco se queda sonando al salir de una evaluación. Modo diversión: arriba del todo aparece la última canción que abriste, con «Seguir ensayando», y una chincheta 📌 para fijar las que quieras.",
    "0.14.18" to "Ensayo: «Autonivel del acompañamiento» (activado de serie). La otra mano o la banda que toca la app ya no suena con un volumen fijo: sigue la fuerza con la que tocas tú (en canciones como Martinillo ya no queda tan bajo). Con el deslizador eliges cuánto respecto a ti: 90 % = un poco por debajo, para que tu melodía se oiga encima. Nuevo «Volumen del piano desde la app»: con el piano conectado, sube o baja todo lo que suena en él (lo que tocas tú y la app) sin tocar la rueda, como hace la app de Yamaha; la rueda del piano sigue siendo el máximo y el metrónomo mantiene su volumen.",
    "0.14.17" to "«¡Has terminado la práctica de hoy!» ya solo sale al terminar la unidad entera: antes podía salir a mitad de una canción por pasos (con el 80 % superado y el paso a tempo pendiente). La sesión de hoy incluye siempre los pasos que faltan de la canción empezada. En la lista de pasos se ve la nota de cada uno, y se quita la estrella, que solo significaba «elegida».",
    "0.14.16" to "Cada ejercicio de una unidad muestra arriba la ficha «Qué hay que hacer»: en qué unidad y ejercicio estás, qué se pide y un botón «📖 Teoría de la unidad» para releer la clase sin salir. Las pruebas a primera vista ya no ofrecen Escuchar ni Ensayar. Los exámenes ya no aparecen con el número 1.9, 2.9…",
    "0.14.15" to "Se quita todo lo del PDF asociado a las canciones: el navegador de webs ya no descarga ni asocia PDF, y la ficha de la canción ya no muestra el PDF. Para seguir la música, usa la partitura de la app.",
    "0.14.14" to "Modo diversión: se quita el botón «Asociar PDF» (y «Cambiar PDF») de cada canción.",
    "0.14.13" to "Ensayo guiado: al pulsar el botón verde «Progresar» empiezas el paso siguiente al momento, sin tener que pulsar «Continuar el ensayo guiado». Y ya no vuelve a pasar que, tras pulsarlo, el ensayo se quedara sin cursor y sin escucharte hasta parar y volver a empezar.",
    "0.14.12" to "Compositor, «Desde mi idea» (antes «Terminar mi idea»): ahora tu melodía es la base de una obra nueva, no algo intocable. La app toma el dibujo de tu melodía (sus pasos y saltos) y lo transforma como haría un compositor: con el ritmo del estilo o el tuyo más rápido o más lento, invertido, al revés o con notas cambiadas, y con su propio tempo, compás, armonía, forma y matices. Puedes elegir el tempo o dejar el del estilo. Si prefieres lo de antes (tu melodía tal cual al principio y la app la completa), elige «Tal cual, y que la complete».",
    "0.14.11" to "Compositor (en Tocar por gusto): la app compone para piano. «Por estilos»: 46 estilos (pop, jazz, blues, boogie, ragtime, bossa, tango, flamenco, salsa, celta, japonés, cine, videojuego, nana, barroco, romántico…) o «Automático»; eliges tonalidad, tempo y duración, la escuchas (también con el pianista virtuoso) y ves cómo está hecha. «Clásico»: obras a la manera de los grandes maestros: preludio e invención a dos voces (Bach), coral a cuatro voces, minueto, sonatina, tema y variaciones (Mozart), sonata dramática (Beethoven), nocturno y vals (Chopin) y pieza de carácter (Schumann), con su forma, modulaciones y conducción de voces. «Terminar mi idea»: tocas con la derecha una melodía corta (en el piano o en el teclado de la pantalla) y la app entiende su tempo, compás y tonalidad, la armoniza y la convierte en una pieza completa en el estilo que elijas. «Improvisar»: la app improvisa sola sin parar para escucharla o tocar encima; le cambias el estilo, la tonalidad, el tempo y la energía mientras suena y con «Terminar con un final» acaba con una coda. «Ejercicios a medida» (también en Tu progreso): la app aprende de tus evaluaciones qué notas te cuestan (saltos, acordes, notas rápidas, puntillo, la izquierda, las alteraciones, el pulso, el tempo) y te escribe estudios cortos de tu nivel para trabajarlo. Todo lo compuesto (salvo la improvisación) se guarda con «Guardar MIDI»: queda en el Modo diversión para verlo en partitura, practicarlo y evaluarte, y puedes exportar el archivo .mid.",
    "0.14.10" to "Partitura en PDF: en la pantalla de cada obra o canción, el botón «PDF» de arriba prepara la partitura en hojas A4, con su título y compositor, la digitación y los números de compás como los tengas puestos y los colores de las notas si los usas. Luego puedes compartirla (WhatsApp, correo, Drive…), guardarla donde quieras o abrirla para imprimir.",
    "0.14.9" to "Canciones del modo diversión (MIDI, MusicXML…): al abrir una, la app te dice si se puede tocar con un solo pianista y un piano. Busca el mejor reparto entre tus dos manos y comprueba que todas las notas estén en las 88 teclas, que lo que suena a la vez quepa en dos manos (5 dedos y una décima por mano como mucho), que dé tiempo a hacer los saltos, que ninguna mano tenga que ir más rápido de lo posible y si hay demasiados acordes que solo se podrían arpegiar (típico de música para dos pianos o con varios instrumentos). En «Detalles» ves cada problema con sus compases. Si no se puede tocar, te propone el arreglo más suave que la deja tocable y lo aplicas con «Simplificar». Además, el Arreglador sube o baja de octava las notas que se salen del teclado.",
    "0.14.8" to "Copia en la nube: en Piano y ajustes, «Copia en la nube». Entras una vez con tu cuenta de Google (la misma de Amigos) y se guardan todos los usuarios de la tablet con su progreso, las canciones del modo diversión (MIDI y MusicXML), las playlists, las grabaciones de las evaluaciones y los ajustes. La copia se actualiza sola al salir de la app (si hay internet y algo ha cambiado), o con «Guardar copia ahora». Al instalar PianoPRO en otra tablet, en la pantalla de bienvenida o en Ajustes eliges la copia y pulsas «Recuperar»: se añade todo sin borrar lo que ya hubiera. Cada tablet guarda su propia copia y cada cuenta solo puede ver la suya. Tu lista de amigos ya estaba guardada en tu cuenta.",
    "0.14.7" to "Evaluar: al pulsar «Estoy listo» la pantalla baja sola hasta la partitura y el cursor se pone en la primera nota, sin tener que desplazarla a mano ni esperar a tocar. Al tocar tu primera nota la partitura ya no desaparece ni se vuelve a dibujar: se queda quieta y solo empiezan el cursor y la evaluación. Si la habías desplazado y no se ve, se vuelve a colocar sola.",
    "0.14.6" to "Al terminar la práctica de hoy (el último paso de la «Sesión de hoy» o la unidad entera, p. ej. la 1.2) la app te avisa y te pregunta si quieres seguir avanzando: «Seguir avanzando» abre lo siguiente (si es una unidad nueva, empieza por su clase) y «Terminar por hoy» te lleva a la pantalla principal. Si decides seguir, ese día ya no te lo vuelve a preguntar hasta que termines otra unidad entera. Se quita el metrónomo visual (la barra con la bolita): el metrónomo sonoro sigue igual. Y lo que ya traía la 0.14.5: en todos los cursos y métodos los ejercicios van en orden (cada uno se abre al superar el anterior, y cada unidad al terminar la anterior; los opcionales no bloquean y lo superado siempre se puede repetir), con candado y aviso de qué te falta. La «Sesión de hoy» es ahora exactamente el camino que vas a tocar, en el mismo orden que la unidad y el botón «Al siguiente», con «Sigues por: Unidad X.Y, ejercicio N»; el repaso va aparte. Y al evaluar con banda o acompañamiento, el metrónomo marca el pulso sin parar hasta que tocas tu primera nota: en ese momento empieza la evaluación y entra la banda contigo.",
    "0.14.5" to "El piano se conecta solo al abrir la app, sin desenchufar el cable, y se vuelve a buscar al volver a la app. Si hay varios dispositivos MIDI, se elige el piano USB antes que los virtuales, y si al abrirlo falla, se reintenta.",
    "0.14.4" to "Amigos: el botón rojo de la ventanita de la videollamada ahora termina del todo (cuelga y cierra la conexión con tu amigo). El metrónomo común se puede usar en todos los modos y tiene sus ajustes (volumen, tono, sonido y metrónomo visual) en «Sonido y ajustes del metrónomo» y en el nuevo botón del metrónomo de la ventanita. El tempo y el compás los comparten los dos; el volumen y el sonido los elige cada uno.",
    "0.14.3" to "Llamada de Amigos: nuevo «Filtro de voz», una pequeña red neuronal que deja pasar la voz y apaga lo demás (el piano que se cuele por el micro, ruidos). Solo retrasa un poco la voz (unos 35 ms), nunca las notas ni el metrónomo, y si el aparato no da abasto se aparta solo. Mientras suena el piano de tu amigo también se baja el sonido de la llamada, por si su micro deja pasar su piano. La ventanita flotante lleva debajo botones pequeños: micro, micro automático, filtro de voz, cámara y colgar (cuelga la llamada y seguís tocando). En Amigos, la cara de tu amigo sale centrada también en grande («Centrar su cara»).",
    "0.14.2" to "Llamada de Amigos: por la voz ya no se cuela el piano. Mientras suena (el tuyo o el de tu amigo), tu micro se corta solo y vuelve al parar, sin añadir retraso a las notas ni al metrónomo. Además, supresión de ruido y de eco en la voz. Se puede desactivar con «Micro mientras tocáis». Y se retira el Modo Atril: con las tablets de ahora ya no hace falta.",
    "0.14.1" to "Arreglado: la app se cerraba al abrirla con el piano conectado por USB (fallo de la 0.13.79 y la 0.14.0 al preparar el filtro del eco del piano). Además, si alguna vez se cierra, al volver a abrirla solo se muestra el informe del cierre, para poder copiarlo sin que se vuelva a cerrar.",
    "0.14.0" to "Nueva organización de la app. Inicio: tarjeta «Retomar» con lo último que hiciste (vuelve directamente a esa unidad, ejercicio u obra), acceso a Métodos de enseñanza, tus cursos empezados con su sesión de hoy, y el resto agrupado en «Tocar por gusto» y «Tu progreso». Métodos de enseñanza reúne Iniciación, Piano moderno y Conservatorio, y dentro de Conservatorio están los 10 cursos (4 de Enseñanzas Básicas y 6 de Profesionales). El primer programa de 1.º y 2.º por trimestres queda en Conservatorio > Archivo (tus notas se conservan y cuentan en los cursos nuevos). En la ficha de cada obra, Escuchar, Ensayar y Evaluar están ahora arriba, encima de la partitura, y el metrónomo ocupa una sola línea. En la tablet en horizontal los menús se ven centrados y en varias columnas. Playlist: control de volumen y botón «Reiniciar canción», que vuelve a tocarla con otra interpretación distinta de la anterior. Partitura: nuevo botón «Nº de compás» (junto a «Cursor», encima de la partitura) para ocultar o mostrar los números de compás.",
    "0.13.79" to "Ejercicios y obras de las lecciones: siempre tienes el botón «Al siguiente» (al terminar, aunque no la hayas superado, y también en la pieza y en el ensayo). Lleva a la siguiente pieza o ejercicio de la lección; si era el último, a la lección siguiente, y si no hay más, de vuelta a la lección. «Atrás» desde lo siguiente te devuelve a la lección, no a la pantalla principal. Piano conectado: tus notas ya no se pierden cuando coinciden con las que toca la app (melodía, banda u otra mano). La app averigua sola si tu piano le devuelve las notas que le manda; si no lo hace, no descarta ninguna nota tuya, y si lo hace, solo descarta las que llegan en los pocos milisegundos de ese eco.",
    "0.13.78" to "Amigos: al enviar canciones salen en orden alfabético y con casillas para enviar varias de golpe. Modo diversión: «Seleccionar varias» para añadir muchas canciones a una playlist o enviarlas a un amigo. Compartir playlist con un amigo: le llegan todas sus canciones y la playlist. Las canciones repetidas ya no se duplican en el Modo diversión (cada una guarda una huella de su fichero).",
    "0.13.77" to "Pianista virtuoso PRO: la Expresión también puede ser «Automática» (ahora la de por defecto). La ajusta el pianista según la obra, su estilo y su carácter: más apasionada en lo lento, cantable o en tonalidad menor, más contenida en lo rápido y rítmico, y cada vez un poco distinta. Si la quieres fijar tú, desmarca «Automática» y aparece la barra de contenido a apasionado.",
    "0.13.76" to "Pianista virtuoso PRO: nuevo pianista «Automático» (ahora el de por defecto), que elige quién toca según el estilo de la obra: Lucas en lo romántico, Marta en barroco y pop, Teo en impresionista y jazz, Elena en clásico y vals.",
    "0.13.75" to "Pianista virtuoso PRO: ahora el virtuoso puede estar Apagado, Normal (el de siempre) o PRO. El PRO entiende la obra: encuentra las frases de verdad (cadencias, notas largas, respiraciones), las secciones y las repeticiones (la segunda vez en eco, más intensa o sacando otra voz) y construye un clímax de toda la obra. Reconoce los acordes y la tonalidad para apoyar las disonancias, relajar las resoluciones, respirar antes de un acorde sorpresa y frenar justo en las cadencias. Toca con estilo (barroco, clásico, romántico, impresionista, vals, pop/videojuegos o jazz con swing; en Automático lo elige según la obra), con cuatro pianistas de carácter distinto (Elena, Lucas, Marta y Teo) y un control de expresión de contenido a apasionado. Y cuida los detalles: medio pedal, pedal una corda en los pianísimos (en tu piano por USB), voces interiores, notas repetidas con intención, trinos ligeros, apoyaturas breves y, en la playlist, un ánimo que va cambiando de canción en canción.",
    "0.13.74" to "Videollamada: encuadre automático, la app busca tu cara y la centra aunque estés sentado al piano de lado (se puede quitar). A 4 manos: metrónomo común que suena a la vez en los dos pianos, ajustado al retraso de la conexión; cualquiera de los dos puede encenderlo, cambiar el tempo o el compás.",
    "0.13.73" to "Playlist: botón «Pausa» para congelar la canción justo donde va (o la cuenta atrás del descanso) y «Reanudar» para seguir desde ese punto; en pausa se sueltan todas las notas. Ahora puedes tener varias playlists: créalas, renómbralas o bórralas en la pantalla Playlists, y elige cuál ver y tocar en el desplegable. Cada canción del modo diversión tiene «Añadir a playlist», que despliega tus playlists (marcadas las que ya la tienen) y «Nueva playlist…»; una canción puede estar en varias. Cada playlist guarda su propio descanso entre canciones. Tu playlist de antes se conserva como «Mi playlist».",
    "0.13.72" to "Videollamada en Amigos: al ir a otra pantalla (una partitura, el modo diversión…) os seguís viendo en una ventanita flotante abajo a la derecha, que se puede arrastrar; al tocarla vuelves a Amigos. Arreglado: al terminar la videollamada la app se quedaba congelada y se cerraba.",
    "0.13.71" to "Amigos: videollamada o llamada de voz mientras tocáis juntos (escuchar, que te escuche o 4 manos). Elige \"Sin llamada\", \"Con voz\" o \"Con vídeo\" antes de invitar; quien recibe la invitación puede aceptar sin llamada. Botones para silenciar el micro, apagar o girar la cámara.",
    "0.13.70" to "Pianista virtuoso: pedal más limpio, sin emborronar. Ahora el pedal se cambia como lo haría un pianista: en cada compás, con cada bajo nuevo, antes de que choquen notas a semitono, en las notas de paso de la melodía y en los graves; se levanta justo después de tocar la armonía nueva y se vuelve a pisar un instante después. Si el MIDI trae el pedal pisado durante compases enteros o toda la obra, se limpia igual. Donde no compensa, se toca sin pedal. Amigos: notificaciones cuando te envían una canción, te piden amistad, aceptan tu solicitud o te invitan a tocar. Con la app cerrada, las canciones y solicitudes se avisan en unos 15 minutos.",
    "0.13.69" to "Nuevo: Amigos. Entra con tu cuenta de Google, añade a tus amigos o alumnos por su Gmail y enviaos canciones (llegan a su Modo diversión). Modo escucha: lo que toca uno suena también en el piano del otro. A 4 manos: lo que tocáis los dos suena en los dos pianos. Para tocar juntos los dos tienen que tener la app abierta.",
    "0.13.68" to "Pianista virtuoso: un interruptor nuevo en Escuchar (ficha de cada obra) y en la playlist. Encendido, la app ya no toca el MIDI con exactitud de máquina sino como un pianista: frases que crecen hacia su nota más alta y respiran al final, rubato y ritardando final con calderón, la melodía cantando por encima del acompañamiento y adelantándose un pelo al acorde, primeros tiempos apoyados, ecos cuando una frase se repite, acordes muy abiertos arpegiados, legato, pedal (el del MIDI o uno armónico donde no emborrona; en el piano por USB se pisa el pedal de verdad) y pequeñas imprecisiones de tiempo y fuerza. Cada interpretación se sortea de nuevo, así que nunca suena dos veces igual. Si el MIDI ya trae sus propios matices, se respetan.",
    "0.13.67" to "Digitación clásica: todos los ejercicios de técnica llevan escrita la digitación de los libros de escalas, la que piden los conservatorios (escalas mayores y menores en todas las tonalidades, arpegios, séptimas de dominante y disminuida, cromática, octavas con 1-5 y 1-4 en las negras, terceras dobles 1-3/2-4/3-5, décimas, cinco dedos y acordes). En las obras y canciones, los pasajes de escala, de arpegio y cromáticos se digitan como en los libros según su tonalidad, y la digitación automática ya casi nunca pone el mismo dedo en dos notas vecinas.",
    "0.13.66" to "Escuela PianoPRO: los seis cursos de Enseñanzas Profesionales (grado medio), cada uno con 9 unidades de unas tres semanas y 3 exámenes; el último de 6.º es un simulacro de la prueba de acceso al Superior. Repertorio de conservatorio: Czerny Op. 740 y estudios de Chopin, Sinfonías y El clave bien temperado de Bach, sonatas completas de Haydn, Mozart y Beethoven (hasta la Tempestad y la Appassionata), Chopin, Schubert, Liszt, Brahms, Albéniz (Asturias, Iberia), Debussy, Ravel y Rachmaninov. Tiempo de estudio real: 1 h diaria en 1.º, 1 h 15 en 2.º, 1 h 30 en 3.º y 4.º y 2 h en 5.º y 6.º; en Básicas, 2.º pasa a 40 min, 3.º a 45 y 4.º a 1 h, con una obra más por unidad en 2.º. Técnica nueva: escalas en octavas, terceras y décimas y arpegio de séptima disminuida.",
    "0.13.65" to "Escuela PianoPRO: los cuatro cursos de Enseñanzas Básicas (1.º a 4.º), cada uno con 12 unidades de unas dos semanas y 3 exámenes trimestrales; el último de 4.º es un simulacro de la prueba de acceso a Profesional. Cada unidad trae la clase, técnica (escalas de hasta cuatro octavas, arpegios, cromática, séptima de dominante), tres lecturas y cuatro opcionales, oído, un estudio y dos obras por escalones de tempo, primera vista y obras opcionales. Repertorio real de conservatorio: Duvernoy, Lemoine, Czerny (Op. 299), Burgmüller, Bertini, el Cuaderno de Ana Magdalena, pequeños preludios e Invenciones de Bach, Händel, Rameau, Scarlatti, Clementi, Kuhlau, Haydn, Mozart, Beethoven, Schumann, Tchaikovsky, Grieg, Mendelssohn, Chopin, Liszt, Brahms, Granados, Satie y Bartók. Oído: nuevos ejercicios de intervalos y acordes aumentados y de séptima disminuida.",
    "0.13.64" to "El profesor recomienda ejercicios para cada obra, también en Diversión y en tus partituras: la posición o la escala de su tonalidad, su arpegio, los acordes de la izquierda y estudios para su dificultad (corcheas, puntillo, terceras, saltos). Salen en la ficha de la obra y en el ensayo, con un botón para hacer cada uno.",
    "0.13.63" to "La rutina diaria de técnica se escoge según la unidad: la misma tonalidad y el mismo tipo de ejercicio que estás estudiando, y siempre una escala cuando ya las conoces.",
    "0.13.62" to "Nueva «Escuela PianoPRO · Iniciación»: el curso preparatorio del conservatorio para aprender desde cero leyendo partitura. 17 unidades semanales y 3 exámenes (técnica, repertorio, primera vista y oído). Cada unidad: la clase, dos ejercicios de técnica, tres lecturas graduadas a una y dos manos (y cuatro más opcionales), oído y ritmo, dos obras por escalones de tempo (canciones y obras reales de Beyer, Czerny, Gurlitt, Diabelli, los Mozart, Bartók…) y una prueba a primera vista. La sesión diaria incluye ahora unos minutos de lectura y una rutina de técnica: las escalas y ejercicios ya superados no desaparecen, vuelven cada día por turnos, en los dos cursos. En Piano moderno, el contador ya distingue unidades y exámenes y los calentamientos salen como técnica.",
    "0.13.61" to "«Partituras libres»: ya aparecen y se descargan las partituras de PDMX (en la 0.13.59 y 0.13.60 la búsqueda en PDMX fallaba), y los resultados de PDMX, Mutopia e IMSLP salen mezclados por relevancia.",
    "0.13.60" to "«Piano moderno» ampliado a unos seis meses: 26 unidades semanales y un examen por nivel. Cada unidad trae calentamiento técnico, ejercicio de oído y ritmo (reconocer acordes y grados, repetir ritmos y melodías), dos canciones que se superan por escalones de tempo (60, 80 y 100 %), una prueba a primera vista, una tarea con una canción tuya y canciones opcionales. Unas 30 canciones nuevas (tradicionales, clásicas y originales), nuevos estilos (bajo alterno, reggae y habanera), intros y finales, otras tonalidades y lectura de cancionero (melodía y cifrado).",
    "0.13.59" to "Más fácil meter canciones: «Compartir» o «Abrir con» PianoPRO desde el navegador o las descargas mete la partitura directamente en Diversión; la app lee también los ficheros de MuseScore (.mscz y .mscx), con sus dos manos, tresillos y ligaduras; y nuevo buscador «Partituras libres» con descarga directa de PDMX (más de 32 000 partituras de dominio público o CC0) y Mutopia, e IMSLP en el navegador.",
    "0.13.58" to "Con la banda o el acompañamiento sonando por el piano, tus notas ya no se pierden cuando coinciden con las que toca la app (antes se tomaban por su eco). Los ejercicios de Piano moderno se ensayan como mínimo al 75 % del tempo, porque muchas veces lo que enseñan es justo el ritmo.",
    "0.13.57" to "Tus canciones en «Piano moderno»: en el modo diversión, el botón «Piano moderno» de cada canción importada saca del MIDI o MusicXML la melodía y un acorde por compás, te deja revisar y corregir el cifrado, y te la monta a tu nivel: tú los acordes y la app la melodía, tú la melodía y la app los acordes, o todo tú; en bloques, pop, balada, rock, blues, vals o arpegio, con acordes simplificados si quieres.",
    "0.13.56" to "Nuevo curso «Piano moderno»: 5 niveles y 20 unidades para tocar canciones con acordes y cifrado americano, pensado para adultos con poco tiempo. Cada unidad tiene su clase (qué vas a aprender y cómo estudiarlo), ejercicios de acordes y canciones; la app hace de banda (toca la melodía mientras acompañas, o los acordes mientras tocas la melodía), el cifrado aparece encima de la partitura y hay una sesión diaria de unos 20 minutos con repaso espaciado. Estilos: bloques, pop, balada con pedal, rock, blues de 12 compases, vals y arpegio. Sustituye a «Piano fácil con canciones».",
    "0.13.55" to "Botón «Profesor» en Formación y Diversión: analiza la obra (dificultad y técnica, contexto e interpretación, tonalidad, acordes y cadencias, frases y repeticiones, ritmo y textura, escalas y arpegios con su ejercicio, puntos clave y críticos, tus fallos) y propone un plan de estudio con tempos, con botones para practicar cada pasaje.",
    "0.13.54" to "Digitación revisada obra a obra: terceras y acordes con los dedos naturales (2-4, 1-3, 1-3-5), la mano se recoloca tras notas largas en vez de forzar estiramientos o repetir dedo, las notas repetidas mantienen el dedo y menos pulgar en tecla negra dentro de acordes.",
    "0.13.53" to "Digitación más natural: tras un acorde, una nota repetida ya no cambia de dedo de forma rara; solo se recoloca la mano al llegar a un acorde distinto.",
    "0.13.52" to "Partituras largas o con muchas notas mucho más fluidas: la partitura ya no se vuelve a pintar entera cada vez que la página se recoloca, las barras de duración van debajo de las notas sin mezclar colores, y el cursor, los halos y las marcas verdes y rojas se dibujan aparte. El cursor que avanza va fino también en obras como El tamborilero, y el rollo de piano solo dibuja lo que se ve.",
    "0.13.51" to "Elegir el sonido del clic del metrónomo cuando suena por el piano (notas agudas, metrónomo, madera, claves, baqueta o altavoz de la app).",
    "0.13.50" to "Seguimiento a tiempo con el metrónomo: se descuenta lo que tarda en dibujarse y, esperando tus notas con el metrónomo en marcha, la partitura va a su paso y llega a cada nota justo en un golpe.",
    "0.13.49" to "«Cursor que avanza»: al empezar cada vuelta la partitura se recoloca para que se vea la línea donde está el cursor.",
    "0.13.48" to "«Cursor que avanza»: ahora es el cursor de siempre (el que marca la última nota tocada) el que se desliza al tempo por la partitura.",
    "0.13.47" to "Seguimiento más fluido (el cursor y las notas ya no van a trompicones). Velocidad ajustable en plena vuelta con − / +, también esperando tus notas.",
    "0.13.46" to "Partitura en movimiento en el ensayo: las notas avanzan hacia una línea fija o el cursor recorre la partitura al tempo, con notas en su pulso, barras de duración, rejilla de pulsos, aviso al llegar (verde o rojo) y modo espera en la línea.",
    "0.13.45" to "Armadura nota a nota: también pone entre paréntesis la alteración que viene de una nota anterior del mismo compás (p. ej. el segundo Sol tras un Sol#).",
    "0.13.44" to "Volumen del metrónomo y selector doble tono / tono simple. Importar varias canciones a la vez en Diversión. Playlist aleatoria y continua. Pestaña Ayuda. Líneas de subdivisión unidas entre las dos manos. Buscar actualizaciones en GitHub.",
    "0.13.43" to "«Acerca de» muestra la versión real.",
    "0.13.42" to "Pausa en el ensayo y opción de no bajar la velocidad al fallar. Diversión: orden alfabético o por fecha y Playlist.",
    "0.13.38" to "La pantalla no se apaga con el piano conectado.",
    "0.13.36 – 0.13.37" to "Notas proporcionales en gris si no tienen color, colores nota a nota (Do a Si), armadura nota a nota y metrónomo visual (longitud, colores y relleno).",
    "0.13.34 – 0.13.35" to "El atril copia las notas proporcionales y subdivisiones y se recarga solo al actualizar.",
    "0.13.32 – 0.13.33" to "Botón «Duración» (notas proporcionales y líneas de subdivisión). Digitación revisada en las obras de Diversión.",
    "0.13.24 – 0.13.27" to "Modo atril para ver la partitura en otra pantalla. Aprendizaje del ensayo separado por arreglo. Arreglos con duraciones corregidas.",
    "0.13.23" to "Colores en las notas (partitura, rollo de piano y teclas). Más grados en el arreglador.",
    "0.13.20 – 0.13.22" to "Métodos de enseñanza, Arreglador para simplificar canciones y Acompañador para improvisar.",
    "0.13.11 – 0.13.17" to "Modo orquesta (hasta 145 instrumentos), menos retraso, reinicio automático del sonido y partituras con compases más espaciados.",
    "0.13.3 – 0.13.10" to "Búsqueda en varias webs a la vez, partituras desde MIDI mucho más legibles y mejoras en la digitación y en los acordes del ensayo.",
    "0.13.0 – 0.13.2" to "Digitación automática.",
    "0.12.x" to "El cursor del ensayo sigue tus pulsaciones, se pone rojo al fallar y botón «Progresar».",
    "0.11.x" to "Ensayo guiado frase a frase, sombreado de los compases que ensayas y botón para quitar el cursor.",
    "0.10.x" to "Ver tu PDF dentro de la app pasando páginas solo, música y metrónomo por el piano, descarga de MIDI + PDF a la vez, compases numerados desde 1 y seguir adelante al fallar.",
    "0.9.x" to "Volumen, modo ensayo, metrónomo en el ensayo y detección de frases.",
    "0.8.x" to "Navegador para buscar y descargar partituras en varias webs.",
    "0.7.x" to "Escaneo de partituras con la cámara (retirado en la 0.13.3).",
    "0.6.x" to "Cursos por trimestres como en el conservatorio, solo partituras reales y metrónomo.",
    "0.2 – 0.5" to "Partitura en pantalla, cursor, fallos en color, repaso de lo superado, más contenido de 1.º y 2.º.",
    "0.1" to "Primera versión: programa, evaluación por MIDI, modo diversión y varios usuarios.",
)

// ------------------------------------------------------------------ Ayuda
@Composable
fun HelpScreen(vm: MainViewModel) {
    var tab by remember { mutableStateOf(0) }
    val ctx = LocalContext.current
    val version = remember { runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "?" }
    PScaffold(vm, "Ayuda") {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = tab == 0, onClick = { tab = 0 }, label = { Text("Qué puede hacer") })
            FilterChip(selected = tab == 1, onClick = { tab = 1 }, label = { Text("Novedades") })
        }
        if (tab == 0) {
            Text("Toca un apartado para ver cómo se activa.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            for (t in HELP) {
                var open by remember(t.title) { mutableStateOf(false) }
                SectionCard(onClick = { open = !open }) {
                    Text(t.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Navy)
                    Text(t.what, style = MaterialTheme.typography.bodyMedium)
                    if (open) Text("Cómo: " + t.how, style = MaterialTheme.typography.bodySmall, color = Color(0xFF37474F))
                    else Text("Ver cómo activarlo ›", style = MaterialTheme.typography.bodySmall, color = Navy)
                }
            }
        } else {
            Text("Tienes instalada la versión $version.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
            for ((v, txt) in CHANGES) SectionCard {
                Text(v, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Navy)
                Text(txt, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
