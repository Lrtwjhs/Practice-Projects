/*
 * Author: 一苇杭之 · Copyright ©2026 Lrtwjhs
 */

package com.lumina.weather.ui;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import com.lumina.weather.util.WCode;

/* JADX INFO: loaded from: C:\Users\Admin\AppData\Local\Temp\yunjia_apk\classes.dex */
public class IconPainter {
    private static final Paint P = new Paint(1);
    /* 绘制期复用的临时对象，避免每个图标都新建 Path / RectF */
    private static final Path PATH = new Path();
    private static final RectF RECT_BOUND = new RectF();
    private static final RectF RECT_LAYER = new RectF();

    /* 颜色改为常量：原先每次绘制都要 Color.parseColor 解析字符串，24 小时卡片每帧解析近百次 */
    private static final int C_SUN_RAY = 0xFFFFCA28;
    private static final int C_SUN_IN = 0xFFFFE082;
    private static final int C_SUN_OUT = 0xFFFF9F1C;
    private static final int C_MOON = 0xFFFFE9A8;
    private static final int C_CLOUD_DAY_IN = 0xFFFFFFFF;
    private static final int C_CLOUD_DAY_OUT = 0xFFDCEAFF;
    private static final int C_CLOUD_NIGHT_IN = 0xFFC9D6E4;
    private static final int C_CLOUD_NIGHT_OUT = 0xFF7E93AB;
    private static final int C_RAIN = 0xFF64C7F6;
    private static final int C_BOLT_IN = 0xFFFFE082;
    private static final int C_BOLT_OUT = 0xFFFFB300;
    private static final int C_MASK = 0xFF000000;
    private static final PorterDuffXfermode XFER_DST_OUT = new PorterDuffXfermode(PorterDuff.Mode.DST_OUT);

    public static void draw(Canvas canvas, int i, boolean z, float f, float f2, float f3, float f4) {
        switch (i) {
            case WCode.CLEAR /* 0 */:
                if (!z) {
                    drawMoon(canvas, f, f2, f3);
                } else {
                    drawSun(canvas, f, f2, f3, f4, true);
                }
                break;
            case WCode.PARTLY /* 1 */:
                if (z) {
                    drawSun(canvas, f - (f3 * 0.18f), f2 - (f3 * 0.18f), f3 * 0.62f, f4, true);
                } else {
                    drawMoon(canvas, f - (f3 * 0.18f), f2 - (f3 * 0.18f), 0.55f * f3);
                }
                drawCloud(canvas, (0.08f * f3) + f, (0.12f * f3) + f2, f3 * 0.72f, z);
                break;
            case WCode.CLOUDY /* 2 */:
                drawCloud(canvas, (f3 * 0.16f) + f, f2 - (f3 * 0.14f), 0.55f * f3, z);
                drawCloud(canvas, f - (0.05f * f3), (f3 * 0.1f) + f2, f3 * 0.72f, z);
                break;
            case WCode.FOG /* 3 */:
                drawCloud(canvas, f, f2 - (f3 * 0.14f), 0.68f * f3, z);
                drawFogLines(canvas, f, (f3 * 0.16f) + f2, f3);
                break;
            case WCode.DRIZZLE /* 4 */:
                drawCloud(canvas, f, f2 - (0.08f * f3), f3 * 0.72f, z);
                drawDrops(canvas, f, f2 + (f3 * 0.18f), f3, 2, f4);
                break;
            case WCode.RAIN /* 5 */:
                drawCloud(canvas, f, f2 - (f3 * 0.1f), 0.74f * f3, z);
                drawDrops(canvas, f, f2 + (f3 * 0.16f), f3, 3, f4);
                break;
            case WCode.SNOW /* 6 */:
                drawCloud(canvas, f, f2 - (f3 * 0.1f), 0.74f * f3, z);
                drawFlakes(canvas, f, (f3 * 0.18f) + f2, f3, f4);
                break;
            case WCode.THUNDER /* 7 */:
                drawCloud(canvas, f, f2 - (0.12f * f3), 0.78f * f3, z);
                drawBolt(canvas, f, (f3 * 0.14f) + f2, f3);
                break;
            default:
                drawCloud(canvas, f, f2, 0.7f * f3, z);
                break;
        }
    }

    private static void drawSun(Canvas canvas, float f, float f2, float f3, float f4, boolean z) {
        float f5 = f3 * 0.3f;
        if (z) {
            P.setColor(C_SUN_RAY);
            P.setStrokeWidth(0.055f * f3);
            P.setStrokeCap(Paint.Cap.ROUND);
            float f6 = f4 * 6.2832f;
            int i = 0;
            while (true) {
                int i2 = i;
                if (i2 >= 8) {
                    break;
                }
                double d = ((double) f6) + ((((double) i2) * 3.141592653589793d) / 4.0d);
                float fCos = (float) Math.cos(d);
                float fSin = (float) Math.sin(d);
                canvas.drawLine((fCos * f5 * 1.35f) + f, (fSin * f5 * 1.35f) + f2, (fCos * f5 * 1.75f) + f, f2 + (fSin * f5 * 1.75f), P);
                i = i2 + 1;
            }
        }
        P.setShader(new RadialGradient(f - (0.3f * f5), f2 - (0.3f * f5), 1.7f * f5, C_SUN_IN, C_SUN_OUT, Shader.TileMode.CLAMP));
        canvas.drawCircle(f, f2, f5, P);
        P.setShader(null);
    }

