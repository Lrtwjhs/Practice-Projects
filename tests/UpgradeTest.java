/*
 * Author: 一苇杭之 · Copyright ©2026 Lrtwjhs
 */

import java.util.*;

/** 老版本升级路径：旧数据形态（北京首位 + 定位城第 2 位 + 手动城、10 手动无定位城、删光） */
public class UpgradeTest {
    static int fail = 0;
    static void check(boolean ok, String m) { if (!ok) { System.out.println("  FAIL " + m); fail++; } }

    static class City { String name; boolean located; City(String n, boolean l){name=n;located=l;} String key(){return name;} }
    static final int MAX = 10;
    static List<City> cities = new ArrayList<>();
    static boolean bootstrapped = false;
    static String currentKey = "";
    static int currentIndex = 0, index = 0;
    static String rendered = null;

    static List<City> getCities() {
        List<City> list = new ArrayList<>(cities);
        if (!bootstrapped) {
            bootstrapped = true;
            if (list.isEmpty()) list.add(new City("北京", false));
        }
        if (list.size() > MAX) list = new ArrayList<>(list.subList(0, MAX));
        cities = list;
        return list;
    }
    static void trimForLocated() {
        while (cities.size() >= MAX) {
            int k = -1;
            for (int i = cities.size() - 1; i >= 0; i--) if (!cities.get(i).located) { k = i; break; }
            if (k < 0) return;
            cities.remove(k);
        }
    }
    static void applyLocated(City city, boolean manual) {
        getCities();
        int i = -1;
        for (int k = 0; k < cities.size(); k++) if (cities.get(k).located) { i = k; break; }
        boolean existed = i >= 0;
        City old = null;
        if (existed) { old = cities.get(i); cities.set(i, city); }
        else { trimForLocated(); cities.add(0, city); }
        // 强切分支（manual 或首次建立）：定位城必须回到首位
        if (manual || !existed) {
            if (existed && i != 0) { cities.remove(i); cities.add(0, city); }
            index = 0; currentIndex = 0; currentKey = city.key();
            rendered = cities.get(0).key();
        }
    }

    public static void main(String[] a) {
        /* 1. 老数据：北京首位，定位城在第 2 位（老版本 add(1)），共 10 城 */
        System.out.println("[1] 老数据 定位城在第 2 位");
        cities = new ArrayList<>(); bootstrapped = false; currentKey = "杭州"; currentIndex = 1; index = 1;
        cities.add(new City("北京", false));
        cities.add(new City("杭州", true));
        for (int i = 0; i < 8; i++) cities.add(new City("城" + i, false));
        getCities();
        check(cities.size() == 10, "1b 老数据应保持 10 城，实际 " + cities.size());
        // 手动定位：定位城应挪回首位，且当前显示就是定位城
        applyLocated(new City("杭州", true), true);
        check(cities.get(0).located && cities.get(0).name.equals("杭州"), "1c 定位城应在首位");
        check("杭州".equals(rendered), "1d 显示应是定位城，实际 " + rendered);
        check(cities.size() == 10, "1e 不因挪位丢城市，实际 " + cities.size());
        check(cities.get(1).name.equals("北京"), "1f 北京顺延第二");

        /* 2. 老数据：10 个手动城、没有定位城 → 定位成功不能静默丢数据 */
        System.out.println("[2] 老数据 10 手动城无定位城");
        cities = new ArrayList<>(); bootstrapped = true; currentKey = "城0"; currentIndex = 0; index = 0;
        for (int i = 0; i < 10; i++) cities.add(new City("城" + i, false));
        getCities();
        check(cities.size() == 10, "2a 保持 10");
        String last = cities.get(9).name;
        applyLocated(new City("杭州", true), false);   // 首次建立 → 强切
        check(cities.size() == MAX, "2b 总数应恰为上限，实际 " + cities.size());
        check(cities.get(0).located, "2c 定位城在首位");
        getCities();   // 再读一次，模拟下次启动
        check(cities.size() == MAX, "2d 再次读取仍为上限，实际 " + cities.size());
        check(cities.get(0).located, "2e 定位城没被截断掉");
        System.out.println("   （挤掉的是最后一个手动城 " + last + "，总数维持 " + MAX + "）");

        /* 3. 只剩定位城、普通城位为空 → 不补北京（规则：北京只在首装补） */
        System.out.println("[3] 只剩定位城");
        cities = new ArrayList<>(); bootstrapped = true; currentKey = ""; currentIndex = 0;
        getCities();
        applyLocated(new City("深圳", true), false);
        getCities();
        check(cities.size() == 1 && cities.get(0).located && "深圳".equals(cities.get(0).name),
                "3a 只剩定位城不补北京，实际 " + cities);

        /* 4. 真首装：空 → 补北京 → 定位第一北京第二 */
        System.out.println("[4] 真首装");
        cities = new ArrayList<>(); bootstrapped = false; currentKey = ""; currentIndex = 0;
        getCities();
        check(cities.size() == 1 && cities.get(0).name.equals("北京"), "4a 首装补北京");
        applyLocated(new City("杭州", true), false);
        check(cities.get(0).located && cities.get(1).name.equals("北京"), "4b 定位第一北京第二");
        check(cities.size() == 2, "4c 共 2 城");

        System.out.println(fail == 0 ? "ALL PASS" : "FAILED " + fail);
    }
}
