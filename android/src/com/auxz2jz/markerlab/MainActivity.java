package com.auxz2jz.markerlab;
import android.Manifest;
import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.ImageFormat;
import android.hardware.camera2.*;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.Image;
import android.media.ImageReader;
import android.net.Uri;
import android.os.*;
import android.util.Size;
import android.view.*;
import android.webkit.*;
import android.widget.FrameLayout;
import org.json.JSONObject;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

public final class MainActivity extends Activity {
  static final String ORIGIN="https://markerlab.local";
  static final int CAMERA_PERMISSION=42, PICK=43, SAVE=44;
  WebView web; FrameLayout root; View fullscreen; WebChromeClient.CustomViewCallback fullCallback;
  HandlerThread thread; Handler worker; CameraDevice device; CameraCaptureSession capture; ImageReader reader; CaptureRequest.Builder request;
  volatile FramePacket frame; volatile int sensorOrientation=90, displayDegrees=0; volatile int activeToken=-1;
  int pendingPermission=-1; boolean flashAvailable, torchRequested; final AtomicInteger sequence=new AtomicInteger();
  CameraControls caps; CameraControls.Config current; int configSerial; String configId="initial";
  long lastTelemetryAt; int lastIso=100; long lastExposureNs=5000000L;
  boolean ready; StereoProbe probe;
  ValueCallback<Uri[]> picker; String pendingReport,pendingReportId;
  boolean foreground; String lastNativeFailure="";
  @Override public void onCreate(Bundle state){super.onCreate(state);
    getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    thread=new HandlerThread("MarkerCamera");thread.start();worker=new Handler(thread.getLooper());
    root=new FrameLayout(this);web=new WebView(this);root.addView(web,new FrameLayout.LayoutParams(-1,-1));setContentView(root);
    WebSettings s=web.getSettings();s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);
    s.setAllowFileAccess(false);s.setAllowContentAccess(true);s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
    s.setMediaPlaybackRequiresUserGesture(false);s.setSupportMultipleWindows(false);
    WebView.setWebContentsDebuggingEnabled(false);
    web.addJavascriptInterface(new Bridge(),"AndroidMarker");
    web.setWebViewClient(new WebViewClient(){
      @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return !r.getUrl().toString().equals(ORIGIN+"/index.html");}
      @Override public WebResourceResponse shouldInterceptRequest(WebView view,WebResourceRequest req){
        Uri u=req.getUrl();
        if(!"https".equals(u.getScheme())||!"markerlab.local".equals(u.getHost()))return response("text/plain",403,"Blocked",new byte[0]);
        if("/index.html".equals(u.getPath()))try {return new WebResourceResponse("text/html","UTF-8",getAssets().open("index.html"));}catch(IOException e){return response("text/plain",500,"Asset error",new byte[0]);}
        if("/frame".equals(u.getPath())){
          try {int token=Integer.parseInt(u.getQueryParameter("token")),after=Integer.parseInt(u.getQueryParameter("after")),edge=Integer.parseInt(u.getQueryParameter("edge"));
            FramePacket f=frame;if(token!=activeToken||f==null||f.sequence<=after)return response("application/octet-stream",200,"OK",new byte[0]);
            int rot=(sensorOrientation-displayDegrees+360)%360;
            return response("application/octet-stream",200,"OK",f.encode(Math.max(480,Math.min(1280,edge)),rot));
          }catch(Exception e){return response("text/plain",500,"Frame error",new byte[0]);}
        }
        return response("text/plain",404,"Not found",new byte[0]);
      }
    });
    web.setWebChromeClient(new WebChromeClient(){
      @Override public void onPermissionRequest(PermissionRequest r){r.deny();}
      @Override public boolean onShowFileChooser(WebView view,ValueCallback<Uri[]> callback,FileChooserParams params){
        if(picker!=null)picker.onReceiveValue(null);picker=callback;
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"image/*","video/*"});
        try{startActivityForResult(i,PICK);return true;}catch(Exception e){picker.onReceiveValue(null);picker=null;return true;}
      }
      @Override public void onShowCustomView(View view,CustomViewCallback callback){
        if(fullscreen!=null){callback.onCustomViewHidden();return;}fullscreen=view;fullCallback=callback;web.setVisibility(View.GONE);root.addView(view,new FrameLayout.LayoutParams(-1,-1));getWindow().getDecorView().setSystemUiVisibility(5894);
      }
      @Override public void onHideCustomView(){hideFullscreen();}
    });
    updateRotation(); web.loadUrl(ORIGIN+"/index.html");
  }
  static WebResourceResponse response(String mime,int status,String reason,byte[] data){return new WebResourceResponse(mime,null,status,reason,Collections.singletonMap("Cache-Control","no-store"),new ByteArrayInputStream(data));}
  void js(String script){runOnUiThread(()->{if(web!=null)web.evaluateJavascript(script,null);});}
  static JSONObject obj(Object... pairs){JSONObject j=new JSONObject();try{for(int i=0;i<pairs.length;i+=2)j.put((String)pairs[i],pairs[i+1]);}catch(Exception ignored){}return j;}
  void event(String type,int token,JSONObject data){js("window.nativeCameraEvent&&window.nativeCameraEvent("+JSONObject.quote(type)+","+token+","+data+")");}
  void fail(int token,String code,Exception e){if(token!=activeToken)return;lastNativeFailure=code;event("error",token,obj("code",code,"detail",e==null?"":e.getClass().getSimpleName()));closeCamera();}
  void updateRotation(){int r=getWindowManager().getDefaultDisplay().getRotation();displayDegrees=r==Surface.ROTATION_90?90:r==Surface.ROTATION_180?180:r==Surface.ROTATION_270?270:0;}
  @Override public void onConfigurationChanged(Configuration c){super.onConfigurationChanged(c);updateRotation();js("window.nativeOrientation&&window.nativeOrientation("+displayDegrees+")");}
  @Override public void onResume(){super.onResume();foreground=true;updateRotation();}
  @Override public void onPause(){foreground=false;if(pendingPermission<0){js("window.nativePaused&&window.nativePaused()");worker.post(()->{if(probe!=null)probe.cancel();closeCamera();});}super.onPause();}
  @Override public void onDestroy(){worker.post(()->{if(probe!=null)probe.cancel();closeCamera();thread.quitSafely();});if(web!=null){web.removeJavascriptInterface("AndroidMarker");web.destroy();web=null;}super.onDestroy();}
  void hideFullscreen(){if(fullscreen!=null){root.removeView(fullscreen);fullscreen=null;web.setVisibility(View.VISIBLE);getWindow().getDecorView().setSystemUiVisibility(0);if(fullCallback!=null)fullCallback.onCustomViewHidden();fullCallback=null;}}
  @Override public void onBackPressed(){if(fullscreen!=null)hideFullscreen();else super.onBackPressed();}
  void start(int token){if(!foreground){event("error",token,obj("code","ACTIVITY_NOT_FOREGROUND"));return;}if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){pendingPermission=token;requestPermissions(new String[]{Manifest.permission.CAMERA},CAMERA_PERMISSION);}else worker.post(()->openCamera(token));}
  @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(r==CAMERA_PERMISSION){int token=pendingPermission;pendingPermission=-1;if(token<0)return;if(g.length>0&&g[0]==PackageManager.PERMISSION_GRANTED)worker.post(()->openCamera(token));else event("error",token,obj("code","CAMERA_PERMISSION_DENIED"));}}
  void closeCamera(){activeToken=-1;frame=null;torchRequested=false;ready=false;configSerial++;caps=null;current=null;try{if(capture!=null)capture.close();}catch(Exception ignored){}capture=null;try{if(device!=null)device.close();}catch(Exception ignored){}device=null;try{if(reader!=null)reader.close();}catch(Exception ignored){}reader=null;request=null;}
  @SuppressWarnings("MissingPermission") void openCamera(int token){if(probe!=null)probe.cancel();closeCamera();activeToken=token;try{
    CameraManager mgr=(CameraManager)getSystemService(CAMERA_SERVICE);String chosen=null;CameraCharacteristics ch=null;
    for(String id:mgr.getCameraIdList()){CameraCharacteristics cc=mgr.getCameraCharacteristics(id);if(!Objects.equals(cc.get(CameraCharacteristics.LENS_FACING),CameraCharacteristics.LENS_FACING_BACK))continue;if(chosen==null||Boolean.TRUE.equals(cc.get(CameraCharacteristics.FLASH_INFO_AVAILABLE))){chosen=id;ch=cc;if(Boolean.TRUE.equals(cc.get(CameraCharacteristics.FLASH_INFO_AVAILABLE)))break;}}
    if(chosen==null||ch==null)throw new IllegalStateException("No rear camera");
    flashAvailable=Boolean.TRUE.equals(ch.get(CameraCharacteristics.FLASH_INFO_AVAILABLE));caps=new CameraControls(ch,flashAvailable);current=caps.defaults();configId="initial";lastTelemetryAt=0;Integer orient=ch.get(CameraCharacteristics.SENSOR_ORIENTATION);sensorOrientation=orient==null?90:orient;
    StreamConfigurationMap map=ch.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);Size[] sizes=map==null?null:map.getOutputSizes(ImageFormat.YUV_420_888);if(sizes==null||sizes.length==0)throw new IllegalStateException("No YUV stream");
    Size size=Collections.min(Arrays.asList(sizes),Comparator.comparingDouble(z->Math.abs(Math.log((double)z.getWidth()*z.getHeight()/(1280*720)))+Math.abs((double)z.getWidth()/z.getHeight()-16.0/9)*.5));
    final int w=size.getWidth(),h=size.getHeight(); final String cameraId=chosen;
    reader=ImageReader.newInstance(w,h,ImageFormat.YUV_420_888,3);
    reader.setOnImageAvailableListener(ir->{try(Image image=ir.acquireLatestImage()){if(image==null||activeToken!=token)return; Image.Plane[] pp=image.getPlanes();byte[][] data=new byte[3][];int[] row=new int[3],pixel=new int[3];for(int i=0;i<3;i++){ByteBuffer b=pp[i].getBuffer();data[i]=new byte[b.remaining()];b.get(data[i]);row[i]=pp[i].getRowStride();pixel[i]=pp[i].getPixelStride();}frame=new FramePacket(image.getWidth(),image.getHeight(),sequence.incrementAndGet(),data,row,pixel);}catch(Exception e){if(activeToken==token)fail(token,"IMAGE_READER_FAILED",e);}},worker);
    mgr.openCamera(chosen,new CameraDevice.StateCallback(){
      @Override public void onOpened(CameraDevice c){if(activeToken!=token){c.close();return;}device=c;try{
        request=c.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);request.addTarget(reader.getSurface());request.set(CaptureRequest.CONTROL_MODE,CaptureRequest.CONTROL_MODE_AUTO);request.set(CaptureRequest.CONTROL_AE_MODE,CaptureRequest.CONTROL_AE_MODE_ON);request.set(CaptureRequest.FLASH_MODE,CaptureRequest.FLASH_MODE_OFF);
        request.set(CaptureRequest.CONTROL_AF_MODE,CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
        c.createCaptureSession(Collections.singletonList(reader.getSurface()),new CameraCaptureSession.StateCallback(){
          @Override public void onConfigured(CameraCaptureSession ss){if(activeToken!=token){ss.close();return;}capture=ss;try{submit(token,current,"initial");ready=true;event("ready",token,obj("width",w,"height",h,"torchSupported",flashAvailable,"sensorOrientation",sensorOrientation,"backend","Camera2/YUV420","cameraCapabilities",caps.describe(),"cameraConfig",current.json(),"cameraGeometry",obj("key",cameraId+":"+w+"x"+h,"rotation",displayDegrees,"width",w,"height",h)));}catch(Exception e){fail(token,"CAPTURE_START_FAILED",e);}}
          @Override public void onConfigureFailed(CameraCaptureSession ss){ss.close();fail(token,"SESSION_CONFIG_FAILED",null);}
        },worker);
      }catch(Exception e){fail(token,"SESSION_FAILED",e);}}
      @Override public void onDisconnected(CameraDevice c){c.close();fail(token,"CAMERA_DISCONNECTED",null);}
      @Override public void onError(CameraDevice c,int err){c.close();fail(token,"CAMERA_ERROR_"+err,null);}
    },worker);
  }catch(Exception e){fail(token,"CAMERA_OPEN_FAILED",e);}}
  // Single camera request path: exposure and torch settings cannot accidentally override each other.
  void submit(int token,CameraControls.Config next,String id) throws CameraAccessException {
    final int serial=configSerial+1;
    caps.apply(request,next);
    request.setTag(serial);
    final boolean[] first={true};
    capture.setRepeatingRequest(request.build(),new CameraCaptureSession.CaptureCallback(){
      @Override public void onCaptureCompleted(CameraCaptureSession ss,CaptureRequest req,TotalCaptureResult result){
        if(token!=activeToken||serial!=configSerial||!ready)return;
        Integer iso=result.get(CaptureResult.SENSOR_SENSITIVITY);
        Long exposure=result.get(CaptureResult.SENSOR_EXPOSURE_TIME);
        if(iso!=null)lastIso=iso;if(exposure!=null)lastExposureNs=exposure;
        // First result for each request and periodic metadata. No frames or coordinates.
        long now=SystemClock.elapsedRealtime();if(!first[0]&&now-lastTelemetryAt<700)return;
        boolean isFirst=first[0];first[0]=false;lastTelemetryAt=now;
        Integer strength=null;if(Build.VERSION.SDK_INT>=35&&caps.torchMax>1)strength=result.get(CaptureResult.FLASH_STRENGTH_LEVEL);
        event("cameraTelemetry",token,obj("id",id,"first",isFirst,"config",next.json(),
          "iso",iso==null?JSONObject.NULL:iso,"exposureNs",exposure==null?JSONObject.NULL:exposure,
          "aeMode",nullable(result.get(CaptureResult.CONTROL_AE_MODE)),
          "aeState",nullable(result.get(CaptureResult.CONTROL_AE_STATE)),
          "aeLock",nullable(result.get(CaptureResult.CONTROL_AE_LOCK)),
          "evSteps",nullable(result.get(CaptureResult.CONTROL_AE_EXPOSURE_COMPENSATION)),
          "flashMode",nullable(result.get(CaptureResult.FLASH_MODE)),
          "flashState",nullable(result.get(CaptureResult.FLASH_STATE)),
          "flashStrength",nullable(strength)));
      }
      @Override public void onCaptureFailed(CameraCaptureSession ss,CaptureRequest req,CaptureFailure failure){
        if(token==activeToken&&serial==configSerial&&first[0]){first[0]=false;event("controlCaptureFailed",token,obj("id",id,"reason",failure.getReason()));}
      }
    },worker);
    configSerial=serial;current=next;configId=id;torchRequested=next.torch;
  }
  static Object nullable(Object x){return x==null?JSONObject.NULL:x;}
  void configure(int token,String id,String mode,int ev,boolean lock,int iso,double shutterMs,int level,boolean torch){
    if(token!=activeToken||capture==null||request==null||caps==null||current==null||!ready){
      event("controlError",token,obj("id",id,"code","CAMERA_NOT_READY"));return;
    }
    CameraControls.Config old=current;
    try {
      CameraControls.Config next=caps.clamp(mode,ev,lock,iso,shutterMs,level,torch);
      submit(token,next,id);
      event("controlApplied",token,obj("id",id,"config",next.json()));
    }catch(Exception e){
      // Restore prior builder settings if the hardware rejects an experimental request.
      try{caps.apply(request,old);}catch(Exception ignored){}
      event("controlError",token,obj("id",id,"code","CAMERA_CONTROL_REJECTED","detail",e.getClass().getSimpleName(),"config",old.json()));
    }
  }
  void inventory(String id){worker.post(()->{JSONObject data=StereoProbe.inventory((CameraManager)getSystemService(CAMERA_SERVICE));js("window.nativeInventoryResult&&window.nativeInventoryResult("+JSONObject.quote(id)+","+data+")");});}
  void testStereo(String id){runOnUiThread(()->{
    if(!foreground||checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){js("window.nativeStereoResult&&window.nativeStereoResult("+JSONObject.quote(id)+","+obj("status","FAILED","reason","Start normal camera once and grant camera permission first")+")");return;}
    worker.post(()->{if(probe!=null)probe.cancel();closeCamera();probe=new StereoProbe((CameraManager)getSystemService(CAMERA_SERVICE),worker,data->{probe=null;js("window.nativeStereoResult&&window.nativeStereoResult("+JSONObject.quote(id)+","+data+")");});probe.start();});
  });}
  public final class Bridge {
    @JavascriptInterface public void cameraInventory(String id){inventory(id);}
    @JavascriptInterface public void testStereo(String id){MainActivity.this.testStereo(id);}
    @JavascriptInterface public void startCamera(int token){runOnUiThread(()->start(token));}
    @JavascriptInterface public void stopCamera(int token){runOnUiThread(()->{if(pendingPermission==token)pendingPermission=-1;worker.post(()->{if(activeToken==token)closeCamera();});});}
    @JavascriptInterface public void configureCamera(int token,String id,String mode,int ev,boolean lock,int iso,double shutterMs,int level,boolean torch){worker.post(()->configure(token,id,mode,ev,lock,iso,shutterMs,level,torch));}
    @JavascriptInterface public void exportReport(String id,String content){runOnUiThread(()->{if(pendingReport!=null){js("window.nativeExportResult("+JSONObject.quote(id)+",false,'EXPORT_BUSY')");return;}pendingReport=content;pendingReportId=id;try{startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json").putExtra(Intent.EXTRA_TITLE,"marker-lab-android-v0.1.3-diagnostics-"+System.currentTimeMillis()+".json"),SAVE);}catch(Exception e){exportFinished(false,"PICKER_FAILED");}});}
    @JavascriptInterface public void copyReport(String id,String content){runOnUiThread(()->{try{((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Marker Lab diagnostics",content));js("window.nativeExportResult("+JSONObject.quote(id)+",true,'COPIED')");}catch(Exception e){js("window.nativeExportResult("+JSONObject.quote(id)+",false,'COPY_FAILED')");}});}
  }
  void exportFinished(boolean ok,String code){String id=pendingReportId;pendingReport=null;pendingReportId=null;if(id!=null)js("window.nativeExportResult("+JSONObject.quote(id)+","+ok+","+JSONObject.quote(code)+")");}
  @Override protected void onActivityResult(int r,int result,Intent data){super.onActivityResult(r,result,data);
    if(r==PICK&&picker!=null){picker.onReceiveValue(result==RESULT_OK&&data!=null&&data.getData()!=null?new Uri[]{data.getData()}:null);picker=null;}
    if(r==SAVE&&pendingReport!=null){if(result!=RESULT_OK||data==null||data.getData()==null){exportFinished(false,"SAVE_CANCELED");return;}try(OutputStream out=getContentResolver().openOutputStream(data.getData(),"wt")){if(out==null)throw new IOException();out.write(pendingReport.getBytes(StandardCharsets.UTF_8));out.flush();exportFinished(true,"SAVED");}catch(Exception e){exportFinished(false,"SAVE_FAILED");}}
  }
}
