package local.ctsgesture;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Toast;
import java.util.ArrayList;
import local.ctsgesture.GestureTemplate.Pt;

public final class RegisterActivity extends Activity {
    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        if (isInMultiWindowMode() || MonitorService.instance != null) {
            Toast.makeText(this, "정상 세로 화면에서 감시를 중지한 뒤 등록하세요.", Toast.LENGTH_LONG).show();
            finish(); return;
        }
        setContentView(new CaptureView(this));
    }
    private final class CaptureView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final ArrayList<Pt> path = new ArrayList<>();
        private final Handler handler = new Handler(Looper.getMainLooper());
        private final int[] loc = new int[2];
        private Pt firstTap;
        private long tapEnd, start;
        private boolean cancelled, drawing, pending;
        private String msg = "원하는 위치에서 한 번 그려 주세요";
        private GestureTemplate candidate;
        private final Runnable tapTimeout = () -> {
            if (firstTap != null && !pending && !drawing) {
                firstTap = null;
                msg = "스와이프하거나 같은 곳을 두 번 탭하세요";
                invalidate();
            }
        };

        CaptureView(Context c) { super(c); setFocusable(true); }
        private float dp(float n) { return n * getResources().getDisplayMetrics().density; }
        private Rect bounds() { return getWindowManager().getCurrentWindowMetrics().getBounds(); }
        private Pt point(float x, float y) {
            getLocationOnScreen(loc);
            Rect b = bounds();
            return new Pt(Math.max(0,Math.min(1,(x+loc[0]-b.left)/b.width())),
                    Math.max(0,Math.min(1,(y+loc[1]-b.top)/b.height())));
        }
        private void add(Pt p) {
            if (path.size() >= 512) { cancelled = true; return; }
            if (path.isEmpty() || GestureTemplate.dist(path.get(path.size()-1),p) >= .0008) path.add(p);
        }
        private void reset() {
            handler.removeCallbacks(tapTimeout); firstTap = null;
            drawing = pending = cancelled = false; candidate = null; path.clear();
            msg = "원하는 위치에서 한 번 그려 주세요"; invalidate();
        }
        private void confirm(GestureTemplate t) {
            candidate = t; pending = true; drawing = false;
            firstTap = null; handler.removeCallbacks(tapTimeout); invalidate();
            new AlertDialog.Builder(RegisterActivity.this)
                    .setTitle("제스처 등록")
                    .setMessage((t.doubleTap ? "두 번 탭" : "등록한 한 손가락 궤적")
                            + "을 서클 투 서치 실행 동작으로 저장할까요?")
                    .setPositiveButton("저장", (d,w) -> {
                        getSharedPreferences("gesture",MODE_PRIVATE).edit()
                                .putString("template",t.encode()).apply();
                        finish();
                    })
                    .setNegativeButton("다시 그리기", (d,w) -> reset())
                    .setNeutralButton("취소", (d,w) -> finish())
                    .setOnCancelListener(d -> reset()).show();
        }
        @Override public boolean performClick() { super.performClick(); return true; }
        @Override public boolean onTouchEvent(MotionEvent e) {
            if (pending) return true;
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    path.clear(); cancelled = false; drawing = true;
                    start = e.getEventTime();
                    add(point(e.getX(),e.getY())); invalidate(); return true;
                case MotionEvent.ACTION_POINTER_DOWN:
                    cancelled = true; firstTap = null; path.clear();
                    msg = "한 손가락만 사용해 주세요"; invalidate(); return true;
                case MotionEvent.ACTION_MOVE:
                    if (drawing && !cancelled && e.getPointerCount() == 1) {
                        for (int i=0; i<e.getHistorySize(); i++)
                            add(point(e.getHistoricalX(i),e.getHistoricalY(i)));
                        add(point(e.getX(),e.getY())); invalidate();
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    drawing = false; performClick();
                    if (cancelled) { path.clear(); invalidate(); return true; }
                    add(point(e.getX(),e.getY()));
                    if (cancelled || path.isEmpty()) { path.clear(); invalidate(); return true; }
                    long dur=e.getEventTime()-start;
                    double len=GestureTemplate.length(path);
                    try {
                        if (len >= GestureTemplate.MIN_STROKE && dur <= 2500) {
                            confirm(GestureTemplate.stroke(path));
                        } else if (len <= .020 && dur >= 15 && dur <= 450) {
                            Pt p=path.get(0);
                            if (firstTap != null && start-tapEnd >= 25 && start-tapEnd <= 480
                                    && GestureTemplate.dist(firstTap,p) <= .035) {
                                confirm(GestureTemplate.tap(firstTap));
                            } else {
                                firstTap=p; tapEnd=e.getEventTime(); path.clear();
                                msg="같은 곳을 한 번 더 탭하세요";
                                handler.removeCallbacks(tapTimeout);
                                handler.postDelayed(tapTimeout, 500); invalidate();
                            }
                        } else {
                            firstTap=null; path.clear();
                            msg="2.5초 이내에 조금 더 길게 그려 주세요"; invalidate();
                        }
                    } catch (IllegalArgumentException ex) {
                        path.clear(); firstTap=null; msg=ex.getMessage(); invalidate();
                    }
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    drawing=false; cancelled=true; firstTap=null; path.clear();
                    msg="시스템 제스처와 겹쳤습니다. 위치를 조금 옮겨 보세요.";
                    invalidate(); return true;
                default: return true;
            }
        }
        private void drawPath(Canvas c, java.util.List<Pt> p) {
            if (p.isEmpty()) return;
            Rect b=bounds(); getLocationOnScreen(loc);
            float ox=b.left-loc[0], oy=b.top-loc[1];
            Path line=new Path();
            for (int i=0;i<p.size();i++) {
                Pt v=p.get(i);
                float x=ox+(float)(v.x*b.width()), y=oy+(float)(v.y*b.height());
                if (i==0) line.moveTo(x,y); else line.lineTo(x,y);
            }
            paint.setColor(0xff51c7ab); paint.setStrokeWidth(dp(4)); paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeJoin(Paint.Join.ROUND); paint.setStrokeCap(Paint.Cap.ROUND); c.drawPath(line,paint);
            paint.setStyle(Paint.Style.FILL);
            Pt a=p.get(0); c.drawCircle(ox+(float)(a.x*b.width()),oy+(float)(a.y*b.height()),dp(5),paint);
        }
        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            c.drawColor(0xff16191d);
            paint.setColor(0xff343944); paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(dp(1));
            for (int i=1;i<4;i++) {
                float x=getWidth()*i/4f, y=getHeight()*i/4f;
                c.drawLine(x,0,x,getHeight(),paint); c.drawLine(0,y,getWidth(),y,paint);
            }
            paint.setStyle(Paint.Style.FILL); paint.setTextAlign(Paint.Align.CENTER);
            paint.setColor(0xffe5e7eb); paint.setTextSize(dp(20));
            c.drawText("제스처 등록",getWidth()/2f,dp(75),paint);
            paint.setTextSize(dp(14)); paint.setColor(0xffaeb6c3);
            c.drawText("한 손가락 스와이프·모양·두 번 탭",getWidth()/2f,dp(103),paint);
            paint.setColor(0xffe9eef5); paint.setTextSize(dp(15));
            c.drawText(msg,getWidth()/2f,getHeight()/2f,paint);
            if(candidate!=null) drawPath(c,candidate.pts);
            else if(drawing) drawPath(c,path);
            else if(firstTap!=null) drawPath(c,java.util.List.of(firstTap));
        }
        @Override protected void onDetachedFromWindow() {
            handler.removeCallbacksAndMessages(null); super.onDetachedFromWindow();
        }
    }
}
