import android.content.Context;
import com.lumina.weather.api.WeatherApi;
import com.lumina.weather.model.Models;
import com.lumina.weather.store.Prefs;
import com.lumina.weather.util.Lunar;
import com.lumina.weather.util.Units;
import com.lumina.weather.util.WCode;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * 第二批：性质测试 + 随机模糊 + 解析层。
 *
 * 第一批（Unit100Test）打的是「已知取值对不对」，这一批打的是「任何取值都不能出格」：
 * 分档函数全域无缝且单调、城市数据在任意操作序列后仍满足名额不变式、
 * 缓存 JSON 无论怎么坏都不能抛、接口字段映射不能错位。
 *
 * 固定随机种子，失败可复现；换种子跑（-Dseed=xxx）可做一次性扫雷。
 */
public class Unit200Test {

    static int seq = 0;
    static int fail = 0;
    static final List<String> FAILS = new ArrayList<>();
    static Random R;

    public static void main(String[] args) throws Exception {
        long seed = Long.getLong("seed", 20261028L);
        R = new Random(seed);
        long t0 = System.currentTimeMillis();
        System.out.println("Unit200Test  seed=" + seed);

        g1_comfortSeam();
        g2_dressMonotonic();
        g3_uvMonotonic();
        g4_aqiMonotonic();
        g5_windMonotonic();
        g6_prefsFuzz();
        g7_multiLocated();
        g8_jsonFuzz();
        g9_extremeNumbers();
        g10_parseCurrent();
        g11_cacheIsolation();
        g12_resolveIndex();
        g13_cityTextRoundtrip();
        g14_subtitle();
        g15_lunarSpan();
        g16_wcodeAll();

        long ms = System.currentTimeMillis() - t0;
        System.out.println();
        System.out.println("---------------- 汇总 ----------------");
        System.out.println("用例总数 " + seq + "，通过 " + (seq - fail) + "，失败 " + fail + "，耗时 " + ms + " ms");
        if (fail > 0) {
            System.out.println("失败清单：");
            for (String s : FAILS) System.out.println("  " + s);
            System.out.println("FAILED " + fail + "/" + seq);
            System.exit(1);
        } else {
            System.out.println("ALL PASS（" + seq + " 项）");
        }
    }

    /* ================= 断言工具 ================= */

    static void check(String desc, boolean ok) {
        seq++;
        if (!ok) {
            fail++;
            FAILS.add(String.format("T%03d %s", seq, desc));
            System.out.println(String.format("  [FAIL] T%03d %s", seq, desc));
        }
    }

    static void eq(String desc, Object want, Object got) {
        boolean ok = want == null ? got == null : want.equals(got);
        check(desc + (ok ? "" : "（期望 " + want + "，实际 " + got + "）"), ok);
    }

    /* ================= G1 舒适度：全域无缝 ================= */

    static final Set<String> COMFORT = new HashSet<>(Arrays.asList(
            "闷热 · 注意防暑", "舒适 · 体感宜人", "较舒适 · 微风送爽",
            "偏冷 · 注意保暖", "炎热 · 多补水", "较舒适", "--"));

    static void g1_comfortSeam() {
        // 1) 任意温度 × 任意湿度，结果必须落在已知档位之内，不能出现空串或新字符串
        boolean allKnown = true;
        String bad = "";
        for (int h = 0; h <= 100; h += 5) {
            for (double t = -40.0d; t <= 55.0d; t += 0.1d) {
                String s = Units.comfortIndex(t, h);
                if (!COMFORT.contains(s)) {
                    allKnown = false;
                    bad = t + "°/" + h + "% -> " + s;
                    break;
                }
            }
            if (!allKnown) break;
        }
        check("舒适度全域结果都在已知档位内" + (allKnown ? "" : "，" + bad), allKnown);

        // 2) 24~28 度、湿度 40~70 这一整段（修复前 27~28 是空的）必须统一是「舒适」
        boolean seamOk = true;
        for (double t = 24.0d; t < 28.0d; t += 0.05d) {
            String s = Units.comfortIndex(t, 60);
            if (!"舒适 · 体感宜人".equals(s)) {
                seamOk = false;
                bad = t + "° -> " + s;
                break;
            }
        }
        check("24~28 度湿度 60 全程「舒适·体感宜人」" + (seamOk ? "" : "，" + bad), seamOk);

        // 3) 关键分界点两侧的档位必须符合设计
        eq("23.9° 湿度 60 → 较舒适·微风送爽", "较舒适 · 微风送爽", Units.comfortIndex(23.9d, 60));
        eq("24.0° 湿度 60 → 舒适·体感宜人", "舒适 · 体感宜人", Units.comfortIndex(24.0d, 60));
        eq("27.9° 湿度 60 → 舒适·体感宜人", "舒适 · 体感宜人", Units.comfortIndex(27.9d, 60));
        eq("28.0° 湿度 60 → 炎热·多补水", "炎热 · 多补水", Units.comfortIndex(28.0d, 60));
        eq("27.9° 湿度 80 → 闷热（28 以下不判闷热）", "较舒适", Units.comfortIndex(27.9d, 80));
        eq("28.0° 湿度 80 → 闷热·注意防暑", "闷热 · 注意防暑", Units.comfortIndex(28.0d, 80));

        // 4) 温度升高，档位不能倒退（同湿度下单调不降）
        int prev = -1;
        boolean mono = true;
        String bad2 = "";
        for (double t = -40.0d; t <= 55.0d; t += 0.1d) {
            int k = comfortRank(Units.comfortIndex(t, 55));
            if (k < prev) { mono = false; bad2 = t + "°"; break; }
            prev = k;
        }
        check("舒适度随温度单调不降" + (mono ? "" : "，在 " + bad2 + " 处倒退"), mono);

        // 5) NaN 不落极端档
        eq("舒适度 NaN → --", "--", Units.comfortIndex(Double.NaN, 60));
        eq("舒适度 +Inf → --", "--", Units.comfortIndex(Double.POSITIVE_INFINITY, 60));
    }

