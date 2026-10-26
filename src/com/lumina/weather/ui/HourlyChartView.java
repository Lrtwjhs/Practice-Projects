package com.lumina.weather.ui;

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
import com.lumina.weather.model.Models;
import com.lumina.weather.util.WCode;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/* JADX INFO: loaded from: C:\Users\Admin\AppData\Local\Temp\yunjia_apk\classes.dex */
public class HourlyChartView extends View {
    private int cnt;
    private boolean dayNow;
    private List<Models.Hourly> hours;
    private float itemW;
    private final Paint p;
    private float padH;
    private final Paint txt;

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
    }

    private float dp(float f) {
        return TypedValue.applyDimension(1, f, getResources().getDisplayMetrics());
    }

    public void setHours(List<Models.Hourly> list, boolean z) {
        if (list == null) {
            list = new ArrayList<>();
        }
        this.hours = list;
        this.dayNow = z;
        this.cnt = this.hours.size();
        requestLayout();
        invalidate();
    }

    @Override // android.view.View
    protected void onMeasure(int i, int i2) {
        setMeasuredDimension((int) ((this.padH * 2.0f) + (this.itemW * Math.max(this.cnt, 1))), (int) dp(178.0f));
    }

    @Override // android.view.View
    protected void onDraw(Canvas canvas) {
        double d;
        if (this.cnt != 0) {
            getWidth();
            getHeight();
            double dMax = -1.7976931348623157E308d;
            Iterator<Models.Hourly> it = this.hours.iterator();
            double dMin = Double.MAX_VALUE;
            while (true) {
                d = dMax;
                if (!it.hasNext()) {
                    break;
                }
                Models.Hourly next = it.next();
                dMin = Math.min(dMin, next.temp);
                dMax = Math.max(d, next.temp);
            }
            double d2 = d - dMin < 1.0d ? dMin + 1.0d : d;
            float fDp = dp(16.0f);
            float fDp2 = dp(46.0f);
            float fDp3 = dp(56.0f);
            float fDp4 = fDp2 + fDp3 + dp(26.0f);
            float fDp5 = fDp4 + dp(24.0f);
            float[] fArr = new float[this.cnt];
            float[] fArr2 = new float[this.cnt];
            int i = 0;
            while (true) {
                int i2 = i;
                if (i2 >= this.cnt) {
                    break;
                }
                fArr[i2] = this.padH + (i2 * this.itemW) + (this.itemW / 2.0f);
                fArr2[i2] = ((1.0f - ((float) ((this.hours.get(i2).temp - dMin) / (d2 - dMin)))) * fDp3) + fDp2;
                i = i2 + 1;
            }
            this.txt.setTextSize(dp(11.0f));
            this.txt.setColor(Color.argb(200, 255, 255, 255));
            int i3 = 0;
            while (true) {
                int i4 = i3;
                if (i4 >= this.cnt) {
                    break;
                }
                String str = this.hours.get(i4).time;
                if (i4 == 0) {
                    str = "现在";
                } else if (str.length() >= 16) {
                    String strHour = str.substring(11, 13);
                    str = ("00".equals(strHour) ? "24" : strHour) + "时";
                }
                canvas.drawText(str, fArr[i4], fDp, this.txt);
                i3 = i4 + 1;
            }
            Path path = new Path();
            path.moveTo(fArr[0], fArr2[0]);
            for (int i5 = 0; i5 < this.cnt - 1; i5++) {
                float f = (fArr[i5] + fArr[i5 + 1]) / 2.0f;
                float f2 = (fArr2[i5] + fArr2[i5 + 1]) / 2.0f;
                if (i5 == 0) {
                    path.quadTo(fArr[i5], fArr2[i5], f, f2);
                } else {
                    path.quadTo(fArr[i5], fArr2[i5], f, f2);
                }
            }
            path.lineTo(fArr[this.cnt - 1], fArr2[this.cnt - 1]);
            Path path2 = new Path(path);
            path2.lineTo(fArr[this.cnt - 1], fDp2 + fDp3 + dp(8.0f));
            path2.lineTo(fArr[0], fDp2 + fDp3 + dp(8.0f));
            path2.close();
            this.p.setShader(new LinearGradient(0.0f, fDp2, 0.0f, fDp2 + fDp3 + dp(8.0f), Color.argb(90, 255, 255, 255), Color.argb(0, 255, 255, 255), Shader.TileMode.CLAMP));
            canvas.drawPath(path2, this.p);
            this.p.setShader(null);
            this.p.setColor(-1);
            this.p.setStyle(Paint.Style.STROKE);
            this.p.setStrokeWidth(dp(2.0f));
            this.p.setStrokeCap(Paint.Cap.ROUND);
            canvas.drawPath(path, this.p);
            this.p.setStyle(Paint.Style.FILL);
            this.txt.setTextSize(dp(12.0f));
            int i6 = 0;
            while (true) {
                int i7 = i6;
                if (i7 < this.cnt) {
                    Models.Hourly hourly = this.hours.get(i7);
                    canvas.drawCircle(fArr[i7], fArr2[i7], dp(2.6f), this.p);
                    this.txt.setColor(-1);
                    canvas.drawText(Math.round(hourly.temp) + "°", fArr[i7], fArr2[i7] - dp(8.0f), this.txt);
                    IconPainter.draw(canvas, WCode.type(hourly.code), isHourDay(hourly.time), fArr[i7], fDp4, dp(26.0f), 0.0f);
                    if (hourly.precipProb >= 20) {
                        this.txt.setTextSize(dp(10.0f));
                        this.txt.setColor(Color.parseColor("#B3E5FC"));
                        canvas.drawText(hourly.precipProb + "%", fArr[i7], fDp5, this.txt);
                        this.txt.setTextSize(dp(12.0f));
                    }
                    i6 = i7 + 1;
                } else {
                    return;
                }
            }
        }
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
