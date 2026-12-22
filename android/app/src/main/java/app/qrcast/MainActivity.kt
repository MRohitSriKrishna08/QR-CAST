package app.qrcast

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.integration.android.IntentIntegrator
import org.json.JSONObject

class MainActivity : ComponentActivity() {
    private val dark=Color(0xFF0B0A13); private val purple=Color(0xFF9C83FF)
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); setContent { Screen() } }
    @Composable private fun Screen() {
        var state by remember { mutableStateOf("Ready to connect") }; var error by remember { mutableStateOf("") }
        val capture=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if(result.resultCode==Activity.RESULT_OK && result.data!=null){val permissionData=result.data!!;val i=Intent(this,CastService::class.java).putExtra("code",pendingCode.toString()).putExtra("resultCode",result.resultCode).putExtra("resultData",permissionData);startForegroundService(i);state="Waiting for browser…"}else{state="Ready to connect";error="Screen sharing permission is required to cast."}
        }
        val scan=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val raw=IntentIntegrator.parseActivityResult(result.resultCode,result.data)?.contents
            if(raw!=null) try { val obj=JSONObject(raw); require(obj.getInt("v")==2);pendingCode=obj; val uri=android.net.Uri.parse(obj.getString("server"));val host=uri.host?.lowercase()?:"";val privateHost=host=="localhost"||host=="127.0.0.1"||host.startsWith("10.")||host.startsWith("192.168.")||Regex("^172\\.(1[6-9]|2[0-9]|3[01])\\..+").matches(host);require(uri.scheme=="https"||(uri.scheme=="http"&&privateHost));state="Confirm screen sharing";capture.launch(android.media.projection.MediaProjectionManager::class.java.let { getSystemService(it).createScreenCaptureIntent() }) } catch(e:Exception){error="That QR code is not a valid QR Cast pairing code.";state="Ready to connect"}
        }
        MaterialTheme(colorScheme=darkColorScheme(primary=purple,background=dark,surface=Color(0xFF171521))) {
            Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF141126),dark))),horizontalAlignment=Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth().padding(horizontal=24.dp,vertical=22.dp),verticalAlignment=Alignment.CenterVertically){Text("◈",color=purple,fontSize=27.sp);Text("  QR CAST",fontWeight=FontWeight.Bold,letterSpacing=2.sp);Spacer(Modifier.weight(1f));Text("2.0",color=Color.LightGray,fontSize=12.sp)}
                Spacer(Modifier.weight(1f));Text("SCAN. CONNECT. CAST.",color=purple,letterSpacing=2.sp,fontSize=11.sp,fontWeight=FontWeight.Bold);Spacer(Modifier.height(18.dp));Text(if(state=="Ready to connect")"Your screen,\non the big screen." else state,color=Color.White,fontSize=31.sp,fontWeight=FontWeight.SemiBold,lineHeight=39.sp)
                Spacer(Modifier.height(14.dp));Text("Mirror your Android screen to a browser\nwith a private, direct connection.",color=Color(0xFFAAA7BA),fontSize=14.sp,lineHeight=22.sp)
                Spacer(Modifier.height(36.dp));Button(onClick={error="";val intent=IntentIntegrator(this@MainActivity).setDesiredBarcodeFormats(IntentIntegrator.QR_CODE).setPrompt("Scan the QR Cast code on your computer").setBeepEnabled(false).setOrientationLocked(true).createScanIntent();scan.launch(intent)},shape=RoundedCornerShape(14.dp),modifier=Modifier.fillMaxWidth().padding(horizontal=28.dp).height(56.dp)){Text("Scan QR code",fontWeight=FontWeight.SemiBold,fontSize=16.sp)}
                if(state!="Ready to connect") { Spacer(Modifier.height(14.dp));OutlinedButton(onClick={stopService(Intent(this@MainActivity,CastService::class.java));state="Ready to connect"},modifier=Modifier.fillMaxWidth().padding(horizontal=28.dp).height(52.dp),shape=RoundedCornerShape(14.dp)){Text("Stop casting",color=Color(0xFFFFA8B2))} }
                if(error.isNotEmpty()){Spacer(Modifier.height(15.dp));Text(error,color=Color(0xFFFFA8B2),fontSize=12.sp)}
                Spacer(Modifier.height(25.dp));Text("Screen sharing starts only after your approval.",color=Color(0xFF777487),fontSize=11.sp);Spacer(Modifier.weight(1f))
            }
        }
    }
    companion object { lateinit var pendingCode:JSONObject }
}
