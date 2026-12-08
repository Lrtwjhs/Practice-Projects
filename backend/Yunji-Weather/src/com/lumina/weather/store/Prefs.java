/*
 * Author: 一苇杭之 · Copyright ©2026 Lrtwjhs
 */

package com.lumina.weather.store;

import android.content.Context;
import android.content.SharedPreferences;
import com.lumina.weather.model.Models;
import java.util.ArrayList;
import java.util.Iterator;
import org.json.JSONArray;
import org.json.JSONObject;

/* JADX INFO: loaded from: C:\Users\Admin\AppData\Local\Temp\yunjia_apk\classes.dex */
public class Prefs {
    public static final int MAX_CITIES = 10;
    private static final String SP = "lumina_weather";
    private static Prefs inst;
    private final SharedPreferences sp;

    private Prefs(Context context) {
        this.sp = context.getApplicationContext().getSharedPreferences(SP, 0);
    }

    public static synchronized Prefs get(Context context) {
        if (inst == null) {
            inst = new Prefs(context);
        }
        return inst;
    }

    public static Models.City defaultCity() {
        Models.City city = new Models.City();
        city.name = "北京";
        city.admin = "北京市";
        city.country = "中国";
        city.lat = 39.9042d;
        city.lon = 116.4074d;
        return city;
    }

    public static boolean isDefaultCity(Models.City city) {
        return city != null && !city.located && "北京".equals(city.name);
    }

    public ArrayList<Models.City> getCities() {
        ArrayList<Models.City> arrayList = new ArrayList<>();
        try {
            JSONArray jSONArray = new JSONArray(this.sp.getString("cities", "[]"));
            for (int i = 0; i < jSONArray.length(); i++) {
                arrayList.add(Models.City.fromJson(jSONArray.getJSONObject(i)));
            }
        } catch (Exception e) {
        }
        boolean changed = false;

        // 定位城不变量：全表最多一个，且恒在首位。
        // 正常流程不会写坏，但老版本数据、手工改过的 SP、以及「定位城被拖走」都可能破掉它；
        // 一旦有两个 located，定位回调只更新找到的第一个，另一个会永远停在旧数据上，
        // 城市页拖动也按「首位是否定位城」判断可拖范围，会错位。
        // 这里统一收敛：多出来的降级成普通城（不丢用户城市），唯一的挪回首位。
        int locatedAt = -1;
        for (int i = 0; i < arrayList.size(); i++) {
            if (!arrayList.get(i).located) {
                continue;
            }
            if (locatedAt < 0) {
                locatedAt = i;
            } else {
                arrayList.get(i).located = false;
                changed = true;
            }
        }
        if (locatedAt > 0) {
            arrayList.add(0, arrayList.remove(locatedAt));
            changed = true;
        }

        // 北京只在「首次初始化且城市全空」时补一次，用持久化标志 bootstrapped 区分
        // 「首装空」与「删光后空」：删光/只剩定位城时列表读回来为空，若没有标志就会
        // 被误当成首装又补一个北京，用户永远删不掉。升级安装时 cities 已有数据，
        // 首次读标志虽未置位但列表非空，同样不补。
        if (!this.sp.getBoolean("bootstrapped", false)) {
            this.sp.edit().putBoolean("bootstrapped", true).apply();
            if (arrayList.isEmpty()) {
                arrayList.add(defaultCity());
                changed = true;
            }
        }
        // 普通城超出 9 个按名额收敛（老版本按总数算上限，可能存下 10 个），
        // 定位城不受影响——它只与前一个定位城竞争
        while (manualQuotaUsed(arrayList) > MAX_CITIES - 1) {
            int i2 = -1;
            for (int i3 = arrayList.size() - 1; i3 >= 0; i3--) {
                if (!arrayList.get(i3).located) {
                    i2 = i3;
                    break;
                }
            }
            if (i2 < 0) {
                break;
            }
            arrayList.remove(i2);
            changed = true;
        }
        if (arrayList.size() > MAX_CITIES) {
            arrayList = new ArrayList<>(arrayList.subList(0, MAX_CITIES));
            changed = true;
        }
        if (changed) {
            saveCities(arrayList);
        }
        return arrayList;
    }

    /** 手动城市名额：总数减去定位城（定位城特殊，不占手动名额） */
    public static int manualQuotaUsed(ArrayList<Models.City> arrayList) {
        int n = arrayList.size();
        for (Models.City city : arrayList) {
            if (city.located) {
                n--;
            }
        }
        return n;
    }

    public void saveCities(ArrayList<Models.City> arrayList) {
        JSONArray jSONArray = new JSONArray();
        try {
            Iterator<Models.City> it = arrayList.iterator();
            while (it.hasNext()) {
                jSONArray.put(it.next().toJson());
            }
        } catch (Exception e) {
        }
        this.sp.edit().putString("cities", jSONArray.toString()).apply();
    }

    public int getCurrentIndex() {
        return this.sp.getInt("current_index", 0);
    }

    public void setCurrentIndex(int i) {
        this.sp.edit().putInt("current_index", i).apply();
    }

    public String getCurrentKey() {
        return this.sp.getString("current_key", "");
    }

    public void setCurrentKey(String str) {
        this.sp.edit().putString("current_key", str).apply();
    }

    public int resolveIndex(ArrayList<Models.City> arrayList) {
        if (arrayList.isEmpty()) {
            return 0;
        }
        String currentKey = getCurrentKey();
        if (currentKey != null && !currentKey.isEmpty()) {
            for (int i = 0; i < arrayList.size(); i++) {
                if (arrayList.get(i).key().equals(currentKey)) {
                    return i;
                }
            }
        }
        int currentIndex = getCurrentIndex();
        int i2 = currentIndex >= 0 ? currentIndex : 0;
        return i2 > arrayList.size() + (-1) ? arrayList.size() - 1 : i2;
    }

    public void saveWeatherCache(String str, Models.Bundle bundle) {
        try {
            this.sp.edit().putString("cache_" + str, bundle.toJson().toString()).apply();
        } catch (Exception e) {
        }
    }

    public void clearWeatherCache(String str) {
        this.sp.edit().remove("cache_" + str).apply();
    }

    public Models.Bundle loadWeatherCache(String str) {
        try {
            String string = this.sp.getString("cache_" + str, null);
            if (string == null) {
                return null;
            }
            return Models.Bundle.fromJson(new JSONObject(string));
        } catch (Exception e) {
            return null;
        }
    }
}
