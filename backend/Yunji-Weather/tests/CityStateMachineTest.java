/*
 * Author: 一苇杭之 · Copyright ©2026 Lrtwjhs
 */

import java.util.*;

/**
 * 城市增删 / 定位兜底 / 首装 / 升级 状态机全景遍历。
 * 最大程度忠实照抄真实代码分支（src/com/lumina/weather/{MainActivity,Prefs,CityActivity}.java）。
 *
 * 模型覆盖：
 *  - Prefs.getCities：bootstrapped 标志、定位城不变量、北京首装补位、名额收敛
 *  - MainActivity：onCreate 定位启动、onActivityResult 删空分支（含 userNavigated 复位）、
 *    applyLocated 的 silent-keep 分支
 *  - CityActivity.removeCity 的 SP 副作用（含删空 finish 分支）
 *
 * 回归锚点：场景 3 咬住「删空返回 + 已主动切城 → 重新定位成功后必须 showCity 渲染天气」，
 * 回退掉 MainActivity 删空分支里的 userNavigated 复位，3b 即失败（场景 3b 为旧逻辑反证）。
 *
 * 约定：rendered = 当前主页显示的城 key（showCity 写入）。定位城 key = name + ":loc"。
 */
public class CityStateMachineTest {
    static int fail = 0;
    static void check(boolean ok, String msg) { if (!ok) { System.out.println("  FAIL " + msg); fail++; } }

    /* ============ SP 模型 ============ */
    static List<Map<String, Object>> spCities = new ArrayList<>();
    static boolean spBootstrapped = false;
    static int spCurrentIndex = 0;
    static String spCurrentKey = "";

    static Map<String, Object> mk(String name, boolean located) {
        Map<String, Object> m = new HashMap<>();
        m.put("name", name);
        m.put("located", located);
        m.put("key", name + (located ? ":loc" : ""));
        return m;
    }
    static String keyOf(String name, boolean located) { return name + (located ? ":loc" : ""); }

    /** 忠实照抄 Prefs.getCities */
    static List<Map<String, Object>> prefsGetCities() {
        List<Map<String, Object>> list = new ArrayList<>();
        for (Map<String, Object> c : spCities) list.add(new HashMap<>(c));
        boolean changed = false;
        int locatedAt = -1;
        for (int i = 0; i < list.size(); i++) {
            if (!(Boolean) list.get(i).get("located")) continue;
            if (locatedAt < 0) locatedAt = i;
            else { list.get(i).put("located", false); changed = true; }
        }
        if (locatedAt > 0) { list.add(0, list.remove(locatedAt)); changed = true; }
        if (!spBootstrapped) {
            spBootstrapped = true;
            if (list.isEmpty()) { list.add(mk("北京", false)); changed = true; }
        }
        while (manualQuotaUsed(list) > 9) {
            int i2 = -1;
            for (int i3 = list.size() - 1; i3 >= 0; i3--) {
                if (!(Boolean) list.get(i3).get("located")) { i2 = i3; break; }
            }
            if (i2 < 0) break;
            list.remove(i2); changed = true;
        }
        if (changed) { spCities = new ArrayList<>(list); }
        return list;
    }
    static int manualQuotaUsed(List<Map<String, Object>> list) {
        int n = list.size();
        for (Map<String, Object> c : list) if ((Boolean) c.get("located")) n--;
        return n;
    }
    static void saveCities(List<Map<String, Object>> list) { spCities = new ArrayList<>(list); }

    /* ============ MainActivity 模型 ============ */
    static List<Map<String, Object>> cities = new ArrayList<>();
    static int index = 0;
    static boolean userNavigated = false;
    static boolean emptyMode = false;
    static boolean locateBusy = false;
    static int locateHereCount = 0;
    static int showCityCount = 0;
    static String rendered = null;          // 当前显示的城 key

    static void showCity() {
        showCityCount++;
        emptyMode = false;
        if (cities.isEmpty()) { showEmptyState(); return; }
        if (index < 0 || index >= cities.size()) index = 0;
        rendered = (String) cities.get(index).get("key");
    }
    static void showEmptyState() {
        emptyMode = true;
        // 真实 showEmptyState 不写 rendered（停在「正在定位你的城市…」）
    }
    static void locateHere() {
        if (locateBusy) return;          // 重入守卫
        locateBusy = true;
        locateHereCount++;
    }
    static void endLocateUi() { locateBusy = false; }

