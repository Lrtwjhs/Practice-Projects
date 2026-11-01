/*
 * Author: 一苇杭之 · Copyright ©2026 Lrtwjhs
 */

import java.util.*;

/**
 * 云霁天气交互状态机压测：把 MainActivity/CityActivity 的核心逻辑按当前源码建模，
 * 随机事件序列驱动，断言不变量。spinCount/switching/emptyMode/名额/定位城唯一性全部覆盖。
 */
public class StressTest {
    static int fail = 0;
    static String failSeq = "";

    static class City { String name; boolean located; City(String n, boolean l){name=n;located=l;} String key(){ return name; } }

    /* ---- 状态（对照源码字段） ---- */
    static List<City> cities = new ArrayList<>();
    static int index = 0;
    static boolean loading = false;      // 天气请求进行中
    static boolean locating = false;     // 定位进行中
    static boolean switching = false;    // 平移动画进行中
    static int spinCount = 0;
    static boolean emptyMode = false;
    static boolean placeholder = false;
    static boolean bootstrapped = false; // SP
    static String currentKey = "";
    static boolean hasLastBundle = false; // lastBundle 非空
    static String lastBundleCity = null;
    static City pendingLocated = null;   // switching 期间延后的定位结果
    static boolean pendingManual = false;
    static List<City> searchPool = new ArrayList<>();

    static void fail(String msg, String seq) {
        if (fail < 5) System.out.println("  FAIL: " + msg + "\n  序列: " + seq);
        fail++;
    }

    static void assertInvariants(String seq) {
        if (spinCount < 0) fail("spinCount<0", seq);
        if (!loading && !locating && spinCount != 0) fail("无进行中任务但 spinCount=" + spinCount, seq);
        if (loading || locating) { if (spinCount < 1) fail("任务进行中但 spinCount=0", seq); }
        if (cities.isEmpty()) {
            if (index != 0) fail("空列表 index!=0", seq);
        } else if (index < 0 || index >= cities.size()) fail("index=" + index + " 越界 size=" + cities.size(), seq);
        if (cities.size() > 10) fail("总数>10", seq);
        int manual = 0, locCount = 0, locAt = -1;
        for (int i = 0; i < cities.size(); i++) {
            if (cities.get(i).located) { locCount++; locAt = i; } else manual++;
        }
        if (manual > 9) fail("手动城>9", seq);
        if (locCount > 1) fail("定位城不唯一", seq);
        if (locCount == 1 && locAt != 0) fail("定位城不在首位", seq);
        if (emptyMode && !placeholder) fail("emptyMode 但非占位", seq);
        if (!cities.isEmpty() && currentKey.isEmpty() && !emptyMode) fail("非空列表 currentKey 为空", seq);
        if (cities.isEmpty() && !currentKey.isEmpty()) fail("空列表 currentKey 非空", seq);
        boolean keyFound = false;
        for (City c : cities) if (c.key().equals(currentKey)) keyFound = true;
        if (!cities.isEmpty() && !emptyMode && !keyFound && !currentKey.isEmpty()) fail("currentKey 不在列表: " + currentKey, seq);
    }

    /* ---- getCities（对照 Prefs） ---- */
    static List<City> getCities() {
        // 模型直接复用 cities（源码读 SP 后经保底/截断）；这里模拟保底与截断
        List<City> list = new ArrayList<>(cities);
        if (list.isEmpty() && !bootstrapped) {
            list.add(new City("北京", false));
            bootstrapped = true;
        }
        while (list.size() > 10) list.remove(list.size() - 1);
        cities = list;
        return list;
    }

    /* ---- showCity ---- */
    static void showCity(String seq) {
        emptyMode = false;
        if (cities.isEmpty()) { showEmptyState(seq); return; }
        if (index < 0 || index >= cities.size()) index = 0;
        City city = cities.get(index);
        hasLastBundle = true; lastBundleCity = city.key(); placeholder = false;
        refresh(true, seq);
    }

    static void showEmptyState(String seq) {
        emptyMode = true; placeholder = true; hasLastBundle = false; lastBundleCity = null;
    }

    /* ---- refresh ---- */
    static void refresh(boolean z, String seq) {
        if (emptyMode) return;
        if (cities.isEmpty() || index < 0 || index >= cities.size()) return;
        if (!loading) {
            loading = true;
            if (z) beginSpin(seq);
            // 请求挂起：由 REFRESH_OK/FAIL 事件收尾
        }
    }

