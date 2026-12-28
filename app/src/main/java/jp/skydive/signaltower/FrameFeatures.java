package jp.skydive.signaltower;

/** Samples a rectangular normalized preview region from an NV21 camera frame. */
public final class FrameFeatures {
    public static float[] sample(byte[] data,int width,int height,int orientation,float left,float top,float right,float bottom){
        if(data==null||width<=0||height<=0||right<=left||bottom<=top)return null;
        float sx=0,sy=0,sz=0;int n=0;
        for(int row=0;row<12;row++)for(int col=0;col<12;col++){
            float x=left+((right-left)*(col+.5f)/12),y=top+((bottom-top)*(row+.5f)/12);float u=x,v=y;
            if(orientation==90){u=y;v=1-x;}else if(orientation==180){u=1-x;v=1-y;}else if(orientation==270){u=1-y;v=x;}
            int px=Math.max(0,Math.min(width-1,(int)(u*width))),py=Math.max(0,Math.min(height-1,(int)(v*height)));
            int pos=py*width+px,uv=width*height+(py/2)*width+(px&~1);if(uv+1>=data.length)continue;
            sx+=(data[pos]&255)/255f;sy+=(data[uv]&255)/255f;sz+=(data[uv+1]&255)/255f;n++;
        }
        return n==0?null:new float[]{sx/n,sy/n,sz/n};
    }
    /**
     * Suggests the color of a sufficiently bright light. Y, V, U are the normalized NV21
     * video-range means returned by sample(). Low brightness and ambiguous hue are unknown.
     */
    public static String suggestColor(float[] feature){
        if(feature==null||feature.length<3)return null;
        double y=feature[0]*255-16,v=feature[1]*255-128,u=feature[2]*255-128;
        double r=clip((1.164*y+1.596*v)/255);
        double g=clip((1.164*y-.813*v-.392*u)/255);
        double b=clip((1.164*y+2.017*u)/255);
        return suggestRgb(r,g,b);
    }
    static String suggestRgb(double r,double g,double b){
        double max=Math.max(r,Math.max(g,b)),min=Math.min(r,Math.min(g,b));
        if(max<.55)return null;
        double spread=max-min,saturation=spread/max;
        if(saturation<.18)return max>=.72?"白":null;
        if(saturation<.32||spread<.21)return null;
        double hue=max==r?60*((g-b)/spread):max==g?60*(2+(b-r)/spread):60*(4+(r-g)/spread);
        hue=(hue+360)%360;
        // Allow the broad green range commonly shifted toward cyan by camera white balance.
        // The narrow guard bands still defer genuinely ambiguous red/orange and green/cyan boundaries.
        double[] boundaries={20,37,75,165,200,260,345};
        for(double boundary:boundaries)if(Math.abs(hue-boundary)<2)return null;
        if(hue<20||hue>=345)return "赤";
        if(hue<37)return "橙";
        if(hue<75)return "黄";
        if(hue<165)return "緑";
        if(hue<200)return "水色";
        if(hue<260)return "青";
        return "紫";
    }
    private static double clip(double value){return Math.max(0,Math.min(1,value));}
    private FrameFeatures(){}
}
