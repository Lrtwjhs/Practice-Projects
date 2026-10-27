package com.lumina.weather.ui;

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
import android.view.animation.LinearInterpolator;
import java.util.Random;

/* JADX INFO: loaded from: C:\Users\Admin\AppData\Local\Temp\yunjia_apk\classes.dex */
public class SkyView extends View {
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
    private RadialGradient celestialShader;
    private int shW;
    private int shH;
    private int shTop;
    private int shBot;
    private boolean cloudShaderDay;
    private int celW;
    private int celH;
    private boolean celDay;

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
        this.type = i;
        this.day = z;
        applyTheme();
        invalidate();
    }

    private void applyTheme() {
        int[][] iArr = {new int[]{-14786592, -8467969, -16381146, -14800046}, new int[]{-13737015, -7355416, -16117712, -14273446}, new int[]{-12690824, -7362112, -15723233, -13878706}, new int[]{-10851458, -6311230, -15327960, -12957092}, new int[]{-13283221, -8611659, -15920097, -14009262}, new int[]{-13745320, -9993057, -16051680, -14272692}, new int[]{-11243377, -5256996, -15458768, -12956056}, new int[]{-14933440, -12694930, -16118494, -14012078}};
        int[] iArr2 = iArr[Math.min(this.type, iArr.length - 1)];
        this.topColor = this.day ? iArr2[0] : iArr2[2];
        this.botColor = this.day ? iArr2[1] : iArr2[3];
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
        super.onDetachedFromWindow();
    }

    @Override // android.view.View
    protected void onDraw(Canvas canvas) {
        int width = getWidth();
        int height = getHeight();
        if (width != 0 && height != 0) {
            float fCurrentTimeMillis = System.currentTimeMillis() - this.t0;
            if (this.skyShader == null || this.shW != width || this.shH != height || this.shTop != this.topColor || this.shBot != this.botColor) {
                this.skyShader = new LinearGradient(0.0f, 0.0f, 0.0f, height, this.topColor, this.botColor, Shader.TileMode.CLAMP);
                this.vignetteShader = new LinearGradient(0.0f, 0.0f, 0.0f, height, Color.argb(40, 0, 0, 0), 0, Shader.TileMode.CLAMP);
                this.shW = width;
                this.shH = height;
                this.shTop = this.topColor;
                this.shBot = this.botColor;
            }
            this.p.setShader(this.skyShader);
            canvas.drawRect(0.0f, 0.0f, width, height, this.p);
            this.p.setShader(null);
            if (this.type == 0 || this.type == 1) {
                drawCelestial(canvas, width, height);
            }
            if (!this.day) {
                drawStars(canvas, width, height, fCurrentTimeMillis);
            }
            if (this.type != 0) {
                drawClouds(canvas, width, height, fCurrentTimeMillis);
            }
            if (this.type == 5 || this.type == 4 || this.type == 7) {
                drawRain(canvas, width, height, fCurrentTimeMillis);
            }
            if (this.type == 6) {
                drawSnow(canvas, width, height, fCurrentTimeMillis);
            }
            if (this.type == 7) {
                drawFlash(canvas, width, height, fCurrentTimeMillis);
            }
            this.p.setShader(this.vignetteShader);
            canvas.drawRect(0.0f, 0.0f, width, height, this.p);
            this.p.setShader(null);
        }
    }

    private void drawCelestial(Canvas canvas, int i, int i2) {
        float f = 0.8f * i;
        float f2 = 0.14f * i2;
        float f3 = 0.24f * i2;
        if (this.celestialShader == null || this.celW != i || this.celH != i2 || this.celDay != this.day) {
            this.celestialShader = new RadialGradient(0.0f, 0.0f, f3, this.day ? Color.argb(200, 255, 224, 140) : Color.argb(160, 245, 243, 206), 0, Shader.TileMode.CLAMP);
            this.celW = i;
            this.celH = i2;
            this.celDay = this.day;
        }
        int iSave = canvas.save();
        canvas.translate(f, f2);
        this.p.setShader(this.celestialShader);
        canvas.drawCircle(0.0f, 0.0f, f3, this.p);
        this.p.setShader(null);
        canvas.restoreToCount(iSave);
        this.p.setColor(this.day ? Color.argb(235, 255, 214, 110) : Color.argb(235, 250, 247, 220));
        canvas.drawCircle(f, f2, i2 * 0.055f, this.p);
        if (!this.day) {
            this.p.setColor(Color.argb(60, 180, 175, 140));
            canvas.drawCircle(f - (i2 * 0.015f), f2 - (i2 * 0.01f), i2 * 0.012f, this.p);
            canvas.drawCircle((i2 * 0.02f) + f, (i2 * 0.018f) + f2, i2 * 0.009f, this.p);
        }
    }

    private void drawStars(Canvas canvas, int i, int i2, float f) {
        for (int i3 = 0; i3 < this.starX.length; i3++) {
            this.p.setColor(Color.argb(Math.max(((int) (80.0d * Math.sin((0.0016f * f) + this.starPh[i3]))) + 90, 20), 255, 255, 255));
            canvas.drawCircle(this.starX[i3], this.starY[i3], 2.2f, this.p);
        }
    }

    private void drawClouds(Canvas canvas, int i, int i2, float f) {
        int i3 = this.day ? 70 : 40;
        if (this.cloudShaders == null || this.cloudShaderDay != this.day) {
            this.cloudShaders = new RadialGradient[this.clR.length];
            for (int i4 = 0; i4 < this.clR.length; i4++) {
                this.cloudShaders[i4] = new RadialGradient(0.0f, 0.0f, this.clR[i4], Color.argb(i3, 255, 255, 255), 0, Shader.TileMode.CLAMP);
            }
            this.cloudShaderDay = this.day;
        }
        for (int i5 = 0; i5 < this.clX.length; i5++) {
            float f2 = ((this.clX[i5] + (this.clSp[i5] * f)) % (i + (this.clR[i5] * 4.0f))) - (this.clR[i5] * 2.0f);
            float f3 = this.clY[i5];
            float f4 = this.clR[i5];
            int iSave = canvas.save();
            canvas.translate(f2, f3);
            this.p.setShader(this.cloudShaders[i5]);
            canvas.drawCircle(0.0f, 0.0f, f4, this.p);
            this.p.setShader(null);
            canvas.restoreToCount(iSave);
        }
    }

    private void drawRain(Canvas canvas, int i, int i2, float f) {
        this.p.setColor(Color.argb(100, 200, 230, 255));
        this.p.setStrokeWidth(3.0f);
        float f2 = i2 * 0.035f;
        float f3 = f2 * 0.18f;
        int i3 = 0;
        while (true) {
            int i4 = i3;
            if (i4 < this.rnX.length) {
                float f4 = ((this.rnY[i4] + (this.rnSp[i4] * f)) % (i2 + f2)) - f2;
                canvas.drawLine(this.rnX[i4], f4, this.rnX[i4] - f3, f4 + f2, this.p);
                i3 = i4 + 1;
            } else {
                return;
            }
        }
    }

    private void drawSnow(Canvas canvas, int i, int i2, float f) {
        for (int i3 = 0; i3 < this.snX.length; i3++) {
            float f2 = ((this.snY[i3] + (this.snSp[i3] * f)) % (i2 + 20)) - 10.0f;
            float fSin = this.snX[i3] + (26.0f * ((float) Math.sin((0.0011f * f) + this.snPh[i3])));
            this.p.setColor(Color.argb(190, 255, 255, 255));
            canvas.drawCircle(fSin, f2, 4.0f, this.p);
        }
    }

    private void drawFlash(Canvas canvas, int i, int i2, float f) {
        float f2 = f % 7000.0f;
        if (f2 < 260.0f) {
            this.p.setColor(Color.argb((int) ((f2 < 130.0f ? f2 / 130.0f : 1.0f - ((f2 - 130.0f) / 130.0f)) * 70.0f), 235, 240, 255));
            canvas.drawRect(0.0f, 0.0f, i, i2, this.p);
        }
    }
}
