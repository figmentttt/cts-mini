package local.ctsgesture;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Insets;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import rikka.shizuku.Shizuku;
import local.ctsgesture.GestureTemplate.Pt;

public final class MainActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView status, regState;
    private Button start, stop, register;
    private RadioGroup sensitivity;
    private Preview preview;
    private GestureTemplate tpl;
    private final Shizuku.OnRequestPermissionResultListener permission = (code, result) -> {
        if (code == 1) {
            if (result == PackageManager.PERMISSION_GRANTED) startMonitor();
            else MonitorService.lastStatus = "Shizuku 권한이 거부됐습니다.";
        }
    };
    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            MonitorService service=MonitorService.instance;
            status.setText(service==null?MonitorService.lastStatus:service.status());
            start.setEnabled(service==null && tpl!=null);
            register.setEnabled(service==null);
            stop.setEnabled(service!=null);
            for(int i=0;i<sensitivity.getChildCount();i++) sensitivity.getChildAt(i).setEnabled(service==null);
            handler.postDelayed(this,700);
        }
    };
    private int dp(float n) { return (int)(n*getResources().getDisplayMetrics().density+.5f); }
    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        ScrollView sc=new ScrollView(this);
        LinearLayout layout=new LinearLayout(this); layout.setOrientation(LinearLayout.VERTICAL);
        int pad=dp(24); layout.setPadding(pad,pad,pad,pad);
        sc.setOnApplyWindowInsetsListener((view,insets)->{
            Insets bars=insets.getInsets(WindowInsets.Type.systemBars());
            layout.setPadding(pad+bars.left,pad+bars.top,pad+bars.right,pad+bars.bottom);
            return insets;
        });
        TextView heading=new TextView(this);
        heading.setText("CTS Gesture 0.4"); heading.setTextSize(26); layout.addView(heading);
        TextView desc=new TextView(this);
        desc.setText("직접 등록한 제스처로 CTS Mini를 실행합니다.");
        desc.setTextSize(16); layout.addView(desc);
        regState=new TextView(this); regState.setTextSize(16); regState.setPadding(0,dp(16),0,0); layout.addView(regState);
        preview=new Preview(this); layout.addView(preview,new LinearLayout.LayoutParams(-1,dp(180)));
        register=new Button(this); register.setText("제스처 등록 / 변경");
        register.setOnClickListener(v->startActivity(new Intent(this,RegisterActivity.class))); layout.addView(register);
        TextView label=new TextView(this); label.setText("감지 민감도"); label.setPadding(0,dp(14),0,0); layout.addView(label);
        sensitivity=new RadioGroup(this); sensitivity.setOrientation(LinearLayout.HORIZONTAL);
        String[] labels={"엄격","보통","넓게"};
        int savedSens=Math.max(0,Math.min(2,getSharedPreferences("gesture",MODE_PRIVATE).getInt("sensitivity",1)));
        for(int i=0;i<3;i++) {
            RadioButton rb=new RadioButton(this); rb.setId(200+i); rb.setText(labels[i]); sensitivity.addView(rb);
        }
        sensitivity.check(200+savedSens);
        sensitivity.setOnCheckedChangeListener((group,id)->{
            if(id>=200&&id<=202) getSharedPreferences("gesture",MODE_PRIVATE).edit().putInt("sensitivity",id-200).apply();
        });
        layout.addView(sensitivity);
        status=new TextView(this); status.setTextSize(17); status.setPadding(0,dp(16),0,dp(12)); layout.addView(status);
        start=new Button(this); start.setText("감시 시작"); start.setOnClickListener(v->requestStart()); layout.addView(start);
        stop=new Button(this); stop.setText("감시 중지"); stop.setOnClickListener(v->stopService(new Intent(this,MonitorService.class))); layout.addView(stop);
        TextView note=new TextView(this);
        note.setText("Shizuku와 기존 CTS Mini가 필요합니다. 홈/뒤로가기 등 기존 동작과 겹치지 않는 위치에 등록하세요. 세로 화면에서만 감시하며, 등록한 궤적만 저장합니다. 다른 터치 기록은 저장·전송하지 않습니다.");
        note.setTextSize(13); note.setPadding(0,dp(12),0,0); layout.addView(note);
        sc.addView(layout); setContentView(sc);
        Shizuku.addRequestPermissionResultListener(permission);
    }
    private void loadTemplate() {
        try { tpl=GestureTemplate.decode(getSharedPreferences("gesture",MODE_PRIVATE).getString("template",null)); }
        catch(Exception e) { tpl=null; }
        regState.setText(tpl==null?"등록된 제스처 없음":tpl.doubleTap?"등록됨 · 두 번 탭":"등록됨 · 한 손가락 궤적");
        preview.invalidate();
    }
    private void requestStart() {
        if(tpl==null) { MonitorService.lastStatus="제스처를 먼저 등록하세요."; return; }
        try {
            getPackageManager().getPackageInfo("local.ctsmini",0);
            if(!Shizuku.pingBinder()) MonitorService.lastStatus="Shizuku를 먼저 실행하세요.";
            else if(Shizuku.checkSelfPermission()!=PackageManager.PERMISSION_GRANTED) Shizuku.requestPermission(1);
            else startMonitor();
        } catch(PackageManager.NameNotFoundException e) { MonitorService.lastStatus="CTS Mini 0.2를 먼저 설치하세요."; }
        catch(Exception e) { MonitorService.lastStatus="Shizuku 오류: "+e.getMessage(); }
    }
    private void startMonitor() {
        try {
            startForegroundService(new Intent(this,MonitorService.class));
            if(checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},2);
        } catch(Exception e) { MonitorService.lastStatus="시작 실패: "+e.getMessage(); }
    }
    @Override public void onResume() { super.onResume(); loadTemplate(); handler.post(refresh); }
    @Override public void onPause() { handler.removeCallbacks(refresh); super.onPause(); }
    @Override public void onDestroy() { Shizuku.removeRequestPermissionResultListener(permission); super.onDestroy(); }
    private final class Preview extends View {
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        Preview(Context c) { super(c); }
        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            float h=getHeight()-dp(12),w=h*.462f;
            float x=(getWidth()-w)/2,y=dp(6);
            RectF phone=new RectF(x,y,x+w,y+h);
            p.setStyle(Paint.Style.FILL);p.setColor(0xff171a1f);c.drawRoundRect(phone,dp(9),dp(9),p);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(1));p.setColor(0xff647080);c.drawRoundRect(phone,dp(9),dp(9),p);
            if(tpl==null)return;
            Path line=new Path();
            for(int i=0;i<tpl.pts.size();i++) {
                Pt v=tpl.pts.get(i);float a=x+(float)(v.x*w),b=y+(float)(v.y*h);
                if(i==0)line.moveTo(a,b);else line.lineTo(a,b);
            }
            p.setStrokeWidth(dp(3));p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);p.setColor(0xff51c7ab);
            c.drawPath(line,p);
            Pt a=tpl.pts.get(0);p.setStyle(Paint.Style.FILL);
            c.drawCircle(x+(float)(a.x*w),y+(float)(a.y*h),dp(4),p);
        }
    }
}