    static void beginSpin(String seq) { spinCount++; }
    static void endSpin(String seq) {
        spinCount = Math.max(0, spinCount - 1);
        if (spinCount == 0) { /* stopSpin */ }
    }

    /* ---- locateHere 回调 ---- */
    static void endLocateUi(String seq) { endSpin(seq); }

    static void applyLocated(City city, boolean manual, String seq) {
        if (switching) { pendingLocated = city; pendingManual = manual; return; }
        doApplyLocated(city, manual, seq);
    }
    static void doApplyLocated(City city, boolean manual, String seq) {
        getCities();
        int i = -1;
        for (int k = 0; k < cities.size(); k++) if (cities.get(k).located) { i = k; break; }
        boolean existed = i >= 0;
        City old = null;
        if (existed) { old = cities.get(i); cities.set(i, city); }
        else cities.add(0, city);
        if (old != null && !old.key().equals(city.key())) { /* 清旧缓存 */ }
        if (!manual && existed) {
            if (!city.key().equals(old.key()) && currentKey.equals(old.key())) {
                currentKey = city.key();
            }
            if (index == 0 && hasLastBundle && lastBundleCity != null && lastBundleCity.equals(old.key())) {
                showCity(seq);
            }
            return;
        }
        index = 0; currentKey = city.key();
        hasLastBundle = false; lastBundleCity = null;
        showCity(seq);
    }

    /* ---- switchCity / transitionTo ---- */
    static void switchCity(int dir, String seq) {
        if (cities.size() <= 1 || switching) return;
        index = ((index + dir) + cities.size()) % cities.size();
        applyIndex(index, seq);
        switching = true;
        showCity(seq);
    }
    static void switchEnd(String seq) {
        switching = false;
        if (pendingLocated != null) { City c = pendingLocated; boolean m = pendingManual; pendingLocated = null; doApplyLocated(c, m, seq); }
    }
    static void applyIndex(int i, String seq) {
        index = i;
        currentKey = cities.get(i).key();
    }

    /* ---- onActivityResult ---- */
    static void onActivityOk(String seq) {
        int old = index;
        String oldKey = (old >= 0 && old < cities.size()) ? cities.get(old).key() : null;
        getCities();
        if (cities.isEmpty()) { index = 0; showCity(seq); return; }
        // resolveIndex
        int r = 0;
        if (!currentKey.isEmpty()) {
            for (int i = 0; i < cities.size(); i++) if (cities.get(i).key().equals(currentKey)) { r = i; break; }
        } else { /* currentIndex clamp */ }
        if (oldKey != null && !oldKey.equals(cities.get(r).key())) {
            // transitionTo
            if (switching) { applyIndex(r, seq); showCity(seq); return; }
            applyIndex(r, seq);
            switching = true;
            showCity(seq);
        } else {
            index = r;
            currentKey = cities.get(r).key();   // 返回时 currentKey 与显示的城对齐
            showCity(seq);
        }
    }

    /* ---- 城市页操作 ---- */
    static void addCity(City city, String seq) {
        int manual = 0;
        for (City c : cities) if (!c.located) manual++;
        if (manual >= 9) return;
        for (City c : cities) if (c.key().equals(city.key())) return;
        cities.add(city);
        // 新行为：添加后留在添加页、不切当前城；这里的返回模拟用户随后手动回主页
        onActivityOk(seq);
    }
    static void removeCity(int i, String seq) {
        if (i < 0 || i >= cities.size()) return;
        cities.remove(i);
        if (cities.isEmpty()) { currentKey = ""; onActivityOk(seq); return; }
        int cur = 0;
        for (int k = 0; k < cities.size(); k++) if (cities.get(k).key().equals(currentKey)) { cur = k; break; }
        if (i < cur) cur--;
        if (cur < 0 || cur >= cities.size()) cur = 0;
        currentKey = cities.get(cur).key();
        onActivityOk(seq);
    }
    static void drag(int from, int to, String seq) {
        if (from <= 0 || to <= 0 || from >= cities.size() || to >= cities.size() || from == to) return;
        if (cities.get(0).located) { /* 首位固定，from>=1 已保证 */ }
        City c = cities.remove(from);
        cities.add(to, c);
    }

