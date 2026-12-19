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
import android.os.Binder;
import android.os.IBinder;
import rikka.shizuku.Shizuku;

public final class MonitorService extends Service {
    private static final String CHANNEL = "cts_gesture";
    private static final String STOP = "local.ctsgesture.STOP";
    public static volatile MonitorService instance;
    public static volatile String lastStatus = "중지";
    private final IBinder owner = new Binder();
    private IGestureWorker worker;
    private Shizuku.UserServiceArgs args;
    private boolean bound;
    private final Shizuku.OnBinderDeadListener dead = () -> {
        lastStatus = "Shizuku 연결 끊김";
        stopSelf();
    };
    private final ServiceConnection connection = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName name, IBinder binder) {
            if (!bound) return;
            worker = IGestureWorker.Stub.asInterface(binder);
            try {
                lastStatus = worker.start(owner);
                if (!lastStatus.startsWith("감시 중")) stopSelf();
            } catch (Exception e) { lastStatus = "감시 시작 실패"; stopSelf(); }
        }
        @Override public void onServiceDisconnected(ComponentName name) {
            lastStatus = "감시 연결 끊김";
            stopSelf();
        }
    };
    public String status() {
        try { return worker == null ? lastStatus : worker.status(); }
        catch (Exception e) { return "감시 연결 끊김"; }
    }
    @Override public void onCreate() {
        super.onCreate();
        instance = this;
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel(CHANNEL, "CTS Gesture", NotificationManager.IMPORTANCE_LOW));
    }
    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && STOP.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent stop = PendingIntent.getService(this, 1,
                new Intent(this, MonitorService.class).setAction(STOP),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification notification = new Notification.Builder(this, CHANNEL)
                .setContentTitle("CTS Gesture")
                .setContentText("한 손 조작 제스처 감시 · 탭하여 설정")
                .setSmallIcon(android.R.drawable.ic_menu_search)
                .setOngoing(true).setContentIntent(open)
                .addAction(new Notification.Action.Builder(null, "중지", stop).build())
                .build();
        startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        if (!bound) {
            try {
                lastStatus = "Shizuku 연결 중";
                args = new Shizuku.UserServiceArgs(new ComponentName(this, GestureWorker.class))
                        .processNameSuffix("gesture").daemon(false).version(1);
                Shizuku.addBinderDeadListener(dead);
                bound = true;
                Shizuku.bindUserService(args, connection);
            } catch (Exception e) {
                lastStatus = "Shizuku 연결 실패: " + e.getMessage();
                stopSelf();
            }
        }
        return START_NOT_STICKY;
    }
    @Override public void onDestroy() {
        boolean wasNormal = lastStatus.startsWith("감시 중") || lastStatus.equals("Shizuku 연결 중");
        if (worker != null) {
            try { worker.stop(); } catch (Exception ignored) {}
            worker = null;
        }
        if (bound) {
            bound = false;
            try { Shizuku.unbindUserService(args, connection, true); } catch (Exception ignored) {}
        }
        Shizuku.removeBinderDeadListener(dead);
        if (wasNormal) lastStatus = "중지";
        instance = null;
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent) { return null; }
}
