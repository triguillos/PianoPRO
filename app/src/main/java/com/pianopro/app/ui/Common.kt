package com.pianopro.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PScaffold(
    vm: MainViewModel,
    title: String,
    actions: @Composable () -> Unit = {},
    scroll: Boolean = true,
    bottomBar: @Composable () -> Unit = {},
    /** true = la pantalla se encoge con el teclado abierto, para que no tape las casillas. */
    imeAware: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    Scaffold(
        bottomBar = bottomBar,
        // Al corregir dedos: salir de la edición sin tener que volver arriba
        floatingActionButton = {
            if (UiPrefs.editingSheets > 0) Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // El motivo se puede escribir ya, sin salir de la edición, para separar cambios hechos por razones distintas
                val pending = com.pianopro.app.data.FingerLog.pending
                if (pending.isNotEmpty()) androidx.compose.material3.ExtendedFloatingActionButton(
                    onClick = { com.pianopro.app.data.FingerLog.ask(pending) }, containerColor = Color.White, contentColor = Navy,
                ) { Text("Escribir motivo (${pending.size})") }
                androidx.compose.material3.ExtendedFloatingActionButton(
                    onClick = { UiPrefs.endEditing() }, containerColor = Navy, contentColor = Color.White,
                ) { Text("Terminar edición", fontWeight = FontWeight.Bold) }
            }
        },
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    if (vm.stack.size > 1) IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Atrás") }
                },
                actions = {
                    actions()
                    // Opciones de la partitura: solo en las pantallas que la muestran
                    if (vm.current.let { it is Screen.PieceS || it is Screen.PracticeS || it is Screen.EvaluateS || it is Screen.ResultS || it is Screen.TutorS || it is Screen.HomeworkTakeS }) {
                        DurationButton()
                        NoteColorButton()
                    }
                    // Configuración, a mano en toda la app (en el móvil, las pantallas de partitura ya van justas de sitio; grabando, no)
                    val score = vm.current.let { it is Screen.PieceS || it is Screen.PracticeS || it is Screen.EvaluateS || it is Screen.ResultS || it is Screen.TutorS || it is Screen.HomeworkTakeS }
                    val wideScreen = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 600
                    if (vm.current != Screen.Settings && vm.current != Screen.Home && vm.store.currentUser != null && vm.rec == RecState.Idle && (wideScreen || !score))
                        IconButton(onClick = { vm.go(Screen.Settings) }) { Icon(Icons.Filled.Settings, "Configuración") }
                    if (vm.stack.size > 2) IconButton(onClick = { vm.home() }) { Icon(Icons.Filled.Home, "Inicio") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Navy, titleContentColor = Color.White,
                    navigationIconContentColor = Color.White, actionIconContentColor = Color.White),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { pad ->
        val body = Modifier.fillMaxSize().padding(pad)
        Column(if (imeAware) body.consumeWindowInsets(pad).imePadding() else body) {
            val m = Modifier.fillMaxWidth().weight(1f)
            // Las pantallas de menús y textos no se estiran más de ~900 dp (en la tablet en horizontal quedan centradas
            // y se leen mejor); las de partitura usan todo el ancho.
            val wide = vm.current.let { it is Screen.PieceS || it is Screen.PracticeS || it is Screen.EvaluateS || it is Screen.ResultS || it is Screen.TutorS || it is Screen.HomeworkTakeS }
            if (scroll && !wide) Box(m.verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
                Column(
                    modifier = Modifier.widthIn(max = MaxContentWidth).fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    content = content,
                )
            } else Column(
                modifier = (if (scroll) m.verticalScroll(rememberScrollState()) else m).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content,
            )
        }
    }
}

@Composable
fun SectionCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, container: Color = Color.White, content: @Composable ColumnScope.() -> Unit) {
    val colors = CardDefaults.cardColors(containerColor = container)
    val inner: @Composable ColumnScope.() -> Unit = { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = content) }
    if (onClick != null) Card(onClick = onClick, modifier = modifier.fillMaxWidth(), colors = colors, elevation = CardDefaults.cardElevation(1.dp), content = inner)
    else Card(modifier = modifier.fillMaxWidth(), colors = colors, elevation = CardDefaults.cardElevation(1.dp), content = inner)
}

