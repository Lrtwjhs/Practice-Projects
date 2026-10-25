package com.lumina.weather.ui;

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

/* JADX INFO: loaded from: C:\Users\Admin\AppData\Local\Temp\yunjia_apk\classes.dex */
public class SunPathView extends View {
    private float frac;
    private final Paint p;
    private String sunrise;
    private String sunset;
    private final Paint txt;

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
        super(context);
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
        this.sunrise = hhmm(str);
        this.sunset = hhmm(str2);
        this.frac = -1.0f;
        try {
            int min = toMin(str);
            int min2 = toMin(str2);
            int min3 = toMin(str3);
            if (min2 > min) {
                this.frac = Math.max(0.0f, Math.min(1.0f, (min3 - min) / (min2 - min)));
            }
        } catch (Exception e) {
        }
        invalidate();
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
        if (width != 0.0f) {
            float fDp = dp(28.0f);
            float fDp2 = height - dp(34.0f);
            float fDp3 = height - dp(64.0f);
            Path path = new Path();
            path.moveTo(fDp, fDp2);
            path.quadTo(width / 2.0f, fDp2 - (fDp3 * 2.0f), width - fDp, fDp2);
            this.p.setColor(Color.argb(70, 255, 255, 255));
            this.p.setStrokeWidth(dp(1.0f));
            canvas.drawLine(fDp - dp(10.0f), fDp2, dp(10.0f) + (width - fDp), fDp2, this.p);
            PathMeasure pathMeasure = new PathMeasure(path, false);
            float length = pathMeasure.getLength();
            this.p.setStyle(Paint.Style.STROKE);
            this.p.setStrokeWidth(dp(1.6f));
            this.p.setColor(Color.argb(90, 255, 255, 255));
            this.p.setPathEffect(new DashPathEffect(new float[]{dp(5.0f), dp(6.0f)}, 0.0f));
            canvas.drawPath(path, this.p);
            this.p.setPathEffect(null);
            if (this.frac >= 0.0f) {
                Path path2 = new Path();
                pathMeasure.getSegment(0.0f, this.frac * length, path2, true);
                this.p.setColor(-1);
                this.p.setStrokeWidth(dp(2.2f));
                canvas.drawPath(path2, this.p);
                this.p.setStyle(Paint.Style.FILL);
                float[] fArr = new float[2];
                pathMeasure.getPosTan(length * this.frac, fArr, null);
                this.p.setShader(new RadialGradient(fArr[0], fArr[1], dp(16.0f), Color.argb(140, 255, 214, 110), 0, Shader.TileMode.CLAMP));
                canvas.drawCircle(fArr[0], fArr[1], dp(16.0f), this.p);
                this.p.setShader(null);
                this.p.setColor(Color.parseColor("#FFD66E"));
                canvas.drawCircle(fArr[0], fArr[1], dp(6.0f), this.p);
                this.p.setColor(-1);
                canvas.drawCircle(fArr[0], fArr[1], dp(2.6f), this.p);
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
