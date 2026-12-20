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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("tv", MODE_PRIVATE)
        setContent {
            val colors = darkColorScheme(
                primary = PilotTeal,
                onPrimary = Color(0xFF06201E),
                background = PilotBackground,
                onBackground = Color(0xFFEAF4F8),
                surface = PilotSurface,
                onSurface = Color(0xFFEAF4F8),
                surfaceVariant = Color(0xFF1B3041),
                onSurfaceVariant = Color(0xFFB4C6D2)
            )
            MaterialTheme(colorScheme = colors) {
                PilotScreen(
                    initialHost = prefs.getString("host", "") ?: "",
                    initialPairPort = prefs.getString("pairPort", "") ?: "",
                    initialConnectPort = prefs.getString("connectPort", "") ?: "",
                    onSave = { host, pairPort, connectPort ->
                        prefs.edit()
                            .putString("host", host)
                            .putString("pairPort", pairPort)
                            .putString("connectPort", connectPort)
                            .apply()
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
    onSave: (String, String, String) -> Unit,
    keyFile: File
) {
    var host by remember { mutableStateOf(initialHost) }
    var pairPort by remember { mutableStateOf(initialPairPort) }
    var connectPort by remember { mutableStateOf(initialConnectPort) }
    var pin by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Not connected") }
    var output by remember { mutableStateOf("Pair your TV once, then connect securely over your local Wi-Fi.") }
    var busy by remember { mutableStateOf(false) }
    var pendingRestart by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val keyProvider = remember(keyFile) { FileKeyProvider(keyFile) }

    fun runCommand(command: String) {
        if (busy) return
        val port = connectPort.toIntOrNull()
        if (host.isBlank() || port == null) {
            output = "Enter the TV IP address and connection port first."
            return
        }
        busy = true
        status = "Connecting…"
        onSave(host.trim(), pairPort.trim(), connectPort.trim())
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    AdbClient.connectTls(host.trim(), port, keyProvider).use { it.shell(command) }
                }
                output = if (result.isSuccess) {
                    result.stdoutText.ifBlank { "Command completed." }
                } else {
                    "Command failed (${result.exitCode}):\n${result.stderrText}"
                }
                status = if (result.isSuccess) "Connected" else "Command failed"
            } catch (t: Throwable) {
                status = "Connection failed"
                output = (t.message ?: t.javaClass.simpleName) +
                    "\n\nCheck Wireless debugging and the current connection port."
            } finally {
                busy = false
            }
        }
    }

    fun pair() {
        val port = pairPort.toIntOrNull()
        if (host.isBlank() || port == null || pin.length != 6) {
            output = "Enter the TV IP, pairing port and six-digit pairing code."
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
                output = if (result.isSuccess) {
                    "This phone is paired. Enter the separate connection port and tap Connect."
                } else {
                    "Pairing did not complete: ${result.exceptionOrNull()?.message}"
                }
                pin = ""
            } catch (t: Throwable) {
                status = "Pairing failed"
                output = t.message ?: t.javaClass.simpleName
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
                        Text("YOUR TV. YOUR CONTROL.", fontSize = 10.sp, letterSpacing = 1.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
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
                Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("DEVICE CONTROL CENTRE", color = PilotTeal, fontSize = 11.sp,
                        fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                    Text("Your TV, at a glance.", style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(shape = RoundedCornerShape(50), color = Color(0xFF234B4A)) {
                            Text(if (busy) "WORKING" else status.uppercase(), modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                color = PilotTeal, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                        Text("Private local ADB connection", color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            SectionCard("Connect your TV", "Use the two ports shown on the TV's Wireless debugging screen.") {
                OutlinedTextField(
                    value = host, onValueChange = { host = it }, label = { Text("TV IP address") },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = pairPort, onValueChange = { pairPort = it.filter(Char::isDigit) },
                        label = { Text("Pairing port") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = connectPort, onValueChange = { connectPort = it.filter(Char::isDigit) },
                        label = { Text("Connect port") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = pin, onValueChange = { pin = it.filter(Char::isDigit).take(6) },
                    label = { Text("6-digit pairing code") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { pair() }, enabled = !busy, modifier = Modifier.weight(1f)) {
                        Text("Pair TV")
                    }
                    FilledTonalButton(
                        onClick = { runCommand("getprop ro.product.model && getprop ro.build.version.release") },
                        enabled = !busy, modifier = Modifier.weight(1f)
                    ) { Text("Connect") }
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

            SectionCard("TV health", "Read-only checks. No settings are changed.") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionButton("Device info", Modifier.weight(1f)) {
                        runCommand("echo 'MANUFACTURER'; getprop ro.product.manufacturer; echo 'MODEL'; getprop ro.product.model; echo 'DEVICE'; getprop ro.product.device; echo 'ANDROID'; getprop ro.build.version.release; echo 'SDK'; getprop ro.build.version.sdk; echo 'BUILD'; getprop ro.build.display.id; echo 'PATCH'; getprop ro.build.version.security_patch; echo 'CPU'; getprop ro.product.cpu.abi")
                    }
                    ActionButton("RAM", Modifier.weight(1f)) { runCommand("free -h") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionButton("Storage", Modifier.weight(1f)) {
                        runCommand("echo 'FILESYSTEM STORAGE'; df -h /data /storage/emulated/0; echo 'MOUNTED VOLUMES'; df -h")
                    }
                    ActionButton("Bluetooth", Modifier.weight(1f)) { runCommand("dumpsys bluetooth_manager") }
                }
            }

            SectionCard("Launch apps", "Open apps already installed on your TV.") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionButton("YouTube", Modifier.weight(1f)) { runCommand("monkey -p com.google.android.youtube.tv 1") }
                    ActionButton("Stremio", Modifier.weight(1f)) { runCommand("monkey -p com.stremio.one 1") }
                }
            }

            SectionCard("Diagnostic output", "Latest response from your TV.") {
                Text(output, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            }

            OutlinedButton(onClick = { pendingRestart = true }, enabled = !busy,
                modifier = Modifier.fillMaxWidth()) {
                Text("Restart TV…")
            }

            Text(
                "Privacy first • No account • No analytics • ADB key stays in private app storage. Pairing codes are never saved.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp)
            )
        }
    }

    if (pendingRestart) {
        AlertDialog(
            onDismissRequest = { pendingRestart = false },
            title = { Text("Restart the TV?") },
            text = { Text("This will reboot the TV immediately. Continue only if you are sure.") },
            confirmButton = {
                TextButton(onClick = { pendingRestart = false; runCommand("reboot") }) { Text("Restart") }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestart = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SectionCard(
    title: String,
    subtitle: String,
    content: @Composable ColumnScope.() -> Unit
) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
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
        onClick = onClick,
        modifier = modifier.heightIn(min = 46.dp),
        shape = RoundedCornerShape(13.dp),
        border = BorderStroke(1.dp, Color(0xFF345366)),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
    ) {
        Text(label, fontWeight = FontWeight.Medium)
    }
}