    static int comfortRank(String s) {
        // 语义由冷到热：无修饰的「较舒适」是 10~18 度与湿度不合档时的兜底，
        // 「较舒适·微风送爽」有更明确的正面含义，排在它之后
        if ("偏冷 · 注意保暖".equals(s)) return 0;
        if ("较舒适".equals(s)) return 1;
        if ("较舒适 · 微风送爽".equals(s)) return 2;
        if ("舒适 · 体感宜人".equals(s)) return 3;
        if ("炎热 · 多补水".equals(s)) return 4;
        if ("闷热 · 注意防暑".equals(s)) return 4;
        return -99;
    }

    /* ================= G2 穿衣：全域单调 ================= */

    static void g2_dressMonotonic() {
        String[] ladder = {"严寒 · 加厚防寒", "寒冷 · 羽绒服", "冷 · 毛衣厚外套", "凉 · 薄外套",
                "舒适 · 薄长袖", "热 · 短袖单裤", "炎热 · 短袖清凉装", "酷热 · 短衫短裤"};
        Map<String, Integer> idx = new HashMap<>();
        for (int i = 0; i < ladder.length; i++) idx.put(ladder[i], i);

        boolean allKnown = true;
        boolean mono = true;
        String bad = "";
        int prev = -1;
        for (double t = -50.0d; t <= 55.0d; t += 0.1d) {
            String s = Units.dressIndex(t);
            Integer k = idx.get(s);
            if (k == null) { allKnown = false; bad = t + "° -> " + s; break; }
            if (k < prev) { mono = false; bad = t + "° 掉档 " + s; break; }
            prev = k;
        }
        check("穿衣全域都是已知档位" + (allKnown ? "" : "，" + bad), allKnown);
        check("穿衣随温度单调不降" + (mono ? "" : "，" + bad), mono);

        // 每个档位的下界两侧必须是相邻档
        eq("32.9° → 炎热", "炎热 · 短袖清凉装", Units.dressIndex(32.9d));
        eq("33.0° → 酷热", "酷热 · 短衫短裤", Units.dressIndex(33.0d));
        eq("22.9° → 舒适", "舒适 · 薄长袖", Units.dressIndex(22.9d));
        eq("23.0° → 热", "热 · 短袖单裤", Units.dressIndex(23.0d));
        eq("4.9° → 寒冷", "寒冷 · 羽绒服", Units.dressIndex(4.9d));
        eq("-5.0° → 寒冷（边界仍归寒冷）", "寒冷 · 羽绒服", Units.dressIndex(-5.0d));
        eq("-5.1° → 严寒", "严寒 · 加厚防寒", Units.dressIndex(-5.1d));
        eq("穿衣 NaN → --", "--", Units.dressIndex(Double.NaN));
    }

    /* ================= G3 紫外线：全域单调 ================= */

