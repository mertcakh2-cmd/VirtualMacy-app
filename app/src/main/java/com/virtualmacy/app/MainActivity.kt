package com.virtualmacy.app

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import java.io.File
import kotlin.math.roundToInt

private val Bg = Color(0xFF0E1116)
private val Surface1 = Color(0xFF171B22)
private val Accent = Color(0xFF8AB4FF)

private val Scheme = darkColorScheme(
    primary = Accent, onPrimary = Color(0xFF0B1B3A),
    background = Bg, surface = Surface1, onSurface = Color(0xFFE6E9EF),
    onBackground = Color(0xFFE6E9EF), surfaceVariant = Color(0xFF222833),
    secondaryContainer = Color(0xFF263250),
)

sealed interface Screen {
    data object Home : Screen
    data class Edit(val cfg: VmConfig?) : Screen
    data class Logs(val cfg: VmConfig?) : Screen
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme(colorScheme = Scheme) { Surface(color = Bg, modifier = Modifier.fillMaxSize()) { App() } } }
    }
}

@Composable
fun App() {
    val ctx = LocalContext.current
    val vms = remember { mutableStateListOf<VmConfig>().apply { addAll(Store.load(ctx)) } }
    var screen by remember { mutableStateOf<Screen>(Screen.Home) }
    var tick by remember { mutableIntStateOf(0) }

    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(obs); onDispose { owner.lifecycle.removeObserver(obs) }
    }
    LaunchedEffect(Unit) { AppLog.log("VirtualMacy started. Host: ${Native.cores()} cores, ${Native.memMb()} MB RAM.") }

    BackHandler(enabled = screen != Screen.Home) { screen = Screen.Home }

    when (val s = screen) {
        Screen.Home -> HomeScreen(vms, tick,
            onAdd = { screen = Screen.Edit(null) },
            onEdit = { screen = Screen.Edit(it) },
            onLogs = { screen = Screen.Logs(it) },
            onDelete = { vms.remove(it); Store.save(ctx, vms); AppLog.log("Deleted '${it.name}' (disk files in Termux are kept).") })
        is Screen.Edit -> EditScreen(s.cfg, vms,
            onSave = { cfg ->
                val i = vms.indexOfFirst { it.id == cfg.id }
                if (i >= 0) vms[i] = cfg else vms.add(cfg)
                Store.save(ctx, vms); screen = Screen.Home
            },
            onCancel = { screen = Screen.Home })
        is Screen.Logs -> LogScreen(s.cfg, onBack = { screen = Screen.Home })
    }
}

@Composable
fun HomeScreen(
    vms: List<VmConfig>, tick: Int,
    onAdd: () -> Unit, onEdit: (VmConfig) -> Unit, onLogs: (VmConfig?) -> Unit, onDelete: (VmConfig) -> Unit,
) {
    val ctx = LocalContext.current
    @Suppress("UNUSED_EXPRESSION") tick
    val storageOk = Actions.hasStorage()
    val termuxOk = Actions.termuxInstalled(ctx)

    Scaffold(
        containerColor = Bg,
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = onAdd, containerColor = Accent, contentColor = Color(0xFF0B1B3A)) {
                Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp)); Text("New Mac")
            }
        },
    ) { pad ->
        LazyColumn(Modifier.padding(pad).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Row(Modifier.fillMaxWidth().padding(top = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("VirtualMacy", fontSize = 30.sp, fontWeight = FontWeight.Bold)
                        Text("macOS VMs on Android via QEMU + Termux", color = Color(0xFF8B93A3), fontSize = 13.sp)
                    }
                    IconButton(onClick = { onLogs(null) }) { Icon(Icons.Default.Description, "App log") }
                }
            }
            if (!termuxOk) item { Notice("Termux not found", "Install Termux from F-Droid or GitHub (not Play Store).") }
            if (!storageOk) item { Notice("Storage access needed", "VirtualMacy shares scripts and logs with Termux through /sdcard/VirtualMacy.", "Grant") { Actions.requestStorage(ctx) } }
            if (termuxOk) item {
                Notice("One-time Termux setup", "In Termux run:  mkdir -p ~/.termux && echo 'allow-external-apps=true' >> ~/.termux/termux.properties && termux-setup-storage  then restart Termux.", subtle = true)
            }
            if (vms.isEmpty()) item {
                Text("No virtual Macs yet. Tap New Mac to create one.", color = Color(0xFF8B93A3), modifier = Modifier.padding(vertical = 32.dp))
            }
            items(vms, key = { it.id }) { vm -> VmCard(vm, onEdit, onLogs, onDelete) }
            item { Spacer(Modifier.height(96.dp)) }
        }
    }
}

