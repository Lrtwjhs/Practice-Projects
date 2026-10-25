package com.lumina.weather;

import android.content.Context;
import android.content.Intent;
import android.os.Process;
import java.io.PrintWriter;
import java.io.StringWriter;

/* JADX INFO: loaded from: C:\Users\Admin\AppData\Local\Temp\yunjia_apk\classes.dex */
public class CrashGuard implements Thread.UncaughtExceptionHandler {
    private final Context app;

    private CrashGuard(Context context) {
        this.app = context.getApplicationContext();
    }

    public static void install(Context context) {
        if (!(Thread.getDefaultUncaughtExceptionHandler() instanceof CrashGuard)) {
            Thread.setDefaultUncaughtExceptionHandler(new CrashGuard(context));
        }
    }

    @Override // java.lang.Thread.UncaughtExceptionHandler
    public void uncaughtException(Thread thread, Throwable th) {
        StringWriter stringWriter = new StringWriter();
        th.printStackTrace(new PrintWriter(stringWriter));
        String str = "Thread: " + thread.getName() + "\n\n" + stringWriter.toString();
        try {
            Intent intent = new Intent(this.app, (Class<?>) CrashActivity.class);
            intent.addFlags(268468224);
            intent.putExtra("trace", str);
            this.app.startActivity(intent);
        } catch (Exception e) {
        }
        Process.killProcess(Process.myPid());
        System.exit(1);
    }
}