    static void g3_uvMonotonic() {
        String[] ladder = {"最弱 · 无需防护", "弱 · 建议防晒", "中等 · 涂防晒霜", "强 · 避免暴晒", "很强 · 尽量减少外出"};
        Map<String, Integer> idx = new HashMap<>();
        for (int i = 0; i < ladder.length; i++) idx.put(ladder[i], i);

        boolean ok = true;
        String bad = "";
        int prev = -1;
        for (double u = -5.0d; u <= 20.0d; u += 0.05d) {
            String s = Units.uvIndex(u);
            Integer k = idx.get(s);
            if (k == null || k < prev) { ok = false; bad = u + " -> " + s; break; }
            prev = k;
        }
        check("紫外线全域单调且档位已知" + (ok ? "" : "，" + bad), ok);

        eq("UV 2.9 → 最弱", "最弱 · 无需防护", Units.uvIndex(2.9d));
        eq("UV 3.0 → 弱", "弱 · 建议防晒", Units.uvIndex(3.0d));
        eq("UV 5.9 → 弱", "弱 · 建议防晒", Units.uvIndex(5.9d));
        eq("UV 6.0 → 中等", "中等 · 涂防晒霜", Units.uvIndex(6.0d));
        eq("UV 8.0 → 强", "强 · 避免暴晒", Units.uvIndex(8.0d));
        eq("UV 11.0 → 很强", "很强 · 尽量减少外出", Units.uvIndex(11.0d));
        eq("UV 负值不报很强", "最弱 · 无需防护", Units.uvIndex(-1.0d));
        eq("紫外线 NaN → --", "--", Units.uvIndex(Double.NaN));
    }

    /* ================= G4 AQI：文案单调 + 配色与文案一一对应 ================= */

    static void g4_aqiMonotonic() {
        String[] ladder = {"优", "良", "轻度污染", "中度污染", "重度污染", "严重污染"};
        Map<String, Integer> idx = new HashMap<>();
        for (int i = 0; i < ladder.length; i++) idx.put(ladder[i], i);

        boolean mono = true;
        boolean colorStable = true;
        String bad = "";
        int prev = -1;
        // 每个文案只应绑定一种颜色：颜色随文案变化而变、文案内恒定
        Map<String, Integer> colorOf = new HashMap<>();
        for (double a = -10.0d; a <= 600.0d; a += 0.5d) {
            String s = Units.aqiText(a);
            int c = Units.aqiColor(a);
            if ("--".equals(s)) continue;
            Integer k = idx.get(s);
            if (k == null) { mono = false; bad = a + " -> " + s; break; }
            if (k < prev) { mono = false; bad = a + " 倒退成 " + s; break; }
            prev = k;
            Integer old = colorOf.put(s, c);
            if (old != null && old != c) {
                colorStable = false;
                bad = s + " 出现两种颜色";
                break;
            }
        }
        check("AQI 文案随数值单调不降" + (mono ? "" : "，" + bad), mono);
        check("同一 AQI 文案只对应一种颜色" + (colorStable ? "" : "，" + bad), colorStable);
        eq("AQI 文案共 6 档（不含不可用）", 6, colorOf.size());

        // 不可用档：负数与 NaN 统一给灰
        int grey = Units.aqiColor(-1);
        eq("AQI -1 与 NaN 同色", grey, Units.aqiColor(Double.NaN));
        eq("AQI -1 文案 --", "--", Units.aqiText(-1));
        eq("AQI NaN 文案 --", "--", Units.aqiText(Double.NaN));
        check("AQI 50/51 跨档", "优".equals(Units.aqiText(50)) && "良".equals(Units.aqiText(50.1d)));
        check("AQI 300/301 跨档", "重度污染".equals(Units.aqiText(300)) && "严重污染".equals(Units.aqiText(300.1d)));
    }

    /* ================= G5 风力：全域单调 + NaN ================= */

    static void g5_windMonotonic() {
        boolean mono = true;
        String bad = "";
        int prev = -1;
        for (double w = -10.0d; w <= 400.0d; w += 0.5d) {
            String s = Units.windLevel(w);
            if ("--".equals(s)) continue;
            int k = Integer.parseInt(s.substring(0, s.length() - 1));
            if (k < prev || k > 12) { mono = false; bad = w + " -> " + s; break; }
            prev = k;
        }
        check("风力 0~400 单调且不超 12 级" + (mono ? "" : "，" + bad), mono);
        eq("风力 NaN → --", "--", Units.windLevel(Double.NaN));
        eq("风力 Inf → --", "--", Units.windLevel(Double.POSITIVE_INFINITY));
        eq("风力 0.5 → 0级", "0级", Units.windLevel(0.5d));
    }

    /* ================= G6 Prefs：随机操作序列后的不变式 ================= */