    /** 忠实照抄 applyLocatedInner 的 silent-keep 分支 */
    static void applyLocated(Map<String, Object> city, boolean manual) {
        cities = prefsGetCities();
        int i = -1;
        for (int i2 = 0; i2 < cities.size(); i2++) {
            if ((Boolean) cities.get(i2).get("located")) { i = i2; break; }
        }
        boolean zExisted = i >= 0;
        Map<String, Object> cityOld;
        if (zExisted) {
            cityOld = cities.get(i);
            cities.set(i, city);
        } else {
            cityOld = null;
            cities.add(0, city);
        }
        saveCities(cities);
        // 静默保位分支：!manual && (zExisted || userNavigated)
        if (!manual && (zExisted || userNavigated)) {
            boolean onLocatedPage = index == 0 && (Boolean) cities.get(0).get("located");
            if (onLocatedPage && cityOld != null) {
                showCity();
            }
            if (onLocatedPage) {
                return;   // 只写城名 + 提示，不调用 showCity
            }
            return;
        }
        if (zExisted && i != 0) { cities.remove(i); cities.add(0, city); saveCities(cities); }
        index = 0;
        spCurrentIndex = 0;
        spCurrentKey = (String) city.get("key");
        showCity();
    }

    /** 忠实照抄 onActivityResult 的删空分支（修复后：复位 userNavigated） */
    static void onActivityResultEmpty() {
        cities = prefsGetCities();      // 真实 onActivityResult 开头先重载 cities
        if (cities.isEmpty()) {
            index = 0;
            showCity();
            userNavigated = false;      // 修复：回到空态即视为未主动切城
            if (locateBusy) endLocateUi();
            locateHere();
            return;
        }
    }
    /** 旧逻辑（不复位 userNavigated），仅用于场景 3b 反证 bug 确实存在 */
    static void onActivityResultEmptyLegacy() {
        cities = prefsGetCities();
        if (cities.isEmpty()) {
            index = 0;
            showCity();
            if (locateBusy) endLocateUi();
            locateHere();
            return;
        }
    }

    /* ============ CityActivity.removeCity 的 SP 副作用模型 ============ */
    static void removeCity(int i) {
        Map<String, Object> removed = spCities.remove(i);
        if (spCities.isEmpty()) {
            spCurrentIndex = 0;
            spCurrentKey = "";
            saveCities(spCities);
            return;                      // 对应 finish()
        }
        int cur = spCurrentIndex;
        if (i < cur) cur--;
        if (cur < 0 || cur >= spCities.size()) cur = 0;
        spCurrentIndex = cur;
        if (spCurrentKey.equals(removed.get("key"))) {
            spCurrentKey = (String) spCities.get(cur).get("key");
        }
        saveCities(spCities);
    }

    static void resetAll() {
        spCities = new ArrayList<>(); spBootstrapped = false; spCurrentIndex = 0; spCurrentKey = "";
        cities = new ArrayList<>(); index = 0; userNavigated = false; emptyMode = false;
        locateBusy = false; locateHereCount = 0; showCityCount = 0; rendered = null;
    }

    static int resolveIndex() {
        if (cities.isEmpty()) return 0;
        if (spCurrentKey != null && !spCurrentKey.isEmpty()) {
            for (int i = 0; i < cities.size(); i++)
                if (cities.get(i).get("key").equals(spCurrentKey)) return i;
        }
        int ci = spCurrentIndex >= 0 ? spCurrentIndex : 0;
        return ci > cities.size() - 1 ? cities.size() - 1 : ci;
    }

