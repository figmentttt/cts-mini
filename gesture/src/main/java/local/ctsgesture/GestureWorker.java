package local.ctsgesture;

import android.os.IBinder;
import android.os.SystemClock;
import android.util.Log;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class GestureWorker extends IGestureWorker.Stub {
    private static final String TAG = "CTSGestureWorker";
    private volatile boolean active;
    private volatile String state = "대기";
    private IBinder owner;
    private final IBinder.DeathRecipient ownerDeath = this::destroy;
    private volatile Session session;
    private String device;
    private int maxX, maxY;
    private long lastLaunch = -10000;
    private int launches;
    public GestureWorker() {}

    private static String command(String... args) throws Exception {
        Process p = new ProcessBuilder(args).redirectErrorStream(true).start();
        try {
            String output = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
            int result = p.waitFor();
            if (result != 0 || output.startsWith("Error") || output.startsWith("Exception"))
                throw new IllegalStateException("명령 실패: " + output);
            return output;
        } finally { p.destroy(); }
    }
    private static int getEnabled() throws Exception {
        return Integer.parseInt(command("settings", "get", "system", "any_screen_enabled"));
    }

    private void findDevice() throws Exception {
        String listing = command("getevent", "-pl");
        String path = null;
        boolean touchscreen = false;
        int mx = 0, my = 0;
        Pattern deviceLine = Pattern.compile("add device \\d+: (/dev/input/event\\d+)");
        Pattern range = Pattern.compile("min\\s+(\\d+),\\s*max\\s+(\\d+)");
        for (String line : listing.split("\n")) {
            Matcher match = deviceLine.matcher(line);
            if (match.find()) {
                if (touchscreen && mx > 0 && my > 0) break;
                path = match.group(1); touchscreen = false; mx = 0; my = 0;
            } else if (line.contains("name:") && line.contains("\"sec_touchscreen\"")) {
                touchscreen = true;
            } else if (touchscreen) {
                Matcher lim = range.matcher(line);
                if (lim.find() && Integer.parseInt(lim.group(1)) == 0) {
                    if (line.contains("ABS_MT_POSITION_X")) mx = Integer.parseInt(lim.group(2));
                    if (line.contains("ABS_MT_POSITION_Y")) my = Integer.parseInt(lim.group(2));
                }
            }
        }
        if (!touchscreen || path == null || mx <= 0 || my <= 0)
            throw new IllegalStateException("sec_touchscreen 장치 또는 좌표 범위를 찾지 못했습니다.");
        device = path; maxX = mx; maxY = my;
    }
    @Override public synchronized String start(IBinder owner) {
        if (active) return state;
        try {
            if (getEnabled() != 0) throw new IllegalStateException("삼성 한 손 조작 모드를 먼저 끄세요.");
            findDevice();
            this.owner = owner;
            owner.linkToDeath(ownerDeath, 0);
            active = true;
            launches = 0;
            state = "감시 준비 완료";
        } catch (Exception e) {
            stop();
            state = "시작 실패: " + e;
            Log.e(TAG, state, e);
        }
        return state;
    }
    @Override public synchronized void setAllowed(boolean allowed) {
        if (!active) return;
        if (!allowed) {
            cancelSession();
            state = "일시정지 · 화면 잠금/꺼짐/가로 모드";
        } else if (session == null) {
            Session next = new Session();
            session = next;
            state = "감시 중 · 하단 중앙 아래로 밀기";
            new Thread(() -> read(next), "cts-direct-touch").start();
        }
    }
    private static final class Session {
        volatile boolean cancelled;
        volatile Process process;
    }
    private void cancelSession() {
        Session old = session;
        session = null;
        if (old != null) {
            old.cancelled = true;
            Process p = old.process;
            if (p != null) p.destroy();
        }
    }
    private boolean alive(Session s) { return active && session == s && !s.cancelled; }
    private void read(Session s) {
        try {
            Process p = new ProcessBuilder("getevent", "-lt", device).redirectErrorStream(true).start();
            s.process = p;
            if (!alive(s)) { p.destroy(); return; }
            SwipeDetector detector = new SwipeDetector(maxX, maxY, () -> launch(s));
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                    p.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while (alive(s) && (line = reader.readLine()) != null) {
                    // Only the detector sees the input. No coordinates are logged or saved.
                    detector.accept(line, SystemClock.elapsedRealtime());
                }
            } finally { p.destroy(); }
            if (alive(s)) state = "터치 입력 연결 종료 · 감시를 다시 시작하세요.";
        } catch (Exception e) {
            if (alive(s)) {
                state = "터치 입력 연결 실패: " + e.getClass().getSimpleName();
                Log.e(TAG, state);
            }
        } finally {
            Process p = s.process;
            if (p != null) p.destroy();
            synchronized (this) { if (session == s) session = null; }
        }
    }
    private void launch(Session s) {
        if (!alive(s)) return;
        long now = SystemClock.elapsedRealtime();
        if (now - lastLaunch < 1000) return;
        lastLaunch = now;
        try {
            if (getEnabled() != 0) {
                state = "삼성 한 손 조작 모드가 켜져 있습니다. 끈 뒤 다시 감시하세요.";
                return;
            }
            if (!alive(s)) return;
            command("am", "start", "-n", "local.ctsmini/.MainActivity");
            state = "감시 중 · CTS 실행 " + (++launches) + "회";
        } catch (Exception e) {
            state = "CTS 실행 실패: " + e.getClass().getSimpleName();
            Log.e(TAG, state);
        }
    }
    @Override public String status() { return state; }
    @Override public synchronized void stop() {
        active = false;
        cancelSession();
        if (owner != null) {
            try { owner.unlinkToDeath(ownerDeath, 0); } catch (Exception ignored) {}
            owner = null;
        }
        state = "중지";
    }
    @Override public void destroy() { stop(); System.exit(0); }
}
