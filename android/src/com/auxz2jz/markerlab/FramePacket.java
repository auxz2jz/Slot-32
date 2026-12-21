package com.auxz2jz.markerlab;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
/** Converts a copied YUV420 frame to a tightly packed, oriented, little-endian RGBA packet. */
final class FramePacket {
  final int width,height,sequence; final byte[][] planes; final int[] row,pixel;
  FramePacket(int w,int h,int seq,byte[][] p,int[] r,int[] ps){width=w;height=h;sequence=seq;planes=p;row=r;pixel=ps;}
  static int clip(int v){return Math.min(255,Math.max(0,v));}
  byte[] encode(int longEdge,int rotation) {
    final boolean swap=rotation==90||rotation==270;
    final int ow=swap?height:width,oh=swap?width:height;
    final double s=Math.min(1.0,(double)longEdge/Math.max(ow,oh));
    final int w=Math.max(1,(int)Math.round(ow*s)),h=Math.max(1,(int)Math.round(oh*s));
    byte[] out=new byte[12+w*h*4];
    ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN).putInt(w).putInt(h).putInt(sequence);
    int pos=12;
    for(int y=0;y<h;y++){int ry=Math.min(oh-1,(int)((y+.5)*oh/h));
      for(int x=0;x<w;x++){int rx=Math.min(ow-1,(int)((x+.5)*ow/w));int sx,sy;
        switch(rotation){case 90:sx=ry;sy=height-1-rx;break;case 180:sx=width-1-rx;sy=height-1-ry;break;case 270:sx=width-1-ry;sy=rx;break;default:sx=rx;sy=ry;}
        int Y=planes[0][sy*row[0]+sx*pixel[0]]&255;
        int u=(planes[1][(sy/2)*row[1]+(sx/2)*pixel[1]]&255)-128;
        int v=(planes[2][(sy/2)*row[2]+(sx/2)*pixel[2]]&255)-128;
        int lum=Math.max(0,Y-16)*298;
        out[pos++]=(byte)clip((lum+409*v+128)>>8);
        out[pos++]=(byte)clip((lum-100*u-208*v+128)>>8);
        out[pos++]=(byte)clip((lum+516*u+128)>>8);
        out[pos++]=(byte)255;
      }
    }
    return out;
  }
}
