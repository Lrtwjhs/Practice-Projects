/*
 * Author: 一苇杭之 · Copyright ©2026 Lrtwjhs
 */

import com.lumina.weather.util.Units;
import com.lumina.weather.util.WCode;

public class UnitsTest {
    static int fail = 0;

    static void check(boolean ok, String msg) {
        if (!ok) { System.out.println("  FAIL " + msg); fail++; }
    }

    /* ---- 1. 删城市后的 currentIndex ---- */
    static int oldIdx(int size, int cur, int del) {
        int n = size - 1;
        if (cur >= n) cur = 0;
        if (del < cur) cur--;
        return cur;
    }
    static int newIdx(int size, int cur, int del) {
        int n = size - 1;
        if (del < cur) cur--;
        if (cur < 0 || cur >= n) cur = 0;
        return cur;
    }

    static void testIndex() {
        System.out.println("[1] 删城市 currentIndex");
        int badOld = 0, badNew = 0, cases = 0;
        for (int size = 2; size <= 6; size++)
            for (int cur = 0; cur < size; cur++)
                for (int del = 0; del < size; del++) {
                    cases++;
                    String[] c = new String[size];
                    for (int k = 0; k < size; k++) c[k] = "C" + k;
                    boolean keep = !c[cur].equals(c[del]);
                    String[] after = new String[size - 1];
                    int w = 0;
                    for (int k = 0; k < size; k++) if (k != del) after[w++] = c[k];
                    if (keep && !after[oldIdx(size, cur, del)].equals(c[cur])) badOld++;
                    if (keep && !after[newIdx(size, cur, del)].equals(c[cur])) badNew++;
                    int ni = newIdx(size, cur, del);
                    check(ni >= 0 && ni < after.length, "越界 size=" + size + " cur=" + cur + " del=" + del);
                }
        System.out.println("  " + cases + " 例：修复前错 " + badOld + "，修复后错 " + badNew);
        check(badNew == 0, "修复后仍有错");
        check(badOld > 0, "未覆盖到旧缺陷");
    }

    /* ---- 2. 舒适度 ---- */
    static int rank(String s) {
        if (s.startsWith("舒适")) return 0;
        if (s.startsWith("较舒适")) return 1;
        return 2;
    }

    static void testComfort() {
        System.out.println("[2] comfortIndex");
        for (int t = -10; t <= 45; t++) {
            String s = Units.comfortIndex(t, 60);
            if (t <= 9) check(s.startsWith("偏冷"), t + " 应偏冷，实际 " + s);
            if (t >= 10 && t <= 17) check(s.equals("较舒适"), t + " 实际 " + s);
            if (t >= 18 && t <= 23) check(s.startsWith("较舒适 · 微风送爽"), t + " 实际 " + s);
            if (t >= 24 && t <= 27) check(s.startsWith("舒适 · 体感宜人"), t + " 实际 " + s);
            if (t >= 28) check(s.startsWith("炎热"), t + " 实际 " + s);
            // 湿度升高不能变好
            check(rank(Units.comfortIndex(t, 95)) >= rank(Units.comfortIndex(t, 40)),
                    t + " 湿度 95% 比 40% 更舒适了");
        }
        // 裸「较舒适」只允许出现在 10-27 段：24-27 湿度偏离 40-70 时退回这一档属正常降级，
        // 但 <=9 必须是偏冷、>=28 必须是炎热/闷热，不能落回较舒适
        for (int t = -10; t <= 45; t++)
            for (int h = 0; h <= 100; h += 10)
                if (Units.comfortIndex(t, h).equals("较舒适"))
                    check(t >= 10 && t <= 27, t + "°/" + h + "% 出现裸较舒适");
        for (int t : new int[]{0, 9, 10, 17, 18, 23, 24, 27, 28, 32, 35, 40}) {
            System.out.println("  " + t + "° 30%:" + Units.comfortIndex(t, 30)
                    + "  60%:" + Units.comfortIndex(t, 60)
                    + "  95%:" + Units.comfortIndex(t, 95));
        }
    }

    /* ---- 3. 天气码映射 ---- */
    static void testWCode() {
        System.out.println("[3] WCode 映射");
        int[] known = {0, 1, 2, 3, 45, 48, 51, 53, 55, 56, 57, 61, 63, 65, 66, 67,
                71, 73, 75, 77, 80, 81, 82, 85, 86, 95, 96, 99};
        for (int c : known) {
            check(!"未知".equals(WCode.text(c)), "码 " + c + " 文案未定义");
            int t = WCode.type(c);
            check(t >= 0 && t <= 7, "码 " + c + " type 越界 " + t);
        }
        // 每一类都要有至少一个码能映射到
        boolean[] hit = new boolean[8];
        for (int c : known) hit[WCode.type(c)] = true;
        for (int i = 0; i < 8; i++) check(hit[i], "type " + i + " 没有任何天气码映射到");
        System.out.println("  28 个已知码全部有文案与图标，8 个型别全被覆盖");
    }

    /* ---- 4. 风向/风力不越界 ---- */
    static void testWind() {
        System.out.println("[4] 风向与风力");
        for (int d = -720; d <= 720; d += 1) {
            try {
                String s = Units.windDir(d);
                check(s != null && s.endsWith("风"), "风向 " + d + " -> " + s);
            } catch (Exception e) {
                check(false, "风向 " + d + " 抛 " + e);
            }
        }
        for (double w = 0; w <= 200; w += 0.5d) {
            String s = Units.windLevel(w);
            check(s.endsWith("级"), "风力 " + w + " -> " + s);
        }
        System.out.println("  风向 -720~720 全段、风力 0~200 全段均未越界");
    }

    /* ---- 5. 其他指数非空 ---- */
    static void testOthers() {
        System.out.println("[5] 其他指数");
        for (int t = -30; t <= 50; t++) {
            check(!Units.dressIndex(t).isEmpty(), "dress " + t);
        }
        for (double uv = 0; uv <= 15; uv += 0.5d) check(!Units.uvIndex(uv).isEmpty(), "uv " + uv);
        for (int code : new int[]{0, 1, 2, 3, 45, 51, 61, 71, 80, 95})
            for (int pp : new int[]{0, 50, 100}) {
                check(!Units.carWashIndex(pp, code).isEmpty(), "carWash " + code + "/" + pp);
                check(!Units.sportIndex(code, 50, 20).isEmpty(), "sport " + code);
            }
        for (int tmax = -10; tmax <= 40; tmax += 5)
            for (int tmin = -20; tmin <= tmax; tmin += 5)
                check(!Units.coldIndex(tmax, tmin).isEmpty(), "cold " + tmax + "/" + tmin);
        System.out.println("  穿衣/紫外线/洗车/运动/感冒 全区间无空串");
    }

    public static void main(String[] a) {
        testIndex();
        testComfort();
        testWCode();
        testWind();
        testOthers();
        System.out.println(fail == 0 ? "ALL PASS" : ("FAILED " + fail));
    }
}
