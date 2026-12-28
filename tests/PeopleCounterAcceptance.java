package jp.skydive.signaltower;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.List;

public final class PeopleCounterAcceptance {
    private static void check(boolean condition,String reason){if(!condition)throw new AssertionError(reason);}

    public static void main(String[] args){
        PeopleCounter.Person one=new PeopleCounter.Person(.12f,.10f,.30f,.78f,.9f);
        PeopleCounter.Person duplicate=new PeopleCounter.Person(.13f,.11f,.31f,.77f,.7f);
        PeopleCounter.Person two=new PeopleCounter.Person(.58f,.12f,.78f,.80f,.8f);
        PeopleCounter.Person weak=new PeopleCounter.Person(.32f,.10f,.40f,.75f,.2f);
        List<PeopleCounter.Person> detections=PeopleCounter.suppressDuplicates(Arrays.asList(one,duplicate,two,weak));
        check(detections.size()==2,"low confidence and duplicate boxes excluded");
        check(PeopleCounter.count(detections,new float[]{0,.7f,.5f,1})==1,"left area");
        check(PeopleCounter.count(detections,new float[]{.5f,.7f,1,1})==1,"right area");
        check(PeopleCounter.count(detections,new float[]{0,0,1,1})==2,"whole area and overlapping areas counted independently");
        check(PeopleCounter.count(detections,new float[]{0,0,1,.7f})==0,"feet must be inside the area");
        float[] crop=PeopleCounter.inferenceCrop(Arrays.asList(new float[]{.30f,.4f,.55f,.8f},new float[]{.33f,.6f,.45f,.8f}));
        check(crop[0]<.30f&&crop[1]<.4f&&crop[2]>.55f&&crop[3]>.8f&&crop[2]-crop[0]<.5f,"small monitoring zones are magnified with surrounding context");
        PeopleCounter.Temporal temporal=new PeopleCounter.Temporal();
        check(temporal.update(0,1000)==-1&&temporal.update(0,1500)==0,"confirmed empty area is zero, not unknown");
        check(temporal.update(2,2000)==0&&temporal.update(0,2500)==0,"single detection spike ignored");
        check(temporal.update(2,3000)==0&&temporal.update(2,3500)==2,"two stable observations confirm a change");
        check(temporal.update(2,4000)==2&&temporal.update(2,4500)==2,"stationary people retained");
        check(temporal.update(1,5000)==2&&temporal.update(1,5500)==1,"departure confirmed");
        check(temporal.expire(8501)==-1,"camera/detector gap becomes unknown");
        check(temporal.update(0,9000)==-1&&temporal.update(0,9500)==0,"recovery has a fresh confirmation");
        PeopleFrame wide=new PeopleFrame(4,2,0,4);
        PeopleCounter.Person mapped=wide.unpad(.25f,.25f,.75f,.75f,.9f);
        check(Math.abs(mapped.top)<.001f&&Math.abs(mapped.bottom-1)<.001f&&Math.abs(mapped.left-.25f)<.001f,"letterbox coordinates map back to preview");
        byte[] nv21={16,16,(byte)235,(byte)235,16,16,(byte)235,(byte)235,(byte)128,(byte)128,(byte)128,(byte)128};
        ByteBuffer rgb=ByteBuffer.allocate(4*4*3);wide.rgb(nv21,rgb);
        check((rgb.get(0)&255)==114&&(rgb.get((1*4)*3)&255)==0&&(rgb.get((1*4+3)*3)&255)>245,"NV21 black, white and border converted");
        PeopleFrame rotated=new PeopleFrame(4,2,90,4);rotated.rgb(nv21,rgb);
        check((rgb.get((0*4+1)*3)&255)==0&&(rgb.get((3*4+1)*3)&255)>245,"portrait rotation aligns with preview");
        PeopleFrame zoomed=new PeopleFrame(4,2,0,4,new float[]{.5f,0,1,1});zoomed.rgb(nv21,rgb);
        check((rgb.get(0)&255)>245&&Math.abs(zoomed.unpad(0,0,1,1,.9f).left-.5f)<.001f,"crop enlarges the monitored area and preserves global coordinates");
        System.out.println("PASS: anonymous person boxes, multi-area membership, duplicate exclusion, 0/1/2 stable occupancy, gap recovery, NV21 and rotated letterbox mapping");
    }
}
