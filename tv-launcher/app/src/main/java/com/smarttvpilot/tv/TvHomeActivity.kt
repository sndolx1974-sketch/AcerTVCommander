package com.smarttvpilot.tv

import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap

private data class TvApp(
    val label: String,
    val packageName: String,
    val icon: Drawable
)

class TvHomeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                val apps = remember { loadTvApps() }
                val prefs = getSharedPreferences("smarttvpilot_launcher", MODE_PRIVATE)
                val savedVisible = prefs.getStringSet("visible_packages", null)
                var visiblePackages by remember {
                    mutableStateOf(savedVisible?.toSet() ?: apps.map { it.packageName }.toSet())
                }
                var showManageApps by remember { mutableStateOf(false) }

                SmartTvHome(
                    apps = apps.filter { it.packageName in visiblePackages },
                    allApps = apps,
                    visiblePackages = visiblePackages,
                    showManageApps = showManageApps,
                    onManageApps = { showManageApps = true },
                    onDismissManageApps = { showManageApps = false },
                    onToggleApp = { packageName, visible ->
                        val updated = if (visible) visiblePackages + packageName else visiblePackages - packageName
                        visiblePackages = updated
                        prefs.edit().putStringSet("visible_packages", updated).apply()
                    },
                    onChooseDefault = {
                        try {
                            startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
                        } catch (_: Exception) {
                            startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))
                        }
                    },
                    onLaunch = { packageName ->
                        val launch = packageManager.getLeanbackLaunchIntentForPackage(packageName)
                            ?: packageManager.getLaunchIntentForPackage(packageName)
                        if (launch != null) startActivity(launch)
                    }
                )
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun loadTvApps(): List<TvApp> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
        return packageManager.queryIntentActivities(intent, PackageManager.MATCH_ALL)
            .mapNotNull { info ->
                val packageName = info.activityInfo?.packageName ?: return@mapNotNull null
                TvApp(
                    label = info.loadLabel(packageManager)?.toString() ?: packageName,
                    packageName = packageName,
                    icon = info.loadIcon(packageManager)
                )
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }
}

@Composable
private fun SmartTvHome(
    apps: List<TvApp>,
    allApps: List<TvApp>,
    visiblePackages: Set<String>,
    showManageApps: Boolean,
    onManageApps: () -> Unit,
    onDismissManageApps: () -> Unit,
    onToggleApp: (String, Boolean) -> Unit,
    onChooseDefault: () -> Unit,
    onLaunch: (String) -> Unit
) {
    Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF101820)) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 30.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("SmartTVPilot", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    Text("Your TV. Your apps. No clutter.", color = Color(0xFFB8C6D1), fontSize = 16.sp)
                }
                Button(onClick = onManageApps) { Text("Manage apps") }
                Spacer(Modifier.width(10.dp))
                Button(onClick = onChooseDefault) { Text("Set as default HOME") }
            }
            if (apps.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No apps on your home screen. Choose Manage apps to add some.", color = Color.White, fontSize = 20.sp)
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 150.dp),
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentPadding = PaddingValues(bottom = 28.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    items(apps, key = { it.packageName }) { app ->
                        TvAppTile(app = app, onClick = { onLaunch(app.packageName) })
                    }
                }
            }
        }
    }

    if (showManageApps) {
        AlertDialog(
            onDismissRequest = onDismissManageApps,
            title = { Text("Manage home-screen apps") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Select the apps you want on your SmartTVPilot home screen. This only hides or shows tiles; it never uninstalls apps.")
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        modifier = Modifier.fillMaxWidth().height(320.dp).padding(top = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(allApps, key = { it.packageName }) { app ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = app.packageName in visiblePackages,
                                    onCheckedChange = { checked -> onToggleApp(app.packageName, checked) }
                                )
                                Text(app.label, color = Color.White, fontSize = 13.sp)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = onDismissManageApps) { Text("Done") } }
        )
    }
}

@Composable
private fun TvAppTile(app: TvApp, onClick: () -> Unit) {
    var focused by remember(app.packageName) { mutableStateOf(false) }
    val iconBitmap = remember(app.packageName) {
        app.icon.toBitmap(width = 96, height = 96).asImageBitmap()
    }

    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }.focusable(),
        shape = RoundedCornerShape(14.dp),
        color = if (focused) Color(0xFF31536A) else Color(0xFF243442),
        contentColor = Color.White,
        border = if (focused) BorderStroke(3.dp, Color(0xFF55C2A3)) else null,
        tonalElevation = if (focused) 6.dp else 2.dp
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Image(
                bitmap = iconBitmap,
                contentDescription = "${app.label} app icon",
                modifier = Modifier.size(56.dp)
            )
            Text(app.label, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
