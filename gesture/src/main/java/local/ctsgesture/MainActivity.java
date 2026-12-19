package local.ctsgesture;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Insets;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.TextView;
import rikka.shizuku.Shizuku;

public final class MainActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView status;
    private Button start;
    private Button stop;
    private CheckBox compat;
    private final Shizuku.OnRequestPermissionResultListener permission = (code, result) -> {
        if (code == 1) {
            if (result == PackageManager.PERMISSION_GRANTED) startMonitor();
            else MonitorService.lastStatus = "Shizuku 권한이 거부됐습니다.";
        }
    };
    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            MonitorService service = MonitorService.instance;
            String info = service == null ? MonitorService.lastStatus : service.status();
            status.setText(info);
            start.setEnabled(service == null);
            stop.setEnabled(service != null);
            compat.setEnabled(service == null);
            handler.postDelayed(this, 700);
        }
    };
    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (24 * getResources().getDisplayMetrics().density);
        layout.setPadding(pad, pad, pad, pad);
        layout.setOnApplyWindowInsetsListener((view, insets) -> {
            Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
            view.setPadding(pad + bars.left, pad + bars.top, pad + bars.right, pad + bars.bottom);
            return insets;
        });
        TextView heading = new TextView(this);
        heading.setText("CTS Gesture 0.2"); heading.setTextSize(26);
        layout.addView(heading);
        TextView description = new TextView(this);
        description.setText("하단 중앙을 아래로 밀면 CTS Mini를 실행합니다.\n한 손 조작 모드와 Shizuku를 켜 두세요.\nCTS Mini가 별도로 설치되어 있어야 합니다.");
        description.setTextSize(16);
        layout.addView(description);
        status = new TextView(this); status.setTextSize(17);
        status.setPadding(0, pad, 0, pad);
        layout.addView(status);
        compat = new CheckBox(this);
        compat.setText("호환 감시 (화면 켜짐 중 0.5초마다 확인)");
        layout.addView(compat);
        start = new Button(this); start.setText("감시 시작");
        start.setOnClickListener(v -> requestStart());
        layout.addView(start);
        stop = new Button(this); stop.setText("감시 중지");
        stop.setOnClickListener(v -> stopService(new Intent(this, MonitorService.class)));
        layout.addView(stop);
        TextView note = new TextView(this);
        note.setText("네트워크·접근성·화면 오버레이 없음. 재부팅 후 직접 시작하세요.");
        layout.addView(note);
        setContentView(layout);
        Shizuku.addRequestPermissionResultListener(permission);
    }
    private void requestStart() {
        try {
            getPackageManager().getPackageInfo("local.ctsmini", 0);
            if (!Shizuku.pingBinder()) {
                MonitorService.lastStatus = "Shizuku를 먼저 실행하세요.";
            } else if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                Shizuku.requestPermission(1);
            } else { startMonitor(); }
        } catch (PackageManager.NameNotFoundException e) {
            MonitorService.lastStatus = "CTS Mini 0.2를 먼저 설치하세요.";
        } catch (Exception e) {
            MonitorService.lastStatus = "Shizuku 오류: " + e.getMessage();
        }
    }
    private void startMonitor() {
        try {
            startForegroundService(new Intent(this, MonitorService.class).putExtra("compat", compat.isChecked()));
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 2);
        } catch (Exception e) { MonitorService.lastStatus = "시작 실패: " + e.getMessage(); }
    }
    @Override public void onResume() { super.onResume(); handler.post(refresh); }
    @Override public void onPause() { handler.removeCallbacks(refresh); super.onPause(); }
    @Override public void onDestroy() { Shizuku.removeRequestPermissionResultListener(permission); super.onDestroy(); }
}
