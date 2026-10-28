package com.lumina.weather.util;

/**
 * 定位流程的提示条文案。主页与城市页共用这一处，避免两处各写一份之后慢慢漂移。
 * 文案沿用 App 原有的说法，不新增句式。
 */
public final class Tips {
    /** 定位进行中：点下即出，反查地名那几秒一直挂着 */
    public static final String LOCATING = "定位中…";
    /** 定位成功，后面接地名 */
    public static final String LOCATED = "已定位到 ";

    private Tips() {
    }
}
