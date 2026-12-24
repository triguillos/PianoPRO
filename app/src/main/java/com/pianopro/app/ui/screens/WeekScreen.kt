package com.pianopro.app.ui.screens

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pianopro.app.ui.GradeBadge
import com.pianopro.app.ui.GroupTitle
import com.pianopro.app.ui.Label
import com.pianopro.app.ui.MainViewModel
import com.pianopro.app.ui.Navy
import com.pianopro.app.ui.OkGreen
import com.pianopro.app.ui.PScaffold
import com.pianopro.app.ui.Screen
import com.pianopro.app.ui.SectionCard
import com.pianopro.app.ui.TeacherErrors
import com.pianopro.app.ui.fmtGrade
import com.pianopro.core.curriculum.UnitCourses
import com.pianopro.core.curriculum.stageBase
import com.pianopro.core.progress.FocusKind
import com.pianopro.core.progress.UserProfile
import com.pianopro.core.progress.Week
import com.pianopro.core.progress.WeekFocus
import com.pianopro.core.progress.WeekPiece
import com.pianopro.core.progress.WeekSummary
import com.pianopro.core.teaching.Bars
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

// Pareja comprobada para daltonismo y con contraste suficiente sobre blanco
private val StudyBlue = Color(0xFF3A6EA5)
private val SongGold = Color(0xFFB8812A)
private val Soft = Color(0xFF5A6270)
private val SPAIN = Locale("es", "ES")

/** Última semana cuyo resumen ya se ha abierto, por usuario: el aviso de Inicio sale una sola vez por semana. */
private object WeekSeen {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("resumen_semanal", Context.MODE_PRIVATE)
    fun get(ctx: Context, uid: String) = prefs(ctx).getLong(uid, Long.MIN_VALUE)
    fun set(ctx: Context, uid: String, w: Week) { if (w.monday.toEpochDay() > get(ctx, uid)) prefs(ctx).edit().putLong(uid, w.monday.toEpochDay()).apply() }
}

private fun time(min: Double): String {
    val m = min.roundToInt()
    return when { m < 60 -> "$m min"; m % 60 == 0 -> "${m / 60} h"; else -> "${m / 60} h ${m % 60} min" }
}

/** «14 al 20 de diciembre», «28 de diciembre al 3 de enero». */
private fun range(w: Week): String {
    val long = DateTimeFormatter.ofPattern("d 'de' MMMM", SPAIN)
    return (if (w.monday.month == w.sunday.month) "${w.monday.dayOfMonth}" else w.monday.format(long)) + " al " + w.sunday.format(long)
}

/** En Inicio: el resumen de la semana pasada, hasta que se abre. */
@Composable
fun LastWeekCard(vm: MainViewModel, user: UserProfile) {
    val ctx = LocalContext.current
    val zone = remember { ZoneId.systemDefault() }
    val last = Week.of(LocalDate.now(zone)).plus(-1)
    val minutes = remember(user.id, user.practice.size, user.history.size, last) {
        if (WeekSeen.get(ctx, user.id) >= last.monday.toEpochDay()) 0.0 else WeekSummary.minutes(user, last, zone)
    }
    if (minutes < 1) return
    SectionCard(onClick = { vm.go(Screen.WeekS(1)) }, container = MaterialTheme.colorScheme.secondaryContainer) {
        Text("🗓️ Tu resumen de la semana pasada", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Navy)
        Text("Tocaste ${time(minutes)}. Mira qué ha mejorado y en qué centrarte esta semana.", style = MaterialTheme.typography.bodyMedium)
    }
}

