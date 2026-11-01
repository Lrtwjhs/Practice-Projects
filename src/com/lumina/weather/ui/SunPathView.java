/*
 * Author: 一苇杭之 · Copyright ©2026 Lrtwjhs
 */

package com.lumina.weather.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/* JADX INFO: loaded from: C:\Users\Admin\AppData\Local\Temp\yunjia_apk\classes.dex */
public class SunPathView extends View {
    private static final int C_SUN = 0xFFFFD66E;
    private static final long ANIM_MS = 420L;
    private float frac;
    private final Paint p;
    private String sunrise;
    private String sunset;
    private final Paint txt;
    /* 弧线只随尺寸变化，Path/PathMeasure/虚线效果全部缓存，避免每帧重建 */
    private Path arcPath;
    private PathMeasure arcMeasure;
    private Path progPath;
    private DashPathEffect dash;
    private RadialGradient glow;
    private float[] pos;
    private float arcLen;
    private int geoW;
    private int geoH;
    private ValueAnimator fracAnim;

    public SunPathView(Context context) {
        super(context);
        this.p = new Paint(1);
        this.txt = new Paint(1);
        this.sunrise = "--:--";
        this.sunset = "--:--";
        this.frac = -1.0f;
        init();
    }

    public SunPathView(Context context, AttributeSet attributeSet) {
        super(context, attributeSet);
        this.p = new Paint(1);
        this.txt = new Paint(1);
        this.sunrise = "--:--";
        this.sunset = "--:--";
        this.frac = -1.0f;
        init();
    }

    private void init() {
        this.txt.setColor(-1);
        this.txt.setTextAlign(Paint.Align.CENTER);
    }

    private float dp(float f) {
        return TypedValue.applyDimension(1, f, getResources().getDisplayMetrics());
    }

    public void setData(String str, String str2, String str3) {
        setData(str, str2, str3, false);
    }

