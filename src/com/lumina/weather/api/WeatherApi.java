/*
 * Author: 一苇杭之 · Copyright ©2026 Lrtwjhs
 */

package com.lumina.weather.api;

import com.lumina.weather.model.Models;
import com.lumina.weather.util.Http;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

/* JADX INFO: loaded from: C:\Users\Admin\AppData\Local\Temp\yunjia_apk\classes.dex */
public class WeatherApi {
    /* 等待空气质量接口的上限，超时则本次按不可用处理 */
    private static final long AQI_JOIN_MS = 15000L;

    private static boolean isCityLevel(String str) {
        return "PPLC".equals(str) || "PPLA".equals(str) || "PPLA2".equals(str);
    }

    private static boolean isDistrictName(String str) {
        return str.endsWith("区") || str.endsWith("县") || str.endsWith("旗") || str.endsWith("市") || str.endsWith("林区") || str.endsWith("特区") || str.endsWith("街道") || str.endsWith("乡") || str.endsWith("镇");
    }

    private static ArrayList<Models.City> dedupe(ArrayList<Models.City> arrayList) {
        boolean z;
        ArrayList<Models.City> arrayList2 = new ArrayList<>();
        for (Models.City city : arrayList) {
            Iterator<Models.City> it = arrayList2.iterator();
            while (true) {
                if (!it.hasNext()) {
                    z = false;
                    break;
                }
                Models.City next = it.next();
                if (next.name.equals(city.name) && next.admin.equals(city.admin)) {
                    z = true;
                    break;
                }
            }
            if (!z) {
                arrayList2.add(city);
            }
        }
        return arrayList2;
    }

    private static String trimCitySuffix(String str) {
        return (str.length() < 3 || !str.endsWith("市")) ? str : str.substring(0, str.length() - 1);
    }

    private static boolean hasChinese(String str) {
        for (int i = 0; i < str.length(); i++) {
            char cCharAt = str.charAt(i);
            if (cCharAt >= 19968 && cCharAt <= 40869) {
                return true;
            }
        }
        return false;
    }

    private static void collect(String str, ArrayList<Models.City> arrayList, ArrayList<Models.City> arrayList2) throws Exception {
        JSONArray jSONArrayOptJSONArray = new JSONObject(Http.get("https://geocoding-api.open-meteo.com/v1/search?count=50&language=zh&format=json&name=" + URLEncoder.encode(str, "UTF-8"))).optJSONArray("results");
        if (jSONArrayOptJSONArray != null) {
            for (int i = 0; i < jSONArrayOptJSONArray.length(); i++) {
                JSONObject jSONObjectOptJSONObject = jSONArrayOptJSONArray.optJSONObject(i);
                if (jSONObjectOptJSONObject != null) {
                    String strOptString = jSONObjectOptJSONObject.optString("name", "");
                    if (!strOptString.isEmpty()) {
                        Models.City city = new Models.City();
                        city.name = trimCitySuffix(strOptString);
                        city.admin = jSONObjectOptJSONObject.optString("admin1", "");
                        city.country = jSONObjectOptJSONObject.optString("country", "");
                        city.lat = jSONObjectOptJSONObject.optDouble("latitude", Double.NaN);
                        city.lon = jSONObjectOptJSONObject.optDouble("longitude", Double.NaN);
                        city.population = jSONObjectOptJSONObject.optLong("population", 0L);
                        // 没有经纬的结果既存不进缓存也无法查天气（URL 里会出现 NaN），
                        // 与其留一个点了就报错的条目，不如直接丢掉
                        if (Double.isNaN(city.lat) || Double.isNaN(city.lon)
                                || Double.isInfinite(city.lat) || Double.isInfinite(city.lon)) {
                            continue;
                        }
                        if (isCityLevel(jSONObjectOptJSONObject.optString("feature_code", ""))) {
                            arrayList.add(city);
                        } else if (city.population >= 100000) {
                            arrayList2.add(city);
                        }
                    }
                }
            }
        }
    }

