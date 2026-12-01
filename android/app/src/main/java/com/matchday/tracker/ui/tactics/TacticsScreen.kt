package com.matchday.tracker.ui.tactics

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.matchday.tracker.BuildConfig
import com.matchday.tracker.app
import com.matchday.tracker.data.KIT_COLORS
import com.matchday.tracker.data.Lineup
import com.matchday.tracker.ui.common.hexColor
import com.matchday.tracker.ui.theme.Bg
import com.matchday.tracker.ui.theme.Border
import com.matchday.tracker.ui.theme.Muted
import com.matchday.tracker.ui.theme.Surface
import com.matchday.tracker.ui.theme.TextMain
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TacticsScreen() {
    val vm: TacticsViewModel = viewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current

    var renaming by remember { mutableStateOf(false) }
    var showSaved by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var shareMenu by remember { mutableStateOf(false) }
    var formationMenu by remember { mutableStateOf(false) }
    var oppMenu by remember { mutableStateOf(false) }

    // Lineups handed over from a share link or a match's team sheet.
    val pending by context.app.pendingLineup.collectAsStateWithLifecycle()
    LaunchedEffect(pending) {
        pending?.let {
            vm.open(it)
            context.app.pendingLineup.value = null
            snackbar.showSnackbar("Opened “${it.name}”")
        }
    }

    val l = state.lineup
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
            // Title row
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable { renaming = true }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(l.name, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    Icon(Icons.Filled.Edit, "Rename", Modifier.padding(start = 6.dp).size(16.dp), tint = Muted)
                }
                IconButton(onClick = vm::undo, enabled = state.history.isNotEmpty()) { Icon(Icons.AutoMirrored.Filled.Undo, "Undo") }
                IconButton(onClick = { showSaved = true }) { Icon(Icons.Filled.FolderOpen, "Saved lineups") }
                Box {
                    IconButton(onClick = { shareMenu = true }) { Icon(Icons.Filled.Share, "Share") }
                    DropdownMenu(shareMenu, { shareMenu = false }) {
                        DropdownMenuItem(text = { Text("Share link") }, onClick = {
                            shareMenu = false
                            shareText(context, l.name, vm.codec.shareUrl(BuildConfig.WEB_BASE_URL, l))
                        })
                        DropdownMenuItem(text = { Text("Share image") }, onClick = {
                            shareMenu = false
                            scope.launch {
                                val ok = shareImage(context, l, measurer, density)
                                if (!ok) snackbar.showSnackbar("Couldn't create the image")
                            }
                        })
                    }
                }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More") }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem(text = { Text(if (l.opp != null) "Hide opponent" else "Show opponent") }, onClick = { menu = false; vm.toggleOpponent() })
                        if (l.opp != null) DropdownMenuItem(text = { Text("Opponent formation…") }, onClick = { menu = false; oppMenu = true })
                        DropdownMenuItem(text = { Text("Clear arrows") }, enabled = l.arrows.isNotEmpty(), onClick = { menu = false; vm.clearArrows() })
                        DropdownMenuItem(text = { Text("New lineup") }, onClick = { menu = false; vm.newLineup() })
                    }
                }
            }

            // Tools
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SingleChoiceSegmentedButtonRow(Modifier.weight(1f)) {
                    SegmentedButton(selected = state.tool == Tool.MOVE, onClick = { vm.setTool(Tool.MOVE) }, shape = SegmentedButtonDefaults.itemShape(0, 2)) { Text("Move") }
                    SegmentedButton(selected = state.tool == Tool.DRAW, onClick = { vm.setTool(Tool.DRAW) }, shape = SegmentedButtonDefaults.itemShape(1, 2)) { Text("Draw") }
                }
                Box {
                    FilterChip(selected = false, onClick = { formationMenu = true }, label = { Text(if (l.formation == "custom") "Custom" else l.formation) })
                    DropdownMenu(formationMenu, { formationMenu = false }) {
                        vm.codec.formations.forEach { f ->
                            DropdownMenuItem(text = { Text(f.id) }, onClick = { formationMenu = false; vm.setFormation(f.id) })
                        }
                    }
                    DropdownMenu(oppMenu, { oppMenu = false }) {
                        vm.codec.formations.forEach { f ->
                            DropdownMenuItem(text = { Text("Opponent: ${f.id}") }, onClick = { oppMenu = false; vm.setOpponentFormation(f.id) })
                        }
                    }
                }
            }

            // Pitch
            Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                Pitch(
                    lineup = l,
                    tool = state.tool,
                    selected = state.selected,
                    onSelect = vm::select,
                    onChange = vm::onPitchChange,
                    modifier = Modifier.aspectRatio(PITCH_ASPECT, matchHeightConstraintsFirst = true).clip(RoundedCornerShape(10.dp)),
                )
            }

            Text(
                if (state.tool == Tool.MOVE) "Drag players to move them · tap a player to edit" else "Drag on the pitch to draw a run or pass",
                color = Muted, fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterHorizontally),
            )

            // Kit colours + save
            Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                LazyRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(end = 8.dp)) {
                    items(KIT_COLORS) { c ->
                        Swatch(c, active = l.kit == c) { vm.setKit(c) }
                    }
                    if (l.opp != null) {
                        item { Text("Opp.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(start = 8.dp)) }
                        items(KIT_COLORS) { c -> Swatch(c, active = l.opp?.kit == c, size = 22) { vm.setOpponentKit(c) } }
                    }
                }
                Button(onClick = {
                    vm.save(asNew = false)
                    scope.launch { snackbar.showSnackbar("Lineup saved on this device") }
                }) { Text(if (state.savedId != null) "Save changes" else "Save") }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 64.dp))
    }

    // Edit player
    state.selected?.let { index ->
        val p = l.players[index]
        var number by remember(index) { mutableStateOf(p.n.toString()) }
        var name by remember(index) { mutableStateOf(p.name) }
        AlertDialog(
            onDismissRequest = { vm.select(null) },
            title = { Text("Player ${index + 1}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(number, { number = it.filter(Char::isDigit).take(2) }, label = { Text("Shirt number") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    OutlinedTextField(name, { name = it.take(24) }, label = { Text("Name") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.updatePlayer(index, number.toIntOrNull() ?: p.n, name)
                    vm.select(null)
                }) { Text("Done") }
            },
            dismissButton = { TextButton(onClick = { vm.select(null) }) { Text("Cancel") } },
        )
    }

    if (renaming) {
        var name by remember { mutableStateOf(l.name) }
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text("Lineup name") },
            text = { OutlinedTextField(name, { name = it.take(40) }, singleLine = true) },
            confirmButton = { TextButton(onClick = { vm.rename(name.ifBlank { "My XI" }); renaming = false }) { Text("Done") } },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text("Cancel") } },
        )
    }

    if (showSaved) {
        ModalBottomSheet(onDismissRequest = { showSaved = false }, containerColor = Surface) {
            Column(Modifier.navigationBarsPadding().padding(horizontal = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Saved lineups", fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.weight(1f))
                    if (state.savedId != null) TextButton(onClick = { vm.save(asNew = true); showSaved = false }) { Text("Save as new") }
                }
                if (state.saved.isEmpty()) {
                    Text("Nothing saved yet. Saved lineups stay on this device; use Share to send one elsewhere.", color = Muted, modifier = Modifier.padding(vertical = 24.dp))
                } else {
                    LazyColumn(Modifier.height(380.dp), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 12.dp)) {
                        items(state.saved, key = { it.id }) { s ->
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Bg).border(1.dp, Border, RoundedCornerShape(12.dp))
                                    .clickable { vm.open(s.lineup, s.id); showSaved = false }.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(s.lineup.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "${if (s.lineup.formation == "custom") "Custom" else s.lineup.formation} · ${DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(s.savedAt))}",
                                        color = Muted, fontSize = 12.sp,
                                    )
                                }
                                IconButton(onClick = { vm.delete(s.id) }) { Icon(Icons.Filled.Delete, "Delete ${s.lineup.name}", tint = Muted) }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun Swatch(hex: String, active: Boolean, size: Int = 28, onClick: () -> Unit) {
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(hexColor(hex))
            .border(2.dp, if (active) TextMain else Border, CircleShape)
            .clickable(onClick = onClick),
    )
}

private fun shareText(context: Context, title: String, url: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, title)
        putExtra(Intent.EXTRA_TEXT, "$title – my lineup on Matchday Tracker\n$url")
    }
    context.startActivity(Intent.createChooser(send, "Share lineup"))
}

