package com.pianopro.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.pianopro.app.ui.AppRoot
import com.pianopro.app.ui.PianoTheme

/** Ficheros que llegan con «Compartir» o «Abrir con» y que aún no se han importado. */
object IncomingFiles {
    val pending = mutableStateListOf<Pair<String, ByteArray>>()
    var failed: String? = null
    /** Se ha tocado una notificación de Amigos: abrir esa pantalla. */
    var openFriends by androidx.compose.runtime.mutableStateOf(false)
    /** Lo mismo con una notificación de clase (profesor, alumnos o deberes). */
    var openClass by androidx.compose.runtime.mutableStateOf(false)
    /** Y si el aviso es de un ejercicio aplazado: el de qué alumno, para abrirlo directamente. */
    var openExercise: com.pianopro.app.ui.Screen.StudentExerciseS? = null
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) receive(intent)
        setContent {
            PianoTheme {
                androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize()) {
                    AppRoot()
                    // Videollamada de Amigos en una ventanita flotante cuando se va a otra pantalla
                    com.pianopro.app.ui.screens.FloatingCall()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume(); com.pianopro.app.data.FingerLog.purgeIfAsked(); com.pianopro.app.social.Notifier.appVisible = true
        com.pianopro.app.data.CloudSync.request(application as PianoProApp)
        // Al volver a la app, comprueba que el piano sigue conectado y, si no, lo busca (sin desenchufar el cable)
        runCatching { (application as PianoProApp).midi.ensureConnected("vuelta a la app") }
    }
    // Tocar la pantalla cuenta como estar estudiando
    override fun onUserInteraction() { super.onUserInteraction(); com.pianopro.app.ui.PracticeClock.touch() }
    override fun onPause() { com.pianopro.app.social.Notifier.appVisible = false; super.onPause() }
    // Al salir de la app se programa la copia en la nube (si se ha entrado con la cuenta de Google)
    override fun onStop() { super.onStop(); runCatching { com.pianopro.app.data.CloudSync.schedule(application as PianoProApp) }; runCatching { com.pianopro.app.data.CloudBackup.schedule(this) }; runCatching { com.pianopro.app.social.ClassSync.schedule(this) } }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        receive(intent)
    }

    /** Lee aquí mismo los ficheros compartidos (el permiso para leerlos solo dura mientras vive esta pantalla). */
    private fun receive(intent: Intent?) {
        intent ?: return
        if (intent.getStringExtra(com.pianopro.app.social.Notifier.EXTRA_OPEN) == com.pianopro.app.social.Notifier.OPEN_FRIENDS) { IncomingFiles.openFriends = true; return }
        if (intent.getStringExtra(com.pianopro.app.social.Notifier.EXTRA_OPEN) == com.pianopro.app.social.Notifier.OPEN_CLASS) {
            val student = intent.getStringExtra(com.pianopro.app.social.Notifier.EXTRA_STUDENT); val item = intent.getStringExtra(com.pianopro.app.social.Notifier.EXTRA_ITEM)
            IncomingFiles.openExercise = if (student != null && item != null) com.pianopro.app.ui.Screen.StudentExerciseS(student, item, intent.getStringExtra(com.pianopro.app.social.Notifier.EXTRA_PIECE)) else null
            IncomingFiles.openClass = true; return
        }
        val uris: List<Uri> = when (intent.action) {
            Intent.ACTION_VIEW -> listOfNotNull(intent.data)
            Intent.ACTION_SEND -> listOfNotNull(stream(intent))
            Intent.ACTION_SEND_MULTIPLE -> streams(intent)
            else -> emptyList()
        }
        if (uris.isEmpty()) return
        Thread {
            val files = uris.mapNotNull { uri ->
                runCatching {
                    val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching null
                    if (bytes.size > 30_000_000) return@runCatching null
                    displayName(uri) to bytes
                }.getOrNull()
            }
            runOnUiThread {
                if (files.isEmpty()) IncomingFiles.failed = "No se pudo leer el fichero compartido."
                IncomingFiles.pending.addAll(files)
            }
        }.start()
    }

    @Suppress("DEPRECATION")
    private fun stream(intent: Intent): Uri? =
        if (android.os.Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        else intent.getParcelableExtra(Intent.EXTRA_STREAM)

    @Suppress("DEPRECATION")
    private fun streams(intent: Intent): List<Uri> =
        (if (android.os.Build.VERSION.SDK_INT >= 33) intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
        else intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)).orEmpty()

    private fun displayName(uri: Uri): String =
        runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: "cancion"
}
