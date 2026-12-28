package jp.skydive.signaltower;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Collections;
import javax.imageio.ImageIO;

public final class LampLocatorAcceptance {
    private static final int[] X={220,480,740};
    private static final String[][] COLORS={{"赤","黄","緑"},{"青","白","青"},{"赤","黄","緑","青","白"}};
    private static final int[][] BLINK={{2,1,0},{1,2,2},{2,0,1,2,0}};
    private static final class Frame {
        final int width,height;final int[] pixels;
        Frame(String name)throws Exception{BufferedImage image=ImageIO.read(new File("tests/fixtures/"+name+".png"));width=image.getWidth();height=image.getHeight();pixels=image.getRGB(0,0,width,height,null,0,width);}
        float[] sample(float[] rectangle){return LampLocator.sample(pixels,width,height,rectangle);}
    }
    private static void check(boolean result,String message){if(!result)throw new AssertionError(message);}
    public static void main(String[] args)throws Exception{
        Frame a=new Frame("blink_a"),b=new Frame("blink_b");
        for(String light:new String[]{"morning","day","night"}){
            Frame on=new Frame(light+"_on"),off=new Frame(light+"_off");
            for(int m=0;m<COLORS.length;m++){
                int count=COLORS[m].length;float[] area={(X[m]-73)/960f,65/540f,(X[m]+73)/960f,(110+64*(count-1)+45)/540f};
                float[][] found=LampLocator.locate(on.pixels,on.width,on.height,area,count);
                check(found!=null&&found.length==count,"locate "+light+" tower "+m);
                for(int i=0;i<count;i++){
                    float[] r=found[i];float center=(r[1]+r[3])*270;
                    check(Math.abs(center-(110+64*i))<14,"lamp order and center");
                    check(COLORS[m][i].equals(LampLocator.color(on.pixels,on.width,on.height,r)),"preview color "+light+" "+COLORS[m][i]);
                    float[] onReference=on.sample(r),offReference=off.sample(r);
                    check(Detector.distinctSample(offReference,Collections.singletonList(onReference)),"opposite samples distinct");
                    check(!Detector.distinctSample(onReference,Collections.singletonList(onReference)),"reject identical calibration");
                    check(Detector.classify(onReference,Collections.singletonList(offReference),Collections.singletonList(onReference))==Detector.ON,"preview on");
                    check(Detector.classify(offReference,Collections.singletonList(offReference),Collections.singletonList(onReference))==Detector.OFF,"preview off");
                    if(light.equals("day")){
                        Detector.Temporal detector=new Detector.Temporal();int state=-1;
                        for(int time=0;time<=6000;time+=100){Frame frame=time/500%2==0?a:b;state=detector.update(Detector.classify(frame.sample(r),Collections.singletonList(offReference),Collections.singletonList(onReference)),time);}
                        check(state==BLINK[m][i],"preview blink/steady tower "+m+" lamp "+i+" expected "+BLINK[m][i]+" got "+state);
                    }
                }
            }
        }
        check(LampLocator.locate(new int[10000],100,100,new float[]{0,0,1,1},3)==null,"blank scene is not guessed");
        Frame allOn=new Frame("day_on");
        int[] foreground=allOn.pixels.clone();
        for(int y=55;y<64;y++)for(int x=147;x<=293;x++)foreground[y*allOn.width+x]=0xff82c4f2;
        for(int y=280;y<290;y++)for(int x=147;x<=293;x++)foreground[y*allOn.width+x]=0xff82c4f2;
        check(LampLocator.locate(foreground,allOn.width,allOn.height,new float[]{147/960f,55/540f,293/960f,290/540f},3)!=null,"bright background at both frame edges excluded");
        for(int count:new int[]{1,2,4}){
            float[] area={(740-73)/960f,65/540f,(740+73)/960f,(110+64*(count-1)+32)/540f};
            float[][] located=LampLocator.locate(allOn.pixels,allOn.width,allOn.height,area,count);
            check(located!=null&&located.length==count,"supported additional lamp count "+count);
        }
        float[] moved=RegionEditor.adjust(new float[]{.2f,.2f,.4f,.4f},new float[]{0,0,1,1},.9f,.9f,RegionEditor.MOVE);
        check(Math.abs(moved[2]-1)<.001&&Math.abs(moved[2]-moved[0]-.2)<.001,"move clamps without changing rectangle size");
        float[] resized=RegionEditor.adjust(new float[]{.2f,.2f,.4f,.4f},new float[]{0,0,1,1},.1f,.2f,RegionEditor.RIGHT|RegionEditor.BOTTOM);
        check(Math.abs(resized[2]-.5)<.001&&Math.abs(resized[3]-.6)<.001,"corner resize");
        System.out.println("PASS: automatic lamp positions and color across 3 lights and 11 lamps, screen-aligned on/off/blink, calibration contrast, rectangle adjustment");
    }
}
