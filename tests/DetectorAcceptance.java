import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import jp.skydive.signaltower.Detector;

public final class DetectorAcceptance {
    private static int checks;

    private static void equal(int expected, int actual, String context) {
        checks++;
        if (expected != actual) {
            throw new AssertionError(context + ": expected " + expected + ", got " + actual);
        }
    }

    private static void calibration() {
        List<float[]> off = Arrays.asList(new float[]{.20f, .15f, .12f}, new float[]{.12f, .08f, .05f});
        List<float[]> on = Arrays.asList(new float[]{.85f, .24f, .10f}, new float[]{.65f, .11f, .05f});
        equal(Detector.OFF, Detector.classify(new float[]{.22f,.14f,.13f}, off, on), "day OFF");
        equal(Detector.OFF, Detector.classify(new float[]{.11f,.08f,.07f}, off, on), "night OFF");
        equal(Detector.ON, Detector.classify(new float[]{.83f,.22f,.11f}, off, on), "day ON");
        equal(Detector.ON, Detector.classify(new float[]{.63f,.10f,.07f}, off, on), "night ON");
        equal(Detector.UNKNOWN, Detector.classify(new float[]{.5f,.5f,.5f}, Collections.emptyList(), on), "uncalibrated");
        List<float[]> dark = Collections.singletonList(new float[]{.2f,.2f,.2f});
        List<float[]> light = Collections.singletonList(new float[]{.8f,.8f,.8f});
        equal(Detector.UNKNOWN, Detector.classify(new float[]{.5f,.5f,.5f}, dark, light), "ambiguous reference distance");
    }

    private static int physicalValue(int state, long elapsed) {
        return state == Detector.BLINK ? (int)(elapsed / 500 % 2) : state;
    }

    private static void combinations() {
        int[] counts = {3, 9, 27, 81, 243};
        for (int lampCount=1; lampCount<=5; lampCount++) {
            equal(counts[lampCount-1], Detector.countStates(lampCount), "number of possible states");
            for (int expected=0; expected<counts[lampCount-1]; expected++) {
                int[] wanted = new int[lampCount];
                Detector.Temporal[] timers = new Detector.Temporal[lampCount];
                int[] actual = new int[lampCount];
                int remaining = expected;
                for (int k=lampCount-1; k>=0; k--) {
                    wanted[k] = remaining % 3;
                    remaining /= 3;
                    timers[k] = new Detector.Temporal();
                }
                for (long t=0; t<=7000; t+=100) {
                    for (int k=0; k<lampCount; k++) actual[k] = timers[k].update(physicalValue(wanted[k], t), t);
                    if (t < 4000) continue;
                    int state = Detector.combine(actual);
                    equal(expected, state, "combination stable at " + t);
                    for (int k=0; k<lampCount; k++) equal(wanted[k], Detector.lamp(state,k,lampCount), "extract lamp " + k);
                }
            }
        }
        String repeated = Detector.label(Detector.combine(Detector.ON,Detector.OFF,Detector.BLINK),new String[]{"青","白","青"});
        if (!repeated.contains("1段 青点灯") || !repeated.contains("2段 白消灯") || !repeated.contains("3段 青点滅")) {
            throw new AssertionError("Repeated colors must be distinguished by position: " + repeated);
        }
        checks++;
    }

    private static void changesAndDropout() {
        Detector.Temporal otherMachine = new Detector.Temporal();
        Detector.Temporal lamp = new Detector.Temporal();
        equal(Detector.UNKNOWN, lamp.update(Detector.OFF,0), "initial OFF not yet confirmed");
        otherMachine.update(Detector.OFF,0);
        int before = Detector.UNKNOWN;
        int other = Detector.UNKNOWN;
        int changes = 0;
        for (long t=100; t<=16000; t+=100) {
            int value = t < 4000 ? Detector.OFF : t < 9000 ? physicalValue(Detector.BLINK, t-4000) : Detector.ON;
            int next = lamp.update(value,t);
            other = otherMachine.update(Detector.OFF,t);
            if (next != before && next != Detector.UNKNOWN) changes++;
            before = next;
            if (t >= 3000) equal(Detector.OFF, other, "machine isolation");
            if (t >= 6400 && t < 9000) equal(Detector.BLINK, next, "stable blink without alternating states");
        }
        equal(3, changes, "initial baseline, blink, recovery");
        equal(Detector.ON, before, "steady recovery");
        for (long t=16100;t<=17200;t+=100) before=lamp.update(Detector.UNKNOWN,t);
        equal(Detector.UNKNOWN, before, "uncertain input must become unknown");
        equal(Detector.OFF, otherMachine.update(Detector.OFF,17200), "other machine remains independent");
        equal(Detector.UNKNOWN, Detector.combine(Detector.OFF,Detector.UNKNOWN,Detector.ON), "unknown is not OFF");
    }

    public static void main(String[] args) {
        calibration();
        combinations();
        changesAndDropout();
        System.out.println("PASS: all 363 combinations across 1–5 lamps (including 243 for five lamps), repeated colors, calibration, temporal stability/recovery, isolation and missing input (" + checks + " checks)");
    }
}
