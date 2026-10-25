package com.lumina.weather.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.LinearInterpolator;

/* JADX INFO: loaded from: C:\Users\Admin\AppData\Local\Temp\yunjia_apk\classes.dex */
public class WeatherIconView extends View {
    private ValueAnimator anim;
    private boolean animated;
    private boolean day;
    private float phase;
    private int type;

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
        this.type = i;
        this.day = z;
        if (z2 && !this.animated) {
            startAnim();
        }
        if (!z2 && this.animated) {
            stopAnim();
        }
        this.animated = z2;
        invalidate();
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
        super.onDetachedFromWindow();
    }

    @Override // android.view.View
    protected void onDraw(Canvas canvas) {
        float fMin = Math.min(getWidth(), getHeight());
        if (fMin > 0.0f) {
            IconPainter.draw(canvas, this.type, this.day, getWidth() / 2.0f, getHeight() / 2.0f, 0.9f * fMin, this.animated ? this.phase : 0.0f);
        }
    }
}
