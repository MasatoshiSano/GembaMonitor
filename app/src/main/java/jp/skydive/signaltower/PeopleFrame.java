package jp.skydive.signaltower;

import java.nio.ByteBuffer;

/** Rotate NV21 into the same normalized coordinate system as the camera overlay. */
final class PeopleFrame {
    final int size;
    final float insetX,insetY,contentWidth,contentHeight;
    final float cropLeft,cropTop,cropWidth,cropHeight;
    private final int width,height,orientation;

    PeopleFrame(int width,int height,int orientation,int size){
        this(width,height,orientation,size,new float[]{0,0,1,1});
    }

    PeopleFrame(int width,int height,int orientation,int size,float[] crop){
        if(width<=0||height<=0||size<=0||width%2!=0||height%2!=0)throw new IllegalArgumentException("Invalid camera frame");
        this.width=width;this.height=height;this.orientation=orientation;this.size=size;
        cropLeft=crop[0];cropTop=crop[1];cropWidth=crop[2]-cropLeft;cropHeight=crop[3]-cropTop;
        if(cropWidth<=0||cropHeight<=0||cropLeft<0||cropTop<0||crop[2]>1||crop[3]>1)throw new IllegalArgumentException("Invalid inference crop");
        float uprightWidth=(orientation%180==0?width:height)*cropWidth,uprightHeight=(orientation%180==0?height:width)*cropHeight;
        float scale=Math.min(size/uprightWidth,size/uprightHeight);
        contentWidth=uprightWidth*scale/size;contentHeight=uprightHeight*scale/size;
        insetX=(1-contentWidth)/2;insetY=(1-contentHeight)/2;
    }

    void rgb(byte[] nv21,ByteBuffer out){
        if(nv21==null||nv21.length<width*height*3/2)throw new IllegalArgumentException("Incomplete camera frame");
        out.clear();
        for(int row=0;row<size;row++)for(int col=0;col<size;col++){
            float x=((col+.5f)/size-insetX)/contentWidth,y=((row+.5f)/size-insetY)/contentHeight;
            if(x<0||x>=1||y<0||y>=1){out.put((byte)114).put((byte)114).put((byte)114);continue;}
            x=cropLeft+x*cropWidth;y=cropTop+y*cropHeight;
            float u=x,v=y;
            if(orientation==90){u=y;v=1-x;}else if(orientation==180){u=1-x;v=1-y;}else if(orientation==270){u=1-y;v=x;}
            int px=Math.max(0,Math.min(width-1,(int)(u*width))),py=Math.max(0,Math.min(height-1,(int)(v*height)));
            int yy=Math.max(0,(nv21[py*width+px]&255)-16);
            int uv=width*height+(py/2)*width+(px&~1),vv=(nv21[uv]&255)-128,uu=(nv21[uv+1]&255)-128;
            out.put(channel((298*yy+409*vv+128)>>8));
            out.put(channel((298*yy-100*uu-208*vv+128)>>8));
            out.put(channel((298*yy+516*uu+128)>>8));
        }
        out.rewind();
    }

    PeopleCounter.Person unpad(float top,float left,float bottom,float right,float score){
        return new PeopleCounter.Person(cropLeft+clamp((left-insetX)/contentWidth)*cropWidth,cropTop+clamp((top-insetY)/contentHeight)*cropHeight,
            cropLeft+clamp((right-insetX)/contentWidth)*cropWidth,cropTop+clamp((bottom-insetY)/contentHeight)*cropHeight,score);
    }

    private static float clamp(float x){return Math.max(0,Math.min(1,x));}
    private static byte channel(int value){return (byte)Math.max(0,Math.min(255,value));}
}
