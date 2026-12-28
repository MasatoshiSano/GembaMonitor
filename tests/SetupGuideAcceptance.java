package jp.skydive.signaltower;

import static jp.skydive.signaltower.SetupGuide.*;

public final class SetupGuideAcceptance {
    private static void check(boolean condition,String description){if(!condition)throw new AssertionError(description);}
    public static void main(String[] args){
        int[] steps={FIX,NEW_AREA,NAME,COUNT,REGION,COLOR,OFF,DONE};
        for(int i=0;i<steps.length;i++)check(stepNumber(steps[i])==i+1,"eight-step progress");
        check(stepNumber(AREA)==2&&stepNumber(ON)==6,"resumed and individual steps retain progress");
        for(int count=1;count<=5;count++)for(int lamp=0;lamp<count;lamp++){
            check(afterRegion(lamp,count)==(lamp+1<count?REGION:COLOR),"top-to-bottom "+count+" lamps");
        }
        check(resumeStep(false,0,0,0)==AREA,"resume missing tower area");
        check(resumeStep(true,2,0,0)==REGION,"resume missing region");
        check(resumeStep(true,-1,0,0)==COLOR,"resume missing on sample");
        check(resumeStep(true,-1,-1,0)==OFF,"resume missing off sample");
        check(!ready(true,-1,-1,0),"cannot monitor incomplete calibration");
        check(ready(true,-1,-1,-1),"all samples ready");
        System.out.println("PASS: guided setup progress, 1–5 lamps, incomplete setup resume and monitoring readiness");
    }
}
