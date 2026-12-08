/*
 * Author: 一苇杭之 · Copyright ©2026 Lrtwjhs
 */

import android.content.Context;
import com.lumina.weather.api.WeatherApi;
import com.lumina.weather.model.Models;
import com.lumina.weather.store.Prefs;
import com.lumina.weather.ui.SkyView;
import com.lumina.weather.util.Lunar;
import com.lumina.weather.util.Units;
import com.lumina.weather.util.WCode;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Random;
import java.util.Set;

/**
 * 100 个单元测试，覆盖云霁天气里所有能在 JVM 上跑到的逻辑层：
 * 天气码映射 / 单位与生活指数 / 农历 / 城市模型 / JSON 往返 / Prefs 城市规则 /
 * 顶栏配色 / 地名清洗。
 *
 * 与既有测试的区别：这里的断言打在**产品真实实现**上，不是照抄出来的模型。
 * Prefs / Models / WeatherApi 以前测不到，是因为 android.jar 里的 Color 与 org.json 全是
 * Stub!（一调用就抛），本目录 tests/shim 提供了可用的最小替身，于是这些类可以真的跑起来。
 *
 * 断言写的是「按产品语义应该是什么」，不是「现在是什么」——所以失败项就是待确认的缺陷。
 */
public class Unit100Test {

    static int seq = 0;
    static int fail = 0;
    static int warn = 0;
    static final List<String> FAILS = new ArrayList<>();
    static final List<String> WARNS = new ArrayList<>();

    /* ================= 断言工具 ================= */

    static void check(String desc, boolean ok) {
        seq++;
        if (!ok) {
            fail++;
            FAILS.add(String.format("T%03d %s", seq, desc));
            System.out.println(String.format("  [FAIL] T%03d %s", seq, desc));
        }
    }

    /**
     * 健壮性提示：不影响正常数据下的表现，只在异常输入（NaN / 边界的整数值）时偏离预期。
     * 单独计数，避免与「正常路径上的确定性缺陷」混在一起。
     */
    static void warn(String desc, boolean ok) {
        seq++;
        if (!ok) {
            warn++;
            WARNS.add(String.format("T%03d %s", seq, desc));
            System.out.println(String.format("  [WARN] T%03d %s", seq, desc));
        }
    }

    static void eq(String desc, Object want, Object got) {
        boolean ok = Objects.equals(want, got);
        check(desc + (ok ? "" : "  → 期望[" + want + "] 实际[" + got + "]"), ok);
    }

    static void eqD(String desc, double want, double got, double eps) {
        boolean ok = Math.abs(want - got) <= eps;
        check(desc + (ok ? "" : "  → 期望[" + want + "] 实际[" + got + "]"), ok);
    }

    static void section(String name) {
        System.out.println("\n== " + name + " ==");
    }

    /* ================= 反射工具（测 WeatherApi 的私有纯函数） ================= */

    static Object callStatic(Class<?> cls, String name, Class<?>[] types, Object... args) throws Exception {
        Method m = cls.getDeclaredMethod(name, types);
        m.setAccessible(true);
        try {
            return m.invoke(null, args);
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            if (cause instanceof Exception) {
                throw (Exception) cause;
            }
            throw e;
        }
    }

    /* ================= 夹具 ================= */

    static Models.City city(String name, String admin, String country, double lat, double lon, boolean located) {
        Models.City c = new Models.City();
        c.name = name;
        c.admin = admin;
        c.country = country;
        c.lat = lat;
        c.lon = lon;
        c.located = located;
        return c;
    }

    /** 每次拿一个干净存储：既清内存 SP，又清 Prefs 单例 */
    static Prefs freshPrefs() throws Exception {
        android.content.Context.wipe();
        Field f = Prefs.class.getDeclaredField("inst");
        f.setAccessible(true);
        f.set(null, null);
        return Prefs.get(new Context());
    }

    /* ==================================================================== */
    /* G1 天气码映射：WCode                                                 */
    /* ==================================================================== */
    static void g1() {
        section("G1 天气码映射 WCode");
        int[] known = {0, 1, 2, 3, 45, 48, 51, 53, 55, 56, 57, 61, 63, 65, 66, 67,
                71, 73, 75, 77, 80, 81, 82, 85, 86, 95, 96, 99};

        boolean allText = true;
        boolean allType = true;
        for (int c : known) {
            if ("未知".equals(WCode.text(c))) {
                allText = false;
                System.out.println("    码 " + c + " 没有中文文案");
            }
            int t = WCode.type(c);
            if (t < 0 || t > 7) {
                allType = false;
                System.out.println("    码 " + c + " type=" + t + " 越界");
            }
        }
        check("28 个已知天气码都有中文文案", allText);
        check("28 个已知天气码的 type 都落在 0..7", allType);

        boolean[] hit = new boolean[8];
        for (int c : known) hit[WCode.type(c)] = true;
        boolean allCovered = true;
        for (int i = 0; i < 8; i++) {
            if (!hit[i]) {
                allCovered = false;
                System.out.println("    类型 " + i + " 没有任何天气码映射到（图标永远用不上）");
            }
        }
        check("8 个天气类型（晴/晴间多云/多云/雾/毛毛雨/雨/雪/雷）全被覆盖", allCovered);

        // 逐段核对语义：WMO 码 → 类型
        eq("晴 0 → 类型 0", 0, WCode.type(0));
        eq("晴间多云 1 → 类型 1", 1, WCode.type(1));
        eq("多云 2 → 类型 1", 1, WCode.type(2));
        eq("阴 3 → 类型 2", 2, WCode.type(3));
        eq("雾 45 → 类型 3", 3, WCode.type(45));
        eq("冻雾 48 → 类型 3", 3, WCode.type(48));
        eq("毛毛雨 51 → 类型 4", 4, WCode.type(51));
        eq("冻毛毛雨 56 → 类型 4", 4, WCode.type(56));
        eq("小雨 61 → 类型 5", 5, WCode.type(61));
        eq("阵雨 80 → 类型 5", 5, WCode.type(80));
        eq("暴雨 82 → 类型 5", 5, WCode.type(82));
        eq("小雪 71 → 类型 6", 6, WCode.type(71));
        eq("强阵雪 86 → 类型 6", 6, WCode.type(86));
        eq("雷暴 95 → 类型 7", 7, WCode.type(95));
        eq("雷暴伴冰雹 99 → 类型 7", 7, WCode.type(99));

        eq("天气码 0 文案", "晴", WCode.text(0));
        eq("天气码 3 文案", "阴", WCode.text(3));
        eq("天气码 82 文案", "暴雨", WCode.text(82));
        eq("天气码 99 文案", "雷暴伴冰雹", WCode.text(99));

        // 未知码：不能崩，且文案要如实说未知（图标类型只能兜底）
        eq("未知码 999 文案为「未知」", "未知", WCode.text(999));
        check("未知码 999 的 type 仍在 0..7 内（图标不越界）", WCode.type(999) >= 0 && WCode.type(999) <= 7);
        eq("负数码 -1 文案为「未知」", "未知", WCode.text(-1));
        check("极值码 Integer.MAX_VALUE 不崩", WCode.type(Integer.MAX_VALUE) >= 0);
    }

