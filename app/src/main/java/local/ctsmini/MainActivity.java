/*
 * Derived from parallelcc/MiCTS v2.6, MainActivity.kt.
 * Original project: https://github.com/parallelcc/MiCTS
 * Modified 2026-12-16: Java, single launcher activity, no settings or Xposed module.
 * SPDX-License-Identifier: GPL-3.0-only
 */
package local.ctsmini;

import android.app.Activity;
import android.os.Bundle;
import android.os.IBinder;
import android.os.SystemClock;
import android.widget.Toast;
import org.lsposed.hiddenapibypass.HiddenApiBypass;

public final class MainActivity extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        try {
            Bundle args = new Bundle();
            args.putLong("invocation_time_ms", SystemClock.elapsedRealtime());
            args.putInt("omni.entry_point", 1);
            args.putBoolean("micts_trigger", true);
            Class<?> serviceType = Class.forName("com.android.internal.app.IVoiceInteractionManagerService");
            IBinder binder = (IBinder) Class.forName("android.os.ServiceManager")
                    .getMethod("getService", String.class).invoke(null, "voiceinteraction");
            if (binder == null) throw new IllegalStateException("Voice service unavailable");
            Object service = Class.forName(serviceType.getName() + "$Stub")
                    .getMethod("asInterface", IBinder.class).invoke(null, binder);
            Object result = HiddenApiBypass.invoke(serviceType, service,
                    "showSessionFromSession", null, args, 7, "hyperOS_home");
            if (!Boolean.TRUE.equals(result)) showError();
        } catch (Exception | LinkageError e) {
            showError();
        } finally {
            finish();
        }
    }
    private void showError() {
        Toast.makeText(this, "서클 투 서치를 실행하지 못했습니다.", Toast.LENGTH_SHORT).show();
    }
}
