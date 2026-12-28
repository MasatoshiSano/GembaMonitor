package jp.skydive.signaltower;

/** Normalized rectangle edits, independent of camera zoom or screen resolution. */
final class RegionEditor {
    static final int MOVE=0, LEFT=1, TOP=2, RIGHT=4, BOTTOM=8;
    private static final float MIN=.006f;
    private RegionEditor() { }
    static float[] adjust(float[] rect,float[] bounds,float dx,float dy,int edges){
        float[] result=rect.clone();
        if(edges==MOVE){
            float x=clamp(dx,bounds[0]-rect[0],bounds[2]-rect[2]);float y=clamp(dy,bounds[1]-rect[1],bounds[3]-rect[3]);
            result[0]+=x;result[2]+=x;result[1]+=y;result[3]+=y;
        }else{
            if((edges&LEFT)!=0)result[0]=clamp(rect[0]+dx,bounds[0],rect[2]-MIN);
            if((edges&TOP)!=0)result[1]=clamp(rect[1]+dy,bounds[1],rect[3]-MIN);
            if((edges&RIGHT)!=0)result[2]=clamp(rect[2]+dx,rect[0]+MIN,bounds[2]);
            if((edges&BOTTOM)!=0)result[3]=clamp(rect[3]+dy,rect[1]+MIN,bounds[3]);
        }
        return result;
    }
    private static float clamp(float value,float min,float max){return Math.max(min,Math.min(max,value));}
}
