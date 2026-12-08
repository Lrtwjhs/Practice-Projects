/*
 * Author: 一苇杭之 · Copyright ©2026 Lrtwjhs
 */

package com.lumina.weather.ui;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.LinearInterpolator;
import java.util.Random;

/* JADX INFO: loaded from: C:\Users\Admin\AppData\Local\Temp\yunjia_apk\classes.dex */
public class SkyView extends View {
    /* 天空换色比其他动画慢：大面积渐变走快了反而显急 */
    private static final long FADE_MS = 600L;
    /* 8 类天气 × {日间顶, 日间底, 夜间顶, 夜间底}，整屏天空与顶栏横幅共用同一套色 */
    private static final int[][] THEMES = {
            {-14786592, -8467969, -16381146, -14800046},
            {-13737015, -7355416, -16117712, -14273446},
            {-12690824, -7362112, -15723233, -13878706},
            {-10851458, -6311230, -15327960, -12957092},
            {-13283221, -8611659, -15920097, -14009262},
            {-13745320, -9993057, -16051680, -14272692},
            {-11243377, -5256996, -15458768, -12956056},
            {-14933440, -12694930, -16118494, -14012078}
    };

    private ValueAnimator anim;
    private int botColor;
    private float[] clR;
    private float[] clSp;
    private float[] clX;
    private float[] clY;
    private boolean day;
    private final Paint p;
    private float[] rnSp;
    private float[] rnX;
    private float[] rnY;
    private boolean seeded;
    private float[] snPh;
    private float[] snSp;
    private float[] snX;
    private float[] snY;
    private float[] starPh;
    private float[] starX;
    private float[] starY;
    private long t0;
    private int topColor;
    private int type;
    /* 渐变对象只在尺寸/颜色变化时重建：原先每帧要新建 8 个 Shader */
    private LinearGradient skyShader;
    private LinearGradient vignetteShader;
    private RadialGradient[] cloudShaders;
    private RadialGradient celDayShader;
    private RadialGradient celNightShader;
    private int shW;
    private int shH;
    private int shTop;
    private int shBot;
    private int celDayW;
    private int celDayH;
    private int celNightW;
    private int celNightH;

    /* 天气切换过渡：颜色插值 + 粒子层交叉淡化，避免整块硬切 */
    private final ArgbEvaluator argb = new ArgbEvaluator();
    private ValueAnimator fade;
    private float fadeT = 1.0f;
    private boolean hasWeather;
    private int bgFromTop;
    private int bgFromBot;
    private int bgToTop;
    private int bgToBot;
    private int fxFromType;
    private int fxToType;
    private boolean fxFromDay;
    private boolean fxToDay = true;

    public SkyView(Context context) {
        super(context);
        this.p = new Paint(1);
        this.type = 0;
        this.day = true;
        this.topColor = Color.parseColor("#1E5FE0");
        this.botColor = Color.parseColor("#7EC9FF");
        this.seeded = false;
        init();
    }

    public SkyView(Context context, AttributeSet attributeSet) {
        super(context, attributeSet);
        this.p = new Paint(1);
        this.type = 0;
        this.day = true;
        this.topColor = Color.parseColor("#1E5FE0");
        this.botColor = Color.parseColor("#7EC9FF");
        this.seeded = false;
        init();
    }

