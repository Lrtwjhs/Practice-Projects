package com.lumina.weather.model;

import java.util.ArrayList;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/* JADX INFO: loaded from: C:\Users\Admin\AppData\Local\Temp\yunjia_apk\classes.dex */
public class Models {

    public static class Aqi {
        public double usAqi = -1.0d;
        public double pm25 = -1.0d;
        public double pm10 = -1.0d;
        public double o3 = -1.0d;
        public double no2 = -1.0d;
    }

    public static class Current {
        public double cloudCover;
        public double feelsLike;
        public int humidity;
        public boolean isDay;
        public double pressure;
        public double temp;
        public String time = "";
        public double visibility;
        public int weatherCode;
        public int windDir;
        public double windSpeed;
    }

    public static class Daily {
        public int code;
        public int precipProbMax;
        public double tMax;
        public double tMin;
        public double uvMax;
        public double windMax;
        public String date = "";
        public String sunrise = "";
        public String sunset = "";
    }

    public static class Hourly {
        public int code;
        public int precipProb;
        public double temp;
        public String time = "";
    }

    public static class City {
        public double lat;
        public boolean located;
        public double lon;
        public long population;
        public String name = "";
        public String admin = "";
        public String country = "";
        public String detail = "";

        public JSONObject toJson() throws JSONException {
            JSONObject jSONObject = new JSONObject();
            jSONObject.put("name", this.name);
            jSONObject.put("admin", this.admin);
            jSONObject.put("country", this.country);
            jSONObject.put("detail", this.detail);
            jSONObject.put("lat", this.lat);
            jSONObject.put("lon", this.lon);
            jSONObject.put("located", this.located);
            return jSONObject;
        }

        public static City fromJson(JSONObject jSONObject) {
            City city = new City();
            city.name = jSONObject.optString("name");
            city.admin = jSONObject.optString("admin");
            city.country = jSONObject.optString("country");
            city.detail = jSONObject.optString("detail");
            city.lat = jSONObject.optDouble("lat");
            city.lon = jSONObject.optDouble("lon");
            city.located = jSONObject.optBoolean("located");
            return city;
        }

        public String subtitle() {
            String str = "";
            if (this.admin != null && !this.admin.isEmpty() && !this.admin.equals(this.name)) {
                str = "" + this.admin;
            }
            if (this.country != null && !this.country.isEmpty() && !this.country.equals(this.name)) {
                if (!str.isEmpty()) {
                    str = str + " · ";
                }
                return str + this.country;
            }
            return str;
        }

        public String key() {
            return String.format(Locale.US, "%.4f_%.4f", Double.valueOf(this.lat), Double.valueOf(this.lon));
        }
    }

    public static class Bundle {
        public City city;
        public long fetchTime;
        public Current current = new Current();
        public ArrayList<Hourly> hours = new ArrayList<>();
        public ArrayList<Daily> days = new ArrayList<>();
        public Aqi aqi = new Aqi();

        public JSONObject toJson() throws JSONException {
            JSONObject jSONObject = new JSONObject();
            jSONObject.put("city", this.city.toJson());
            jSONObject.put("fetchTime", this.fetchTime);
            JSONObject jSONObject2 = new JSONObject();
            jSONObject2.put("temp", this.current.temp);
            jSONObject2.put("feelsLike", this.current.feelsLike);
            jSONObject2.put("pressure", this.current.pressure);
            jSONObject2.put("cloudCover", this.current.cloudCover);
            jSONObject2.put("visibility", this.current.visibility);
            jSONObject2.put("windSpeed", this.current.windSpeed);
            jSONObject2.put("humidity", this.current.humidity);
            jSONObject2.put("windDir", this.current.windDir);
            jSONObject2.put("weatherCode", this.current.weatherCode);
            jSONObject2.put("isDay", this.current.isDay);
            jSONObject2.put("time", this.current.time);
            jSONObject.put("current", jSONObject2);
            JSONArray jSONArray = new JSONArray();
            for (Hourly hourly : this.hours) {
                JSONObject jSONObject3 = new JSONObject();
                jSONObject3.put("time", hourly.time);
                jSONObject3.put("temp", hourly.temp);
                jSONObject3.put("code", hourly.code);
                jSONObject3.put("pp", hourly.precipProb);
                jSONArray.put(jSONObject3);
            }
            jSONObject.put("hours", jSONArray);
            JSONArray jSONArray2 = new JSONArray();
            for (Daily daily : this.days) {
                JSONObject jSONObject4 = new JSONObject();
                jSONObject4.put("date", daily.date);
                jSONObject4.put("code", daily.code);
                jSONObject4.put("tMax", daily.tMax);
                jSONObject4.put("tMin", daily.tMin);
                jSONObject4.put("sunrise", daily.sunrise);
                jSONObject4.put("sunset", daily.sunset);
                jSONObject4.put("uvMax", daily.uvMax);
                jSONObject4.put("ppm", daily.precipProbMax);
                jSONObject4.put("windMax", daily.windMax);
                jSONArray2.put(jSONObject4);
            }
            jSONObject.put("days", jSONArray2);
            JSONObject jSONObject5 = new JSONObject();
            jSONObject5.put("usAqi", this.aqi.usAqi);
            jSONObject5.put("pm25", this.aqi.pm25);
            jSONObject5.put("pm10", this.aqi.pm10);
            jSONObject5.put("o3", this.aqi.o3);
            jSONObject5.put("no2", this.aqi.no2);
            jSONObject.put("aqi", jSONObject5);
            return jSONObject;
        }

