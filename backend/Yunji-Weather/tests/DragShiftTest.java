/*
 * Author: 一苇杭之 · Copyright ©2026 Lrtwjhs
 */

import com.lumina.weather.util.ShiftMath;
import java.util.*;

/**
 * 验证拖动排序的两段：
 *  1) 松手落位的数据 remove+insert：位移只发生在受影响区间 [min,max] 内，区间外不动
 *  2) 跟随式让位的进度公式 ShiftMath.shiftProgress：手指走到哪，上下城市就让到哪
 */
public class DragShiftTest {
    static final int ROW = 90;
    static int fail = 0;

    static void simulate(int n, int from, int to) {
        List<Integer> list = new ArrayList<>();
        for (int k = 0; k < n; k++) list.add(k);
        Map<Integer,Integer> before = new LinkedHashMap<>();
        for (int p = 0; p < list.size(); p++) before.put(list.get(p), p * ROW);

        int lo = Math.min(from, to), hi = Math.max(from, to);
        // 新逻辑：区间内所有行记 top
        Set<Integer> watched = new HashSet<>(list.subList(lo, hi + 1));
        Integer drag = list.remove(from);
        list.add(to, drag);

        for (int p = 0; p < list.size(); p++) {
            int id = list.get(p);
            int delta = p * ROW - before.get(id);
            if (delta != 0 && id != drag.intValue()) {
                if (!watched.contains(id)) {
                    System.out.println("  FAIL [" + n + "城 " + from + "->" + to + "] 行" + id + " 位移 " + delta + "px 无补偿");
                    fail++;
                }
            }
        }
    }

    /* ================= 让位进度公式 ================= */

    static void check(String desc, boolean ok) {
        if (!ok) {
            System.out.println("  FAIL " + desc);
            fail++;
        }
    }

    static void near(String desc, float want, float got) {
        check(desc + "（期望 " + want + "，实际 " + got + "）", Math.abs(want - got) < 1e-4f);
    }

    static void progress() {
        float step = 90f;

        // 第 1 格：从 0 起就跟着手指走，一格满
        near("ady=0  order=1", 0f, ShiftMath.shiftProgress(0f, 1, step));
        near("ady=45 order=1", 0.5f, ShiftMath.shiftProgress(45f, 1, step));
        near("ady=90 order=1 满格", 1f, ShiftMath.shiftProgress(90f, 1, step));
        near("ady=200 order=1 封顶", 1f, ShiftMath.shiftProgress(200f, 1, step));

        // 第 2 格：必须等第 1 格走完才起步，否则跨格时两行叠在一起
        near("ady=90  order=2 未起步", 0f, ShiftMath.shiftProgress(90f, 2, step));
        near("ady=135 order=2 半格", 0.5f, ShiftMath.shiftProgress(135f, 2, step));
        near("ady=180 order=2 满格", 1f, ShiftMath.shiftProgress(180f, 2, step));

        // 第 3 格
        near("ady=180 order=3 未起步", 0f, ShiftMath.shiftProgress(180f, 3, step));
        near("ady=225 order=3 半格", 0.5f, ShiftMath.shiftProgress(225f, 3, step));
        near("ady=270 order=3 满格", 1f, ShiftMath.shiftProgress(270f, 3, step));

        // 边界：不崩、不返回负数、不越界
        check("rowStep=0 返回 0", ShiftMath.shiftProgress(50f, 1, 0f) == 0f);
        check("rowStep 负数返回 0", ShiftMath.shiftProgress(50f, 1, -90f) == 0f);
        check("order=0 返回 0", ShiftMath.shiftProgress(50f, 0, step) == 0f);
        check("order 负数返回 0", ShiftMath.shiftProgress(50f, -2, step) == 0f);
        check("dy 为负返回 0", ShiftMath.shiftProgress(-30f, 1, step) == 0f);

        // 单调不降：手指一直往下拖，进度不能回退
        boolean mono = true;
        float prev = -1f;
        for (int d = 0; d <= 300; d += 3) {
            float p = ShiftMath.shiftProgress(d, 2, step);
            if (p < prev - 1e-6f) mono = false;
            prev = p;
        }
        check("order=2 进度随位移单调不降", mono);

        // 相邻行不能同时满格：同一位移下，靠后的行进度必不高于靠前的
        boolean layered = true;
        for (int d = 0; d <= 300; d += 5) {
            float p1 = ShiftMath.shiftProgress(d, 1, step);
            float p2 = ShiftMath.shiftProgress(d, 2, step);
            float p3 = ShiftMath.shiftProgress(d, 3, step);
            if (!(p1 >= p2 - 1e-6f && p2 >= p3 - 1e-6f)) layered = false;
        }
        check("同一位移下靠后的行不会抢在靠前的行前面", layered);

        // 满格之后位移继续增长，进度保持 1（不能溢出成 2 格）
        boolean capped = true;
        for (int d = 90; d <= 900; d += 90) {
            if (ShiftMath.shiftProgress(d, 1, step) != 1f) capped = false;
        }
        check("order=1 越过一格后恒为满格", capped);

        // 不同行距（rowStep 随屏幕密度变）下公式仍成立
        boolean anyStep = true;
        float[] steps = new float[]{60f, 72f, 90f, 108f, 144f};
        for (float st : steps) {
            if (Math.abs(ShiftMath.shiftProgress(st, 1, st) - 1f) > 1e-4f) anyStep = false;
            if (Math.abs(ShiftMath.shiftProgress(st / 2f, 1, st) - 0.5f) > 1e-4f) anyStep = false;
            if (ShiftMath.shiftProgress(st, 2, st) != 0f) anyStep = false;
        }
        check("行距 60~144px 下公式一致", anyStep);
    }

