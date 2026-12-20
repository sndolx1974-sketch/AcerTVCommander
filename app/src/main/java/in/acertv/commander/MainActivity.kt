package `in`.acertv.commander

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.rhythmcache.adb.AdbClient
import io.github.rhythmcache.adb.FileKeyProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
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

@OptIn(ExperimentalMaterial3Api::class)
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
 Scaffold(
  containerColor=Bg,
  topBar={TopAppBar(title={Column{Text("TVPilot",fontWeight=FontWeight.ExtraBold,fontSize=25.sp);Text("CONTROL • DIAGNOSE • FIX",fontSize=10.sp,color=Teal,letterSpacing=1.2.sp)}},actions={IconButton(onClick={settings=!settings}){Text("⚙",fontSize=24.sp)}},colors=TopAppBarDefaults.topAppBarColors(containerColor=Bg))},
  bottomBar={NavigationBar(containerColor=Panel){NavigationBarItem(selected=!settings,onClick={settings=false},icon={Text("⌂")},label={Text("Home")});NavigationBarItem(selected=settings,onClick={settings=true},icon={Text("⚙")},label={Text("Settings")})}}
 ){pad->
  Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal=14.dp, vertical=8.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
   Card(colors=CardDefaults.cardColors(containerColor=Color(0xFF064B4B)),border=BorderStroke(1.dp,Teal),shape=RoundedCornerShape(20.dp),modifier=Modifier.fillMaxWidth()) {
    Column(Modifier.fillMaxWidth().clickableNoop().padding(15.dp)) {
     Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween,modifier=Modifier.fillMaxWidth()){
      Column(Modifier.weight(1f)){Text(if(connected)"✓  Your TV is connected" else "Connect your TV",fontWeight=FontWeight.Bold,fontSize=19.sp);Text(if(host.isBlank())"Same Wi-Fi • Secure wireless ADB" else "$host  •  ${if(connected)"Connected" else status}",color=Color(0xFFB9D9E6),fontSize=13.sp)}
      TextButton(onClick={expanded=!expanded}){Text(if(expanded)"Hide" else "Details")}
     }
     if(expanded){Text("IP address: ${host.ifBlank{"Not set"}}",fontSize=13.sp);Text("Connect port: ${port.ifBlank{"Not set"}}",fontSize=13.sp);Text("Pairing port: ${pairPort.ifBlank{"Not set"}}",fontSize=13.sp);Text("Wireless debugging must be enabled on the TV. Android requires user-approved pairing.",fontSize=12.sp,color=Color.LightGray)}
    }
   }
   if(settings){
    PanelCard("Connection settings","Manual details are an advanced fallback. Android does not let apps silently enable debugging.") {
     OutlinedTextField(host,{host=it},label={Text("TV IP address")},singleLine=true,modifier=Modifier.fillMaxWidth())
     Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){OutlinedTextField(pairPort,{pairPort=it.filter(Char::isDigit)},label={Text("Pairing port")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),modifier=Modifier.weight(1f));OutlinedTextField(port,{port=it.filter(Char::isDigit)},label={Text("Connect port")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),modifier=Modifier.weight(1f))}
     OutlinedTextField(pin,{pin=it.filter(Char::isDigit).take(6)},label={Text("6-digit pairing code")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.NumberPassword),modifier=Modifier.fillMaxWidth())
     Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){Button(onClick={pairTv()},enabled=!busy,modifier=Modifier.weight(1f)){Text("Pair TV")};Button(onClick={run("getprop ro.product.model; getprop ro.build.version.release")},enabled=!busy,modifier=Modifier.weight(1f)){Text("Connect / Test")}}
    }
    PanelCard("About TVPilot","Created and owned by Sandeep Chandiok, with development and technical assistance from ChatGPT."){Text("TVPilot is a phone companion. It guides checks and sends approved commands over your TV's wireless ADB connection.")}
   } else {
    PanelCard("Remote Control","Everyday TV controls in one place"){
     Row(horizontalArrangement=Arrangement.spacedBy(7.dp)){RemoteButton("Vol −",Modifier.weight(1f)){run("input keyevent 25")};RemoteButton("Vol +",Modifier.weight(1f)){run("input keyevent 24")};RemoteButton("⌂ Home",Modifier.weight(1f)){run("input keyevent 3")};RemoteButton("Back",Modifier.weight(1f)){run("input keyevent 4")}}
     Row(horizontalArrangement=Arrangement.spacedBy(7.dp)){RemoteButton("↑",Modifier.weight(1f)){run("input keyevent 19")};RemoteButton("↓",Modifier.weight(1f)){run("input keyevent 20")};RemoteButton("←",Modifier.weight(1f)){run("input keyevent 21")};RemoteButton("→",Modifier.weight(1f)){run("input keyevent 22")};RemoteButton("OK",Modifier.weight(1f)){run("input keyevent 66")}}
     Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){RemoteButton("Apps",Modifier.weight(1f)){run("input keyevent 3")};RemoteButton("Restart TV",Modifier.weight(1f)){restartConfirm=true}}
    }
    PanelCard("TV Health","Run a check and see its result below"){
     Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){RemoteButton("RAM",Modifier.weight(1f)){run("free -h")};RemoteButton("Storage",Modifier.weight(1f)){run("df -h")};RemoteButton("Device info",Modifier.weight(1f)){run("getprop ro.product.manufacturer; getprop ro.product.model; getprop ro.build.version.release; getprop ro.build.version.sdk")}}
     RemoteButton("Bluetooth status",Modifier.fillMaxWidth()){run("dumpsys bluetooth_manager")}
    }
    PanelCard("Help & Command Centre","Choose a problem. Run its read-only ADB check inside TVPilot or copy the command."){
     Guide("Slow or freezing TV","Checks RAM and the busiest processes.","free -h; echo 'TOP PROCESSES'; top -b -n 1 | head -n 15",{run(it)},{clip.setText(androidx.compose.ui.text.AnnotatedString(it))})
     Guide("App stuck installing","Reads active package-install sessions; does not cancel installation.","dumpsys package | grep -A 18 'Active install sessions'",{run(it)},{clip.setText(androidx.compose.ui.text.AnnotatedString(it))})
     Guide("Storage or USB issue","Lists free space and mounted volumes; does not format or change storage.","df -h; echo 'VOLUMES'; sm list-volumes all",{run(it)},{clip.setText(androidx.compose.ui.text.AnnotatedString(it))})
     Guide("Bluetooth pairing issue","Reads Bluetooth service state without changing settings.","dumpsys bluetooth_manager",{run(it)},{clip.setText(androidx.compose.ui.text.AnnotatedString(it))})
     Guide("Home screen / launcher issue","Identifies the current Home handler; does not change it.","cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME",{run(it)},{clip.setText(androidx.compose.ui.text.AnnotatedString(it))})
     OutlinedTextField(customCommand,{customCommand=it},label={Text("Advanced custom ADB command")},modifier=Modifier.fillMaxWidth(),minLines=2)
     Button(onClick={customConfirm=true},enabled=!busy&&customCommand.isNotBlank(),modifier=Modifier.fillMaxWidth()){Text("Review & run custom command")}
    }
    PanelCard("Results","Latest response from your TV"){
     Row(verticalAlignment=Alignment.CenterVertically){Text(status,fontWeight=FontWeight.Bold,color=Teal);if(busy){Spacer(Modifier.width(10.dp));CircularProgressIndicator(Modifier.size(18.dp),strokeWidth=2.dp)}}
     Text(output,fontSize=12.sp,color=Color(0xFFD1E2EF))
     Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){OutlinedButton(onClick={clip.setText(androidx.compose.ui.text.AnnotatedString(output))},modifier=Modifier.weight(1f)){Text("Copy result")};OutlinedButton(onClick={clip.setText(androidx.compose.ui.text.AnnotatedString(output))},modifier=Modifier.weight(1f)){Text("Copy output")}}
    }
    PanelCard("Quick Actions","Only verified safe actions will be one-tap"){
     Text("Cache cleaning and app-management actions will be enabled only after TV-specific safety checks are implemented. No app data is cleared and no packages are removed in this build.",fontSize=12.sp,color=Color.LightGray)
    }
   }
   Spacer(Modifier.height(8.dp))
  }
 }
 if(restartConfirm)AlertDialog(onDismissRequest={restartConfirm=false},title={Text("Restart TV?")},text={Text("This reboots the television. Continue only if you are sure.")},confirmButton={TextButton(onClick={restartConfirm=false;run("reboot")}){Text("Restart")}},dismissButton={TextButton(onClick={restartConfirm=false}){Text("Cancel")}})
 if(customConfirm)AlertDialog(onDismissRequest={customConfirm=false},title={Text("Run this command?")},text={Text("Custom commands can change your TV. Run only commands you understand.\n\n$customCommand")},confirmButton={TextButton(onClick={customConfirm=false;run(customCommand)}){Text("Run command")}},dismissButton={TextButton(onClick={customConfirm=false}){Text("Cancel")}})
}