    public static ArrayList<Models.City> searchCity(String str) throws Exception {
        ArrayList arrayList = new ArrayList();
        ArrayList arrayList2 = new ArrayList();
        collect(str, arrayList, arrayList2);
        if (hasChinese(str) && arrayList.size() < 3 && !str.endsWith("市") && !str.endsWith("区") && !str.endsWith("县") && !str.endsWith("旗")) {
            collect(str + "市", arrayList, new ArrayList());
        }
        if (!arrayList.isEmpty()) {
            arrayList2 = arrayList;
        }
        ArrayList<Models.City> arrayListDedupe = dedupe(arrayList2);
        Collections.sort(arrayListDedupe, new Comparator<Models.City>() { // from class: com.lumina.weather.api.WeatherApi.1
            @Override // java.util.Comparator
            public int compare(Models.City city, Models.City city2) {
                if (city.population == city2.population) {
                    return 0;
                }
                return city.population > city2.population ? -1 : 1;
            }
        });
        return arrayListDedupe.size() > 8 ? new ArrayList<>(arrayListDedupe.subList(0, 8)) : arrayListDedupe;
    }

    // 取行政区划中最深的三级，返回 {最深层, 上一级, 上上级}
    private static String[] pickLastLevels(JSONObject jSONObject, String str) {
        String[] strArr = {"", "", ""};
        int[] iArr = {Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        JSONArray jSONArrayOptJSONArray = jSONObject == null ? null : jSONObject.optJSONArray("administrative");
        if (jSONArrayOptJSONArray != null) {
            for (int i = 0; i < jSONArrayOptJSONArray.length(); i++) {
                JSONObject jSONObjectOptJSONObject = jSONArrayOptJSONArray.optJSONObject(i);
                if (jSONObjectOptJSONObject != null) {
                    int iOptInt = jSONObjectOptJSONObject.optInt("adminLevel", 0);
                    String strOptString = jSONObjectOptJSONObject.optString("name", "");
                    if (iOptInt >= 4 && !strOptString.isEmpty() && !strOptString.equals(str) && !"中国".equals(strOptString) && !"中华人民共和国".equals(strOptString) && isDistrictName(strOptString) && !strOptString.equals(strArr[0]) && !strOptString.equals(strArr[1]) && !strOptString.equals(strArr[2])) {
                        for (int i2 = 0; i2 < 3; i2++) {
                            if (iOptInt > iArr[i2]) {
                                for (int i3 = 2; i3 > i2; i3--) {
                                    iArr[i3] = iArr[i3 - 1];
                                    strArr[i3] = strArr[i3 - 1];
                                }
                                iArr[i2] = iOptInt;
                                strArr[i2] = strOptString;
                                break;
                            }
                        }
                    }
                }
            }
        }
        return strArr;
    }

    private static boolean isStreetLevel(String str) {
        return str.endsWith("街道") || str.endsWith("乡") || str.endsWith("镇");
    }

    public static Models.City reverseGeocode(double d, double d2) {
        Models.City city = new Models.City();
        city.lat = d;
        city.lon = d2;
        city.located = true;
        // 主源 api-bdc.io
        try {
            Models.City c = parseBdc(new JSONObject(Http.get(String.format(Locale.US, "https://api-bdc.io/data/reverse-geocode-client?latitude=%f&longitude=%f&localityLanguage=zh-Hans", Double.valueOf(d), Double.valueOf(d2)), 5000, 5000)), city);
            if (c != null) {
                return c;
            }
        } catch (Exception e) {
        }
        // 备源 photon（OSM 数据，免 key）
        try {
            Models.City c = parsePhoton(new JSONObject(Http.get(String.format(Locale.US, "https://photon.komoot.io/reverse?lon=%f&lat=%f&lang=zh", Double.valueOf(d2), Double.valueOf(d)), 5000, 5000)), city);
            if (c != null) {
                return c;
            }
        } catch (Exception e2) {
        }
        // 兜底：反查服务都不可用时用坐标兜住，保证「已定位到」永远有下文
        city.name = "当前位置";
        city.detail = String.format(Locale.US, "%.2f°N %.2f°E", d, d2);
        return city;
    }

    private static Models.City parseBdc(JSONObject jSONObject, Models.City city) {
        String strOptString = jSONObject.optString("countryName", "");
        String strOptString2 = jSONObject.optString("principalSubdivision", "");
        String strOptString3 = jSONObject.optString("city", "");
        String strOptString4 = jSONObject.optString("locality", "");
        String[] strArr = pickLastLevels(jSONObject.optJSONObject("localityInfo"), strOptString);
        city.country = strOptString;
        if (!strArr[0].isEmpty()) {
            if (isStreetLevel(strArr[0]) && !strArr[1].isEmpty()) {
                city.name = strArr[1];
                city.detail = strArr[0];
                city.admin = strArr[2];
            } else {
                city.name = strArr[0];
                city.admin = strArr[1];
            }
            return city;
        }
        if (!strOptString4.isEmpty()) {
            city.name = strOptString4;
            city.admin = strOptString3;
        } else if (!strOptString3.isEmpty()) {
            city.name = strOptString3;
            city.admin = strOptString2;
        } else if (!strOptString2.isEmpty()) {
            city.name = strOptString2;
        } else {
            return null;
        }
        return city;
    }

    private static Models.City parsePhoton(JSONObject jSONObject, Models.City city) {
        JSONArray jSONArray = jSONObject.optJSONArray("features");
        if (jSONArray == null || jSONArray.length() == 0) {
            return null;
        }
        JSONObject jSONObjectFeature = jSONArray.optJSONObject(0);
        // features[0] 可能不是对象，也可能没有 properties（OSM 里个别要素只带 geometry）：
        // 原先直接 .optJSONObject("properties") 再取字段会 NPE，被外层 catch 吞掉后
        // 本该显示的地名被降级成「当前位置 + 坐标」
        JSONObject jSONObjectProps = jSONObjectFeature == null ? null : jSONObjectFeature.optJSONObject("properties");
        if (jSONObjectProps == null) {
            return null;
        }
        String strName = jSONObjectProps.optString("name", "");
        String strCity = jSONObjectProps.optString("city", "");
        String strState = jSONObjectProps.optString("state", "");
        String strCountry = jSONObjectProps.optString("country", "");
        city.country = strCountry;
        if (!strCity.isEmpty()) {
            city.name = strCity;
            city.admin = strState;
        } else if (!strName.isEmpty()) {
            city.name = strName;
            city.admin = strState;
        } else if (!strState.isEmpty()) {
            city.name = strState;
        } else {
            return null;
        }
        return city;
    }

    /**
     * 数组下标取值并挡掉 NaN / 无穷。
     * JSONArray.optDouble(i) 没有「默认值」重载，接口给的 null 会原样变成 NaN；
     * 这些值会直接进曲线绘制和文案拼装，必须先过滤。
     */
    private static double at(JSONArray jSONArray, int i, double d) {
        if (jSONArray == null) {
            return d;
        }
        double dOptDouble = jSONArray.optDouble(i);
        return (Double.isNaN(dOptDouble) || Double.isInfinite(dOptDouble)) ? d : dOptDouble;
    }

    private static void parseCurrent(JSONObject jSONObject, Models.Current current) {
        if (jSONObject != null) {
            // 全部给 0 兜底：Open-Meteo 在个别时段会把字段给成 null，optDouble 无默认值时
            // 返回 NaN，会一路传到 Math.round()（显示成 0°）和 sameCurrent（误判成「没变」）
            current.temp = jSONObject.optDouble("temperature_2m", 0.0d);
            current.feelsLike = jSONObject.optDouble("apparent_temperature", 0.0d);
            current.humidity = jSONObject.optInt("relative_humidity_2m");
            current.isDay = jSONObject.optInt("is_day", 1) == 1;
            current.weatherCode = jSONObject.optInt("weather_code");
            current.cloudCover = jSONObject.optDouble("cloud_cover", 0.0d);
            current.pressure = jSONObject.optDouble("surface_pressure", 0.0d);
            current.windSpeed = jSONObject.optDouble("wind_speed_10m", 0.0d);
            current.windDir = jSONObject.optInt("wind_direction_10m");
            current.time = jSONObject.optString("time");
        }
    }

    public static Models.Current fetchCurrent(Models.City city) throws Exception {
        JSONObject jSONObject = new JSONObject(Http.get(String.format(Locale.US, "https://api.open-meteo.com/v1/forecast?latitude=%f&longitude=%f&current=temperature_2m,relative_humidity_2m,apparent_temperature,is_day,weather_code,cloud_cover,surface_pressure,wind_speed_10m,wind_direction_10m&timezone=auto", Double.valueOf(city.lat), Double.valueOf(city.lon))));
        Models.Current current = new Models.Current();
        parseCurrent(jSONObject.optJSONObject("current"), current);
        return current;
    }

    public static Models.Bundle fetch(Models.City city) throws Exception {
        Models.Bundle bundle = new Models.Bundle();
        bundle.city = city;
        bundle.fetchTime = System.currentTimeMillis();
        // 空气质量与主预报互不依赖，并行取，省掉一次往返等待
        final Models.Aqi remoteAqi = new Models.Aqi();
        final String strAqiUrl = String.format(Locale.US, "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=%f&longitude=%f&current=us_aqi,pm2_5,pm10,ozone,nitrogen_dioxide&timezone=auto", Double.valueOf(city.lat), Double.valueOf(city.lon));
        Thread aqiThread = new Thread(new Runnable() { // from class: com.lumina.weather.api.WeatherApi.2
            @Override // java.lang.Runnable
            public void run() {
                try {
                    JSONObject jSONObject = new JSONObject(Http.get(strAqiUrl)).optJSONObject("current");
                    if (jSONObject != null) {
                        remoteAqi.usAqi = jSONObject.optDouble("us_aqi", -1.0d);
                        remoteAqi.pm25 = jSONObject.optDouble("pm2_5", -1.0d);
                        remoteAqi.pm10 = jSONObject.optDouble("pm10", -1.0d);
                        remoteAqi.o3 = jSONObject.optDouble("ozone", -1.0d);
                        remoteAqi.no2 = jSONObject.optDouble("nitrogen_dioxide", -1.0d);
                    }
                } catch (Exception e) {
                }
            }
        });
        aqiThread.start();
        JSONObject jSONObject = new JSONObject(Http.get(String.format(Locale.US, "https://api.open-meteo.com/v1/forecast?latitude=%f&longitude=%f&current=temperature_2m,relative_humidity_2m,apparent_temperature,is_day,weather_code,cloud_cover,surface_pressure,wind_speed_10m,wind_direction_10m&hourly=temperature_2m,weather_code,precipitation_probability,visibility&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset,uv_index_max,precipitation_probability_max,wind_speed_10m_max&timezone=auto&forecast_days=15&wind_speed_unit=kmh", Double.valueOf(city.lat), Double.valueOf(city.lon))));
        parseCurrent(jSONObject.optJSONObject("current"), bundle.current);
        JSONObject jSONObjectOptJSONObject = jSONObject.optJSONObject("hourly");
        if (jSONObjectOptJSONObject != null) {
            JSONArray jSONArrayOptJSONArray = jSONObjectOptJSONObject.optJSONArray("time");
            JSONArray jSONArrayOptJSONArray2 = jSONObjectOptJSONObject.optJSONArray("temperature_2m");
            JSONArray jSONArrayOptJSONArray3 = jSONObjectOptJSONObject.optJSONArray("weather_code");
            JSONArray jSONArrayOptJSONArray4 = jSONObjectOptJSONObject.optJSONArray("precipitation_probability");
            JSONArray jSONArrayOptJSONArray5 = jSONObjectOptJSONObject.optJSONArray("visibility");
            if (jSONArrayOptJSONArray != null) {
                String strSubstring = bundle.current.time.length() >= 13 ? bundle.current.time.substring(0, 13) : "";
                int i = 0;
                while (true) {
                    if (i >= jSONArrayOptJSONArray.length()) {
                        i = 0;
                        break;
                    }
                    String strOptString = jSONArrayOptJSONArray.optString(i);
                    if (!strSubstring.isEmpty() && strOptString.startsWith(strSubstring)) {
                        break;
                    }
                    i++;
                }
                for (int i2 = i; i2 < jSONArrayOptJSONArray.length() && bundle.hours.size() < 25; i2++) {
                    Models.Hourly hourly = new Models.Hourly();
                    hourly.time = jSONArrayOptJSONArray.optString(i2);
                    double dTemp = at(jSONArrayOptJSONArray2, i2, Double.NaN);
                    if (Double.isNaN(dTemp)) {
                        // 缺值沿用上一个小时，曲线才不会突然掉到 0 度；整段都缺则跳过后面的补位
                        if (bundle.hours.isEmpty()) {
                            dTemp = 0.0d;
                        } else {
                            dTemp = bundle.hours.get(bundle.hours.size() - 1).temp;
                        }
                    }
                    hourly.temp = dTemp;
                    if (jSONArrayOptJSONArray3 != null) {
                        hourly.code = jSONArrayOptJSONArray3.optInt(i2);
                    }
                    if (jSONArrayOptJSONArray4 != null) {
                        hourly.precipProb = jSONArrayOptJSONArray4.optInt(i2);
                    }
                    bundle.hours.add(hourly);
                }
                if (jSONArrayOptJSONArray5 != null && i < jSONArrayOptJSONArray5.length()) {
                    // visibility 是米，个别地区模型给 null：只在拿到有效值时才覆盖，
                    // 否则原本会写成 NaN，详情页显示「能见度 NaN 公里」
                    double dVis = at(jSONArrayOptJSONArray5, i, Double.NaN);
                    if (!Double.isNaN(dVis)) {
                        bundle.current.visibility = dVis / 1000.0d;
                    }
                }
            }
        }
        JSONObject jSONObjectOptJSONObject2 = jSONObject.optJSONObject("daily");
        if (jSONObjectOptJSONObject2 != null) {
            JSONArray jSONArrayOptJSONArray6 = jSONObjectOptJSONObject2.optJSONArray("time");
            JSONArray jSONArrayOptJSONArray7 = jSONObjectOptJSONObject2.optJSONArray("weather_code");
            JSONArray jSONArrayOptJSONArray8 = jSONObjectOptJSONObject2.optJSONArray("temperature_2m_max");
            JSONArray jSONArrayOptJSONArray9 = jSONObjectOptJSONObject2.optJSONArray("temperature_2m_min");
            JSONArray jSONArrayOptJSONArray10 = jSONObjectOptJSONObject2.optJSONArray("sunrise");
            JSONArray jSONArrayOptJSONArray11 = jSONObjectOptJSONObject2.optJSONArray("sunset");
            JSONArray jSONArrayOptJSONArray12 = jSONObjectOptJSONObject2.optJSONArray("uv_index_max");
            JSONArray jSONArrayOptJSONArray13 = jSONObjectOptJSONObject2.optJSONArray("precipitation_probability_max");
            JSONArray jSONArrayOptJSONArray14 = jSONObjectOptJSONObject2.optJSONArray("wind_speed_10m_max");
            if (jSONArrayOptJSONArray6 != null) {
                for (int i3 = 0; i3 < jSONArrayOptJSONArray6.length(); i3++) {
                    Models.Daily daily = new Models.Daily();
                    daily.date = jSONArrayOptJSONArray6.optString(i3);
                    if (jSONArrayOptJSONArray7 != null) {
                        daily.code = jSONArrayOptJSONArray7.optInt(i3);
                    }
                    daily.tMax = at(jSONArrayOptJSONArray8, i3, 0.0d);
                    daily.tMin = at(jSONArrayOptJSONArray9, i3, 0.0d);
                    if (jSONArrayOptJSONArray10 != null) {
                        daily.sunrise = jSONArrayOptJSONArray10.optString(i3);
                    }
                    if (jSONArrayOptJSONArray11 != null) {
                        daily.sunset = jSONArrayOptJSONArray11.optString(i3);
                    }
                    daily.uvMax = at(jSONArrayOptJSONArray12, i3, 0.0d);
                    if (jSONArrayOptJSONArray13 != null) {
                        daily.precipProbMax = jSONArrayOptJSONArray13.optInt(i3);
                    }
                    daily.windMax = at(jSONArrayOptJSONArray14, i3, 0.0d);
                    bundle.days.add(daily);
                }
            }
        }
        try {
            aqiThread.join(AQI_JOIN_MS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        // 线程未按时完成时不赋值，空气质量按不可用处理（与原来请求失败一致）
        if (!aqiThread.isAlive()) {
            bundle.aqi = remoteAqi;
        }
        return bundle;
    }
}