    static void g6_prefsFuzz() {
        // 复现真实的读写节奏：内存里随意增删挪 → 存盘 → 下次进 App 读回（触发收敛）
        boolean quotaOk = true, locatedOk = true, uniqueOk = true, sizeOk = true, noCrash = true;
        String firstBad = "";
        double baseLat = 20.0d;
        int addSeq = 0;

        for (int round = 0; round < 40; round++) {
            resetPrefs();
            Prefs p = Prefs.get(new Context());
            ArrayList<Models.City> cities = p.getCities();   // 首装：自动补北京
            try {
                for (int step = 0; step < 60; step++) {
                    int op = R.nextInt(6);
                    if (op <= 1 && cities.size() < 14) {
                        baseLat += 0.37d;
                        cities.add(mkCity("城" + (addSeq++), baseLat, 100.0d + baseLat, op == 1));
                    } else if (op == 2 && !cities.isEmpty()) {
                        cities.remove(R.nextInt(cities.size()));
                    } else if (op == 3 && cities.size() > 1) {
                        Models.City c = cities.remove(R.nextInt(cities.size()));
                        cities.add(R.nextInt(cities.size() + 1), c);
                    } else if (op == 4) {
                        p.saveCities(cities);
                    } else {
                        cities = p.getCities();
                    }

                    // 每次读回都收敛一次，然后校验不变式
                    cities = p.getCities();
                    int located = 0;
                    int manual = 0;
                    Set<String> keys = new HashSet<>();
                    for (Models.City c : cities) {
                        if (c.located) located++; else manual++;
                        if (!keys.add(c.key())) uniqueOk = false;
                    }
                    if (manual > 9) { quotaOk = false; if (firstBad.isEmpty()) firstBad = "普通城 " + manual; }
                    if (located > 1) { locatedOk = false; if (firstBad.isEmpty()) firstBad = "定位城 " + located; }
                    if (cities.size() > Prefs.MAX_CITIES) { sizeOk = false; if (firstBad.isEmpty()) firstBad = "总数 " + cities.size(); }
                    if (manual == 0) { quotaOk = false; if (firstBad.isEmpty()) firstBad = "普通城被清零"; }
                }
            } catch (Exception e) {
                noCrash = false;
                if (firstBad.isEmpty()) firstBad = e.toString();
            }
        }
        check("随机增删挪后不崩溃" + (noCrash ? "" : "，" + firstBad), noCrash);
        check("普通城恒在 1~9 之间" + (quotaOk ? "" : "，" + firstBad), quotaOk);
        check("定位城最多 1 个" + (locatedOk ? "" : "，" + firstBad), locatedOk);
        check("总数不超 MAX_CITIES" + (sizeOk ? "" : "，" + firstBad), sizeOk);
        check("列表内 key 不重复", uniqueOk);
    }

    /* ================= G7 脏数据：多个定位城 ================= */

    static void g7_multiLocated() {
        resetPrefs();
        Prefs p = Prefs.get(new Context());
        ArrayList<Models.City> dirty = new ArrayList<>();
        dirty.add(mkCity("定位甲", 30.0d, 120.0d, true));
        dirty.add(mkCity("定位乙", 31.0d, 121.0d, true));
        dirty.add(mkCity("杭州", 30.2d, 120.1d, false));
        p.saveCities(dirty);

        ArrayList<Models.City> back = p.getCities();
        int located = 0;
        for (Models.City c : back) if (c.located) located++;
        eq("写进 2 个定位城，读回后只剩 1 个", 1, located);
        eq("定位城在最前", true, back.get(0).located);
        eq("第二个定位城降级为普通城而非被删", 3, back.size());

        // 定位城排在中间：读回仍应挪到首位
        resetPrefs();
        Prefs p2 = Prefs.get(new Context());
        ArrayList<Models.City> mid = new ArrayList<>();
        mid.add(mkCity("杭州", 30.2d, 120.1d, false));
        mid.add(mkCity("定位甲", 30.0d, 120.0d, true));
        mid.add(mkCity("南京", 32.0d, 118.7d, false));
        p2.saveCities(mid);
        ArrayList<Models.City> back2 = p2.getCities();
        check("定位城不在首位时读回被挪到首位", back2.get(0).located);
        eq("挪位后数量不变", 3, back2.size());
    }

    /* ================= G8 缓存 JSON：怎么坏都不能抛 ================= */