@Composable
fun Progress(value: Double, modifier: Modifier = Modifier, color: Color = Gold) {
    LinearProgressIndicator(
        progress = { value.toFloat().coerceIn(0f, 1f) },
        modifier = modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
        color = color, trackColor = Color(0xFFE6E0D4),
    )
}

@Composable
fun GradeBadge(n: Double?, modifier: Modifier = Modifier) {
    if (n == null) return
    Box(modifier.clip(RoundedCornerShape(8.dp)).background(gradeColor(n)).padding(horizontal = 8.dp, vertical = 2.dp)) {
        Text(fmtGrade(n), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }
}

@Composable
fun Dot(color: Color) { Box(Modifier.size(10.dp).clip(CircleShape).background(color)) }

@Composable
fun Label(text: String, color: Color = MaterialTheme.colorScheme.secondary) {
    Text(text.uppercase(), style = MaterialTheme.typography.labelMedium, color = color, fontWeight = FontWeight.Bold)
}

@Composable
fun RowSpaced(content: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

@Composable fun VSpace(h: Int) = Spacer(Modifier.height(h.dp))
@Composable fun HSpace(w: Int) = Spacer(Modifier.width(w.dp))

/** Ancho máximo de las pantallas de menús (tablet en horizontal). */
val MaxContentWidth = 920.dp

/** Título de un grupo de la pantalla principal o de un menú. */
@Composable
fun GroupTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Navy, modifier = Modifier.padding(top = 6.dp))
}

/** Una baldosa de menú: icono (emoji), título y una línea de explicación. Todas las de una fila miden lo mismo. */
class Tile(val icon: String, val title: String, val subtitle: String, val highlight: Boolean = false, val modifier: Modifier = Modifier, val onClick: () -> Unit)

/** Rejilla de baldosas: 2 columnas en el móvil en vertical, 3 en el móvil en horizontal o tablet, 4 en pantallas anchas. */
@Composable
fun TileGrid(tiles: List<Tile>, minColumns: Int = 2) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val maxCols = when { maxWidth >= 760.dp -> 4; maxWidth >= 520.dp -> 3; else -> minColumns }.coerceAtMost(maxOf(minColumns, tiles.size))
        // Filas completas siempre que se pueda (6 baldosas: 3 + 3 mejor que 4 + 2)
        val cols = (maxCols downTo minColumns).firstOrNull { tiles.size % it == 0 } ?: maxCols
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (row in tiles.chunked(cols)) Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (t in row) TileCard(t, Modifier.weight(1f).fillMaxHeight().then(t.modifier))
                repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun TileCard(t: Tile, modifier: Modifier) {
    Card(onClick = t.onClick, modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = if (t.highlight) MaterialTheme.colorScheme.secondaryContainer else Color.White),
        elevation = CardDefaults.cardElevation(1.dp)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                Text(t.icon, fontSize = 20.sp)
            }
            Text(t.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Navy, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(t.subtitle, style = MaterialTheme.typography.bodySmall, color = Color(0xFF5A6270), maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Tarjeta «Retomar»: la última actividad del usuario en los métodos de enseñanza, para volver a ella de un toque. */
@Composable
fun ResumeCard(vm: MainViewModel) {
    LastActivity.version   // se redibuja al guardar una actividad nueva
    val uid = vm.store.currentUser?.id
    val last = LastActivity.get(uid) ?: return
    val (where, what) = LastActivity.describe(last.screen) { id -> vm.piece(id)?.title }
    SectionCard(onClick = { vm.resume(last.screen) }, container = Navy) {
        Label("Retomar · " + LastActivity.whenLabel(last.time), Gold)
        Text(where, style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Bold)
        if (what.isNotBlank()) Text(what, style = MaterialTheme.typography.bodyMedium, color = Color(0xFFDCE3EE), maxLines = 2, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(androidx.compose.material.icons.Icons.Filled.PlayArrow, null, tint = Gold)
            Text("Continuar donde lo dejaste", color = Gold, fontWeight = FontWeight.Bold)
        }
    }
}
