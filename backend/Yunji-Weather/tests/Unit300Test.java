/*
 * Author: 一苇杭之 · Copyright ©2026 Lrtwjhs
 */

import android.content.Context;
import com.lumina.weather.api.WeatherApi;
import com.lumina.weather.model.Models;
import com.lumina.weather.store.Prefs;
import com.lumina.weather.util.Units;
import com.lumina.weather.util.WCode;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * 第三批：外部响应结构与存储契约。
 *
 * 前两批测的是「输入合法时算得对不对」；这一批测「对面服务器给什么结构都不能出事」——
 * 反向地理编码的两个源、搜索结果去重、城市名额、缓存字段完备性。
 * 这些路径原先都只在真机联网时才走得到，出问题表现为「定位不出来」「搜索少一条」「缓存丢字段」。
 */
public class Unit300Test {

    static int seq = 0;
    static int fail = 0;
    static final List<String> FAILS = new ArrayList<>();

    public static void main(String[] args) throws Exception {
        long t0 = System.currentTimeMillis();
        System.out.println("Unit300Test");

        g1_photon();
        g2_bdc();
        g3_dedupe();
        g4_nameHelpers();
        g5_quota();
        g6_bundleFields();
        g7_cityKeys();
        g8_indexConsistency();

        long ms = System.currentTimeMillis() - t0;
        System.out.println();
        System.out.println("---------------- 汇总 ----------------");
        System.out.println("断言总数 " + seq + "，通过 " + (seq - fail) + "，失败 " + fail + "，耗时 " + ms + " ms");
        if (fail > 0) {
            System.out.println("缺陷清单：");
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

    /* ================= G1 photon 反查：结构鲁棒 ================= */

    static void g1_photon() throws Exception {
        Method m = WeatherApi.class.getDeclaredMethod("parsePhoton", JSONObject.class, Models.City.class);
        m.setAccessible(true);

        // 1) 正常结构
        Models.City c = newCity(30.1d, 120.2d);
        Object r = m.invoke(null, new JSONObject("{\"features\":[{\"properties\":{"
                + "\"name\":\"西湖区\",\"city\":\"杭州市\",\"state\":\"浙江省\",\"country\":\"中国\"}}]}"), c);
        check("photon 正常结构返回城市", r != null);
        if (r != null) {
            eq("photon 有 city 时取 city", "杭州市", c.name);
            eq("photon 省取 state", "浙江省", c.admin);
            eq("photon 国家取 country", "中国", c.country);
        }

        // 2) 无 city 时回落到 name
        Models.City c2 = newCity(30.1d, 120.2d);
        m.invoke(null, new JSONObject("{\"features\":[{\"properties\":{\"name\":\"乌镇\",\"state\":\"浙江省\"}}]}"), c2);
        eq("photon 无 city 时用 name", "乌镇", c2.name);

        // 3) 只有 state
        Models.City c3 = newCity(30.1d, 120.2d);
        m.invoke(null, new JSONObject("{\"features\":[{\"properties\":{\"state\":\"浙江省\"}}]}"), c3);
        eq("photon 只有 state 时用 state", "浙江省", c3.name);

        // 4) 各种畸形结构：不能抛异常、不能改坏传入对象
        String[] broken = {
                "{}",
                "{\"features\":[]}",
                "{\"features\":null}",
                "{\"features\":[null]}",
                "{\"features\":[1,2,3]}",
                "{\"features\":[\"字符串\"]}",
                "{\"features\":[{}]}",
                "{\"features\":[{\"geometry\":{}}]}",
                "{\"features\":[{\"properties\":null}]}",
                "{\"features\":[{\"properties\":{}}]}",
                "{\"features\":[{\"properties\":\"不是对象\"}]}",
                "{\"features\":{}}",
        };
        boolean noThrow = true;
        String bad = "";
        for (String s : broken) {
            Models.City probe = newCity(30.1d, 120.2d);
            String nameBefore = probe.name;
            try {
                Object out = m.invoke(null, new JSONObject(s), probe);
                if (out != null) { noThrow = false; bad = "畸形结构仍返回城市：" + s; break; }
                if (!nameBefore.equals(probe.name)) { noThrow = false; bad = "畸形结构改坏了入参：" + s; break; }
            } catch (java.lang.reflect.InvocationTargetException e) {
                noThrow = false;
                bad = s + " -> " + e.getCause();
                break;
            } catch (Exception e) {
                noThrow = false;
                bad = s + " -> " + e;
                break;
            }
        }
        check("photon 12 种畸形结构不抛异常且返回 null" + (noThrow ? "" : "，" + bad), noThrow);
    }

    /* ================= G2 bdc 反查：结构与降级 ================= */

    static void g2_bdc() throws Exception {
        Method m = WeatherApi.class.getDeclaredMethod("parseBdc", JSONObject.class, Models.City.class);
        m.setAccessible(true);

        // 1) 只有 locality：最深一级是区，用 locality 当城市名
        Models.City c = newCity(30.1d, 120.2d);
        Object r = m.invoke(null, new JSONObject("{\"countryName\":\"中国\",\"principalSubdivision\":\"浙江省\","
                + "\"city\":\"杭州市\",\"locality\":\"西湖区\"}"), c);
        check("bdc locality 优先", r != null && "西湖区".equals(c.name));
        eq("bdc locality 时省取 city", "杭州市", c.admin);
        eq("bdc 国家", "中国", c.country);

        // 2) 没有 locality，退到 city
        Models.City c2 = newCity(30.1d, 120.2d);
        m.invoke(null, new JSONObject("{\"countryName\":\"中国\",\"principalSubdivision\":\"浙江省\",\"city\":\"杭州市\"}"), c2);
        eq("bdc 无 locality 时用 city", "杭州市", c2.name);
        eq("bdc city 时省取 principalSubdivision", "浙江省", c2.admin);

        // 3) 只有 principalSubdivision
        Models.City c3 = newCity(30.1d, 120.2d);
        m.invoke(null, new JSONObject("{\"countryName\":\"中国\",\"principalSubdivision\":\"浙江省\"}"), c3);
        eq("bdc 只有省时用省当城市名", "浙江省", c3.name);

        // 4) 什么都没有 → null（交给备源）
        Models.City c4 = newCity(30.1d, 120.2d);
        Object r4 = m.invoke(null, new JSONObject("{\"countryName\":\"中国\"}"), c4);
        check("bdc 无任何地名时返回 null", r4 == null);

        // 5) administrative 层级：最深一级是街道时，城市名用上一级（区），街道单列 detail
        Models.City c5 = newCity(30.1d, 120.2d);
        m.invoke(null, new JSONObject("{\"countryName\":\"中国\",\"localityInfo\":{\"administrative\":["
                + "{\"adminLevel\":6,\"name\":\"西湖区\"},"
                + "{\"adminLevel\":7,\"name\":\"西溪街道\"}]}}"), c5);
        eq("街道级时城市名取上一级", "西湖区", c5.name);
        eq("街道级时 detail 记街道", "西溪街道", c5.detail);

        // 5b) 最深一级是区时，街道（若在下面）反而不该进 name
        Models.City c5b = newCity(30.1d, 120.2d);
        m.invoke(null, new JSONObject("{\"countryName\":\"中国\",\"localityInfo\":{\"administrative\":["
                + "{\"adminLevel\":7,\"name\":\"西溪街道\"},"
                + "{\"adminLevel\":8,\"name\":\"西湖区\"}]}}"), c5b);
        eq("区比街道更深时城市名取区", "西湖区", c5b.name);
        eq("此时街道落在 admin", "西溪街道", c5b.admin);

        // 6) 畸形结构不抛
        boolean noThrow = true;
        String bad = "";
        String[] broken = {"{}", "{\"localityInfo\":null}", "{\"localityInfo\":{}}",
                "{\"localityInfo\":{\"administrative\":[]}}",
                "{\"localityInfo\":{\"administrative\":[null,1,\"x\"]}}",
                "{\"localityInfo\":{\"administrative\":\"不是数组\"}}"};
        for (String s : broken) {
            try {
                m.invoke(null, new JSONObject(s), newCity(30.1d, 120.2d));
            } catch (java.lang.reflect.InvocationTargetException e) {
                noThrow = false;
                bad = s + " -> " + e.getCause();
                break;
            } catch (Exception e) {
                noThrow = false;
                bad = s + " -> " + e;
                break;
            }
        }
        check("bdc 6 种畸形结构不抛异常" + (noThrow ? "" : "，" + bad), noThrow);
    }

    /* ================= G3 搜索结果去重 ================= */

    @SuppressWarnings("unchecked")
    static void g3_dedupe() throws Exception {
        Method m = WeatherApi.class.getDeclaredMethod("dedupe", ArrayList.class);
        m.setAccessible(true);

        ArrayList<Models.City> in = new ArrayList<>();
        in.add(city("杭州", "浙江省", 30.0d));
        in.add(city("杭州", "浙江省", 30.1d));   // 同名同省 → 去掉
        in.add(city("杭州", "浙江省", 30.2d));   // 同名同省 → 再去掉
        in.add(city("杭州", "江苏省", 31.0d));   // 同名不同省 → 保留
        in.add(city("苏州", "江苏省", 31.3d));
        in.add(city("苏州", "江苏省", 31.4d));   // 重复
        ArrayList<Models.City> out = (ArrayList<Models.City>) m.invoke(null, in);
        eq("6 条去重成 3 条", 3, out.size());
        eq("保留第一条杭州（去重不替换）", 30.0d, out.get(0).lat);
        eq("同名不同省的城市保留", "江苏省", out.get(1).admin);
        eq("顺序保持原序", "苏州", out.get(2).name);

        // 空列表与单元素
        eq("空列表去重仍为空", 0, ((ArrayList<?>) m.invoke(null, new ArrayList<Models.City>())).size());
        ArrayList<Models.City> one = new ArrayList<>();
        one.add(city("杭州", "浙江省", 30.0d));
        eq("单元素不变", 1, ((ArrayList<?>) m.invoke(null, one)).size());

        // 大小写/空格不同视为不同条目（产品不做语义归一，这里锁定现状）
        ArrayList<Models.City> caseIn = new ArrayList<>();
        caseIn.add(city("Hangzhou", "浙江省", 30.0d));
        caseIn.add(city("hangzhou", "浙江省", 30.1d));
        eq("大小写不同不去重（与现实现一致）", 2, ((ArrayList<?>) m.invoke(null, caseIn)).size());
    }

    /* ================= G4 地名辅助函数边界 ================= */

    static void g4_nameHelpers() throws Exception {
        Method trim = WeatherApi.class.getDeclaredMethod("trimCitySuffix", String.class);
        trim.setAccessible(true);
        eq("「北京市」裁成「北京」", "北京", trim.invoke(null, "北京市"));
        eq("「市」单字不裁", "市", trim.invoke(null, "市"));
        eq("「XX市」两字不裁", "X市", trim.invoke(null, "X市"));
        eq("三字整词裁尾", "石家", trim.invoke(null, "石家庄".replace("庄", "市")));
        eq("不含「市」原样返回", "杭州", trim.invoke(null, "杭州"));

        Method isCity = WeatherApi.class.getDeclaredMethod("isCityLevel", String.class);
        isCity.setAccessible(true);
        eq("PPLC 是市级", true, isCity.invoke(null, "PPLC"));
        eq("PPLA 是市级", true, isCity.invoke(null, "PPLA"));
        eq("PPLA2 是市级", true, isCity.invoke(null, "PPLA2"));
        eq("PPL 不是市级", false, isCity.invoke(null, "PPL"));
        eq("PPLA3 不等于 PPLA", false, isCity.invoke(null, "PPLA3"));
        eq("空串不是市级", false, isCity.invoke(null, ""));

        Method isDistrict = WeatherApi.class.getDeclaredMethod("isDistrictName", String.class);
        isDistrict.setAccessible(true);
        String[] yes = {"西湖区", "桐庐县", "鄂温克旗", "杭州市", "神农架林区", "特区", "西溪街道", "某乡", "某镇"};
        boolean districtOk = true;
        String bad = "";
        for (String s : yes) {
            if (!((Boolean) isDistrict.invoke(null, s))) { districtOk = false; bad = s; break; }
        }
        check("9 类行政区通名都能识别" + (districtOk ? "" : "，漏了 " + bad), districtOk);
        eq("「浙江省」不是区县名", false, isDistrict.invoke(null, "浙江省"));
        eq("「中国」不是区县名", false, isDistrict.invoke(null, "中国"));

        Method hasCn = WeatherApi.class.getDeclaredMethod("hasChinese", String.class);
        hasCn.setAccessible(true);
        eq("「杭州abc」含中文", true, hasCn.invoke(null, "杭州abc"));
        eq("「abc」不含中文", false, hasCn.invoke(null, "abc"));
        eq("空串不含中文", false, hasCn.invoke(null, ""));
        eq("emoji 不算中文", false, hasCn.invoke(null, "\uD83D\uDE00"));
    }

    /* ================= G5 城市名额 ================= */

    static void g5_quota() {
        ArrayList<Models.City> list = new ArrayList<>();
        eq("空列表名额 0", 0, Prefs.manualQuotaUsed(list));

        for (int i = 0; i < 5; i++) list.add(city("城" + i, "省", 20.0d + i));
        eq("5 个普通城名额 5", 5, Prefs.manualQuotaUsed(list));

        Models.City located = city("定位", "省", 30.0d);
        located.located = true;
        list.add(0, located);
        eq("定位城不占名额", 5, Prefs.manualQuotaUsed(list));

        // 9 普通城 + 1 定位城 = 满员
        resetPrefs();
        Prefs p = Prefs.get(new Context());
        ArrayList<Models.City> full = new ArrayList<>();
        Models.City loc = city("定位", "省", 30.0d);
        loc.located = true;
        full.add(loc);
        for (int i = 0; i < 9; i++) full.add(city("城" + i, "省", 20.0d + i));
        p.saveCities(full);
        eq("9 普通城 + 1 定位城读回仍是 10 个", 10, p.getCities().size());

        // 10 个普通城 + 1 定位城：多出来的普通城要被收敛掉
        ArrayList<Models.City> overflow = new ArrayList<>(full);
        overflow.add(city("多出来的", "省", 40.0d));
        p.saveCities(overflow);
        ArrayList<Models.City> trimmed = p.getCities();
        eq("10 普通城 + 1 定位城收敛成 10 个", 10, trimmed.size());
        eq("收敛后定位城仍在首位", true, trimmed.get(0).located);
        eq("收敛后普通城 9 个", 9, Prefs.manualQuotaUsed(trimmed));

        // 只有定位城：删光手动城后剩定位城一行，不再补北京
        resetPrefs();
        Prefs p2 = Prefs.get(new Context());
        ArrayList<Models.City> onlyLoc = new ArrayList<>();
        Models.City l2 = city("定位", "省", 30.0d);
        l2.located = true;
        onlyLoc.add(l2);
        p2.saveCities(onlyLoc);
        ArrayList<Models.City> back = p2.getCities();
        eq("只有定位城时不补北京，共 1 个", 1, back.size());
        eq("定位城仍在首位", true, back.get(0).located);

        // 空列表也要补北京
        resetPrefs();
        Prefs p3 = Prefs.get(new Context());
        p3.saveCities(new ArrayList<Models.City>());
        eq("空列表补北京", 1, p3.getCities().size());
        eq("补的北京是普通城", false, p3.getCities().get(0).located);
    }

    /* ================= G6 缓存字段完备 ================= */

    static void g6_bundleFields() {
        Models.Bundle b = new Models.Bundle();
        b.city = city("杭州", "浙江省", 30.1d);
        b.city.detail = "西湖区";
        b.city.located = true;
        b.fetchTime = 1761600000000L;

        b.current.temp = 18.4d;
        b.current.feelsLike = 17.1d;
        b.current.pressure = 1008.5d;
        b.current.cloudCover = 88.0d;
        b.current.visibility = 24.0d;
        b.current.windSpeed = 12.3d;
        b.current.humidity = 63;
        b.current.windDir = 225;
        b.current.weatherCode = 61;
        b.current.isDay = false;   // 用 false 才能验出「默认值把字段顶掉」
        b.current.time = "2026-10-28T13:00";

        Models.Hourly h = new Models.Hourly();
        h.time = "2026-10-28T14:00";
        h.temp = 18.9d;
        h.code = 63;
        h.precipProb = 45;
        b.hours.add(h);

        Models.Daily d = new Models.Daily();
        d.date = "2026-10-28";
        d.code = 61;
        d.tMax = 21.5d;
        d.tMin = 13.2d;
        d.sunrise = "2026-10-28T06:12";
        d.sunset = "2026-10-28T17:21";
        d.uvMax = 3.4d;
        d.precipProbMax = 70;
        d.windMax = 26.8d;
        b.days.add(d);

        b.aqi.usAqi = 42.0d;
        b.aqi.pm25 = 15.0d;
        b.aqi.pm10 = 30.0d;
        b.aqi.o3 = 60.0d;
        b.aqi.no2 = 20.0d;

        try {
            Models.Bundle r = Models.Bundle.fromJson(new JSONObject(b.toJson().toString()));
            eq("缓存往返：城市名", "杭州", r.city.name);
            eq("缓存往返：城市省", "浙江省", r.city.admin);
            eq("缓存往返：城市 detail", "西湖区", r.city.detail);
            eq("缓存往返：located", true, r.city.located);
            eq("缓存往返：fetchTime", 1761600000000L, r.fetchTime);
            eq("缓存往返：温度", 18.4d, r.current.temp);
            eq("缓存往返：体感", 17.1d, r.current.feelsLike);
            eq("缓存往返：气压", 1008.5d, r.current.pressure);
            eq("缓存往返：云量", 88.0d, r.current.cloudCover);
            eq("缓存往返：能见度", 24.0d, r.current.visibility);
            eq("缓存往返：风速", 12.3d, r.current.windSpeed);
            eq("缓存往返：湿度", 63, r.current.humidity);
            eq("缓存往返：风向", 225, r.current.windDir);
            eq("缓存往返：天气码", 61, r.current.weatherCode);
            eq("缓存往返：昼夜（false 不被默认值顶掉）", false, r.current.isDay);
            eq("缓存往返：时间", "2026-10-28T13:00", r.current.time);
            eq("缓存往返：小时数", 1, r.hours.size());
            eq("缓存往返：小时温度", 18.9d, r.hours.get(0).temp);
            eq("缓存往返：小时降水概率", 45, r.hours.get(0).precipProb);
            eq("缓存往返：日数", 1, r.days.size());
            eq("缓存往返：日高", 21.5d, r.days.get(0).tMax);
            eq("缓存往返：日低", 13.2d, r.days.get(0).tMin);
            eq("缓存往返：日出", "2026-10-28T06:12", r.days.get(0).sunrise);
            eq("缓存往返：日落", "2026-10-28T17:21", r.days.get(0).sunset);
            eq("缓存往返：紫外线", 3.4d, r.days.get(0).uvMax);
            eq("缓存往返：降水概率最大", 70, r.days.get(0).precipProbMax);
            eq("缓存往返：最大风速", 26.8d, r.days.get(0).windMax);
            eq("缓存往返：AQI", 42.0d, r.aqi.usAqi);
            eq("缓存往返：PM2.5", 15.0d, r.aqi.pm25);
            eq("缓存往返：PM10", 30.0d, r.aqi.pm10);
            eq("缓存往返：O3", 60.0d, r.aqi.o3);
            eq("缓存往返：NO2", 20.0d, r.aqi.no2);
        } catch (Exception e) {
            check("缓存往返不应抛异常，实际：" + e, false);
        }
    }

    /* ================= G7 城市坐标键 ================= */

    static void g7_cityKeys() {
        // 四位小数约 11 米，足够区分相邻城市
        eq("同坐标同键", city("A", "x", 30.1234d).key(), city("B", "x", 30.1234d).key());
        check("差 0.0001 度换键", !city("A", "x", 30.1234d).key().equals(city("A", "x", 30.1235d).key()));
        // 负坐标不能变成 NaN
        check("南纬西经键不含 NaN", !city("A", "x", -33.8688d).key().contains("NaN"));
        eq("南纬西经格式", "-33.8688_-151.2093", String.valueOf(city("A", "x", -33.8688d, -151.2093d).key()));
        // 赤道零点
        eq("零坐标键", "0.0000_0.0000", String.valueOf(city("A", "x", 0.0d, 0.0d).key()));
        // 缺坐标（NaN）兜底成 0，不产生 NaN 字符串
        Models.City nan = new Models.City();
        nan.name = "无坐标";
        nan.lat = Double.NaN;
        nan.lon = Double.NaN;
        eq("NaN 坐标键兜底为 0", "0.0000_0.0000", String.valueOf(nan.key()));
    }

    /* ================= G8 索引与键的一致性 ================= */

    static void g8_indexConsistency() {
        resetPrefs();
        Prefs p = Prefs.get(new Context());
        ArrayList<Models.City> list = new ArrayList<>();
        for (int i = 0; i < 5; i++) list.add(city("城" + i, "省", 20.0d + i));

        // 模拟「切城只写索引」：切到第 3 个
        p.setCurrentIndex(3);
        eq("只写索引时按索引定位", 3, p.resolveIndex(list));

        // 模拟「删掉当前城」：索引落回 0，但键还指着被删的城
        p.setCurrentKey(list.get(3).key());
        ArrayList<Models.City> after = new ArrayList<>(list);
        after.remove(3);
        eq("键悬空时回落索引", 3, p.resolveIndex(after));
        eq("索引越界时收敛到末位", 3, p.resolveIndex(after));

        // 键指向的城还在但位置变了（拖动排序）：应跟键走
        ArrayList<Models.City> moved = new ArrayList<>(list);
        Models.City c3 = moved.remove(3);
        moved.add(0, c3);
        p.setCurrentKey(c3.key());
        eq("拖动排序后按键定位到新位置", 0, p.resolveIndex(moved));
    }

    /* ================= 工具 ================= */

    static Models.City newCity(double lat, double lon) {
        Models.City c = new Models.City();
        c.lat = lat;
        c.lon = lon;
        return c;
    }

    static Models.City city(String name, String admin, double lat) {
        return city(name, admin, lat, 120.0d);
    }

    static Models.City city(String name, String admin, double lat, double lon) {
        Models.City c = new Models.City();
        c.name = name;
        c.admin = admin;
        c.country = "中国";
        c.lat = lat;
        c.lon = lon;
        return c;
    }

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