    static void g8_jsonFuzz() {
        boolean noThrow = true;
        String bad = "";
        // 顶层必须是对象（解析层本身允许失败），内部字段随机坏
        String[] keys = {"city", "current", "hours", "days", "aqi", "fetchTime"};
        for (int round = 0; round < 500; round++) {
            try {
                JSONObject o = new JSONObject();
                int n = 1 + R.nextInt(keys.length);
                for (int i = 0; i < n; i++) {
                    o.put(keys[R.nextInt(keys.length)], randomValue(3));
                }
                Models.Bundle b = Models.Bundle.fromJson(o);
                if (b != null && b.city != null) {
                    // 解析出来的东西至少不能带 NaN 进渲染
                    if (Double.isNaN(b.current.temp) || Double.isNaN(b.city.lat)) {
                        noThrow = false;
                        bad = "解析结果含 NaN：" + o;
                        break;
                    }
                }
            } catch (Exception e) {
                noThrow = false;
                bad = e.getClass().getSimpleName() + " " + e.getMessage();
                break;
            }
        }
        check("500 组畸形缓存 JSON 解析不抛异常且不含 NaN" + (noThrow ? "" : "，" + bad), noThrow);

        // 数组里塞满垃圾：不能整包作废
        try {
            JSONObject o = new JSONObject(
                    "{\"city\":{\"name\":\"杭州\",\"lat\":30.1,\"lon\":120.2},"
                            + "\"hours\":[null,1,\"x\",[],{\"time\":\"t\",\"temp\":3}],"
                            + "\"days\":[false,{\"date\":\"d\",\"tMax\":9}]}");
            Models.Bundle b = Models.Bundle.fromJson(o);
            eq("hours 只保留唯一有效项", 1, b.hours.size());
            eq("days 只保留唯一有效项", 1, b.days.size());
            eq("有效项内容未错位", 3.0d, b.hours.get(0).temp);
            eq("days 有效项内容未错位", "d", b.days.get(0).date);
        } catch (Exception e) {
            check("数组混入垃圾元素不应抛异常，实际：" + e, false);
        }

        // current / aqi 缺失或为 null
        try {
            Models.Bundle b = Models.Bundle.fromJson(new JSONObject("{\"city\":{\"name\":\"x\"}}"));
            eq("current 缺失时温度兜底 0", 0.0d, b.current.temp);
            eq("aqi 缺失时 usAqi 兜底 -1", -1.0d, b.aqi.usAqi);
            eq("city 缺坐标时 lat 兜底 0", 0.0d, b.city.lat);
        } catch (Exception e) {
            check("current/aqi 缺失不应抛异常，实际：" + e, false);
        }
    }

    static Object randomValue(int depth) throws org.json.JSONException {
        int k = R.nextInt(depth <= 0 ? 5 : 9);
        switch (k) {
            case 0: return JSONObject.NULL;
            case 1: return R.nextInt(1000) - 500;
            case 2: return R.nextBoolean();
            case 3: return "文本" + R.nextInt(10);
            case 4: return R.nextDouble() * 1000 - 500;
            case 5: {
                JSONArray a = new JSONArray();
                int n = R.nextInt(4);
                for (int i = 0; i < n; i++) a.put(randomValue(depth - 1));
                return a;
            }
            case 6: {
                JSONObject o = new JSONObject();
                String[] ks = {"name", "lat", "lon", "temp", "time", "code"};
                for (int i = 0; i < 3; i++) o.put(ks[R.nextInt(ks.length)], randomValue(depth - 1));
                return o;
            }
            case 7: return "";
            default: return new JSONArray();
        }
    }

    /* ================= G9 数值极值往返 ================= */

    static void g9_extremeNumbers() {
        double[] vals = {0.0d, -0.0d, 1e-300d, -1e-300d, 1e300d, -1e300d,
                Double.MAX_VALUE, -Double.MAX_VALUE, Double.MIN_VALUE,
                123456789.1234d, -0.0001d, 1.0d / 3.0d};
        boolean ok = true;
        String bad = "";
        try {
            for (double v : vals) {
                Models.Bundle b = new Models.Bundle();
                b.city = mkCity("极值", 30.0d, 120.0d, false);
                b.current.temp = v;
                b.hours.add(hour(v));
                Models.Bundle back = Models.Bundle.fromJson(new JSONObject(b.toJson().toString()));
                if (back.current.temp != v || back.hours.get(0).temp != v) {
                    ok = false;
                    bad = v + " -> " + back.current.temp + " / " + back.hours.get(0).temp;
                    break;
                }
            }
        } catch (Exception e) {
            ok = false;
            bad = e.toString();
        }
        check("极值浮点经 JSON 往返不失真" + (ok ? "" : "，" + bad), ok);

        // NaN 写入必须抛（真实 org.json 行为），缓存的 try-catch 才能兜住
        try {
            Models.Bundle b = new Models.Bundle();
            b.city = mkCity("NaN", 30.0d, 120.0d, false);
            b.current.temp = Double.NaN;
            b.toJson();
            check("NaN 温度写 JSON 应抛异常（防止把坏值存进缓存）", false);
        } catch (Exception e) {
            check("NaN 温度写 JSON 抛异常", true);
        }
    }

