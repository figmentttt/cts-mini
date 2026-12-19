package local.ctsgesture;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ComponentName;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.ServiceInfo;
import android.database.ContentObserver;
import android.os.Binder;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.util.Log;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import rikka.shizuku.Shizuku;

public final class MonitorService extends Service {
    private static final String TAG = "CTSGesture";
    private static final String CHANNEL = "cts_gesture";
    private static final String STOP = "local.ctsgesture.STOP";
    public static volatile MonitorService instance;
    public static volatile String lastStatus = "중지";
    private final IBinder owner = new Binder();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final AtomicBoolean checking = new AtomicBoolean();
    private volatile IGestureWorker worker;
    private Shizuku.UserServiceArgs args;
    private volatile boolean bound, stopping;
    private boolean polling, registered;
    private final ContentObserver observer = new ContentObserver(handler) {
        @Override public void onChange(boolean selfChange) { scheduleCheck(); }
    };
    private final Runnable poll = new Runnable() {
        @Override public void run() {
            if (stopping || !polling) return;
            boolean screenOn = getSystemService(PowerManager.class).isInteractive();
            if (screenOn) scheduleCheck();
            handler.postDelayed(this, screenOn ? 500 : 2500);
        }
    };
    private final Runnable timeout = () -> {
        if (worker == null && !stopping) fail("Shizuku 사용자 서비스 응답 없음", null);
    };
    private void fail(String message, Throwable error) {
        if (stopping) return;
        stopping = true;
        lastStatus = message + (error == null ? "" : ": " + error);
        Log.e(TAG, lastStatus, error);
        stopSelf();
    }
    private final Shizuku.OnBinderDeadListener dead = () ->
            fail("Shizuku 연결 끊김", null);
    private final ServiceConnection connection = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName name, IBinder binder) {
            if (!bound || stopping) return;
            handler.removeCallbacks(timeout);
            IGestureWorker remote = IGestureWorker.Stub.asInterface(binder);
            try {
                lastStatus = "Shell 감시 준비 중";
                Log.i(TAG, lastStatus);
                String result = remote.start(owner);
                if (!result.startsWith("감시 중")) { fail(result, null); return; }
                worker = remote;
                try {
                    getContentResolver().registerContentObserver(
                            Settings.System.getUriFor("any_screen_running"), false, observer);
                    registered = true;
                } catch (Exception e) {
                    Log.e(TAG, "Observer registration failed", e);
                    if (!polling) {
                        fail("이벤트 감시 등록 실패 · 호환 감시를 선택하세요", e);
                        return;
                    }
                }
                lastStatus = result;
                if (polling) handler.post(poll);
            } catch (Exception e) { fail("감시 시작 실패", e); }
        }
        @Override public void onServiceDisconnected(ComponentName name) {
            if (!stopping && bound) fail("Shizuku 사용자 서비스 종료됨", null);
        }
    };
    private void scheduleCheck() {
        IGestureWorker remote = worker;
        if (stopping || remote == null || !checking.compareAndSet(false, true)) return;
        try {
            executor.execute(() -> {
                try {
                    if (!stopping) remote.check();
                } catch (Exception e) {
                    handler.post(() -> fail("Shell 명령 연결 실패", e));
                } finally { checking.set(false); }
            });
        } catch (RuntimeException e) { checking.set(false); }
    }
    public String status() {
        try {
            if (stopping || worker == null) return lastStatus;
            return worker.status() + (polling ? " (호환 감시)" : " (이벤트 감시)");
        } catch (Exception e) { return "Shell 연결 오류: " + e; }
    }
    @Override public void onCreate() {
        super.onCreate();
        instance = this;
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel(CHANNEL, "CTS Gesture", NotificationManager.IMPORTANCE_LOW));
    }
    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && STOP.equals(intent.getAction())) {
            stopping = true;
            lastStatus = "중지";
            stopSelf();
            return START_NOT_STICKY;
        }
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent stop = PendingIntent.getService(this, 1,
                new Intent(this, MonitorService.class).setAction(STOP),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification notification = new Notification.Builder(this, CHANNEL)
                .setContentTitle("CTS Gesture").setContentText("한 손 조작 제스처 감시")
                .setSmallIcon(android.R.drawable.ic_menu_search).setOngoing(true).setContentIntent(open)
                .addAction(new Notification.Action.Builder(null, "중지", stop).build()).build();
        startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        if (!bound) {
            try {
                polling = intent != null && intent.getBooleanExtra("compat", false);
                lastStatus = "Shizuku 사용자 서비스 연결 중";
                Log.i(TAG, lastStatus);
                args = new Shizuku.UserServiceArgs(new ComponentName(this, GestureWorker.class))
                        .processNameSuffix("gesture").daemon(false).version(2);
                Shizuku.addBinderDeadListener(dead);
                bound = true;
                handler.postDelayed(timeout, 10000);
                Shizuku.bindUserService(args, connection);
            } catch (Exception e) { fail("Shizuku 연결 실패", e); }
        }
        return START_NOT_STICKY;
    }
    @Override public void onDestroy() {
        if (!stopping) lastStatus = "중지";
        stopping = true;
        handler.removeCallbacksAndMessages(null);
        if (registered) getContentResolver().unregisterContentObserver(observer);
        registered = false;
        executor.shutdownNow();
        IGestureWorker remote = worker;
        worker = null;
        if (remote != null) {
            try { remote.stop(); } catch (Exception ignored) {}
        }
        if (bound) {
            bound = false;
            try { Shizuku.unbindUserService(args, connection, true); } catch (Exception ignored) {}
        }
        Shizuku.removeBinderDeadListener(dead);
        instance = null;
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent) { return null; }
}
