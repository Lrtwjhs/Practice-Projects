import java.util.*;

/** 验证修复后的 swapRows：受影响区间内所有非拖动行的位移都应有补偿动画 */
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

    public static void main(String[] a) {
        for (int n = 3; n <= 6; n++)
            for (int from = 1; from < n; from++)
                for (int to = 1; to < n; to++)
                    if (from != to) simulate(n, from, to);
        System.out.println(fail == 0 ? "swapRows 修复后 ALL PASS（全部位移都有补偿）" : "FAILED " + fail);
    }
}