    /* ==================================================================== */
    /* G2 风向与风力                                                         */
    /* ==================================================================== */
    static void g2() {
        section("G2 风向与风力");
        // 8 个方位的代表值与分界
        eq("0° 北风", "北风", Units.windDir(0));
        eq("22° 仍是北风（分界 22）", "北风", Units.windDir(22));
        eq("23° 进东北风", "东北风", Units.windDir(23));
        eq("45° 东北风", "东北风", Units.windDir(45));
        eq("90° 东风", "东风", Units.windDir(90));
        eq("135° 东南风", "东南风", Units.windDir(135));
        eq("180° 南风", "南风", Units.windDir(180));
        eq("225° 西南风", "西南风", Units.windDir(225));
        eq("270° 西风", "西风", Units.windDir(270));
        eq("315° 西北风", "西北风", Units.windDir(315));
        eq("359° 回到北风", "北风", Units.windDir(359));
        eq("360° 归零为北风", "北风", Units.windDir(360));
        eq("-90° 等价 270° 西风", "西风", Units.windDir(-90));
        eq("-1° 等价 359° 北风", "北风", Units.windDir(-1));

        // 全段不得抛异常、不得出 8 方位之外
        Set<String> dirs = new LinkedHashSet<>();
        boolean noThrow = true;
        for (int d = -720; d <= 720; d++) {
            try {
                String s = Units.windDir(d);
                dirs.add(s);
                if (s == null || !s.endsWith("风")) noThrow = false;
            } catch (Exception e) {
                noThrow = false;
            }
        }
        check("风向 -720°~720° 全 1441 个取值不抛异常、结果都以「风」结尾", noThrow);
        eq("全段只出现 8 种风向", 8, dirs.size());

        // 风力：BEAUFORT 表是 km/h 上界（接口用 wind_speed_unit=kmh，两边必须同一套单位）
        eq("0 km/h → 0级", "0级", Units.windLevel(0));
        eq("1 km/h → 1级", "1级", Units.windLevel(1));
        eq("5 km/h → 1级", "1级", Units.windLevel(5));
        eq("6 km/h → 2级", "2级", Units.windLevel(6));
        eq("117 km/h → 11级", "11级", Units.windLevel(117));
        eq("118 km/h → 12级（封顶）", "12级", Units.windLevel(118));
        eq("300 km/h 仍封顶 12级", "12级", Units.windLevel(300));
        eq("负风速不外溢为负级", "0级", Units.windLevel(-5));
        check("风力 0~300 全段结果都形如「n级」", allWindLevelsFormatted());

        // 逐级边界：BEAUFORT 存的是「每一级的起始风速」，用 >= 计数本身是对的，
        // 关键是每个下界必须正好落在该级、下界之下 0.1 必须还在上一级
        double[] lower = {1, 6, 12, 20, 29, 39, 50, 62, 75, 89, 103, 118};
        boolean boundaryOk = true;
        for (int k = 0; k < lower.length; k++) {
            String at = Units.windLevel(lower[k]);
            String below = Units.windLevel(lower[k] - 0.1d);
            if (!at.equals((k + 1) + "级") || !below.equals(k + "级")) {
                boundaryOk = false;
                System.out.println("   [boundary] " + lower[k] + " -> " + at + " / -0.1 -> " + below);
            }
        }
        check("12 个蒲福下界点均与级数一一对应", boundaryOk);
    }

    static boolean allWindLevelsFormatted() {
        for (double w = 0; w <= 300; w += 0.5d) {
            String s = Units.windLevel(w);
            if (s == null || !s.matches("\\d+级")) return false;
            int lv = Integer.parseInt(s.substring(0, s.length() - 1));
            if (lv < 0 || lv > 12) return false;
        }
        return true;
    }

    /* ==================================================================== */
    /* G3 空气质量                                                           */
    /* ==================================================================== */
    static void g3() {
        section("G3 空气质量文案与配色");
        eq("AQI -1（不可用）文案", "--", Units.aqiText(-1));
        eq("AQI 0 优", "优", Units.aqiText(0));
        eq("AQI 50 优（上界含）", "优", Units.aqiText(50));
        eq("AQI 51 良", "良", Units.aqiText(51));
        eq("AQI 100 良（上界含）", "良", Units.aqiText(100));
        eq("AQI 101 轻度污染", "轻度污染", Units.aqiText(101));
        eq("AQI 150 轻度污染", "轻度污染", Units.aqiText(150));
        eq("AQI 151 中度污染", "中度污染", Units.aqiText(151));
        eq("AQI 200 中度污染", "中度污染", Units.aqiText(200));
        eq("AQI 201 重度污染", "重度污染", Units.aqiText(201));
        eq("AQI 300 重度污染", "重度污染", Units.aqiText(300));
        eq("AQI 301 严重污染", "严重污染", Units.aqiText(301));

        // 文案分档与配色分档必须一一对应：同一个 AQI 不能出现「优」配橙色
        int[][] pairs = {{0, 30}, {1, 50}, {2, 100}, {3, 150}, {4, 200}, {5, 300}, {6, 500}};
        boolean consistent = true;
        for (int[] p : pairs) {
            int bucketText = bucketOfText(Units.aqiText(p[1]));
            int bucketColor = bucketOfColor(Units.aqiColor(p[1]));
            if (bucketText != bucketColor) {
                consistent = false;
                System.out.println("    AQI " + p[1] + " 文案档 " + bucketText + " 与配色档 " + bucketColor + " 不一致");
            }
        }
        check("AQI 文案分档与配色分档逐档一致（优=绿、良=黄…）", consistent);

        // 负值（不可用）必须是中性灰，不能落进「严重污染」的褐色
        boolean gray = Units.aqiColor(-1) == 0xFF9E9E9E;
        check("AQI 不可用时配色为中性灰 #9E9E9E", gray);

        // NaN 是解析失败时的常见值：文案应不可用，不该报「严重污染」吓人
        warn("AQI NaN 文案应为不可用 --（现在落进最重的「严重污染」）",
                "--".equals(Units.aqiText(Double.NaN)));
        warn("AQI NaN 配色应为中性灰（现在落进最重的褐色）",
                Units.aqiColor(Double.NaN) == 0xFF9E9E9E);
    }

