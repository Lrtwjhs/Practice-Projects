/*
 * Author: 一苇杭之 · Copyright ©2026 Lrtwjhs
 */

package com.lumina.weather.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;

/* JADX INFO: loaded from: C:\Users\Admin\AppData\Local\Temp\yunjia_apk\classes.dex */
public class WeatherIconView extends View {
    /* 图标交叉淡化，比天空短：图形小、变化明确，拖长了反而黏 */
    private static final long FADE_MS = 220L;

    private ValueAnimator anim;
    private boolean animated;
    private boolean day;
    private float phase;
    private int type;
    private ValueAnimator cross;
    private float mix = 1.0f;
    private int fromType;
    private boolean fromDay;
    private boolean hasIcon;

    public WeatherIconView(Context context) {
        super(context);
        this.type = 0;
        this.day = true;
        this.animated = false;
        this.phase = 0.0f;
    }

    public WeatherIconView(Context context, AttributeSet attributeSet) {
        super(context, attributeSet);
        this.type = 0;
        this.day = true;
        this.animated = false;
        this.phase = 0.0f;
    }

    public void setIcon(int i, boolean z, boolean z2) {
        if (this.hasIcon && (this.type != i || this.day != z)) {
            // 连续切换时从当前看得见的那一层起步，避免跳回上一个目标
            this.fromType = this.mix < 0.5f ? this.fromType : this.type;
            this.fromDay = this.mix < 0.5f ? this.fromDay : this.day;
            startCross();
        }
        this.type = i;
        this.day = z;
        this.hasIcon = true;
        if (z2 && !this.animated) {
            startAnim();
        }
        if (!z2 && this.animated) {
            stopAnim();
        }
        this.animated = z2;
        invalidate();
    }

    private void startCross() {
        if (this.cross == null) {
            this.cross = ValueAnimator.ofFloat(0.0f, 1.0f);
            this.cross.setDuration(FADE_MS);
            this.cross.setInterpolator(new DecelerateInterpolator());
            this.cross.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: com.lumina.weather.ui.WeatherIconView.2
                @Override // android.animation.ValueAnimator.AnimatorUpdateListener
                public void onAnimationUpdate(ValueAnimator valueAnimator) {
                    WeatherIconView.this.mix = ((Float) valueAnimator.getAnimatedValue()).floatValue();
                    WeatherIconView.this.invalidate();
                }
            });
        }
        this.cross.cancel();
        this.mix = 0.0f;
        this.cross.start();
    }

    private void startAnim() {
        if (this.anim == null) {
            this.anim = ValueAnimator.ofFloat(0.0f, 1.0f);
            this.anim.setDuration(6000L);
            this.anim.setRepeatCount(-1);
            this.anim.setInterpolator(new LinearInterpolator());
            this.anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: com.lumina.weather.ui.WeatherIconView.1
                @Override // android.animation.ValueAnimator.AnimatorUpdateListener
                public void onAnimationUpdate(ValueAnimator valueAnimator) {
                    WeatherIconView.this.phase = ((Float) valueAnimator.getAnimatedValue()).floatValue();
                    WeatherIconView.this.invalidate();
                }
            });
        }
        this.anim.start();
    }

    private void stopAnim() {
        if (this.anim != null) {
            this.anim.cancel();
        }
    }

    @Override // android.view.View
    protected void onDetachedFromWindow() {
        stopAnim();
        if (this.cross != null) {
            this.cross.cancel();
        }
        // 交叉淡化被打断时必须落到终态：mix 停在中间值会被 onDraw 当成"还在过渡"，
        // 画成两层半透明叠加且此后不再动。视图复用后这个残留会一直带着。
        this.mix = 1.0f;
        super.onDetachedFromWindow();
    }

    @Override // android.view.View
    protected void onDraw(Canvas canvas) {
        float fMin = Math.min(getWidth(), getHeight());
        if (fMin <= 0.0f) {
            return;
        }
        float width = getWidth() / 2.0f;
        float height = getHeight() / 2.0f;
        float f = 0.9f * fMin;
        float f2 = this.animated ? this.phase : 0.0f;
        if (this.mix < 1.0f) {
            drawLayer(canvas, this.fromType, this.fromDay, width, height, f, f2, 1.0f - this.mix);
            drawLayer(canvas, this.type, this.day, width, height, f, f2, this.mix);
            return;
        }
        IconPainter.draw(canvas, this.type, this.day, width, height, f, f2);
    }

    private void drawLayer(Canvas canvas, int i, boolean z, float f, float f2, float f3, float f4, float f5) {
        if (f5 <= 0.01f) {
            return;
        }
        int iSaveLayerAlpha = canvas.saveLayerAlpha(0.0f, 0.0f, getWidth(), getHeight(), (int) (255 * f5), Canvas.ALL_SAVE_FLAG);
        IconPainter.draw(canvas, i, z, f, f2, f3, f4);
        canvas.restoreToCount(iSaveLayerAlpha);
    }
}
