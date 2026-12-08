/*
 * Author: 一苇杭之 · Copyright ©2026 Lrtwjhs
 */

package com.lumina.weather.util;

import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import com.lumina.weather.api.WeatherApi;
import com.lumina.weather.model.Models;

/* 多源融合定位：gps/network/passive/fused 同时监听，取精度最优，3 秒收敛 */
public class Locator {
    public static final int REQUEST_CODE = 2001;
    private static final long TIMEOUT_MS = 3000L;
    private static final long CACHE_AGE_MS = 300000L;
    private static final float CACHE_ACCURACY_M = 200.0f;
    private static final float ACCEPT_ACCURACY_M = 500.0f;

    public interface Callback {
        void onProgress(String str);

        void onLocated(Models.City city);

        void onError(String str);
    }

    private final Activity activity;
    private final Callback callback;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private LocationManager lm;
    private LocationListener locListener;
    private Location bestFix;
    private Runnable timeoutTask;
    private boolean running = false;

    public Locator(Activity activity, Callback callback) {
        this.activity = activity;
        this.callback = callback;
    }

    public void start() {
        if (this.running) {
            return;
        }
        if (this.activity.checkSelfPermission("android.permission.ACCESS_FINE_LOCATION") != PackageManager.PERMISSION_GRANTED) {
            this.activity.requestPermissions(new String[]{"android.permission.ACCESS_FINE_LOCATION"}, REQUEST_CODE);
            return;
        }
        begin();
    }

    public boolean onRequestPermissionsResult(int i, int[] iArr) {
        if (i != REQUEST_CODE) {
            return false;
        }
        if (iArr.length > 0 && iArr[0] == PackageManager.PERMISSION_GRANTED) {
            begin();
        } else {
            this.callback.onError("未授予定位权限");
        }
        return true;
    }

    public void stop() {
        this.running = false;
        if (this.timeoutTask != null) {
            this.ui.removeCallbacks(this.timeoutTask);
            this.timeoutTask = null;
        }
        stopUpdates();
    }

    private void begin() {
        this.running = true;
        this.bestFix = null;
        this.callback.onProgress(Tips.LOCATING);
        if (this.lm == null) {
            this.lm = (LocationManager) this.activity.getSystemService(Context.LOCATION_SERVICE);
        }
        Location cached = bestLastKnown(CACHE_AGE_MS, 1000.0f);
        if (cached != null && cached.getAccuracy() > 0.0f && cached.getAccuracy() <= CACHE_ACCURACY_M) {
            deliver(cached);
            return;
        }
        this.bestFix = cached;
        if (!requestFusion()) {
            if (this.bestFix != null) {
                deliver(this.bestFix);
                return;
            }
            this.running = false;
            this.callback.onError("定位不可用，请检查系统定位开关");
            return;
        }
        this.timeoutTask = new Runnable() { // from class: com.lumina.weather.util.Locator.1
            @Override // java.lang.Runnable
            public void run() {
                Locator.this.finish();
            }
        };
        this.ui.postDelayed(this.timeoutTask, TIMEOUT_MS);
    }

    private void finish() {
        if (!this.running) {
            return;
        }
        if (this.timeoutTask != null) {
            this.ui.removeCallbacks(this.timeoutTask);
            this.timeoutTask = null;
        }
        stopUpdates();
        if (this.bestFix != null) {
            deliver(this.bestFix);
            return;
        }
        this.running = false;
        this.callback.onError("3 秒内未获取到定位，请到开阔处或开启 GPS 后重试");
    }

    private void deliver(Location location) {
        stopUpdates();
        if (this.timeoutTask != null) {
            this.ui.removeCallbacks(this.timeoutTask);
            this.timeoutTask = null;
        }
        this.callback.onProgress("解析地名…");
        final double latitude = location.getLatitude();
        final double longitude = location.getLongitude();
        new Thread(new Runnable() { // from class: com.lumina.weather.util.Locator.2
            @Override // java.lang.Runnable
            public void run() {
                try {
                    final Models.City cityReverseGeocode = WeatherApi.reverseGeocode(latitude, longitude);
                    Locator.this.ui.post(new Runnable() { // from class: com.lumina.weather.util.Locator.2.1
                        @Override // java.lang.Runnable
                        public void run() {
                            // stop() 之后不再回调，避免操作已销毁的 Activity
                            if (!Locator.this.running) {
                                return;
                            }
                            Locator.this.running = false;
                            Locator.this.callback.onLocated(cityReverseGeocode);
                        }
                    });
                } catch (Exception e) {
                    Locator.this.ui.post(new Runnable() { // from class: com.lumina.weather.util.Locator.2.2
                        @Override // java.lang.Runnable
                        public void run() {
                            if (!Locator.this.running) {
                                return;
                            }
                            Locator.this.running = false;
                            Locator.this.callback.onError("定位解析失败，请重试");
                        }
                    });
                }
            }
        }).start();
    }

    private Location bestLastKnown(long j, float f) {
        Location location = null;
        long jCurrentTimeMillis = System.currentTimeMillis();
        for (String str : new String[]{"network", "fused", "passive", "gps"}) {
            try {
                Location lastKnownLocation = this.lm.getLastKnownLocation(str);
                if (lastKnownLocation != null && jCurrentTimeMillis - lastKnownLocation.getTime() <= j && (f <= 0.0f || lastKnownLocation.getAccuracy() <= f) && (location == null || lastKnownLocation.getAccuracy() < location.getAccuracy())) {
                    location = lastKnownLocation;
                }
            } catch (Exception e) {
            }
        }
        return location;
    }

    private boolean requestFusion() {
        this.locListener = new LocationListener() { // from class: com.lumina.weather.util.Locator.3
            @Override // android.location.LocationListener
            public void onLocationChanged(Location location) {
                if (location == null) {
                    return;
                }
                float accuracy = location.getAccuracy();
                if (Locator.this.bestFix == null || accuracy < Locator.this.bestFix.getAccuracy()) {
                    Locator.this.bestFix = location;
                }
                if (accuracy > 0.0f) {
                    Locator.this.callback.onProgress(Tips.locatingWithAccuracy(Math.round(accuracy)));
                }
                if (accuracy > 0.0f && accuracy <= ACCEPT_ACCURACY_M) {
                    Locator.this.finish();
                }
            }

            @Override // android.location.LocationListener
            public void onStatusChanged(String str, int i, Bundle bundle) {
            }

            @Override // android.location.LocationListener
            public void onProviderEnabled(String str) {
            }

            @Override // android.location.LocationListener
            public void onProviderDisabled(String str) {
            }
        };
        boolean z = false;
        for (String str : new String[]{"network", "fused", "passive", "gps"}) {
            try {
                if (this.lm.isProviderEnabled(str)) {
                    this.lm.requestLocationUpdates(str, 0L, 0.0f, this.locListener, Looper.getMainLooper());
                    z = true;
                }
            } catch (Exception e) {
            }
        }
        return z;
    }

    private void stopUpdates() {
        if (this.lm != null && this.locListener != null) {
            try {
                this.lm.removeUpdates(this.locListener);
            } catch (Exception e) {
            }
        }
        this.locListener = null;
    }
}
