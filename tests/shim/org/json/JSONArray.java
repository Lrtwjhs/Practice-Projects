package org.json;

import java.util.ArrayList;
import java.util.List;

/** JVM 测试替身，语义对齐 android.jar 里的 org.json.JSONArray。 */
public class JSONArray {

    private final ArrayList<Object> list;

    public JSONArray() {
        this.list = new ArrayList<>();
    }

    public JSONArray(String json) throws JSONException {
        JSONObject.Parser p = new JSONObject.Parser(json);
        p.skipWs();
        Object o = p.readValue();
        if (!(o instanceof JSONArray)) {
            throw new JSONException("Value is not a JSON array");
        }
        this.list = new ArrayList<>(((JSONArray) o).list);
    }

    JSONArray(List<Object> source) {
        this.list = new ArrayList<>(source);
    }

    ArrayList<Object> raw() {
        return this.list;
    }

    public JSONArray put(Object value) {
        list.add(value == null ? JSONObject.NULL : value);
        return this;
    }

    public JSONArray put(int value) {
        list.add(value);
        return this;
    }

    public JSONArray put(double value) throws org.json.JSONException {
        // 同 JSONObject：真实 org.json 对 NaN / 无穷抛 JSONException
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            throw new org.json.JSONException("Forbidden numeric value: " + value);
        }
        list.add(value);
        return this;
    }

    public JSONArray put(long value) {
        list.add(value);
        return this;
    }

    public JSONArray put(boolean value) {
        list.add(value);
        return this;
    }

    public int length() {
        return list.size();
    }

    public Object opt(int index) {
        if (index < 0 || index >= list.size()) {
            return null;
        }
        return list.get(index);
    }

    public Object get(int index) throws JSONException {
        if (index < 0 || index >= list.size()) {
            throw new JSONException("Index " + index + " out of range");
        }
        return list.get(index);
    }

    public JSONObject getJSONObject(int index) throws JSONException {
        Object o = get(index);
        if (!(o instanceof JSONObject)) {
            throw new JSONException("Value at " + index + " is not a JSONObject");
        }
        return (JSONObject) o;
    }

    public JSONObject optJSONObject(int index) {
        Object o = opt(index);
        return o instanceof JSONObject ? (JSONObject) o : null;
    }

    public JSONArray optJSONArray(int index) {
        Object o = opt(index);
        return o instanceof JSONArray ? (JSONArray) o : null;
    }

    public String optString(int index) {
        Object o = opt(index);
        if (o == null || o == JSONObject.NULL) {
            return "";
        }
        return String.valueOf(o);
    }

    public double optDouble(int index) {
        return optDouble(index, Double.NaN);
    }

    public double optDouble(int index, double fallback) {
        Object o = opt(index);
        if (o instanceof Number) {
            return ((Number) o).doubleValue();
        }
        if (o instanceof String) {
            try {
                return Double.parseDouble((String) o);
            } catch (NumberFormatException e) {
                return fallback;
            }
        }
        return fallback;
    }

    public int optInt(int index) {
        return optInt(index, 0);
    }

    public int optInt(int index, int fallback) {
        Object o = opt(index);
        if (o instanceof Number) {
            return ((Number) o).intValue();
        }
        if (o instanceof String) {
            try {
                return (int) Double.parseDouble((String) o);
            } catch (NumberFormatException e) {
                return fallback;
            }
        }
        return fallback;
    }

    public boolean optBoolean(int index) {
        return optBoolean(index, false);
    }

    public boolean optBoolean(int index, boolean fallback) {
        Object o = opt(index);
        if (o instanceof Boolean) {
            return (Boolean) o;
        }
        return fallback;
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        JSONObject.Writer.writeArray(this, sb);
        return sb.toString();
    }
}
