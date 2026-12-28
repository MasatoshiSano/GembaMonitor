package jp.skydive.signaltower;

import java.util.Set;

/** Exact, position-ordered notification condition shared by the editor and saved-rule list. */
final class NotificationCondition {
    private final int[] lamps;

    NotificationCondition(int count,int state) {
        Detector.countStates(count);
        lamps=new int[count];
        for(int i=0;i<count;i++){
            int lamp=Detector.lamp(state,i,count);
            lamps[i]=lamp>=0?lamp:Detector.OFF;
        }
    }

    void select(int position,int state){
        if(state<Detector.OFF||state>Detector.BLINK)throw new IllegalArgumentException("Lamp state");
        lamps[position]=state;
    }

    int state(int position){return lamps[position];}
    int[] states(){return lamps.clone();}
    int key(){return Detector.combine(lamps);}

    static boolean canSave(Set<Integer> existing,int original,int target){
        return target==original||!existing.contains(target);
    }
}