    static Models.Hourly hour(double t) {
        Models.Hourly h = new Models.Hourly();
        h.time = "2026-10-28T13:00";
        h.temp = t;
        h.code = 3;
        h.precipProb = 20;
        return h;
    }

    /* ================= G10 接口字段映射：parseCurrent ================= */

    static void g10_parseCurrent() throws Exception {
        Method m = WeatherApi.class.getDeclaredMethod("parseCurrent", JSONObject.class, Models.Current.class);
        m.setAccessible(true);

        String full = "{\"temperature_2m\":18.4,\"apparent_temperature\":17.1,"
                + "\"relative_humidity_2m\":63,\"is_day\":1,\"weather_code\":61,"
                + "\"cloud_cover\":88,\"surface_pressure\":1008.5,"
                + "\"wind_speed_10m\":12.3,\"wind_direction_10m\":225,"
                + "\"time\":\"2026-10-28T13:00\"}";
        Models.Current c = new Models.Current();
        m.invoke(null, new JSONObject(full), c);
        eq("温度映射", 18.4d, c.temp);
        eq("体感映射", 17.1d, c.feelsLike);
        eq("湿度映射", 63, c.humidity);
        eq("白昼映射", true, c.isDay);
        eq("天气码映射", 61, c.weatherCode);
        eq("云量映射", 88.0d, c.cloudCover);
        eq("气压映射", 1008.5d, c.pressure);
        eq("风速映射", 12.3d, c.windSpeed);
        eq("风向映射", 225, c.windDir);
        eq("时间映射", "2026-10-28T13:00", c.time);

        // is_day 是整数不是布尔，0/缺失两种都要对
        Models.Current night = new Models.Current();
        m.invoke(null, new JSONObject("{\"is_day\":0}"), night);
        eq("is_day=0 → 夜间", false, night.isDay);
        Models.Current dflt = new Models.Current();
        m.invoke(null, new JSONObject("{}"), dflt);
        eq("is_day 缺失默认白天", true, dflt.isDay);

        // 字段全缺：不能留 NaN（会传染到 Math.round 显示成 0° 并让 sameCurrent 误判未变）
        Models.Current empty = new Models.Current();
        m.invoke(null, new JSONObject("{}"), empty);
        eq("缺温度时兜底 0 而非 NaN", 0.0d, empty.temp);
        eq("缺体感时兜底 0 而非 NaN", 0.0d, empty.feelsLike);
        eq("缺能见度时兜底 0", 0.0d, empty.visibility);

        // JSON 显式 null：Open-Meteo 在个别时段会给 null
        Models.Current nulled = new Models.Current();
        m.invoke(null, new JSONObject("{\"temperature_2m\":null,\"wind_speed_10m\":null}"), nulled);
        eq("显式 null 温度兜底 0", 0.0d, nulled.temp);

        // current 整体缺失：不应清空已有对象
        Models.Current keep = new Models.Current();
        keep.temp = 20.0d;
        m.invoke(null, new Object[]{null, keep});
        eq("current 为 null 时不动原值", 20.0d, keep.temp);
    }

    /* ================= G11 缓存隔离 ================= */

    static void g11_cacheIsolation() {
        resetPrefs();
        Prefs p = Prefs.get(new Context());
        Models.City a = mkCity("杭州", 30.2741d, 120.1551d, false);
        Models.City b = mkCity("南京", 32.0603d, 118.7969d, false);

        Models.Bundle ba = new Models.Bundle();
        ba.city = a;
        ba.current.temp = 21.0d;
        Models.Bundle bb = new Models.Bundle();
        bb.city = b;
        bb.current.temp = 33.0d;

        p.saveWeatherCache(a.key(), ba);
        p.saveWeatherCache(b.key(), bb);
        eq("A 城缓存独立读回", 21.0d, p.loadWeatherCache(a.key()).current.temp);
        eq("B 城缓存独立读回", 33.0d, p.loadWeatherCache(b.key()).current.temp);

        p.clearWeatherCache(a.key());
        eq("清 A 不影响 B", 33.0d, p.loadWeatherCache(b.key()).current.temp);
        check("清 A 后 A 为空", p.loadWeatherCache(a.key()) == null);

        // 同城坐标微调（定位漂移）应命中同一个缓存键
        Models.City a2 = mkCity("杭州", 30.27414d, 120.15509d, false);
        eq("坐标差 4e-5 度仍同键", a.key(), a2.key());
        // 差 1e-4 度以上应换键，否则会拿错城市的天气
        Models.City a3 = mkCity("杭州", 30.2746d, 120.1551d, false);
        check("坐标差 5e-4 度换键", !a.key().equals(a3.key()));

        // 损坏缓存文本：读回 null，不抛
        resetPrefs();
        Prefs p2 = Prefs.get(new Context());
        Context ctx = new Context();
        ctx.getSharedPreferences("lumina_weather", 0).edit()
                .putString("cache_坏", "{不是JSON").apply();
        check("缓存文本损坏时返回 null", p2.loadWeatherCache("坏") == null);
    }