    private void init() {
        this.anim = ValueAnimator.ofFloat(0.0f, 1.0f);
        this.anim.setDuration(100000L);
        this.anim.setRepeatCount(-1);
        this.anim.setInterpolator(new LinearInterpolator());
        this.anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: com.lumina.weather.ui.SkyView.1
            @Override // android.animation.ValueAnimator.AnimatorUpdateListener
            public void onAnimationUpdate(ValueAnimator valueAnimator) {
                SkyView.this.invalidate();
            }
        });
    }

    public void setWeather(int i, boolean z) {
        if (!this.hasWeather) {
            this.hasWeather = true;
            this.type = i;
            this.day = z;
            applyTheme();
            this.bgFromTop = this.topColor;
            this.bgToTop = this.topColor;
            this.bgFromBot = this.botColor;
            this.bgToBot = this.botColor;
            this.fxFromType = i;
            this.fxToType = i;
            this.fxFromDay = z;
            this.fxToDay = z;
            this.fadeT = 1.0f;
            invalidate();
            return;
        }
        if (this.type == i && this.day == z) {
            return;
        }
        // 过渡中途再次切换时，从"当前实际显示的样子"起步，不跳回上一个目标
        int iIntValue = ((Integer) this.argb.evaluate(this.fadeT, Integer.valueOf(this.bgFromTop), Integer.valueOf(this.bgToTop))).intValue();
        int iIntValue2 = ((Integer) this.argb.evaluate(this.fadeT, Integer.valueOf(this.bgFromBot), Integer.valueOf(this.bgToBot))).intValue();
        boolean z2 = this.fadeT < 0.5f ? this.fxFromDay : this.fxToDay;
        int i2 = this.fadeT < 0.5f ? this.fxFromType : this.fxToType;
        this.fxFromType = i2;
        this.fxFromDay = z2;
        this.bgFromTop = iIntValue;
        this.bgFromBot = iIntValue2;
        this.type = i;
        this.day = z;
        applyTheme();
        this.bgToTop = this.topColor;
        this.bgToBot = this.botColor;
        this.fxToType = i;
        this.fxToDay = z;
        startFade();
    }

    private void startFade() {
        if (this.fade == null) {
            this.fade = ValueAnimator.ofFloat(0.0f, 1.0f);
            this.fade.setDuration(FADE_MS);
            this.fade.setInterpolator(new AccelerateDecelerateInterpolator());
            this.fade.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() { // from class: com.lumina.weather.ui.SkyView.2
                @Override // android.animation.ValueAnimator.AnimatorUpdateListener
                public void onAnimationUpdate(ValueAnimator valueAnimator) {
                    SkyView.this.fadeT = ((Float) valueAnimator.getAnimatedValue()).floatValue();
                    SkyView.this.invalidate();
                }
            });
        }
        this.fade.cancel();
        this.fadeT = 0.0f;
        this.fade.start();
    }

    private void applyTheme() {
        int[] iArr2 = THEMES[Math.min(Math.max(this.type, 0), THEMES.length - 1)];
        this.topColor = this.day ? iArr2[0] : iArr2[2];
        this.botColor = this.day ? iArr2[1] : iArr2[3];
    }

    /**
     * 顶部横幅（城市名那条）的底色：取同一套主题的天空顶部色压暗一档，
     * 白字仍清晰，换天气时与整屏天空一起变，不再是一块写死的深蓝。
     */
    public static int bannerColor(int i, boolean z) {
        int[] iArr = THEMES[Math.min(Math.max(i, 0), THEMES.length - 1)];
        int i2 = z ? iArr[0] : iArr[2];
        return Color.rgb(Math.round(Color.red(i2) * 0.86f),
                Math.round(Color.green(i2) * 0.86f),
                Math.round(Color.blue(i2) * 0.86f));
    }

    @Override // android.view.View
    protected void onSizeChanged(int i, int i2, int i3, int i4) {
        if (i <= 0 || i2 <= 0 || this.seeded) {
            return;
        }
        seed(i, i2);
        this.seeded = true;
    }

    private void seed(int i, int i2) {
        Random random = new Random(42L);
        this.cloudShaders = null;
        this.starX = new float[90];
        this.starY = new float[90];
        this.starPh = new float[90];
        for (int i3 = 0; i3 < 90; i3++) {
            this.starX[i3] = random.nextFloat() * i;
            this.starY[i3] = random.nextFloat() * i2 * 0.75f;
            this.starPh[i3] = random.nextFloat() * 6.28f;
        }
        this.clX = new float[5];
        this.clY = new float[5];
        this.clR = new float[5];
        this.clSp = new float[5];
        for (int i4 = 0; i4 < 5; i4++) {
            this.clX[i4] = random.nextFloat() * i;
            this.clY[i4] = i2 * (0.08f + (random.nextFloat() * 0.3f));
            this.clR[i4] = i * (0.14f + (random.nextFloat() * 0.12f));
            this.clSp[i4] = 0.008f + (random.nextFloat() * 0.015f);
        }
        this.rnX = new float[70];
        this.rnY = new float[70];
        this.rnSp = new float[70];
        for (int i5 = 0; i5 < 70; i5++) {
            this.rnX[i5] = random.nextFloat() * i;
            this.rnY[i5] = random.nextFloat() * i2;
            this.rnSp[i5] = 0.9f + (random.nextFloat() * 0.7f);
        }
        this.snX = new float[50];
        this.snY = new float[50];
        this.snPh = new float[50];
        this.snSp = new float[50];
        for (int i6 = 0; i6 < 50; i6++) {
            this.snX[i6] = random.nextFloat() * i;
            this.snY[i6] = random.nextFloat() * i2;
            this.snPh[i6] = random.nextFloat() * 6.28f;
            this.snSp[i6] = 0.1f + (random.nextFloat() * 0.14f);
        }
    }

    @Override // android.view.View
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        this.t0 = System.currentTimeMillis();
        this.anim.start();
    }

    @Override // android.view.View
    protected void onDetachedFromWindow() {
        this.anim.cancel();
        if (this.fade != null) {
            this.fade.cancel();
        }
        super.onDetachedFromWindow();
    }

    @Override // android.view.View
    protected void onDraw(Canvas canvas) {
        int width = getWidth();
        int height = getHeight();
        if (width != 0 && height != 0) {
            float fCurrentTimeMillis = System.currentTimeMillis() - this.t0;
            int iIntValue = this.topColor;
            int iIntValue2 = this.botColor;
            boolean z = this.fadeT < 1.0f;
            if (z) {
                iIntValue = ((Integer) this.argb.evaluate(this.fadeT, Integer.valueOf(this.bgFromTop), Integer.valueOf(this.bgToTop))).intValue();
                iIntValue2 = ((Integer) this.argb.evaluate(this.fadeT, Integer.valueOf(this.bgFromBot), Integer.valueOf(this.bgToBot))).intValue();
            }
            if (z || this.skyShader == null || this.shW != width || this.shH != height || this.shTop != iIntValue || this.shBot != iIntValue2) {
                this.skyShader = new LinearGradient(0.0f, 0.0f, 0.0f, height, iIntValue, iIntValue2, Shader.TileMode.CLAMP);
                this.shW = width;
                this.shH = height;
                this.shTop = iIntValue;
                this.shBot = iIntValue2;
            }
            if (this.vignetteShader == null) {
                this.vignetteShader = new LinearGradient(0.0f, 0.0f, 0.0f, height, Color.argb(40, 0, 0, 0), 0, Shader.TileMode.CLAMP);
            }
            this.p.setShader(this.skyShader);
            canvas.drawRect(0.0f, 0.0f, width, height, this.p);
            this.p.setShader(null);
            // 旧天气的粒子层淡出、新天气的淡入，两层同时在场才不会有"啪"的一下
            if (this.fadeT < 1.0f) {
                drawFx(canvas, width, height, fCurrentTimeMillis, this.fxFromType, this.fxFromDay, 1.0f - this.fadeT);
            }
            drawFx(canvas, width, height, fCurrentTimeMillis, this.fxToType, this.fxToDay, this.fadeT);
            this.p.setShader(this.vignetteShader);
            canvas.drawRect(0.0f, 0.0f, width, height, this.p);
            this.p.setShader(null);
        }
    }

    private void drawFx(Canvas canvas, int i, int i2, float f, int i3, boolean z, float f2) {
        if (f2 <= 0.01f) {
            return;
        }
        if (i3 == 0 || i3 == 1) {
            drawCelestial(canvas, i, i2, z, f2);
        }
        if (!z) {
            drawStars(canvas, i, i2, f, f2);
        }
        if (i3 != 0) {
            drawClouds(canvas, i, i2, f, z, f2);
        }
        if (i3 == 5 || i3 == 4 || i3 == 7) {
            drawRain(canvas, i, i2, f, f2);
        }
        if (i3 == 6) {
            drawSnow(canvas, i, i2, f, f2);
        }
        if (i3 == 7) {
            drawFlash(canvas, i, i2, f, f2);
        }
    }

    private void drawCelestial(Canvas canvas, int i, int i2, boolean z, float f) {
        float f2 = 0.8f * i;
        float f3 = 0.14f * i2;
        float f4 = 0.24f * i2;
        RadialGradient radialGradient;
        if (z) {
            if (this.celDayShader == null || this.celDayW != i || this.celDayH != i2) {
                this.celDayShader = new RadialGradient(0.0f, 0.0f, f4, Color.argb(200, 255, 224, 140), 0, Shader.TileMode.CLAMP);
                this.celDayW = i;
                this.celDayH = i2;
            }
            radialGradient = this.celDayShader;
        } else {
            if (this.celNightShader == null || this.celNightW != i || this.celNightH != i2) {
                this.celNightShader = new RadialGradient(0.0f, 0.0f, f4, Color.argb(160, 245, 243, 206), 0, Shader.TileMode.CLAMP);
                this.celNightW = i;
                this.celNightH = i2;
            }
            radialGradient = this.celNightShader;
        }
        int iAlpha = alpha(255, f);
        int iSave = canvas.save();
        canvas.translate(f2, f3);
        this.p.setShader(radialGradient);
        this.p.setAlpha(iAlpha);
        canvas.drawCircle(0.0f, 0.0f, f4, this.p);
        this.p.setShader(null);
        this.p.setAlpha(255);
        canvas.restoreToCount(iSave);
        this.p.setColor(z ? Color.argb(235, 255, 214, 110) : Color.argb(235, 250, 247, 220));
        this.p.setAlpha(alpha(235, f));
        canvas.drawCircle(f2, f3, i2 * 0.055f, this.p);
        if (!z) {
            this.p.setColor(Color.argb(60, 180, 175, 140));
            canvas.drawCircle(f2 - (i2 * 0.015f), f3 - (i2 * 0.01f), i2 * 0.012f, this.p);
            canvas.drawCircle((i2 * 0.02f) + f2, (i2 * 0.018f) + f3, i2 * 0.009f, this.p);
        }
        this.p.setAlpha(255);
    }

    private void drawStars(Canvas canvas, int i, int i2, float f, float f2) {
        for (int i3 = 0; i3 < this.starX.length; i3++) {
            this.p.setColor(Color.argb(alpha(Math.max(((int) (80.0d * Math.sin((0.0016f * f) + this.starPh[i3]))) + 90, 20), f2), 255, 255, 255));
            canvas.drawCircle(this.starX[i3], this.starY[i3], 2.2f, this.p);
        }
    }

    private void drawClouds(Canvas canvas, int i, int i2, float f, boolean z, float f2) {
        if (this.cloudShaders == null) {
            this.cloudShaders = new RadialGradient[this.clR.length];
            for (int i3 = 0; i3 < this.clR.length; i3++) {
                this.cloudShaders[i3] = new RadialGradient(0.0f, 0.0f, this.clR[i3], -1, 0, Shader.TileMode.CLAMP);
            }
        }
        int iAlpha = alpha(z ? 70 : 40, f2);
        for (int i4 = 0; i4 < this.clX.length; i4++) {
            float f3 = ((this.clX[i4] + (this.clSp[i4] * f)) % (i + (this.clR[i4] * 4.0f))) - (this.clR[i4] * 2.0f);
            float f4 = this.clY[i4];
            float f5 = this.clR[i4];
            int iSave = canvas.save();
            canvas.translate(f3, f4);
            this.p.setShader(this.cloudShaders[i4]);
            this.p.setAlpha(iAlpha);
            canvas.drawCircle(0.0f, 0.0f, f5, this.p);
            this.p.setShader(null);
            this.p.setAlpha(255);
            canvas.restoreToCount(iSave);
        }
    }

    private void drawRain(Canvas canvas, int i, int i2, float f, float f2) {
        this.p.setColor(Color.argb(100, 200, 230, 255));
        this.p.setAlpha(alpha(100, f2));
        this.p.setStrokeWidth(3.0f);
        float f3 = i2 * 0.035f;
        float f4 = f3 * 0.18f;
        for (int i3 = 0; i3 < this.rnX.length; i3++) {
            float f5 = ((this.rnY[i3] + (this.rnSp[i3] * f)) % (i2 + f3)) - f3;
            canvas.drawLine(this.rnX[i3], f5, this.rnX[i3] - f4, f5 + f3, this.p);
        }
        this.p.setAlpha(255);
    }

    private void drawSnow(Canvas canvas, int i, int i2, float f, float f2) {
        this.p.setColor(-1);
        this.p.setAlpha(alpha(190, f2));
        for (int i3 = 0; i3 < this.snX.length; i3++) {
            float f3 = ((this.snY[i3] + (this.snSp[i3] * f)) % (i2 + 20)) - 10.0f;
            float fSin = this.snX[i3] + (26.0f * ((float) Math.sin((0.0011f * f) + this.snPh[i3])));
            canvas.drawCircle(fSin, f3, 4.0f, this.p);
        }
        this.p.setAlpha(255);
    }

    private void drawFlash(Canvas canvas, int i, int i2, float f, float f2) {
        float f3 = f % 7000.0f;
        if (f3 < 260.0f) {
            this.p.setColor(Color.argb(alpha((int) ((f3 < 130.0f ? f3 / 130.0f : 1.0f - ((f3 - 130.0f) / 130.0f)) * 70.0f), f2), 235, 240, 255));
            canvas.drawRect(0.0f, 0.0f, i, i2, this.p);
        }
    }

    private static int alpha(int i, float f) {
        int i2 = (int) (i * f);
        if (i2 < 0) {
            return 0;
        }
        if (i2 > 255) {
            return 255;
        }
        return i2;
    }
}
