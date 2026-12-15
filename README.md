# PianoPRO

App Android para aprender piano siguiendo un programa inspirado en el de los conservatorios
(Enseñanzas Básicas / Grado Elemental y, más adelante, Enseñanzas Profesionales).

## Qué hace (versión 0.1)
- **Programa por cursos y peldaños**: 10 cursos (4 de Enseñanzas Básicas y 6 de Profesionales), 5 peldaños por curso.
  Ya tienen contenido **1.º y 2.º de Enseñanzas Básicas**.
- Cada peldaño tiene **ejercicios técnicos** (cinco dedos, escalas, arpegios, acordes, generados por la app) y
  **huecos de repertorio** en los que el alumno escucha 5 propuestas y elige.
- **Repertorio**: partituras del [Mutopia Project](https://www.mutopiaproject.org) (dominio público, PDF + MIDI)
  y melodías tradicionales con arreglos propios.
- **Reproductor**: por el altavoz (sintetizador integrado) o **por el propio piano** conectado por USB. Velocidad ajustable y manos separadas.
- **Evaluar interpretación** por MIDI USB: notas, pulso y ritmo, velocidad, articulación, coordinación de manos,
  dinámica, regularidad del sonido y pedal. Nota de 0 a 10 en pasos de 0,25, dónde has fallado (compás a compás),
  cómo mejorar y si está **superada** (nota ≥ 7 y al menos el 80 % del tempo), con la siguiente pieza recomendada.
- **Modo diversión**: importa un MIDI o MusicXML (p. ej. de MuseScore) y asócialo a su PDF para leerlo.
- **Varios usuarios**, indicador de **nivel aproximado** (ajustable a mano) e **importar/exportar historial** (JSON).

## Estructura
- `core/`: lógica pura en Kotlin (sin Android) con tests: lector MIDI y MusicXML, generador de técnica, programa,
  motor de evaluación y progreso. `gradlew :core:test`
- `app/`: la app Android (Jetpack Compose).

## Compilar
Requiere el SDK de Android (Android Studio o las command-line tools) y JDK 17 o superior.
```
gradlew.bat assembleDebug        (Windows)
./gradlew assembleDebug          (Linux/Mac)
```
El APK queda en `app/build/outputs/apk/debug/app-debug.apk`.

## Conectar el Yamaha Arius YDP-145
Cable del puerto **USB TO HOST** del piano (USB-B) al móvil (USB-C) con función OTG. La app lo detecta sola.
En Ajustes puedes probar que el móvil hace sonar el piano.

## Limitaciones conocidas
- La evaluación por micrófono aún no está (próxima fase).
- Los MIDI de Mutopia no incluyen las repeticiones: toca la pieza sin repetir.
- No hay obra española libre de derechos para 2.º curso todavía (hueco opcional).
- El PDF no se puede convertir a MIDI dentro del móvil (para eso haría falta una herramienta de PC como Audiveris).
