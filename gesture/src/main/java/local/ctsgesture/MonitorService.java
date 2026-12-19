package local.ctsgesture;

import android.app.KeyguardManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.ServiceConnection;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.hardware.display.DisplayManager;
import android.os.Binder;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.util.Log;
import android.view.Display;
import android.view.Surface;
import rikka.shizuku.Shizuku;

public final class MonitorService extends Service {
    private static final String TAG = "CTSGesture";
    private static final String CHANNEL = "cts_gesture";
    private static final String STOP = "local.ctsgesture.STOP";
    public static volatile MonitorService instance;
    public static volatile String lastStatus = "중지";
    private final IBinder owner = new Binder();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private volatile IGestureWorker worker;
    private Shizuku.UserServiceArgs args;
    private volatile boolean bound, stopping;
    private boolean receiverRegistered, displayRegistered;
    private final BroadcastReceiver stateReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            updateAllowed();
        }
    };
    private final DisplayManager.DisplayListener displayListener = new DisplayManager.DisplayListener() {
        @Override public void onDisplayAdded(int id) {}
        @Override public void onDisplayRemoved(int id) { updateAllowed(); }
        @Override public void onDisplayChanged(int id) {
            if (id == Display.DEFAULT_DISPLAY) updateAllowed();
        }
    };
    private boolean allowed() {
        PowerManager power = getSystemService(PowerManager.class);
        KeyguardManager keyguard = getSystemService(KeyguardManager.class);
        Display display = getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
        return power != null && power.isInteractive() && keyguard != null && !keyguard.isKeyguardLocked()
                && display != null && display.getRotation() == Surface.ROTATION_0
                && getResources().getConfiguration().orientation == Configuration.ORIENTATION_PORTRAIT;
    }
    private void updateAllowed() {
        IGestureWorker remote = worker;
        if (stopping || remote == null) return;
        try { remote.setAllowed(allowed()); }
        catch (Exception e) { fail("터치 감시 연결 실패", e); }
    }
    @Override public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        updateAllowed();
    }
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
    private final Shizuku.OnBinderDeadListener dead = () -> fail("Shizuku 연결 끊김", null);
    private final ServiceConnection connection = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName name, IBinder binder) {
            if (!bound || stopping) return;
            handler.removeCallbacks(timeout);
            IGestureWorker remote = IGestureWorker.Stub.asInterface(binder);
            try {
                lastStatus = "터치 장치 확인 중";
                String encoded = getSharedPreferences("gesture", MODE_PRIVATE).getString("template", null);
                int sens = getSharedPreferences("gesture", MODE_PRIVATE).getInt("sensitivity", 1);
                String result = remote.start(owner, encoded, sens);
                if (!result.startsWith("감시 준비 완료")) { fail(result, null); return; }
                worker = remote;
                lastStatus = result;
                IntentFilter filter = new IntentFilter();
                filter.addAction(Intent.ACTION_SCREEN_ON);
                filter.addAction(Intent.ACTION_SCREEN_OFF);
                filter.addAction(Intent.ACTION_USER_PRESENT);
                filter.addAction(Intent.ACTION_CONFIGURATION_CHANGED);
                registerReceiver(stateReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
                receiverRegistered = true;
                getSystemService(DisplayManager.class).registerDisplayListener(displayListener, handler);
                displayRegistered = true;
                updateAllowed();
            } catch (Exception e) { fail("감시 시작 실패", e); }
        }
        @Override public void onServiceDisconnected(ComponentName name) {
            if (!stopping && bound) fail("Shizuku 사용자 서비스 종료됨", null);
        }
    };
    public String status() {
        try { return stopping || worker == null ? lastStatus : worker.status(); }
        catch (Exception e) { return "Shell 연결 오류: " + e; }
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
                .setContentTitle("CTS Gesture").setContentText("등록 제스처 감시")
                .setSmallIcon(android.R.drawable.ic_menu_search).setOngoing(true).setContentIntent(open)
                .addAction(new Notification.Action.Builder(null, "중지", stop).build()).build();
        startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        if (!bound) {
            try {
                lastStatus = "Shizuku 사용자 서비스 연결 중";
                args = new Shizuku.UserServiceArgs(new ComponentName(this, GestureWorker.class))
                        .processNameSuffix("gesture").daemon(false).version(4);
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
        if (receiverRegistered) unregisterReceiver(stateReceiver);
        if (displayRegistered) getSystemService(DisplayManager.class).unregisterDisplayListener(displayListener);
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
