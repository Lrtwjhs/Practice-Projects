/*
 * Author: 一苇杭之 · Copyright ©2026 Lrtwjhs
 */

package com.lumina.weather;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.text.method.ScrollingMovementMethod;
import android.util.TypedValue;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;

/* JADX INFO: loaded from: C:\Users\Admin\AppData\Local\Temp\yunjia_apk\classes.dex */
public class CrashActivity extends Activity {
    @Override // android.app.Activity
    protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(1);
        linearLayout.setBackgroundColor(Color.parseColor("#1A0505"));
        int iDp = (int) dp(20.0f);
        linearLayout.setPadding(iDp, iDp * 2, iDp, iDp);
        TextView textView = new TextView(this);
        textView.setText("应用发生错误，请截图此页面反馈");
        textView.setTextColor(Color.parseColor("#FF5252"));
        textView.setTextSize(2, 18.0f);
        textView.getPaint().setFakeBoldText(true);
        linearLayout.addView(textView);
        TextView textView2 = new TextView(this);
        textView2.setText(Build.MANUFACTURER + " " + Build.MODEL + " · Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")");
        textView2.setTextColor(Color.parseColor("#FF8A80"));
        textView2.setTextSize(2, 12.0f);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-2, -2);
        layoutParams.topMargin = (int) dp(6.0f);
        textView2.setLayoutParams(layoutParams);
        linearLayout.addView(textView2);
        ScrollView scrollView = new ScrollView(this);
        TextView textView3 = new TextView(this);
        String trace = getIntent() == null ? null : getIntent().getStringExtra(CrashGuard.EXTRA_TRACE);
        if (trace == null || trace.length() == 0) {
            trace = readLastTrace();
        }
        textView3.setText(trace == null ? "未能读取崩溃信息" : trace);
        textView3.setTextColor(Color.parseColor("#FFCDD2"));
        textView3.setTextSize(2, 11.0f);
        textView3.setTypeface(Typeface.MONOSPACE);
        textView3.setMovementMethod(new ScrollingMovementMethod());
        textView3.setTextIsSelectable(true);
        scrollView.addView(textView3);
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(-1, 0, 1.0f);
        layoutParams2.topMargin = (int) dp(14.0f);
        scrollView.setLayoutParams(layoutParams2);
        linearLayout.addView(scrollView);
        setContentView(linearLayout);
    }

    private float dp(float f) {
        return TypedValue.applyDimension(1, f, getResources().getDisplayMetrics());
    }

    /** 崩溃页在独立进程，万一 Intent 没带上堆栈，就从落盘记录里取 */
    private String readLastTrace() {
        FileInputStream fileInputStream = null;
        try {
            File file = new File(new File(getFilesDir(), CrashGuard.DIR), CrashGuard.LAST);
            if (!file.exists()) {
                return null;
            }
            fileInputStream = new FileInputStream(file);
            ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
            byte[] bArr = new byte[4096];
            while (true) {
                int i = fileInputStream.read(bArr);
                if (i < 0) {
                    break;
                }
                byteArrayOutputStream.write(bArr, 0, i);
            }
            fileInputStream.close();
            fileInputStream = null;
            return byteArrayOutputStream.toString("UTF-8");
        } catch (Throwable th) {
            if (fileInputStream != null) {
                try {
                    fileInputStream.close();
                } catch (Throwable th2) {
                }
            }
            return null;
        }
    }
}
