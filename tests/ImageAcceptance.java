import jp.skydive.signaltower.Detector;
import jp.skydive.signaltower.FrameFeatures;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Image input tests using the same ROI sampling and detection code as Android. */
public final class ImageAcceptance {
    private static final int[] CENTER_X={220,480,740};
    private static final int[] COUNT={3,3,5};
    private static final String[][] COLORS={{"赤","黄","緑"},{"青","白","青"},{"赤","黄","緑","青","白"}};
    private static final int[][] STEADY={{1,0,0},{0,1,1},{1,0,1,0,1}};
    private static final int[][] PHASE_A={{0,1,0},{1,0,0},{0,0,1,0,0}};
    private static final int[][] PHASE_B={{1,1,0},{1,1,1},{1,0,1,1,0}};
    private static final int[][] BLINK={{2,1,0},{1,2,2},{2,0,1,2,0}};
    private static int checks;

    private static class Frame {
        byte[] data;
        int width,height;
        Frame(BufferedImage image){
            width=image.getWidth();height=image.getHeight();
            data=nv21(image);
        }
        float[] sample(int machine,int lamp,int orientation){
            int x=CENTER_X[machine],y=110+64*lamp;
            return FrameFeatures.sample(data,width,height,orientation,(x-43)/960f,(y-17)/540f,(x+43)/960f,(y+17)/540f);
        }
    }
    private static class Lamp {
        List<float[]> on=new ArrayList<>(),off=new ArrayList<>();
        Detector.Temporal timer=new Detector.Temporal();
    }
    private static Frame image(String name)throws Exception{
        BufferedImage input=ImageIO.read(new File("tests/fixtures/"+name+".png"));
        if(input==null)throw new AssertionError("Could not read fixture "+name);
        return new Frame(input);
    }
    private static int clamp(int value){return Math.max(0,Math.min(255,value));}
    private static byte[] nv21(BufferedImage input){
        int w=input.getWidth(),h=input.getHeight();
        if(w%2!=0||h%2!=0)throw new IllegalArgumentException("NV21 requires even dimensions");
        byte[] output=new byte[w*h*3/2];
        for(int y=0;y<h;y++)for(int x=0;x<w;x++){
            int rgb=input.getRGB(x,y),r=(rgb>>16)&255,g=(rgb>>8)&255,b=rgb&255;
            output[y*w+x]=(byte)clamp(((66*r+129*g+25*b+128)>>8)+16);
        }
        for(int y=0;y<h;y+=2)for(int x=0;x<w;x+=2){
            int r=0,g=0,b=0;
            for(int dy=0;dy<2;dy++)for(int dx=0;dx<2;dx++){
                int rgb=input.getRGB(x+dx,y+dy);
                r+=(rgb>>16)&255;g+=(rgb>>8)&255;b+=rgb&255;
            }
            r/=4;g/=4;b/=4;
            int uv=w*h+(y/2)*w+x;
            output[uv]=(byte)clamp(((112*r-94*g-18*b+128)>>8)+128);
            output[uv+1]=(byte)clamp(((-38*r-74*g+112*b+128)>>8)+128);
        }
        return output;
    }
    private static void equal(int expected,int actual,String description){
        checks++;
        if(expected!=actual)throw new AssertionError(description+": expected "+expected+", got "+actual);
    }
    private static int classify(Frame frame,Lamp[][] lamps,int machine,int lamp,int orientation){
        Lamp target=lamps[machine][lamp];
        return Detector.classify(frame.sample(machine,lamp,orientation),target.off,target.on);
    }
    private static void checkFrame(Frame frame,Lamp[][] lamps,int[][] expected,int orientation,String name){
        for(int m=0;m<COUNT.length;m++)for(int i=0;i<COUNT[m];i++)
            equal(expected[m][i],classify(frame,lamps,m,i,orientation),name+" tower "+(m+1)+" lamp "+(i+1));
    }
    private static void checkTemporal(Frame a,Frame b,Lamp[][] lamps,int[][] expected,String name,long time){
        for(Lamp[] machine:lamps)for(Lamp lamp:machine)lamp.timer.reset();
        for(long t=0;t<=time;t+=100){
            Frame current=b==null||t/500%2==0?a:b;
            for(int m=0;m<COUNT.length;m++){
                int[] actual=new int[COUNT[m]];
                for(int i=0;i<COUNT[m];i++)actual[i]=lamps[m][i].timer.update(classify(current,lamps,m,i,0),t);
                if(t>=4000){
                    for(int i=0;i<COUNT[m];i++)equal(expected[m][i],actual[i],name+" tower "+(m+1)+" lamp "+(i+1)+" t="+t);
                    equal(Detector.combine(expected[m]),Detector.combine(actual),name+" tower state "+Detector.label(Detector.combine(expected[m]),COLORS[m]));
                }
            }
        }
    }
    private static void checkColor(String expected,String actual,String description){
        checks++;
        if(expected==null?actual!=null:!expected.equals(actual))throw new AssertionError(description+": expected "+expected+", got "+actual);
    }
    private static void checkPalette(){
        int[] rgb={0xff190f,0xffd500,0x24e844,0x187aff,0xffffff,0xff7100,0xb644eb,0x22d7ed};
        for(int p=0;p<Detector.PALETTE.length;p++){
            BufferedImage swatch=new BufferedImage(32,32,BufferedImage.TYPE_INT_RGB);
            for(int y=0;y<32;y++)for(int x=0;x<32;x++)swatch.setRGB(x,y,rgb[p]);
            float[] sample=FrameFeatures.sample(nv21(swatch),32,32,0,0,0,1,1);
            checkColor(Detector.PALETTE[p],FrameFeatures.suggestColor(sample),"palette swatch "+Detector.PALETTE[p]);
        }
        checkColor(null,FrameFeatures.suggestColor(null),"missing ROI");
        int[] cameraColors={0xf36e54,0xf4ee1d,0x5af7ba};
        String[] expected={"赤","黄","緑"};
        for(int i=0;i<cameraColors.length;i++){
            BufferedImage swatch=new BufferedImage(32,32,BufferedImage.TYPE_INT_RGB);
            for(int y=0;y<32;y++)for(int x=0;x<32;x++)swatch.setRGB(x,y,cameraColors[i]);
            checkColor(expected[i],FrameFeatures.suggestColor(FrameFeatures.sample(nv21(swatch),32,32,0,0,0,1,1)),"camera display color approximation "+expected[i]);
        }
    }
    public static void main(String[] args)throws Exception{
        Lamp[][] lamps=new Lamp[COUNT.length][];
        for(int m=0;m<COUNT.length;m++){lamps[m]=new Lamp[COUNT[m]];for(int i=0;i<COUNT[m];i++)lamps[m][i]=new Lamp();}
        for(String light:new String[]{"morning","day","night"}){
            Frame off=image(light+"_off"),on=image(light+"_on");
            for(int m=0;m<COUNT.length;m++)for(int i=0;i<COUNT[m];i++){
                lamps[m][i].off.add(off.sample(m,i,0));lamps[m][i].on.add(on.sample(m,i,0));
                checkColor(COLORS[m][i],FrameFeatures.suggestColor(on.sample(m,i,0)),light+" illuminated tower "+m+" lamp "+i);
                checkColor(null,FrameFeatures.suggestColor(off.sample(m,i,0)),light+" unlit tower "+m+" lamp "+i);
            }
        }
        checkPalette();
        Frame steady=image("held_steady"),phaseA=image("blink_a"),phaseB=image("blink_b");
        checkFrame(steady,lamps,STEADY,0,"held-out steady");
        checkFrame(phaseA,lamps,PHASE_A,0,"held-out blink A");
        checkFrame(phaseB,lamps,PHASE_B,0,"held-out blink B");
        BufferedImage original=ImageIO.read(new File("tests/fixtures/held_steady.png"));
        BufferedImage rotated=new BufferedImage(original.getHeight(),original.getWidth(),BufferedImage.TYPE_INT_RGB);
        for(int y=0;y<original.getHeight();y++)for(int x=0;x<original.getWidth();x++)rotated.setRGB(y,original.getWidth()-1-x,original.getRGB(x,y));
        checkFrame(new Frame(rotated),lamps,STEADY,90,"held-out rotated frame");
        checkTemporal(steady,null,lamps,STEADY,"steady",7000);
        checkTemporal(phaseA,phaseB,lamps,BLINK,"alternating 500 ms",10000);
        System.out.println("PASS: 9 controlled PNG inputs, 3 towers / 11 lamps, 3 illuminations, held-out steady/blink, automatic color and unknown decisions, full palette, repeated colors, 90-degree camera mapping ("+checks+" checks)");
    }
}
