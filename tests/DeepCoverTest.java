/*
 * Author: 一苇杭之 · Copyright ©2026 Lrtwjhs
 */

import java.util.*;

/**
 * 深度覆盖测试：针对本轮改动（拖动落位 / 定位回退兜底 / 添加留页 / 首屏状态）
 * 做穷举 + 500 轮随机混合事件压测，断言 10 条不变量。
 * 模型严格照抄 MainActivity / CityActivity / Prefs 的真实分支与赋值顺序。
 */
public class DeepCoverTest {
    static int fail = 0;
    static int checks = 0;

    static class City {
        String name; boolean located;
        City(String n, boolean l) { name = n; located = l; }
        String key() { return name; }
        public String toString() { return name + (located ? "*" : ""); }
    }

    /* ---- Prefs ---- */
    static final int MAX_CITIES = 10;
    static List<City> cities = new ArrayList<>();
    static String currentKey = "";
    static int currentIndex = 0;
    static boolean bootstrapped = false;

    static List<City> getCities() {
        List<City> list = new ArrayList<>(cities);
        if (!bootstrapped) {
            bootstrapped = true;
            if (list.isEmpty()) list.add(new City("北京", false));
        }
        while (manualQuotaUsed(list) > MAX_CITIES - 1) {
            int i2 = -1;
            for (int i3 = list.size() - 1; i3 >= 0; i3--) if (!list.get(i3).located) { i2 = i3; break; }
            if (i2 < 0) break;
            list.remove(i2);
        }
        if (list.size() > MAX_CITIES) list = new ArrayList<>(list.subList(0, MAX_CITIES));
        cities = list;
        return list;
    }
    static int manualQuotaUsed(List<City> list) {
        int n = list.size();
        for (City c : list) if (c.located) n--;
        return n;
    }
    static int resolveIndex() {
        if (cities.isEmpty()) return 0;
        if (currentKey != null && !currentKey.isEmpty())
            for (int i = 0; i < cities.size(); i++) if (cities.get(i).key().equals(currentKey)) return i;
        int i2 = currentIndex >= 0 ? currentIndex : 0;
        return i2 > cities.size() - 1 ? cities.size() - 1 : i2;
    }

    /* ---- MainActivity 状态 ---- */
    static int index = 0;
    static boolean userNavigated = false;
    static boolean locateBusy = false;
    static boolean switching = false;
    static boolean emptyMode = false;
    static int spinCount = 0;

    /* ---- 不变量 ---- */
    static void check(boolean ok, String msg) {
        checks++;
        if (!ok) { System.out.println("  FAIL " + msg); fail++; }
    }
    static void assertInvariants(String tag) {
        int locatedCount = 0, locatedAt = -1;
        for (int i = 0; i < cities.size(); i++) if (cities.get(i).located) { locatedCount++; locatedAt = i; }
        check(locatedCount <= 1, tag + " 定位城应最多 1 个，实际 " + locatedCount + " " + cities);
        if (locatedCount == 1) check(locatedAt == 0, tag + " 定位城应在首位，实际在 " + locatedAt + " " + cities);
        check(manualQuotaUsed(cities) <= MAX_CITIES - 1, tag + " 手动城应 ≤9，实际 " + manualQuotaUsed(cities) + " " + cities);
        check(cities.size() <= MAX_CITIES, tag + " 总数应 ≤10，实际 " + cities.size());
        check(!cities.isEmpty() || currentKey.isEmpty(), tag + " 空列表时 currentKey 也应为空");
        if (!currentKey.isEmpty() && !cities.isEmpty()) {
            boolean found = false;
            for (City c : cities) if (c.key().equals(currentKey)) { found = true; break; }
            check(found, tag + " currentKey 悬空：" + currentKey + " 不在 " + cities);
        }
        check(spinCount >= 0, tag + " 转圈计数不应为负，实际 " + spinCount);
        Set<String> names = new HashSet<>();
        boolean dup = false;
        for (City c : cities) if (!names.add(c.name)) dup = true;
        check(!dup, tag + " 城市名不应重复：" + cities);
    }

    /* ---- 操作：照抄真实代码 ---- */

