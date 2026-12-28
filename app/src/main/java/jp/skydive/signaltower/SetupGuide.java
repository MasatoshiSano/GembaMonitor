package jp.skydive.signaltower;

/** Shared navigation rules for the guided registration and resuming incomplete setups. */
final class SetupGuide {
    static final int SETUP_HOME=0, FIX=1, NEW_AREA=2, NAME=3, COUNT=4,
            AREA=5, REGION=6, COLOR=7, ON=8, OFF=9, DONE=10, AUTO_REGION=11, REVIEW_REGION=12;
    static final int TOTAL_STEPS=8;

    private SetupGuide() { }

    static int stepNumber(int stage) {
        switch(stage) {
            case FIX: return 1;
            case NEW_AREA: case AREA: return 2;
            case NAME: return 3;
            case COUNT: return 4;
            case REGION: case AUTO_REGION: case REVIEW_REGION: return 5;
            case COLOR: case ON: return 6;
            case OFF: return 7;
            case DONE: return 8;
            default: return 0;
        }
    }

    static int resumeStep(boolean hasArea, int missingRegion, int missingOn, int missingOff) {
        if (!hasArea) return AREA;
        if (missingRegion >= 0) return REGION;
        if (missingOn >= 0) return COLOR;
        if (missingOff >= 0) return OFF;
        return DONE;
    }

    static int afterRegion(int lampIndex, int lampCount) {
        if(lampCount < 1 || lampCount > 5 || lampIndex < 0 || lampIndex >= lampCount)
            throw new IllegalArgumentException("Invalid lamp position");
        return lampIndex+1 < lampCount ? REGION : COLOR;
    }

    static boolean ready(boolean hasArea, int missingRegion, int missingOn, int missingOff) {
        return resumeStep(hasArea, missingRegion, missingOn, missingOff)==DONE;
    }
}
