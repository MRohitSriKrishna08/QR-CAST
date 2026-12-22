package app.qrcast

import android.app.*
import android.content.Context
import android.hardware.display.DisplayManager
import android.content.Intent
import android.media.projection.MediaProjection
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import okhttp3.*
import okio.ByteString
import org.json.JSONObject
import org.webrtc.*
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.TimeUnit

class CastService:Service(){
 private var displayListener:DisplayManager.DisplayListener?=null
 private var projectionData:Intent?=null;private var projectionResult=0;private var capturer:ScreenCapturerAndroid?=null;private var peer:PeerConnection?=null;private var socket:WebSocket?=null;private var factory:PeerConnectionFactory?=null;private var videoSource:VideoSource?=null;private var helper:SurfaceTextureHelper?=null;private var egl:EglBase?=null;private var sender:RtpSender?=null;private var ended=false;private var remoteDescriptionSet=false;private val pendingRemoteCandidates=mutableListOf<IceCandidate>();private val capturedFrames=AtomicLong(0)
 override fun onBind(intent:Intent?):IBinder?=null
 override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int{
  if(intent?.action=="STOP"){cleanup();stopSelf();return START_NOT_STICKY};if(intent==null)return START_NOT_STICKY
  createNotification();startForeground(44,notification());Log.i("QRCast","Foreground cast service started")
  try{val code=JSONObject(intent.getStringExtra("code")!!);val result=intent.getIntExtra("resultCode",0);val data=if(Build.VERSION.SDK_INT>=33)intent.getParcelableExtra("resultData",Intent::class.java) else @Suppress("DEPRECATION") intent.getParcelableExtra("resultData");startCast(code,result,data!!)}catch(e:Exception){Log.e("QRCast","Could not start screen capture",e);stopSelf()};return START_NOT_STICKY
 }
 private fun createNotification(){if(Build.VERSION.SDK_INT>=26){val nm=getSystemService(NotificationManager::class.java);nm.createNotificationChannel(NotificationChannel("casting","Screen casting",NotificationManager.IMPORTANCE_LOW))}}
 private fun notification()=NotificationCompat.Builder(this,"casting").setSmallIcon(android.R.drawable.ic_menu_view).setContentTitle("QR Cast is sharing your screen").setContentText("Tap Stop to end screen sharing").setOngoing(true).addAction(0,"Stop",PendingIntent.getService(this,5,Intent(this,CastService::class.java).setAction("STOP"),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)).build()
 override fun onTaskRemoved(rootIntent:Intent?){cleanup();stopSelf();super.onTaskRemoved(rootIntent)}
 override fun onDestroy(){cleanup();super.onDestroy()}
 private fun startCast(code:JSONObject,result:Int,data:Intent){
  projectionResult=result;projectionData=data
  val server=code.getString("server");val wsUrl=server.replaceFirst("https://","wss://").replaceFirst("http://","ws://")+"/signal"
  val client=OkHttpClient.Builder().pingInterval(20,TimeUnit.SECONDS).build()
  socket=client.newWebSocket(Request.Builder().url(wsUrl).build(),object:WebSocketListener(){
   override fun onOpen(webSocket:WebSocket,response:Response){Log.i("QRCast","Signaling socket opened; joining pairing session");send(JSONObject().put("type","join").put("sessionId",code.getString("sessionId")).put("secret",code.getString("secret")))}
   override fun onMessage(webSocket:WebSocket,text:String){try{val m=JSONObject(text);when(m.getString("type")){"joined"->{Log.i("QRCast","Pairing accepted; preparing WebRTC capture");setupPeer()};"answer"->{Log.i("QRCast","Browser SDP answer received");remoteDescriptionSet=false;peer?.setRemoteDescription(object:SdpAdapter(){override fun onSetSuccess(){Log.i("QRCast","Browser SDP answer applied");remoteDescriptionSet=true;pendingRemoteCandidates.forEach{peer?.addIceCandidate(it)};pendingRemoteCandidates.clear()}},SessionDescription(SessionDescription.Type.ANSWER,m.getString("sdp")))};"ice"->{val c=m.optJSONObject("candidate")?:return;val candidate=IceCandidate(c.optString("sdpMid"),c.optInt("sdpMLineIndex"),c.getString("candidate"));if(remoteDescriptionSet)peer?.addIceCandidate(candidate)else pendingRemoteCandidates.add(candidate)};"ended"->{Log.i("QRCast","Session ended by receiver");stopSelf()};"error"->{Log.e("QRCast","Signaling error: ${m.optString("message")}");stopSelf()}}}catch(e:Exception){Log.e("QRCast","Invalid signaling message",e)}}
   override fun onFailure(webSocket:WebSocket,t:Throwable,response:Response?){Log.e("QRCast","Signaling socket failed",t);stopSelf()}
  })
 }
 private fun send(o:JSONObject){socket?.send(o.toString())}
 private fun setupPeer(){
  egl=EglBase.create();PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(this).createInitializationOptions());factory=PeerConnectionFactory.builder().setVideoEncoderFactory(DefaultVideoEncoderFactory(egl!!.eglBaseContext,true,true)).setVideoDecoderFactory(DefaultVideoDecoderFactory(egl!!.eglBaseContext)).createPeerConnectionFactory()
  val ice=mutableListOf(PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer());if(BuildConfig.TURN_URL.isNotBlank())ice.add(PeerConnection.IceServer.builder(BuildConfig.TURN_URL).setUsername(BuildConfig.TURN_USERNAME).setPassword(BuildConfig.TURN_CREDENTIAL).createIceServer());val config=PeerConnection.RTCConfiguration(ice);config.sdpSemantics=PeerConnection.SdpSemantics.UNIFIED_PLAN;config.continualGatheringPolicy=PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
  peer=factory!!.createPeerConnection(config,object:PeerConnection.Observer{
   override fun onIceCandidate(c:IceCandidate){send(JSONObject().put("type","ice").put("candidate",JSONObject().put("candidate",c.sdp).put("sdpMid",c.sdpMid).put("sdpMLineIndex",c.sdpMLineIndex)))}
   override fun onConnectionChange(s:PeerConnection.PeerConnectionState){Log.i("QRCast","Peer connection state: $s");if(s==PeerConnection.PeerConnectionState.FAILED){send(JSONObject().put("type","state").put("state","failed"));stopSelf()}}
   override fun onSignalingChange(s:PeerConnection.SignalingState){};override fun onIceConnectionChange(s:PeerConnection.IceConnectionState){Log.i("QRCast","ICE connection state: $s")};override fun onIceConnectionReceivingChange(v:Boolean){};override fun onIceGatheringChange(s:PeerConnection.IceGatheringState){Log.i("QRCast","ICE gathering state: $s")};override fun onIceCandidatesRemoved(c:Array<out IceCandidate>){};override fun onAddStream(s:MediaStream){};override fun onRemoveStream(s:MediaStream){};override fun onDataChannel(d:DataChannel){};override fun onRenegotiationNeeded(){};override fun onAddTrack(r:RtpReceiver,ms:Array<out MediaStream>){};override fun onTrack(t: RtpTransceiver){}
  })
  videoSource=factory!!.createVideoSource(true);helper=SurfaceTextureHelper.create("ScreenCapture",egl!!.eglBaseContext);capturer=ScreenCapturerAndroid(projectionData!!,object:MediaProjection.Callback(){override fun onStop(){Log.w("QRCast","Android stopped MediaProjection");stopSelf()}});val sourceObserver=videoSource!!.capturerObserver;capturer!!.initialize(helper,applicationContext,object:CapturerObserver{override fun onCapturerStarted(success:Boolean){Log.i("QRCast","Screen capturer started: $success");sourceObserver.onCapturerStarted(success)};override fun onCapturerStopped(){Log.i("QRCast","Screen capturer stopped after ${capturedFrames.get()} frames");sourceObserver.onCapturerStopped()};override fun onFrameCaptured(frame:VideoFrame){val n=capturedFrames.incrementAndGet();if(n==1L||n%60L==0L)Log.i("QRCast","Screen capture delivered $n frames");sourceObserver.onFrameCaptured(frame)}});startCaptureAtCurrentDisplaySize();val displays=getSystemService(DisplayManager::class.java);displayListener=object:DisplayManager.DisplayListener{override fun onDisplayAdded(id:Int){};override fun onDisplayRemoved(id:Int){};override fun onDisplayChanged(id:Int){if(id==android.view.Display.DEFAULT_DISPLAY)startCaptureAtCurrentDisplaySize()}};displays.registerDisplayListener(displayListener,null)
  val track=factory!!.createVideoTrack("qrcast-screen",videoSource);sender=peer!!.addTrack(track,listOf("qrcast-stream"));sender?.parameters?.let{p->p.encodings.forEach{it.maxBitrateBps=900_000;it.maxFramerate=15};sender?.parameters=p}
  peer!!.createOffer(object:SdpAdapter(){override fun onCreateSuccess(s:SessionDescription){Log.i("QRCast","Phone offer created");peer?.setLocalDescription(object:SdpAdapter(){override fun onSetSuccess(){Log.i("QRCast","Phone local offer applied; sending offer to receiver");send(JSONObject().put("type","offer").put("sdp",s.description))}},s)}},MediaConstraints())
 }
 private fun startCaptureAtCurrentDisplaySize(){val metrics=android.util.DisplayMetrics();@Suppress("DEPRECATION") (getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager).defaultDisplay.getRealMetrics(metrics);val scale=minOf(1.0,1280.0/maxOf(metrics.widthPixels,metrics.heightPixels));val width=((metrics.widthPixels*scale).toInt()/2*2).coerceAtLeast(2);val height=((metrics.heightPixels*scale).toInt()/2*2).coerceAtLeast(2);Log.i("QRCast","Using display capture profile ${width}x${height} at 15 fps");if(capturer==null)return;try{if(capturedFrames.get()==0L)capturer!!.startCapture(width,height,15)else capturer!!.changeCaptureFormat(width,height,15)}catch(e:Exception){Log.e("QRCast","Could not update capture size after display rotation",e)}}
 private fun descObserver()=object:SdpAdapter(){override fun onSetSuccess(){}}
 private open class SdpAdapter:org.webrtc.SdpObserver{override fun onCreateSuccess(s:SessionDescription){};override fun onSetSuccess(){};override fun onCreateFailure(e:String){Log.e("QRCast","SDP creation failed: $e")};override fun onSetFailure(e:String){Log.e("QRCast","SDP application failed: $e")}}
 private fun cleanup(){if(ended)return;ended=true;displayListener?.let{getSystemService(DisplayManager::class.java).unregisterDisplayListener(it)};displayListener=null;try{send(JSONObject().put("type","stop"))}catch(_:Exception){};try{capturer?.stopCapture()}catch(_:Exception){};capturer?.dispose();capturer=null;peer?.close();peer?.dispose();peer=null;videoSource?.dispose();videoSource=null;helper?.dispose();helper=null;factory?.dispose();factory=null;egl?.release();egl=null;projectionData=null;socket?.close(1000,"Casting stopped");socket=null}
}

