/*
 * Author: 一苇杭之 · Copyright ©2026 Lrtwjhs
 */

package com.lumina.weather.util;

/* JADX INFO: loaded from: C:\Users\Admin\AppData\Local\Temp\yunjia_apk\classes.dex */
public class WCode {
    public static final int CLEAR = 0;
    public static final int CLOUDY = 2;
    public static final int DRIZZLE = 4;
    public static final int FOG = 3;
    public static final int PARTLY = 1;
    public static final int RAIN = 5;
    public static final int SNOW = 6;
    public static final int THUNDER = 7;

    public static int type(int i) {
        switch (i) {
            case CLEAR /* 0 */:
                return 0;
            case PARTLY /* 1 */:
            case CLOUDY /* 2 */:
                return 1;
            case FOG /* 3 */:
                return 2;
            case 45:
            case 48:
                return 3;
            case 51:
            case 53:
            case 55:
            case 56:
            case 57:
                return 4;
            case 61:
            case 63:
            case 65:
            case 66:
            case 67:
            case 80:
            case 81:
            case 82:
                return 5;
            case 71:
            case 73:
            case 75:
            case 77:
            case 85:
            case 86:
                return 6;
            case 95:
            case 96:
            case 99:
                return 7;
            default:
                return 2;
        }
    }

    public static String text(int i) {
        switch (i) {
            case CLEAR /* 0 */:
                return "晴";
            case PARTLY /* 1 */:
                return "晴间多云";
            case CLOUDY /* 2 */:
                return "多云";
            case FOG /* 3 */:
                return "阴";
            case 45:
                return "雾";
            case 48:
                return "冻雾";
            case 51:
                return "小毛毛雨";
            case 53:
                return "毛毛雨";
            case 55:
                return "浓毛毛雨";
            case 56:
            case 57:
                return "冻毛毛雨";
            case 61:
                return "小雨";
            case 63:
                return "中雨";
            case 65:
                return "大雨";
            case 66:
            case 67:
                return "冻雨";
            case 71:
                return "小雪";
            case 73:
                return "中雪";
            case 75:
                return "大雪";
            case 77:
                return "雪粒";
            case 80:
                return "阵雨";
            case 81:
                return "强阵雨";
            case 82:
                return "暴雨";
            case 85:
                return "阵雪";
            case 86:
                return "强阵雪";
            case 95:
                return "雷暴";
            case 96:
            case 99:
                return "雷暴伴冰雹";
            default:
                return "未知";
        }
    }
}
