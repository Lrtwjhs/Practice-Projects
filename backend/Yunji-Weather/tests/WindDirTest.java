/*
 * Author: 一苇杭之 · Copyright ©2026 Lrtwjhs
 */

import com.lumina.weather.util.Units;

public class WindDirTest {
    public static void main(String[] a) {
        int[][] cases = {
            {0, 0}, {45, 1}, {90, 2}, {135, 3}, {180, 4}, {225, 5}, {270, 6}, {315, 7}, {360, 0},
            {359, 0}, {337, 7}, {338, 0}, {-90, 6}, {-1, 0}, {-360, 0}, {720, 0}
        };
        String[] exp = {"北风","东北风","东风","东南风","南风","西南风","西风","西北风"};
        int bad = 0;
        for (int[] c : cases) {
            String got = Units.windDir(c[0]);
            String want = exp[c[1]];
            if (!got.equals(want)) { System.out.println("FAIL " + c[0] + " -> " + got + " 期望 " + want); bad++; }
        }
        // 原实现对 0~359 的结果必须保持
        for (int d = 0; d < 360; d++) {
            int oldIdx = ((d + 22) / 45) % 8;
            if (!Units.windDir(d).equals(exp[oldIdx])) { System.out.println("回归失败 " + d); bad++; }
        }
        System.out.println(bad == 0 ? "windDir PASS（0~359 与原实现完全一致，负角度已归一）" : "windDir FAILED " + bad);
    }
}
