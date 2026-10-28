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
}
