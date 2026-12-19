package local.ctsgesture;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The only saved coordinates are the gesture the user deliberately registers. */
public final class GestureTemplate {
    public static final int N = 24;
    public static final double MIN_STROKE = .032;
    public static final class Pt {
        public final double x, y;
        public Pt(double x, double y) { this.x = x; this.y = y; }
    }
    public final boolean doubleTap;
    public final List<Pt> pts;
    private GestureTemplate(boolean dt, List<Pt> pts) {
        this.doubleTap = dt; this.pts = List.copyOf(pts);
    }
    private static boolean valid(Pt p) {
        return Double.isFinite(p.x) && Double.isFinite(p.y)
                && p.x >= 0 && p.x <= 1 && p.y >= 0 && p.y <= 1;
    }
    public static double dist(Pt a, Pt b) { return Math.hypot(a.x - b.x, a.y - b.y); }
    public static double length(List<Pt> p) {
        double len = 0;
        for (int i = 1; i < p.size(); i++) len += dist(p.get(i - 1), p.get(i));
        return len;
    }
    public static List<Pt> sample(List<Pt> p) {
        if (p.size() < 2) return List.copyOf(p);
        double len = length(p);
        if (len < 1e-9) return List.of(p.get(0));
        ArrayList<Pt> out = new ArrayList<>(N);
        out.add(p.get(0));
        int seg = 1; double before = 0;
        for (int i = 1; i < N - 1; i++) {
            double target = len * i / (N - 1);
            double d = dist(p.get(seg - 1), p.get(seg));
            while (seg < p.size() - 1 && before + d < target) {
                before += d; seg++; d = dist(p.get(seg - 1), p.get(seg));
            }
            Pt a = p.get(seg - 1), b = p.get(seg);
            double f = d < 1e-9 ? 0 : Math.max(0, Math.min(1, (target - before) / d));
            out.add(new Pt(a.x + f * (b.x - a.x), a.y + f * (b.y - a.y)));
        }
        out.add(p.get(p.size() - 1));
        return out;
    }
    public static GestureTemplate stroke(List<Pt> p) {
        if (p.size() < 2 || p.size() > 1024) throw new IllegalArgumentException("제스처 길이가 잘못됐습니다.");
        for (Pt v : p) if (!valid(v)) throw new IllegalArgumentException("화면 안에서 그려 주세요.");
        if (length(p) < MIN_STROKE) throw new IllegalArgumentException("조금 더 길게 그려 주세요.");
        List<Pt> res = sample(p);
        if (res.size() != N || length(res) < MIN_STROKE)
            throw new IllegalArgumentException("조금 더 길게 그려 주세요.");
        return new GestureTemplate(false, res);
    }
    public static GestureTemplate tap(Pt p) {
        if (!valid(p)) throw new IllegalArgumentException("화면 안에서 탭하세요.");
        return new GestureTemplate(true, List.of(p));
    }
    public String encode() {
        StringBuilder s = new StringBuilder(doubleTap ? "D" : "S");
        for (Pt p : pts) s.append(String.format(Locale.ROOT, ";%.6f,%.6f", p.x, p.y));
        return s.toString();
    }
    public static GestureTemplate decode(String s) {
        if (s == null || s.length() > 1000) throw new IllegalArgumentException("등록된 제스처가 없습니다.");
        String[] parts = s.split(";");
        boolean dt = parts[0].equals("D");
        if ((!dt && !parts[0].equals("S")) || parts.length != (dt ? 2 : N + 1))
            throw new IllegalArgumentException("등록 데이터가 잘못됐습니다.");
        ArrayList<Pt> p = new ArrayList<>();
        for (int i = 1; i < parts.length; i++) {
            String[] xy = parts[i].split(",");
            if (xy.length != 2) throw new IllegalArgumentException("등록 데이터가 잘못됐습니다.");
            Pt v = new Pt(Double.parseDouble(xy[0]), Double.parseDouble(xy[1]));
            if (!valid(v)) throw new IllegalArgumentException("등록 데이터가 잘못됐습니다.");
            p.add(v);
        }
        if (!dt && length(p) < MIN_STROKE) throw new IllegalArgumentException("등록 데이터가 너무 짧습니다.");
        return new GestureTemplate(dt, p);
    }
    private static int level(int sens) { return Math.max(0, Math.min(2, sens)); }
    public boolean near(Pt p, int sens) {
        int i = level(sens);
        Pt a = pts.get(0);
        return Math.abs(a.x - p.x) <= new double[]{.030, .045, .065}[i]
                && Math.abs(a.y - p.y) <= new double[]{.016, .025, .040}[i];
    }
    public boolean matches(List<Pt> raw, int sens) {
        if (doubleTap || raw.size() < 2 || !near(raw.get(0), sens)) return false;
        int i = level(sens);
        List<Pt> v = sample(raw);
        if (v.size() != N) return false;
        double aLen = length(pts), bLen = length(v);
        double ratio = bLen / aLen;
        if (ratio < new double[]{.80,.68,.55}[i] || ratio > new double[]{1.25,1.45,1.70}[i]) return false;
        Pt a0 = pts.get(0), b0 = v.get(0);
        double sum = 0, max = 0;
        for (int k = 1; k < N; k++) {
            Pt a = pts.get(k), b = v.get(k);
            double d = Math.hypot((a.x-a0.x)/aLen - (b.x-b0.x)/bLen,
                    (a.y-a0.y)/aLen - (b.y-b0.y)/bLen);
            sum += d*d; max = Math.max(max,d);
        }
        return Math.sqrt(sum/(N-1)) <= new double[]{.075,.11,.16}[i]
                && max <= new double[]{.16,.23,.31}[i];
    }
}