    /* ================= G12 resolveIndex 收敛 ================= */

    static void g12_resolveIndex() {
        resetPrefs();
        Prefs p = Prefs.get(new Context());
        ArrayList<Models.City> list = new ArrayList<>();
        for (int i = 0; i < 4; i++) list.add(mkCity("城" + i, 20.0d + i, 100.0d, false));

        eq("空列表返回 0", 0, resolveOn(p, new ArrayList<Models.City>()));
        eq("无 currentKey 时用 current_index=0", 0, resolveOn(p, list));

        p.setCurrentIndex(2);
        eq("current_index=2 生效", 2, resolveOn(p, list));

        p.setCurrentIndex(99);
        eq("current_index 越大收敛到末位", 3, resolveOn(p, list));

        p.setCurrentIndex(-5);
        eq("current_index 为负归 0", 0, resolveOn(p, list));

        p.setCurrentKey(list.get(1).key());
        eq("currentKey 优先于 index", 1, resolveOn(p, list));

        p.setCurrentKey("39.9042_116.4074");
        p.setCurrentIndex(3);
        eq("currentKey 悬空时回落 index", 3, resolveOn(p, list));

        p.setCurrentKey("");
        eq("currentKey 空串不参与匹配", 3, resolveOn(p, list));
    }

    static int resolveOn(Prefs p, ArrayList<Models.City> list) {
        return p.resolveIndex(list);
    }

    /* ================= G13 城市文本往返 ================= */

    static void g13_cityTextRoundtrip() {
        String[] names = {"杭州", "São Paulo", "Ürümqi", "呼伦贝尔市", "a\"b", "c\\d",
                "换行\n名", "制表\t名", "", "·", "😀城"};
        boolean ok = true;
        String bad = "";
        for (String n : names) {
            Models.City c = mkCity(n, 30.1234d, 120.5678d, false);
            c.admin = n + "省";
            c.detail = n + "区";
            try {
                Models.City back = Models.City.fromJson(new JSONObject(c.toJson().toString()));
                if (!n.equals(back.name) || !c.admin.equals(back.admin) || !c.detail.equals(back.detail)) {
                    ok = false;
                    bad = "[" + n + "] -> [" + back.name + "]";
                    break;
                }
            } catch (Exception e) {
                ok = false;
                bad = n + " " + e;
                break;
            }
        }
        check("含引号/反斜杠/换行/emoji 的城市名往返不失真" + (ok ? "" : "，" + bad), ok);

        // located 与人口字段
        Models.City c = mkCity("杭州", 30.1d, 120.2d, true);
        try {
            Models.City back = Models.City.fromJson(new JSONObject(c.toJson().toString()));
            eq("located 往返保留", true, back.located);
        } catch (Exception e) {
            check("located 往返异常 " + e, false);
        }
    }

    /* ================= G14 subtitle 组合 ================= */

    static void g14_subtitle() {
        eq("省市区齐全", "浙江省 · 中国", sub("杭州", "浙江省", "中国"));
        eq("省即国家时不重复", "中国", sub("杭州", "中国", "中国"));
        eq("省为空只留国家", "中国", sub("杭州", "", "中国"));
        eq("国家为空只留省", "浙江省", sub("杭州", "浙江省", ""));
        eq("省与国家都等于城名", "", sub("杭州", "杭州", "杭州"));
        eq("全省为空", "", sub("杭州", "", ""));
        // 省名与城名相同（无更高行政级别）时只显示国家
        eq("省等于城名时只显示国家", "中国", sub("杭州", "杭州", "中国"));
        eq("国家名含空格不误判", "北京市 · 中国", sub("北京", "北京市", "中国 "));
    }

    static String sub(String name, String admin, String country) {
        Models.City c = new Models.City();
        c.name = name;
        c.admin = admin;
        c.country = country;
        return c.subtitle();
    }

    /* ================= G15 农历全程可算 ================= */

