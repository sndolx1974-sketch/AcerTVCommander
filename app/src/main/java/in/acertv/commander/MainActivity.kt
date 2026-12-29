package `in`.acertv.commander

import android.os.Bundle
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.painterResource
import io.github.rhythmcache.adb.AdbClient
import io.github.rhythmcache.adb.ShellChunk
import io.github.rhythmcache.adb.FileKeyProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.collect
import java.io.File

private val Teal = Color(0xFF35D8D0)
private val Bg = Color(0xFF061426)
private val Panel = Color(0xFF102A43)
private data class TvApp(val name:String,val pkg:String)
private data class TvLauncher(val name:String,val pkg:String,val isDefault:Boolean,val apkKb:Long?)
private fun appDisplayName(pkg:String):String {
 val known=mapOf("com.google.android.youtube.tv" to "YouTube","com.netflix.ninja" to "Netflix","com.amazon.amazonvideo.livingroom" to "Prime Video","com.disney.disneyplus" to "Disney+","in.startv.hotstar" to "JioHotstar","com.spotify.tv.android" to "Spotify","org.xbmc.kodi" to "Kodi","org.videolan.vlc" to "VLC","dev.plume" to "Plume Launcher","com.spocky.projengmenu" to "Projectivy Launcher","com.google.android.apps.tv.launcherx" to "Google TV","com.google.android.tvlauncher" to "Android TV Home","com.android.vending" to "Google Play Store")
 return known[pkg] ?: pkg.substringAfterLast('.').replace('_',' ').replaceFirstChar { if(it.isLowerCase()) it.titlecase() else it.toString() }
}

