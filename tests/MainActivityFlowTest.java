/*
 * Author: 一苇杭之 · Copyright ©2026 Lrtwjhs
 */

import java.util.*;

/**
 * 照抄 MainActivity.onActivityResult 删光分支 + applyLocated 建立定位城的核心状态机，
 * 验证「删光返回主页后定位必须被重新发起，不能卡在空态」。
 *
 * 对照源：src/com/lumina/weather/MainActivity.java
 *   - onActivityResult 的 cities.isEmpty() 分支（删光返回）
 *   - locateHere 的 locateBusy 重入守卫
 *   - applyLocated 的「进 App 就在定位城」分支（zExisted=false, !manual, userNavigated=false）
 */
public class MainActivityFlowTest {
    static int fail = 0;
    static void check(boolean ok, String msg) { if (!ok) { System.out.println("  FAIL " + msg); fail++; } }

    static class City {
        String name; boolean located; String key;
        City(String n, boolean l) { name = n; located = l; key = n; }
    }

    /* ---- Prefs（最小内存模型） ---- */
    static List<City> cities = new ArrayList<>();
    static String currentKey = "";
    static int currentIndex = 0;

    /* ---- MainActivity 状态 ---- */
    static int index = 0;
    static boolean userNavigated = false;
    static boolean emptyMode = false;
    static boolean locateBusy = false;
    static int locateHereCount = 0;     // 模拟 locateHere 真正发起定位的次数
    static int showCityCount = 0;
    static String rendered = null;
    static boolean hasLocator = false;  // 模拟 this.locator != null

    static void showEmptyState() {
        emptyMode = true; rendered = "定位中";
    }
    static void showCity() {
        emptyMode = false;
        showCityCount++;
        if (cities.isEmpty()) { showEmptyState(); return; }
        if (index < 0 || index >= cities.size()) index = 0;
        rendered = cities.get(index).key;
    }
    /* 真实 endLocateUi：复位 locateBusy、停呼吸/转圈 */
    static void endLocateUi() { locateBusy = false; }
    /* 真实 locateHere：第一行的重入守卫——locateBusy=true 时直接 return（被吞） */
    static void locateHere() {
        if (locateBusy) return;
        locateBusy = true;
        locateHereCount++;               // 真正发起一次定位
    }
    /* 真实 onActivityResult 删光分支（修复后） */
    static void onActivityResultEmpty() {
        if (cities.isEmpty()) {
            index = 0;
            showCity();                  // → showEmptyState（emptyMode=true, 显示「正在定位你的城市…」）
            // 修复：进 App 那轮定位若还没结束（locateBusy=true），先复位再发起，
            // 否则会被重入守卫吞掉、定位永不重启、主页永久卡在空态。
            if (locateBusy) endLocateUi();
            if (hasLocator) hasLocator = false;   // 模拟 locator.stop()
            locateHere();
            return;
        }
    }
    /* 真实 applyLocated 建立定位城分支（zExisted=false, !manual, userNavigated=false） */
    static void applyLocatedBuild(City city) {
        cities.add(0, city);
        index = 0; currentIndex = 0; currentKey = city.key;
        showCity();                      // 渲染定位城天气
    }

    static void reset() {
        cities = new ArrayList<>(); index = 0; userNavigated = false;
        emptyMode = false; locateBusy = false; locateHereCount = 0; showCityCount = 0;
        rendered = null; hasLocator = false; currentKey = ""; currentIndex = 0;
    }

    public static void main(String[] a) {
        /* 场景 1：进 App 定位挂起（locateBusy=true）+ 删光返回 → 必须复位并重新定位（不卡死） */
        System.out.println("[1] 删光返回 + 上一轮定位未完成");
        reset();
        cities = new ArrayList<>();           // 删光：空列表
        locateBusy = true;                    // onCreate 的 locateHere 已发起且未结束
        hasLocator = true;
        onActivityResultEmpty();
        check(locateHereCount == 1, "1a 删光返回必须重新发起定位（不卡死），实际 locateHereCount=" + locateHereCount);
        check(emptyMode, "1b 删光后应处于空态定位引导");
        check(locateBusy, "1c 重新发起后 locateBusy 应重新置位（转圈应开始）");

        /* 场景 2：对照——旧逻辑（删光分支不复位直接 locateHere）下守卫会吞掉定位。
           证明守卫机制存在、且场景 1 的修复有效（回归测试：回退修复即 1a 失败）。 */
        System.out.println("[2] 对照：未复位时定位被守卫吞掉");
        reset();
        cities = new ArrayList<>();
        locateBusy = true; hasLocator = true;
        locateHere();                        // 模拟旧代码：locateBusy=true 时直接调用
        check(locateHereCount == 0, "2a 旧逻辑下 locateHere 被守卫吞掉（对照成立），locateHereCount=" + locateHereCount);

        /* 场景 3：定位成功建立定位城 → 列表非空、当前显示定位城、showCity 被调用 */
        System.out.println("[3] 定位成功建立定位城");
        reset();
        cities = new ArrayList<>();
        City loc = new City("罗店镇", true);
        applyLocatedBuild(loc);
        check(cities.size() == 1 && cities.get(0).located, "3a 应建立定位城并置顶");
        check("罗店镇".equals(rendered), "3b 当前应显示定位城，实际 " + rendered);
        check(index == 0, "3c 当前索引应为 0");

        System.out.println(fail == 0 ? "ALL PASS" : "FAILED " + fail);
    }
}