    private static void drawMoon(Canvas canvas, float f, float f2, float f3) {
        float f4 = 0.32f * f3;
        RECT_LAYER.set(f - (f4 * 1.6f), f2 - (f4 * 1.6f), (f4 * 1.6f) + f, (1.6f * f4) + f2);
        int iSaveLayer = canvas.saveLayer(RECT_LAYER, null);
        P.setColor(C_MOON);
        canvas.drawCircle(f, f2, f4, P);
        P.setXfermode(XFER_DST_OUT);
        P.setColor(C_MASK);
        canvas.drawCircle((0.55f * f4) + f, f2 - (0.35f * f4), f4 * 0.82f, P);
        P.setXfermode(null);
        canvas.restoreToCount(iSaveLayer);
    }

    private static void drawCloud(Canvas canvas, float f, float f2, float f3, boolean z) {
        float f4 = f3 * 0.62f;
        PATH.reset();
        float f5 = f2 + (f4 * 0.3f);
        RECT_BOUND.set(f - (f3 * 0.42f), f5 - (0.22f * f4), (0.42f * f3) + f, (0.18f * f4) + f5);
        PATH.addRoundRect(RECT_BOUND, f4 * 0.2f, f4 * 0.2f, Path.Direction.CW);
        PATH.addCircle(f - (0.16f * f3), f2 - (f4 * 0.02f), f4 * 0.3f, Path.Direction.CW);
        PATH.addCircle((0.1f * f3) + f, f2 - (0.14f * f4), 0.38f * f4, Path.Direction.CW);
        PATH.addCircle((f3 * 0.3f) + f, (f4 * 0.02f) + f2, 0.26f * f4, Path.Direction.CW);
        P.setShader(new LinearGradient(f, f2 - (0.5f * f4), f, f5 + (f4 * 0.2f), z ? C_CLOUD_DAY_IN : C_CLOUD_NIGHT_IN, z ? C_CLOUD_DAY_OUT : C_CLOUD_NIGHT_OUT, Shader.TileMode.CLAMP));
        canvas.drawPath(PATH, P);
        P.setShader(null);
    }

    private static void drawDrops(Canvas canvas, float f, float f2, float f3, int i, float f4) {
        P.setColor(C_RAIN);
        P.setStrokeWidth(0.05f * f3);
        P.setStrokeCap(Paint.Cap.ROUND);
        float f5 = f3 * 0.2f;
        float f6 = f - (((i - 1) * f5) / 2.0f);
        float f7 = f3 * 0.13f;
        float f8 = f3 * 0.1f;
        for (int i2 = 0; i2 < i; i2++) {
            float f9 = ((f4 * f8) * (1.0f + (i2 * 0.15f))) % f8;
            float f10 = (i2 * f5) + f6;
            canvas.drawLine(f10, f2 + f9, f10 - (0.03f * f3), f9 + f2 + f7, P);
        }
    }

    private static void drawFlakes(Canvas canvas, float f, float f2, float f3, float f4) {
        float f5;
        P.setColor(-1);
        P.setStrokeWidth(0.032f * f3);
        P.setStrokeCap(Paint.Cap.ROUND);
        float f6 = f3 * 0.24f;
        for (int i2 = 0; i2 < 3; i2++) {
                float f7 = (i2 * f6) + (f - f6);
                if (i2 == 1) {
                    f5 = 0.0f;
                } else {
                    f5 = i2 == 0 ? (-f3) * 0.02f : 0.02f * f3;
                }
                float f8 = f7 + f5;
                float f9 = f2 + (i2 == 1 ? 0.05f * f3 : (-f3) * 0.02f);
                float f10 = f3 * 0.075f;
                for (int i4 = 0; i4 < 3; i4++) {
                        double d = (((double) i4) * 3.141592653589793d) / 3.0d;
                        canvas.drawLine(f8 - (((float) Math.cos(d)) * f10), f9 - (((float) Math.sin(d)) * f10), f8 + (((float) Math.cos(d)) * f10), f9 + (((float) Math.sin(d)) * f10), P);
                }
        }
    }

    private static void drawBolt(Canvas canvas, float f, float f2, float f3) {
        PATH.reset();
        PATH.moveTo((f3 * 0.06f) + f, f2 - (f3 * 0.2f));
        PATH.lineTo(f - (0.14f * f3), (f3 * 0.06f) + f2);
        PATH.lineTo(f - (0.01f * f3), (f3 * 0.06f) + f2);
        PATH.lineTo(f - (0.08f * f3), (f3 * 0.26f) + f2);
        PATH.lineTo((0.16f * f3) + f, f2 - (f3 * 0.02f));
        PATH.lineTo((0.03f * f3) + f, f2 - (f3 * 0.02f));
        PATH.close();
        P.setShader(new LinearGradient(f, f2 - (f3 * 0.2f), f, f2 + (f3 * 0.26f), C_BOLT_IN, C_BOLT_OUT, Shader.TileMode.CLAMP));
        canvas.drawPath(PATH, P);
        P.setShader(null);
    }

    private static void drawFogLines(Canvas canvas, float f, float f2, float f3) {
        P.setColor(Color.argb(220, 236, 240, 244));
        P.setStrokeWidth(0.045f * f3);
        P.setStrokeCap(Paint.Cap.ROUND);
        int i = 0;
        while (true) {
            int i2 = i;
            if (i2 < 3) {
                float f4 = f2 + (i2 * f3 * 0.11f);
                float f5 = f3 * (0.26f - (i2 * 0.03f));
                float f6 = i2 % 2 == 0 ? f3 * 0.04f : (-f3) * 0.04f;
                canvas.drawLine((f - f5) + f6, f4, f5 + f + f6, f4, P);
                i = i2 + 1;
            } else {
                return;
            }
        }
    }
}