@Composable private fun PanelCard(title:String,subtitle:String,content:@Composable ColumnScope.()->Unit){ElevatedCard(modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(19.dp),colors=CardDefaults.elevatedCardColors(containerColor=Panel)){Column(Modifier.fillMaxWidth().padding(14.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){Text(title,fontSize=18.sp,fontWeight=FontWeight.Bold);Text(subtitle,fontSize=12.sp,color=Color(0xFFB6CBDC));content()}}}
@Composable private fun RemoteButton(label:String,modifier:Modifier=Modifier,onClick:()->Unit){OutlinedButton(onClick=onClick,modifier=modifier.heightIn(min=48.dp),shape=RoundedCornerShape(13.dp),contentPadding=PaddingValues(6.dp)){Text(label,fontSize=12.sp)}}
@Composable private fun Guide(title:String,desc:String,command:String,run:(String)->Unit,copy:(String)->Unit){Card(colors=CardDefaults.cardColors(containerColor=Color(0xFF183550)),shape=RoundedCornerShape(14.dp)){Column(Modifier.fillMaxWidth().padding(11.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){Text(title,fontWeight=FontWeight.Bold);Text(desc,fontSize=12.sp,color=Color.LightGray);Text(command,fontSize=10.sp,color=Teal);Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){Button(onClick={run(command)},modifier=Modifier.weight(1f)){Text("Run check")};OutlinedButton(onClick={copy(command)},modifier=Modifier.weight(1f)){Text("Copy command")}}}}}