        public static Bundle fromJson(JSONObject jSONObject) {
            JSONObject jSONObjectCity = jSONObject.optJSONObject("city");
            if (jSONObjectCity == null) {
                // 缺城市字段的缓存无意义：交回 null 让上层重新请求，
                // 原先会在这里 NPE 然后被 loadWeatherCache 静默吞掉，看着像"缓存永远不生效"
                return null;
            }
            Bundle bundle = new Bundle();
            bundle.city = City.fromJson(jSONObjectCity);
            bundle.fetchTime = jSONObject.optLong("fetchTime");
            JSONObject jSONObjectOptJSONObject = jSONObject.optJSONObject("current");
            if (jSONObjectOptJSONObject != null) {
                bundle.current.temp = jSONObjectOptJSONObject.optDouble("temp");
                bundle.current.feelsLike = jSONObjectOptJSONObject.optDouble("feelsLike");
                bundle.current.pressure = jSONObjectOptJSONObject.optDouble("pressure");
                bundle.current.cloudCover = jSONObjectOptJSONObject.optDouble("cloudCover");
                bundle.current.visibility = jSONObjectOptJSONObject.optDouble("visibility");
                bundle.current.windSpeed = jSONObjectOptJSONObject.optDouble("windSpeed");
                bundle.current.humidity = jSONObjectOptJSONObject.optInt("humidity");
                bundle.current.windDir = jSONObjectOptJSONObject.optInt("windDir");
                bundle.current.weatherCode = jSONObjectOptJSONObject.optInt("weatherCode");
                bundle.current.isDay = jSONObjectOptJSONObject.optBoolean("isDay", true);
                bundle.current.time = jSONObjectOptJSONObject.optString("time");
            }
            JSONArray jSONArrayOptJSONArray = jSONObject.optJSONArray("hours");
            if (jSONArrayOptJSONArray != null) {
                for (int i = 0; i < jSONArrayOptJSONArray.length(); i++) {
                    JSONObject jSONObjectOptJSONObject2 = jSONArrayOptJSONArray.optJSONObject(i);
                    Hourly hourly = new Hourly();
                    hourly.time = jSONObjectOptJSONObject2.optString("time");
                    hourly.temp = jSONObjectOptJSONObject2.optDouble("temp");
                    hourly.code = jSONObjectOptJSONObject2.optInt("code");
                    hourly.precipProb = jSONObjectOptJSONObject2.optInt("pp");
                    bundle.hours.add(hourly);
                }
            }
            JSONArray jSONArrayOptJSONArray2 = jSONObject.optJSONArray("days");
            if (jSONArrayOptJSONArray2 != null) {
                for (int i2 = 0; i2 < jSONArrayOptJSONArray2.length(); i2++) {
                    JSONObject jSONObjectOptJSONObject3 = jSONArrayOptJSONArray2.optJSONObject(i2);
                    Daily daily = new Daily();
                    daily.date = jSONObjectOptJSONObject3.optString("date");
                    daily.code = jSONObjectOptJSONObject3.optInt("code");
                    daily.tMax = jSONObjectOptJSONObject3.optDouble("tMax");
                    daily.tMin = jSONObjectOptJSONObject3.optDouble("tMin");
                    daily.sunrise = jSONObjectOptJSONObject3.optString("sunrise");
                    daily.sunset = jSONObjectOptJSONObject3.optString("sunset");
                    daily.uvMax = jSONObjectOptJSONObject3.optDouble("uvMax");
                    daily.precipProbMax = jSONObjectOptJSONObject3.optInt("ppm");
                    daily.windMax = jSONObjectOptJSONObject3.optDouble("windMax");
                    bundle.days.add(daily);
                }
            }
            JSONObject jSONObjectOptJSONObject4 = jSONObject.optJSONObject("aqi");
            if (jSONObjectOptJSONObject4 != null) {
                bundle.aqi.usAqi = jSONObjectOptJSONObject4.optDouble("usAqi", -1.0d);
                bundle.aqi.pm25 = jSONObjectOptJSONObject4.optDouble("pm25", -1.0d);
                bundle.aqi.pm10 = jSONObjectOptJSONObject4.optDouble("pm10", -1.0d);
                bundle.aqi.o3 = jSONObjectOptJSONObject4.optDouble("o3", -1.0d);
                bundle.aqi.no2 = jSONObjectOptJSONObject4.optDouble("no2", -1.0d);
            }
            return bundle;
        }
    }
}
