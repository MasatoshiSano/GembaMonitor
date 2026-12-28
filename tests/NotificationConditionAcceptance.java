package jp.skydive.signaltower;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

public final class NotificationConditionAcceptance {
    private static void check(boolean result,String message){if(!result)throw new AssertionError(message);}

    public static void main(String[] args){
        int checked=0;
        for(int count=1;count<=5;count++){
            for(int key=0;key<Detector.countStates(count);key++){
                NotificationCondition condition=new NotificationCondition(count,key);
                check(condition.key()==key,"saved condition preserves all positions");
                for(int lamp=0;lamp<count;lamp++)check(condition.state(lamp)==Detector.lamp(key,lamp,count),"saved lamp state matches visual condition");
                checked++;
            }
        }
        NotificationCondition draft=new NotificationCondition(3,Detector.UNKNOWN);
        check(Arrays.equals(draft.states(),new int[]{0,0,0}),"new condition has explicit off choices");
        draft.select(0,Detector.BLINK);draft.select(2,Detector.ON);
        check(draft.key()==Detector.combine(2,0,1),"red/trouble and repeated-color position choices remain independent");
        int[] snapshot=draft.states();snapshot[0]=0;check(draft.state(0)==Detector.BLINK,"preview cannot change draft");
        Set<Integer> saved=new HashSet<>(Arrays.asList(Detector.combine(2,0,1),Detector.combine(1,1,1)));
        check(!NotificationCondition.canSave(saved,-1,draft.key()),"adding an existing condition must not overwrite it");
        check(NotificationCondition.canSave(saved,draft.key(),draft.key()),"editing the existing condition may save");
        check(!NotificationCondition.canSave(saved,draft.key(),Detector.combine(1,1,1)),"changing condition cannot overwrite another saved rule");
        draft.select(1,Detector.BLINK);
        check(NotificationCondition.canSave(saved,Detector.combine(2,0,1),draft.key()),"changing to an unused condition may save");
        System.out.println("PASS: visual notification conditions round-trip all "+checked+" combinations, exact lamp selection, duplicate prevention and editing");
    }
}
