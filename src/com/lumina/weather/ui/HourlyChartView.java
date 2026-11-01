/*
 * Author: 一苇杭之 · Copyright ©2026 Lrtwjhs
 */

package com.lumina.weather.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import com.lumina.weather.model.Models;
import com.lumina.weather.util.WCode;
import java.util.ArrayList;
import java.util.List;

/* JADX INFO: loaded from: C:\Users\Admin\AppData\Local\Temp\yunjia_apk\classes.dex */
public class HourlyChartView extends View {
    private static final int C_PRECIP = 0xFFB3E5FC;
    private static final long ANIM_MS = 300L;
    private int cnt;
    private boolean dayNow;
    private List<Models.Hourly> hours;
    private float itemW;
    private final Paint p;
    private float padH;
    private final Paint txt;
    /* 几何与 Path 只在数据变化时重算：原先每帧都要算坐标、新建 Path 与渐变 */
    private float[] xs;
    private float[] ys;
    private float[] targetYs;
    private float[] fromYs;
    private ValueAnimator anim;
    private boolean animating;
    private final Path linePath = new Path();
    private final Path fillPath = new Path();
    private LinearGradient fillShader;
    private boolean geoReady;
    private float textY;
    private float lineTop;
    private float lineHeight;
    private float iconY;
    private float iconSize;
    private float precipY;
    private float fillBottom;
    private float pointR;
    private float strokeW;

    public HourlyChartView(Context context) {
        super(context);
        this.p = new Paint(1);
        this.txt = new Paint(1);
        this.hours = new ArrayList();
        this.dayNow = true;
        this.cnt = 0;
        init(context);
    }

    public HourlyChartView(Context context, AttributeSet attributeSet) {
        super(context, attributeSet);
        this.p = new Paint(1);
        this.txt = new Paint(1);
        this.hours = new ArrayList();
        this.dayNow = true;
        this.cnt = 0;
        init(context);
    }

    private void init(Context context) {
        this.itemW = dp(56.0f);
        this.padH = dp(16.0f);
        this.txt.setColor(-1);
        this.txt.setTextAlign(Paint.Align.CENTER);
        // 纵向刻度全是固定 dp，构造时算一次即可，原来每帧要调十余次 applyDimension
        this.textY = dp(16.0f);
        this.lineTop = dp(46.0f);
        this.lineHeight = dp(56.0f);
        this.iconY = this.lineTop + this.lineHeight + dp(26.0f);
        this.precipY = this.iconY + dp(24.0f);
        this.fillBottom = this.lineTop + this.lineHeight + dp(8.0f);
        this.iconSize = dp(26.0f);
        this.pointR = dp(2.6f);
        this.strokeW = dp(2.0f);
        this.fillShader = new LinearGradient(0.0f, this.lineTop, 0.0f, this.fillBottom, Color.argb(90, 255, 255, 255), Color.argb(0, 255, 255, 255), Shader.TileMode.CLAMP);
    }

    private float dp(float f) {
        return TypedValue.applyDimension(1, f, getResources().getDisplayMetrics());
    }

    public void setHours(List<Models.Hourly> list, boolean z) {
        setHours(list, z, false);
    }

    /**
     * 同城刷新时折线从一个形状长到另一个形状；换城直接落位。
     * 点数发生变化无法逐点对应，也直接落位。
     */
    public void setHours(List<Models.Hourly> list, boolean z, boolean z2) {
        if (list == null) {
            list = new ArrayList<>();
        }
        boolean zCan = z2 && this.geoReady && this.ys != null && this.cnt == list.size() && this.cnt > 0 && this.ys.length == this.cnt;
        if (zCan) {
            if (this.fromYs == null || this.fromYs.length != this.cnt) {
                this.fromYs = new float[this.cnt];
            }
            System.arraycopy(this.ys, 0, this.fromYs, 0, this.cnt);
        } else {
            stopAnim();
            this.ys = null;
        }
        this.hours = list;
        this.dayNow = z;
        this.cnt = this.hours.size();
        this.geoReady = false;
        requestLayout();
        if (zCan) {
            startAnim();
        } else {
            invalidate();
        }
    }

