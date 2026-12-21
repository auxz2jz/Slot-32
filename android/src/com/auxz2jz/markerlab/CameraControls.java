package com.auxz2jz.markerlab;
import android.hardware.camera2.*;
import android.os.Build;
import android.util.Range;
import android.util.Rational;
import org.json.JSONObject;
import java.util.List;

/** All capability checks and bounded request parameters for an active rear camera. */
final class CameraControls {
  final boolean manual,lockAvailable,flash;
  final int evMin,evMax,isoMin,isoMax,torchMax,torchDefault;
  final double evStep;
  final long shutterMinNs,shutterMaxNs;
  final boolean compensation, strengthKey;
  final boolean isoKey, exposureKey;
  CameraControls(CameraCharacteristics c,boolean flashAvailable){
    flash=flashAvailable;
    List<CaptureRequest.Key<?>> keys=c.getAvailableCaptureRequestKeys();
    Range<Integer> e=c.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE);
    Rational r=c.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_STEP);
    evStep=r==null?0:r.doubleValue();
    compensation=e!=null&&evStep>0&&e.getLower()<e.getUpper()&&keys.contains(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION);
    evMin=compensation?e.getLower():0;evMax=compensation?e.getUpper():0;
    lockAvailable=Boolean.TRUE.equals(c.get(CameraCharacteristics.CONTROL_AE_LOCK_AVAILABLE))&&keys.contains(CaptureRequest.CONTROL_AE_LOCK);
    int[] capabilities=c.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES);
    boolean sensor=false;if(capabilities!=null)for(int x:capabilities)if(x==CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR)sensor=true;
    Range<Integer> i=c.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE);
    Range<Long> t=c.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE);
    isoKey=keys.contains(CaptureRequest.SENSOR_SENSITIVITY);exposureKey=keys.contains(CaptureRequest.SENSOR_EXPOSURE_TIME);
    manual=sensor&&i!=null&&t!=null&&isoKey&&exposureKey;
    isoMin=manual?i.getLower():100;isoMax=manual?i.getUpper():100;
    shutterMinNs=manual?t.getLower():5000000L;
    // Avoid multi-second preview stalls; preserve supported minimum even on unusual devices.
    shutterMaxNs=manual?Math.max(shutterMinNs,Math.min(t.getUpper(),100000000L)):5000000L;
    int max=1,def=1;boolean key=false;
    if(Build.VERSION.SDK_INT>=35&&flash){
      Integer m=c.get(CameraCharacteristics.FLASH_TORCH_STRENGTH_MAX_LEVEL),d=c.get(CameraCharacteristics.FLASH_TORCH_STRENGTH_DEFAULT_LEVEL);
      key=keys.contains(CaptureRequest.FLASH_STRENGTH_LEVEL)&&m!=null&&m>1;
      if(key){max=m;def=d==null?1:Math.max(1,Math.min(max,d));}
    }
    strengthKey=key;torchMax=max;torchDefault=def;
  }
  static int bounded(int x,int min,int max){return Math.max(min,Math.min(max,x));}
  static long bounded(long x,long min,long max){return Math.max(min,Math.min(max,x));}
  static final class Config {
    final String mode;final int ev,iso,level;final boolean locked,torch;final long shutterNs;
    Config(String m,int e,boolean l,int i,long t,int b,boolean f){mode=m;ev=e;locked=l;iso=i;shutterNs=t;level=b;torch=f;}
    JSONObject json(){return MainActivity.obj("mode",mode,"evSteps",ev,"locked",locked,"iso",iso,"shutterMs",shutterNs/1000000.0,"torchLevel",level,"torch",torch);}
  }
  Config defaults(){return clamp("auto",0,false,100,5,torchDefault,false);}
  Config clamp(String mode,int ev,boolean lock,int iso,double shutterMs,int level,boolean torch){
    String m="manual".equals(mode)&&manual?"manual":"marker".equals(mode)&&compensation?"marker":"auto";
    long requestedNs=Double.isNaN(shutterMs)||Double.isInfinite(shutterMs)?5000000L:Math.round(shutterMs*1000000.0);
    return new Config(m,bounded(ev,evMin,evMax),lockAvailable&&"auto".equals(m)&&lock,bounded(iso,isoMin,isoMax),bounded(requestedNs,shutterMinNs,shutterMaxNs),bounded(level,1,torchMax),flash&&torch);
  }
  JSONObject describe(){return MainActivity.obj("manual",manual,"compensation",compensation,"evMin",evMin,"evMax",evMax,"evStep",evStep,"lock",lockAvailable,"isoMin",isoMin,"isoMax",isoMax,"shutterMinMs",shutterMinNs/1000000.0,"shutterMaxMs",shutterMaxNs/1000000.0,"torch",flash,"torchMax",torchMax,"torchDefault",torchDefault);}
  void apply(CaptureRequest.Builder b,Config x){
    boolean m="manual".equals(x.mode);
    b.set(CaptureRequest.CONTROL_AE_MODE,m?CaptureRequest.CONTROL_AE_MODE_OFF:CaptureRequest.CONTROL_AE_MODE_ON);
    if(compensation)b.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION,m?0:x.ev);
    if(lockAvailable)b.set(CaptureRequest.CONTROL_AE_LOCK,!m&&x.locked);
    if(manual){b.set(CaptureRequest.SENSOR_SENSITIVITY,m?x.iso:null);b.set(CaptureRequest.SENSOR_EXPOSURE_TIME,m?x.shutterNs:null);}
    b.set(CaptureRequest.FLASH_MODE,x.torch?CaptureRequest.FLASH_MODE_TORCH:CaptureRequest.FLASH_MODE_OFF);
    if(Build.VERSION.SDK_INT>=35&&strengthKey)b.set(CaptureRequest.FLASH_STRENGTH_LEVEL,x.torch?x.level:null);
  }
}
