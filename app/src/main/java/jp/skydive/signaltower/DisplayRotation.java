package jp.skydive.signaltower;

/** Convert normalized preview rectangles between display rotations without changing lamp order. */
final class DisplayRotation {
    // Previous releases used Android's normal landscape orientation on phones.
    static final int LEGACY_LANDSCAPE = 90;

    static float[] rect(float[] r, int fromDisplay, int toDisplay) {
        if (r[2] <= r[0] || r[3] <= r[1]) return r.clone();
        // Camera display orientation is sensor orientation minus display rotation.
        switch ((fromDisplay - toDisplay + 360) % 360) {
            case 0: return r.clone();
            case 90: return new float[]{1-r[3], r[0], 1-r[1], r[2]};
            case 180: return new float[]{1-r[2], 1-r[3], 1-r[0], 1-r[1]};
            case 270: return new float[]{r[1], 1-r[2], r[3], 1-r[0]};
            default: throw new IllegalArgumentException("Expected a quarter-turn display rotation");
        }
    }
    private DisplayRotation() {}
}