/** Resumen semanal: cuánto se ha tocado, qué ha mejorado y en qué centrarse. [back] = semanas hacia atrás con las que se abre. */
@Composable
fun WeekScreen(vm: MainViewModel, back: Int) {
    val data by vm.store.data.collectAsStateWithLifecycle()
    val user = data.currentUser ?: return
    val ctx = LocalContext.current
    val zone = remember { ZoneId.systemDefault() }
    val current = Week.of(LocalDate.now(zone))
    var ago by rememberSaveable { mutableIntStateOf(back) }
    val week = current.plus(-ago.toLong())
    val first = remember(user) { listOfNotNull(user.history.minOfOrNull { it.timestamp }, user.practice.minOfOrNull { it.start }).minOrNull()?.let { Week.at(it, zone) } ?: current }
    val loaded by produceState<WeekSummary?>(null, user, week) {
        value = withContext(Dispatchers.Default) {
            val skill = if (ago <= 1) vm.composeLab.profile(user.id).ranked().firstOrNull()?.first else null
            WeekSummary.of(user, week, System.currentTimeMillis(), zone, skill)
        }
    }
    LaunchedEffect(week) { if (ago >= 1) WeekSeen.set(ctx, user.id, week) }

    PScaffold(vm, "Resumen semanal") {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { ago++ }, enabled = week.monday > first.monday) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Semana anterior") }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(when (ago) { 0 -> "Esta semana"; 1 -> "La semana pasada"; else -> "Hace $ago semanas" }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Navy)
                Text("Del ${range(week)}", style = MaterialTheme.typography.bodySmall, color = Soft)
            }
            IconButton(onClick = { ago-- }, enabled = ago > 0) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Semana siguiente") }
        }
        val s = loaded?.takeIf { it.week == week }
        if (s == null) { Text("Preparando el resumen…"); return@PScaffold }
        if (s.empty) SectionCard {
            Text(if (ago == 0) "Esta semana todavía no hay nada apuntado. En cuanto toques en un curso o en Diversión, aparecerá aquí."
                else "En esa semana no hay nada apuntado.")
        } else {
            TimeCard(s)
            Better(s, ago == 0)
        }
        // De las semanas más antiguas ya no toca nada: los consejos serían de otro momento
        if (ago <= 1 && s.focus.isNotEmpty()) {
            GroupTitle(if (ago == 0) "En qué centrarte ahora" else "En qué centrarte esta semana")
            for (f in s.focus) FocusCard(vm, f)
        }
        if (!s.empty) MostPlayed(vm, user, s)
        Text((if (s.estimated) "El tiempo de esta semana es aproximado: la app aún no lo medía entero y se calcula por las evaluaciones. " else "") +
            "Cuenta lo que tocas en los cursos y en las canciones de Diversión. No cuenta «Sin piano», los recitales, la orquesta, el acompañador ni el compositor.",
            style = MaterialTheme.typography.bodySmall, color = Color.Gray)
    }
}

@Composable
private fun TimeCard(s: WeekSummary) = SectionCard {
    Label("Cuánto has tocado")
    Text((if (s.estimated) "Unos " else "") + time(s.minutes), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = Navy)
    Text("${s.days} ${if (s.days == 1) "día" else "días"} · ${s.evaluations} ${if (s.evaluations == 1) "evaluación" else "evaluaciones"}", style = MaterialTheme.typography.bodyMedium)
    s.previous?.let { p ->
        val d = s.minutes - p
        Text(if (kotlin.math.abs(d) < 5) "Casi lo mismo que la semana anterior." else "${time(kotlin.math.abs(d))} ${if (d > 0) "más" else "menos"} que la semana anterior.",
            style = MaterialTheme.typography.bodySmall, color = Soft)
    }
    DayBars(s)
}

/** Minutos de cada día: cursos abajo y canciones encima, con el total escrito. */
@Composable
private fun DayBars(s: WeekSummary) {
    val top = maxOf(1.0, (0..6).maxOf { s.study[it] + s.songs[it] })
    val both = s.study.sum() >= 1 && s.songs.sum() >= 1
    val names = listOf("lunes", "martes", "miércoles", "jueves", "viernes", "sábado", "domingo")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
        for (d in 0..6) {
            val study = s.study[d]; val songs = s.songs[d]; val total = study + songs
            Column(Modifier.weight(1f).clearAndSetSemantics {
                contentDescription = "${names[d]}: ${time(total)}" + if (both && total >= 1) ", ${time(study)} de cursos y ${time(songs)} de canciones" else ""
            }, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (total >= 1) "${total.roundToInt()}" else "", style = MaterialTheme.typography.labelMedium, color = Soft)
                Column(Modifier.widthIn(max = 28.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    fun h(m: Double) = maxOf(3.0, 96 * m / top).dp
                    val round = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)
                    if (songs >= 1) Box(Modifier.fillMaxWidth().height(h(songs)).clip(round).background(SongGold))
                    if (study >= 1) Box(Modifier.fillMaxWidth().height(h(study)).let { if (songs >= 1) it else it.clip(round) }.background(StudyBlue))
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFD9D4C8)))
                Text(names[d].take(1).uppercase().let { if (d == 2) "X" else it }, style = MaterialTheme.typography.labelMedium, color = Soft)
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        if (both) { Key(StudyBlue, "Cursos, ${time(s.study.sum())}"); Key(SongGold, "Diversión, ${time(s.songs.sum())}") }
        else Text("Minutos por día" + if (s.songs.sum() >= 1) ", en canciones de Diversión" else "", style = MaterialTheme.typography.bodySmall, color = Soft)
    }
}

@Composable
private fun Key(color: Color, text: String) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Box(Modifier.size(10.dp).clip(RoundedCornerShape(2.dp)).background(color))
    Text(text, style = MaterialTheme.typography.bodySmall, color = Soft)
}

