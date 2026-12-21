package `in`.acertv.commander

import android.os.Bundle
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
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
import io.github.rhythmcache.adb.AdbClient
import io.github.rhythmcache.adb.FileKeyProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

private val Teal = Color(0xFF35D8D0)
private val Bg = Color(0xFF061426)
private val Panel = Color(0xFF102A43)
private data class TvApp(val name:String,val pkg:String)

class MainActivity : ComponentActivity() {
 override fun onCreate(savedInstanceState:Bundle?) {
  super.onCreate(savedInstanceState)
  val p=getSharedPreferences("tv",MODE_PRIVATE)
  setContent {
   MaterialTheme(colorScheme=darkColorScheme(primary=Teal,background=Bg,surface=Panel,onSurface=Color(0xFFEAF5FF),onBackground=Color.White)) {
    Dashboard(
     initialHost=p.getString("host","")?:"",
     initialPort=p.getString("connectPort","")?:"",
     initialPairPort=p.getString("pairPort","")?:"",
     save={h,pp,cp->p.edit().putString("host",h).putString("pairPort",pp).putString("connectPort",cp).apply()},
     keyFile=File(filesDir,"acer-tv-adbkey")
    )
   }
  }
 }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun Dashboard(initialHost:String,initialPort:String,initialPairPort:String,save:(String,String,String)->Unit,keyFile:File) {
 var host by remember{mutableStateOf(initialHost)}
 var port by remember{mutableStateOf(initialPort)}
 var pairPort by remember{mutableStateOf(initialPairPort)}
 var pin by remember{mutableStateOf("")}
 var expanded by remember{mutableStateOf(false)}
 var settings by remember{mutableStateOf(false)}
 var paired by remember{mutableStateOf(false)}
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
 val key= remember(keyFile){FileKeyProvider(keyFile)}
 val scope= rememberCoroutineScope()
 val clip= androidx.compose.ui.platform.LocalClipboardManager.current

 fun run(command:String) {
  if(busy)return
  val n=port.toIntOrNull()
  if(host.isBlank()||n==null){output="Add the TV address and connection port in Settings, or pair your TV first.";settings=true;return}
  busy=true;status="Running check…";save(host.trim(),pairPort.trim(),port.trim())
  scope.launch {
   try {
    val r=withContext(Dispatchers.IO){AdbClient.connectTls(host.trim(),n,key).use{it.shell(command)}}
    output=if(r.isSuccess)r.stdoutText.ifBlank{"Command completed successfully."} else "Command failed (${r.exitCode})\n${r.stderrText}"
    connected=r.isSuccess;status=if(r.isSuccess)"Connected" else "Command failed"
    if(r.isSuccess) { healthSummary=output.take(900); scrollState.animateScrollTo(scrollState.maxValue) }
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
    paired=r.isSuccess;output=if(r.isSuccess)"Pairing saved on this phone. Enter the separate connect port and run a check to connect." else "Pairing failed: ${r.exceptionOrNull()?.message}"
    status=if(r.isSuccess)"Paired" else "Pairing failed";pin=""
   }catch(t:Throwable){status="Pairing failed";output=t.message?: "Pairing error"}
   finally{busy=false}
  }
 }
 val context=androidx.compose.ui.platform.LocalContext.current
 DisposableEffect(context) {
  val nsd=context.getSystemService(Context.NSD_SERVICE) as NsdManager
  val resolving=mutableSetOf<String>()
  val attempted=mutableSetOf<String>()
  var discovery: NsdManager.DiscoveryListener? = null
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
    if(!serviceInfo.serviceType.contains("_adb-tls-connect",ignoreCase=true)) return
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
          AdbClient.connectTls(discoveredHost,discoveredPort,key).use {
           it.shell("free -h; echo STORAGE; df -h /data; echo DEVICE; getprop ro.product.model")
          }
         }
         if(r.isSuccess) {
          connected=true
          status="Connected • automatic Wi-Fi ADB"
          healthSummary=r.stdoutText
          output=r.stdoutText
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
   nsd.discoverServices("_adb-tls-connect._tcp.",NsdManager.PROTOCOL_DNS_SD,listener)
  } catch(_:Throwable) {
   status="Auto-discovery unavailable; use Settings for manual connection"
  }
  onDispose {
   try { discovery?.let { nsd.stopServiceDiscovery(it) } } catch(_:Throwable) {}
  }
 }
 Scaffold(
  containerColor=Bg,
  topBar={TopAppBar(
   title={Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
    Box(Modifier.size(46.dp).background(Color(0xFF073B69),RoundedCornerShape(13.dp)).border(1.dp,Color(0xFF19BCEB),RoundedCornerShape(13.dp)),contentAlignment=Alignment.Center){Text("✓",fontSize=31.sp,fontWeight=FontWeight.Black,color=Color(0xFF5BFA67))}
    Column{Text("TVPilot",fontWeight=FontWeight.ExtraBold,fontSize=27.sp,color=Color.White);Text("Control • Diagnose • Fix",fontSize=12.sp,color=Color(0xFFB8D9F5))}
   }},
   actions={IconButton(onClick={settings=!settings}){Text("⚙",fontSize=25.sp,color=Color.White)}},
   colors=TopAppBarDefaults.topAppBarColors(containerColor=Bg)
  )},
  bottomBar={NavigationBar(containerColor=Color(0xFF06152B),contentColor=Teal){
   NavigationBarItem(selected=!settings,onClick={settings=false},icon={Text("⌂",fontSize=23.sp)},label={Text("Home")},colors=NavigationBarItemDefaults.colors(selectedIconColor=Teal,selectedTextColor=Teal,indicatorColor=Color(0xFF0C3551)))
   NavigationBarItem(selected=settings,onClick={settings=true},icon={Text("⚙",fontSize=22.sp)},label={Text("Settings")},colors=NavigationBarItemDefaults.colors(selectedIconColor=Teal,selectedTextColor=Teal,indicatorColor=Color(0xFF0C3551)))
  }}
 ){pad->
  Column(Modifier.fillMaxSize().padding(pad).verticalScroll(scrollState).padding(horizontal=12.dp,vertical=7.dp),verticalArrangement=Arrangement.spacedBy(11.dp)){
   Card(colors=CardDefaults.cardColors(containerColor=Color(0xFF064B4A)),border=BorderStroke(1.5.dp,Color(0xFF20E7A2)),shape=RoundedCornerShape(22.dp),modifier=Modifier.fillMaxWidth()){
    Column(Modifier.fillMaxWidth().padding(horizontal=15.dp,vertical=13.dp)){
     Row(verticalAlignment=Alignment.CenterVertically){
      Box(Modifier.size(43.dp).background(Color(0xFF3CEB45),RoundedCornerShape(50)),contentAlignment=Alignment.Center){Text("✓",fontSize=29.sp,fontWeight=FontWeight.Black,color=Color(0xFF063B30))}
      Spacer(Modifier.width(12.dp))
      Column(Modifier.weight(1f)){Text(if(connected)"Your TV is connected" else "Connect your TV",fontSize=18.sp,fontWeight=FontWeight.Bold,color=Color.White);Text(if(host.isBlank())"Secure wireless ADB • Same Wi-Fi" else "$host  •  Android TV",fontSize=13.sp,color=Color(0xFFB6D5DD))}
      TextButton(onClick={expanded=!expanded}){Text(if(expanded)"⌃" else "Details",color=Teal)}
     }
     if(expanded){HorizontalDivider(color=Color(0xFF287E7D));Spacer(Modifier.height(5.dp));Text("IP: ${host.ifBlank{"Not set"}}     Connect port: ${port.ifBlank{"Not set"}}     Pairing port: ${pairPort.ifBlank{"Not set"}}",fontSize=12.sp,color=Color.White);Text("Enable Wireless debugging on the TV and approve secure pairing. TVPilot cannot enable it silently.",fontSize=11.sp,color=Color(0xFFBBD6E4))}
    }
   }
   if(settings){
    PanelCard("Connection settings","Wireless ADB discovery • manual fallback available"){
     OutlinedTextField(host,{host=it},label={Text("TV IP address")},singleLine=true,modifier=Modifier.fillMaxWidth())
     Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){OutlinedTextField(pairPort,{pairPort=it.filter(Char::isDigit)},label={Text("Pairing port")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),modifier=Modifier.weight(1f));OutlinedTextField(port,{port=it.filter(Char::isDigit)},label={Text("Connect port")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),modifier=Modifier.weight(1f))}
     OutlinedTextField(pin,{pin=it.filter(Char::isDigit).take(6)},label={Text("6-digit pairing code")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.NumberPassword),modifier=Modifier.fillMaxWidth())
     Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){Button(onClick={pairTv()},enabled=!busy,modifier=Modifier.weight(1f)){Text("Pair TV")};Button(onClick={run("getprop ro.product.model; getprop ro.build.version.release")},enabled=!busy,modifier=Modifier.weight(1f)){Text("Connect / Test")}}
    }
    PanelCard("About TVPilot","Your TV. Your control.") {
     Text("Version 0.5.1",fontSize=14.sp,fontWeight=FontWeight.Bold,color=Teal)
     Text("A free phone companion for guided Android TV diagnostics and user-approved wireless ADB commands.",fontSize=13.sp)
     Text("Created by Sandeep Chandiok",fontSize=12.sp,fontWeight=FontWeight.SemiBold)
     Text("Development and technical assistance by ChatGPT",fontSize=12.sp,color=Color(0xFFB9D4EC))
     Text("Safety first: Green checks are read-only or verified low-risk. Amber actions require an explanation and your approval. Red actions require step-by-step confirmation.",fontSize=12.sp,color=Color(0xFFB9D4EC))
     Text("TVPilot guides you. You stay in control of every change.",fontSize=12.sp,color=Teal)
    }
   } else {
    Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
     NeonPanel("Remote Control","Control your TV with ease",Color(0xFF159BEF),Modifier.fillMaxWidth()){
      Row(horizontalArrangement=Arrangement.spacedBy(5.dp)){
       RemoteButton("Vol −",Modifier.weight(1f)){run("input keyevent 25")}
       RemoteButton("Vol +",Modifier.weight(1f)){run("input keyevent 24")}
       RemoteButton("Home",Modifier.weight(1f)){run("input keyevent 3")}
       RemoteButton("Back",Modifier.weight(1f)){run("input keyevent 4")}
      }
      Row(horizontalArrangement=Arrangement.spacedBy(5.dp)){
       RemoteButton("Apps",Modifier.weight(1f)){run("input keyevent 3")}
       RemoteButton("Power",Modifier.weight(1f)){restartConfirm=true}
       RemoteButton("Restart",Modifier.weight(1f)){restartConfirm=true}
       RemoteButton("More",Modifier.weight(1f)){settings=true}
      }
     }
     NeonPanel("TV Health","Check & monitor your TV",Color(0xFF20D9C9),Modifier.fillMaxWidth()){
      Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
       HealthTile("▦ RAM","Tap to read memory",Color(0xFF4CE8B4),Modifier.weight(1f)){run("free -h")}
       HealthTile("▤ Storage","Check free space",Color(0xFF37D9E7),Modifier.weight(1f)){run("df -h /data")}
      }
      Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
       HealthTile("ⓘ Device","Android version",Color(0xFF48DCD2),Modifier.weight(1f)){run("getprop ro.product.manufacturer; getprop ro.product.model; getprop ro.build.version.release; getprop ro.build.version.sdk")}
       HealthTile("ᛒ Bluetooth","Service status",Color(0xFF4CE8B4),Modifier.weight(1f)){run("dumpsys bluetooth_manager")}
      }
     }
    }
    NeonPanel("Help & Command Centre","Find solutions and run ADB commands • View All",Color(0xFF9C70FF),Modifier.fillMaxWidth()){
      Row(horizontalArrangement=Arrangement.spacedBy(5.dp)){
       HelpTile("⚠","Memory","RAM check",Color(0xFFFFC32B),Modifier.weight(1f)){run("free -h; echo 'TOP PROCESSES'; top -b -n 1 | head -n 15")}
       HelpTile("▤","Clear Cache","Safe",Color(0xFF38C9FF),Modifier.weight(1f)){run("pm trim-caches 1G")}
       HelpTile("▦","Force Stop","Choose app",Color(0xFFB77BFF),Modifier.weight(1f)){output="Force Stop is an AMBER action. Select a specific app in Manage Apps before proceeding.";resultsExpanded=true}
       HelpTile("⚙","Check System","Read-only",Color(0xFF4CE8B4),Modifier.weight(1f)){run("getprop ro.product.model; getprop ro.build.version.release; df -h /data; free -h")}
       HelpTile("›_","Custom ADB","Command",Color(0xFF67C8FF),Modifier.weight(1f)){resultsExpanded=true}
      }
      Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
       Card(modifier=Modifier.weight(1f).clickable{resultsExpanded=!resultsExpanded},shape=RoundedCornerShape(13.dp),colors=CardDefaults.cardColors(containerColor=Color(0xFF06172B)),border=BorderStroke(1.dp,Color(0xFF287AA4))){
        Row(Modifier.fillMaxWidth().padding(10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
         Text("›",fontSize=23.sp,fontWeight=FontWeight.Bold,color=Color(0xFF39E89A))
         Text(if(output=="Your TV results will appear here.")"Results will appear here…" else output.lines().firstOrNull().orEmpty().take(64),fontSize=11.sp,color=Color(0xFFD4E5F5),modifier=Modifier.weight(1f),maxLines=1)
        }
       }
       OutlinedButton(onClick={clip.setText(androidx.compose.ui.text.AnnotatedString(output))}){Text("▢ Copy",fontSize=11.sp)}
      }
      if(resultsExpanded){
       Text("Latest Results • $status",fontSize=12.sp,fontWeight=FontWeight.Bold,color=Teal)
       Text(output,fontSize=11.sp,color=Color(0xFFD4E5F5),modifier=Modifier.fillMaxWidth().heightIn(min=30.dp))
       OutlinedTextField(shellCommand,{shellCommand=it},label={Text("ADB shell command")},placeholder={Text("Enter a command to run on your TV")},singleLine=true,modifier=Modifier.fillMaxWidth())
       Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
        Button(onClick={if(shellCommand.isNotBlank()){customCommand=shellCommand.trim();customConfirm=true}},enabled=!busy && shellCommand.isNotBlank(),modifier=Modifier.weight(1f)){Text("Run in TVPilot")}
        OutlinedButton(onClick={clip.setText(androidx.compose.ui.text.AnnotatedString(output))}){Text("Copy results")}
       }
      }
     }
    NeonPanel("Quick Actions","Common tasks, one tap",Color(0xFF258DDA),Modifier.fillMaxWidth()){
      Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
       QuickTile("Clean TV","Cache only",Color(0xFF087C65),Modifier.weight(1f)){run("pm trim-caches 1G")}
       QuickTile("Restart TV","Requires approval",Color(0xFF79521B),Modifier.weight(1f)){restartConfirm=true}
       QuickTile("Connectivity","Check ADB",Color(0xFF075C8B),Modifier.weight(1f)){run("getprop ro.product.model; getprop ro.build.version.release")}
       QuickTile("Manage Apps","View installed",Color(0xFF54328A),Modifier.weight(1f)){run("pm list packages -3 | sort")}
      }
     }

   }
   Spacer(Modifier.height(5.dp))
  }
 }
 if(restartConfirm)AlertDialog(onDismissRequest={restartConfirm=false},title={Text("Restart TV?")},text={Text("This reboots the television. Continue only if you are sure.")},confirmButton={TextButton(onClick={restartConfirm=false;run("reboot")}){Text("Restart")}},dismissButton={TextButton(onClick={restartConfirm=false}){Text("Cancel")}})
 if(customConfirm)AlertDialog(onDismissRequest={customConfirm=false},title={Text("Run this command?")},text={Text("Custom commands can change your TV. Run only commands you understand.\n\n$customCommand")},confirmButton={TextButton(onClick={customConfirm=false;run(customCommand)}){Text("Run command")}},dismissButton={TextButton(onClick={customConfirm=false}){Text("Cancel")}})
}

@Composable private fun PanelCard(title:String,subtitle:String,content:@Composable ColumnScope.()->Unit){ElevatedCard(modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(19.dp),colors=CardDefaults.elevatedCardColors(containerColor=Panel)){Column(Modifier.fillMaxWidth().padding(14.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){Text(title,fontSize=18.sp,fontWeight=FontWeight.Bold);Text(subtitle,fontSize=12.sp,color=Color(0xFFB6CBDC));content()}}}
@Composable private fun RemoteButton(label:String,modifier:Modifier=Modifier,onClick:()->Unit){OutlinedButton(onClick=onClick,modifier=modifier.height(52.dp),shape=RoundedCornerShape(13.dp),contentPadding=PaddingValues(horizontal=1.dp,vertical=4.dp)){Text(label,fontSize=9.sp,maxLines=1,softWrap=false,overflow=TextOverflow.Clip)}}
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