@Composable
fun Notice(title: String, body: String, action: String? = null, subtle: Boolean = false, onAction: () -> Unit = {}) {
    Card(colors = CardDefaults.cardColors(containerColor = if (subtle) Surface1 else Color(0xFF3A2A1A)), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(body, fontSize = 13.sp, color = Color(0xFFB4BAC6), modifier = Modifier.padding(top = 4.dp))
            if (action != null) TextButton(onClick = onAction) { Text(action) }
        }
    }
}

@Composable
fun VmCard(vm: VmConfig, onEdit: (VmConfig) -> Unit, onLogs: (VmConfig?) -> Unit, onDelete: (VmConfig) -> Unit) {
    val ctx = LocalContext.current
    Card(colors = CardDefaults.cardColors(containerColor = Surface1), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text(vm.name, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Text("${vm.version.name} ${vm.version.number}", color = Accent, fontSize = 14.sp)
            Text("${vm.cores} cores  ·  ${vm.ramMb / 1024} GB RAM  ·  ${vm.diskGb} GB disk  ·  VNC :${vm.vncPort}",
                color = Color(0xFF8B93A3), fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
            if (vm.version.note.isNotBlank()) Text(vm.version.note, color = Color(0xFF6F7788), fontSize = 12.sp)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = { Actions.prepare(ctx, vm) }) { Icon(Icons.Default.Build, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Prepare") }
                Button(onClick = { Actions.start(ctx, vm) }, colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color(0xFF0B1B3A))) {
                    Icon(Icons.Default.PlayArrow, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Start")
                }
                OutlinedButton(onClick = { Actions.stop(ctx, vm) }) { Icon(Icons.Default.Stop, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Stop") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                TextButton(onClick = { Actions.openDisplay(ctx, vm) }) { Icon(Icons.Default.Computer, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Display") }
                TextButton(onClick = { onLogs(vm) }) { Icon(Icons.Default.Description, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Logs") }
                TextButton(onClick = { onEdit(vm) }) { Icon(Icons.Default.Edit, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Edit") }
                TextButton(onClick = { onDelete(vm) }) { Icon(Icons.Default.Delete, null, Modifier.size(16.dp)) }
            }
        }
    }
}

@Composable
fun EditScreen(existing: VmConfig?, all: List<VmConfig>, onSave: (VmConfig) -> Unit, onCancel: () -> Unit) {
    val hostCores = remember { Native.cores() }
    val hostMb = remember { Native.memMb() }
    val base = remember { existing ?: VmConfig(vncPort = (all.maxOfOrNull { it.vncPort } ?: 5900) + 1) }
    var name by remember { mutableStateOf(base.name) }
    var versionId by remember { mutableStateOf(base.versionId) }
    var cores by remember { mutableFloatStateOf(base.cores.toFloat()) }
    var ram by remember { mutableFloatStateOf(base.ramMb.toFloat()) }
    var disk by remember { mutableFloatStateOf(base.diskGb.toFloat()) }
    var port by remember { mutableStateOf(base.vncPort.toString()) }
    var cpu by remember { mutableStateOf(base.cpu) }
    var menu by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(if (existing == null) "New Mac" else "Edit Mac", fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp))
        OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())

        Box {
            OutlinedButton(onClick = { menu = true }, modifier = Modifier.fillMaxWidth()) {
                val v = Presets.byId(versionId); Text("${v.name} ${v.number}")
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                Presets.versions.forEach { v ->
                    DropdownMenuItem(text = { Text("${v.name} ${v.number}") }, onClick = { versionId = v.id; menu = false })
                }
            }
        }
        Presets.byId(versionId).note.takeIf { it.isNotBlank() }?.let { Text(it, color = Color(0xFF8B93A3), fontSize = 12.sp) }

        Labeled("CPU cores: ${cores.roundToInt()}  (host has $hostCores)") {
            Slider(cores, { cores = it }, valueRange = 1f..12f, steps = 10)
        }
        Labeled("RAM: ${ram.roundToInt() / 1024} GB" + if (hostMb > 0) "  (host has ${hostMb / 1024} GB)" else "") {
            Slider(ram, { ram = it }, valueRange = 2048f..16384f, steps = 13)
        }
        Labeled("Disk: ${disk.roundToInt()} GB") { Slider(disk, { disk = it }, valueRange = 32f..256f, steps = 13) }

        Text("Emulated CPU model", fontSize = 13.sp, color = Color(0xFF8B93A3))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CPU_MODELS.forEach { m -> FilterChip(selected = cpu == m, onClick = { cpu = m }, label = { Text(m.substringBefore("-"), fontSize = 12.sp) }) }
        }
        OutlinedTextField(port, { port = it.filter(Char::isDigit) }, label = { Text("VNC port (5900+)") }, singleLine = true, modifier = Modifier.fillMaxWidth())

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 8.dp)) {
            Button(
                onClick = {
                    val p = (port.toIntOrNull() ?: 5901).coerceIn(5900, 5999)
                    onSave(base.copy(name = name.ifBlank { "My Mac" }, versionId = versionId, cores = cores.roundToInt(),
                        ramMb = ram.roundToInt(), diskGb = disk.roundToInt(), vncPort = p, cpu = cpu))
                },
                colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color(0xFF0B1B3A)),
            ) { Text("Save") }
            TextButton(onClick = onCancel) { Text("Cancel") }
        }
    }
}

