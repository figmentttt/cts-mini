package local.ctsgesture;
public final class SwipeDetectorTest {
    private static int matches;
    private static void abs(SwipeDetector d, String label, int value, long time) {
        d.accept("EV_ABS " + label + " " + String.format("%08x", value), time);
    }
    private static void syn(SwipeDetector d, long time) { d.accept("EV_SYN SYN_REPORT 00000000", time); }
    private static void swipe(int x0, int y0, int x1, int y1, long millis, boolean multi, boolean release) {
        SwipeDetector d = new SwipeDetector(4095, 4095, () -> matches++);
        abs(d, "ABS_MT_TRACKING_ID", 123, 1000);
        abs(d, "ABS_MT_POSITION_X", x0, 1000);
        abs(d, "ABS_MT_POSITION_Y", y0, 1000);
        syn(d, 1000);
        if (multi) {
            abs(d, "ABS_MT_SLOT", 1, 1030);
            abs(d, "ABS_MT_TRACKING_ID", 456, 1030);
            abs(d, "ABS_MT_TRACKING_ID", -1, 1040);
            abs(d, "ABS_MT_SLOT", 0, 1040);
        }
        abs(d, "ABS_MT_POSITION_X", x1, 1000 + millis);
        abs(d, "ABS_MT_POSITION_Y", y1, 1000 + millis);
        syn(d, 1000 + millis);
        if (release) abs(d, "ABS_MT_TRACKING_ID", -1, 1000 + millis + 10);
    }
    private static void expect(int expected) {
        if (matches != expected) throw new AssertionError("Expected " + expected + ", got " + matches);
    }
    public static void main(String[] args) {
        // User's calibrated downward movement, followed by a normal synthetic release.
        swipe(0x979, 0xed8, 0x98f, 0xf7f, 145, false, true); expect(1);
        swipe(100, 3800, 100, 4000, 160, false, true); expect(1);
        swipe(2200, 3900, 2200, 3650, 160, false, true); expect(1);
        swipe(2200, 3800, 2200, 4000, 900, false, true); expect(1);
        swipe(2200, 3800, 2200, 4000, 150, true, true); expect(1);
        swipe(2200, 3800, 2200, 4000, 150, false, false); expect(1);
        swipe(2200, 3800, 2700, 4000, 150, false, true); expect(1);
        System.out.println("Swipe detector: 7 tests passed.");
    }
}
