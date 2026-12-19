package local.ctsgesture;

import android.os.IBinder;
import android.os.SystemClock;
import android.util.Log;
import java.nio.charset.StandardCharsets;

public final class GestureWorker extends IGestureWorker.Stub {
    private static final String TAG = "CTSGestureWorker";
    private static final String RUNNING = "any_screen_running";
    private static final String ENABLED = "any_screen_enabled";
    private volatile boolean active;
    private volatile String state = "대기";
    private int previous;
    private IBinder owner;
    private final IBinder.DeathRecipient ownerDeath = this::destroy;

    // The privileged process only needs to execute the three verified shell commands.
    // Do not request or depend on a package Context in the Shizuku process.
    public GestureWorker() { Log.i(TAG, "Worker created"); }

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
    private static int get(String key) throws Exception {
        return Integer.parseInt(command("settings", "get", "system", key));
    }
    private static void put(String key, int value) throws Exception {
        command("settings", "put", "system", key, String.valueOf(value));
    }
    @Override public synchronized String start(IBinder owner) {
        if (active) return state;
        try {
            if (get(ENABLED) != 1) throw new IllegalStateException("한 손 조작 모드를 켜세요.");
            previous = get(RUNNING);
            this.owner = owner;
            owner.linkToDeath(ownerDeath, 0);
            active = true;
            state = "감시 중 · 초기 상태 " + previous;
            Log.i(TAG, state);
        } catch (Exception e) {
            stop();
            state = "시작 실패: " + e;
            Log.e(TAG, state, e);
        }
        return state;
    }
    @Override public synchronized void check() {
        if (!active) return;
        try {
            int current = get(RUNNING);
            boolean rising = previous == 0 && current == 1;
            previous = current;
            if (rising && get(ENABLED) == 1) trigger();
        } catch (Exception e) {
            state = "감시 오류: " + e;
            Log.e(TAG, state, e);
        }
    }
    private void trigger() throws Exception {
        state = "화면 복원 중";
        Log.i(TAG, state);
        boolean restored = false;
        try {
            put(ENABLED, 0);
            long deadline = SystemClock.uptimeMillis() + 1800;
            do {
                SystemClock.sleep(140);
                if (get(RUNNING) == 0) { restored = true; break; }
            } while (SystemClock.uptimeMillis() < deadline);
            SystemClock.sleep(220);
        } finally { put(ENABLED, 1); }
        previous = get(RUNNING);
        if (!active) return;
        if (!restored || previous != 0) {
            state = "복원 확인 실패 · 화면을 직접 복원하세요.";
            return;
        }
        SystemClock.sleep(180);
        if (!active) return;
        command("am", "start", "-n", "local.ctsmini/.MainActivity");
        state = "감시 중 · CTS Mini 실행 완료";
        Log.i(TAG, state);
    }
    @Override public String status() { return state; }
    @Override public void stop() {
        active = false;
        synchronized (this) {
            if (owner != null) {
                try { owner.unlinkToDeath(ownerDeath, 0); } catch (Exception ignored) {}
                owner = null;
            }
            state = "중지";
        }
    }
    @Override public void destroy() { stop(); System.exit(0); }
}
