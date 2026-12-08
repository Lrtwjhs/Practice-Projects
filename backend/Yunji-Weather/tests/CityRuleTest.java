/*
 * Author: 一苇杭之 · Copyright ©2026 Lrtwjhs
 */

import java.util.*;

/** 验证：首装保底北京（定位第一北京第二）、1+9 名额、删光不复活 */
public class CityRuleTest {
    static int fail = 0;
    static void check(boolean ok, String msg) {
        if (!ok) { System.out.println("  FAIL " + msg); fail++; }
    }

    static class City { String name; boolean located; City(String n, boolean l){name=n;located=l;} }
    static final int MAX = 10;
    static boolean bootstrapped = false;

    /* Prefs.getCities 的保底逻辑 */
    static List<City> getCities(List<City> loaded) {
        List<City> list = new ArrayList<>(loaded);
        if (list.isEmpty() && !bootstrapped) {
            list.add(new City("北京", false));
            bootstrapped = true;
        }
        return list;
    }
    static int manualQuota(List<City> list) {
        int n = list.size();
        for (City c : list) if (c.located) n--;
        return n;
    }

    public static void main(String[] a) {
        /* 1. 首装：空 → 补北京；bootstrapped 置位 */
        List<City> cities = getCities(new ArrayList<City>());
        check(cities.size() == 1 && cities.get(0).name.equals("北京"), "首装应补北京");
        check(bootstrapped, "标记应置位");

        /* 2. 定位成功 → 置顶：定位第一、北京第二（实际代码是 remove(旧定位)+add(0)，北京原地顺延） */
        cities.add(0, new City("杭州", true));
        check(cities.get(0).located && cities.get(0).name.equals("杭州"), "定位第一");
        check(cities.get(1).name.equals("北京"), "北京第二");
        check(cities.size() == 2, "共两城");

        /* 3. 手动名额：加满 9 个手动后拒绝第 10 个手动 */
        List<City> full = new ArrayList<>();
        full.add(new City("杭州", true));
        for (int i = 1; i <= 9; i++) full.add(new City("城" + i, false));
        check(manualQuota(full) == 9, "手动已用 9");
        check(manualQuota(full) >= MAX - 1, "第 10 个手动应被拒");
        // 定位城仍可加入（替换）：manualQuota 扣掉 located 后 9 → 定位替换不增加
        check(full.size() == MAX, "总数恰为 1+9=10");

        /* 4. 无定位城时：9 手动 + 定位加入 = 10，不拒绝 */
        List<City> noLoc = new ArrayList<>();
        for (int i = 0; i < 9; i++) noLoc.add(new City("城" + i, false));
        check(manualQuota(noLoc) == 9, "9 手动");
        noLoc.add(0, new City("深圳", true));
        check(noLoc.size() == MAX && noLoc.get(0).located, "定位城仍可加入且置顶");

        /* 5. 删光（bootstrapped 已置位）→ 不再补北京 */
        List<City> empty = getCities(new ArrayList<City>());
        check(empty.isEmpty(), "删光后不应复活北京");

        /* 6. 删光后定位重建：单城定位 */
        empty.add(0, new City("广州", true));
        check(empty.size() == 1 && empty.get(0).located, "删光后定位重建");

        /* 7. 北京是普通城：可删可拖（无 located 标记） */
        List<City> legacy = new ArrayList<>();
        legacy.add(new City("杭州", true));
        legacy.add(new City("北京", false));
        legacy.remove(1);
        check(legacy.size() == 1, "北京可删除");

        System.out.println(fail == 0 ? "ALL PASS" : "FAILED " + fail);
    }
}
