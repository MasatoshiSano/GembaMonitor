package jp.skydive.signaltower;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

public final class Detector {
    public static final String[] COLORS = {"赤", "黄", "青"};
    public static final String[] STATES = {"消灯", "点灯", "点滅"};
    public static final int UNKNOWN = -1, OFF = 0, ON = 1, BLINK = 2;
    public static final String[] PALETTE = {"赤", "黄", "緑", "青", "白", "橙", "紫", "水色"};
    public static final String[] HEX_COLORS = {"#d32f2f", "#eab308", "#16803d", "#0784d9", "#ffffff", "#ea7125", "#9333ea", "#38bdf8"};
    public static int countStates(int lamps){if(lamps<1||lamps>5)throw new IllegalArgumentException("lamp count");int result=1;for(int i=0;i<lamps;i++)result*=3;return result;}
    public static int combine(int... lamps) {
        countStates(lamps.length);
        int result=0;
        for(int lamp:lamps){if(lamp<0||lamp>2)return UNKNOWN;result=result*3+lamp;}
        return result;
    }
    public static int lamp(int state,int index){return lamp(state,index,3);}
    public static int lamp(int state,int index,int count){
        int total=countStates(count);
        if(state<0||state>=total||index<0||index>=count)return UNKNOWN;
        int divisor=total/3;
        for(int i=0;i<index;i++)divisor/=3;
        return state/divisor%3;
    }
    public static String label(int state){return label(state,COLORS);}
    public static String label(int state,String[] colors){
        if(state<0||state>=countStates(colors.length))return "判定待ち";
        StringBuilder result=new StringBuilder();
        for(int i=0;i<colors.length;i++){
            if(i>0)result.append(" / ");
            result.append(lampLabel(colors,i)).append(STATES[lamp(state,i,colors.length)]);
        }
        return result.toString();
    }
    public static String lampLabel(String[] colors,int index){return (index+1)+"段 "+colors[index];}
    public static int colorIndex(String color){for(int i=0;i<PALETTE.length;i++)if(PALETTE[i].equals(color))return i;return 0;}
    public static String colorHex(String color){return HEX_COLORS[colorIndex(color)];}
    public static int classify(float[] feature, List<float[]> off, List<float[]> on) {
        if (off.isEmpty() || on.isEmpty()) return UNKNOWN;
        double a = distance(feature, off), b = distance(feature, on);
        return Math.abs(a-b) < 0.025 ? UNKNOWN : a < b ? OFF : ON;
    }
    static boolean distinctSample(float[] feature,List<float[]> opposite){return opposite.isEmpty()||distance(feature,opposite)>=0.06;}
    private static double distance(float[] feature, List<float[]> refs) {
        double best = Double.POSITIVE_INFINITY;
        for (float[] ref : refs) {
            double d = 0;
            for (int i=0; i<feature.length; i++) { double diff=feature[i]-ref[i]; d+=diff*diff; }
            best=Math.min(best, Math.sqrt(d));
        }
        return best;
    }
    public static final class Temporal {
        private final ArrayDeque<Long> changes = new ArrayDeque<>();
        private int last=UNKNOWN, candidate=UNKNOWN, state=UNKNOWN;
        private long start=-1, candidateAt, lastGood=-1;
        public int update(int value, long now) {
            if(value == UNKNOWN) {
                if(lastGood>=0 && now-lastGood>1000) reset();
                return state;
            }
            lastGood=now;
            if(start<0) start=now;
            if(candidate!=value){ candidate=value; candidateAt=now; }
            if(now-candidateAt>=150 && last!=candidate) {
                if(last!=UNKNOWN) changes.add(now);
                last=candidate;
            }
            while(!changes.isEmpty() && now-changes.peekFirst()>3000) changes.removeFirst();
            if(changes.size()>=3) state=BLINK;
            else if(changes.isEmpty() && last!=UNKNOWN && now-start>=3000 && now-candidateAt>=1600) state=last;
            return state;
        }
        public void reset() { changes.clear(); last=candidate=state=UNKNOWN; start=lastGood=-1; }
    }
    private Detector(){}
}
