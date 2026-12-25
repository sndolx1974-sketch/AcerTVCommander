package com.smarttvpilot.tv

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.LocationManager
import android.graphics.BitmapFactory
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.app.role.RoleManager
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.res.painterResource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject

private data class TvApp(
    val label: String,
    val packageName: String,
    val icon: Drawable
)

private data class WeatherSnapshot(val place: String, val temperature: Int, val icon: String)

private fun loadWeather(context: Context): WeatherSnapshot? {
    if (context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) return null
    return try {
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val location = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
            .asSequence()
            .mapNotNull { provider -> try { manager.getLastKnownLocation(provider) } catch (_: Exception) { null } }
            .maxByOrNull { it.time } ?: return null
        val place = try {
            @Suppress("DEPRECATION")
            Geocoder(context, Locale.getDefault()).getFromLocation(location.latitude, location.longitude, 1)
                ?.firstOrNull()?.locality
        } catch (_: Exception) { null } ?: "Local weather"
        val url = URL("https://api.open-meteo.com/v1/forecast?latitude=${location.latitude}&longitude=${location.longitude}&current=temperature_2m,weather_code&timezone=auto")
        val connection = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 5000
            readTimeout = 5000
            requestMethod = "GET"
        }
        val json = try { JSONObject(connection.inputStream.bufferedReader().use { it.readText() }) } finally { connection.disconnect() }
        val current = json.getJSONObject("current")
        val code = current.getInt("weather_code")
        val icon = when (code) {
            0 -> "☀️"
            1, 2 -> "🌤️"
            3 -> "☁️"
            45, 48 -> "🌫️"
            in 51..67 -> "🌧️"
            in 71..77 -> "❄️"
            in 80..82 -> "🌦️"
            in 85..86 -> "🌨️"
            in 95..99 -> "⛈️"
            else -> "🌡️"
        }
        WeatherSnapshot(place, current.getDouble("temperature_2m").toInt(), icon)
    } catch (_: Exception) { null }
}

private val ink = Color(0xFF0B1420)
private val panel = Color(0xE61A2A3A)
private val muted = Color(0xFFB8C6D1)
private val mint = Color(0xFF55C2A3)

class TvHomeActivity : ComponentActivity() {
    private val wallpaperPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            try {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                getSharedPreferences("smarttvpilot_launcher", MODE_PRIVATE).edit().putString("wallpaper_uri", uri.toString()).apply()
                recreate()
            } catch (_: Exception) {
                // Keep the current background if the provider does not grant a persistent URI.
            }
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 76 && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            recreate()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                val apps = remember { loadTvApps() }
                val weather by produceState<WeatherSnapshot?>(initialValue = null) {
                    value = withContext(Dispatchers.IO) { loadWeather(this@TvHomeActivity) }
                }
                val prefs = getSharedPreferences("smarttvpilot_launcher", MODE_PRIVATE)
                val savedVisible = prefs.getStringSet("visible_packages", null)
                var visiblePackages by remember {
                    mutableStateOf(savedVisible?.toSet() ?: apps.map { it.packageName }.toSet())
                }
                var favorites by remember {
                    mutableStateOf(prefs.getStringSet("favorite_packages", emptySet())?.toSet() ?: emptySet())
                }
                var showFavoritesOnly by remember { mutableStateOf(false) }
                var selectedWallpaper by remember { mutableStateOf(prefs.getString("selected_wallpaper", "alpine_sunset") ?: "alpine_sunset") }
                var showManageApps by remember { mutableStateOf(false) }
                var showSettings by remember { mutableStateOf(false) }
                var tileSize by remember { mutableStateOf(prefs.getString("tile_size", "Medium") ?: "Medium") }
                val wallpaperUri = remember { prefs.getString("wallpaper_uri", null) }
                // Decode gallery wallpapers off the UI thread and downsample them for low-RAM TVs.
                val wallpaper by produceState<androidx.compose.ui.graphics.ImageBitmap?>(
                    initialValue = null,
                    key1 = wallpaperUri
                ) {
                    value = withContext(Dispatchers.IO) {
                        try {
                            wallpaperUri?.let { savedUri ->
                                val uri = Uri.parse(savedUri)
                                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                                contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                                val maxDimension = 1920
                                var sampleSize = 1
                                while (bounds.outWidth / sampleSize > maxDimension || bounds.outHeight / sampleSize > maxDimension) {
                                    sampleSize *= 2
                                }
                                val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                                contentResolver.openInputStream(uri)?.use {
                                    BitmapFactory.decodeStream(it, null, options)?.asImageBitmap()
                                }
                            }
                        } catch (_: Exception) {
                            null
                        }
                    }
                }