    /** 拖动落位：真实代码 startDrag 拒绝定位城行，target 受 first 约束，松手 remove+insert */
    static void drag(int from, int to) {
        if (from < 0 || from >= cities.size()) return;
        if (from == 0 && cities.get(0).located) return;          // 定位城固定不可拖
        int first = cities.get(0).located ? 1 : 0;
        if (to < first) to = first;
        if (to > cities.size() - 1) to = cities.size() - 1;
        if (from == to) return;
        City c = cities.remove(from);
        cities.add(to, c);
        // 真实 endDrag 不调 getCities：拖动只重排、不改数量，名额收敛只发生在加载时
    }

    /** 添加：留页、不切当前城 */
    static void addCity(City city) {
        if (manualQuotaUsed(cities) >= MAX_CITIES - 1) return;
        for (City c : cities) if (c.key().equals(city.key())) return;
        cities.add(city);
        // 真实 addCity 同样是 saveCities，不触发 getCities 的收敛
    }

    /** 从城市页返回：onActivityResult，直落分支补 currentKey 对齐 */
    static void back() {
        int i3 = index;
        String oldKey = (i3 >= 0 && i3 < cities.size()) ? cities.get(i3).key() : null;
        getCities();
        if (cities.isEmpty()) { index = 0; showCity(); return; }
        int r = resolveIndex();
        if (oldKey != null && !oldKey.equals(cities.get(r).key())) {
            userNavigated = true; index = r; currentIndex = r; currentKey = cities.get(r).key();
            showCity();
            return;
        }
        index = r;
        userNavigated = true;
        currentKey = cities.get(r).key();
        showCity();
    }

    static void showCity() {
        emptyMode = false;
        if (cities.isEmpty()) { emptyMode = true; return; }
        if (index < 0 || index >= cities.size()) index = 0;
        currentKey = cities.get(index).key();
    }

    /** 定位全流程：重入守卫 → beginSpin → 反查（成功/兜底）或拿不到坐标 → applyLocated */
    static void locate(City city, boolean manual, boolean gpsOk) {
        if (locateBusy) return;
        locateBusy = true;
        spinCount++;                                   // beginSpin
        if (!gpsOk) {                                  // 3 秒内没拿到坐标
            locateBusy = false;
            spinCount = Math.max(0, spinCount - 1);    // endLocateUi
            return;                                    // manual 时仅 toast，不改数据
        }
        locateBusy = false;
        spinCount = Math.max(0, spinCount - 1);        // endLocateUi
        applyLocated(city, manual);
    }

    /** applyLocated：照抄真实分支（含静默保位与强切） */
    static void applyLocated(City city, boolean manual) {
        getCities();
        int i = -1;
        for (int k = 0; k < cities.size(); k++) if (cities.get(k).located) { i = k; break; }
        boolean zExisted = i >= 0;
        City cityOld = null;
        if (zExisted) {
            cityOld = cities.get(i);
            cities.set(i, city);                       // 定位城恒在首位，原位更新
        } else {
            // 照抄真实代码：无定位城时无条件置顶入列（静默分支也保留，定位结果不能丢）
            cities.add(0, city);
        }
        if (!manual && (zExisted || userNavigated)) {
            // 静默：定位城原位更新，currentKey 若指着旧定位城要跟上
            if (cityOld != null && !cityOld.key().equals(city.key()) && currentKey.equals(cityOld.key())) {
                currentKey = city.key();
            }
            showCity();
            return;
        }
        // 照抄真实代码：这里只有 if (zExisted && i != 0)，无 else——
        // 定位城在前面的 else 分支已置顶入列，此处不能重复添加
        if (zExisted && i != 0) {
            cities.remove(i);
            cities.add(0, city);
        }
        index = 0;
        currentIndex = 0;
        currentKey = city.key();
        showCity();
    }

    static void removeCity(int i) {
        if (i < 0 || i >= cities.size()) return;
        String removedKey = cities.get(i).key();
        cities.remove(i);
        if (cities.isEmpty()) { currentKey = ""; currentIndex = 0; index = 0; showCity(); return; }
        int cur = 0;
        for (int k = 0; k < cities.size(); k++) if (cities.get(k).key().equals(currentKey)) { cur = k; break; }
        if (i < cur) cur--;
        if (!removedKey.equals(currentKey)) { /* 删的不是当前城，按新长度兜底 */ }
        if (cur < 0 || cur >= cities.size()) cur = 0;
        index = cur;
        currentKey = cities.get(cur).key();
        currentIndex = cur;
        showCity();
    }

