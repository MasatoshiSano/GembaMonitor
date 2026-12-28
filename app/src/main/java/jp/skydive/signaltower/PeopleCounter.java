package jp.skydive.signaltower;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Geometry and temporal confirmation for anonymous, simultaneous occupancy counts. */
final class PeopleCounter {
    static final int UNKNOWN = -1;
    static final float MIN_SCORE = .45f;
    static final long CONFIRM_MS = 450;
    static final long STALE_MS = 3000;

    static final class Person {
        final float left, top, right, bottom, score;
        Person(float left, float top, float right, float bottom, float score) {
            this.left = left; this.top = top; this.right = right; this.bottom = bottom; this.score = score;
        }
        boolean valid() {
            return score >= MIN_SCORE && left >= 0 && top >= 0 && right <= 1 && bottom <= 1
                && right > left && bottom > top;
        }
    }

    /** Count a detection once in each zone containing the centre of its bottom edge. */
    static int count(List<Person> people, float[] zone) {
        int count = 0;
        for (Person person : people) {
            float x = (person.left + person.right) / 2, y = person.bottom;
            if (x >= zone[0] && x <= zone[2] && y >= zone[1] && y <= zone[3]) count++;
        }
        return count;
    }

    /** Enlarge the union of monitored zones while retaining context above the feet. */
    static float[] inferenceCrop(List<float[]> zones){
        if(zones.isEmpty())return new float[]{0,0,1,1};
        float left=1,top=1,right=0,bottom=0;
        for(float[] zone:zones){left=Math.min(left,zone[0]);top=Math.min(top,zone[1]);right=Math.max(right,zone[2]);bottom=Math.max(bottom,zone[3]);}
        float horizontal=Math.max(.04f,(right-left)*.12f),vertical=Math.max(.15f,(bottom-top)*.25f);
        return new float[]{Math.max(0,left-horizontal),Math.max(0,top-vertical),Math.min(1,right+horizontal),Math.min(1,bottom+.06f)};
    }

    static List<Person> suppressDuplicates(List<Person> candidates) {
        ArrayList<Person> ordered = new ArrayList<>();
        for (Person person : candidates) if (person.valid()) ordered.add(person);
        Collections.sort(ordered,(a,b)->Float.compare(b.score,a.score));
        ArrayList<Person> accepted = new ArrayList<>();
        for (Person candidate : ordered) {
            boolean duplicate = false;
            for (Person other : accepted) if (iou(candidate, other) > .60f) { duplicate = true; break; }
            if (!duplicate) accepted.add(candidate);
        }
        return accepted;
    }

    private static float iou(Person a, Person b) {
        float overlap = Math.max(0, Math.min(a.right,b.right)-Math.max(a.left,b.left))
            * Math.max(0, Math.min(a.bottom,b.bottom)-Math.max(a.top,b.top));
        return overlap / ((a.right-a.left)*(a.bottom-a.top)+(b.right-b.left)*(b.bottom-b.top)-overlap);
    }

    static final class Temporal {
        int current = UNKNOWN, pending = UNKNOWN;
        long pendingSince, lastSample;
        int samples;

        int update(int observed, long elapsed) {
            if (observed < 0) { reset(); return current; }
            if (lastSample > 0 && (elapsed < lastSample || elapsed-lastSample > STALE_MS)) reset();
            lastSample = elapsed;
            if (observed == current) { pending = UNKNOWN; samples = 0; return current; }
            if (observed != pending) { pending = observed; pendingSince = elapsed; samples = 1; }
            else if (++samples >= 2 && elapsed-pendingSince >= CONFIRM_MS) { current = pending; pending = UNKNOWN; samples = 0; }
            return current;
        }

        int expire(long elapsed) {
            if (lastSample > 0 && elapsed-lastSample > STALE_MS) reset();
            return current;
        }

        void reset() { current = pending = UNKNOWN; pendingSince = lastSample = 0; samples = 0; }
    }

    private PeopleCounter() { }
}