    static void g15_lunarSpan() {
        boolean noThrow = true;
        String bad = "";
        int days = 0;
        java.util.Calendar cal = java.util.Calendar.getInstance();
        cal.clear();
        cal.set(1900, 0, 31);
        // 1900-01-31 ~ 2100-12-31 逐日
        while (true) {
            int y = cal.get(1), m = cal.get(2) + 1, d = cal.get(5);
            if (y > 2100) break;
            try {
                String s = Lunar.text(y, m, d);
                if (s == null || s.isEmpty()) { noThrow = false; bad = y + "-" + m + "-" + d + " 空"; break; }
                if (s.contains("null") || s.contains("NaN")) { noThrow = false; bad = y + "-" + m + "-" + d + " -> " + s; break; }
            } catch (Exception e) {
                noThrow = false;
                bad = y + "-" + m + "-" + d + " " + e;
                break;
            }
            days++;
            cal.add(5, 1);
        }
        check("1900~2100 共 " + days + " 天农历全可算且非空" + (noThrow ? "" : "，" + bad), noThrow && days > 73000);

        // 已知春节对拍
        eq("2026-02-17 春节", "农历正月初一", Lunar.text(2026, 2, 17));
        eq("2025-01-29 春节", "农历正月初一", Lunar.text(2025, 1, 29));
        eq("2024-02-10 春节", "农历正月初一", Lunar.text(2024, 2, 10));
        eq("2023-01-22 春节", "农历正月初一", Lunar.text(2023, 1, 22));
        // 表范围之外也要有兜底，不能抛
        boolean outOk = true;
        try {
            Lunar.text(1899, 12, 31);
            Lunar.text(2101, 1, 1);
        } catch (Exception e) {
            outOk = false;
        }
        check("表范围外的日期不抛异常", outOk);
    }

    /* ================= G16 天气码全域 ================= */

    static void g16_wcodeAll() {
        boolean ok = true;
        String bad = "";
        Set<String> texts = new HashSet<>();
        for (int code = -50; code <= 300; code++) {
            int t = WCode.type(code);
            String s = WCode.text(code);
            if (t < 0 || t > 7 || s == null || s.isEmpty()) {
                ok = false;
                bad = code + " -> type " + t + " text [" + s + "]";
                break;
            }
            texts.add(s);
        }
        check("天气码 -50~300 全域映射有效" + (ok ? "" : "，" + bad), ok);
        // 25 种具体天气文案 + 1 个「未知」
        eq("文案种类共 26 种", 26, texts.size());

        // WMO 标准码逐条对齐
        int[][] pairs = {{0, 0}, {1, 1}, {2, 1}, {3, 2}, {45, 3}, {48, 3}, {51, 4}, {53, 4}, {55, 4},
                {56, 4}, {57, 4}, {61, 5}, {63, 5}, {65, 5}, {66, 5}, {67, 5}, {71, 6}, {73, 6},
                {75, 6}, {77, 6}, {80, 5}, {81, 5}, {82, 5}, {85, 6}, {86, 6}, {95, 7}, {96, 7}, {99, 7}};
        boolean mapOk = true;
        for (int[] p : pairs) {
            if (WCode.type(p[0]) != p[1]) { mapOk = false; bad = p[0] + " 应为 " + p[1]; break; }
        }
        check("28 个 WMO 码类型映射与标准一致" + (mapOk ? "" : "，" + bad), mapOk);

        // 有降水的类型必须能被洗车/运动指数识别为「不宜」
        boolean rainAware = true;
        for (int code : new int[]{51, 61, 80, 71, 85, 95}) {
            String wash = Units.carWashIndex(0, code);
            if (wash.startsWith("适宜")) { rainAware = false; bad = code + " -> " + wash; break; }
        }
        check("降水类天气码洗车指数不为适宜" + (rainAware ? "" : "，" + bad), rainAware);

        // 未知码不能崩，且文案统一
        eq("未知码文案", "未知", WCode.text(1234));
        eq("未知码类型兜底为阴天(2)", 2, WCode.type(1234));
    }

    /* ================= 工具 ================= */

    static Models.City mkCity(String name, double lat, double lon, boolean located) {
        Models.City c = new Models.City();
        c.name = name;
        c.admin = "浙江省";
        c.country = "中国";
        c.lat = lat;
        c.lon = lon;
        c.located = located;
        return c;
    }

    /** 模拟全新安装：清空内存 SP 并重置 Prefs 单例 */
    static void resetPrefs() {
        Context.wipe();
        try {
            Field f = Prefs.class.getDeclaredField("inst");
            f.setAccessible(true);
            f.set(null, null);
        } catch (Exception e) {
            throw new RuntimeException("无法重置 Prefs 单例", e);
        }
    }
}