    /* ---------- 场景构造 ---------- */
    static void setup(int n, boolean hasLoc) {
        cities = new ArrayList<>();
        bootstrapped = true;   // 已初始化用户：getCities 只做名额收敛，不补北京
        if (hasLoc && n > 0) { cities.add(new City("定位城", true)); }
        for (int k = (hasLoc && n > 0 ? 1 : 0); k < n; k++) cities.add(new City("城" + k, false));
        currentKey = cities.isEmpty() ? "" : cities.get(0).key();
        currentIndex = 0; index = 0;
        userNavigated = false; locateBusy = false; switching = false;
        spinCount = 0; emptyMode = false;
        getCities();
    }

    /* ================= 穷举 A：拖动落位 ================= */
    static void exhaustiveDrag() {
        int cases = 0;
        for (int n = 2; n <= MAX_CITIES; n++) {
            for (int hasLoc = 0; hasLoc < 2; hasLoc++) {
                for (int from = 0; from < n; from++) {
                    for (int to = 0; to < n; to++) {
                        if (from == to) continue;
                        setup(n, hasLoc == 1);
                        List<String> before = keys();
                        int sizeBefore = cities.size();
                        drag(from, to);
                        cases++;
                        String tag = "[拖动 n=" + n + " loc=" + (hasLoc == 1) + " " + from + "->" + to + "]";
                        assertInvariants(tag);
                        List<String> after = keys();
                        // 元素集合不变（排序重排不得丢/重）
                        Collections.sort(before); Collections.sort(after);
                        check(before.equals(after), tag + " 拖动不应增删元素：前 " + before + " 后 " + after);
                        check(cities.size() == sizeBefore, tag + " 拖动不应改变长度：前 " + sizeBefore + " 后 " + cities.size());
                    }
                }
            }
        }
        System.out.println("  拖动穷举 " + cases + " 组");
    }

    /* ================= 穷举 B：定位全流程 ================= */
    static void exhaustiveLocate() {
        int cases = 0;
        for (int n = 0; n <= MAX_CITIES; n++) {
            for (int hasLoc = 0; hasLoc < 2; hasLoc++) {
                for (int manual = 0; manual < 2; manual++) {
                    for (int userNav = 0; userNav < 2; userNav++) {
                        for (int gpsOk = 0; gpsOk < 2; gpsOk++) {
                            for (int reverseFail = 0; reverseFail < 2; reverseFail++) {
                                setup(n, hasLoc == 1);
                                userNavigated = userNav == 1;
                                City loc = reverseFail == 1
                                        ? new City("当前位置", true)   // 反查全失败 → 坐标兜底，仍回调
                                        : new City("新定位城", true);
                                locate(loc, manual == 1, gpsOk == 1);
                                cases++;
                                String tag = "[定位 n=" + n + " loc=" + hasLoc + " manual=" + manual
                                        + " nav=" + userNav + " gps=" + gpsOk + " revFail=" + reverseFail + "]";
                                assertInvariants(tag);
                                // 定位流程结束态：不卡 locating、转圈计数归零
                                check(!locateBusy, tag + " 定位结束应清 locateBusy");
                                check(spinCount == 0, tag + " 转圈计数应归零，实际 " + spinCount);
                                if (gpsOk == 1) {
                                    check(!cities.isEmpty(), tag + " 定位成功后列表不应为空");
                                    check(cities.get(0).located, tag + " 定位成功后首位应是定位城，实际 " + cities);
                                }
                            }
                        }
                    }
                }
            }
        }
        System.out.println("  定位穷举 " + cases + " 组");
    }

