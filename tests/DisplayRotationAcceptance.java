package jp.skydive.signaltower;

/** The same sensor-space region must be sampled after every display rotation. */
public final class DisplayRotationAcceptance {
    private static void check(boolean value,String why){if(!value)throw new AssertionError(why);}
    private static void equal(float[] a,float[] b,String why){
        check(a!=null&&b!=null&&a.length==b.length,why);
        for(int i=0;i<a.length;i++)check(Math.abs(a[i]-b[i])<.0001f,why+" at "+i+": "+a[i]+" / "+b[i]);
    }
    public static void main(String[] args){
        float[] landscape={.12f,.21f,.38f,.53f};
        int[] turns={0,90,180,270};
        equal(new float[]{.47f,.12f,.79f,.38f},DisplayRotation.rect(landscape,90,0),"portrait clockwise");
        equal(new float[]{.21f,.62f,.53f,.88f},DisplayRotation.rect(landscape,90,180),"reverse portrait");
        equal(new float[]{.62f,.47f,.88f,.79f},DisplayRotation.rect(landscape,90,270),"reverse landscape");
        for(int from:turns)for(int to:turns){
            float[] r=DisplayRotation.rect(landscape,from,to);
            equal(landscape,DisplayRotation.rect(r,to,from),"round trip "+from+" -> "+to);
            equal(new float[]{0,0,0,0},DisplayRotation.rect(new float[]{0,0,0,0},from,to),"unregistered region stays empty");
        }
        // Simulate a camera whose sensor orientation is 90 degrees (legacy landscape = no rotation).
        int w=120,h=80;byte[] frame=new byte[w*h*3/2];
        for(int y=0;y<h;y++)for(int x=0;x<w;x++)frame[y*w+x]=(byte)(x>=10&&x<48&&y>=14&&y<46?205:35);
        for(int i=w*h;i<frame.length;i++)frame[i]=(byte)128;
        float[] expected=FrameFeatures.sample(frame,w,h,0,landscape[0],landscape[1],landscape[2],landscape[3]);
        for(int rotation:turns){
            float[] r=DisplayRotation.rect(landscape,90,rotation);
            equal(expected,FrameFeatures.sample(frame,w,h,(90-rotation+360)%360,r[0],r[1],r[2],r[3]),"same calibrated NV21 region "+rotation);
            equal(landscape,DisplayRotation.rect(r,rotation,90),"serialization retains original landscape basis");
        }
        System.out.println("PASS: all quarter-turn rectangle transforms, legacy coordinate round trips, empty regions and NV21 sampling");
    }
}