/** Renders the board to a PNG and opens the share sheet. */
private suspend fun shareImage(context: Context, lineup: Lineup, measurer: TextMeasurer, density: Density): Boolean = runCatching {
    val file = withContext(Dispatchers.Default) {
        val width = 1080
        val header = 150
        val pad = 36
        val pitchW = width - pad * 2
        val pitchH = (pitchW / PITCH_ASPECT).toInt()
        val height = header + pitchH + pad
        val bitmap = ImageBitmap(width, height)
        CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(bitmap), Size(width.toFloat(), height.toFloat())) {
            drawRect(Bg)
            drawText(measurer, lineup.name, androidx.compose.ui.geometry.Offset(pad.toFloat(), 36f),
                TextStyle(color = TextMain, fontSize = (54f).toSp(), fontWeight = FontWeight.ExtraBold), maxLines = 1)
            drawText(measurer, "${if (lineup.formation == "custom") "Custom" else lineup.formation} · Matchday Tracker",
                androidx.compose.ui.geometry.Offset(pad.toFloat(), 104f), TextStyle(color = Muted, fontSize = (30f).toSp()))
            inset(pad.toFloat(), header.toFloat(), pad.toFloat(), pad.toFloat()) {
                drawPitch(lineup, selected = null, draft = null, measurer = measurer)
            }
        }
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        File(dir, "lineup.png").also { f -> f.outputStream().use { bitmap.asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, "Share lineup image"))
    true
}.getOrDefault(false)