    /* ================= 穷举 C：添加与删除 ================= */
    static void exhaustiveAddRemove() {
        int cases = 0;
        for (int n = 0; n <= MAX_CITIES; n++) {
            for (int hasLoc = 0; hasLoc < 2; hasLoc++) {
                for (int dup = 0; dup < 2; dup++) {
                    setup(n, hasLoc == 1);
                    boolean addIsDup = dup == 1 && !cities.isEmpty();
                    City add = addIsDup
                            ? new City(cities.get(cities.size() - 1).name, false)
                            : new City("新城", false);
                    String keyBefore = currentKey;
                    int sizeBefore = cities.size();
                    boolean shouldAdd = manualQuotaUsed(cities) < 9 && !addIsDup;
                    addCity(add);
                    cases++;
                    String tag = "[添加 n=" + n + " loc=" + hasLoc + " dup=" + dup + "]";
                    assertInvariants(tag);
                    check(cities.size() == sizeBefore + (shouldAdd ? 1 : 0),
                            tag + " 添加后长度应为 " + (sizeBefore + (shouldAdd ? 1 : 0)) + "，实际 " + cities.size());
                    check(keyBefore.equals(currentKey), tag + " 添加不应切当前城：前 " + keyBefore + " 后 " + currentKey);
                    // 返回主页（添加后用户手动返回）
                    back();
                    assertInvariants(tag + " 返回后");
                    check(!cities.isEmpty() || currentKey.isEmpty(), tag + " 返回后 currentKey 应与列表一致");
                    // 删除各位置
                    for (int rm = 0; rm < cities.size(); rm++) {
                        setup(n, hasLoc == 1);
                        removeCity(rm);
                        cases++;
                        assertInvariants("[删除 n=" + n + " rm=" + rm + "]");
                    }
                }
            }
        }
        System.out.println("  添加/删除穷举 " + cases + " 组");
    }

    static List<String> keys() {
        List<String> l = new ArrayList<>();
        for (City c : cities) l.add(c.name + (c.located ? "*" : ""));
        return l;
    }

    /* ================= 随机 500 轮混合事件压测 ================= */
    static void randomStress() {
        Random rnd = new Random(20261027L);
        int rounds = 500, steps = 40;
        for (int r = 0; r < rounds; r++) {
            int n = rnd.nextInt(MAX_CITIES + 1);
            setup(n, rnd.nextBoolean());
            for (int s = 0; s < steps; s++) {
                int ev = rnd.nextInt(100);
                if (ev < 18) {
                    addCity(new City(rnd.nextInt(3) == 0 ? "城" + rnd.nextInt(4) : "新城" + rnd.nextInt(6), false));
                } else if (ev < 30 && !cities.isEmpty()) {
                    removeCity(rnd.nextInt(cities.size()));
                } else if (ev < 52 && cities.size() > 1) {
                    drag(rnd.nextInt(cities.size()), rnd.nextInt(cities.size()));
                } else if (ev < 70) {
                    locate(new City(rnd.nextInt(6) == 0 ? "当前位置" : "定位" + rnd.nextInt(4), true),
                            rnd.nextBoolean(), rnd.nextInt(5) > 0);
                } else if (ev < 80) {
                    locateBusy = true;                      // 模拟重入：定位中再点
                    locate(new City("X", true), true, true);
                    locateBusy = false;
                } else if (ev < 90) {
                    back();                                 // 城市页返回
                } else {
                    if (cities.size() > 1) {                // 切城
                        index = (index + (rnd.nextBoolean() ? 1 : -1) + cities.size()) % cities.size();
                        index = Math.min(index, cities.size() - 1);
                        userNavigated = true;
                        currentKey = cities.get(index).key();
                        currentIndex = index;
                    }
                }
                assertInvariants("[随机 r" + r + " s" + s + " ev" + ev + "]");
            }
            assertInvariants("[随机末态 r" + r + "]");
        }
        System.out.println("  随机压测 " + rounds + " 轮 × " + steps + " 事件");
    }

    public static void main(String[] a) {
        System.out.println("[A] 拖动落位穷举");
        exhaustiveDrag();
        System.out.println("[B] 定位全流程穷举");
        exhaustiveLocate();
        System.out.println("[C] 添加/删除穷举");
        exhaustiveAddRemove();
        System.out.println("[D] 随机混合事件");
        randomStress();
        System.out.println(fail == 0
                ? ("深度覆盖 ALL PASS（" + checks + " 项断言）")
                : ("FAILED " + fail + " / 共 " + checks + " 项断言"));
    }
}
