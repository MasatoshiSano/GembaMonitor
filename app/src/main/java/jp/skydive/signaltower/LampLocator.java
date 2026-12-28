package jp.skydive.signaltower;

import java.util.ArrayList;
import java.util.Arrays;

/** Finds candidate illuminated lamp bands inside a user-confirmed tower rectangle. */
final class LampLocator {
    private static final int ROWS=160, COLUMNS=48;

    private LampLocator() { }

    static float[][] locate(int[] pixels,int width,int height,float[] area,int count){
        if(!valid(pixels,width,height,area)||count<1||count>5)return null;
        float[] rows=new float[ROWS];
        for(int row=0;row<ROWS;row++){
            float y=between(area[1],area[3],(row+.5f)/ROWS);
            for(int column=0;column<COLUMNS;column++){
                float x=between(area[0],area[2],.2f+.6f*(column+.5f)/COLUMNS);
                rows[row]+=brightness(pixel(pixels,width,height,x,y));
            }
            rows[row]/=COLUMNS;
        }
        float[] ordered=rows.clone();Arrays.sort(ordered);
        float low=ordered[ROWS/10],high=ordered[ROWS*8/10];
        if(high-low<35)return null;
        float threshold=low+(high-low)*.43f;
        ArrayList<int[]> bands=new ArrayList<>();
        int start=-1;
        for(int row=0;row<=ROWS;row++){
            if(row<ROWS&&rows[row]>=threshold){if(start<0)start=row;}
            else if(start>=0){
                int length=row-start;boolean edge=start==0||row==ROWS;
                if(length>=Math.max(5,ROWS/(count*6))&&(!edge||length>=ROWS/(count*2)))bands.add(new int[]{start,row});
                start=-1;
            }
        }
        if(bands.size()>count){
            bands.sort((a,b)->Integer.compare(b[1]-b[0],a[1]-a[0]));
            int[] shortest=bands.get(count-1),extra=bands.get(count);
            if((shortest[1]-shortest[0])<1.5f*(extra[1]-extra[0]))return null;
            bands.subList(count,bands.size()).clear();bands.sort((a,b)->Integer.compare(a[0],b[0]));
        }
        if(bands.size()!=count)return null;
        float[][] found=new float[count][];
        for(int i=0;i<count;i++){
            int[] band=bands.get(i);float top=between(area[1],area[3],(band[0]+(band[1]-band[0])*.23f)/ROWS);
            float bottom=between(area[1],area[3],(band[1]-(band[1]-band[0])*.23f)/ROWS);
            float[] columns=new float[COLUMNS];
            for(int column=0;column<COLUMNS;column++){
                float x=between(area[0],area[2],(column+.5f)/COLUMNS);
                for(int row=0;row<9;row++)columns[column]+=brightness(pixel(pixels,width,height,x,between(top,bottom,(row+.5f)/9)));
                columns[column]/=9;
            }
            int left=-1,right=-1,run=-1;
            for(int column=0;column<=COLUMNS;column++){
                if(column<COLUMNS&&columns[column]>=threshold){if(run<0)run=column;}
                else if(run>=0){if(left<0||column-run>right-left){left=run;right=column;}run=-1;}
            }
            if(left<0||right-left<8)return null;
            float inner=(right-left)*.18f;
            found[i]=new float[]{between(area[0],area[2],(left+inner)/COLUMNS),top,between(area[0],area[2],(right-inner)/COLUMNS),bottom};
        }
        return found;
    }

    static String color(int[] pixels,int width,int height,float[] area){
        float[] mean=sample(pixels,width,height,area);
        return mean==null?null:FrameFeatures.suggestRgb(mean[0],mean[1],mean[2]);
    }
    /** Samples the same displayed camera coordinates used to draw the rectangles. */
    static float[] sample(int[] pixels,int width,int height,float[] area){
        if(!valid(pixels,width,height,area))return null;
        float red=0,green=0,blue=0;
        for(int row=0;row<12;row++)for(int col=0;col<12;col++){
            int rgb=pixel(pixels,width,height,between(area[0],area[2],(col+.5f)/12),between(area[1],area[3],(row+.5f)/12));
            red+=(rgb>>16)&255;green+=(rgb>>8)&255;blue+=rgb&255;
        }
        float divisor=144f*255f;
        return new float[]{red/divisor,green/divisor,blue/divisor};
    }

    private static boolean valid(int[] pixels,int width,int height,float[] area){
        return pixels!=null&&width>0&&height>0&&(long)width*height<=pixels.length&&area!=null&&area.length==4&&
                area[0]>=0&&area[1]>=0&&area[2]<=1&&area[3]<=1&&area[0]<area[2]&&area[1]<area[3];
    }
    private static int pixel(int[] pixels,int width,int height,float x,float y){return pixels[Math.min(height-1,(int)(y*height))*width+Math.min(width-1,(int)(x*width))];}
    private static float between(float low,float high,float ratio){return low+(high-low)*ratio;}
    private static int brightness(int rgb){return Math.max((rgb>>16)&255,Math.max((rgb>>8)&255,rgb&255));}
}