                SmartTvHome(
                    apps = apps.filter { it.packageName in visiblePackages }
                        .filter { !showFavoritesOnly || it.packageName in favorites },
                    allApps = apps,
                    visiblePackages = visiblePackages,
                    favorites = favorites,
                    showFavoritesOnly = showFavoritesOnly,
                    selectedWallpaper = selectedWallpaper,
                    tileSize = tileSize,
                    wallpaper = wallpaper,
                    weather = weather,
                    onWeatherClick = {
                        if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                            requestPermissions(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION), 76)
                        } else {
                            recreate()
                        }
                    },
                    showManageApps = showManageApps,
                    showSettings = showSettings,
                    onManageApps = { showManageApps = true },
                    onSettings = { showSettings = true },
                    onDismissManageApps = { showManageApps = false },
                    onDismissSettings = { showSettings = false },
                    onToggleFavorite = { packageName ->
                        favorites = if (packageName in favorites) favorites - packageName else favorites + packageName
                        prefs.edit().putStringSet("favorite_packages", favorites).apply()
                    },
                    onToggleApp = { packageName, visible ->
                        val updated = if (visible) visiblePackages + packageName else visiblePackages - packageName
                        visiblePackages = updated
                        prefs.edit().putStringSet("visible_packages", updated).apply()
                    },
                    onFavoritesFilter = { showFavoritesOnly = it },
                    onTileSize = {
                        tileSize = it
                        prefs.edit().putString("tile_size", it).apply()
                    },
                    onSelectedWallpaper = {
                        selectedWallpaper = it
                        prefs.edit().putString("selected_wallpaper", it).apply()
                        prefs.edit().remove("wallpaper_uri").apply()
                    },
                    onChooseWallpaper = { wallpaperPicker.launch(arrayOf("image/*")) },
                    onRemoveWallpaper = {
                        prefs.edit().remove("wallpaper_uri").apply()
                        recreate()
                    },
                    onChooseDefault = {
                        // Use Android's explicit HOME-role confirmation where supported.
                        // Never assign the role silently or disable another launcher.
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            val roleManager = getSystemService(RoleManager::class.java)
                            if (roleManager?.isRoleAvailable(RoleManager.ROLE_HOME) == true &&
                                !roleManager.isRoleHeld(RoleManager.ROLE_HOME)) {
                                startActivity(roleManager.createRequestRoleIntent(RoleManager.ROLE_HOME))
                            } else {
                                startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
                            }
                        } else {
                            startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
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
                TvApp(info.loadLabel(packageManager)?.toString() ?: packageName, packageName, info.loadIcon(packageManager))
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase(Locale.ROOT) }
    }
}

