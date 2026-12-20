package `in`.acertv.commander

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.rhythmcache.adb.AdbClient
import io.github.rhythmcache.adb.FileKeyProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private val PilotTeal = Color(0xFF53D6C7)
private val PilotBackground = Color(0xFF08131F)
private val PilotSurface = Color(0xFF112333)

private data class AppEntry(val name: String, val packageName: String) {
    fun encode(): String = "$name|$packageName"
    companion object {
        fun decode(value: String): AppEntry? {
            val parts = value.split("|", limit = 2)
            return if (parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank())
                AppEntry(parts[0], parts[1]) else null
        }
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("tv", MODE_PRIVATE)
        val defaultApps = listOf(
            AppEntry("YouTube", "com.google.android.youtube.tv"),
            AppEntry("Stremio", "com.stremio.one")
        )
        val savedApps = prefs.getStringSet("apps", null)?.mapNotNull(AppEntry::decode) ?: defaultApps
        setContent {
            val colors = darkColorScheme(
                primary = PilotTeal, onPrimary = Color(0xFF06201E),
                background = PilotBackground, onBackground = Color(0xFFEAF4F8),
                surface = PilotSurface, onSurface = Color(0xFFEAF4F8),
                surfaceVariant = Color(0xFF1B3041), onSurfaceVariant = Color(0xFFB4C6D2)
            )
            MaterialTheme(colorScheme = colors) {
                PilotScreen(
                    initialHost = prefs.getString("host", "") ?: "",
                    initialPairPort = prefs.getString("pairPort", "") ?: "",
                    initialConnectPort = prefs.getString("connectPort", "") ?: "",
                    initialApps = savedApps,
                    onSave = { host, pairPort, connectPort ->
                        prefs.edit().putString("host", host).putString("pairPort", pairPort)
                            .putString("connectPort", connectPort).apply()
                    },
                    onSaveApps = { apps ->
                        prefs.edit().putStringSet("apps", apps.map(AppEntry::encode).toSet()).apply()
                    },
                    keyFile = File(filesDir, "acer-tv-adbkey")
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PilotScreen(
    initialHost: String,
    initialPairPort: String,
    initialConnectPort: String,
    initialApps: List<AppEntry>,
    onSave: (String, String, String) -> Unit,
    onSaveApps: (List<AppEntry>) -> Unit,
    keyFile: File
) {
    var host by remember { mutableStateOf(initialHost) }
    var pairPort by remember { mutableStateOf(initialPairPort) }
    var connectPort by remember { mutableStateOf(initialConnectPort) }
    var pin by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Not connected") }
    var connected by remember { mutableStateOf(false) }
    var showConnectionSettings by remember { mutableStateOf(false) }
    var output by remember { mutableStateOf("Connect to your TV to begin.") }
    var busy by remember { mutableStateOf(false) }
    var pendingRestart by remember { mutableStateOf(false) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var showAddApp by remember { mutableStateOf(false) }
    var newAppName by remember { mutableStateOf("") }
    var newAppPackage by remember { mutableStateOf("") }
    val apps = remember { mutableStateListOf<AppEntry>().apply { addAll(initialApps) } }
    val scope = rememberCoroutineScope()
    val keyProvider = remember(keyFile) { FileKeyProvider(keyFile) }
    val clipboardManager = androidx.compose.ui.platform.LocalClipboardManager.current

    fun runCommand(command: String, diagnostic: Boolean = false) {
        if (busy) return
        val port = connectPort.toIntOrNull()
        if (host.isBlank() || port == null) {
            output = "Enter the TV IP address and connection port in Settings first."
            selectedTab = 4
            return
        }
        busy = true
        status = "Working…"
        onSave(host.trim(), pairPort.trim(), connectPort.trim())
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    AdbClient.connectTls(host.trim(), port, keyProvider).use { it.shell(command) }
                }
                output = if (result.isSuccess) result.stdoutText.ifBlank { "Command completed." }
                    else "Command failed (${result.exitCode}):\n${result.stderrText}"
                status = if (result.isSuccess) "Connected" else "Command failed"
                if (result.isSuccess) { connected = true; showConnectionSettings = false }
                if (diagnostic) selectedTab = 3
            } catch (t: Throwable) {
                status = "Connection failed"
                connected = false
                output = (t.message ?: t.javaClass.simpleName) +
                    "\n\nCheck Wireless debugging and the current connection port."
                if (diagnostic) selectedTab = 3
            } finally {
                busy = false
            }
        }
    }

    fun pair() {
        val port = pairPort.toIntOrNull()
        if (host.isBlank() || port == null || pin.length != 6) {
            output = "Enter the TV IP, pairing port and six-digit pairing code."
            selectedTab = 3
            return
        }
        busy = true
        status = "Pairing securely…"
        onSave(host.trim(), pairPort.trim(), connectPort.trim())
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    AdbClient.pairTls(host.trim(), port, pin.trim(), keyProvider)
                }
                status = if (result.isSuccess) "Pairing successful" else "Pairing failed"
                output = if (result.isSuccess)
                    "This phone is paired. Enter the separate connection port, then tap Connect."
                else "Pairing did not complete: ${result.exceptionOrNull()?.message}"
                pin = ""
                selectedTab = 3
            } catch (t: Throwable) {
                status = "Pairing failed"
                output = t.message ?: t.javaClass.simpleName
                selectedTab = 3
            } finally {
                busy = false
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("TVPilot", fontWeight = FontWeight.Bold, fontSize = 21.sp)
                        Text("GUIDED TV HELP • YOUR TV, YOUR CONTROL", fontSize = 10.sp, letterSpacing = 1.1.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        bottomBar = {
            NavigationBar(containerColor = PilotSurface) {
                NavigationBarItem(selected = selectedTab == 0, onClick = { selectedTab = 0 },
                    icon = { Text("⌂") }, label = { Text("Remote") })
                NavigationBarItem(selected = selectedTab == 1, onClick = { selectedTab = 1 },
                    icon = { Text("♥") }, label = { Text("Health") })
                NavigationBarItem(selected = selectedTab == 2, onClick = { selectedTab = 2 },
                    icon = { Text("▦") }, label = { Text("Apps") })
                NavigationBarItem(selected = selectedTab == 3, onClick = { selectedTab = 3 },
                    icon = { Text("≡") }, label = { Text("Diagnostics") })
                NavigationBarItem(selected = selectedTab == 4, onClick = { selectedTab = 4 },
                    icon = { Text("⚙") }, label = { Text("Settings") })
                NavigationBarItem(selected = selectedTab == 5, onClick = { selectedTab = 5 },
                    icon = { Text("✚") }, label = { Text("Help") })
            }
        }
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF153344)),
                border = BorderStroke(1.dp, Color(0xFF285064))
            ) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("DEVICE CONTROL CENTRE", color = PilotTeal, fontSize = 11.sp,
                        fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                    Text(if (connected) "Your TV is connected." else "Your TV, at a glance.",
                        style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(shape = RoundedCornerShape(50), color = if (connected) Color(0xFF234B4A) else Color(0xFF293849)) {
                            Text(if (busy) "WORKING" else status.uppercase(),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                color = PilotTeal, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                        Text("Private local ADB connection", color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            when (selectedTab) {
                0 -> {
                    if (!connected || showConnectionSettings) {
                        SectionCard("Connect your TV", "Use the two ports shown on the TV's Wireless debugging screen.") {
                            OutlinedTextField(value = host, onValueChange = { host = it },
                                label = { Text("TV IP address") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(value = pairPort, onValueChange = { pairPort = it.filter(Char::isDigit) },
                                    label = { Text("Pairing port") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f))
                                OutlinedTextField(value = connectPort, onValueChange = { connectPort = it.filter(Char::isDigit) },
                                    label = { Text("Connect port") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f))
                            }
                            OutlinedTextField(value = pin, onValueChange = { pin = it.filter(Char::isDigit).take(6) },
                                label = { Text("6-digit pairing code") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                singleLine = true, modifier = Modifier.fillMaxWidth())
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { pair() }, enabled = !busy, modifier = Modifier.weight(1f)) { Text("Pair TV") }
                                FilledTonalButton(onClick = { runCommand("getprop ro.product.model && getprop ro.build.version.release") },
                                    enabled = !busy, modifier = Modifier.weight(1f)) { Text("Connect") }
                            }
                        }
                    } else {
                        OutlinedButton(onClick = { showConnectionSettings = true }, modifier = Modifier.fillMaxWidth()) {
                            Text("Connection settings")
                        }
                    }
                    SectionCard("Quick controls", "Send everyday remote commands over your secure connection.") {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ActionButton("⌂  Home", Modifier.weight(1f)) { runCommand("input keyevent 3") }
                            ActionButton("↶  Back", Modifier.weight(1f)) { runCommand("input keyevent 4") }
                            ActionButton("OK", Modifier.weight(1f)) { runCommand("input keyevent 66") }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ActionButton("↑", Modifier.weight(1f)) { runCommand("input keyevent 19") }
                            ActionButton("↓", Modifier.weight(1f)) { runCommand("input keyevent 20") }
                            ActionButton("←", Modifier.weight(1f)) { runCommand("input keyevent 21") }
                            ActionButton("→", Modifier.weight(1f)) { runCommand("input keyevent 22") }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ActionButton("Volume +", Modifier.weight(1f)) { runCommand("input keyevent 24") }
                            ActionButton("Volume −", Modifier.weight(1f)) { runCommand("input keyevent 25") }
                        }
                    }
                }
                1 -> {
                    SectionCard("TV health", "Choose a check. Results open automatically in Diagnostics.") {
                        ActionButton("Device info", Modifier.fillMaxWidth()) {
                            runCommand("echo 'MANUFACTURER'; getprop ro.product.manufacturer; echo 'MODEL'; getprop ro.product.model; echo 'DEVICE'; getprop ro.product.device; echo 'ANDROID'; getprop ro.build.version.release; echo 'SDK'; getprop ro.build.version.sdk; echo 'BUILD'; getprop ro.build.display.id; echo 'PATCH'; getprop ro.build.version.security_patch; echo 'CPU'; getprop ro.product.cpu.abi", true)
                        }
                        ActionButton("RAM", Modifier.fillMaxWidth()) { runCommand("free -h", true) }
                        ActionButton("Storage", Modifier.fillMaxWidth()) {
                            runCommand("echo 'FILESYSTEM STORAGE'; df -h /data /storage/emulated/0; echo 'MOUNTED VOLUMES'; df -h", true)
                        }
                        ActionButton("Bluetooth", Modifier.fillMaxWidth()) { runCommand("dumpsys bluetooth_manager", true) }
                    }
                }
                2 -> {
                    SectionCard("Launch apps", "Add your own TV apps using their Android package names.") {
                        apps.forEach { app ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ActionButton(app.name, Modifier.weight(1f)) {
                                    runCommand("monkey -p '${app.packageName}' 1")
                                }
                                TextButton(onClick = {
                                    apps.remove(app)
                                    onSaveApps(apps.toList())
                                }) { Text("Remove") }
                            }
                        }
                        Button(onClick = { newAppName = ""; newAppPackage = ""; showAddApp = true },
                            modifier = Modifier.fillMaxWidth()) { Text("＋ Add custom app") }
                    }
                }
                3 -> {
                    SectionCard("Diagnostic output", "Latest response from your TV.") {
                        Text(output, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                        OutlinedButton(onClick = { clipboardManager.setText(androidx.compose.ui.text.AnnotatedString(output)) },
                            modifier = Modifier.fillMaxWidth()) { Text("Copy output") }
                    }
                }
                5 -> {
                    SectionCard("Guided troubleshooting", "Choose the problem. TVPilot explains a safe check and gives you a command to copy. It will not run repair commands for you.") {
                        GuideCard("TV is slow or freezing",
                            "A read-only snapshot of memory and active processes can help show whether RAM pressure is involved.",
                            "free -h; echo 'TOP PROCESSES'; top -b -n 1 | head -n 15",
                            onCopy = { clipboardManager.setText(androidx.compose.ui.text.AnnotatedString("free -h; echo 'TOP PROCESSES'; top -b -n 1 | head -n 15")) })
                        GuideCard("Apps stuck on Installing or Pending",
                            "This checks Android's active package-install sessions. It does not cancel or change an installation.",
                            "dumpsys package | grep -A 18 'Active install sessions'",
                            onCopy = { clipboardManager.setText(androidx.compose.ui.text.AnnotatedString("dumpsys package | grep -A 18 'Active install sessions'")) })
                        GuideCard("Storage or USB drive problem",
                            "This lists mounted storage and free space. Do not format or remove a drive based only on this output.",
                            "df -h; echo 'VOLUMES'; sm list-volumes all",
                            onCopy = { clipboardManager.setText(androidx.compose.ui.text.AnnotatedString("df -h; echo 'VOLUMES'; sm list-volumes all")) })
                        GuideCard("Bluetooth will not pair",
                            "This reads the Bluetooth service status. It does not toggle Bluetooth or forget paired devices.",
                            "dumpsys bluetooth_manager",
                            onCopy = { clipboardManager.setText(androidx.compose.ui.text.AnnotatedString("dumpsys bluetooth_manager")) })
                        GuideCard("Home screen or launcher problem",
                            "This asks Android which activity currently handles the Home action. It does not change your default launcher.",
                            "cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME",
                            onCopy = { clipboardManager.setText(androidx.compose.ui.text.AnnotatedString("cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME")) })
                    }
                    SectionCard("TVPilot safety levels", "Every action is classified before it is offered.") {
                        Text("GREEN • One tap for safe checks and verified low-risk tasks. Cache cleaning must never clear app data. Lite debloating is allowed only for packages verified on this exact TV profile.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall)
                        Text("AMBER • Before a change, explain exactly what changes, why it may help, possible side effects and how to reverse it. Ask for confirmation.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall)
                        Text("RED • Ask about the device and intended outcome. Explain one risky step at a time, get separate confirmation, verify the result and stop if anything unexpected happens.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall)
                    }
                    SectionCard("How to use a check", "1. Tap Copy command. 2. Paste it into Bugjaeger or your ADB shell. 3. Run it and copy the result here to ChatGPT. We will interpret it before suggesting any change.") {
                        Text("Start with one check only. Never run a command you do not understand. These checks are read-only; no fix is applied automatically.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
                4 -> {
                    SectionCard("Connection", "Manage your saved TV connection details.") {
                        Text(if (connected) "Connected to $host" else "Not currently connected")
                        OutlinedButton(onClick = { showConnectionSettings = !showConnectionSettings },
                            modifier = Modifier.fillMaxWidth()) {
                            Text(if (showConnectionSettings) "Hide connection details" else "Edit connection details")
                        }
                        if (showConnectionSettings) {
                            OutlinedTextField(value = host, onValueChange = { host = it },
                                label = { Text("TV IP address") }, modifier = Modifier.fillMaxWidth())
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(value = pairPort, onValueChange = { pairPort = it.filter(Char::isDigit) },
                                    label = { Text("Pairing port") }, modifier = Modifier.weight(1f))
                                OutlinedTextField(value = connectPort, onValueChange = { connectPort = it.filter(Char::isDigit) },
                                    label = { Text("Connect port") }, modifier = Modifier.weight(1f))
                            }
                            OutlinedTextField(value = pin, onValueChange = { pin = it.filter(Char::isDigit).take(6) },
                                label = { Text("6-digit pairing code") }, modifier = Modifier.fillMaxWidth())
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { pair() }, modifier = Modifier.weight(1f)) { Text("Pair TV") }
                                Button(onClick = { runCommand("getprop ro.product.model && getprop ro.build.version.release") },
                                    modifier = Modifier.weight(1f)) { Text("Connect") }
                            }
                        }
                        OutlinedButton(onClick = { connected = false; showConnectionSettings = true },
                            modifier = Modifier.fillMaxWidth()) { Text("Disconnect display") }
                    }
                    }
                    SectionCard("Device actions", "Actions that affect the TV require confirmation.") {
                        OutlinedButton(onClick = { pendingRestart = true }, enabled = !busy,
                            modifier = Modifier.fillMaxWidth()) { Text("Restart TV…") }
                    }
                    Text("Privacy first • No account • No analytics • ADB key stays in private app storage. Pairing codes are never saved.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    SectionCard("About TVPilot", "Your TV. Your control.") {
                        Text("Created and owned by Sandeep Chandiok.",
                            fontWeight = FontWeight.SemiBold)
                        Text("Developed with technical and development assistance from ChatGPT, an AI assistant by OpenAI. ChatGPT is not an owner or legal partner of this project.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }

    if (showAddApp) {
        AlertDialog(
            onDismissRequest = { showAddApp = false },
            title = { Text("Add a TV app") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = newAppName, onValueChange = { newAppName = it },
                        label = { Text("Display name") }, singleLine = true)
                    OutlinedTextField(value = newAppPackage, onValueChange = { newAppPackage = it },
                        label = { Text("Android package name") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val name = newAppName.trim()
                    val pkg = newAppPackage.trim()
                    if (name.isNotEmpty() && pkg.matches(Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+"))) {
                        apps.add(AppEntry(name, pkg))
                        onSaveApps(apps.toList())
                        showAddApp = false
                    }
                }) { Text("Add app") }
            },
            dismissButton = { TextButton(onClick = { showAddApp = false }) { Text("Cancel") } }
        )
    }

    if (pendingRestart) {
        AlertDialog(
            onDismissRequest = { pendingRestart = false },
            title = { Text("Restart the TV?") },
            text = { Text("This will reboot the TV immediately. Continue only if you are sure.") },
            confirmButton = {
                TextButton(onClick = { pendingRestart = false; runCommand("reboot") }) { Text("Restart") }
            },
            dismissButton = { TextButton(onClick = { pendingRestart = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun SectionCard(title: String, subtitle: String, content: @Composable ColumnScope.() -> Unit) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            content()
        }
    }
}

@Composable
private fun ActionButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick, modifier = modifier.heightIn(min = 46.dp),
        shape = RoundedCornerShape(13.dp), border = BorderStroke(1.dp, Color(0xFF345366)),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
    ) { Text(label, fontWeight = FontWeight.Medium) }
}

 
@Composable
private fun GuideCard(title: String, explanation: String, command: String, onCopy: () -> Unit) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(explanation, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surface) {
                Text(command, modifier = Modifier.fillMaxWidth().padding(10.dp),
                    style = MaterialTheme.typography.bodySmall)
            }
            OutlinedButton(onClick = onCopy, modifier = Modifier.fillMaxWidth()) {
                Text("Copy safe check")
            }
        }
    }
}
