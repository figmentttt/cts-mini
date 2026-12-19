package local.ctsgesture;

import android.content.ContentResolver;
import android.content.Context;
import android.database.ContentObserver;
import android.os.Binder;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.SystemClock;
import android.provider.Settings;
import java.nio.charset.StandardCharsets;

public final class GestureWorker extends IGestureWorker.Stub {
    private static final String RUNNING = "any_screen_running";
    private static final String ENABLED = "any_screen_enabled";
    private final Context context;
    private volatile boolean active;
    private volatile String state = "중지";
    private ContentResolver resolver;
    private HandlerThread thread;
    private ContentObserver observer;
    private int previous;
    private IBinder owner;
    private final IBinder.DeathRecipient ownerDeath = this::destroy;

    // Shizuku API 13 uses the Context constructor in its shell process.
    public GestureWorker(Context context) { this.context = context; }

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
        long token = Binder.clearCallingIdentity();
        try {
            if (context == null) throw new IllegalStateException("Shizuku 13 이상 필요");
            if (get(ENABLED) != 1) throw new IllegalStateException("한 손 조작 모드를 켜세요.");
            previous = get(RUNNING);
            // A shell-package context keeps provider attribution consistent with shell UID.
            resolver = context.createPackageContext("com.android.shell", 0).getContentResolver();
            thread = new HandlerThread("cts-gesture-observer");
            thread.start();
            Handler handler = new Handler(thread.getLooper());
            observer = new ContentObserver(handler) {
                @Override public void onChange(boolean selfChange) { changed(); }
            };
            this.owner = owner;
            owner.linkToDeath(ownerDeath, 0);
            active = true;
            resolver.registerContentObserver(Settings.System.getUriFor(RUNNING), false, observer);
            state = "감시 중 · 하단 중앙에서 아래로 밀기";
            return state;
        } catch (Exception e) {
            stop();
            state = "시작 실패: " + e.getMessage();
            return state;
        } finally { Binder.restoreCallingIdentity(token); }
    }

    private void changed() {
        if (!active) return;
        try {
            int current = get(RUNNING);
            boolean rising = previous == 0 && current == 1;
            previous = current;
            if (rising && active && get(ENABLED) == 1) trigger();
        } catch (Exception e) {
            state = "감지 오류: " + e.getMessage();
        }
    }

    private void trigger() throws Exception {
        state = "화면 복원 중";
        boolean restored = false;
        // Do not leave the user's original enabled setting turned off.
        try {
            put(ENABLED, 0);
            long deadline = SystemClock.uptimeMillis() + 1300;
            do {
                SystemClock.sleep(120);
                if (get(RUNNING) == 0) {
                    restored = true;
                    break;
                }
            } while (SystemClock.uptimeMillis() < deadline);
            // Allow the system to finish its transition before enabling again.
            SystemClock.sleep(180);
        } finally {
            put(ENABLED, 1);
        }
        previous = get(RUNNING);
        if (!active) return;
        if (!restored || previous != 0) {
            state = "복원 확인 실패 · 화면을 직접 복원하세요.";
            return;
        }
        SystemClock.sleep(150);
        if (!active) return;
        command("am", "start", "-n", "local.ctsmini/.MainActivity");
        state = "감시 중 · CTS Mini 실행 완료";
    }

    @Override public String status() { return state; }

    @Override public synchronized void stop() {
        active = false;
        if (resolver != null && observer != null) {
            try { resolver.unregisterContentObserver(observer); } catch (Exception ignored) {}
        }
        observer = null;
        resolver = null;
        if (owner != null) {
            try { owner.unlinkToDeath(ownerDeath, 0); } catch (Exception ignored) {}
            owner = null;
        }
        if (thread != null) {
            thread.quitSafely();
            try { if (Thread.currentThread() != thread) thread.join(3500); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            thread = null;
        }
        state = "중지";
    }

    @Override public void destroy() {
        stop();
        System.exit(0);
    }
}
