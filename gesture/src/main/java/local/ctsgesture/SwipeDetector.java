package local.ctsgesture;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;

import local.ctsgesture.GestureTemplate.Pt;

/** Holds a candidate only if the touch started near the registered location. */
public final class SwipeDetector {
    private final double maxX, maxY;
    private final GestureTemplate tpl;
    private final int sens;
    private final Runnable matched;
    private final BitSet contacts = new BitSet();
    private final ArrayList<Pt> path = new ArrayList<>();
    private int slot, primary = -1;
    private double x = -1, y = -1;
    private long started, firstTapEnd = -10000;
    private Pt firstTap;
    private boolean initialized, eligible, blocked;

    public SwipeDetector(int maxX, int maxY, GestureTemplate tpl, int sens, Runnable matched) {
        this.maxX = maxX; this.maxY = maxY; this.tpl = tpl; this.sens = sens; this.matched = matched;
    }
    private void reset() {
        contacts.clear(); primary = -1; slot = 0;
        initialized = eligible = blocked = false; x = y = -1; path.clear();
        firstTap = null;
    }
    private void frame() {
        if (primary < 0 || x < 0 || y < 0) return;
        Pt pt = new Pt(x, y);
        if (!initialized) {
            initialized = true;
            eligible = !blocked && contacts.cardinality() == 1 && tpl.near(pt, sens);
            if (!eligible) firstTap = null;
        }
        if (!eligible) return;
        if (path.size() >= 512) { eligible = false; path.clear(); firstTap = null; return; }
        if (path.isEmpty() || GestureTemplate.dist(path.get(path.size()-1), pt) >= .0008)
            path.add(pt);
    }
    private long time(String line, long fallback) {
        try {
            int a = line.indexOf('['), b = line.indexOf(']');
            return (long)(Double.parseDouble(line.substring(a+1,b).trim()) * 1000);
        } catch (Exception ignored) { return fallback; }
    }
    private boolean recognized(long end) {
        long elapsed = end - started;
        if (!initialized || !eligible || contacts.cardinality() != 1 || path.isEmpty()) {
            firstTap = null; return false;
        }
        if (tpl.doubleTap) {
            if (elapsed < 15 || elapsed > 450 || GestureTemplate.length(path) > .020) {
                firstTap = null; return false;
            }
            Pt p = path.get(0);
            boolean yes = firstTap != null && started - firstTapEnd >= 25
                    && started - firstTapEnd <= 480 && GestureTemplate.dist(firstTap,p) <= .035;
            if (yes) firstTap = null;
            else { firstTap = p; firstTapEnd = end; }
            return yes;
        }
        return elapsed >= 35 && elapsed <= 2500 && tpl.matches(path, sens);
    }
    public void accept(String line, long fallbackTime) {
        if (line.contains("SYN_DROPPED")) { reset(); return; }
        if (line.contains("SYN_REPORT")) { frame(); return; }
        if (!line.contains("EV_ABS")) return;
        String trimmed = line.trim();
        long value;
        try { value = Long.parseLong(trimmed.substring(trimmed.lastIndexOf(' ')+1),16); }
        catch (Exception e) { return; }
        if (line.contains("ABS_MT_SLOT")) {
            if (value >= 0 && value < 64) slot = (int)value; else reset();
        } else if (line.contains("ABS_MT_TRACKING_ID")) {
            if (value == 0xffffffffL) {
                if (slot == primary) {
                    frame();
                    boolean trigger = recognized(time(line,fallbackTime));
                    primary = -1; initialized = eligible = blocked = false;
                    x = y = -1; path.clear(); contacts.clear(slot);
                    if (trigger) matched.run();
                } else contacts.clear(slot);
            } else {
                boolean first = contacts.isEmpty();
                contacts.set(slot);
                if (first) {
                    primary = slot; x = y = -1; initialized = eligible = blocked = false;
                    path.clear(); started = time(line,fallbackTime);
                } else {
                    eligible = false; blocked = true; path.clear(); firstTap = null;
                }
            }
        } else if (slot == primary) {
            if (line.contains("ABS_MT_POSITION_X")) x = value/maxX;
            else if (line.contains("ABS_MT_POSITION_Y")) y = value/maxY;
        }
    }
}
