package com.auxz2jz.markerlab;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
public class FramePacketTest {
  static void ok(boolean test){if(!test)throw new AssertionError();}
  static int gray(byte[] b,int pos){return b[12+pos*4]&255;}
  public static void main(String[] args){
    byte[][] p={{16,40,50,70,0,0,90,110,(byte)130,(byte)235,0,0},{(byte)128,0,(byte)128},{(byte)128,0,(byte)128}};
    FramePacket f=new FramePacket(4,2,42,p,new int[]{6,4,4},new int[]{1,2,2});
    byte[] z=f.encode(640,0),r=f.encode(640,90),l=f.encode(640,270),u=f.encode(640,180);
    ByteBuffer b=ByteBuffer.wrap(r).order(ByteOrder.LITTLE_ENDIAN);ok(b.getInt()==2&&b.getInt()==4&&b.getInt()==42);
    ok(gray(z,0)==0&&gray(z,7)==255);ok(gray(r,0)==gray(z,4)&&gray(r,1)==gray(z,0));ok(gray(l,0)==gray(z,3)&&gray(l,1)==gray(z,7));ok(gray(u,0)==255);
    byte[] smaller=f.encode(2,0);ok(smaller.length==12+8);ok((smaller[15]&255)==255);
    System.out.println("PASS: RGBA packet header, padded YUV row / pixel strides, scale, all rotation directions, alpha");
  }
}
