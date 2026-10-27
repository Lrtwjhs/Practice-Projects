import java.util.*;

/** 严格照抄 MainActivity/CityActivity/Prefs 真实代码的关键方法与赋值顺序，跑「点添加」场景 */
public class CityFlowTest {
    static int fail = 0;
    static void check(boolean ok, String msg) { if (!ok) { System.out.println("  FAIL " + msg); fail++; } }

    static class City { String name; boolean located; City(String n, boolean l){name=n;located=l;} String key(){return name;} }

    /* ---- Prefs ---- */
    static List<City> cities = new ArrayList<>();
    static boolean bootstrapped = false;
    static String currentKey = "";
    static int currentIndex = 0;
    static final int MAX_CITIES = 10;

    static List<City> getCities() {
        List<City> list = new ArrayList<>(cities);
        boolean hasNormal = false;
        for (City c : list) if (!c.located) { hasNormal = true; break; }
        if (!hasNormal) list.add(new City("北京", false));
        if (list.size() > MAX_CITIES) list = new ArrayList<>(list.subList(0, MAX_CITIES));
        cities = list; return list;
    }
    static int resolveIndex() {
        if (cities.isEmpty()) return 0;
        if (currentKey != null && !currentKey.isEmpty())
            for (int i = 0; i < cities.size(); i++) if (cities.get(i).key().equals(currentKey)) return i;
        int i2 = currentIndex >= 0 ? currentIndex : 0;
        return i2 > cities.size() - 1 ? cities.size() - 1 : i2;
    }
    static int manualQuotaUsed() {
        int n = cities.size();
        for (City c : cities) if (c.located) n--;
        return n;
    }

    /* ---- MainActivity 状态 ---- */
    static int index = 0;
    static boolean userNavigated = false;
    static boolean emptyMode = false, placeholder = false, loading = false, locateBusy = false, switching = false;
    static int spinCount = 0;
    static boolean hasLastBundle = false;
    static String lastBundleCity = null;
    static String rendered = null;   // 当前屏幕渲染的城市

    static void showEmptyState() {
        emptyMode = true; placeholder = true; hasLastBundle = false; lastBundleCity = null; rendered = "定位中";
    }
    static void showCity() {
        emptyMode = false;
        if (cities.isEmpty()) { showEmptyState(); return; }
        if (index < 0 || index >= cities.size()) index = 0;
        City city = cities.get(index);
        rendered = city.key();
        refresh(true);
    }
    static void refresh(boolean z) {
        if (emptyMode) return;
        if (cities.isEmpty() || index < 0 || index >= cities.size()) return;
        if (!loading) { loading = true; if (z) spinCount++; }
    }
    static void refreshDone() {   // 天气回调
        if (!loading) return;
        loading = false; spinCount = Math.max(0, spinCount - 1);
        if (!cities.isEmpty()) { placeholder = false; emptyMode = false; hasLastBundle = true; lastBundleCity = cities.get(index).key(); rendered = cities.get(index).key(); }
    }
    static void applyIndex(int i) { userNavigated = true; index = i; currentIndex = i; currentKey = cities.get(i).key(); }
    static void switchCity(int dir) {
        if (cities.size() <= 1 || switching) return;
        index = ((index + dir) + cities.size()) % cities.size();
        applyIndex(index); showCity();
    }
    /* onPause：真实代码会把当前 index/key 写回 */
    static void onPause() {
        if (cities != null && !cities.isEmpty()) { currentIndex = index; currentKey = cities.get(index).key(); }
    }
    /* onActivityResult：照抄真实分支 */
    static void onActivityResult() {
        int i3 = index;
        String oldKey = (i3 >= 0 && i3 < cities.size()) ? cities.get(i3).key() : null;
        getCities();
        if (cities.isEmpty()) { index = 0; showCity(); return; }
        int r = resolveIndex();
        if (oldKey != null && !oldKey.equals(cities.get(r).key())) { transitionTo(r); return; }
        index = r; userNavigated = true;
        currentKey = cities.get(r).key();   // 返回时 currentKey 与显示的城对齐
        showCity();
    }
    static void transitionTo(int i) {
        if (switching) { applyIndex(i); showCity(); return; }
        applyIndex(i);
        showCity();
        switching = true;   // 动画收尾后为 false
    }
    static void switchEnd() { switching = false; }

    /* applyLocated：照抄真实分支 */
    static void applyLocated(City city, boolean manual) {
        getCities();
        int i = -1;
        for (int k = 0; k < cities.size(); k++) if (cities.get(k).located) { i = k; break; }
        boolean existed = i >= 0;
        City old = null;
        if (existed) old = cities.get(i);
        if (existed) cities.set(i, city); else cities.add(0, city);
        if (!manual && (existed || userNavigated)) {
            if (old != null && !city.key().equals(old.key()) && currentKey.equals(old.key())) currentKey = city.key();
            if (index == 0 && old != null && hasLastBundle && lastBundleCity != null && lastBundleCity.equals(old.key())) showCity();
            return;
        }
        index = 0; currentIndex = 0; currentKey = city.key();
        hasLastBundle = false; lastBundleCity = null;
        showCity();
    }