    /* ================= 松手落位时长 ================= */

    static void drop() {
        float step = 90f;
        // 一格起步 150ms，不回退到 90ms 的"磁吸"体感
        check("一格落位 150ms", ShiftMath.dropDuration(step, step) == 150L);
        // 半格（松手位置离目标格不足一格）也按 150 起步，不更短
        check("半格也 150ms 起步", ShiftMath.dropDuration(step / 2f, step) == 150L);
        // 两格 300ms，封顶 280
        check("两格封顶 280ms", ShiftMath.dropDuration(step * 2f, step) == 280L);
        // 距离为 0（没移动）也是 150，但调用方不会对它做动画，这里只保证不返回 0
        check("距离 0 返回 150", ShiftMath.dropDuration(0f, step) == 150L);
        // rowStep 非法时不崩、按 1px 折算仍落在区间
        check("rowStep=0 不崩且封顶", ShiftMath.dropDuration(900f, 0f) == 280L);
        check("rowStep 负不崩且封顶", ShiftMath.dropDuration(-900f, -90f) == 280L);
        // 单调不降：移动越远，落位时长不缩短
        boolean mono = true;
        long prev = -1;
        for (int d = 0; d <= 900; d += 10) {
            long v = ShiftMath.dropDuration(d, step);
            if (v < prev) mono = false;
            prev = v;
        }
        check("落位时长随距离单调不降", mono);
        // 恒落在 [150, 280] 区间
        boolean inRange = true;
        for (int d = 0; d <= 2000; d += 17) {
            long v = ShiftMath.dropDuration(d, step);
            if (v < 150L || v > 280L) inRange = false;
        }
        check("任意距离恒在 150~280ms", inRange);
    }

    /* ================= 让位行松手等速收尾 ================= */

    static void settle() {
        float step = 90f;
        // 同速滑停：剩余一样 → 时长一样
        check("等速：剩余相等时长相等", ShiftMath.settleDuration(45f, 45f, 150L) == 150L);
        // 剩余更多 → 时长等比拉长（剩余 2 倍，时长 2 倍）
        check("等速：剩余 2 倍时长 2 倍", ShiftMath.settleDuration(90f, 45f, 150L) == 300L);
        // 剩余更少 → 更短
        check("等速：剩余减半时长减半", ShiftMath.settleDuration(22.5f, 45f, 150L) == 75L);
        // 封顶 300，兜底 60，不崩
        check("等速：封顶 300", ShiftMath.settleDuration(900f, 45f, 150L) == 300L);
        check("等速：兜底 60", ShiftMath.settleDuration(0.5f, 45f, 150L) == 60L);
        long zero = ShiftMath.settleDuration(90f, 0f, 150L);
        check("等速：被拖剩余为 0 不崩且封顶", zero >= 60L && zero <= 300L);
        // 单调：剩余越多，时长不缩短
        boolean mono = true;
        long prev = -1;
        for (int r = 0; r <= 1000; r += 10) {
            long v = ShiftMath.settleDuration(r, 90f, 150L);
            if (v < prev) mono = false;
            prev = v;
        }
        check("等速：时长随剩余单调不降", mono);
    }

    public static void main(String[] a) {
        for (int n = 3; n <= 6; n++)
            for (int from = 1; from < n; from++)
                for (int to = 1; to < n; to++)
                    if (from != to) simulate(n, from, to);
        progress();
        drop();
        settle();
        System.out.println(fail == 0
                ? "落位 remove+insert + 让位进度 + 落位时长 + 等速收尾 ALL PASS（位移都在区间内，进度逐行递进，时长单调封顶，让位行同速滑停）"
                : "FAILED " + fail);
    }
}
