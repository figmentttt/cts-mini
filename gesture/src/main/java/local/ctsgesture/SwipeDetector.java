package local.ctsgesture;

import java.util.BitSet;

/** Consumes only touch-screen events; retains just the current gesture, never a log. */
public final class SwipeDetector {
    private final double maxX, maxY;
    private final Runnable matched;
    private final BitSet contacts = new BitSet();
    private int slot, primary = -1;
    private double x = -1, y = -1, sx, sy;
    private long started;
    private boolean initialized, eligible, blocked;

    public SwipeDetector(int maxX, int maxY, Runnable matched) {
        this.maxX = maxX; this.maxY = maxY; this.matched = matched;
    }
    private void reset() {
        contacts.clear(); primary = -1; slot = 0;
        initialized = eligible = blocked = false; x = y = -1;
    }
    private void frame() {
        if (primary < 0 || x < 0 || y < 0) return;
        if (!initialized) {
            initialized = true; sx = x; sy = y;
            eligible = !blocked && contacts.cardinality() == 1 && sx >= .35 && sx <= .65
                    && sy >= .88 && sy <= .965;
        } else if (Math.abs(x - sx) > .055 || y < sy - .018) {
            eligible = false;
        }
    }
    private long time(String line, long fallback) {
        try {
            int a = line.indexOf('['), b = line.indexOf(']');
            return (long) (Double.parseDouble(line.substring(a + 1, b).trim()) * 1000);
        } catch (Exception ignored) { return fallback; }
    }
    public void accept(String line, long fallbackTime) {
        if (line.contains("SYN_DROPPED")) { reset(); return; }
        if (line.contains("SYN_REPORT")) { frame(); return; }
        if (!line.contains("EV_ABS")) return;
        String trimmed = line.trim();
        long value;
        try { value = Long.parseLong(trimmed.substring(trimmed.lastIndexOf(' ') + 1), 16); }
        catch (Exception e) { return; }
        if (line.contains("ABS_MT_SLOT")) {
            if (value >= 0 && value < 64) slot = (int) value;
            else reset();
        } else if (line.contains("ABS_MT_TRACKING_ID")) {
            if (value == 0xffffffffL) {
                if (slot == primary) {
                    frame();
                    long elapsed = time(line, fallbackTime) - started;
                    boolean trigger = initialized && eligible && contacts.cardinality() == 1
                            && y >= .96 && y - sy >= .031
                            && elapsed >= 40 && elapsed <= 750;
                    primary = -1; initialized = eligible = blocked = false; x = y = -1;
                    contacts.clear(slot);
                    if (trigger) matched.run();
                } else {
                    contacts.clear(slot);
                }
            } else {
                boolean first = contacts.isEmpty();
                contacts.set(slot);
                if (first) {
                    primary = slot; x = y = -1; initialized = eligible = blocked = false;
                    started = time(line, fallbackTime);
                } else {
                    eligible = false; blocked = true;
                }
            }
        } else if (slot == primary) {
            if (line.contains("ABS_MT_POSITION_X")) x = value / maxX;
            else if (line.contains("ABS_MT_POSITION_Y")) y = value / maxY;
        }
    }
}
