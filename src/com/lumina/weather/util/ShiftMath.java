/*
 * Author: 一苇杭之 · Copyright ©2026 Lrtwjhs
 */

package com.lumina.weather.util;

/**
 * 拖动排序的几何计算。抽在这里而不是留在 CityActivity 里，是因为 Activity 一加载就得碰
 * android.jar（里面的方法体全是 Stub!），纯逻辑测试没法直接跑；而这些公式错一格，
 * 表现只是"拖动时上下城市挤成一团或慢半拍"，真机上只能凭手感，调不出具体数字。
 */
public final class ShiftMath {

    private ShiftMath() {
    }

    /**
     * 让位进度：被拖行位移 {@code dy} 时，离起点第 {@code order} 格的行应该让出多少格。
     *
     * 语义是"手指走到哪，让位就跟到哪"：
     * <ul>
     *   <li>第 1 格（order=1）：dy=0 时 0，dy=rowStep 时满格</li>
     *   <li>第 2 格（order=2）：dy=rowStep 时才起步，2×rowStep 时满格</li>
     * </ul>
     * 这样跨多格时各行依次让开，而不是整排同时平移（原先固定 120ms 动画就是同时冲一格，
     * 看着像推土机）。
     *
     * @param dy    被拖行的实际位移（取绝对值传入亦可，内部只做线性差）
     * @param order 离起点的格数，从 1 开始
     * @param rowStep 行距（像素）
     * @return 0~1 的进度
     */
    public static float shiftProgress(float dy, int order, float rowStep) {
        if (rowStep <= 0.0f || order < 1) {
            return 0.0f;
        }
        float p = (dy - (order - 1) * rowStep) / rowStep;
        if (p < 0.0f) {
            return 0.0f;
        }
        return p > 1.0f ? 1.0f : p;
    }

    /**
     * 松手落位时长：按移动格数线性增长，起步 150ms、封顶 280ms。
     *
     * 自然物体的"放下"不是一瞬间钉到位置，而是带一段减速。太短（90ms）会像磁吸一样
     * "啪"地吸进格位，手刚松开它已经到位了，于是"不是我在操作"；太长又显得沉。150ms 起步
     * 让短距离落定有存在感，跨多格才略微拉长。
     *
     * @param distancePx 被拖行最终要移动的像素位移（松手时到目标格的差）
     * @param rowStep    行距（像素），用于折算成格数
     * @return 落位动画时长（毫秒）
     */
    public static long dropDuration(float distancePx, float rowStep) {
        float step = rowStep <= 0.0f ? 1.0f : rowStep;
        float grids = Math.abs(distancePx) / step;
        return Math.max(150L, Math.min(280L, Math.round(grids * 150f)));
    }

    /**
     * 让位行松手收尾的时长：与被拖行同速滑停，而不是同时到位。
     *
     * 同时到位（所有行共用同一段时长）会让「剩余距离更多」的行走得更快：刚过中线就松手时，
     * 让位行可能还剩大半格、被拖行只差一点点，被挤走的那行会明显窜一下。按剩余距离等比折算，
     * 各行速度一致，观感是被拖行与让位行一起「顺势滑过去」，没有谁抢跑。
     *
     * @param rowRemain     本行剩余要走的像素（取绝对值传入亦可）
     * @param draggedRemain 被拖行剩余像素（同一次松手）
     * @param draggedMs     被拖行的落位时长（{@link #dropDuration} 的结果）
     * @return 本行时长，clamp 到 [60, 300]ms
     */
    public static long settleDuration(float rowRemain, float draggedRemain, long draggedMs) {
        float base = Math.max(draggedRemain, 1.0f);
        long ms = Math.round(draggedMs * Math.abs(rowRemain) / base);
        return Math.max(60L, Math.min(300L, ms));
    }
}
