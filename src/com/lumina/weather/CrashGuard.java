/*
 * Author: 一苇杭之 · Copyright ©2026 Lrtwjhs
 */

package com.lumina.weather;

import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Process;

import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.Locale;

public class CrashGuard implements Thread.UncaughtExceptionHandler {
    /** 崩溃页跑在 :crash 独立进程，本进程结束不会带走它 */
    public static final String EXTRA_TRACE = "trace";
    public static final String DIR = "crash";
    public static final String LAST = "last-trace.txt";
    private static final int KEEP = 5;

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
        String trace = "Thread: " + thread.getName() + "\n"
                + Build.MANUFACTURER + " " + Build.MODEL + " · Android " + Build.VERSION.RELEASE
                + " (API " + Build.VERSION.SDK_INT + ")\n"
                + "Version: " + versionName() + "\n\n"
                + stringWriter.toString();
        save(trace);
        try {
            Intent intent = new Intent(this.app, (Class<?>) CrashActivity.class);
            intent.addFlags(268468224); // NEW_TASK | CLEAR_TASK
            intent.putExtra(EXTRA_TRACE, trace);
            this.app.startActivity(intent);
        } catch (Exception e) {
            // 崩溃页起不来也要留痕，落盘已经写过
        }
        exitLater();
    }

    /**
     * 崩溃页在独立进程，本进程要让它接到启动事务之后再死。
     * 主线程此刻已不可用，交给守候线程延时收尾。
     */
    private static void exitLater() {
        Thread thread = new Thread(new Runnable() { // from class: com.lumina.weather.CrashGuard.1
            @Override // java.lang.Runnable
            public void run() {
                try {
                    Thread.sleep(300L);
                } catch (InterruptedException e) {
                }
                Process.killProcess(Process.myPid());
                System.exit(10);
            }
        }, "crash-exit");
        thread.setDaemon(false);
        thread.start();
    }

    private void save(String trace) {
        FileOutputStream fileOutputStream = null;
        try {
            File dir = new File(this.app.getFilesDir(), DIR);
            if (!dir.exists()) {
                dir.mkdirs();
            }
            fileOutputStream = new FileOutputStream(new File(dir, LAST));
            fileOutputStream.write(trace.getBytes("UTF-8"));
            fileOutputStream.flush();
            fileOutputStream.close();
            fileOutputStream = new FileOutputStream(new File(dir, stamp() + ".txt"));
            fileOutputStream.write(trace.getBytes("UTF-8"));
            fileOutputStream.flush();
            fileOutputStream.close();
            fileOutputStream = null;
            trim(dir);
        } catch (Throwable th) {
            if (fileOutputStream != null) {
                try {
                    fileOutputStream.close();
                } catch (Throwable th2) {
                }
            }
        }
    }

    /** 只保留最近 KEEP 份带时间戳的记录，last-trace.txt 不参与清理 */
    private static void trim(File dir) {
        File[] fileArrListFiles = dir.listFiles();
        if (fileArrListFiles == null) {
            return;
        }
        int i = 0;
        for (File file : fileArrListFiles) {
            if (!LAST.equals(file.getName())) {
                i++;
            }
        }
        if (i <= KEEP) {
            return;
        }
        Arrays.sort(fileArrListFiles, new Comparator<File>() { // from class: com.lumina.weather.CrashGuard.2
            @Override // java.util.Comparator
            public int compare(File file2, File file3) {
                long lastModified = file2.lastModified() - file3.lastModified();
                if (lastModified < 0) {
                    return -1;
                }
                return lastModified > 0 ? 1 : 0;
            }
        });
        for (File file : fileArrListFiles) {
            if (i <= KEEP) {
                break;
            }
            if (!LAST.equals(file.getName())) {
                file.delete();
                i--;
            }
        }
    }

    private static String stamp() {
        return new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date());
    }

    private String versionName() {
        try {
            return this.app.getPackageManager().getPackageInfo(this.app.getPackageName(), 0).versionName;
        } catch (Throwable th) {
            return "unknown";
        }
    }
}