@Composable
private fun Labeled(label: String, content: @Composable () -> Unit) {
    Column { Text(label, fontSize = 13.sp, color = Color(0xFFB4BAC6)); content() }
}

@Composable
fun LogScreen(cfg: VmConfig?, onBack: () -> Unit) {
    val tabs = if (cfg == null) listOf("App") else listOf("QEMU", "Setup", "App")
    var tab by remember { mutableIntStateOf(0) }
    val lines = remember { mutableStateListOf<String>() }
    val state = rememberLazyListState()
    val clip = LocalClipboardManager.current
    val current = tabs[tab]

    LaunchedEffect(current, cfg?.id) {
        lines.clear()
        if (current == "App" || cfg == null) return@LaunchedEffect
        val path = File(Actions.vmDir(cfg), if (current == "QEMU") "qemu.log" else "setup.log").path
        var partial = ""
        LogTail.tail(path).collect { chunk ->
            val parts = (partial + chunk.replace("\r\n", "\n").replace('\r', '\n')).split("\n")
            partial = parts.last()
            parts.dropLast(1).forEach { lines.add(it) }
            if (lines.size > 5000) lines.removeRange(0, 1000)
        }
    }
    val shown: List<String> = if (current == "App") AppLog.lines else lines
    LaunchedEffect(shown.size) { if (shown.isNotEmpty()) state.scrollToItem(shown.lastIndex) }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back") }
            Text(cfg?.name?.let { "$it logs" } ?: "App log", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            IconButton(onClick = { clip.setText(AnnotatedString(shown.joinToString("\n"))) }) { Icon(Icons.Default.ContentCopy, "Copy") }
        }
        if (tabs.size > 1) TabRow(selectedTabIndex = tab, containerColor = Bg) {
            tabs.forEachIndexed { i, t -> Tab(selected = tab == i, onClick = { tab = i }, text = { Text(t) }) }
        }
        LazyColumn(state = state, modifier = Modifier.fillMaxSize().background(Color(0xFF080A0E)).padding(10.dp)) {
            if (shown.isEmpty()) item { Text("Waiting for log output…", color = Color(0xFF6F7788), fontFamily = FontFamily.Monospace, fontSize = 12.sp) }
            items(shown.size) { i ->
                val l = shown[i]
                val color = when {
                    "!!" in l || "FAILED" in l || "rror" in l -> Color(0xFFFF7B72)
                    "==" in l || "COMPLETE" in l -> Color(0xFF7EE787)
                    else -> Color(0xFFC9D1D9)
                }
                Text(l, color = color, fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 15.sp)
            }
        }
    }
}
