/*
 * Author: 一苇杭之 · Copyright ©2026 Lrtwjhs
 */

package com.lumina.weather.util;

/**
 * 定位流程的提示条文案。主页与城市页共用这一处，避免两处各写一份之后慢慢漂移。
 * 文案沿用 App 原有的说法，不新增句式。
 *
 * <p>除两条文案外，判断用的前缀与精度拼接也收在这里：主页/城市页原先各写
 * {@code startsWith("定位中")}、定位器里各写一份「定位中… 精度 Nm」，
 * 只要文案改一处，判断就会静默失效（看着有文案，逻辑走的是另一条分支）。
 * 现在判断走 {@link #isLocating(String)}，拼接走 {@link #locatingWithAccuracy(int)}。
 */
public final class Tips {
    /** 定位进行中：点下即出，反查地名那几秒一直挂着 */
    public static final String LOCATING = "定位中…";
    /** 定位成功，后面接地名 */
    public static final String LOCATED = "已定位到 ";
    /** 判断「这一行是不是定位中」用的前缀：省略号不参与比较，文案微调也不会让判断失效 */
    public static final String LOCATING_PREFIX = "定位中";
    /** 精度后缀，接在 LOCATING 后面：定位中… 精度 25m */
    public static final String ACCURACY_MARK = " 精度 ";

    private Tips() {
    }

    /** 这一行是不是「定位中」的文案（含带精度的版本）。null 一律 false。 */
    public static boolean isLocating(String str) {
        return str != null && str.startsWith(LOCATING_PREFIX);
    }

    /** 带精度的定位中文案，精度取整到米。 */
    public static String locatingWithAccuracy(int meters) {
        return LOCATING + ACCURACY_MARK + meters + "m";
    }
}