    /**
     * 太阳沿弧线滑到新的时刻位置，同城刷新才过渡；换城直接落到终值。
     * 原先 (min3 - min) / (min2 - min) 是整数除法，比例恒被截断为 0，
     * 太阳一直画在弧线起点；改为浮点除法后才真正落在当前时刻。
     */
    public void setData(String str, String str2, String str3, boolean z) {
        this.sunrise = hhmm(str);
        this.sunset = hhmm(str2);
        float frac = -1.0f;
        try {
            int min = toMin(str);
            int min2 = toMin(str2);
            int min3 = toMin(str3);
            if (min2 > min) {
                frac = Math.max(0.0f, Math.min(1.0f, ((float) (min3 - min)) / ((float) (min2 - min))));
            }
        } catch (Exception e) {
        }
        stopFracAnim();
        if (z && this.frac >= 0.0f && frac >= 0.0f && Math.abs(frac - this.frac) > 0.002f) {
            this.fracAnim = ValueAnimator.ofFloat(this.frac, frac);
            this.fracAnim.setDuration(ANIM_MS);
            this.fracAnim.setInterpolator(new DecelerateInterpolator());
            this.fracAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: com.lumina.weather.ui.SunPathView.1
                @Override // android.animation.ValueAnimator.AnimatorUpdateListener
                public void onAnimationUpdate(ValueAnimator valueAnimator) {
                    SunPathView.this.frac = ((Float) valueAnimator.getAnimatedValue()).floatValue();
                    SunPathView.this.invalidate();
                }
            });
            this.fracAnim.start();
            return;
        }
        this.frac = frac;
        invalidate();
    }

    private void stopFracAnim() {
        if (this.fracAnim != null) {
            this.fracAnim.cancel();
            this.fracAnim = null;
        }
    }

    private static String hhmm(String str) {
        return (str == null || str.length() < 16) ? "--:--" : str.substring(11, 16);
    }

    private static int toMin(String str) {
        return (Integer.parseInt(str.substring(11, 13)) * 60) + Integer.parseInt(str.substring(14, 16));
    }

    @Override // android.view.View
    protected void onDraw(Canvas canvas) {
        float width = getWidth();
        float height = getHeight();
        if (width == 0.0f) {
            return;
        }
        ensureGeometry(width, height);
        float fDp = dp(28.0f);
        float fDp2 = height - dp(34.0f);
        this.p.setColor(Color.argb(70, 255, 255, 255));
        this.p.setStrokeWidth(dp(1.0f));
        canvas.drawLine(fDp - dp(10.0f), fDp2, dp(10.0f) + (width - fDp), fDp2, this.p);
        this.p.setStyle(Paint.Style.STROKE);
        this.p.setStrokeWidth(dp(1.6f));
        this.p.setColor(Color.argb(90, 255, 255, 255));
        this.p.setPathEffect(this.dash);
        canvas.drawPath(this.arcPath, this.p);
        this.p.setPathEffect(null);
        if (this.frac >= 0.0f) {
            this.progPath.reset();
            this.arcMeasure.getSegment(0.0f, this.frac * this.arcLen, this.progPath, true);
            this.p.setColor(-1);
            this.p.setStrokeWidth(dp(2.2f));
            canvas.drawPath(this.progPath, this.p);
            this.p.setStyle(Paint.Style.FILL);
            this.arcMeasure.getPosTan(this.arcLen * this.frac, this.pos, null);
            // 光晕固定建在原点，画的时候平移到太阳位置，动画期间不必每帧重建渐变
            if (this.glow == null) {
                this.glow = new RadialGradient(0.0f, 0.0f, dp(16.0f), Color.argb(140, 255, 214, 110), 0, Shader.TileMode.CLAMP);
            }
            int iSave = canvas.save();
            canvas.translate(this.pos[0], this.pos[1]);
            this.p.setShader(this.glow);
            canvas.drawCircle(0.0f, 0.0f, dp(16.0f), this.p);
            this.p.setShader(null);
            canvas.restoreToCount(iSave);
            this.p.setColor(C_SUN);
            canvas.drawCircle(this.pos[0], this.pos[1], dp(6.0f), this.p);
            this.p.setColor(-1);
            canvas.drawCircle(this.pos[0], this.pos[1], dp(2.6f), this.p);
        } else {
            this.p.setStyle(Paint.Style.FILL);
        }
        this.txt.setTextSize(dp(12.0f));
        this.txt.setColor(Color.argb(230, 255, 255, 255));
        this.txt.setTextAlign(Paint.Align.LEFT);
        canvas.drawText("日出 " + this.sunrise, fDp - dp(10.0f), dp(20.0f) + fDp2, this.txt);
        this.txt.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText("日落 " + this.sunset, (width - fDp) + dp(10.0f), fDp2 + dp(20.0f), this.txt);
        this.txt.setTextAlign(Paint.Align.CENTER);
        this.txt.setColor(Color.argb(150, 255, 255, 255));
        canvas.drawText(dayLenText(), width / 2.0f, height - dp(4.0f), this.txt);
    }

    /* 弧线与 PathMeasure 只在尺寸变化时重建；太阳光晕只在 frac 变化时重建 */
    private void ensureGeometry(float width, float height) {
        int i = (int) width;
        int i2 = (int) height;
        if (this.arcPath != null && this.geoW == i && this.geoH == i2) {
            return;
        }
        float fDp = dp(28.0f);
        float fDp2 = height - dp(34.0f);
        float fDp3 = height - dp(64.0f);
        this.arcPath = new Path();
        this.arcPath.moveTo(fDp, fDp2);
        this.arcPath.quadTo(width / 2.0f, fDp2 - (fDp3 * 2.0f), width - fDp, fDp2);
        this.arcMeasure = new PathMeasure(this.arcPath, false);
        this.arcLen = this.arcMeasure.getLength();
        this.progPath = new Path();
        this.pos = new float[2];
        this.dash = new DashPathEffect(new float[]{dp(5.0f), dp(6.0f)}, 0.0f);
        this.geoW = i;
        this.geoH = i2;
    }

    @Override // android.view.View
    protected void onDetachedFromWindow() {
        stopFracAnim();
        super.onDetachedFromWindow();
    }

    private String dayLenText() {
        try {
            int i = ((Integer.parseInt(this.sunset.substring(0, 2)) * 60) + Integer.parseInt(this.sunset.substring(3, 5))) - ((Integer.parseInt(this.sunrise.substring(0, 2)) * 60) + Integer.parseInt(this.sunrise.substring(3, 5)));
            return i <= 0 ? "" : "日照时长 " + (i / 60) + "小时" + (i % 60) + "分";
        } catch (Exception e) {
            return "";
        }
    }
}