    static int bucketOfText(String s) {
        if ("优".equals(s)) return 0;
        if ("良".equals(s)) return 1;
        if ("轻度污染".equals(s)) return 2;
        if ("中度污染".equals(s)) return 3;
        if ("重度污染".equals(s)) return 4;
        if ("严重污染".equals(s)) return 5;
        return 6;
    }

    static int bucketOfColor(int c) {
        if (c == 0xFF34C759) return 0;
        if (c == 0xFFFFCC00) return 1;
        if (c == 0xFFFF9500) return 2;
        if (c == 0xFFFF3B30) return 3;
        if (c == 0xFFAF52DE) return 4;
        if (c == 0xFFA2845E) return 5;
        return 6;
    }

    /* ==================================================================== */
    /* G4 生活指数                                                           */
    /* ==================================================================== */
    static void g4() {
        section("G4 生活指数");
        eq("穿衣 33° 酷热", "酷热 · 短衫短裤", Units.dressIndex(33));
        eq("穿衣 32.9° 炎热", "炎热 · 短袖清凉装", Units.dressIndex(32.9));
        eq("穿衣 28° 炎热", "炎热 · 短袖清凉装", Units.dressIndex(28));
        eq("穿衣 27.9° 热", "热 · 短袖单裤", Units.dressIndex(27.9));
        eq("穿衣 18° 舒适薄长袖", "舒适 · 薄长袖", Units.dressIndex(18));
        eq("穿衣 12° 凉薄外套", "凉 · 薄外套", Units.dressIndex(12));
        eq("穿衣 5° 冷毛衣厚外套", "冷 · 毛衣厚外套", Units.dressIndex(5));
        eq("穿衣 4.9° 寒冷羽绒服", "寒冷 · 羽绒服", Units.dressIndex(4.9));
        eq("穿衣 -5° 仍为寒冷", "寒冷 · 羽绒服", Units.dressIndex(-5));
        eq("穿衣 -5.1° 严寒", "严寒 · 加厚防寒", Units.dressIndex(-5.1));

        eq("紫外线 2.9 最弱", "最弱 · 无需防护", Units.uvIndex(2.9));
        eq("紫外线 3 弱", "弱 · 建议防晒", Units.uvIndex(3));
        eq("紫外线 6 中等", "中等 · 涂防晒霜", Units.uvIndex(6));
        eq("紫外线 8 强", "强 · 避免暴晒", Units.uvIndex(8));
        eq("紫外线 11 很强", "很强 · 尽量减少外出", Units.uvIndex(11));

        eq("洗车：降水概率 10% 晴天适宜", "适宜 · 天气良好", Units.carWashIndex(10, 0));
        eq("洗车：降水概率 31% 较不宜", "较不宜 · 可能降水", Units.carWashIndex(31, 0));
        eq("洗车：降水概率 61% 不宜", "不宜 · 有降水", Units.carWashIndex(61, 0));
        eq("洗车：晴天但概率 80% 仍不宜", "不宜 · 有降水", Units.carWashIndex(80, 0));
        eq("洗车：小雪（码 71）不宜", "不宜 · 有降水", Units.carWashIndex(5, 71));
        eq("洗车：雷暴（码 95）不宜", "不宜 · 有降水", Units.carWashIndex(5, 95));

        eq("运动：雷暴不宜", "不宜 · 有雷暴", Units.sportIndex(95, 30, 20));
        eq("运动：小雨转室内", "室内 · 有降水", Units.sportIndex(61, 30, 20));
        eq("运动：雪天室内", "室内 · 有降水", Units.sportIndex(71, 30, 20));
        eq("运动：AQI 151 空气差不外运动", "不宜 · 空气差", Units.sportIndex(0, 151, 20));
        eq("运动：35.1° 高温不宜", "不宜 · 高温", Units.sportIndex(0, 30, 35.1));
        eq("运动：-10.1° 严寒不宜", "不宜 · 严寒", Units.sportIndex(0, 30, -10.1));
        eq("运动：晴 20° AQI 30 适宜", "适宜 · 户外运动", Units.sportIndex(0, 30, 20));
        eq("运动：AQI 不可用(-1) 不误判空气差", "适宜 · 户外运动", Units.sportIndex(0, -1, 20));

        eq("感冒：昼夜温差大且低温", "易发 · 昼夜温差大", Units.coldIndex(12, -2));
        eq("感冒：温差 13 度（低温不满足）", "较易发 · 注意添衣", Units.coldIndex(15, 2));
        eq("感冒：最高温 4.9 易发", "易发 · 注意保暖", Units.coldIndex(4.9, 0));
        eq("感冒：平稳天气少发", "少发 · 气温平稳", Units.coldIndex(22, 18));

        eq("舒适：28° 湿度 80% 闷热", "闷热 · 注意防暑", Units.comfortIndex(28, 80));
        eq("舒适：26° 湿度 60% 舒适", "舒适 · 体感宜人", Units.comfortIndex(26, 60));
        eq("舒适：20° 较舒适微风", "较舒适 · 微风送爽", Units.comfortIndex(20, 60));
        eq("舒适：9° 偏冷", "偏冷 · 注意保暖", Units.comfortIndex(9, 60));
        eq("舒适：30° 湿度 50% 炎热", "炎热 · 多补水", Units.comfortIndex(30, 50));
        eq("舒适：27.5° 不应落进无修饰的「较舒适」", false, Units.comfortIndex(27.5, 60).equals("较舒适"));
        eq("舒适：15° 属于 10~17 档，可以是「较舒适」", true, Units.comfortIndex(15, 60).equals("较舒适"));

        // 湿度升高不能让体感变好（单调性）
        boolean monotonic = true;
        for (int t = 10; t <= 40; t++) {
            if (comfortRank(Units.comfortIndex(t, 95)) < comfortRank(Units.comfortIndex(t, 40))) {
                monotonic = false;
                System.out.println("    " + t + "° 湿度 95% 反而比 40% 更舒适");
            }
        }
        check("体感按湿度单调不升（湿度大了不能更舒服）", monotonic);

        // NaN 防御：解析失败时不该给出极端档位
        warn("穿衣 NaN 不返回「严寒」极端档", !Units.dressIndex(Double.NaN).startsWith("严寒"));
        warn("紫外线 NaN 不返回「很强」极端档", !Units.uvIndex(Double.NaN).startsWith("很强"));
        warn("舒适度 NaN 不返回具体档位", !Units.comfortIndex(Double.NaN, 60).startsWith("舒适"));
    }

