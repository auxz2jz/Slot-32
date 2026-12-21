package com.auxz2jz.markerlab;

import android.hardware.camera2.*;
import android.hardware.camera2.params.*;
import android.media.*;
import android.graphics.ImageFormat;
import android.os.*;
import android.util.Size;
import org.json.*;
import java.util.*;

/** Bounded, no-pixel-retention hardware capability probe. All operations on camera worker. */
final class StereoProbe {
  interface Callback { void done(JSONObject result); }
  final CameraManager manager; final Handler worker; final Callback callback;
  CameraDevice device; CameraCaptureSession session; ImageReader left,right;
  boolean finished; int countL,countR,paired; long maxDelta; String logical="",physicalA="",physicalB="";
  Size size; Integer syncType; final List<Long> a=new ArrayList<>(),b=new ArrayList<>();
  StereoProbe(CameraManager manager,Handler worker,Callback callback){this.manager=manager;this.worker=worker;this.callback=callback;}
  static JSONObject obj(Object... pairs){return MainActivity.obj(pairs);}
  static JSONArray ints(int[] v){JSONArray j=new JSONArray();if(v!=null)for(int x:v)j.put(x);return j;}
  static JSONArray floats(float[] v){JSONArray j=new JSONArray();if(v!=null)for(float x:v)if(Float.isFinite(x))try{j.put((double)x);}catch(Exception ignored){}return j;}
  static boolean back(CameraCharacteristics c){return Objects.equals(c.get(CameraCharacteristics.LENS_FACING),CameraCharacteristics.LENS_FACING_BACK);}
  static List<String> physical(CameraCharacteristics c){if(Build.VERSION.SDK_INT<28)return Collections.emptyList();List<String> list=new ArrayList<>(c.getPhysicalCameraIds());Collections.sort(list);return list;}
  static JSONObject description(String id,CameraCharacteristics c){return obj("id",id,"lensFacing",MainActivity.nullable(c.get(CameraCharacteristics.LENS_FACING)),"physicalIds",new JSONArray(physical(c)),
    "focalLengthsMm",floats(c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)),"hasIntrinsicMetadata",c.get(CameraCharacteristics.LENS_INTRINSIC_CALIBRATION)!=null,
    "hasPoseMetadata",c.get(CameraCharacteristics.LENS_POSE_TRANSLATION)!=null&&c.get(CameraCharacteristics.LENS_POSE_ROTATION)!=null,
    "hasDistortionMetadata",Build.VERSION.SDK_INT>=28&&c.get(CameraCharacteristics.LENS_DISTORTION)!=null,
    "capabilities",ints(c.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)),
    "syncType",Build.VERSION.SDK_INT>=28?MainActivity.nullable(c.get(CameraCharacteristics.LOGICAL_MULTI_CAMERA_SENSOR_SYNC_TYPE)):JSONObject.NULL);}
  static JSONObject inventory(CameraManager mgr){
    JSONArray cameras=new JSONArray(),pairs=new JSONArray();Set<String> seen=new HashSet<>();
    try{
      for(String id:mgr.getCameraIdList()){
        CameraCharacteristics c=mgr.getCameraCharacteristics(id);
        if(seen.add(id))cameras.put(description(id,c));
        List<String> p=physical(c);if(!back(c))continue;
        for(String x:p)try{if(seen.add(x))cameras.put(description(x,mgr.getCameraCharacteristics(x)));}catch(Exception ignored){}
        for(int i=0;i<p.size();i++)for(int j=i+1;j<p.size();j++)pairs.put(obj("logical",id,"a",p.get(i),"b",p.get(j)));
      }
      JSONArray concurrent=new JSONArray();
      if(Build.VERSION.SDK_INT>=30)for(Set<String> ids:mgr.getConcurrentCameraIds())concurrent.put(new JSONArray(new ArrayList<>(ids)));
      return obj("cameras",cameras,"pairs",pairs,"concurrentSets",concurrent,"metadataOnly",true);
    }catch(Exception e){return obj("cameras",cameras,"pairs",pairs,"error",e.getClass().getSimpleName());}
  }
  static Size commonSize(CameraCharacteristics x,CameraCharacteristics y){
    StreamConfigurationMap m=x.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP),n=y.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
    if(m==null||n==null)return null;
    Size[] a=m.getOutputSizes(ImageFormat.YUV_420_888),b=n.getOutputSizes(ImageFormat.YUV_420_888);if(a==null||b==null)return null;
    Set<Size> sizes=new HashSet<>(Arrays.asList(b));Size best=null;double score=Double.POSITIVE_INFINITY;
    for(Size s:a)if(sizes.contains(s)&&s.getWidth()<=1280&&s.getHeight()<=960&&s.getWidth()>=320&&s.getHeight()>=240){
      double d=Math.abs(Math.log((double)s.getWidth()*s.getHeight()/(640*480)))+Math.abs(s.getWidth()/(double)s.getHeight()-4.0/3)*.4;
      if(d<score){score=d;best=s;}
    }return best;
  }
  // Try one suitable documented logical physical pair, not every possible device combination.
  @SuppressWarnings("MissingPermission") void start(){
    if(Build.VERSION.SDK_INT<28){finish("UNSUPPORTED","Physical stream API requires Android 9+");return;}
    try{
      double best=Double.POSITIVE_INFINITY;
      for(String id:manager.getCameraIdList()){
        CameraCharacteristics c=manager.getCameraCharacteristics(id);if(!back(c))continue;List<String> p=physical(c);
        for(int i=0;i<p.size();i++)for(int j=i+1;j<p.size();j++)try{
          CameraCharacteristics x=manager.getCameraCharacteristics(p.get(i)),y=manager.getCameraCharacteristics(p.get(j));Size z=commonSize(x,y);if(z==null)continue;
          float[] fx=x.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS),fy=y.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS);
          double score=fx!=null&&fy!=null&&fx.length>0&&fy.length>0&&fx[0]>0&&fy[0]>0?Math.abs(Math.log(fx[0]/fy[0])):5.0;
          if(score<best){best=score;logical=id;physicalA=p.get(i);physicalB=p.get(j);size=z;syncType=c.get(CameraCharacteristics.LOGICAL_MULTI_CAMERA_SENSOR_SYNC_TYPE);}
        }catch(Exception ignored){}
      }
      if(size==null){finish("UNSUPPORTED","No rear logical pair with common advertised YUV size");return;}
      worker.postDelayed(()->finish("TIMEOUT","Dual stream probe timed out"),8000);
      left=ImageReader.newInstance(size.getWidth(),size.getHeight(),ImageFormat.YUV_420_888,3);
      right=ImageReader.newInstance(size.getWidth(),size.getHeight(),ImageFormat.YUV_420_888,3);
      left.setOnImageAvailableListener(ir->receive(ir,true),worker);right.setOnImageAvailableListener(ir->receive(ir,false),worker);
      manager.openCamera(logical,new CameraDevice.StateCallback(){
        @Override public void onOpened(CameraDevice c){if(finished){c.close();return;}device=c;try{
          OutputConfiguration oa=new OutputConfiguration(left.getSurface()),ob=new OutputConfiguration(right.getSurface());oa.setPhysicalCameraId(physicalA);ob.setPhysicalCameraId(physicalB);
          SessionConfiguration sc=new SessionConfiguration(SessionConfiguration.SESSION_REGULAR,Arrays.asList(oa,ob),command->worker.post(command),new CameraCaptureSession.StateCallback(){
            @Override public void onConfigured(CameraCaptureSession s){if(finished){s.close();return;}session=s;try{CaptureRequest.Builder r=c.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);r.addTarget(left.getSurface());r.addTarget(right.getSurface());s.setRepeatingRequest(r.build(),null,worker);}catch(Exception e){finish("FAILED","Repeating request: "+e.getClass().getSimpleName());}}
            @Override public void onConfigureFailed(CameraCaptureSession s){s.close();finish("FAILED","Physical pair session rejected by device");}
          });c.createCaptureSession(sc);
        }catch(Exception e){finish("FAILED","Configure: "+e.getClass().getSimpleName());}}
        @Override public void onDisconnected(CameraDevice c){c.close();finish("FAILED","Camera disconnected");}
        @Override public void onError(CameraDevice c,int code){c.close();finish("FAILED","Camera error "+code);}
      },worker);
    }catch(Exception e){finish("FAILED",e.getClass().getSimpleName());}
  }
  void receive(ImageReader reader,boolean first){
    if(finished)return;
    try(Image im=reader.acquireLatestImage()){
      if(im==null)return;
      long t=im.getTimestamp();if(first)countL++;else countR++;
      List<Long> mine=first?a:b,other=first?b:a;int bestIndex=-1;long best=Long.MAX_VALUE;
      for(int i=0;i<other.size();i++){long delta=Math.abs(t-other.get(i));if(delta<best){best=delta;bestIndex=i;}}
      if(bestIndex>=0&&best<=5_000_000L){other.remove(bestIndex);paired++;maxDelta=Math.max(maxDelta,best);}else{mine.add(t);if(mine.size()>24)mine.remove(0);}
      if(paired>=8)finish("STREAMS_RECEIVED","Two physical streams delivered timestamp-matched frames; geometric calibration still required");
    }catch(Exception e){finish("FAILED","Frame receive: "+e.getClass().getSimpleName());}
  }
  void cancel(){finish("CANCELED","Camera probe interrupted");}
  void finish(String status,String reason){
    if(finished)return;finished=true;
    try{if(session!=null)session.close();}catch(Exception ignored){}try{if(device!=null)device.close();}catch(Exception ignored){}
    try{if(left!=null)left.close();}catch(Exception ignored){}try{if(right!=null)right.close();}catch(Exception ignored){}
    callback.done(obj("status",status,"reason",reason,"logical",logical,"physicalA",physicalA,"physicalB",physicalB,"width",size==null?0:size.getWidth(),"height",size==null?0:size.getHeight(),"syncType",MainActivity.nullable(syncType),"leftFrames",countL,"rightFrames",countR,"paired",paired,"maxPairedTimestampDeltaMs",maxDelta/1000000.0,"pairThresholdMs",5,"noImageRetention",true,"stereoCalibrated",false));
  }
}
