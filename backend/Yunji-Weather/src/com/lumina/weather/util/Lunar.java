/*
 * Author: 一苇杭之 · Copyright ©2026 Lrtwjhs
 */

package com.lumina.weather.util;

import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/* JADX INFO: loaded from: C:\Users\Admin\AppData\Local\Temp\yunjia_apk\classes.dex */
public final class Lunar {
    private static final int BASE_YEAR = 1900;
    private static final int[] INFO = {19416, 19168, 42352, 21717, 53856, 55632, 91476, 22176, 39632, 21970, 19168, 42422, 42192, 53840, 119381, 46400, 54944, 44450, 38320, 84343, 18800, 42160, 46261, 27216, 27968, 109396, 11104, 38256, 21234, 18800, 25958, 54432, 59984, 28309, 23248, 11104, 100067, 37600, 116951, 51536, 54432, 120998, 46416, 22176, 107956, 9680, 37584, 53938, 43344, 46423, 27808, 46416, 86869, 19872, 42448, 83315, 21168, 43432, 59728, 27296, 44710, 43856, 19296, 43748, 42352, 21088, 62051, 55632, 23383, 22176, 38608, 19925, 19152, 42192, 54484, 53840, 54616, 46400, 46496, 103846, 38320, 18864, 43380, 42160, 45690, 27216, 27968, 44870, 43872, 38256, 19189, 18800, 25776, 29859, 59984, 27480, 23232, 43872, 38613, 37600, 51552, 55636, 54432, 55888, 30034, 22176, 43959, 9680, 37584, 51893, 43344, 46240, 47780, 44368, 21977, 19360, 42416, 86390, 21168, 43312, 31060, 27296, 44368, 23378, 19296, 42726, 42208, 53856, 60005, 54576, 23200, 30371, 38608, 19195, 19152, 42192, 118966, 53840, 54560, 56645, 46496, 22224, 21938, 18864, 42359, 42160, 43600, 111189, 27936, 44448, 84835, 37744, 18936, 18800, 25776, 92326, 59984, 27296, 108228, 43744, 37600, 53987, 51552, 54615, 54432, 55888, 23893, 22176, 42704, 21972, 21200, 43448, 43344, 46240, 46758, 44368, 21920, 43940, 42416, 21168, 45683, 26928, 29495, 27296, 44368, 84821, 19296, 42352, 21732, 53600, 59752, 54560, 55968, 92838, 22224, 19168, 43476, 41680, 53584, 62034};
    private static final String[] MONTH_NAMES = {"正月", "二月", "三月", "四月", "五月", "六月", "七月", "八月", "九月", "十月", "冬月", "腊月"};
    private static final String[] DAY_NAMES = {"初一", "初二", "初三", "初四", "初五", "初六", "初七", "初八", "初九", "初十", "十一", "十二", "十三", "十四", "十五", "十六", "十七", "十八", "十九", "二十", "廿一", "廿二", "廿三", "廿四", "廿五", "廿六", "廿七", "廿八", "廿九", "三十"};

    private Lunar() {
    }

    public static String text(Date date) {
        Calendar calendar = Calendar.getInstance();
        calendar.setTime(date);
        return text(calendar.get(1), calendar.get(2) + 1, calendar.get(5));
    }

    public static String text(int i, int i2, int i3) {
        int i4;
        boolean z = false;
        int i5 = 1;
        long jDayOffset = dayOffset(i, i2, i3);
        if (jDayOffset < 0) {
            // 1900-01-31 之前：表外。返回占位而不是空串——日期行是「… 星期三 · 农历X」，
            // 空串会让末尾悬着一个「 · 」
            return "农历--";
        }
        int i6 = 0;
        while (i6 < INFO.length) {
            int iYearDays = yearDays(INFO[i6]);
            if (jDayOffset < iYearDays) {
                break;
            }
            jDayOffset -= (long) iYearDays;
            i6++;
        }
        if (i6 >= INFO.length) {
            return "农历--";
        }
        int i7 = INFO[i6];
        int i8 = i7 % 16;
        int i9 = 1;
        while (true) {
            if (i9 > 12) {
                i4 = 1;
                break;
            }
            int i10 = ((i7 >> (16 - i9)) & 1) + 29;
            if (jDayOffset < i10) {
                i5 = ((int) jDayOffset) + 1;
                i4 = i9;
                break;
            }
            jDayOffset -= (long) i10;
            if (i8 == i9) {
                int i11 = ((i7 >> 16) & 1) + 29;
                if (jDayOffset < i11) {
                    z = true;
                    i5 = ((int) jDayOffset) + 1;
                    i4 = i9;
                    break;
                }
                jDayOffset -= (long) i11;
            }
            i9++;
        }
        StringBuilder sb = new StringBuilder("农历");
        if (z) {
            sb.append((char) 38384);
        }
        sb.append(MONTH_NAMES[i4 - 1]).append(DAY_NAMES[i5 - 1]);
        return sb.toString();
    }

    private static int yearDays(int i) {
        boolean z = i % 16 != 0;
        int i2 = z ? 377 : 348;
        int i3 = i >> 4;
        int i4 = z ? 13 : 12;
        int i5 = i2;
        int i6 = i3;
        for (int i7 = 0; i7 < i4; i7++) {
            if ((i6 & 1) == 1) {
                i5++;
            }
            i6 >>= 1;
        }
        return i5;
    }

    private static long dayOffset(int i, int i2, int i3) {
        return (utc(i, i2, i3) - utc(BASE_YEAR, 1, 31)) / 86400000;
    }

    private static long utc(int i, int i2, int i3) {
        Calendar calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US);
        calendar.clear();
        calendar.set(i, i2 - 1, i3);
        return calendar.getTimeInMillis();
    }
}