@Composable
private fun Better(s: WeekSummary, now: Boolean) {
    GroupTitle("Qué ha mejorado")
    if (s.passed.isEmpty() && s.settled.isEmpty() && s.improved.isEmpty() && s.exercises == 0) {
        SectionCard { Text(if (s.evaluations == 0) "Sin evaluaciones no se puede saber qué ha mejorado. Cuando algo te salga, evalúalo."
            else if (now) "Todavía ninguna obra ha subido claramente esta semana." else "Ninguna obra subió claramente esta semana. Hay semanas de asentar lo que ya se sabe.") }
        return
    }
    if (s.passed.isNotEmpty() || s.exercises > 0) SectionCard {
        val n = s.passed.size
        Label("Superado por primera vez", OkGreen)
        Text(listOfNotNull(if (n > 0) "$n ${if (n == 1) "obra" else "obras"}" else null,
            if (s.exercises > 0) "${s.exercises} ${if (s.exercises == 1) "ejercicio o paso" else "ejercicios o pasos"}" else null).joinToString(" y "), fontWeight = FontWeight.Bold)
        s.passed.take(SHOWN).forEach { PieceRow(it) }
        More(n)
    }
    if (s.settled.isNotEmpty()) SectionCard {
        Label("Ya asentado", OkGreen)
        Text("Ha vuelto a salir a la primera varios días después de aprenderlo.", style = MaterialTheme.typography.bodySmall, color = Soft)
        s.settled.take(SHOWN).forEach { PieceRow(it) }
        More(s.settled.size)
    }
    if (s.improved.isNotEmpty()) SectionCard {
        Label("Sale mejor que antes", OkGreen)
        for (i in s.improved.take(SHOWN)) Column {
            Text(i.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(
                if (i.better) "de un ${fmtGrade(i.before)} a un ${fmtGrade(i.after)}" else null,
                if (i.faster) "del ${(i.tempoBefore * 100).roundToInt()} % al ${(i.tempoAfter * 100).roundToInt()} % de su velocidad" else null,
            ).joinToString(" y ").replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.bodySmall, color = Soft)
        }
        More(s.improved.size)
    }
}

private const val SHOWN = 5

@Composable
private fun More(n: Int) { if (n > SHOWN) Text("y ${n - SHOWN} más", style = MaterialTheme.typography.bodySmall, color = Soft) }

@Composable
private fun PieceRow(p: WeekPiece) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(p.title, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
    GradeBadge(p.grade)
}

@Composable
private fun FocusCard(vm: MainViewModel, f: WeekFocus) {
    val ctx = LocalContext.current
    val pieceId = f.pieceId
    // Los compases: los que fallan en varias evaluaciones o, si no se repite ninguno, los que apunta el ensayo
    val bars by produceState(emptyList<Int>(), f) {
        if (pieceId != null && (f.kind == FocusKind.ATASCADA || f.kind == FocusKind.REPASAR)) value = withContext(Dispatchers.Default) {
            val p = vm.piece(pieceId)
            val failed = if (p != null && f.attempts.isNotEmpty() && vm.scores.isCached(p)) runCatching { WeekSummary.hardBars(f.attempts, vm.scores.load(p)) }.getOrDefault(emptyList()) else emptyList()
            failed.ifEmpty { TeacherErrors.get(ctx, p?.let { com.pianopro.app.ui.Arrangements.progressKey(it) } ?: stageBase(pieceId)).entries.sortedByDescending { it.value }.take(3).map { it.key } }
        }
    }
    val itemId = f.itemId
    val open: (() -> Unit)? = when {
        f.kind == FocusKind.DESTREZA -> ({ vm.go(Screen.ComposeS(com.pianopro.app.ui.ComposeTab.MEDIDA)) })
        pieceId != null && itemId != null && vm.piece(pieceId) != null -> ({ vm.go(Screen.PieceS(pieceId, itemId)) })
        pieceId == null && itemId != null -> ({ vm.go(Screen.ItemS(itemId)) })
        else -> null
    }
    SectionCard(onClick = open) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Label(when (f.kind) {
                    FocusKind.ATASCADA -> "Se te resiste"; FocusKind.REPASAR -> "Para repasar"; FocusKind.DESTREZA -> "Para entrenar"
                    FocusKind.SEGUIR -> "Para avanzar"; FocusKind.REPARTIR -> "Para que cunda más"
                })
                Text(f.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Navy)
                Text(f.why + if (bars.isNotEmpty()) " Sobre todo, ${if (bars.size == 1) "el" else "los"} ${Bars.text(bars)}." else "", style = MaterialTheme.typography.bodyMedium)
            }
            if (open != null) Text("›", style = MaterialTheme.typography.headlineMedium, color = Navy)
        }
    }
}

@Composable
private fun MostPlayed(vm: MainViewModel, user: UserProfile, s: WeekSummary) {
    fun name(id: String): String? = UnitCourses.unit(id)?.let { "Clase: ${it.step.title}" }
        ?: vm.piece(id)?.title?.removeSuffix(" · a tempo (100 %)") ?: user.history.lastOrNull { it.pieceId == id }?.pieceTitle
    val top = remember(s) { s.byPiece.filter { it.second >= 1 }.mapNotNull { (id, m) -> name(id)?.let { it to m } }.take(3) }
    if (top.size < 2) return
    GroupTitle("A qué le has dedicado más tiempo")
    SectionCard {
        for ((title, m) in top) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(time(m), color = Soft, textAlign = TextAlign.End)
        }
    }
}
