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
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/* JADX INFO: loaded from: C:\Users\Admin\AppData\Local\Temp\yunjia_apk\classes.dex */
public class TempBarView extends View {
    private static final int C_COLD = 0xFF64B5F6;
    private static final int C_HOT = 0xFFFF9F1C;
    private static final long ANIM_MS = 260L;
    /* 待显示的目标值；cur* 是当前实际绘制的值，动画期间在两者之间插值 */
    private double gMax;
    private double gMin;
    private double max;
    private double min;
    private double curMin;
    private double curMax;
    private double curGMin;
    private double curGMax;
    private double fromMin;
    private double fromMax;
    private double fromGMin;
    private double fromGMax;
    private boolean hasData;
    private ValueAnimator anim;
    private final Paint p;
    private final RectF rect;
    /* 渐变随宽度与温度区间变化，只在两者都变了才重建 */
    private LinearGradient barShader;
    private float shWidth = -1.0f;
    private double shMin;
    private double shMax;
    private double shGMin;
    private double shGMax;

    public TempBarView(Context context) {
        super(context);
        this.p = new Paint(1);
        this.min = 0.0d;
        this.max = 10.0d;
        this.gMin = -5.0d;
        this.gMax = 25.0d;
        this.rect = new RectF();
    }

    public TempBarView(Context context, AttributeSet attributeSet) {
        super(context, attributeSet);
        this.p = new Paint(1);
        this.min = 0.0d;
        this.max = 10.0d;
        this.gMin = -5.0d;
        this.gMax = 25.0d;
        this.rect = new RectF();
    }

    public void setData(double d, double d2, double d3, double d4) {
        setData(d, d2, d3, d4, false);
    }

    /**
     * 新的温度区间按 260ms 缓出过渡，柱子长度与配色一起生长。
     * 同城刷新才传 animate，换城时直接落到终值。
     */
    public void setData(double d, double d2, double d3, double d4, boolean z) {
        double d5 = d4;
        if (d5 - d3 < 1.0d) {
            d5 = d3 + 1.0d;
        }
        if (this.hasData && this.curMin == d && this.curMax == d2 && this.curGMin == d3 && this.curGMax == d5) {
            return;
        }
        if (z && this.hasData) {
            this.fromMin = this.curMin;
            this.fromMax = this.curMax;
            this.fromGMin = this.curGMin;
            this.fromGMax = this.curGMax;
            this.min = d;
            this.max = d2;
            this.gMin = d3;
            this.gMax = d5;
            startAnim();
        } else {
            stopAnim();
            this.curMin = d;
            this.curMax = d2;
            this.curGMin = d3;
            this.curGMax = d5;
            this.min = d;
            this.max = d2;
            this.gMin = d3;
            this.gMax = d5;
            invalidate();
        }
        this.hasData = true;
    }

    private void startAnim() {
        stopAnim();
        this.anim = ValueAnimator.ofFloat(0.0f, 1.0f);
        this.anim.setDuration(ANIM_MS);
        this.anim.setInterpolator(new DecelerateInterpolator());
        this.anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: com.lumina.weather.ui.TempBarView.1
            @Override // android.animation.ValueAnimator.AnimatorUpdateListener
            public void onAnimationUpdate(ValueAnimator valueAnimator) {
                float fFloatValue = ((Float) valueAnimator.getAnimatedValue()).floatValue();
                if (fFloatValue >= 1.0f) {
                    // 落点必须取精确的目标值：from + (to - from) * 1.0f 有浮点误差，
                    // 差一点点就会让下次同值刷新不早退，白跑一遍看不见的动画
                    TempBarView.this.curMin = TempBarView.this.min;
                    TempBarView.this.curMax = TempBarView.this.max;
                    TempBarView.this.curGMin = TempBarView.this.gMin;
                    TempBarView.this.curGMax = TempBarView.this.gMax;
                } else {
                    TempBarView.this.curMin = TempBarView.this.fromMin + ((TempBarView.this.min - TempBarView.this.fromMin) * fFloatValue);
                    TempBarView.this.curMax = TempBarView.this.fromMax + ((TempBarView.this.max - TempBarView.this.fromMax) * fFloatValue);
                    TempBarView.this.curGMin = TempBarView.this.fromGMin + ((TempBarView.this.gMin - TempBarView.this.fromGMin) * fFloatValue);
                    TempBarView.this.curGMax = TempBarView.this.fromGMax + ((TempBarView.this.gMax - TempBarView.this.fromGMax) * fFloatValue);
                }
                TempBarView.this.invalidate();
            }
        });
        this.anim.start();
    }

    private void stopAnim() {
        if (this.anim != null) {
            this.anim.cancel();
            this.anim = null;
        }
    }

    @Override // android.view.View
    protected void onDetachedFromWindow() {
        stopAnim();
        super.onDetachedFromWindow();
    }

    private float dp(float f) {
        return TypedValue.applyDimension(1, f, getResources().getDisplayMetrics());
    }

    @Override // android.view.View
    protected void onDraw(Canvas canvas) {
        float width = getWidth();
        float height = getHeight();
        if (width != 0.0f) {
            float fDp = dp(5.0f);
            float f = height / 2.0f;
            float f2 = fDp / 2.0f;
            this.rect.set(0.0f, f - (fDp / 2.0f), width, (fDp / 2.0f) + f);
            this.p.setShader(null);
            this.p.setColor(Color.argb(50, 255, 255, 255));
            canvas.drawRoundRect(this.rect, f2, f2, this.p);
            float f3 = (float) ((((double) width) * (this.curMin - this.curGMin)) / (this.curGMax - this.curGMin));
            float f4 = (float) ((((double) width) * (this.curMax - this.curGMin)) / (this.curGMax - this.curGMin));
            this.rect.set(f3, f - (fDp / 2.0f), Math.max(f4, f3 + fDp), f + (fDp / 2.0f));
            if (this.barShader == null || this.shWidth != width || this.shMin != this.curMin || this.shMax != this.curMax || this.shGMin != this.curGMin || this.shGMax != this.curGMax) {
                this.barShader = new LinearGradient(f3, 0.0f, Math.max(f4, fDp + f3), 0.0f, C_COLD, C_HOT, Shader.TileMode.CLAMP);
                this.shWidth = width;
                this.shMin = this.curMin;
                this.shMax = this.curMax;
                this.shGMin = this.curGMin;
                this.shGMax = this.curGMax;
            }
            this.p.setShader(this.barShader);
            canvas.drawRoundRect(this.rect, f2, f2, this.p);
            this.p.setShader(null);
        }
    }
}
