package com.lumina.weather.ui;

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

/* JADX INFO: loaded from: C:\Users\Admin\AppData\Local\Temp\yunjia_apk\classes.dex */
public class TempBarView extends View {
    private double gMax;
    private double gMin;
    private double max;
    private double min;
    private final Paint p;
    private final RectF rect;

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
        this.min = d;
        this.max = d2;
        this.gMin = d3;
        this.gMax = d4;
        if (this.gMax - this.gMin < 1.0d) {
            this.gMax = this.gMin + 1.0d;
        }
        invalidate();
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
            float f3 = (float) ((((double) width) * (this.min - this.gMin)) / (this.gMax - this.gMin));
            float f4 = (float) ((((double) width) * (this.max - this.gMin)) / (this.gMax - this.gMin));
            this.rect.set(f3, f - (fDp / 2.0f), Math.max(f4, f3 + fDp), f + (fDp / 2.0f));
            this.p.setShader(new LinearGradient(f3, 0.0f, Math.max(f4, fDp + f3), 0.0f, Color.parseColor("#64B5F6"), Color.parseColor("#FF9F1C"), Shader.TileMode.CLAMP));
            canvas.drawRoundRect(this.rect, f2, f2, this.p);
            this.p.setShader(null);
        }
    }
}