    static int comfortRank(String s) {
        if (s.startsWith("舒适 ·")) return 0;
        if (s.startsWith("较舒适")) return 1;
        if (s.startsWith("闷热")) return 2;
        if (s.startsWith("炎热")) return 2;
        return 3;
    }

    /* ==================================================================== */
    /* G5 农历                                                               */
    /* ==================================================================== */
    static void g5() {
        section("G5 农历换算");
        eq("2026-02-17 春节 = 正月初一", "农历正月初一", Lunar.text(2026, 2, 17));
        eq("2025-01-29 春节 = 正月初一", "农历正月初一", Lunar.text(2025, 1, 29));
        eq("2024-02-10 春节 = 正月初一", "农历正月初一", Lunar.text(2024, 2, 10));
        eq("2023-01-22 春节 = 正月初一", "农历正月初一", Lunar.text(2023, 1, 22));
        eq("1900-01-31 基准日 = 正月初一", "农历正月初一", Lunar.text(1900, 1, 31));
        eq("2025-07-25 闰六月初一（2025 闰六月）", "农历闰六月初一", Lunar.text(2025, 7, 25));
        eq("2026-10-28 为九月十九", "农历九月十九", Lunar.text(2026, 10, 28));
        eq("1899-12-31 超出表范围返回占位", "农历--", Lunar.text(1899, 12, 31));
        eq("2100-06-01 超出表范围返回占位", "农历--", Lunar.text(2100, 6, 1));

        // 表覆盖 1900~2099，边界两年必须都能算出来
        check("1900-01-31 有结果", !Lunar.text(1900, 1, 31).isEmpty());
        check("2099-12-31 有结果", !Lunar.text(2099, 12, 31).isEmpty());

        // 连续 400 天：结果必须非空、且相邻两天在「同月内递增」或「换月」
        boolean sane = true;
        String prev = null;
        java.util.Calendar cal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"), Locale.US);
        cal.clear();
        cal.set(2026, 0, 1);
        for (int i = 0; i < 400; i++) {
            String cur = Lunar.text(cal.get(1), cal.get(2) + 1, cal.get(5));
            if (cur.isEmpty()) {
                sane = false;
                break;
            }
            if (prev != null && prev.equals(cur)) {
                sane = false;
                System.out.println("    连续两天农历相同：" + cur);
                break;
            }
            prev = cur;
            cal.add(java.util.Calendar.DAY_OF_MONTH, 1);
        }
        check("2026 年连续 400 天每天都有结果且不重复", sane);

        check("日期越界（13 月）不抛异常", safeLunar(2026, 13, 1));
        check("日期越界（32 日）不抛异常", safeLunar(2026, 1, 32));
    }

