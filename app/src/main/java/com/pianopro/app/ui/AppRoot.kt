package com.pianopro.app.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pianopro.app.ui.screens.EvaluateScreen
import com.pianopro.app.ui.screens.FunScreen
import com.pianopro.app.ui.screens.HistoryScreen
import com.pianopro.app.ui.screens.HomeScreen
import com.pianopro.app.ui.screens.ItemScreen
import com.pianopro.app.ui.screens.PieceScreen
import com.pianopro.app.ui.screens.ResultScreen
import com.pianopro.app.ui.screens.ReviewScreen
import com.pianopro.app.ui.screens.SettingsScreen
import com.pianopro.app.ui.screens.StepScreen
import com.pianopro.app.ui.screens.UsersScreen

@Composable
fun AppRoot(vm: MainViewModel = viewModel()) {
    val ctx = LocalContext.current
    // Recolectar los datos hace que la interfaz se actualice al cambiar el progreso
    val data by vm.store.data.collectAsStateWithLifecycle()
    BackHandler(enabled = vm.stack.size > 1) { vm.back() }
    // Con el piano conectado, la pantalla no se apaga mientras la app está abierta (al desconectarlo o salir, vuelve a lo normal)
    val pianoConnected by vm.midi.connected.collectAsStateWithLifecycle()
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(pianoConnected != null) {
        view.keepScreenOn = pianoConnected != null
        onDispose { view.keepScreenOn = false }
    }
    LaunchedEffect(vm.toast) { vm.toast?.let { Toast.makeText(ctx, it, Toast.LENGTH_LONG).show(); vm.toast = null } }
    DayEndDialog(vm)
    com.pianopro.app.ui.screens.FingerReasonDialog()

    var crash by remember { mutableStateOf(java.io.File(ctx.filesDir, "crash.txt").takeIf { it.exists() }?.readText()) }
    crash?.let { txt ->
        val clip = LocalClipboardManager.current
        AlertDialog(onDismissRequest = {},
            title = { Text("La app se cerró la última vez") },
            text = { Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                Text("Copia este informe y envíaselo a quien te instaló la app, para que pueda corregirlo:", style = MaterialTheme.typography.bodySmall)
                Text(txt.take(4000), style = MaterialTheme.typography.bodySmall, fontSize = 10.sp)
            } },
            confirmButton = { TextButton(onClick = { clip.setText(AnnotatedString(txt.take(6000))); java.io.File(ctx.filesDir, "crash.txt").delete(); crash = null; vm.toast = "Informe copiado" }) { Text("Copiar y cerrar") } },
            dismissButton = { TextButton(onClick = { java.io.File(ctx.filesDir, "crash.txt").delete(); crash = null }) { Text("Cerrar") } })
    }
    // Modo seguro: mientras se ve el informe de un cierre no se dibuja nada más, por si lo que falló fue la propia pantalla
    if (crash != null) return
    com.pianopro.app.update.UpdateDialog()
    // Invitaciones de amigos a tocar (solo si ya se ha entrado en Amigos alguna vez)
    if (com.google.firebase.auth.FirebaseAuth.getInstance().currentUser != null) com.pianopro.app.ui.screens.LiveInviteDialog(vm)
    // Notificación de Amigos tocada: ir a Amigos
    val openFriends = com.pianopro.app.IncomingFiles.openFriends
    LaunchedEffect(openFriends, data.currentUser?.id) {
        if (!openFriends || data.currentUser == null) return@LaunchedEffect
        com.pianopro.app.IncomingFiles.openFriends = false
        if (vm.current != Screen.Friends) vm.go(Screen.Friends)
    }
    val openClass = com.pianopro.app.IncomingFiles.openClass
    LaunchedEffect(openClass, data.currentUser?.id) {
        if (!openClass || data.currentUser == null) return@LaunchedEffect
        com.pianopro.app.IncomingFiles.openClass = false
        val exercise = com.pianopro.app.IncomingFiles.openExercise.also { com.pianopro.app.IncomingFiles.openExercise = null }
        // Al ejercicio de un alumno se llega por su ficha, para que «Atrás» lleve a ella
        if (exercise != null) { vm.go(Screen.StudentS(exercise.uid)); vm.go(exercise) }
        else if (vm.current != Screen.Classroom) vm.go(Screen.Classroom)
    }
    // Canciones recibidas con «Compartir» / «Abrir con»: entran en el modo diversión del usuario actual
    val incoming = com.pianopro.app.IncomingFiles.pending
    LaunchedEffect(incoming.size, data.currentUser?.id) {
        com.pianopro.app.IncomingFiles.failed?.let { vm.toast = it; com.pianopro.app.IncomingFiles.failed = null }
        if (incoming.isEmpty() || data.currentUser == null) return@LaunchedEffect
        val files = incoming.toList(); incoming.clear()
        if (files.size == 1) vm.importFun(files[0].first, files[0].second) else vm.importFunMany(files)
        if (vm.current != Screen.Fun) vm.go(Screen.Fun)
    }
    if (data.users.isEmpty() && vm.current != Screen.Users) { UsersScreen(vm, firstRun = true); return }
    when (val s = vm.current) {
        Screen.Home -> HomeScreen(vm)
        Screen.Users -> UsersScreen(vm, firstRun = data.users.isEmpty())
        is Screen.StepS -> StepScreen(vm, s.stepId)
        is Screen.ItemS -> ItemScreen(vm, s.itemId)
        is Screen.PieceS -> {
            val p = vm.piece(s.pieceId)
            when {
                // Ejercicios de oído y «tu canción» de Piano moderno: no tienen partitura propia
                p?.source is com.pianopro.core.curriculum.PieceSource.Oido -> androidx.compose.runtime.key(p.id, s.itemId) { com.pianopro.app.ui.screens.EarScreen(vm, p, s.itemId) }   // pasar de uno de oído a otro empieza de cero
                s.pieceId.startsWith("pop-tuya-") -> com.pianopro.app.ui.screens.YourSongScreen(vm, s.itemId)
                vm.item(s.itemId)?.kind == com.pianopro.core.curriculum.ItemKind.PRIMERA_VISTA -> com.pianopro.app.ui.screens.SightScreen(vm, s.itemId)
                else -> PieceScreen(vm, s.pieceId, s.itemId)
            }
        }
        is Screen.EvaluateS -> if (com.pianopro.core.curriculum.SightReading.isReading(s.itemId, s.pieceId)) com.pianopro.app.ui.screens.SightReadScreen(vm, s.pieceId, s.itemId)
            else EvaluateScreen(vm, s.pieceId, s.itemId)
        is Screen.ResultS -> if (com.pianopro.core.curriculum.SightReading.isReading(s.itemId, s.pieceId)) com.pianopro.app.ui.screens.SightResultScreen(vm, s.pieceId, s.itemId)
            else ResultScreen(vm, s.pieceId, s.itemId)
        is Screen.SightTutorS -> com.pianopro.app.ui.screens.SightTutorScreen(vm, s.itemId)
        Screen.Fun -> FunScreen(vm)
        Screen.Playlist -> com.pianopro.app.ui.screens.PlaylistScreen(vm)
        Screen.Recitals -> com.pianopro.app.ui.screens.RecitalsScreen(vm)
        is Screen.RecitalDetail -> com.pianopro.app.ui.screens.RecitalScreen(vm, s.recitalId)
        is Screen.StageS -> com.pianopro.app.ui.screens.StageScreen(vm, s.recitalId, s.graded)
        is Screen.ConcertResultS -> com.pianopro.app.ui.screens.ConcertResultScreen(vm, s.recitalId)
        is Screen.PracticeS -> com.pianopro.app.ui.screens.PracticeScreen(vm, s.pieceId, s.itemId)
        is Screen.TutorS -> com.pianopro.app.ui.screens.TutorScreen(vm, s.pieceId, s.itemId)
        Screen.Browser -> com.pianopro.app.ui.screens.BrowserScreen(vm)
        Screen.FreeScores -> com.pianopro.app.ui.screens.FreeScoresScreen(vm)
        Screen.History -> HistoryScreen(vm)
        is Screen.EvolutionS -> com.pianopro.app.ui.screens.EvolutionScreen(vm, s.work)
        Screen.Review -> ReviewScreen(vm)
        is Screen.WeekS -> com.pianopro.app.ui.screens.WeekScreen(vm, s.back)
        Screen.Settings -> SettingsScreen(vm)
        Screen.Orchestra -> com.pianopro.app.ui.screens.OrchestraScreen(vm)
        Screen.Accompanist -> com.pianopro.app.ui.screens.AccompanistScreen(vm)
        is Screen.ComposeS -> com.pianopro.app.ui.screens.ComposeScreen(vm, s.tab)
        Screen.Methods -> com.pianopro.app.ui.screens.MethodsScreen(vm)
        Screen.Conservatory -> com.pianopro.app.ui.screens.ConservatoryScreen(vm)
        Screen.FingerLogS -> com.pianopro.app.ui.screens.FingerLogScreen(vm)
        Screen.StudiesS -> com.pianopro.app.ui.screens.StudiesScreen(vm)
        Screen.MyHands -> com.pianopro.app.ui.screens.MyHandsScreen(vm)
        Screen.Help -> com.pianopro.app.ui.screens.HelpScreen(vm)
        Screen.Friends -> com.pianopro.app.ui.screens.FriendsScreen(vm)
        Screen.Classroom -> com.pianopro.app.ui.screens.ClassroomScreen(vm)
        is Screen.StudentS -> com.pianopro.app.ui.screens.StudentScreen(vm, s.uid)
        is Screen.StudentCourseS -> com.pianopro.app.ui.screens.StudentCourseScreen(vm, s.uid, s.courseId)
        is Screen.StudentLessonS -> com.pianopro.app.ui.screens.StudentLessonScreen(vm, s.uid, s.stepId)
        is Screen.StudentExerciseS -> com.pianopro.app.ui.screens.StudentExerciseScreen(vm, s.uid, s.itemId, s.pieceId)
        Screen.HomeworkTakeS -> com.pianopro.app.ui.screens.HomeworkTakeScreen(vm)
        is Screen.MethodDetail -> com.pianopro.app.ui.screens.MethodScreen(vm, s.methodId)
        is Screen.UnitCourseS -> com.pianopro.app.ui.screens.UnitCourseScreen(vm, s.courseId)
        is Screen.UnitS -> com.pianopro.app.ui.screens.UnitScreen(vm, s.stepId)
        is Screen.PlacementS -> com.pianopro.app.ui.screens.PlacementScreen(vm, s.courseId)
        is Screen.SessionS -> com.pianopro.app.ui.screens.SessionScreen(vm, s.courseId)
        Screen.Games -> com.pianopro.app.ui.games.GamesScreen(vm)
        is Screen.GameLevelsS -> com.pianopro.app.ui.games.gameOf(s.game)?.let { com.pianopro.app.ui.games.GameLevelsScreen(vm, it) }
        is Screen.GamePlayS -> com.pianopro.app.ui.games.gameOf(s.game)?.let { com.pianopro.app.ui.games.GamePlayScreen(vm, it, s.level) }
        Screen.Away -> com.pianopro.app.ui.screens.AwayScreen(vm)
        is Screen.AwayRunS -> com.pianopro.app.ui.screens.AwayRunScreen(vm, s.block, s.pieceId)
        is Screen.AwayPieceS -> com.pianopro.app.ui.screens.AwayPieceScreen(vm, s.pieceId)
        is Screen.MySongS -> com.pianopro.app.ui.screens.MySongScreen(vm, s.funId,
            s.itemId?.let { vm.item(it) }?.options?.firstOrNull()?.source.let { it as? com.pianopro.core.curriculum.PieceSource.Pop }?.spec, s.itemId)
    }
}