    /* ============ 场景 ============ */
    public static void main(String[] a) {
        /* 场景 1：首装（全新 SP）→ 北京补位 + 自动定位成功 → 显示定位城 */
        System.out.println("[1] 首装：北京补位 + 定位成功");
        resetAll();
        cities = prefsGetCities();
        check(cities.size() == 1 && "北京".equals(cities.get(0).get("name")),
                "1a 首装应补一个北京，实际 " + cities);
        showEmptyState();
        locateHere();
        applyLocated(mk("罗店镇", true), false);
        check(cities.get(0).get("key").equals(keyOf("罗店镇", true)), "1b 定位城应置顶");
        check(rendered != null && rendered.equals(keyOf("罗店镇", true)),
                "1c 应显示定位城，实际 rendered=" + rendered);
        check(!emptyMode, "1d 不应停在空态");

        /* 场景 2：首装定位失败 → 兜底显示北京，不卡死 */
        System.out.println("[2] 首装定位失败 → 兜底北京");
        resetAll();
        cities = prefsGetCities();
        showEmptyState();
        endLocateUi();
        if (!cities.isEmpty()) rendered = (String) cities.get(0).get("key");
        check(rendered.equals(keyOf("北京", false)), "2a 定位失败应兜底显示北京，实际 " + rendered);

        /* 场景 3：删光（含定位城）+ 已主动切过城 → 修复后重新定位必须渲染天气（回归锚点） */
        System.out.println("[3] 删光含定位城 + 已主动切过城 → 修复后正常渲染");
        resetAll();
        cities = prefsGetCities();
        applyLocated(mk("罗店镇", true), false);
        removeCity(0); removeCity(0);
        userNavigated = true;
        onActivityResultEmpty();                   // 修复版（复位 userNavigated）
        check(locateHereCount >= 1, "3a 删空应重新发起定位");
        applyLocated(mk("新定位", true), false);
        check(rendered != null && rendered.equals(keyOf("新定位", true)),
                "3b 重新定位后主页应显示新定位城，实际 rendered=" + rendered);

        /* 场景 3b：旧逻辑反证——不复位 userNavigated 时，定位成功却仍停在旧城（证明 bug 存在） */
        System.out.println("[3b] 旧逻辑反证：不复位时定位成功仍不渲染");
        resetAll();
        cities = prefsGetCities();
        applyLocated(mk("罗店镇", true), false);
        removeCity(0); removeCity(0);
        userNavigated = true;
        onActivityResultEmptyLegacy();             // 旧逻辑（不复位）
        applyLocated(mk("新定位", true), false);
        check(rendered == null || !rendered.equals(keyOf("新定位", true)),
                "3b-1 旧逻辑下 rendered 不应更新为新定位城（反证成立），rendered=" + rendered);

        /* 场景 4：删光（含定位城）+ 未主动切城 → 重新定位正常 */
        System.out.println("[4] 删光含定位城 + 未主动切城 → 重新定位正常");
        resetAll();
        cities = prefsGetCities();
        applyLocated(mk("罗店镇", true), false);
        removeCity(0); removeCity(0);
        userNavigated = false;
        onActivityResultEmpty();
        applyLocated(mk("新定位", true), false);
        check(rendered != null && rendered.equals(keyOf("新定位", true)),
                "4a 应显示新定位城，实际 " + rendered);

        /* 场景 5：升级迁移（已有数据，无 bootstrapped）→ 不补北京 */
        System.out.println("[5] 升级迁移：有数据不补北京");
        resetAll();
        spCities.add(mk("上海", false)); spCities.add(mk("广州", false));
        cities = prefsGetCities();
        boolean hasBJ = false;
        for (Map<String, Object> c : cities) if ("北京".equals(c.get("name"))) hasBJ = true;
        check(!hasBJ, "5a 升级有数据不应补北京，实际 " + cities);
        check(cities.size() == 2, "5b 应保持原 2 城");

        /* 场景 6：北京只补一次（删光后不再补） */
        System.out.println("[6] 北京仅首装补一次");
        resetAll();
        cities = prefsGetCities();
        check(cities.size() == 1, "6a 首装 1 城（北京）");
        spCities.clear();
        cities = prefsGetCities();
        check(cities.isEmpty(), "6b 删光后不应再补北京，实际 " + cities);

        /* 场景 7：删当前手动城后重进主页，索引不悬空 */
        System.out.println("[7] 删当前手动城 → 索引对齐");
        resetAll();
        spCities.add(mk("罗店镇", true));
        spCities.add(mk("上海", false));
        spCities.add(mk("北京", false));
        cities = prefsGetCities();
        index = 1; spCurrentIndex = 1; spCurrentKey = keyOf("上海", false);
        userNavigated = true;
        removeCity(1);
        cities = prefsGetCities();
        int ri = resolveIndex();
        check(ri >= 0 && ri < cities.size(), "7a 重进后索引有效，ri=" + ri + " size=" + cities.size());
        check(!cities.get(ri).get("key").equals(keyOf("上海", false)), "7b 不应落到已删的上海");

        /* 场景 8：删定位城、保留手动城 → 无定位城，重新进主页不崩 */
        System.out.println("[8] 删定位城、留手动城");
        resetAll();
        spCities.add(mk("罗店镇", true));
        spCities.add(mk("上海", false));
        cities = prefsGetCities();
        removeCity(0);
        cities = prefsGetCities();
        boolean anyLoc = false;
        for (Map<String, Object> c : cities) if ((Boolean) c.get("located")) anyLoc = true;
        check(!anyLoc && cities.size() == 1, "8a 删定位城后应只剩手动城，实际 " + cities);

        /* 场景 9：重入守卫——定位挂起时再调 locateHere 被吞 */
        System.out.println("[9] 重入守卫");
        resetAll();
        locateHere();
        int n = locateHereCount;
        locateHere();
        check(locateHereCount == n, "9a 守卫应吞掉重复定位");

        /* 场景 10：多定位城收敛（老版本脏数据）→ 保留第一个，其余降级为普通城 */
        System.out.println("[10] 多定位城收敛");
        resetAll();
        spBootstrapped = true;   // 跳过首装补北京
        spCities.add(mk("罗店镇", true));
        spCities.add(mk("上海", true));
        spCities.add(mk("北京", false));
        cities = prefsGetCities();
        int locCount = 0;
        for (Map<String, Object> c : cities) if ((Boolean) c.get("located")) locCount++;
        check(locCount == 1, "10a 多定位城应收敛为 1 个，实际 " + locCount);
        check((Boolean) cities.get(0).get("located"), "10b 唯一定位城应在首位");

        /* 场景 11：定位城被拖到非首位（SP 里 located 不在 0 位）→ 挪回首位 */
        System.out.println("[11] 定位城拖回首位");
        resetAll();
        spBootstrapped = true;
        spCities.add(mk("上海", false));
        spCities.add(mk("罗店镇", true));
        cities = prefsGetCities();
        check((Boolean) cities.get(0).get("located") && "罗店镇".equals(cities.get(0).get("name")),
                "11a 定位城应挪回首位，实际 " + cities);

        /* 场景 12：普通城超 9 个名额 → 从末尾删 */
        System.out.println("[12] 普通城超名额收敛");
        resetAll();
        spBootstrapped = true;
        spCities.add(mk("罗店镇", true));
        for (int i = 1; i <= 10; i++) spCities.add(mk("城" + i, false));
        cities = prefsGetCities();
        check(manualQuotaUsed(cities) <= 9, "12a 手动城名额应 ≤9，实际 " + manualQuotaUsed(cities));
        check(cities.size() <= 10, "12b 总数应 ≤10，实际 " + cities.size());

        /* 场景 13：脏数据组合——多定位城 + 定位城非首位 + 超名额 */
        System.out.println("[13] 脏数据组合收敛");
        resetAll();
        spBootstrapped = true;
        spCities.add(mk("上海", false));
        spCities.add(mk("罗店镇", true));
        spCities.add(mk("深圳", true));
        for (int i = 1; i <= 10; i++) spCities.add(mk("城" + i, false));
        cities = prefsGetCities();
        int lc = 0;
        for (Map<String, Object> c : cities) if ((Boolean) c.get("located")) lc++;
        check(lc == 1, "13a 多定位城收敛为 1");
        check((Boolean) cities.get(0).get("located"), "13b 定位城在首位");
        check(manualQuotaUsed(cities) <= 9, "13c 手动名额 ≤9，实际 " + manualQuotaUsed(cities));

        System.out.println(fail == 0 ? "ALL PASS" : "FAILED " + fail);
    }
}
