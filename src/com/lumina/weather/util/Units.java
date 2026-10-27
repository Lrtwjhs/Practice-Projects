package com.lumina.weather.util;

import android.graphics.Color;

/* JADX INFO: loaded from: C:\Users\Admin\AppData\Local\Temp\yunjia_apk\classes.dex */
public class Units {
    private static final double[] BEAUFORT = {1.0d, 6.0d, 12.0d, 20.0d, 29.0d, 39.0d, 50.0d, 62.0d, 75.0d, 89.0d, 103.0d, 118.0d};

    public static String windLevel(double d) {
        double[] dArr = BEAUFORT;
        int length = dArr.length;
        int i = 0;
        for (int i2 = 0; i2 < length && d >= dArr[i2]; i2++) {
            i++;
        }
        return i + "级";
    }

    public static String windDir(int i) {
        // 先归一到 0~359：负数直接参与 (i + 22) / 45 会得到负下标，取模后仍是负数而越界
        int i2 = ((i % 360) + 360) % 360;
        return new String[]{"北风", "东北风", "东风", "东南风", "南风", "西南风", "西风", "西北风"}[((i2 + 22) / 45) % 8];
    }

    public static String aqiText(double d) {
        if (d < 0.0d) {
            return "--";
        }
        if (d <= 50.0d) {
            return "优";
        }
        if (d <= 100.0d) {
            return "良";
        }
        if (d <= 150.0d) {
            return "轻度污染";
        }
        if (d <= 200.0d) {
            return "中度污染";
        }
        return d <= 300.0d ? "重度污染" : "严重污染";
    }

    public static int aqiColor(double d) {
        if (d < 0.0d) {
            return Color.parseColor("#9E9E9E");
        }
        if (d <= 50.0d) {
            return Color.parseColor("#34C759");
        }
        if (d <= 100.0d) {
            return Color.parseColor("#FFCC00");
        }
        if (d <= 150.0d) {
            return Color.parseColor("#FF9500");
        }
        if (d <= 200.0d) {
            return Color.parseColor("#FF3B30");
        }
        return d <= 300.0d ? Color.parseColor("#AF52DE") : Color.parseColor("#A2845E");
    }

    public static String dressIndex(double d) {
        if (d >= 33.0d) {
            return "酷热 · 短衫短裤";
        }
        if (d >= 28.0d) {
            return "炎热 · 短袖清凉装";
        }
        if (d >= 23.0d) {
            return "热 · 短袖单裤";
        }
        if (d >= 18.0d) {
            return "舒适 · 薄长袖";
        }
        if (d >= 12.0d) {
            return "凉 · 薄外套";
        }
        if (d >= 5.0d) {
            return "冷 · 毛衣厚外套";
        }
        return d >= -5.0d ? "寒冷 · 羽绒服" : "严寒 · 加厚防寒";
    }

    public static String uvIndex(double d) {
        if (d < 3.0d) {
            return "最弱 · 无需防护";
        }
        if (d < 6.0d) {
            return "弱 · 建议防晒";
        }
        if (d < 8.0d) {
            return "中等 · 涂防晒霜";
        }
        return d < 11.0d ? "强 · 避免暴晒" : "很强 · 尽量减少外出";
    }

    public static String carWashIndex(int i, int i2) {
        int iType = WCode.type(i2);
        if (iType == 5 || iType == 6 || iType == 7 || i > 60) {
            return "不宜 · 有降水";
        }
        return i > 30 ? "较不宜 · 可能降水" : "适宜 · 天气良好";
    }

    public static String sportIndex(int i, double d, double d2) {
        int iType = WCode.type(i);
        if (iType == 7) {
            return "不宜 · 有雷暴";
        }
        if (iType == 5 || iType == 6) {
            return "室内 · 有降水";
        }
        if (d > 150.0d) {
            return "不宜 · 空气差";
        }
        if (d2 > 35.0d) {
            return "不宜 · 高温";
        }
        return d2 < -10.0d ? "不宜 · 严寒" : "适宜 · 户外运动";
    }

    public static String coldIndex(double d, double d2) {
        double d3 = d - d2;
        if (d2 < 0.0d && d3 > 10.0d) {
            return "易发 · 昼夜温差大";
        }
        if (d3 > 12.0d) {
            return "较易发 · 注意添衣";
        }
        return d < 5.0d ? "易发 · 注意保暖" : "少发 · 气温平稳";
    }

    public static String comfortIndex(double d, int i) {
        if (d >= 28.0d && i > 70) {
            return "闷热 · 注意防暑";
        }
        if (d >= 24.0d && d <= 27.0d && i >= 40 && i <= 70) {
            return "舒适 · 体感宜人";
        }
        if (d >= 18.0d && d < 24.0d) {
            return "较舒适 · 微风送爽";
        }
        if (d < 10.0d) {
            // 原先的界是 5，5 到 18 度整段落进兜底的「较舒适」，6 度也报较舒适
            return "偏冷 · 注意保暖";
        }
        if (d >= 28.0d) {
            // 28 度以上、湿度不足以判闷热的，同样不该回到「较舒适」：
            // 原先的分界是 32，28 到 32 度这一段全部落在兜底的「较舒适」
            return "炎热 · 多补水";
        }
        return "较舒适";
    }
}
