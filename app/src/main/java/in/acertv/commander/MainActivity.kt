
package `in`.acertv.commander

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.rhythmcache.adb.AdbClient
import io.github.rhythmcache.adb.FileKeyProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("tv", MODE_PRIVATE)

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                CommanderScreen(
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
private fun CommanderScreen(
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
    var output by remember {
        mutableStateOf("Connect to your TV's Wireless debugging service to begin.")
    }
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
                    AdbClient.connectTls(host.trim(), port, keyProvider).use {
                        it.shell(command)
                    }
                }

                output = if (result.isSuccess) {
                    result.stdoutText.ifBlank { "Command completed." }
                } else {
                    "Command failed (${result.exitCode}):\n${result.stderrText}"
                }
                status = "Connected — command completed"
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

                status = if (result.isSuccess) {
                    "Pairing successful"
                } else {
                    "Pairing failed"
                }

                output = if (result.isSuccess) {
                    "This phone is paired. Enter the separate connection port and tap Test connection."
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
        topBar = {
            TopAppBar(
                title = { Text("TV Commander 0.2") }
            )
        }
    ) { padding ->

        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {

            Text(
                "Android TV Management",
                style = MaterialTheme.typography.titleLarge
            )

            Text(
                status,
                color = MaterialTheme.colorScheme.primary
            )

            OutlinedTextField(
                host,
                { host = it },
                label = { Text("TV IP address") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    pairPort,
                    { pairPort = it.filter(Char::isDigit) },
                    label = { Text("Pairing port") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )

                OutlinedTextField(
                    connectPort,
                    { connectPort = it.filter(Char::isDigit) },
                    label = { Text("Connection port") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
            }

            OutlinedTextField(
                pin,
                { pin = it.filter(Char::isDigit).take(6) },
                label = { Text("Six-digit pairing code") },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.NumberPassword
                ),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { pair() },
                    enabled = !busy,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Pair TV")
                }

                OutlinedButton(
                    onClick = {
                        runCommand("getprop ro.product.model && getprop ro.build.version.release")
                    },
                    enabled = !busy,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Test connection")
                }
            }

            HorizontalDivider()

            Text("Device Information", style = MaterialTheme.typography.titleLarge)

            OutlinedButton(
                onClick = {
                    runCommand(
                        "echo 'MANUFACTURER'; getprop ro.product.manufacturer; " +
                        "echo 'MODEL'; getprop ro.product.model; " +
                        "echo 'DEVICE'; getprop ro.product.device; " +
                        "echo 'ANDROID VERSION'; getprop ro.build.version.release; " +
                        "echo 'SDK'; getprop ro.build.version.sdk; " +
                        "echo 'BUILD'; getprop ro.build.display.id; " +
                        "echo 'SECURITY PATCH'; getprop ro.build.version.security_patch; " +
                        "echo 'CPU'; getprop ro.product.cpu.abi"
                    )
                },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Scan TV Information")
            }

            HorizontalDivider()

            Text("Performance", style = MaterialTheme.typography.titleLarge)

            OutlinedButton(
                onClick = { runCommand("free -h") },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("RAM and Memory")
            }

            HorizontalDivider()

            Text("Storage Diagnostics", style = MaterialTheme.typography.titleLarge)

            OutlinedButton(
                onClick = {
                    runCommand(
                        "echo 'FILESYSTEM STORAGE'; df -h /data /storage/emulated/0; " +
                        "echo 'MOUNTED VOLUMES'; df -h"
                    )
                },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Scan Internal and USB Storage")
            }

            HorizontalDivider()

            Text("Bluetooth Diagnostics", style = MaterialTheme.typography.titleLarge)

            OutlinedButton(
                onClick = { runCommand("dumpsys bluetooth_manager") },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Bluetooth Service Report")
            }

            HorizontalDivider()

            Text("Remote Controls", style = MaterialTheme.typography.titleLarge)

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { runCommand("input keyevent 3") },
                    enabled = !busy,
                    modifier = Modifier.weight(1f)
                ) { Text("Home") }

                OutlinedButton(
                    onClick = { runCommand("input keyevent 4") },
                    enabled = !busy,
                    modifier = Modifier.weight(1f)
                ) { Text("Back") }

                OutlinedButton(
                    onClick = { runCommand("input keyevent 66") },
                    enabled = !busy,
                    modifier = Modifier.weight(1f)
                ) { Text("OK") }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { runCommand("input keyevent 19") },
                    enabled = !busy,
                    modifier = Modifier.weight(1f)
                ) { Text("↑") }

                OutlinedButton(
                    onClick = { runCommand("input keyevent 20") },
                    enabled = !busy,
                    modifier = Modifier.weight(1f)
                ) { Text("↓") }

                OutlinedButton(
                    onClick = { runCommand("input keyevent 21") },
                    enabled = !busy,
                    modifier = Modifier.weight(1f)
                ) { Text("←") }

                OutlinedButton(
                    onClick = { runCommand("input keyevent 22") },
                    enabled = !busy,
                    modifier = Modifier.weight(1f)
                ) { Text("→") }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { runCommand("input keyevent 24") },
                    enabled = !busy,
                    modifier = Modifier.weight(1f)
                ) { Text("Vol +") }

                OutlinedButton(
                    onClick = { runCommand("input keyevent 25") },
                    enabled = !busy,
                    modifier = Modifier.weight(1f)
                ) { Text("Vol −") }
            }

            HorizontalDivider()

            Text("Apps", style = MaterialTheme.typography.titleLarge)

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        runCommand("monkey -p com.google.android.youtube.tv 1")
                    },
                    enabled = !busy,
                    modifier = Modifier.weight(1f)
                ) { Text("YouTube") }

                Button(
                    onClick = {
                        runCommand("monkey -p com.stremio.one 1")
                    },
                    enabled = !busy,
                    modifier = Modifier.weight(1f)
                ) { Text("Stremio") }
            }

            OutlinedButton(
                onClick = { pendingRestart = true },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Restart TV…")
            }

            HorizontalDivider()

            Text("Diagnostic Report", style = MaterialTheme.typography.titleMedium)

            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = MaterialTheme.shapes.medium
            ) {
                Text(
                    output,
                    Modifier.fillMaxWidth().padding(12.dp),
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Text(
                "Privacy: The ADB key stays in private app storage. " +
                "Pairing codes are not saved. Commands run only when requested.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    if (pendingRestart) {
        AlertDialog(
            onDismissRequest = { pendingRestart = false },
            title = { Text("Restart the TV?") },
            text = {
                Text("This will reboot the TV immediately. Continue only if you are sure.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingRestart = false
                        runCommand("reboot")
                    }
                ) {
                    Text("Restart")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestart = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