    private void startAnim() {
        stopAnim();
        this.animating = true;
        ValueAnimator valueAnimatorOfFloat = ValueAnimator.ofFloat(0.0f, 1.0f);
        valueAnimatorOfFloat.setDuration(ANIM_MS);
        valueAnimatorOfFloat.setInterpolator(new DecelerateInterpolator());
        valueAnimatorOfFloat.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: com.lumina.weather.ui.HourlyChartView.1
            @Override // android.animation.ValueAnimator.AnimatorUpdateListener
            public void onAnimationUpdate(ValueAnimator valueAnimator) {
                if (HourlyChartView.this.xs == null || HourlyChartView.this.xs.length != HourlyChartView.this.cnt || HourlyChartView.this.targetYs == null || HourlyChartView.this.targetYs.length != HourlyChartView.this.cnt) {
                    return;
                }
                float fFloatValue = ((Float) valueAnimator.getAnimatedValue()).floatValue();
                if (HourlyChartView.this.ys == null || HourlyChartView.this.ys.length != HourlyChartView.this.cnt) {
                    HourlyChartView.this.ys = new float[HourlyChartView.this.cnt];
                }
                for (int i = 0; i < HourlyChartView.this.cnt; i++) {
                    HourlyChartView.this.ys[i] = HourlyChartView.this.fromYs[i] + ((HourlyChartView.this.targetYs[i] - HourlyChartView.this.fromYs[i]) * fFloatValue);
                }
                if (fFloatValue >= 1.0f) {
                    HourlyChartView.this.animating = false;
                    System.arraycopy(HourlyChartView.this.targetYs, 0, HourlyChartView.this.ys, 0, HourlyChartView.this.cnt);
                }
                if (HourlyChartView.this.geoReady) {
                    HourlyChartView.this.buildPaths();
                }
                HourlyChartView.this.invalidate();
            }
        });
        this.anim = valueAnimatorOfFloat;
        valueAnimatorOfFloat.start();
    }

    private void stopAnim() {
        if (this.anim != null) {
            this.anim.cancel();
            this.anim = null;
        }
        this.animating = false;
    }

    @Override // android.view.View
    protected void onDetachedFromWindow() {
        stopAnim();
        super.onDetachedFromWindow();
    }

    @Override // android.view.View
    protected void onMeasure(int i, int i2) {
        setMeasuredDimension((int) ((this.padH * 2.0f) + (this.itemW * Math.max(this.cnt, 1))), (int) dp(178.0f));
    }

    @Override // android.view.View
    protected void onDraw(Canvas canvas) {
        if (this.cnt == 0) {
            return;
        }
        ensureGeometry();
        this.txt.setTextSize(dp(11.0f));
        this.txt.setColor(Color.argb(200, 255, 255, 255));
        for (int i = 0; i < this.cnt; i++) {
            String str = this.hours.get(i).time;
            if (i == 0) {
                str = "现在";
            } else if (str.length() >= 16) {
                str = str.substring(11, 13) + "时";
            }
            canvas.drawText(str, this.xs[i], this.textY, this.txt);
        }
        this.p.setShader(this.fillShader);
        canvas.drawPath(this.fillPath, this.p);
        this.p.setShader(null);
        this.p.setColor(-1);
        this.p.setStyle(Paint.Style.STROKE);
        this.p.setStrokeWidth(this.strokeW);
        this.p.setStrokeCap(Paint.Cap.ROUND);
        canvas.drawPath(this.linePath, this.p);
        this.p.setStyle(Paint.Style.FILL);
        this.txt.setTextSize(dp(12.0f));
        for (int i2 = 0; i2 < this.cnt; i2++) {
            Models.Hourly hourly = this.hours.get(i2);
            canvas.drawCircle(this.xs[i2], this.ys[i2], this.pointR, this.p);
            this.txt.setColor(-1);
            canvas.drawText(Math.round(hourly.temp) + "°", this.xs[i2], this.ys[i2] - dp(8.0f), this.txt);
            IconPainter.draw(canvas, WCode.type(hourly.code), isHourDay(hourly.time), this.xs[i2], this.iconY, this.iconSize, 0.0f);
            if (hourly.precipProb >= 20) {
                this.txt.setTextSize(dp(10.0f));
                this.txt.setColor(C_PRECIP);
                canvas.drawText(hourly.precipProb + "%", this.xs[i2], this.precipY, this.txt);
                this.txt.setTextSize(dp(12.0f));
            }
        }
    }

    /* 坐标、折线、填充面只在数据变化后重算一次 */
    private void ensureGeometry() {
        if (this.geoReady && this.xs != null && this.xs.length == this.cnt) {
            return;
        }
        double dMax = -1.7976931348623157E308d;
        double dMin = Double.MAX_VALUE;
        for (int i = 0; i < this.cnt; i++) {
            double temp = this.hours.get(i).temp;
            dMin = Math.min(dMin, temp);
            dMax = Math.max(dMax, temp);
        }
        double d2 = dMax - dMin < 1.0d ? dMin + 1.0d : dMax;
        if (this.xs == null || this.xs.length != this.cnt) {
            this.xs = new float[this.cnt];
            this.targetYs = new float[this.cnt];
        }
        for (int i2 = 0; i2 < this.cnt; i2++) {
            this.xs[i2] = this.padH + (i2 * this.itemW) + (this.itemW / 2.0f);
            this.targetYs[i2] = ((1.0f - ((float) ((this.hours.get(i2).temp - dMin) / (d2 - dMin)))) * this.lineHeight) + this.lineTop;
        }
        if (this.animating) {
            // 过渡中由动画逐帧插值并重建，这里不覆盖
            this.geoReady = true;
            return;
        }
        if (this.ys == null || this.ys.length != this.cnt) {
            this.ys = new float[this.cnt];
        }
        System.arraycopy(this.targetYs, 0, this.ys, 0, this.cnt);
        buildPaths();
        this.geoReady = true;
    }

    /** 按当前的 ys 重建折线与填充面；静止时只调一次，过渡中逐帧调用 */
    private void buildPaths() {
        this.linePath.reset();
        this.linePath.moveTo(this.xs[0], this.ys[0]);
        for (int i3 = 0; i3 < this.cnt - 1; i3++) {
            float f = (this.xs[i3] + this.xs[i3 + 1]) / 2.0f;
            float f2 = (this.ys[i3] + this.ys[i3 + 1]) / 2.0f;
            this.linePath.quadTo(this.xs[i3], this.ys[i3], f, f2);
        }
        this.linePath.lineTo(this.xs[this.cnt - 1], this.ys[this.cnt - 1]);
        this.fillPath.set(this.linePath);
        this.fillPath.lineTo(this.xs[this.cnt - 1], this.fillBottom);
        this.fillPath.lineTo(this.xs[0], this.fillBottom);
        this.fillPath.close();
    }

    private boolean isHourDay(String str) {
        if (str.length() < 13) {
            return this.dayNow;
        }
        try {
            int i = Integer.parseInt(str.substring(11, 13));
            return i >= 6 && i < 19;
        } catch (Exception e) {
            return this.dayNow;
        }
    }
}
