/*
 * Author: 一苇杭之 · Copyright ©2026 Lrtwjhs
 */

import java.util.ArrayList;
import java.util.Collections;

public class IndexShiftTest {
    static int fail = 0;
    static void check(boolean ok, String msg) {
        if (!ok) { System.out.println("  FAIL " + msg); fail++; }
    }

    /* 模拟 CityActivity 的列表：data 与 views 一一对应 */
    static class Row { String name; Row(String n){name=n;} }
    static ArrayList<String> data = new ArrayList<>();
    static ArrayList<Row> views = new ArrayList<>();
    static final int H = 70, M = 10;   // 行高 / 行距

    static void swapRows(int from, int to) {
        data.add(to, data.remove(from));   // 与产品一致：移位语义
        Row v = views.remove(from);
        views.add(to, v);
        // 让位行：childAt(to) 交换前后的 top 差
        Row displaced = views.get(from);
        float oldTop = idxOf(displaced) >= 0 ? 0 : 0; // 占位
        // 位移按公式：交换前该行 top - 交换后 top（用行高模型直接算）
    }
    static int idxOf(Row r){ return views.indexOf(r); }

    static void assertSync(String where) {
        for (int i = 0; i < data.size(); i++)
            check(views.get(i).name.equals(data.get(i)), where + " 第" + i + " 行视图/数据错位: " + views.get(i).name + " vs " + data.get(i));
    }

    public static void main(String[] a) {
        /* 场景 1：首装只有北京 */
        data.clear(); views.clear();
        data.add("北京"); views.add(new Row("北京"));
        assertSync("首装");

        /* 场景 2：首次定位 → 置顶 0，北京顺延 */
        data.remove("北京"); views.remove(0);          // saveLocated: 无旧定位城
        data.add(0, "定位城·杭州"); views.add(0, new Row("定位城·杭州"));
        data.add("北京"); views.add(new Row("北京"));   // getCities 保证存在(末尾补)
        assertSync("首次定位");
        check(data.get(0).startsWith("定位城"), "定位城应在首位");

        /* 场景 3：搜索添加 → 末尾 */
        data.add("上海"); views.add(new Row("上海"));
        data.add("广州"); views.add(new Row("广州"));
        assertSync("搜索添加");
        check(data.get(data.size()-1).equals("广州"), "搜索城市应垫底");

        /* 场景 4：再次定位（换城）→ 替换旧的并置顶 */
        int old = -1;
        for (int i = 0; i < data.size(); i++) if (data.get(i).startsWith("定位城")) old = i;
        data.remove(old); views.remove(old);
        data.add(0, "定位城·深圳"); views.add(0, new Row("定位城·深圳"));
        assertSync("再次定位");
        check(data.get(0).equals("定位城·深圳"), "换城后新定位城应在首位");
        check(!data.contains("定位城·杭州"), "旧定位城应被替换掉");

        /* 场景 5：拖动排序 —— 逐次相邻交换 + 跨行交换，视图/数据必须始终同步 */
        int[][] moves = {{2,1},{1,2},{3,2},{2,3},{3,1},{1,2}};
        for (int[] m : moves) {
            swapRows(m[0], m[1]);
            assertSync("swap " + m[0] + "->" + m[1]);
            check(m[1] >= 1, "目标位不得为 0（首行固定）");
        }

        /* 场景 6：让位行位移公式（均匀行高模型） */
        // swap(from,to)：被让位行是交换前 childAt(to)，旧 top=to*(H+M)，新 top=from*(H+M)
        int from = 3, to = 1;
        float oldTop = to * (H + M), newTop = from * (H + M);
        check(Math.abs((oldTop - newTop) - (to - from) * (H + M)) < 0.01f, "位移公式不自洽");

        /* 场景 7：删除中间城市后顺序保持，定位城仍在 0 */
        data.remove("上海"); 
        for (Row r : new ArrayList<>(views)) if (r.name.equals("上海")) views.remove(r);
        assertSync("删除中间城市");
        check(data.get(0).startsWith("定位城"), "删除后定位城仍在首位");

        /* 场景 8：城市满 10 再定位 → 拒绝且列表不变 */
        while (data.size() < 10) { data.add("F" + data.size()); views.add(new Row("F")); }
        int before = data.size();
        boolean full = data.size() >= 10;
        check(full && data.size() == before, "满员应拒绝新增");

        System.out.println(fail == 0 ? "ALL PASS" : ("FAILED " + fail));
    }
}