    /* ---- 随机压测 ---- */
    public static void main(String[] a) {
        int runs = 8000;
        Random rnd = new Random(System.currentTimeMillis());
        String[] names = {"上海","广州","深圳","成都","武汉","西安","南京","重庆","天津","苏州","郑州","长沙"};
        for (int run = 0; run < runs; run++) {
            // 复位
            cities = new ArrayList<>(); index = 0; loading = false; locating = false; switching = false;
            spinCount = 0; emptyMode = false; placeholder = false; bootstrapped = (run % 5 != 0);
            currentKey = ""; hasLastBundle = false; lastBundleCity = null; pendingLocated = null;
            searchPool = new ArrayList<>();
            for (String n : names) searchPool.add(new City(n, false));

            StringBuilder seq = new StringBuilder();
            // 启动
            getCities();
            boolean hasLocated = false;
            index = 0;
            for (int i = 0; i < cities.size(); i++) if (cities.get(i).located) { index = i; hasLocated = true; break; }
            if (hasLocated) showCity(seq.toString()); else showEmptyState(seq.toString());
            locating = true; beginSpin(seq.toString());
            assertInvariants("[launch]");

            int steps = 50;
            for (int s = 0; s < steps; s++) {
                int ev = rnd.nextInt(100);
                String tag = "[run" + run + " step" + s + " ev" + ev + "]";
                if (ev < 18 && locating) {
                    // 定位回调成功
                    City loc = new City("定位城" + (rnd.nextInt(3)), true);
                    locating = false; endLocateUi(seq.toString());
                    applyLocated(loc, rnd.nextInt(4) == 0, seq.toString());
                    seq.append("LOCATE_OK ");
                } else if (ev < 26 && locating) {
                    locating = false; endLocateUi(seq.toString());
                    seq.append("LOCATE_FAIL ");
                } else if (ev < 46 && loading) {
                    // 天气回调
                    loading = false; endSpin(seq.toString());
                    if (!cities.isEmpty()) { placeholder = false; emptyMode = false; hasLastBundle = true; lastBundleCity = cities.get(Math.min(index, cities.size()-1)).key(); }
                    seq.append("REFRESH_OK ");
                } else if (ev < 52 && loading) {
                    loading = false; endSpin(seq.toString());
                    seq.append("REFRESH_FAIL ");
                } else if (ev < 62) {
                    switchCity(rnd.nextBoolean() ? 1 : -1, seq.toString());
                    seq.append("SWIPE ");
                } else if (ev < 68) {
                    if (rnd.nextInt(3) == 0) { if (!locating) { locating = true; beginSpin(seq.toString()); } seq.append("LOCATE_MANUAL "); }
                    else { refresh(true, seq.toString()); seq.append("TAP_REFRESH "); }
                } else if (ev < 76) {
                    addCity(new City(names[rnd.nextInt(names.length)], false), seq.toString());
                    seq.append("ADD ");
                } else if (ev < 84 && !cities.isEmpty()) {
                    removeCity(rnd.nextInt(cities.size()), seq.toString());
                    seq.append("REMOVE ");
                } else if (ev < 92) {
                    drag(1 + rnd.nextInt(Math.max(1, cities.size() - 1)), 1 + rnd.nextInt(Math.max(1, cities.size() - 1)), seq.toString());
                    seq.append("DRAG ");
                } else if (switching) {
                    switchEnd(seq.toString());
                    seq.append("SWITCH_END ");
                } else if (ev < 97) {
                    // 软刷新 tick（不碰 spin）
                    seq.append("TICK ");
                } else {
                    // 用户手动点定位图标（manual 路径已在 68 分支，这里重复定位覆盖）
                    if (!locating) { locating = true; beginSpin(seq.toString()); seq.append("LOCATE_MANUAL "); }
                }
                assertInvariants(tag + " " + seq);
            }
            // 收尾：所有挂起回调必须能干净结束
            int guard = 0;
            while ((loading || locating || switching || pendingLocated != null) && guard++ < 50) {
                if (switching) { switchEnd("[end]"); continue; }
                if (loading) { loading = false; endSpin("[end]"); continue; }
                if (locating) { locating = false; endLocateUi("[end]"); continue; }
            }
            assertInvariants("[drain run" + run + "]");
            if (!loading && !locating && !switching && spinCount != 0) fail("收尾后 spinCount=" + spinCount, "[drain run" + run + "]");
        }
        System.out.println(fail == 0 ? "压测 " + runs + " 轮 × 30 事件 ALL PASS" : "FAILED " + fail);
    }
}