    static boolean safeLunar(int y, int m, int d) {
        try {
            Lunar.text(y, m, d);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /* ==================================================================== */
    /* G6 城市模型                                                           */
    /* ==================================================================== */
    static void g6() {
        section("G6 城市模型 City");
        Models.City hz = city("杭州", "浙江省", "中国", 30.2741, 120.1551, false);
        eq("key 用 4 位小数拼经纬", "30.2741_120.1551", hz.key());
        eq("负数经度", "39.9042_-116.4074", city("X", "", "", 39.9042, -116.4074, false).key());
        eq("赤道原点", "0.0000_0.0000", city("X", "", "", 0, 0, false).key());
        eq("极地边界", "90.0000_180.0000", city("X", "", "", 90, 180, false).key());
        eq("key 不受名字影响", city("别名", "别省", "别国", 30.2741, 120.1551, false).key(), hz.key());
        check("1e-5 度的两个点 key 相同（约 1 米内视为同城）",
                city("A", "", "", 30.27410, 120.15510, false).key()
                        .equals(city("B", "", "", 30.27414, 120.15514, false).key()));

        // 缺经纬（老缓存）时不能算出 NaN 键，否则不同城市会撞成同一个 key
        Models.City noGeo = new Models.City();
        noGeo.name = "无坐标";
        check("缺经纬的城市 key 不含 NaN", !noGeo.key().toLowerCase(Locale.US).contains("nan"));

        // 真实场景：老缓存经 fromJson 反序列化，optDouble 无默认值会得到 NaN
        try {
            Models.City legacy = Models.City.fromJson(new org.json.JSONObject("{\"name\":\"老缓存\"}"));
            String k = legacy.key();
            check("老缓存缺经纬时 key 不含 NaN（否则所有老城会撞成同一个 key）",
                    !k.toLowerCase(Locale.US).contains("nan"));
            check("老缓存缺经纬时回落为 0 坐标",
                    "0.0000_0.0000".equals(k));
        } catch (Exception e) {
            check("老缓存反序列化不抛异常，实际：" + e, false);
        }

        eq("副标题：省 · 国家", "浙江省 · 中国", hz.subtitle());
        eq("副标题：无省只显示国家", "中国", city("杭州", "", "中国", 1, 1, false).subtitle());
        eq("副标题：省等于市名时不重复", "中国", city("杭州", "杭州", "中国", 1, 1, false).subtitle());
        eq("副标题：国家等于市名时不重复", "浙江省", city("杭州", "浙江省", "杭州", 1, 1, false).subtitle());
        eq("副标题：省与国家同名时不应重复出现", "中国", city("杭州", "中国", "中国", 1, 1, false).subtitle());
        eq("副标题：都为空时为空串", "", city("杭州", "", "", 1, 1, false).subtitle());

        // JSON 往返
        hz.detail = "";
        try {
            Models.City back = Models.City.fromJson(new org.json.JSONObject(hz.toJson().toString()));
            eq("往返：name", "杭州", back.name);
            eq("往返：admin", "浙江省", back.admin);
            eq("往返：country", "中国", back.country);
            eqD("往返：lat", 30.2741, back.lat, 1e-9);
            eqD("往返：lon", 120.1551, back.lon, 1e-9);
            eq("往返：located", false, back.located);
            eq("往返：key 不变", hz.key(), back.key());
        } catch (Exception e) {
            check("城市 JSON 往返不抛异常，实际：" + e, false);
        }

        // 缺字段的旧数据
        try {
            Models.City partial = Models.City.fromJson(new org.json.JSONObject("{\"name\":\"老数据\"}"));
            eq("旧数据缺 name 之外字段时 name 保住", "老数据", partial.name);
            eq("旧数据缺 located 默认为普通城", false, partial.located);
        } catch (Exception e) {
            check("旧数据解析不抛异常，实际：" + e, false);
        }
    }

    /* ==================================================================== */
    /* G7 天气包 JSON 往返                                                   */
    /* ==================================================================== */
    static void g7() {
        section("G7 天气包 Bundle JSON 往返");
        Models.Bundle b = new Models.Bundle();
        b.city = city("杭州", "浙江省", "中国", 30.2741, 120.1551, false);
        b.fetchTime = 1761614400000L;
        b.current.temp = 21.5;
        b.current.feelsLike = 20.1;
        b.current.humidity = 63;
        b.current.isDay = false;
        b.current.weatherCode = 61;
        b.current.windDir = 135;
        b.current.windSpeed = 12.4;
        b.current.pressure = 1008.3;
        b.current.cloudCover = 88;
        b.current.visibility = 9.7;
        b.current.time = "2026-10-28T13:00";
        Models.Hourly h = new Models.Hourly();
        h.time = "2026-10-28T13:00";
        h.temp = 21.5;
        h.code = 61;
        h.precipProb = 70;
        b.hours.add(h);
        Models.Daily d = new Models.Daily();
        d.date = "2026-10-28";
        d.code = 61;
        d.tMax = 23.0;
        d.tMin = 15.5;
        d.sunrise = "2026-10-28T06:12";
        d.sunset = "2026-10-28T17:22";
        d.uvMax = 4.2;
        d.precipProbMax = 80;
        d.windMax = 18.0;
        b.days.add(d);
        b.aqi.usAqi = 62;
        b.aqi.pm25 = 21;
        b.aqi.pm10 = 40;
        b.aqi.o3 = 55;
        b.aqi.no2 = 12;

        try {
            String json = b.toJson().toString();
            Models.Bundle r = Models.Bundle.fromJson(new org.json.JSONObject(json));
            check("往返：解析结果非 null", r != null);
            if (r != null) {
                eq("往返：城市名", "杭州", r.city.name);
                eq("往返：fetchTime", 1761614400000L, r.fetchTime);
                eqD("往返：气温", 21.5, r.current.temp, 1e-9);
                eq("往返：湿度", 63, r.current.humidity);
                eq("往返：isDay=false 不能被默认值 true 顶掉", false, r.current.isDay);
                eq("往返：天气码", 61, r.current.weatherCode);
                eq("往返：风向", 135, r.current.windDir);
                eq("往返：current.time", "2026-10-28T13:00", r.current.time);
                eq("往返：小时数", 1, r.hours.size());
                eq("往返：小时降水概率", 70, r.hours.get(0).precipProb);
                eq("往返：日数", 1, r.days.size());
                eq("往返：日降水概率上限 ppm 字段", 80, r.days.get(0).precipProbMax);
                eq("往返：日出", "2026-10-28T06:12", r.days.get(0).sunrise);
                eq("往返：日落", "2026-10-28T17:22", r.days.get(0).sunset);
                eqD("往返：AQI", 62, r.aqi.usAqi, 1e-9);
                eqD("往返：pm2.5", 21, r.aqi.pm25, 1e-9);
            }
        } catch (Exception e) {
            check("Bundle JSON 往返不抛异常，实际：" + e, false);
        }

        // 缺 city：必须交回 null 让上层重新请求，不能在解析里 NPE
        try {
            Models.Bundle noCity = Models.Bundle.fromJson(new org.json.JSONObject("{\"fetchTime\":1}"));
            eq("缺 city 字段时返回 null（让上层重新拉取）", null, noCity);
        } catch (Exception e) {
            check("缺 city 时不应抛异常，实际：" + e, false);
        }

        // 数组里混入非对象元素：应跳过而不是整包作废
        try {
            String bad = "{\"city\":{\"name\":\"杭州\",\"lat\":1,\"lon\":2},"
                    + "\"hours\":[{\"time\":\"t1\",\"temp\":1},null],"
                    + "\"days\":[]}";
            Models.Bundle r = Models.Bundle.fromJson(new org.json.JSONObject(bad));
            check("hours 数组混入 null 元素时不抛异常", r != null);
            if (r != null) eq("hours 中 null 元素被跳过，只保留有效项", 1, r.hours.size());
        } catch (Exception e) {
            check("hours 混入 null 元素时不应抛异常，实际：" + e, false);
        }

        // days 同理：一条坏数据不该让整包缓存作废
        try {
            String badDays = "{\"city\":{\"name\":\"杭州\",\"lat\":1,\"lon\":2},"
                    + "\"days\":[{\"date\":\"2026-10-28\"},123]}";
            Models.Bundle r = Models.Bundle.fromJson(new org.json.JSONObject(badDays));
            check("days 数组混入非对象元素时不抛异常", r != null);
            if (r != null) eq("days 中非法元素被跳过", 1, r.days.size());
        } catch (Exception e) {
            check("days 混入非对象元素时不应抛异常，实际：" + e, false);
        }

        // 缺 aqi 段：默认 -1（不可用），不能是 0（0 会被判成「优」）
        try {
            Models.Bundle noAqi = Models.Bundle.fromJson(new org.json.JSONObject(
                    "{\"city\":{\"name\":\"杭州\",\"lat\":1,\"lon\":2}}"));
            eq("缺 aqi 段时 usAqi 默认 -1（不可用）", -1.0, noAqi.aqi.usAqi);
            eq("缺 aqi 段时 pm2.5 默认 -1", -1.0, noAqi.aqi.pm25);
        } catch (Exception e) {
            check("缺 aqi 段不抛异常，实际：" + e, false);
        }

        // 空包：hours/days 应为空列表而不是 null
        Models.Bundle empty = new Models.Bundle();
        check("新建 Bundle 的 hours 非 null", empty.hours != null);
        check("新建 Bundle 的 days 非 null", empty.days != null);
    }

    /* ==================================================================== */
    /* G8 Prefs 城市规则                                                     */
    /* ==================================================================== */
    static void g8() {
        section("G8 Prefs 城市规则");
        try {
            Prefs p = freshPrefs();
            List<Models.City> list = p.getCities();
            eq("空存储首次读取补一个北京垫底", 1, list.size());
            eq("补的是北京", "北京", list.get(0).name);
            eq("补的北京是普通城（可删可拖）", false, list.get(0).located);

            // 删光全部：bootstrapped 已置位，不再补北京（北京只在首装空时补一次）
            p.saveCities(new ArrayList<Models.City>());
            eq("删光后不复活北京", 0, p.getCities().size());

            // 只有定位城：删光手动城后剩定位城一行，不再补北京
            p = freshPrefs();
            ArrayList<Models.City> onlyLoc = new ArrayList<>();
            onlyLoc.add(city("杭州", "浙江省", "中国", 30.27, 120.15, true));
            p.saveCities(onlyLoc);
            List<Models.City> got = p.getCities();
            eq("只有定位城时不补北京，共 1 个", 1, got.size());
            eq("定位城仍在首位", true, got.get(0).located);

            // 1 定位 + 9 普通：正好满额，不得被裁
            p = freshPrefs();
            ArrayList<Models.City> full = new ArrayList<>();
            full.add(city("杭州", "浙江省", "中国", 30.27, 120.15, true));
            for (int i = 0; i < 9; i++) full.add(city("普通" + i, "", "", 1 + i, 2 + i, false));
            p.saveCities(full);
            got = p.getCities();
            eq("1 定位 + 9 普通 共 10 个，全部保留", 10, got.size());
            eq("普通城名额占满 9", 9, Prefs.manualQuotaUsed(new ArrayList<>(got)));

            // 老版本可能存下 10 个普通城：收敛到 9，且裁掉的是最后加的
            p = freshPrefs();
            ArrayList<Models.City> over = new ArrayList<>();
            for (int i = 0; i < 10; i++) over.add(city("普通" + i, "", "", 1 + i, 2 + i, false));
            p.saveCities(over);
            got = p.getCities();
            eq("10 个普通城收敛为 9 个", 9, got.size());
            eq("收敛时保留先加的（裁掉最后一个）", "普通8", got.get(8).name);

            // 1 定位 + 10 普通（脏数据）→ 总数不能超 10，定位城也不能被裁
            p = freshPrefs();
            ArrayList<Models.City> dirty = new ArrayList<>();
            dirty.add(city("杭州", "浙江省", "中国", 30.27, 120.15, true));
            for (int i = 0; i < 10; i++) dirty.add(city("普通" + i, "", "", 1 + i, 2 + i, false));
            p.saveCities(dirty);
            got = p.getCities();
            check("脏数据（1 定位 + 10 普通）收敛后总数不超 10，实际 " + got.size(), got.size() <= 10);
            boolean locKept = false;
            for (Models.City c : got) if (c.located) locKept = true;
            check("收敛时不得把定位城裁掉", locKept);

            // 删除北京后，若还有别的普通城，不应再补北京
            p = freshPrefs();
            ArrayList<Models.City> two = new ArrayList<>();
            two.add(city("上海", "", "中国", 31.23, 121.47, false));
            two.add(city("广州", "", "中国", 23.13, 113.26, false));
            p.saveCities(two);
            got = p.getCities();
            eq("有普通城时不补北京", 2, got.size());
            eq("首个是上海", "上海", got.get(0).name);

            // 保存 → 读取往返
            p = freshPrefs();
            ArrayList<Models.City> rt = new ArrayList<>();
            rt.add(city("杭州", "浙江省", "中国", 30.2741, 120.1551, true));
            rt.add(city("上海", "上海市", "中国", 31.2304, 121.4737, false));
            p.saveCities(rt);
            got = p.getCities();
            eq("往返：数量", 2, got.size());
            eq("往返：定位标识", true, got.get(0).located);
            eqD("往返：纬度", 30.2741, got.get(0).lat, 1e-9);
            eq("往返：key 稳定", rt.get(0).key(), got.get(0).key());

            // resolveIndex 各分支
            p = freshPrefs();
            ArrayList<Models.City> three = new ArrayList<>();
            three.add(city("甲", "", "", 1, 1, false));
            three.add(city("乙", "", "", 2, 2, false));
            three.add(city("丙", "", "", 3, 3, false));
            p.saveCities(three);
            List<Models.City> l3 = p.getCities();
            p.setCurrentKey(l3.get(2).key());
            eq("resolveIndex：按 key 命中第 3 个", 2, p.resolveIndex(new ArrayList<>(l3)));
            p.setCurrentKey("99.9999_99.9999");
            p.setCurrentIndex(1);
            eq("resolveIndex：key 悬空时退回索引", 1, p.resolveIndex(new ArrayList<>(l3)));
            p.setCurrentIndex(99);
            eq("resolveIndex：索引越界收敛到最后一个", 2, p.resolveIndex(new ArrayList<>(l3)));
            p.setCurrentIndex(-5);
            eq("resolveIndex：索引为负收敛到 0", 0, p.resolveIndex(new ArrayList<>(l3)));
            eq("resolveIndex：空列表返回 0", 0, p.resolveIndex(new ArrayList<Models.City>()));

            // 天气缓存
            p = freshPrefs();
            Models.Bundle b = new Models.Bundle();
            b.city = city("杭州", "", "", 30.27, 120.15, false);
            b.current.temp = 18.5;
            b.fetchTime = 123L;
            p.saveWeatherCache(b.city.key(), b);
            Models.Bundle cached = p.loadWeatherCache(b.city.key());
            check("天气缓存写入后能读回", cached != null);
            if (cached != null) eqD("缓存气温不丢", 18.5, cached.current.temp, 1e-9);
            p.clearWeatherCache(b.city.key());
            eq("清缓存后读不到", null, p.loadWeatherCache(b.city.key()));
            eq("读不存在的缓存返回 null", null, p.loadWeatherCache("no_such_key"));
        } catch (Exception e) {
            check("Prefs 城市规则执行不抛异常，实际：" + e, false);
        }
    }

    /* ==================================================================== */
    /* G9 顶栏配色                                                           */
    /* ==================================================================== */
    static void g9() {
        section("G9 顶栏配色 bannerColor");
        // 8 类 × 昼夜都要能算出来，且都在「深色」区间（白字才看得清）
        boolean allDark = true;
        boolean allOpaque = true;
        for (int type = 0; type <= 7; type++) {
            for (boolean day : new boolean[]{true, false}) {
                int c = SkyView.bannerColor(type, day);
                if ((c >>> 24) != 0xFF) {
                    allOpaque = false;
                    System.out.println("    type=" + type + " day=" + day + " 非不透明");
                }
                if (luminance(c) > 0.22) {
                    allDark = false;
                    System.out.println(String.format("    type=%d day=%b 偏亮：%06X", type, day, c & 0xFFFFFF));
                }
            }
        }
        check("8 类天气 × 昼夜 共 16 个顶栏色都不透明", allOpaque);
        check("16 个顶栏色都够深（白字能看清）", allDark);

        // 白字对比度：WCAG AA 正文 4.5:1
        boolean contrastOk = true;
        double worst = 99;
        String worstTag = "";
        for (int type = 0; type <= 7; type++) {
            for (boolean day : new boolean[]{true, false}) {
                int c = SkyView.bannerColor(type, day);
                double ratio = contrastWhite(c);
                if (ratio < worst) {
                    worst = ratio;
                    worstTag = "type=" + type + " day=" + day;
                }
                if (ratio < 4.5) {
                    contrastOk = false;
                    System.out.println(String.format("    type=%d day=%b 对比度仅 %.2f:1", type, day, ratio));
                }
            }
        }
        check(String.format("顶栏白字对比度全部 ≥4.5:1（最低 %.2f:1 @ %s）", worst, worstTag), contrastOk);

        // 必须真的随天气变：16 个值两两不全相同，且昼夜不同色
        Set<Integer> uniq = new LinkedHashSet<>();
        for (int type = 0; type <= 7; type++) uniq.add(SkyView.bannerColor(type, true));
        eq("8 类天气给出 8 种不同的日间顶栏色", 8, uniq.size());
        check("同一类天气昼夜顶栏色不同",
                SkyView.bannerColor(0, true) != SkyView.bannerColor(0, false));

        // 越界 type 不能崩（图标类型来自 WCode，理论上 0..7，但不能靠这个假设活着）
        boolean clampOk = true;
        try {
            SkyView.bannerColor(-3, true);
            SkyView.bannerColor(99, false);
            SkyView.bannerColor(Integer.MIN_VALUE, true);
        } catch (Exception e) {
            clampOk = false;
        }
        check("type 越界（-3 / 99 / MIN_VALUE）时钳制不崩", clampOk);

        // 顶栏色必须比它出处的天空顶部色更暗，否则滚动渐显时会和天空糊成一片
        boolean darkerThanSky = true;
        for (int type = 0; type <= 7; type++) {
            int banner = SkyView.bannerColor(type, true);
            int sky = skyTop(type, true);
            if (luminance(banner) >= luminance(sky)) {
                darkerThanSky = false;
                System.out.println("    type=" + type + " 顶栏不比天空暗");
            }
        }
        check("顶栏色恒比天空顶部色暗（滚动时能分出层次）", darkerThanSky);
    }

    /** 反射读取 SkyView.THEMES，取该类型的天空顶部色 */
    static int skyTop(int type, boolean day) {
        try {
            Field f = SkyView.class.getDeclaredField("THEMES");
            f.setAccessible(true);
            int[][] themes = (int[][]) f.get(null);
            int i = Math.min(Math.max(type, 0), themes.length - 1);
            return day ? themes[i][0] : themes[i][2];
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    static double luminance(int color) {
        double r = linear(((color >> 16) & 0xFF) / 255.0);
        double g = linear(((color >> 8) & 0xFF) / 255.0);
        double b = linear((color & 0xFF) / 255.0);
        return 0.2126 * r + 0.7152 * g + 0.0722 * b;
    }

    static double linear(double channel) {
        return channel <= 0.03928 ? channel / 12.92 : Math.pow((channel + 0.055) / 1.055, 2.4);
    }

    static double contrastWhite(int color) {
        return 1.05 / (luminance(color) + 0.05);
    }

    /* ==================================================================== */
    /* G10 地名清洗                                                          */
    /* ==================================================================== */
    static void g10() {
        section("G10 地名清洗 WeatherApi");
        Class<?> api = WeatherApi.class;
        try {
            eq("裁「市」后缀：杭州市 → 杭州", "杭州",
                    callStatic(api, "trimCitySuffix", new Class<?>[]{String.class}, "杭州市"));
            eq("两字市名不裁：芒市 → 芒市", "芒市",
                    callStatic(api, "trimCitySuffix", new Class<?>[]{String.class}, "芒市"));
            eq("无后缀不动：杭州 → 杭州", "杭州",
                    callStatic(api, "trimCitySuffix", new Class<?>[]{String.class}, "杭州"));
            eq("裁「市」后缀：乌鲁木齐市 → 乌鲁木齐", "乌鲁木齐",
                    callStatic(api, "trimCitySuffix", new Class<?>[]{String.class}, "乌鲁木齐市"));

            eq("区级地名识别：西湖区", true,
                    callStatic(api, "isDistrictName", new Class<?>[]{String.class}, "西湖区"));
            eq("县级地名识别：桐庐县", true,
                    callStatic(api, "isDistrictName", new Class<?>[]{String.class}, "桐庐县"));
            eq("地级市识别：杭州市", true,
                    callStatic(api, "isDistrictName", new Class<?>[]{String.class}, "杭州市"));
            eq("街道识别：西溪街道", true,
                    callStatic(api, "isDistrictName", new Class<?>[]{String.class}, "西溪街道"));
            eq("省名不算区级：浙江省", false,
                    callStatic(api, "isDistrictName", new Class<?>[]{String.class}, "浙江省"));

            eq("城市级 feature_code：PPLC", true,
                    callStatic(api, "isCityLevel", new Class<?>[]{String.class}, "PPLC"));
            eq("城市级 feature_code：PPLA2", true,
                    callStatic(api, "isCityLevel", new Class<?>[]{String.class}, "PPLA2"));
            eq("非城市级：PPL（普通村镇）", false,
                    callStatic(api, "isCityLevel", new Class<?>[]{String.class}, "PPL"));
            eq("非城市级：PPLX（地名分区）", false,
                    callStatic(api, "isCityLevel", new Class<?>[]{String.class}, "PPLX"));

            eq("含中文：杭州", true,
                    callStatic(api, "hasChinese", new Class<?>[]{String.class}, "杭州"));
            eq("纯英文：Hangzhou", false,
                    callStatic(api, "hasChinese", new Class<?>[]{String.class}, "Hangzhou"));
            eq("空串不含中文", false,
                    callStatic(api, "hasChinese", new Class<?>[]{String.class}, ""));

            // 去重：同名同省视为同一条，同名不同省是两条
            ArrayList<Models.City> dup = new ArrayList<>();
            dup.add(city("杭州", "浙江省", "中国", 30.1, 120.1, false));
            dup.add(city("杭州", "浙江省", "中国", 30.2, 120.2, false));
            dup.add(city("杭州", "江苏省", "中国", 31.1, 121.1, false));
            @SuppressWarnings("unchecked")
            ArrayList<Models.City> deduped = (ArrayList<Models.City>) callStatic(
                    api, "dedupe", new Class<?>[]{ArrayList.class}, dup);
            eq("去重：同名同省只留一条，同名不同省保留", 2, deduped.size());

            // 取最深三级：adminLevel 越大越细（省 4 / 市 6 / 区 8 / 街道 10），按深到浅排出
            String levelJson = "{\"administrative\":["
                    + "{\"adminLevel\":4,\"name\":\"浙江省\"},"
                    + "{\"adminLevel\":6,\"name\":\"杭州市\"},"
                    + "{\"adminLevel\":8,\"name\":\"西湖区\"},"
                    + "{\"adminLevel\":10,\"name\":\"西溪街道\"}]}";
            String[] levels = (String[]) callStatic(api, "pickLastLevels",
                    new Class<?>[]{org.json.JSONObject.class, String.class},
                    new org.json.JSONObject(levelJson), "中国");
            eq("行政层级：最深层是街道", "西溪街道", levels[0]);
            eq("行政层级：第二层是区", "西湖区", levels[1]);
            eq("行政层级：第三层是市", "杭州市", levels[2]);
            boolean provinceFiltered = true;
            for (String s : levels) if ("浙江省".equals(s)) provinceFiltered = false;
            eq("行政层级：省名（非区级）不进候选", true, provinceFiltered);

            // 整条反查链路：街道→ detail，区→ name，市→ admin
            Models.City bdc = (Models.City) callStatic(api, "parseBdc",
                    new Class<?>[]{org.json.JSONObject.class, Models.City.class},
                    new org.json.JSONObject("{\"countryName\":\"中国\",\"localityInfo\":" + levelJson + "}"),
                    new Models.City());
            eq("bdc 反查：街道降为 detail", "西溪街道", bdc.detail);
            eq("bdc 反查：区作为城市名", "西湖区", bdc.name);
            eq("bdc 反查：市作为上级", "杭州市", bdc.admin);
            eq("bdc 反查：国家", "中国", bdc.country);

            // photon 反查：有 city 用 city，缺 city 退 name，再缺退 state
            Models.City base = new Models.City();
            String photonJson = "{\"features\":[{\"properties\":{\"name\":\"西湖区\",\"city\":\"杭州\",\"state\":\"浙江省\",\"country\":\"中国\"}}]}";
            Models.City parsed = (Models.City) callStatic(api, "parsePhoton",
                    new Class<?>[]{org.json.JSONObject.class, Models.City.class},
                    new org.json.JSONObject(photonJson), base);
            eq("photon 反查优先用 city", "杭州", parsed.name);
            eq("photon 反查带上省", "浙江省", parsed.admin);
            eq("photon 反查带上国家", "中国", parsed.country);

            // 三个地名全空时返回 null，交给调用方走兜底坐标
            Models.City empty = (Models.City) callStatic(api, "parsePhoton",
                    new Class<?>[]{org.json.JSONObject.class, Models.City.class},
                    new org.json.JSONObject("{\"features\":[{\"properties\":{}}]}"), new Models.City());
            eq("photon 无任何可用地名时返回 null（走坐标兜底）", null, empty);
        } catch (Exception e) {
            check("地名清洗逻辑执行不抛异常，实际：" + e, false);
        }
    }

    /* ==================================================================== */
    public static void main(String[] args) {
        System.out.println("=== 云霁天气 单元测试（100 项） ===");
        long t0 = System.currentTimeMillis();
        g1();
        g2();
        g3();
        g4();
        g5();
        g6();
        g7();
        g8();
        g9();
        g10();
        long ms = System.currentTimeMillis() - t0;

        System.out.println();
        System.out.println("---------------- 汇总 ----------------");
        System.out.println("断言总数 " + seq + "，通过 " + (seq - fail - warn) + "，缺陷 " + fail + "，健壮性提示 " + warn + "，耗时 " + ms + " ms");
        if (warn > 0) {
            System.out.println("健壮性提示（正常数据下不影响，异常输入时才偏离）：");
            for (String s : WARNS) System.out.println("  " + s);
        }
        if (fail > 0) {
            System.out.println("缺陷清单：");
            for (String s : FAILS) System.out.println("  " + s);
            System.out.println("FAILED 缺陷 " + fail + " / 提示 " + warn + " / 共 " + seq + " 项断言");
        } else {
            System.out.println("ALL PASS（" + seq + " 项断言，其中 " + warn + " 项健壮性提示）");
        }
    }
}