    static void reset(boolean oldUser) {
        userNavigated = false;
        cities = new ArrayList<>(); bootstrapped = oldUser; currentKey = ""; currentIndex = 0;
        index = 0; emptyMode = false; placeholder = false; loading = false; locateBusy = false; switching = false;
        spinCount = 0; hasLastBundle = false; lastBundleCity = null; rendered = null;
    }

    public static void main(String[] a) {
        /* 场景 A：首装，定位还在跑时用户去添加城市 */
        System.out.println("[A] 首装 + 定位未完成 时点添加");
        reset(false);
        getCities();                      // [北京]
        boolean hasLocated = false;
        for (int i = 0; i < cities.size(); i++) if (cities.get(i).located) { index = i; hasLocated = true; break; }
        if (hasLocated) showCity(); else showEmptyState();
        check("定位中".equals(rendered), "A1 首屏应为定位中，实际 " + rendered);
        locateBusy = true; spinCount++;    // locateHere
        onPause();                         // 进城市页
        City sh = new City("上海", false);
        addCity(sh);                       // 点添加（留在添加页，不切当前城）
        onActivityResult();                // 用户手动返回主页
        check("北京".equals(rendered), "A2 添加不切城，应仍显示北京，实际 " + rendered);
        // 定位回调到达
        City loc = new City("杭州", true);
        locateBusy = false; spinCount--;   // endLocateUi
        applyLocated(loc, false);
        check("北京".equals(rendered), "A3 静默定位不抢页，应仍显示北京，实际 " + rendered);
        check(cities.get(0).located, "A4 定位城应置顶");
        check(cities.size() == 3, "A5 共 3 城，实际 " + cities.size());

        /* 场景 B：已有定位城，用户添加 */
        System.out.println("[B] 已有定位城时点添加");
        reset(true);
        getCities();
        cities.add(0, new City("杭州", true));
        index = 0; currentKey = "杭州"; currentIndex = 0;
        showCity();
        check("杭州".equals(rendered), "B1 首屏定位城");
        onPause();
        addCity(new City("广州", false));
        onActivityResult();
        check("杭州".equals(rendered), "B2 添加不切城，应仍显示定位城杭州，实际 " + rendered);
        applyLocated(new City("杭州", true), false);
        check("杭州".equals(rendered), "B3 静默定位后应仍在杭州，实际 " + rendered);

        /* 场景 C：手动点定位应切过去 */
        System.out.println("[C] 手动定位");
        reset(true);
        getCities();
        cities.add(0, new City("杭州", true));
        index = 1; currentKey = "北京"; currentIndex = 1;
        showCity();
        applyLocated(new City("杭州", true), true);
        check("杭州".equals(rendered), "C1 手动定位应切到定位城，实际 " + rendered);

        /* 场景 D：名额 1+9 */
        System.out.println("[D] 名额");
        reset(true);
        getCities();
        cities.clear();
        cities.add(new City("杭州", true));
        for (int i = 0; i < 9; i++) cities.add(new City("城" + i, false));
        check(manualQuotaUsed() == 9, "D1 手动已 9");
        int before = cities.size();
        addCity(new City("第10个", false));
        check(cities.size() == before, "D2 第 10 个手动应被拒");

        /* 场景 E：删光（规则：普通城位空就补北京，无定位城仍显示定位中） */
        System.out.println("[E] 删光");
        reset(true);
        getCities();
        cities.clear();
        getCities();
        check(cities.size() == 1 && cities.get(0).name.equals("北京"), "E1 普通城位空应补北京，实际 " + cities);
        currentKey = ""; currentIndex = 0; index = 0;
        boolean hasLoc = false;
        for (int i = 0; i < cities.size(); i++) if (cities.get(i).located) { index = i; hasLoc = true; break; }
        if (hasLoc) showCity(); else showEmptyState();
        check("定位中".equals(rendered), "E2 无定位城应显示定位中，实际 " + rendered);

        System.out.println(fail == 0 ? "ALL PASS" : "FAILED " + fail);
    }

    /* CityActivity.addCity：照抄真实代码——添加后留在添加页，不切当前城、不结束本页 */
    static void addCity(City city) {
        if (manualQuotaUsed() >= MAX_CITIES - 1) return;
        for (City c : cities) if (c.key().equals(city.key())) return;
        cities.add(city);
    }
}