class MainActivity : ComponentActivity() {
 override fun onCreate(savedInstanceState:Bundle?) {
  super.onCreate(savedInstanceState)
  val p=getSharedPreferences("tv",MODE_PRIVATE)
  setContent {
   MaterialTheme(colorScheme=darkColorScheme(primary=Teal,background=Bg,surface=Panel,onSurface=Color(0xFFEAF5FF),onBackground=Color.White)) {
    Dashboard(
     initialHost=p.getString("host","")?:"",
     initialPort=if(p.contains("legacyTcp")) (p.getString("connectPort","")?:"") else "5555",
     initialPairPort=p.getString("pairPort","")?:"",
     initialLegacyTcp=p.getBoolean("legacyTcp",true),
     initialRecentPackages=p.getString("recentPackages","")?:"",
     initialCommandHistory=p.getString("commandHistory","")?:"",
     save={h,pp,cp->p.edit().putString("host",h).putString("pairPort",pp).putString("connectPort",cp).apply()},
     saveMode={legacy->p.edit().putBoolean("legacyTcp",legacy).apply()},
     saveRecent={packages->p.edit().putString("recentPackages",packages.joinToString("|")).apply()},
     saveCommandHistory={commands->p.edit().putString("commandHistory",commands.joinToString("\n")).apply()},
     keyFile=File(filesDir,"acer-tv-adbkey")
    )
   }
  }
 }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun Dashboard(initialHost:String,initialPort:String,initialPairPort:String,initialLegacyTcp:Boolean,initialRecentPackages:String,initialCommandHistory:String,save:(String,String,String)->Unit,saveMode:(Boolean)->Unit,saveRecent:(List<String>)->Unit,saveCommandHistory:(List<String>)->Unit,keyFile:File) {
 var host by remember{mutableStateOf(initialHost)}
 var port by remember{mutableStateOf(initialPort)}
 var pairPort by remember{mutableStateOf(initialPairPort)}
 var pin by remember{mutableStateOf("")}
 var expanded by remember{mutableStateOf(false)}
 var settings by remember{mutableStateOf(false)}
 var pairingGuide by remember{mutableStateOf(false)}
 var paired by remember{mutableStateOf(false)}
 var legacyTcp by remember{mutableStateOf(initialLegacyTcp)}
 var manualConnection by remember{mutableStateOf(false)}
 var pairingServiceFound by remember{mutableStateOf(false)}
 var pairingDiscoveryStatus by remember{mutableStateOf("Looking for the TV pairing screen on this Wi-Fi…")}
 var connected by remember{mutableStateOf(false)}
 var busy by remember{mutableStateOf(false)}
 var status by remember{mutableStateOf("Not connected")}
 var output by remember{mutableStateOf("Your TV results will appear here.")}
 var healthSummary by remember{mutableStateOf("Waiting for TV connection…")}
 val scrollState= rememberScrollState()
 var resultsExpanded by remember { mutableStateOf(false) }
 var shellCommand by remember { mutableStateOf("") }
 var restartConfirm by remember{mutableStateOf(false)}
 var customConfirm by remember{mutableStateOf(false)}
 var customCommand by remember{mutableStateOf("")}
 var helpDialog by remember{mutableStateOf("")}
 var ramDialog by remember{mutableStateOf(false)}
 var ramLoading by remember{mutableStateOf(false)}
 var ramTotalKb by remember{mutableStateOf(0L)}
 var ramAvailableKb by remember{mutableStateOf(0L)}
 var ramSwapTotalKb by remember{mutableStateOf(0L)}
 var ramSwapFreeKb by remember{mutableStateOf(0L)}
 var ramUpdatedAt by remember{mutableStateOf("Not yet measured")}
 var ramLastError by remember{mutableStateOf("")}
 var ramAssessment by remember{mutableStateOf("Not checked")}
 var tvDiagnostics by remember{mutableStateOf<TvDiagnostics?>(null)}
 var tvRecommendation by remember{mutableStateOf<TvRecommendation?>(null)}
 var guidancePassages by remember{mutableStateOf(listOf<String>())}
 var assessmentLoading by remember{mutableStateOf(false)}
 var recommendationExpanded by remember{mutableStateOf(false)}
 var foregroundPackage by remember{mutableStateOf("")}
 var forceStopApps by remember{mutableStateOf(listOf<String>())}
 var selectedForceStop by remember{mutableStateOf("")}
 var loadingApps by remember{mutableStateOf(false)}
 var appsScreen by remember{mutableStateOf(false)}
 var remoteScreen by remember{mutableStateOf(false)}
 var storageScreen by remember{mutableStateOf(false)}
 var healthScreen by remember{mutableStateOf(false)}
 var helpScreen by remember{mutableStateOf(false)}
 var adbScreen by remember{mutableStateOf(false)}
 var commandHistory by remember { mutableStateOf(initialCommandHistory.split("\n").filter { it.isNotBlank() }.distinct().take(20)) }
 var storageLoading by remember{mutableStateOf(false)}
 var storageTotalKb by remember{mutableStateOf(0L)}
 var storageUsedKb by remember{mutableStateOf(0L)}
 var storageAvailableKb by remember{mutableStateOf(0L)}
 var storageError by remember{mutableStateOf("")}
 var tvApps by remember{mutableStateOf(listOf<TvApp>())}
 var launcherLoading by remember{mutableStateOf(false)}
 var launcherError by remember{mutableStateOf("")}
 var launcherInstallBusy by remember{mutableStateOf(false)}
 var launcherInstallProgress by remember{mutableStateOf(0f)}
 var launcherInstallStatus by remember{mutableStateOf("Not checked on this TV")}
 var launcherInstalledVersion by remember{mutableStateOf("")}
 var launcherInstallError by remember{mutableStateOf("")}
 var launcherInstallConfirm by remember{mutableStateOf(false)}
 var tvLaunchers by remember{mutableStateOf(listOf<TvLauncher>())}
 var defaultLauncherPackage by remember{mutableStateOf("")}
 var tvSystemApps by remember{mutableStateOf(listOf<TvApp>())}
  var disabledSystemPackages by remember{mutableStateOf(setOf<String>())}
 var systemAppsError by remember{mutableStateOf("")}
 var recentPackages by remember { mutableStateOf(initialRecentPackages.split("|").filter { it.isNotBlank() }.distinct().take(12)) }
 var thirdPartyPackages by remember{mutableStateOf(setOf<String>())}
 var appsSearch by remember{mutableStateOf("")}
 var appsError by remember{mutableStateOf("")}
 var appsSourceNote by remember{mutableStateOf("App list has not been loaded yet.")}
 var appDetailTarget by remember{mutableStateOf<TvApp?>(null)}
 var forceStopTarget by remember{mutableStateOf<TvApp?>(null)}
 var maintenanceRunning by remember{mutableStateOf(false)}
 var maintenanceReport by remember{mutableStateOf("")}
 val appContext=androidx.compose.ui.platform.LocalContext.current
 val key= remember(keyFile){FileKeyProvider(keyFile)}
 val scope= rememberCoroutineScope()
 val clip= androidx.compose.ui.platform.LocalClipboardManager.current

 fun runSafeMaintenance(showOutput:Boolean=true) {
  if(maintenanceRunning || busy) return
  val n=port.toIntOrNull()
  if(host.isBlank() || n==null) {
   output="Connect or pair your TV before running maintenance."
   settings=true
   return
  }
  if(showOutput) {
   adbScreen=true; helpScreen=false; appsScreen=false; remoteScreen=false; storageScreen=false; healthScreen=false; settings=false
  }
  maintenanceRunning=true
  status="Running live safe-maintenance checks…"
  output="Connecting to TV…\nPreparing read-only inventory and reversible checks…"
  maintenanceReport=""
  scope.launch {
   try {
    val report=TvOptimisationEngine.runSafeMaintenance(
     appContext.getSharedPreferences("tv_optimisation",Context.MODE_PRIVATE)
    ) { command ->
     val buffer=StringBuilder()
     val result=withContext(Dispatchers.IO) {
      (if(legacyTcp) AdbClient.connectTcp(host.trim(),n,key) else AdbClient.connectTls(host.trim(),n,key)).use { client ->
       var exitCode=0
       client.shellFlow(command).collect { chunk ->
        when(chunk) {
         is ShellChunk.Stdout -> buffer.append(chunk.text)
         is ShellChunk.Stderr -> buffer.append(chunk.text)
         is ShellChunk.Exit -> exitCode=chunk.code
        }
        withContext(Dispatchers.Main) {
         output="Running maintenance command…\n\n"+buffer.toString()
        }
       }
       exitCode to buffer.toString()
      }
     }
     TvOptimisationEngine.ShellResult(result.first==0,result.second,if(result.first==0) "" else "Command exited with code ${result.first}")
    }
    maintenanceReport=report.asPlainText()
    output=maintenanceReport
    connected=true
    status="Safe maintenance checks completed"
   } catch(t:Throwable) {
    maintenanceReport="Maintenance stopped: ${t.message ?: t.javaClass.simpleName}. No package or launcher changes were made."
    output=maintenanceReport
    status="Maintenance incomplete"
   } finally { maintenanceRunning=false }
  }
 }

 fun rememberRecentPackage(pkg:String) {
  if(pkg.isBlank() || !pkg.matches(Regex("[A-Za-z0-9._]+"))) return
  recentPackages=(listOf(pkg)+recentPackages.filterNot { it==pkg }).take(12)
  saveRecent(recentPackages)
 }

 fun run(command:String, scrollToResults:Boolean=true) {
  if(busy)return
  val n=port.toIntOrNull()
  if(host.isBlank()||n==null){output="Add the TV address and connection port in Settings, or pair your TV first.";settings=true;return}
  commandHistory=(listOf(command.trim())+commandHistory.filterNot{it==command.trim()}).take(20)
  saveCommandHistory(commandHistory)
  busy=true;status="Connecting to TV and executing command…";output="Connecting to TV…\nExecuting: $command";save(host.trim(),pairPort.trim(),port.trim())
  scope.launch {
   try {
    val streamed=withContext(Dispatchers.IO) {
     val buffer=StringBuilder()
     var exitCode=0
     (if(legacyTcp) AdbClient.connectTcp(host.trim(),n,key) else AdbClient.connectTls(host.trim(),n,key)).use { client ->
      client.shellFlow(command).collect { chunk ->
       when(chunk) {
        is ShellChunk.Stdout -> buffer.append(chunk.text)
        is ShellChunk.Stderr -> buffer.append(chunk.text)
        is ShellChunk.Exit -> exitCode=chunk.code
       }
       withContext(Dispatchers.Main) { output=buffer.toString() }
      }
     }
     buffer.toString() to exitCode
    }
    val resultText=streamed.first
    val succeeded=streamed.second==0
    output=if(succeeded)resultText.ifBlank{"Command completed successfully."} else "Command failed (${streamed.second})\n$resultText"
    connected=true;status=if(succeeded)"Connected • command completed" else "TV reachable • command returned an error"
    if(succeeded) { healthSummary=output.take(900); if(scrollToResults) scrollState.animateScrollTo(scrollState.maxValue) }
   } catch(t:Throwable){connected=false;status="Connection failed";output=(t.message?:t.javaClass.simpleName)+"\nCheck Wireless debugging and the current connection port."}
   finally{busy=false}
  }
 }
 fun pairTv() {
  val n=pairPort.toIntOrNull()
  if(host.isBlank()||n==null||pin.length!=6){output="Enter TV IP, pairing port and six-digit code.";return}
  busy=true;status="Pairing securely…"
  scope.launch {
   try {val r=withContext(Dispatchers.IO){AdbClient.pairTls(host.trim(),n,pin,key)}
    paired=r.isSuccess;output=if(r.isSuccess)"Pairing saved on this phone. SmartTVPilot will find the separate connection port automatically while Wireless debugging is enabled." else "Pairing failed: ${r.exceptionOrNull()?.message}"
    status=if(r.isSuccess)"Paired • waiting for automatic connection" else "Pairing failed";pin=""
   }catch(t:Throwable){status="Pairing failed";output=t.message?: "Pairing error"}
   finally{busy=false}
  }
 }
 fun setStimulusAsDefault() {
  val n=port.toIntOrNull()
  if(host.isBlank() || n==null) { launcherInstallError="Connect to your TV before changing its default launcher."; return }
  if(launcherLoading || launcherInstallBusy || busy) return
  launcherLoading=true
  launcherInstallError=""
  launcherInstallStatus="Requesting Stimulus as the default HOME launcher…"
  scope.launch {
   try {
    val result=withContext(Dispatchers.IO) {
     (if(legacyTcp) AdbClient.connectTcp(host.trim(),n,key) else AdbClient.connectTls(host.trim(),n,key)).use { client ->
      client.shell("cmd package set-home-activity --user 0 com.smarttvpilot.tv/.MainActivity; echo TVPILOT_HOME_VERIFY; cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME")
     }
    }
    val resolved=result.stdoutText.substringAfter("TVPILOT_HOME_VERIFY","").lineSequence().map{it.trim()}
     .firstOrNull{it.contains("/") && it.contains("com.smarttvpilot.tv")}
    if(result.isSuccess && resolved!=null) {
     defaultLauncherPackage="com.smarttvpilot.tv"
     launcherInstallStatus="Stimulus is the selected default HOME launcher"
     launcherInstallError="Android reports Stimulus as the default. Press the TV remote HOME button to verify the firmware honours this preference."
    } else {
     launcherInstallStatus="TV did not confirm the default launcher change"
     launcherInstallError="The TV did not report Stimulus as the resolved HOME app. Plume has not been disabled or removed. Use the TV's own Settings → Apps → Default apps → Home app if available."
    }
   } catch(t:Throwable) {
    launcherInstallStatus="Could not change the default launcher"
    launcherInstallError=t.message ?: t.javaClass.simpleName
   } finally { launcherLoading=false }
  }
 }

 fun scanLaunchers() {
  val n=port.toIntOrNull()
  if(host.isBlank() || n==null) { launcherError="Connect your TV in Settings before scanning launchers."; return }
  if(launcherLoading || busy) return
  launcherLoading=true; launcherError=""
  scope.launch {
   try {
    val command="echo TVPILOT_HOME_START; cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME 2>/dev/null; echo TVPILOT_HOME_END; echo TVPILOT_LAUNCHERS_START; cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LEANBACK_LAUNCHER 2>/dev/null; cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.HOME 2>/dev/null; echo TVPILOT_LAUNCHERS_END; echo TVPILOT_SIZE_START; for p in \$(cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LEANBACK_LAUNCHER 2>/dev/null | sed 's#/.*##' | sort -u); do echo PKG:\$p; pm path \$p 2>/dev/null | sed 's#^package:##' | while read f; do du -k \"\$f\" 2>/dev/null; done; done; echo TVPILOT_SIZE_END; echo TVPILOT_SMART_START; dumpsys package com.smarttvpilot.tv 2>/dev/null | grep -E 'versionCode=|versionName='; pm path com.smarttvpilot.tv 2>/dev/null; echo TVPILOT_SMART_END"
    val r=withContext(Dispatchers.IO) { (if(legacyTcp) AdbClient.connectTcp(host.trim(),n,key) else AdbClient.connectTls(host.trim(),n,key)).use { it.shell(command) } }
    if(!r.isSuccess) launcherError=r.stderrText.ifBlank { "The TV did not return launcher information." }
    else {
     val raw=r.stdoutText
     val smart=raw.substringAfter("TVPILOT_SMART_START","").substringBefore("TVPILOT_SMART_END")
     val smartCode=Regex("versionCode=(\\d+)").find(smart)?.groupValues?.get(1)?.toIntOrNull()
     val smartName=Regex("versionName=([^\\s]+)").find(smart)?.groupValues?.get(1)
     val smartInstalled=smart.lineSequence().any { it.trim().startsWith("package:") }
     launcherInstalledVersion=if(smartInstalled && smartCode==1) (smartName ?: "version code $smartCode") else ""
     if(!smartInstalled) launcherInstallStatus="Not installed on this TV" else if(smartCode!=1) launcherInstallStatus="Installed version differs • update recommended" else launcherInstallStatus="Installed • $launcherInstalledVersion"
     val home=raw.substringAfter("TVPILOT_HOME_START","").substringBefore("TVPILOT_HOME_END")
     defaultLauncherPackage=Regex("([A-Za-z0-9._]+)/").find(home)?.groupValues?.get(1).orEmpty()
     val launchSection=raw.substringAfter("TVPILOT_LAUNCHERS_START","").substringBefore("TVPILOT_LAUNCHERS_END")
     val sizeSection=raw.substringAfter("TVPILOT_SIZE_START","").substringBefore("TVPILOT_SIZE_END")
     val sizes=mutableMapOf<String,Long>()
     var current=""
     sizeSection.lines().forEach { line ->
      if(line.startsWith("PKG:")) current=line.removePrefix("PKG:").trim()
      else if(current.isNotBlank()) line.trim().split(Regex("\\s+")).firstOrNull()?.toLongOrNull()?.let { sizes[current]=(sizes[current]?:0L)+it }
     }
     val packages=launchSection.lines().mapNotNull { Regex("^([A-Za-z0-9._]+)/").find(it.trim())?.groupValues?.get(1) }.distinct()
     tvLaunchers=packages.map { pkg -> TvLauncher(appDisplayName(pkg),pkg,pkg==defaultLauncherPackage,sizes[pkg]) }.sortedWith(compareByDescending<TvLauncher>{it.isDefault}.thenBy{it.name})
     connected=true; status="Launcher scan complete"
     if(tvLaunchers.isEmpty()) launcherError="No TV launcher activities were returned. Some TV firmware restricts launcher discovery."
    }
   } catch(t:Throwable) { launcherError="Launcher scan failed: ${t.message ?: t.javaClass.simpleName}" }
   finally { launcherLoading=false }
  }
 }


 fun installOrUpdateTvLauncher() {
  val n=port.toIntOrNull()
  if(host.isBlank() || n==null) { launcherInstallError="Connect to your TV before installing SmartTVPilot."; return }
  if(launcherInstallBusy || busy || launcherLoading) return
  launcherInstallBusy=true; launcherInstallError=""; launcherInstallProgress=0f
  launcherInstallStatus="Preparing SmartTVPilot TV launcher…"
  scope.launch {
   try {
    val apk=File(appContext.cacheDir,"smarttvpilot-tv-launcher.apk")
    withContext(Dispatchers.IO) {
     appContext.assets.open("smarttvpilot-tv-launcher.apk").use { input -> apk.outputStream().use { output -> input.copyTo(output) } }
    }
    require(apk.exists() && apk.length()>0L) { "The TV launcher APK is missing from this phone app build." }
    // Missing package is normal on first install; diagnostic commands must not fail the ADB check.
     val versionCommand="(dumpsys package com.smarttvpilot.tv 2>/dev/null | grep -E 'versionCode=|versionName=' || true); (pm path com.smarttvpilot.tv 2>/dev/null || true); true"
    val installedBefore=withContext(Dispatchers.IO) {
     (if(legacyTcp) AdbClient.connectTcp(host.trim(),n,key) else AdbClient.connectTls(host.trim(),n,key)).use { client ->
      val r=client.shell(versionCommand)
      if(!r.isSuccess) throw IllegalStateException(r.stderrText.ifBlank { "Could not communicate with the TV to check the launcher." })
      val raw=r.stdoutText
      val code=Regex("versionCode=(\\d+)").find(raw)?.groupValues?.get(1)?.toIntOrNull()
      val name=Regex("versionName=([^\\s]+)").find(raw)?.groupValues?.get(1).orEmpty()
      val exists=raw.lineSequence().any { it.trim().startsWith("package:") }
      Triple(exists,code,name)
     }
    }
    if(installedBefore.first && installedBefore.second != null && installedBefore.second!! >= 1) {
     launcherInstalledVersion=installedBefore.third.ifBlank { "version code ${installedBefore.second}" }
    }
    launcherInstallStatus=if(installedBefore.first) "Updating existing SmartTVPilot installation…" else "Installing SmartTVPilot on your TV…"
    val result=withContext(Dispatchers.IO) {
     (if(legacyTcp) AdbClient.connectTcp(host.trim(),n,key) else AdbClient.connectTls(host.trim(),n,key)).use { client ->
      var finalStatus="Waiting for TV installer…"
      client.install.install(apk).collect { progress ->
       launcherInstallProgress=progress.percentage.coerceIn(0f,100f)
       finalStatus=progress.statusText
       launcherInstallStatus=progress.statusText.ifBlank { "Installing… ${progress.percentage.toInt()}%" }
      }
      finalStatus
     }
    }
    val verified=withContext(Dispatchers.IO) {
     (if(legacyTcp) AdbClient.connectTcp(host.trim(),n,key) else AdbClient.connectTls(host.trim(),n,key)).use { it.shell(versionCommand) }
    }
    val installedCode=Regex("versionCode=(\\d+)").find(verified.stdoutText)?.groupValues?.get(1)?.toIntOrNull()
    val installedName=Regex("versionName=([^\\s]+)").find(verified.stdoutText)?.groupValues?.get(1)?.trim()
    val hasPath=verified.stdoutText.lineSequence().any { it.trim().startsWith("package:") }
    if(!verified.isSuccess || !hasPath || installedCode != 1) throw IllegalStateException("Installer returned $result, but the TV did not report the expected installed package/version. Re-scan and retry.")
    launcherInstalledVersion=installedName ?: "0.1.0 (code $installedCode)"
    launcherInstallProgress=100f
    launcherInstallStatus="Installed and verified • SmartTVPilot ${launcherInstalledVersion}"
    connected=true
    // Ask Android to make Stimulus the preferred HOME activity. This changes only
    // the HOME resolver preference; it does not disable or uninstall Plume.
    val homeResult=withContext(Dispatchers.IO) {
     (if(legacyTcp) AdbClient.connectTcp(host.trim(),n,key) else AdbClient.connectTls(host.trim(),n,key)).use { client ->
      client.shell("cmd package set-home-activity --user 0 com.smarttvpilot.tv/.MainActivity; echo TVPILOT_HOME_VERIFY; cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME")
     }
    }
    val resolvedHome=homeResult.stdoutText.substringAfter("TVPILOT_HOME_VERIFY","").lineSequence()
     .map{it.trim()}.firstOrNull{it.contains("/") && it.contains("com.smarttvpilot.tv")}
    if(homeResult.isSuccess && resolvedHome!=null) {
     launcherInstallStatus="Stimulus installed and set as default HOME • ${launcherInstalledVersion}"
     launcherInstallError=""
    } else {
     launcherInstallStatus="Stimulus installed • default HOME not changed"
     launcherInstallError="Android did not confirm Stimulus as the default HOME app. Plume remains unchanged. Open TV Settings → Apps → Default apps → Home app and select Stimulus, if your TV exposes that option. Some TV remotes have a dedicated Plume key that may always open Plume."
    }
    scanLaunchers()
   } catch(t:Throwable) {
    launcherInstallError="Installation was not verified: ${t.message ?: t.javaClass.simpleName}. Your current HOME launcher was not changed."
    launcherInstallStatus="Install incomplete"
   } finally { launcherInstallBusy=false }
  }
 }

 fun loadTvApps() {
  val n=port.toIntOrNull()
  if(host.isBlank() || n==null) { appsError="TV connection details are unavailable. Connect or pair your TV in Settings, then return here."; return }
  if(loadingApps || busy) return
  loadingApps=true
  appsError=""
  scope.launch {
   try {
    val command="dumpsys activity activities | grep -E 'mResumedActivity|topResumedActivity' | tail -1; echo TVPILOT_APPS_START; cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LEANBACK_LAUNCHER 2>/dev/null; cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER 2>/dev/null; echo TVPILOT_APPS_END; echo TVPILOT_USER_PACKAGES; pm list packages -3; echo TVPILOT_SYSTEM_PACKAGES; pm list packages -s; echo TVPILOT_DISABLED_PACKAGES; pm list packages -d"
    val r=withContext(Dispatchers.IO) { (if(legacyTcp) AdbClient.connectTcp(host.trim(),n,key) else AdbClient.connectTls(host.trim(),n,key)).use { it.shell(command) } }
    if(!r.isSuccess) {
     appsError="SmartTVPilot could not read the app list: ${r.stderrText.ifBlank { "ADB command failed." }}"
     status="App list failed"
    } else {
     val raw=r.stdoutText
     val foregroundSection=raw.substringBefore("TVPILOT_APPS_START")
     foregroundPackage=Regex("([A-Za-z0-9._]+)/[A-Za-z0-9._$]+").find(foregroundSection)?.groupValues?.get(1).orEmpty()
     val activitySection=raw.substringAfter("TVPILOT_APPS_START","").substringBefore("TVPILOT_APPS_END")
     val launchable=activitySection.lines().mapNotNull { Regex("^([A-Za-z0-9._]+)/").find(it.trim())?.groupValues?.get(1) }
     val userSection=raw.substringAfter("TVPILOT_USER_PACKAGES","")
     val userPackages=userSection.lines().mapNotNull { Regex("^package:([A-Za-z0-9._]+)$").find(it.trim())?.groupValues?.get(1) }.toSet()
     thirdPartyPackages=userPackages
     val systemSection=raw.substringAfter("TVPILOT_SYSTEM_PACKAGES","")
     val systemPackages=systemSection.lineSequence().mapNotNull { Regex("^package:([A-Za-z0-9._]+)$").find(it.trim())?.groupValues?.get(1) }.toSet()
     val disabledSection=raw.substringAfter("TVPILOT_DISABLED_PACKAGES","")
     disabledSystemPackages=disabledSection.lineSequence().mapNotNull { Regex("^package:([A-Za-z0-9._]+)$").find(it.trim())?.groupValues?.get(1) }.toSet()
     tvSystemApps=systemPackages.sorted().map { TvApp(appDisplayName(it),it) }
     systemAppsError=if(tvSystemApps.isEmpty()) "The TV returned no system package entries." else ""
     val packages=launchable.distinct().filter { pkg ->
      val label=appDisplayName(pkg).lowercase()
      pkg in userPackages && pkg !in systemPackages && label !in setOf("audiolink","settings","tvmanager","mt","ota","tvmusic") && pkg.substringAfterLast('.').lowercase() !in setOf("audiolink","settings","tvmanager","mt","ota","tvmusic")
     }
     tvApps=packages.map { TvApp(appDisplayName(it),it) }.sortedBy { it.name.lowercase() }
     recentPackages=recentPackages.filter { it in packages }.distinct().take(12)
     if(foregroundPackage in packages) rememberRecentPackage(foregroundPackage) else saveRecent(recentPackages)
     appsSourceNote="Showing only user-installed apps with a TV launcher activity. System apps, background services and non-launchable packages are hidden."
     connected=true
     status="App list ready"
     output="Loaded ${tvApps.size} Remote apps and ${tvSystemApps.size} system packages for Debloat review. No package is automatically marked safe."
     if(tvApps.isEmpty()) appsError="No launchable apps or user-installed packages were returned by the TV."
    }
   } catch(t:Throwable) {
    appsError="Could not load apps: ${t.message ?: t.javaClass.simpleName}. Check that the TV is connected."
    status="App list failed"
   } finally { loadingApps=false }
  }
 }

 fun runAppCommand(app:TvApp,command:String,successText:String) {
  if(!app.pkg.matches(Regex("[A-Za-z0-9._]+"))) { appsError="Invalid package identifier; no command was sent."; return }
  val n=port.toIntOrNull()
  if(host.isBlank() || n==null) { appsError="Connect your TV in Settings before running an app action."; return }
  if(busy) return
  busy=true
  appsError="$successText…"
  scope.launch {
   try {
    val r=withContext(Dispatchers.IO) { (if(legacyTcp) AdbClient.connectTcp(host.trim(),n,key) else AdbClient.connectTls(host.trim(),n,key)).use { it.shell(command) } }
    if(r.isSuccess) {
     connected=true; status=successText
     if(successText=="Launch") rememberRecentPackage(app.pkg)
     output=r.stdoutText.ifBlank { "$successText command completed." }
     appsError=if(successText=="Launch") "Launch request sent for ${app.name}." else "Force-stop command sent for ${app.name}."
    } else {
     status="App action failed"; output=r.stderrText.ifBlank { r.stdoutText }.ifBlank { "The TV rejected the command." }
     appsError="Could not ${successText.lowercase()} ${app.name}: ${output.take(220)}"
    }
   } catch(t:Throwable) {
    status="App action failed"
    appsError="Could not ${successText.lowercase()} ${app.name}: ${t.message ?: t.javaClass.simpleName}"
   } finally { busy=false }
  }
 }

 suspend fun refreshRam(silent:Boolean) {
  val n=port.toIntOrNull()
  if(host.isBlank() || n==null) { if(!silent) output="Connect or pair your TV before checking memory."; return }
  if(busy || ramLoading) return
  ramLoading=true
  try {
   val r=withContext(Dispatchers.IO) {
    (if(legacyTcp) AdbClient.connectTcp(host.trim(),n,key) else AdbClient.connectTls(host.trim(),n,key)).use {
     it.shell("grep -E '^(MemTotal|MemAvailable|SwapTotal|SwapFree):' /proc/meminfo; dumpsys activity activities | grep -E 'mResumedActivity|topResumedActivity' | tail -1")
    }
   }
   if(r.isSuccess) {
    val txt=r.stdoutText
    ramTotalKb=Regex("MemTotal:\\s+(\\d+)").find(txt)?.groupValues?.get(1)?.toLongOrNull()?:0L
    ramAvailableKb=Regex("MemAvailable:\\s+(\\d+)").find(txt)?.groupValues?.get(1)?.toLongOrNull()?:0L
    ramSwapTotalKb=Regex("SwapTotal:\\s+(\\d+)").find(txt)?.groupValues?.get(1)?.toLongOrNull()?:0L
    ramSwapFreeKb=Regex("SwapFree:\\s+(\\d+)").find(txt)?.groupValues?.get(1)?.toLongOrNull()?:0L
    foregroundPackage=Regex("(?:u0\\s+)?([A-Za-z0-9._]+)/(?:[A-Za-z0-9._$]+)").find(txt)?.groupValues?.get(1).orEmpty()
    rememberRecentPackage(foregroundPackage)
    val pct=if(ramTotalKb>0)ramAvailableKb*100/ramTotalKb else 0
    ramAssessment=when { ramTotalKb==0L -> "Unable to assess"; pct<10 -> "RED • Very low available memory"; pct<25 -> "AMBER • Limited memory headroom"; else -> "GREEN • Memory headroom available" }
    ramUpdatedAt=android.text.format.DateFormat.format("HH:mm:ss",System.currentTimeMillis()).toString()
    ramLastError=""
    if(!silent) { output="RAM: ${ramAvailableKb/1024} MB available of ${ramTotalKb/1024} MB (${pct}%). Swap: ${ramSwapTotalKb/1024} MB total. $ramAssessment"; status="RAM health updated" }
   } else {
    ramLastError=r.stderrText.ifBlank { "TV did not return memory information." }
    if(!silent) { output=ramLastError; status="RAM check failed" }
   }
  } catch(t:Throwable) {
   if(t is java.util.concurrent.CancellationException) throw t
   ramLastError=t.message?:t.javaClass.simpleName
   if(!silent) { output=ramLastError; status="RAM check failed" }
  } finally { ramLoading=false }
 }
  suspend fun refreshStorage() {
  val n=port.toIntOrNull()
  if(host.isBlank() || n==null) { storageError="Connect your TV from the connection panel before checking storage."; return }
  if(storageLoading || busy) return
  storageLoading=true; storageError=""
  try {
   val r=withContext(Dispatchers.IO) {
    (if(legacyTcp) AdbClient.connectTcp(host.trim(),n,key) else AdbClient.connectTls(host.trim(),n,key)).use { it.shell("df -k /data") }
   }
   if(r.isSuccess) {
    val line=r.stdoutText.lineSequence().firstOrNull { it.trim().endsWith("/data") }
    val nums=line?.trim()?.split(Regex("\\s+"))?.mapNotNull { it.toLongOrNull() }.orEmpty()
    if(nums.size>=3) { storageTotalKb=nums[0]; storageUsedKb=nums[1]; storageAvailableKb=nums[2]; storageError="" }
    else storageError="The TV did not return a readable internal-storage result."
   } else storageError=r.stderrText.ifBlank { "The TV could not provide storage information." }
  } catch(t:Throwable) { if(t is java.util.concurrent.CancellationException) throw t; storageError=t.message?:t.javaClass.simpleName }
  finally { storageLoading=false }
 }
suspend fun assessTv() {
  val n=port.toIntOrNull()
  if(host.isBlank() || n==null || !connected) return
  if(assessmentLoading) return
  assessmentLoading=true
  try {
   val command="echo MODEL; getprop ro.product.model; echo ANDROID; getprop ro.build.version.release; echo MEMORY; grep -E '^(MemTotal|MemAvailable):' /proc/meminfo; echo STORAGE; df -k /data; echo APPS; pm list packages -3 | wc -l"
   val r=withContext(Dispatchers.IO) {
    (if(legacyTcp) AdbClient.connectTcp(host.trim(),n,key) else AdbClient.connectTls(host.trim(),n,key)).use { it.shell(command) }
   }
   if(r.isSuccess) {
    val txt=r.stdoutText
    val model=txt.substringAfter("MODEL","").substringBefore("ANDROID").trim().lineSequence().firstOrNull().orEmpty()
    val android=txt.substringAfter("ANDROID","").substringBefore("MEMORY").trim().lineSequence().firstOrNull().orEmpty()
    val total=Regex("(?im)^\\s*MemTotal:\\s*(\\d+)\\s*kB").find(txt)?.groupValues?.get(1)?.toLongOrNull()?:0L
    val available=Regex("(?im)^\\s*MemAvailable:\\s*(\\d+)\\s*kB").find(txt)?.groupValues?.get(1)?.toLongOrNull()?:0L
    val storageOutput=txt.substringAfter("STORAGE","").substringBefore("APPS")
    val storageLine=storageOutput.lineSequence().firstOrNull { it.trim().endsWith("/data") }
    val storageNumbers=storageLine?.trim()?.split(Regex("\\s+"))?.mapNotNull { it.toLongOrNull() }.orEmpty()
    val dataTotal=storageNumbers.getOrNull(0)?:0L
    val dataAvailable=storageNumbers.getOrNull(2)?:0L
    val appCount=txt.substringAfter("APPS","").trim().lineSequence().firstOrNull()?.trim()?.toIntOrNull()?:0
    val diagnostics=TvDiagnostics(model,android,total,available,dataTotal,dataAvailable,appCount)
    tvDiagnostics=diagnostics
    tvRecommendation=TvGuidanceEngine.recommend(diagnostics)
    guidancePassages=TvGuidanceEngine.retrieve(diagnostics)
    healthSummary="TV check completed"
    status="TV check complete"
   } else {
    tvRecommendation=TvRecommendation("TV check could not be completed","The TV did not return all required readings. Reconnect and try again.","A fresh read-only check may provide the missing information.","No changes were made.",50,"Limited",listOf(r.stderrText.ifBlank { "The TV rejected the diagnostic request." }),"scan")
   }
  } catch(t:Throwable) {
   if(t is java.util.concurrent.CancellationException) throw t
   tvRecommendation=TvRecommendation("TV check could not be completed","The connection ended before the scan finished.","Reconnect and try a fresh check.","No changes were made.",50,"Limited",listOf(t.message?:t.javaClass.simpleName),"scan")
  } finally { assessmentLoading=false }
 }
 LaunchedEffect(connected,host,port,legacyTcp) {
  if(connected) {
   refreshRam(true)
   assessTv()
   while(true) { delay(15000); refreshRam(true) }
  }
 }
 LaunchedEffect(appsScreen) { if(appsScreen && tvApps.isEmpty() && !loadingApps) loadTvApps() }
 LaunchedEffect(storageScreen) { if(storageScreen) refreshStorage() }
 LaunchedEffect(healthScreen) { if(healthScreen && connected) { refreshRam(true); assessTv() } }

 val context=androidx.compose.ui.platform.LocalContext.current
 DisposableEffect(context,legacyTcp) {
  val nsd=context.getSystemService(Context.NSD_SERVICE) as NsdManager
  val wifiManager=context.applicationContext.getSystemService(Context.WIFI_SERVICE) as android.net.wifi.WifiManager
  val multicastLock=wifiManager.createMulticastLock("SmartTVPilot-mdns-discovery")
  multicastLock.setReferenceCounted(false)
  try { if(!multicastLock.isHeld) multicastLock.acquire() } catch(_:Throwable) {}
  val resolving=mutableSetOf<String>()
  val attempted=mutableSetOf<String>()
  var discovery: NsdManager.DiscoveryListener? = null
  var pairingDiscovery: NsdManager.DiscoveryListener? = null
  val listener=object:NsdManager.DiscoveryListener {
   override fun onStartDiscoveryFailed(serviceType:String,errorCode:Int) {
    status="Auto-discovery unavailable; check Wi-Fi and use Settings"
   }
   override fun onStopDiscoveryFailed(serviceType:String,errorCode:Int) {}
   override fun onDiscoveryStarted(serviceType:String) {
    if(!connected) status="Searching for your paired TV on this Wi-Fi…"
   }
   override fun onDiscoveryStopped(serviceType:String) {}
   override fun onServiceLost(serviceInfo:NsdServiceInfo) {
    val serviceId=serviceInfo.serviceName
    resolving.remove(serviceId)
    attempted.remove(serviceId)
    if(connected) {
     connected=false
     status="TV left the network; searching for it again…"
    }
   }
   override fun onServiceFound(serviceInfo:NsdServiceInfo) {
    if(legacyTcp && !serviceInfo.serviceType.contains("_adb._tcp",ignoreCase=true)) return
    if(!legacyTcp && !serviceInfo.serviceType.contains("_adb-tls-connect",ignoreCase=true)) return
    val serviceId=serviceInfo.serviceName
    if(serviceId in resolving || serviceId in attempted) return
    resolving.add(serviceId)
    try {
     nsd.resolveService(serviceInfo,object:NsdManager.ResolveListener {
      override fun onResolveFailed(info:NsdServiceInfo,errorCode:Int) {
       resolving.remove(serviceId)
      }
      override fun onServiceResolved(info:NsdServiceInfo) {
       resolving.remove(serviceId)
       val discoveredHost=info.host?.hostAddress ?: return
       val discoveredPort=info.port
       if(discoveredPort !in 1..65535 || connected || busy) return
       attempted.add(serviceId)
       host=discoveredHost
       port=discoveredPort.toString()
       save(discoveredHost,pairPort,discoveredPort.toString())
       scope.launch {
        if(connected || busy) { attempted.remove(serviceId); return@launch }
        busy=true
        status="TV found • connecting securely…"
        try {
         val r=withContext(Dispatchers.IO) {
          (if(legacyTcp) AdbClient.connectTcp(discoveredHost,discoveredPort,key) else AdbClient.connectTls(discoveredHost,discoveredPort,key)).use {
           it.shell("free -h; echo STORAGE; df -h /data; echo DEVICE; getprop ro.product.model")
          }
         }
         if(r.isSuccess) {
          connected=true
          status=if(legacyTcp) "Connected • legacy network ADB" else "Connected • secure wireless ADB"
          healthSummary=r.stdoutText
          output=r.stdoutText
          // Release the connection guard before starting the one-shot post-connect maintenance workflow.
          busy=false
          runSafeMaintenance(false)
         } else {
          connected=false
          status="TV found • pairing may be required"
          output=r.stderrText.ifBlank {"Secure ADB connection was rejected. Pair TVPilot in Wireless debugging settings."}
          scope.launch { delay(5000); attempted.remove(serviceId) }
         }
        } catch(t:Throwable) {
         connected=false
         status="TV found • reconnecting…"
         output=(t.message ?: "Secure ADB connection failed") +
          "\nCheck that Wireless debugging is enabled and this phone is already paired."
         scope.launch { delay(5000); attempted.remove(serviceId) }
        } finally {
         busy=false
        }
       }
      }
     })
    } catch(_:Throwable) {
     resolving.remove(serviceId)
    }
   }
  }
  discovery=listener
  try {
   nsd.discoverServices(if(legacyTcp) "_adb._tcp." else "_adb-tls-connect._tcp.",NsdManager.PROTOCOL_DNS_SD,listener)
  } catch(_:Throwable) {
   status="Auto-discovery unavailable; use manual connection fallback in Settings"
  }

  // Detect the temporary pairing service and fill its address/port.
  // Pairing still requires the code shown by the TV and TV-side authorization.
  val pairResolving=mutableSetOf<String>()
  val pairListener=object:NsdManager.DiscoveryListener {
   override fun onStartDiscoveryFailed(serviceType:String,errorCode:Int) {
    pairingDiscoveryStatus="Pairing discovery unavailable • use manual fallback"
   }
   override fun onStopDiscoveryFailed(serviceType:String,errorCode:Int) {}
   override fun onDiscoveryStarted(serviceType:String) {
    pairingDiscoveryStatus="Searching for the TV pairing screen…"
   }
   override fun onDiscoveryStopped(serviceType:String) {}
   override fun onServiceLost(serviceInfo:NsdServiceInfo) {
    pairingServiceFound=false
    pairingDiscoveryStatus="Pairing screen not currently visible"
   }
   override fun onServiceFound(serviceInfo:NsdServiceInfo) {
    if(!serviceInfo.serviceType.contains("_adb-tls-pairing",ignoreCase=true)) return
    val serviceId=serviceInfo.serviceName
    if(!pairResolving.add(serviceId)) return
    try {
     nsd.resolveService(serviceInfo,object:NsdManager.ResolveListener {
      override fun onResolveFailed(info:NsdServiceInfo,errorCode:Int) {
       pairResolving.remove(serviceId)
      }
      override fun onServiceResolved(info:NsdServiceInfo) {
       pairResolving.remove(serviceId)
       val discoveredHost=info.host?.hostAddress ?: return
       val discoveredPort=info.port
       if(discoveredPort !in 1..65535) return
       host=discoveredHost
       pairPort=discoveredPort.toString()
       pairingServiceFound=true
       pairingDiscoveryStatus="TV pairing screen found • enter the code shown on your TV"
       save(discoveredHost,discoveredPort.toString(),port)
      }
     })
    } catch(_:Throwable) {
     pairResolving.remove(serviceId)
    }
   }
  }
  pairingDiscovery=pairListener
  try {
   if(!legacyTcp) nsd.discoverServices("_adb-tls-pairing._tcp.",NsdManager.PROTOCOL_DNS_SD,pairListener)
  } catch(_:Throwable) {
   pairingDiscoveryStatus="Pairing discovery unavailable • use manual fallback"
  }
  onDispose {
   try { discovery?.let { nsd.stopServiceDiscovery(it) } } catch(_:Throwable) {}
   try { pairingDiscovery?.let { nsd.stopServiceDiscovery(it) } } catch(_:Throwable) {}
   try { if(multicastLock.isHeld) multicastLock.release() } catch(_:Throwable) {}
  }
 }
 Scaffold(
  containerColor=Bg,
  topBar={TopAppBar(
   title={Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
    Box(Modifier.size(46.dp).background(Color(0xFF073B69),RoundedCornerShape(13.dp)).border(1.dp,Color(0xFF19BCEB),RoundedCornerShape(13.dp)),contentAlignment=Alignment.Center){Text("✓",fontSize=31.sp,fontWeight=FontWeight.Black,color=Color(0xFF5BFA67))}
    Column{Text("SmartTVPilot",fontWeight=FontWeight.ExtraBold,fontSize=25.sp,color=Color.White);Text("Your TV. Healthier. Smarter. Simpler.",fontSize=11.sp,color=Color(0xFFB8D9F5))}
   }},
   actions={IconButton(onClick={settings=!settings;helpScreen=false;adbScreen=false;appsScreen=false;remoteScreen=false}){Text("⚙",fontSize=25.sp,color=Color.White)}},
   colors=TopAppBarDefaults.topAppBarColors(containerColor=Bg)
  )},
  bottomBar={NavigationBar(containerColor=Color(0xFF06152B),contentColor=Teal){
   NavigationBarItem(selected=!settings,onClick={settings=false;adbScreen=false;appsScreen=false;remoteScreen=false;storageScreen=false;healthScreen=false},icon={Text("⌂",fontSize=23.sp)},label={Text("Home")},colors=NavigationBarItemDefaults.colors(selectedIconColor=Teal,selectedTextColor=Teal,indicatorColor=Color(0xFF0C3551)))
   NavigationBarItem(selected=helpScreen,onClick={helpScreen=true;settings=false;adbScreen=false;appsScreen=false;remoteScreen=false;storageScreen=false;healthScreen=false},icon={Text("?",fontSize=22.sp,fontWeight=FontWeight.Bold)},label={Text("Help")},colors=NavigationBarItemDefaults.colors(selectedIconColor=Teal,selectedTextColor=Teal,indicatorColor=Color(0xFF0C3551)))
  }}
 ){pad->
  Column(Modifier.fillMaxSize().padding(pad).verticalScroll(scrollState).padding(horizontal=12.dp,vertical=7.dp),verticalArrangement=Arrangement.spacedBy(11.dp)){
   Card(colors=CardDefaults.cardColors(containerColor=Color(0xFF064B4A)),border=BorderStroke(1.5.dp,Color(0xFF20E7A2)),shape=RoundedCornerShape(22.dp),modifier=Modifier.fillMaxWidth()){
    Column(Modifier.fillMaxWidth().padding(horizontal=15.dp,vertical=13.dp)){
     Row(verticalAlignment=Alignment.CenterVertically){
      Box(Modifier.size(43.dp).background(Color(0xFF3CEB45),RoundedCornerShape(50)),contentAlignment=Alignment.Center){Text("✓",fontSize=29.sp,fontWeight=FontWeight.Black,color=Color(0xFF063B30))}
      Spacer(Modifier.width(12.dp))
      Column(Modifier.weight(1f)){Text(if(connected)"Your TV is connected" else "Connect your TV",fontSize=18.sp,fontWeight=FontWeight.Bold,color=Color.White);Text(if(host.isBlank())"Secure wireless ADB • Same Wi-Fi" else "$host  •  Android TV",fontSize=13.sp,color=Color(0xFFB6D5DD))}
      TextButton(onClick={settings=true;helpScreen=false;manualConnection=true;expanded=false;adbScreen=false;appsScreen=false;remoteScreen=false;storageScreen=false;healthScreen=false}){Text("Details",color=Teal)}
     }
     if(expanded){HorizontalDivider(color=Color(0xFF287E7D));Spacer(Modifier.height(5.dp));Text("IP: ${host.ifBlank{"Not set"}}     Connect port: ${port.ifBlank{"Not set"}}     Pairing port: ${pairPort.ifBlank{"Not set"}}",fontSize=12.sp,color=Color.White);Text(if(legacyTcp) "Enable USB debugging on the TV. Enter its Wi-Fi IP and network ADB port (usually 5555); accept the RSA authorization prompt on the TV. This works only on compatible firmware." else "Enable Wireless debugging on the TV and approve secure pairing. SmartTVPilot cannot enable it silently.",fontSize=11.sp,color=Color(0xFFBBD6E4))}
    }
   }
   if(settings){
    PanelCard("Connect your TV","Automatic Wi-Fi discovery • TV approval required"){
     if(legacyTcp) Text("Legacy Network ADB mode is active. TVPilot will look for an advertised legacy ADB service; if your TV does not advertise one, use Manual connection fallback.",fontSize=12.sp,color=Color(0xFFB9D4EC)) else Text(pairingDiscoveryStatus,fontSize=12.sp,color=if(pairingServiceFound)Color(0xFF4CE8B4) else Color(0xFFB9D4EC))
     if(!legacyTcp && pairingServiceFound){
      Text("Found TV: $host  •  Pairing port: $pairPort",fontSize=12.sp,color=Teal)
      Text("On the TV, keep the Pair device with pairing code screen open. Enter the six-digit code displayed there.",fontSize=11.sp,color=Color(0xFFB9D4EC))
      OutlinedTextField(pin,{pin=it.filter(Char::isDigit).take(6)},label={Text("Six-digit code shown on TV")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.NumberPassword),singleLine=true,modifier=Modifier.fillMaxWidth())
      Button(onClick={pairTv()},enabled=!busy && pin.length==6,modifier=Modifier.fillMaxWidth()){Text("Pair this phone with the TV")}
     } else if(!legacyTcp) {
      Text("1. Put your phone and TV on the same Wi-Fi. 2. Turn on Wireless debugging on the TV. 3. Choose Pair device with pairing code. SmartTVPilot will detect the TV address and pairing port; you approve pairing on the TV.",fontSize=11.sp,color=Color(0xFFB9D4EC))
     }
     Text(if(legacyTcp) "Legacy ADB uses the TV IP and network debugging port (usually 5555); no TLS pairing code is used." else "After pairing, TVPilot discovers the separate connection port and reconnects when the TV is available and still trusts this phone.",fontSize=11.sp,color=Color(0xFFB9D4EC))
     Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
      Switch(checked=!legacyTcp,onCheckedChange={wirelessEnabled->
       legacyTcp=!wirelessEnabled
       if(legacyTcp) { port="5555"; pin="" } else { port=""; pairPort="" }
       saveMode(legacyTcp); save(host.trim(),pairPort.trim(),port.trim())
      })
      Column(Modifier.weight(1f)){
       Text("Wireless Debugging (secure TLS)",fontWeight=FontWeight.SemiBold)
       Text(if(legacyTcp) "OFF • Legacy Network ADB is the default mode." else "ON • Secure Wireless Debugging is selected.",fontSize=11.sp,color=Color(0xFFB9D4EC))
      }
     }
     if(legacyTcp) Text("SECURITY CAUTION: Legacy Network ADB is unencrypted. Use only on a trusted private home network — never public Wi-Fi, shared hotspots or hotel networks. Turn debugging off when finished.",fontSize=11.sp,color=Color(0xFFFFC36B),fontWeight=FontWeight.SemiBold)
     OutlinedButton(onClick={pairingGuide=true},modifier=Modifier.fillMaxWidth()){Text("Step-by-step TV setup guide")}
     OutlinedButton(onClick={manualConnection=!manualConnection},modifier=Modifier.fillMaxWidth()){Text(if(manualConnection)"Hide manual connection fallback" else "Manual connection fallback")}
     if(manualConnection){
      Text("Use only if your TV does not advertise Wireless debugging services on the local network.",fontSize=11.sp,color=Color(0xFFFFC36B))
      OutlinedTextField(host,{host=it},label={Text("TV IP address")},singleLine=true,modifier=Modifier.fillMaxWidth())
      if(!legacyTcp){
       Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){OutlinedTextField(pairPort,{pairPort=it.filter(Char::isDigit)},label={Text("Pairing port")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),modifier=Modifier.weight(1f));OutlinedTextField(port,{port=it.filter(Char::isDigit)},label={Text("Connect port")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),modifier=Modifier.weight(1f))}
       OutlinedTextField(pin,{pin=it.filter(Char::isDigit).take(6)},label={Text("Six-digit pairing code")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.NumberPassword),modifier=Modifier.fillMaxWidth())
       Button(onClick={pairTv()},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text("Pair using manual details")}
      }
      if(legacyTcp){OutlinedTextField(port,{port=it.filter(Char::isDigit)},label={Text("Network ADB port")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),modifier=Modifier.fillMaxWidth())}
      Button(onClick={run("getprop ro.product.model; getprop ro.build.version.release")},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text("Connect / Test manually")}
     }
    }
    PanelCard("About SmartTVPilot","Your TV. Healthier. Smarter. Simpler.") {
     Text("Version ${BuildConfig.VERSION_NAME} • Prototype • Build ${BuildConfig.BUILD_NUMBER}",fontSize=14.sp,fontWeight=FontWeight.Bold,color=Teal)
     Text("A phone companion that helps Android TV and Google TV owners understand their TV, review storage and apps, check TV health, and follow safe, guided optimisation steps.",fontSize=13.sp)
     Text("SmartTVPilot explains what it finds and keeps you in control. Available checks and actions depend on your TV model, Android version and firmware. No performance improvement is guaranteed.",fontSize=12.sp,color=Color(0xFFB9D4EC))
     OutlinedButton(onClick={helpDialog="readme"},modifier=Modifier.fillMaxWidth()){Text("Read Me • app guide and safety")}
     OutlinedButton(onClick={helpDialog="models"},modifier=Modifier.fillMaxWidth()){Text("Search your TV model")}
     OutlinedButton(onClick={helpDialog="launchers"},modifier=Modifier.fillMaxWidth()){Text("Ad-free launchers & installation guides")}
     OutlinedButton(onClick={helpDialog="troubleshoot"},modifier=Modifier.fillMaxWidth()){Text("Launcher troubleshooting & restore")}
     Text("Created by Sandeep Chandiok",fontSize=12.sp,fontWeight=FontWeight.SemiBold)
      Text("UPI: schandiok81@okicici",fontSize=12.sp,color=Color(0xFFB9D4EC))
     Text("Development and technical assistance by ChatGPT",fontSize=12.sp,color=Color(0xFFB9D4EC))
     Text("Safety first: Green checks are read-only or verified low-risk. Amber actions require an explanation and your approval. Red actions require step-by-step confirmation.",fontSize=12.sp,color=Color(0xFFB9D4EC))
     Text("SmartTVPilot guides you. You stay in control of every change.",fontSize=12.sp,color=Teal)
     Spacer(Modifier.height(8.dp))
     Text("Support SmartTVPilot development • optional",fontSize=13.sp,fontWeight=FontWeight.Bold,color=Teal)
     Image(painter=painterResource(id=R.drawable.project_support_qr),contentDescription="Optional UPI donation QR code",modifier=Modifier.fillMaxWidth().heightIn(max=300.dp).padding(horizontal=24.dp),contentScale=androidx.compose.ui.layout.ContentScale.Fit)
     Text("Scan with any supported UPI app • UPI: schandiok81@okicici",fontSize=11.sp,color=Color(0xFFB9D4EC),textAlign=TextAlign.Center,modifier=Modifier.fillMaxWidth())
    }
   } else if(helpScreen) {
    Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
     PanelCard("Help","Guides, compatibility information and safe-use instructions"){
      OutlinedButton(onClick={helpDialog="readme"},modifier=Modifier.fillMaxWidth()){Text("App guide & safety")}
      OutlinedButton(onClick={helpDialog="models"},modifier=Modifier.fillMaxWidth()){Text("TV compatibility")}
      OutlinedButton(onClick={helpDialog="launchers"},modifier=Modifier.fillMaxWidth()){Text("Launcher help")}
      OutlinedButton(onClick={helpDialog="troubleshoot"},modifier=Modifier.fillMaxWidth()){Text("Troubleshooting & restore")}
     }
    }
   } else if(adbScreen) {
    Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
     PanelCard("ADB Command Centre","Advanced commands for your connected TV. Review every command before execution."){
      Row(verticalAlignment=Alignment.CenterVertically){
       Text(if(connected) "TV connected • $host:$port" else "TV not connected • $status",fontSize=12.sp,color=if(connected)Color(0xFF4CE8B4) else Color(0xFFFFC36B),modifier=Modifier.weight(1f))
       OutlinedButton(onClick={run("echo SMARTTVPILOT_ADB_OK; getprop ro.product.model")},enabled=!busy){Text("Test connection")}
      }
      OutlinedTextField(value=shellCommand,onValueChange={shellCommand=it},label={Text("ADB shell command")},placeholder={Text("Enter a command to run on your TV")},singleLine=false,minLines=3,maxLines=6,modifier=Modifier.fillMaxWidth())
      Text("Custom commands can change TV settings or data. Read the command carefully. Risky actions require a second confirmation.",fontSize=11.sp,color=Color(0xFFFFC36B))
      Button(onClick={if(shellCommand.isNotBlank() && !busy){customCommand=shellCommand.trim();customConfirm=true}},enabled=shellCommand.isNotBlank() && connected && !busy,modifier=Modifier.fillMaxWidth()) { Text(if(busy) "Executing…" else "Execute") }
      OutlinedButton(onClick={helpDialog="adb"},modifier=Modifier.fillMaxWidth()){Text("Command library & presets")}
     }
     PanelCard("Live command output", "Execution status and the latest response from your TV"){
      if(busy) LinearProgressIndicator(modifier=Modifier.fillMaxWidth())
      Text(status,fontSize=12.sp,fontWeight=FontWeight.SemiBold,color=if(connected)Teal else Color(0xFFFFC36B))
      Text(output,fontSize=11.sp,color=Color(0xFFEAF5FF),maxLines=28,overflow=TextOverflow.Clip)
      Text("Live output: stdout and stderr stream into this panel as the TV returns them.",fontSize=10.sp,color=Color(0xFF9FB7CA))
     }
     PanelCard("Command history","Your 20 most recent commands are saved on this phone"){
      if(commandHistory.isEmpty()) Text("No commands run yet.",fontSize=12.sp,color=Color(0xFFB9D4EC))
      commandHistory.forEach { previous ->
       Column(Modifier.fillMaxWidth().background(Color(0xFF0A2038),RoundedCornerShape(10.dp)).clickable{shellCommand=previous}.padding(10.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
        Text(previous,fontSize=11.sp,color=Color.White,maxLines=3,overflow=TextOverflow.Ellipsis)
        Text("Tap to load into command editor",fontSize=10.sp,color=Teal)
       }
      }
      if(commandHistory.isNotEmpty()) TextButton(onClick={commandHistory= emptyList();saveCommandHistory(commandHistory)}){Text("Clear history")}
     }
    }
   } else if(storageScreen) {
    Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
     PanelCard("Storage on your TV","Live internal storage readings. This check is read-only."){
      Row(verticalAlignment=Alignment.CenterVertically){
       Text(if(storageLoading)"Checking storage…" else "Internal storage",fontSize=13.sp,color=Teal,modifier=Modifier.weight(1f))
       OutlinedButton(onClick={scope.launch{refreshStorage()}},enabled=!storageLoading && !busy){Text("Refresh")}
      }
      if(storageLoading) LinearProgressIndicator(modifier=Modifier.fillMaxWidth())
      if(storageError.isNotBlank()) Text(storageError,fontSize=13.sp,color=Color(0xFFFFC36B))
      if(storageTotalKb>0L){
       val freePct=(storageAvailableKb*100L/storageTotalKb).toInt()
       Text(freePct.toString()+"% available",fontSize=28.sp,fontWeight=FontWeight.Bold,color=if(freePct<10)Color(0xFFFFC36B) else Color(0xFF4CE8B4))
       LinearProgressIndicator(progress={storageUsedKb.toFloat()/storageTotalKb.toFloat()},modifier=Modifier.fillMaxWidth())
       Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text("Used",fontSize=13.sp,color=Color(0xFFB9D4EC));Text((storageUsedKb/1024).toString()+" MB",fontSize=13.sp,color=Color.White)}
       Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text("Available",fontSize=13.sp,color=Color(0xFFB9D4EC));Text((storageAvailableKb/1024).toString()+" MB",fontSize=13.sp,color=Color.White)}
       Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text("Total",fontSize=13.sp,color=Color(0xFFB9D4EC));Text((storageTotalKb/1024).toString()+" MB",fontSize=13.sp,color=Color.White)}
       Text(if(freePct<10)"Storage is running low. Review large apps and downloads before removing anything." else if(freePct<20)"Storage space is worth reviewing. Keep app data and system files intact." else "There is no immediate low-storage warning from this reading.",fontSize=13.sp,color=Color.White)
      } else if(!storageLoading && storageError.isBlank()) Text("Waiting for the TV's storage reading…",fontSize=13.sp,color=Color(0xFFB9D4EC))
     }
     PanelCard("Safe next steps","No files, apps or settings are changed by this scan."){
      OutlinedButton(onClick={settings=false;appsScreen=true;remoteScreen=false;storageScreen=false;healthScreen=false},modifier=Modifier.fillMaxWidth()){Text("Review installed apps")}
      Text("Avoid deleting Android system folders. Clearing app data can remove sign-ins, settings and downloads. SmartTVPilot will ask before any supported change.",fontSize=12.sp,color=Color(0xFFFFD18A))
     }
    }
   } else if(healthScreen) {
    Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
     PanelCard("TV Health","Live memory, swap and diagnostic assessment"){
      Row(verticalAlignment=Alignment.CenterVertically){
       Text(if(ramLoading || assessmentLoading)"Updating…" else "Device health",fontSize=13.sp,color=Teal,modifier=Modifier.weight(1f))
       OutlinedButton(onClick={scope.launch{refreshRam(true);assessTv()}},enabled=!ramLoading && !assessmentLoading && !busy){Text("Refresh")}
      }
      if(ramLoading || assessmentLoading) LinearProgressIndicator(modifier=Modifier.fillMaxWidth())
      val freePct=if(ramTotalKb>0L)ramAvailableKb*100L/ramTotalKb else 0L
      Text(ramAssessment,fontSize=20.sp,fontWeight=FontWeight.Bold,color=when{ramTotalKb<=0L->Color.LightGray;freePct<10->Color(0xFFFF5252);freePct<25->Color(0xFFFFC247);else->Color(0xFF4CE8B4)})
      if(ramTotalKb>0L){
       Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text("Available memory",fontSize=13.sp,color=Color(0xFFB9D4EC));Text((ramAvailableKb/1024).toString()+" MB of "+(ramTotalKb/1024)+" MB",fontSize=13.sp,color=Color.White)}
       LinearProgressIndicator(progress={ramAvailableKb.toFloat()/ramTotalKb.toFloat()},modifier=Modifier.fillMaxWidth())
       Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text("Swap in use",fontSize=13.sp,color=Color(0xFFB9D4EC));Text(((ramSwapTotalKb-ramSwapFreeKb).coerceAtLeast(0)/1024).toString()+" MB of "+(ramSwapTotalKb/1024)+" MB",fontSize=13.sp,color=Color.White)}
      } else Text("Memory readings are not available yet.",fontSize=13.sp,color=Color(0xFFB9D4EC))
      Text("Last updated: "+ramUpdatedAt,fontSize=11.sp,color=Color(0xFFB9D4EC))
      tvRecommendation?.let { rec ->
       Divider(color=Color(0xFF35516A))
       Text("Recommended next step",fontSize=15.sp,fontWeight=FontWeight.Bold,color=Teal)
       Text(rec.title,fontSize=19.sp,fontWeight=FontWeight.Bold,color=Color.White)
       Text(rec.explanation,fontSize=13.sp,color=Color(0xFFD0D0D0))
       Text("Benefit: "+rec.benefit,fontSize=12.sp,color=Color(0xFFB9D4EC))
       Text("Risk: "+rec.risk,fontSize=12.sp,color=Color(0xFFFFD18A))
       Text("What the TV reported",fontSize=13.sp,fontWeight=FontWeight.Bold,color=Teal)
       rec.evidence.forEach{Text("• "+it,fontSize=12.sp,color=Color(0xFFD0D0D0))}
       guidancePassages.firstOrNull()?.let{Text(it,fontSize=12.sp,color=Color(0xFFB9D4EC))}
      }
      if(ramLastError.isNotBlank()) Text(ramLastError,fontSize=12.sp,color=Color(0xFFFFC36B))
     }
    }
   } else if(appsScreen) {
    Column(verticalArrangement=Arrangement.spacedBy(10.dp)){
     PanelCard("System apps • Offline intelligence","Bundled package database and on-device retrieval. No internet is needed for package guidance; unknown packages are never marked safe to disable."){
      Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
       Text(if(connected) "TV connected" else "Connection: $status",fontSize=12.sp,color=if(connected)Color(0xFF4CE8B4) else Color(0xFFFFC36B),modifier=Modifier.weight(1f))
       OutlinedButton(onClick={loadTvApps()},enabled=!loadingApps && !busy){Text(if(loadingApps)"Scanning…" else "Scan TV")}
      }
      OutlinedTextField(value=appsSearch,onValueChange={appsSearch=it},label={Text("Search system app name or package ID")},singleLine=true,modifier=Modifier.fillMaxWidth())
      if(loadingApps) LinearProgressIndicator(modifier=Modifier.fillMaxWidth())
      if(appsError.isNotBlank()) Text(appsError,fontSize=12.sp,color=Color(0xFFFFC36B))
      Text("${tvSystemApps.size} system packages found • ${disabledSystemPackages.size} disabled",fontSize=11.sp,color=Teal)
      val inventoryApps=tvSystemApps.filter { it.name.contains(appsSearch,ignoreCase=true) || it.pkg.contains(appsSearch,ignoreCase=true) }
      if(inventoryApps.isEmpty() && !loadingApps) Text(systemAppsError.ifBlank{"No system packages matched your search."},fontSize=13.sp,color=Color(0xFFFFD18A))
      inventoryApps.forEach { app ->
       Card(modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(12.dp),colors=CardDefaults.cardColors(containerColor=Color(0xFF0A2038)),border=BorderStroke(1.dp,Color(0xFF28516D))){
        Column(Modifier.fillMaxWidth().padding(10.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
         Row(verticalAlignment=Alignment.CenterVertically){ Text(app.name,fontSize=13.sp,fontWeight=FontWeight.Bold,color=Color.White,modifier=Modifier.weight(1f)); Text(if(app.pkg in disabledSystemPackages) "DISABLED" else "ENABLED",fontSize=10.sp,color=if(app.pkg in disabledSystemPackages)Color(0xFFFFC36B) else Color(0xFF4CE8B4)) }
         Text(app.pkg,fontSize=10.sp,color=Teal)
         val assessment=OfflinePackageRag.assess(appContext,app.pkg)
         Text("${assessment.label} • ${assessment.risk}",fontSize=10.sp,color=if(assessment.risk.startsWith("RED"))Color(0xFFFF6B6B) else Color(0xFFFFC36B),fontWeight=FontWeight.SemiBold)
         Text(assessment.explanation,fontSize=10.sp,color=Color(0xFFB9D4EC))
         Text("Offline match: ${assessment.confidence} • Review only; no package is certified for disabling on this Acer profile.",fontSize=9.sp,color=Color(0xFF9FB7CA))
        }
       }
      }
      Text("Inventory only: no package is labelled safe, and no system app is disabled automatically. Per-app changes require exact-device safeguards and verified rollback.",fontSize=11.sp,color=Color(0xFFFFD18A))
     }
    }
   } else if(remoteScreen) {
    Column(verticalArrangement=Arrangement.spacedBy(10.dp)){
     PanelCard("TV remote","Control your TV and open your installed apps"){
     PanelCard("Directional pad","Navigate the TV with Up, Left, OK, Right and Down"){
      Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.Center){RemoteButton("▲",Modifier.width(84.dp)){run("input keyevent 19",scrollToResults=false)}}
      Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically){
       RemoteButton("◀",Modifier.width(84.dp)){run("input keyevent 21",scrollToResults=false)}
       Spacer(Modifier.width(8.dp))
       RemoteButton("OK",Modifier.width(84.dp)){run("input keyevent 23",scrollToResults=false)}
       Spacer(Modifier.width(8.dp))
       RemoteButton("▶",Modifier.width(84.dp)){run("input keyevent 22",scrollToResults=false)}
      }
      Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.Center){RemoteButton("▼",Modifier.width(84.dp)){run("input keyevent 20",scrollToResults=false)}}
     }
      Row(horizontalArrangement=Arrangement.spacedBy(7.dp)){
       RemoteButton("Vol −",Modifier.weight(1f)){run("input keyevent 25",scrollToResults=false)}
       RemoteButton("Vol +",Modifier.weight(1f)){run("input keyevent 24",scrollToResults=false)}
       RemoteButton("Home",Modifier.weight(1f)){run("input keyevent 3")}
       RemoteButton("Back",Modifier.weight(1f)){run("input keyevent 4")}
      }
      Row(horizontalArrangement=Arrangement.spacedBy(7.dp)){
       RemoteButton("Power",Modifier.weight(1f)){run("input keyevent 26")}
       RemoteButton("Mute",Modifier.weight(1f)){run("input keyevent 164")}
       RemoteButton("Refresh apps",Modifier.weight(1f)){loadTvApps()}
      }
      Text("Remote commands are sent only while the TV is connected. Some keys depend on TV firmware.",fontSize=11.sp,color=Color(0xFFB9D4EC))
     }
     PanelCard("Your installed apps","Tap an app tile to open it on the TV"){
      if(tvApps.isEmpty() && !loadingApps) Text("Connect your TV and refresh to load installed apps.",fontSize=12.sp,color=Color(0xFFB9D4EC))
      if(loadingApps) LinearProgressIndicator(modifier=Modifier.fillMaxWidth())
      tvApps.chunked(2).forEach { pair ->
       Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(9.dp)){
        pair.forEach { app ->
         Card(onClick={runAppCommand(app,"monkey -p ${app.pkg} 1","Launch")},modifier=Modifier.weight(1f),shape=RoundedCornerShape(13.dp),colors=CardDefaults.cardColors(containerColor=Color(0xFF0A2038)),border=BorderStroke(1.dp,Color(0xFF28516D))){
          Column(Modifier.fillMaxWidth().padding(12.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
           Text(app.name,fontSize=13.sp,fontWeight=FontWeight.Bold,color=Color.White,maxLines=2)
           Text("Open on TV",fontSize=10.sp,color=Teal)
          }
         }
        }
        if(pair.size==1) Spacer(Modifier.weight(1f))
       }
      }
      Text("${tvApps.size} user-installed TV apps • two-column grid",fontSize=11.sp,color=Teal)
     }
    }
   } else {
    Column(verticalArrangement=Arrangement.spacedBy(11.dp)){
     val healthLevel=when {
      !connected || ramTotalKb<=0L -> "AMBER"
      ramAvailableKb*100L/ramTotalKb<10L -> "RED"
      ramAvailableKb*100L/ramTotalKb<25L -> "AMBER"
      else -> "GREEN"
     }
     val healthFill=when(healthLevel){"RED"->Color(0xFF5A1822);"AMBER"->Color(0xFF594018);else->Color(0xFF064B4A)}
     val healthBorder=when(healthLevel){"RED"->Color(0xFFFF5364);"AMBER"->Color(0xFFFFC247);else->Color(0xFF20E7A2)}
     val healthAccent=when(healthLevel){"RED"->Color(0xFFFF7180);"AMBER"->Color(0xFFFFD06A);else->Color(0xFF52F0C2)}
     HomeActionCard("Check TV Health",if(!connected)"Connect your TV to check its health" else if(ramTotalKb<=0L)"Tap to run a health assessment" else "$healthLevel • ${ramAvailableKb*100L/ramTotalKb}% memory available","♥",Modifier.fillMaxWidth(),containerColor=healthFill,borderColor=healthBorder,accentColor=healthAccent,minHeight=62.dp){healthScreen=true;helpScreen=false;adbScreen=false;appsScreen=false;remoteScreen=false;storageScreen=false;settings=false;scope.launch{refreshRam(true);assessTv()}}
     HomeActionCard("Safe Maintenance",if(maintenanceRunning)"Running live checks • view command output" else "Run live TV checks • view command results","✦",Modifier.fillMaxWidth(),containerColor=Color(0xFF24365C),borderColor=Color(0xFF718BDA),accentColor=Color(0xFFB6C8FF),minHeight=62.dp){runSafeMaintenance()}
     Text("Quick actions",fontSize=16.sp,fontWeight=FontWeight.Bold,color=Color.White)
     Row(horizontalArrangement=Arrangement.spacedBy(9.dp)){
      HomeActionCard("Apps & Storage","Manage apps and space","▤",Modifier.weight(1f)){storageScreen=true;adbScreen=false;appsScreen=false;remoteScreen=false;healthScreen=false;settings=false;scope.launch{refreshStorage()}}
      HomeActionCard("Remote","Control your TV","⌁",Modifier.weight(1f)){remoteScreen=true;adbScreen=false;appsScreen=false;storageScreen=false;healthScreen=false;settings=false;if(tvApps.isEmpty())loadTvApps()}
     }
     Card(modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(16.dp),colors=CardDefaults.cardColors(containerColor=Panel),border=BorderStroke(1.dp,Color(0xFF28516D))){
      Column(Modifier.fillMaxWidth().padding(13.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
       Row(verticalAlignment=Alignment.CenterVertically){
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)){
         Text("TV Launcher",fontSize=16.sp,fontWeight=FontWeight.Bold,color=Color.White)
         Text(if(defaultLauncherPackage.isNotBlank()) "Default: ${tvLaunchers.firstOrNull{it.pkg==defaultLauncherPackage}?.name ?: appDisplayName(defaultLauncherPackage)}" else "Current HOME launcher not scanned",fontSize=11.sp,color=Color(0xFFB9D4EC))
        }
        OutlinedButton(onClick={scanLaunchers()},enabled=connected && !launcherLoading && !busy){Text(if(launcherLoading)"Scanning…" else "Scan")}
       }
       Text("SmartTVPilot TV launcher • ${if(launcherInstalledVersion.isNotBlank()) "Installed $launcherInstalledVersion" else launcherInstallStatus}",fontSize=11.sp,color=Teal)
       if(launcherInstallError.isNotBlank()) Text(launcherInstallError,fontSize=10.sp,color=Color(0xFFFFC36B))
       Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
        OutlinedButton(onClick={launcherInstallConfirm=true},enabled=connected && !launcherInstallBusy && !busy,modifier=Modifier.weight(1f)){Text(if(launcherInstalledVersion.isNotBlank())"Update launcher" else "Install launcher")}
        OutlinedButton(onClick={setStimulusAsDefault},enabled=connected && launcherInstalledVersion.isNotBlank() && !launcherLoading && !busy,modifier=Modifier.weight(1f)){Text(if(launcherLoading)"Setting…" else "Set default")}
       }
       TextButton(onClick={helpDialog="launchers"}){Text("Compare options")}
       }
      }
     }
     Card(modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(15.dp),colors=CardDefaults.cardColors(containerColor=Color(0xFF0C2238)),border=BorderStroke(1.dp,Color(0xFF23435B))){
      Column(Modifier.fillMaxWidth().padding(13.dp),verticalArrangement=Arrangement.spacedBy(7.dp)){
       Row(verticalAlignment=Alignment.CenterVertically){Text("Advanced tool",fontSize=15.sp,fontWeight=FontWeight.Bold,color=Teal)}
       OutlinedButton(onClick={adbScreen=true;settings=false;helpScreen=false;appsScreen=false;remoteScreen=false;storageScreen=false;healthScreen=false},modifier=Modifier.fillMaxWidth()){Text("ADB Command Centre")}

      }
     }
     if(tvDiagnostics!=null) Text("Last check: ${tvDiagnostics!!.model.ifBlank{"Android TV"}} • Android ${tvDiagnostics!!.androidVersion.ifBlank{"version unavailable"}}",fontSize=11.sp,color=Color(0xFF9FB7CA))
    }
   }
   Spacer(Modifier.height(5.dp))
  }
 }


 if(pairingGuide) AlertDialog(onDismissRequest={pairingGuide=false},title={Text("Connect TVPilot for the first time")},text={Column(Modifier.heightIn(max=440.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(9.dp)){
  Text("Before you start",fontWeight=FontWeight.Bold,color=Teal)
  Text("Connect your phone and TV to the same Wi-Fi network. Keep the TV awake and nearby. USB debugging alone is not enough; TVPilot uses Wireless debugging.")
  Text("1. Enable Developer options on the TV",fontWeight=FontWeight.Bold)
  Text("On most Android / Google TVs: Settings → System → About → Android TV OS build. Select the build entry 7 times until Developer options are enabled. Menu names can vary by TV brand.")
  Text("2. Turn on Wireless debugging",fontWeight=FontWeight.Bold)
  Text("Go back to Settings → System → Developer options → Wireless debugging, then switch it ON. Accept any TV confirmation.")
  Text("3. Find the TV IP address",fontWeight=FontWeight.Bold)
  Text("On the TV, open Settings → Network & Internet → your connected Wi-Fi network → Network details / Status. Read the IP address (menu names vary by brand). You can also find the TV IP in your router's connected-device list. Keep the phone and TV on the same local network.")
  Text("4. Find the pairing IP, pairing port and code",fontWeight=FontWeight.Bold)
  Text("On the TV's Wireless debugging page, select Pair device with pairing code. That screen displays the IP address, a pairing port and a six-digit pairing code. Enter those values in TVPilot. Keep this screen open while pairing. The pairing port is used only for this step.")
  Text("5. Find the separate connection port",fontWeight=FontWeight.Bold)
  Text("Return to the main Wireless debugging page (not the pairing-code page). Look for the IP address and port shown for Wireless debugging. Enter that port as the Connect port in TVPilot. It may be different from the pairing port.")
  Text("6. Pair and connect",fontWeight=FontWeight.Bold)
  Text("Tap Pair TV. After pairing succeeds, enter the main Wireless debugging connection port and tap Connect / Test. Approve any confirmation shown on the TV.")
  Text("After the first pairing",fontWeight=FontWeight.Bold,color=Teal)
  Text("Leave Wireless debugging enabled when you want automatic same-Wi-Fi reconnection. TVPilot may discover the TV automatically; otherwise use Connect / Test. The TV can change its ports or IP after network changes, so check the displayed values again.")
  Text("If Wireless debugging is missing",fontWeight=FontWeight.Bold,color=Color(0xFFFFC36B))
  Text("If Wireless debugging is unavailable, some TV firmware exposes legacy network ADB when USB debugging is enabled. In Connection settings, switch on USB debugging • network ADB, enter the TV Wi-Fi IP and try port 5555. Accept the RSA authorization prompt on the TV. This is not supported by every TV; if it times out or refuses the connection, the firmware may not expose network ADB. USB debugging over a physical cable is not implemented in TVPilot. Legacy network ADB is unencrypted, so use a trusted private network and switch debugging off when finished. Never enable an unknown ADB service just to make it connect.")
  Text("Security reminder",fontWeight=FontWeight.Bold,color=Color(0xFFFFC36B))
  Text("Only pair with your own TV on a trusted network. Never share the six-digit pairing code. You can turn Wireless debugging OFF when finished; automatic reconnection will then stop.")
 }},confirmButton={TextButton(onClick={pairingGuide=false}){Text("Got it")}})
 if(ramDialog) AlertDialog(onDismissRequest={ramDialog=false},title={Text("TV Health • Live RAM")},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
   if(ramLoading)LinearProgressIndicator(modifier=Modifier.fillMaxWidth())
   val pct=if(ramTotalKb>0)ramAvailableKb*100/ramTotalKb else 0
   val tint=when{ramTotalKb==0L->Color.LightGray;pct<10->Color(0xFFFF5252);pct<25->Color(0xFFFFC247);else->Color(0xFF4CE8B4)}
   Text(ramAssessment,fontWeight=FontWeight.Bold,color=tint)
   if(ramTotalKb>0){
    Text("Available: ${ramAvailableKb/1024} MB of ${ramTotalKb/1024} MB ($pct%)")
    Text("In use (approx.): ${(ramTotalKb-ramAvailableKb).coerceAtLeast(0)/1024} MB")
    Text("Swap: ${(ramSwapTotalKb-ramSwapFreeKb).coerceAtLeast(0)/1024} MB used of ${ramSwapTotalKb/1024} MB")
   } else Text("RAM readings are not available yet.")
   Text("Last updated: $ramUpdatedAt • refreshes every 15 seconds while connected.",fontSize=11.sp,color=Color(0xFFB9D4EC))
   Text("TVPilot estimate based on Linux memory readings; Android's own memory-management decisions may differ.",fontSize=11.sp,color=Color(0xFFB9D4EC))
   if(ramLastError.isNotBlank())Text("Latest reading issue: $ramLastError",fontSize=11.sp,color=Color(0xFFFFC36B))
   if(pct<25 && ramTotalKb>0)Text("If memory remains low, review background apps individually. Stopped apps may restart; avoid repeatedly force-stopping essential services.",fontSize=12.sp)
  }},confirmButton={TextButton(onClick={scope.launch { refreshRam(false) }},enabled=!ramLoading){Text("Refresh now")}},dismissButton={Row{if(ramTotalKb>0 && ramAvailableKb*100/ramTotalKb<25)TextButton(onClick={ramDialog=false;helpDialog="force"}){Text("Review apps")};TextButton(onClick={ramDialog=false}){Text("Close")}}})
 if(restartConfirm)AlertDialog(onDismissRequest={restartConfirm=false},title={Text("Restart TV?")},text={Text("This reboots the television. Continue only if you are sure.")},confirmButton={TextButton(onClick={restartConfirm=false;run("reboot")}){Text("Restart")}},dismissButton={TextButton(onClick={restartConfirm=false}){Text("Cancel")}})
 appDetailTarget?.let { app ->
  AlertDialog(onDismissRequest={appDetailTarget=null},title={Text(app.name)},text={Column(verticalArrangement=Arrangement.spacedBy(7.dp)){
   Text("Package ID",fontWeight=FontWeight.Bold,color=Teal)
   Text(app.pkg,fontSize=12.sp)
   Text("This is the exact identifier reported by the TV. The display name is best-effort because the basic ADB package listing does not provide the app-store label.")
   Text("Force Stop is only enabled for user-installed apps that are not the detected foreground app or a protected launcher.")
  }},confirmButton={TextButton(onClick={appDetailTarget=null}){Text("Close")}})
 }
 forceStopTarget?.let { app ->
  AlertDialog(onDismissRequest={forceStopTarget=null},title={Text("Force Stop • Amber action")},text={Text("Stop ${app.name}?\n\nPackage: ${app.pkg}\n\nThis closes the app and may interrupt playback or background activity. It does not clear app data or uninstall the app. Continue only if you are not using it.")},confirmButton={TextButton(onClick={forceStopTarget=null;runAppCommand(app,"am force-stop ${app.pkg}","Force Stop")}){Text("Confirm Force Stop")}},dismissButton={TextButton(onClick={forceStopTarget=null}){Text("Cancel")}})
 }
 if(customConfirm)AlertDialog(onDismissRequest={customConfirm=false},title={Text("Execute at your own risk?")},text={Text("This command affects the TV. Force-stopping can interrupt playback or background services.\n\n$customCommand")},confirmButton={TextButton(onClick={customConfirm=false;run(customCommand)}){Text("Execute")}},dismissButton={TextButton(onClick={customConfirm=false}){Text("Cancel")}})
 if(helpDialog=="optimise") AlertDialog(onDismissRequest={helpDialog=""},title={Text("Optimise your TV")},text={Column(Modifier.heightIn(max=440.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)){
  Text("Run the safe maintenance sequence in the background. SmartTVPilot first records the TV's package and Home-screen state, then requests Android's cache-only trim. Unverified debloating and launcher changes are skipped.",fontSize=13.sp)
  Button(onClick={helpDialog="";runSafeMaintenance()},enabled=!maintenanceRunning && !busy,modifier=Modifier.fillMaxWidth()){Text(if(maintenanceRunning)"Working…" else "Run safe maintenance")}
  if(maintenanceReport.isNotBlank()) Text(maintenanceReport,fontSize=12.sp,color=Color(0xFFB9D4EC))
  OutlinedButton(onClick={helpDialog="";settings=false;appsScreen=true;remoteScreen=false;storageScreen=false;healthScreen=false},modifier=Modifier.fillMaxWidth()){Text("Manage apps")}
  OutlinedButton(onClick={helpDialog="";settings=false;appsScreen=false;remoteScreen=false;storageScreen=true;healthScreen=false},modifier=Modifier.fillMaxWidth()){Text("Review storage")}
  OutlinedButton(onClick={helpDialog="launchers"},modifier=Modifier.fillMaxWidth()){Text("Launcher options")}
  Text("Automatic debloating and launcher replacement are being enabled profile by profile. Unknown packages, setup components and firmware-sensitive Home changes are not touched.",fontSize=12.sp,color=Color(0xFFFFD18A))
 }},confirmButton={TextButton(onClick={helpDialog=""}){Text("Close")}})
 if(helpDialog=="readme") AlertDialog(onDismissRequest={helpDialog=""},title={Text("TVPilot • Read Me")},text={Column(Modifier.heightIn(max=440.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
  Text("What TVPilot does",fontWeight=FontWeight.Bold,color=Teal)
  Text("TVPilot is an Android phone companion for guided Android TV and Google TV diagnostics. It does not install on the television and does not repair it automatically.")
  Text("Connect",fontWeight=FontWeight.Bold,color=Teal)
  Text("Keep the phone and TV on the same Wi-Fi. Enable Wireless debugging on the TV. TVPilot searches for the TV's pairing service and detects its temporary pairing port. Open Pair device with pairing code on the TV, enter the code shown there, and approve the pairing on the TV. After pairing, the app discovers the separate connection port and can reconnect while Wireless debugging remains enabled.")
  Text("Manual fallback",fontWeight=FontWeight.Bold,color=Teal)
  Text("If the TV does not advertise Wireless debugging services, open Settings → Manual connection fallback. Legacy network ADB is unencrypted and should only be used on a trusted private network. It is not supported by every TV.")
  Text("Safety",fontWeight=FontWeight.Bold,color=Teal)
  Text("Green checks are read-only or verified low-risk. Amber actions explain the change and require your approval. Red actions require individual step-by-step confirmation. Cache cleaning must never clear app data. Unknown or system-critical packages must not be disabled.")
  Text("Privacy and limits",fontWeight=FontWeight.Bold,color=Teal)
  Text("ADB keys are stored in this app's private storage. Pairing codes are temporary and are not saved. Compatibility and available ADB features depend on TV brand, model and firmware. Review custom commands before running them.")
  Text("Credits",fontWeight=FontWeight.Bold,color=Teal)
  Text("Created and owned by Sandeep Chandiok. Development and technical assistance by ChatGPT.")
   Text("UPI: schandiok81@okicici")
 }},confirmButton={TextButton(onClick={helpDialog=""}){Text("Close")}})
 if(helpDialog=="models") AlertDialog(onDismissRequest={helpDialog=""},title={Text("Search your TV model")},text={Column(Modifier.heightIn(max=360.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
  Text("Compatibility depends on Android version, firmware, Wireless debugging and manufacturer restrictions. Brand support does not guarantee every model.")
  Text("CONFIRMED IN USER TESTING",fontWeight=FontWeight.Bold,color=Color(0xFF4CE8B4)); Text("Acer R4G • Android 14 • Realtek • 2 GB RAM (ADB pairing and core diagnostics)")
  Text("LIKELY COMPATIBLE",fontWeight=FontWeight.Bold,color=Color(0xFFFFC36B)); Text("Google-certified Android TV / Google TV devices running Android 8.0 or later with Wireless debugging support.")
  Text("UNVERIFIED",fontWeight=FontWeight.Bold,color=Color.LightGray); Text("Other Android-based TV boxes and non-certified devices. Some may lack Wireless debugging or compatible ADB services.")
  Text("Search by brand/model: use the device details check in TV Health, then compare the exact model and Android version. Compatibility reports can be added as devices are tested.",fontSize=12.sp)
 }},confirmButton={TextButton(onClick={helpDialog=""}){Text("Close")}})
 if(helpDialog=="launchers") AlertDialog(onDismissRequest={helpDialog=""},title={Text("Ad-free launcher options")},text={Column(Modifier.heightIn(max=390.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)) {
  val uri=androidx.compose.ui.platform.LocalUriHandler.current
  Text("Launchers replace the home-screen experience; they do not remove advertisements inside streaming apps. Install only from the official project source and test Home-button behaviour before changing defaults.")
  Text("Plume Launcher • Lightweight, minimalist option. SmartTVPilot will show whether it is installed on this TV only after an ADB scan.")
  TextButton(onClick={uri.openUri("https://github.com/aradhyas8/Plume_Launcher/releases")}){Text("Plume official releases")}
  Text("Projectivy Launcher • Customisable home screen; verify compatibility with your TV firmware.")
  TextButton(onClick={uri.openUri("https://projectivylauncher.com/")}){Text("Projectivy official website")}
  TextButton(onClick={uri.openUri("https://play.google.com/store/apps/details?id=com.spocky.projengmenu")}){Text("Projectivy on Google Play")}
  Text("FLauncher • Open-source alternative; check the project release and device support.")
  TextButton(onClick={uri.openUri("https://gitlab.com/flauncher/flauncher")}){Text("FLauncher official project (GitLab)")}
  TextButton(onClick={uri.openUri("https://play.google.com/store/apps/details?id=me.efesser.flauncher")}){Text("FLauncher on Google Play")}
  Text("Installation: download from the official source, allow installation for that source if Android asks, install, open the launcher, test navigation and Home. Only then choose it as default if the TV offers that option. Keep the stock launcher and setup wizard enabled.")
 }},confirmButton={TextButton(onClick={helpDialog=""}){Text("Close")}})
 if(helpDialog=="troubleshoot") AlertDialog(onDismissRequest={helpDialog=""},title={Text("Launcher troubleshooting & restore")},text={Column(Modifier.heightIn(max=360.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
  Text("First choice: install and open a replacement launcher such as Plume, Projectivy or FLauncher. Test navigation, Settings, app launching and the Home button several times before changing the default launcher.")
  Text("If the TV offers Settings → Apps → Default apps → Home app, select the replacement launcher there. Keep the original system launcher installed and enabled until the replacement is confirmed to work after a TV restart.")
  Text("Do not disable, uninstall, or replace the TV manufacturer's launcher. SmartTVPilot is installed alongside it. First test SmartTVPilot as a normal app: open it from the TV app list, navigate every tile with the remote, launch several apps, press Home, restart the TV, and confirm the original Home screen still works.")
  Text("If you understand the risk and the TV firmware permits it, use TVPilot's per-app review to identify the exact stock launcher package. Never guess a package name. Disable only that one package, one step at a time, then immediately test Home, reboot behaviour and access to Settings. Do not remove the setup wizard, System UI, Settings, package installer or other core components.")
  Text("Rollback: open TV Settings → Apps → Default apps → Home app (wording varies) and select the original system launcher. Keep that launcher enabled. If it was previously disabled, reconnect with ADB and run 'pm enable STOCK_PACKAGE_ID' using the exact stock package shown by the launcher scan; never guess the package name. Then re-scan and verify the stock launcher is the default.")
  Text("If Home or Settings becomes inaccessible, stop and use the TV manufacturer's recovery procedure. A factory reset is a last resort because it can erase settings and installed apps. Do not attempt launcher replacement on firmware where a reliable recovery route has not been tested.")
  Text("SmartTVPilot installation and rollback are separate from selecting the default Home app. This app never changes the default automatically and never disables or uninstalls the stock launcher.")
  Text("When replacing or disabling a pre-installed system launcher, users may need expert help. TVPilot should clearly recommend asking ChatGPT for a device-specific assessment before proceeding. The user should share the exact TV brand/model, Android version, launcher package ID, replacement launcher tested, and the available recovery route. ChatGPT can help assess compatibility, explain the risks and guide the user step by step; do not proceed with a high-risk change when the exact package or recovery path is uncertain.")
 }},confirmButton={TextButton(onClick={helpDialog=""}){Text("Close")}})

 if(launcherInstallConfirm) AlertDialog(
  onDismissRequest={launcherInstallConfirm=false},
  title={Text("Install SmartTVPilot on your TV?")},
  text={Text("This transfers and installs the SmartTVPilot TV launcher over your existing ADB connection. It does not change your default Home app, disable the stock launcher, or remove any apps. You can choose the Home app later in TV Settings after testing.")},
  confirmButton={TextButton(onClick={launcherInstallConfirm=false;installOrUpdateTvLauncher()}){Text("Install / update")}},
  dismissButton={TextButton(onClick={launcherInstallConfirm=false}){Text("Cancel")}}
 )
 if(helpDialog=="memory") AlertDialog(onDismissRequest={helpDialog=""},title={Text("Memory check")},text={Text("RAM and swap totals and available memory.\nArea: memory subsystem • GREEN • read-only.")},confirmButton={TextButton(onClick={helpDialog="";run("grep -E '^(MemTotal|MemAvailable|SwapTotal|SwapFree):' /proc/meminfo")}){Text("Run check")}},dismissButton={TextButton(onClick={helpDialog=""}){Text("Close")}})
 if(helpDialog=="system") AlertDialog(onDismissRequest={helpDialog=""},title={Text("System check")},text={Text("TV model, Android version, internal storage and uptime.\nArea: system and storage • GREEN • read-only.")},confirmButton={TextButton(onClick={helpDialog="";run("printf 'DEVICE '; getprop ro.product.model; printf 'ANDROID '; getprop ro.build.version.release; df -h /data; uptime")}){Text("Run check")}},dismissButton={TextButton(onClick={helpDialog=""}){Text("Close")}})
 if(helpDialog=="force") AlertDialog(onDismissRequest={helpDialog=""},title={Text("Force Stop • choose app")},text={Column(Modifier.heightIn(max=340.dp).verticalScroll(rememberScrollState())) {
  Text("Foreground app (${foregroundPackage.ifBlank{"not detected"}}) and known launchers are excluded. Choose only an app you recognise and are not using.",fontSize=12.sp)
  if(loadingApps) CircularProgressIndicator()
  if(forceStopApps.isEmpty() && !loadingApps) Text("Load the installed app list from your TV.",fontSize=12.sp)
  forceStopApps.forEach { pkg -> Row(Modifier.fillMaxWidth().clickable{selectedForceStop=pkg},verticalAlignment=Alignment.CenterVertically) { RadioButton(selected=selectedForceStop==pkg,onClick={selectedForceStop=pkg}); Column { Text(pkg,fontSize=12.sp); Text("AMBER • verify it is not needed before stopping",fontSize=10.sp,color=Color(0xFFFFC36B)) } } }
 }},confirmButton={TextButton(onClick={
  if(forceStopApps.isEmpty()){
   val n=port.toIntOrNull()
   if(host.isNotBlank() && n!=null){loadingApps=true;scope.launch{try{val r=withContext(Dispatchers.IO){(if(legacyTcp) AdbClient.connectTcp(host.trim(),n,key) else AdbClient.connectTls(host.trim(),n,key)).use{it.shell("dumpsys activity activities | grep -E 'mResumedActivity|topResumedActivity' | tail -1; pm list packages -3")}};val txt=r.stdoutText;foregroundPackage=Regex("(?:u0\\s+)?([A-Za-z0-9._]+)/(?:[A-Za-z0-9._$]+)").find(txt)?.groupValues?.get(1).orEmpty();forceStopApps=if(r.isSuccess)txt.lines().map{it.trim().removePrefix("package:")}.filter{it.matches(Regex("[A-Za-z0-9._]+"))}.filterNot{it==foregroundPackage || it in setOf("com.google.android.apps.tv.launcherx","com.spocky.projengmenu","com.android.tv.settings","com.google.android.tungsten.setupwraith")}.distinct().sorted() else emptyList();output=if(r.isSuccess)"Loaded ${forceStopApps.size} apps; foreground app and known launchers excluded." else "Could not load app list.";status=if(r.isSuccess)"App list ready" else "App list failed"}catch(t:Throwable){output=t.message?:"Unable to load apps";status="App list failed"}finally{loadingApps=false}}}
  } else if(selectedForceStop.isNotBlank()){customCommand="am force-stop $selectedForceStop";customConfirm=true;helpDialog=""}
 }){Text(if(forceStopApps.isEmpty())"Load apps" else "Continue")}},dismissButton={TextButton(onClick={helpDialog=""}){Text("Close")}})
 if(helpDialog=="adb") AlertDialog(onDismissRequest={helpDialog=""},title={Text("Custom ADB • command library")},text={Column(Modifier.heightIn(max=390.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
  Text("Select a ready-made command. Execute at your own risk.",fontSize=12.sp)
  val presets=listOf(
   Triple("Memory summary","RAM & swap • Memory • GREEN","grep -E '^(MemTotal|MemAvailable|SwapTotal|SwapFree):' /proc/meminfo"),
   Triple("Storage check","Free space • Internal storage • GREEN","df -h /data"),
   Triple("Installed apps","Third-party packages • Apps • GREEN","pm list packages -3"),
   Triple("Device details","Model and Android • System • GREEN","getprop ro.product.model; getprop ro.build.version.release; getprop ro.build.version.sdk"),
   Triple("Network interfaces","IP details • Connectivity • GREEN","ip addr show"),
   Triple("Battery status","Battery level • Power • GREEN","dumpsys battery"),
   Triple("Force-stop selected app","Stops one selected third-party app • Apps • AMBER",""),
   Triple("Restart TV","Reboots TV • System • RED","reboot")
  )
  presets.forEach{item->Column(Modifier.fillMaxWidth().background(Color(0xFF0A2038),RoundedCornerShape(10.dp)).clickable{
   when(item.first){"Force-stop selected app"->{helpDialog="force"};"Restart TV"->{helpDialog="";restartConfirm=true};else->{helpDialog="";run(item.third)}
  }}.padding(10.dp)){Text(item.first,fontWeight=FontWeight.Bold,fontSize=13.sp);Text(item.second,fontSize=11.sp,color=Color(0xFFBBD2E5));if(item.third.isNotBlank())Text(item.third,fontSize=9.sp,color=Teal,maxLines=2,overflow=TextOverflow.Ellipsis)}}
  OutlinedTextField(shellCommand,{shellCommand=it},label={Text("Custom command")},singleLine=true,modifier=Modifier.fillMaxWidth())
  Text("Custom commands are not vetted and may change settings or data.",fontSize=11.sp,color=Color(0xFFFFC36B))
 }},confirmButton={TextButton(onClick={if(shellCommand.isNotBlank()){customCommand=shellCommand.trim();customConfirm=true;helpDialog=""}}){Text("Review command")}},dismissButton={TextButton(onClick={helpDialog=""}){Text("Close")}})

}

@Composable private fun HomeActionCard(title:String,subtitle:String,icon:String,modifier:Modifier=Modifier,containerColor:Color=Color(0xFF102A43),borderColor:Color=Color(0xFF28516D),accentColor:Color=Teal,minHeight:androidx.compose.ui.unit.Dp=104.dp,onClick:()->Unit){ Card(onClick=onClick,modifier=modifier.heightIn(min=minHeight),shape=RoundedCornerShape(16.dp),colors=CardDefaults.cardColors(containerColor=containerColor),border=BorderStroke(1.dp,borderColor)){ Column(Modifier.fillMaxWidth().padding(12.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){Text(icon,fontSize=20.sp,color=accentColor);Text(title,fontSize=14.sp,fontWeight=FontWeight.Bold,color=Color.White);Text(subtitle,fontSize=11.sp,color=Color(0xFFB9D4EC))} } }
@Composable private fun PanelCard(title:String,subtitle:String,content:@Composable ColumnScope.()->Unit){ElevatedCard(modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(19.dp),colors=CardDefaults.elevatedCardColors(containerColor=Panel)){Column(Modifier.fillMaxWidth().padding(14.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){Text(title,fontSize=18.sp,fontWeight=FontWeight.Bold);Text(subtitle,fontSize=12.sp,color=Color(0xFFB6CBDC));content()}}}
@OptIn(ExperimentalFoundationApi::class)
 @Composable private fun RemoteButton(label:String,modifier:Modifier=Modifier,onLongClick:(()->Unit)?=null,onClick:()->Unit){
  Box(
   modifier=modifier.height(52.dp)
    .clip(RoundedCornerShape(13.dp))
    .background(Color(0xFF102A43))
    .border(1.dp,Color(0xFF35D8D0),RoundedCornerShape(13.dp))
    .combinedClickable(onClick=onClick,onLongClick=onLongClick),
   contentAlignment=Alignment.Center
  ){Text(label,fontSize=9.sp,maxLines=1,softWrap=false,overflow=TextOverflow.Clip,color=Color.White)}
 }
@Composable private fun Guide(title:String,desc:String,command:String,run:(String)->Unit,copy:(String)->Unit){Card(colors=CardDefaults.cardColors(containerColor=Color(0xFF183550)),shape=RoundedCornerShape(14.dp)){Column(Modifier.fillMaxWidth().padding(11.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){Text(title,fontWeight=FontWeight.Bold);Text(desc,fontSize=12.sp,color=Color.LightGray);Text(command,fontSize=10.sp,color=Teal);Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){Button(onClick={run(command)},modifier=Modifier.weight(1f)){Text("Run check")};OutlinedButton(onClick={copy(command)},modifier=Modifier.weight(1f)){Text("Copy command")}}}}}

@Composable private fun NeonPanel(title:String,subtitle:String,glow:Color,modifier:Modifier=Modifier,content:@Composable ColumnScope.()->Unit){
 Card(modifier=modifier,shape=RoundedCornerShape(20.dp),colors=CardDefaults.cardColors(containerColor=Color(0xFF102744)),border=BorderStroke(1.3.dp,glow)){
  Column(Modifier.fillMaxWidth().padding(10.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
   Text(title,fontWeight=FontWeight.ExtraBold,fontSize=16.sp,color=Color.White)
   Text(subtitle,fontSize=11.sp,color=Color(0xFFB9D4EC))
   content()
  }
 }
}
@Composable private fun HealthTile(title:String,desc:String,tint:Color,modifier:Modifier=Modifier,onClick:()->Unit){
 Card(onClick=onClick,modifier=modifier,shape=RoundedCornerShape(12.dp),colors=CardDefaults.cardColors(containerColor=Color(0xFF08283B)),border=BorderStroke(1.dp,tint.copy(alpha=.45f))){
  Column(Modifier.fillMaxWidth().padding(7.dp),verticalArrangement=Arrangement.spacedBy(3.dp)){Text(title,fontSize=12.sp,fontWeight=FontWeight.Bold,color=tint);Text(desc,fontSize=9.sp,color=Color(0xFFD4E4EF))}
 }
}
@Composable private fun HelpTile(icon:String,title:String,sub:String,tint:Color,modifier:Modifier=Modifier,onClick:()->Unit){
 Card(onClick=onClick,modifier=modifier.height(98.dp),shape=RoundedCornerShape(12.dp),colors=CardDefaults.cardColors(containerColor=Color(0xFF172E55)),border=BorderStroke(1.dp,tint.copy(alpha=.5f))){
  Column(Modifier.fillMaxSize().padding(4.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
   Text(icon,fontSize=21.sp,color=tint,fontWeight=FontWeight.Bold);Text(title,fontSize=10.sp,fontWeight=FontWeight.Bold,color=Color.White);Text(sub,fontSize=8.sp,color=Color(0xFFB9CBE1))
  }
 }
}
@Composable private fun QuickTile(title:String,sub:String,tint:Color,modifier:Modifier=Modifier,onClick:()->Unit){
 Card(onClick=onClick,modifier=modifier.height(76.dp),shape=RoundedCornerShape(11.dp),colors=CardDefaults.cardColors(containerColor=tint),border=BorderStroke(1.dp,Color.White.copy(alpha=.25f))){
  Column(Modifier.fillMaxSize().padding(4.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){Text(title,fontSize=9.sp,fontWeight=FontWeight.Bold,color=Color.White,maxLines=2,softWrap=true,textAlign=TextAlign.Center);Text(sub,fontSize=7.sp,color=Color.White,maxLines=2,textAlign=TextAlign.Center)}
 }
}