@Composable
private fun SmartTvHome(
    apps: List<TvApp>,
    allApps: List<TvApp>,
    visiblePackages: Set<String>,
    favorites: Set<String>,
    showFavoritesOnly: Boolean,
    selectedWallpaper: String,
    tileSize: String,
    wallpaper: androidx.compose.ui.graphics.ImageBitmap?,
    weather: WeatherSnapshot?,
    onWeatherClick: () -> Unit,
    showManageApps: Boolean,
    showSettings: Boolean,
    onManageApps: () -> Unit,
    onSettings: () -> Unit,
    onDismissManageApps: () -> Unit,
    onDismissSettings: () -> Unit,
    onToggleFavorite: (String) -> Unit,
    onToggleApp: (String, Boolean) -> Unit,
    onFavoritesFilter: (Boolean) -> Unit,
    onTileSize: (String) -> Unit,
    onSelectedWallpaper: (String) -> Unit,
    onChooseWallpaper: () -> Unit,
    onRemoveWallpaper: () -> Unit,
    onChooseDefault: () -> Unit,
    onLaunch: (String) -> Unit
) {
    val scenicWallpaper = when (selectedWallpaper) {
        "misty_hills" -> R.drawable.wallpaper_misty_hills
        else -> R.drawable.wallpaper_alpine_sunset
    }
    Box(Modifier.fillMaxSize().background(ink)) {
        if (wallpaper != null) {
            Image(bitmap = wallpaper, contentDescription = "Custom launcher wallpaper", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Image(painter = painterResource(scenicWallpaper), contentDescription = "${selectedWallpaper} scenic wallpaper", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        Box(Modifier.fillMaxSize().background(Color(0x99091420)))
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        if (weather != null) "${weather.icon}  ${weather.temperature}°  •  ${weather.place}" else "Tap to enable local weather",
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable(onClick = onWeatherClick)
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(Date()), color = muted, fontSize = 14.sp)
                    Text(SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date()), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = { onFavoritesFilter(false) }, colors = ButtonDefaults.buttonColors(containerColor = if (!showFavoritesOnly) mint else panel, contentColor = Color.White)) { Text("All apps") }
                OutlinedButton(onClick = { onFavoritesFilter(true) }) { Text("★ Favourites", color = Color.White) }
                Spacer(Modifier.weight(1f))
                OutlinedButton(onClick = onManageApps) { Text("Manage apps", color = Color.White) }
                OutlinedButton(onClick = onSettings) { Text("Personalise", color = Color.White) }
            }
            if (apps.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(if (showFavoritesOnly) "No favourites yet. Use the ★ button on an app tile." else "No visible apps. Open Manage apps to add some.", color = Color.White, fontSize = 19.sp)
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = when (tileSize) { "Small" -> 124.dp; "Large" -> 205.dp; else -> 160.dp }),
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentPadding = PaddingValues(bottom = 24.dp, top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(apps, key = { it.packageName }) { app ->
                        TvAppTile(
                            app = app,
                            isFavorite = app.packageName in favorites,
                            tileSize = tileSize,
                            onFavorite = { onToggleFavorite(app.packageName) },
                            onClick = { onLaunch(app.packageName) }
                        )
                    }
                }
            }
            Text("Tip: use your TV remote to move between tiles. Select an app to open it.", color = muted, fontSize = 12.sp)
        }
    }

    if (showManageApps) {
        AlertDialog(
            onDismissRequest = onDismissManageApps,
            title = { Text("Manage home-screen apps") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Show or hide apps here. Hiding a tile never uninstalls the app.")
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        modifier = Modifier.fillMaxWidth().height(320.dp).padding(top = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(allApps, key = { it.packageName }) { app ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = app.packageName in visiblePackages, onCheckedChange = { onToggleApp(app.packageName, it) })
                                Text(app.label, fontSize = 13.sp)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = onDismissManageApps) { Text("Done") } }
        )
    }

    if (showSettings) {
        AlertDialog(
            onDismissRequest = onDismissSettings,
            title = { Text("Personalise Stimulus") },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 430.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Default TV launcher", fontWeight = FontWeight.Bold)
                    Text("Make Stimulus the Home screen that opens when you press the Home button. Android will ask you to confirm the default launcher.")
                    Button(onClick = onChooseDefault, modifier = Modifier.fillMaxWidth()) { Text("Set Stimulus as default") }
                    Text("You can change this later in Android TV Settings > Apps > Default apps > Home app. Menu names vary by TV.", color = Color.Gray, fontSize = 12.sp)
                    Text("Choose a scenic background", fontWeight = FontWeight.Bold)
                    val wallpaperChoices = listOf(
                        Triple("alpine_sunset", "Alpine sunset", R.drawable.wallpaper_alpine_sunset),
                        Triple("misty_hills", "Misty green hills", R.drawable.wallpaper_misty_hills)
                    )
                    wallpaperChoices.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            pair.forEach { choice ->
                                Surface(
                                    onClick = { onSelectedWallpaper(choice.first) },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selectedWallpaper == choice.first) Color(0xFF245D70) else Color(0xFF243343),
                                    border = if (selectedWallpaper == choice.first) BorderStroke(3.dp, mint) else BorderStroke(1.dp, muted)
                                ) {
                                    Column(modifier = Modifier.padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                        Image(painter = painterResource(choice.third), contentDescription = choice.second, modifier = Modifier.fillMaxWidth().height(72.dp), contentScale = ContentScale.Crop)
                                        Text((if (selectedWallpaper == choice.first) "✓ " else "") + choice.second, color = Color.White, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                    Text("Tile size", fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Small", "Medium", "Large").forEach { option ->
                            if (tileSize == option) Button(onClick = { onTileSize(option) }) { Text(option) }
                            else OutlinedButton(onClick = { onTileSize(option) }) { Text(option) }
                        }
                    }
                    Text("Optional: use a photo from your device", fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onChooseWallpaper) { Text("Choose image") }
                        TextButton(onClick = onRemoveWallpaper) { Text("Use scenic background") }
                    }
                    Text("Your selected scenic background is saved and restored after restart.", color = Color.Gray, fontSize = 12.sp)
                }
            },
            confirmButton = { TextButton(onClick = onDismissSettings) { Text("Done") } }
        )
    }
}

@Composable
private fun TvAppTile(
    app: TvApp,
    isFavorite: Boolean,
    tileSize: String,
    onFavorite: () -> Unit,
    onClick: () -> Unit
) {
    var focused by remember(app.packageName) { mutableStateOf(false) }
    val iconBitmap = remember(app.packageName) { app.icon.toBitmap(width = 96, height = 96).asImageBitmap() }
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.hasFocus },
        shape = RoundedCornerShape(if (tileSize == "Small") 12.dp else 18.dp),
        color = if (focused) Color(0xFF31536A) else panel,
        contentColor = Color.White,
        border = if (focused) BorderStroke(3.dp, mint) else BorderStroke(1.dp, Color(0x334C6578)),
        tonalElevation = if (focused) 7.dp else 1.dp
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = if (tileSize == "Small") 12.dp else 17.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onFavorite, contentPadding = PaddingValues(0.dp)) {
                    Text(if (isFavorite) "★" else "☆", color = if (isFavorite) Color(0xFFFFD166) else muted, fontSize = 20.sp)
                }
            }
            Image(bitmap = iconBitmap, contentDescription = "${app.label} app icon", modifier = Modifier.size(if (tileSize == "Small") 42.dp else 56.dp))
            Text(app.label, fontSize = if (tileSize == "Small") 14.sp else 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}
