package org.json;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * JVM 测试替身：只实现产品代码用到的组织与解析能力，语义对齐 android.jar 里的 org.json。
 * 存在的意义：WeatherApi / Models / Prefs 的 JSON 往返与字段映射此前完全测不到，
 * 而 android.jar 里的 org.json 全是 Stub!，一调用就抛异常。
 */
public class JSONObject {

    public static final Object NULL = new Object() {
        @Override
        public boolean equals(Object o) {
            return o == this || o == null;
        }

        @Override
        public String toString() {
            return "null";
        }
    };

    private final LinkedHashMap<String, Object> map;

    public JSONObject() {
        this.map = new LinkedHashMap<>();
    }

    public JSONObject(String json) throws JSONException {
        this.map = Parser.parseObjectStrict(json);
    }

    JSONObject(LinkedHashMap<String, Object> source) {
        this.map = new LinkedHashMap<>(source);
    }

    LinkedHashMap<String, Object> raw() {
        return this.map;
    }

    /* ---------------- put ---------------- */

    public JSONObject put(String name, boolean value) throws JSONException {
        map.put(name, value);
        return this;
    }

    public JSONObject put(String name, double value) throws JSONException {
        // 对齐真实 org.json：NaN / 无穷不可序列化，写入即抛。
        // 替身若静默写 null，会把真机上「缓存写入失败」这类问题藏起来
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            throw new JSONException("Forbidden numeric value: " + value);
        }
        map.put(name, value);
        return this;
    }

    public JSONObject put(String name, int value) throws JSONException {
        map.put(name, value);
        return this;
    }

    public JSONObject put(String name, long value) throws JSONException {
        map.put(name, value);
        return this;
    }

    public JSONObject put(String name, Object value) throws JSONException {
        if (name == null) {
            throw new JSONException("Null key");
        }
        map.put(name, value == null ? NULL : value);
        return this;
    }

    /* ---------------- opt ---------------- */

    public boolean has(String name) {
        return map.containsKey(name);
    }

    public Object opt(String name) {
        return map.get(name);
    }

    public String optString(String name) {
        return optString(name, "");
    }

    public String optString(String name, String fallback) {
        Object o = map.get(name);
        if (o == null || o == NULL) {
            return fallback;
        }
        return String.valueOf(o);
    }

    public double optDouble(String name) {
        return optDouble(name, Double.NaN);
    }

    public double optDouble(String name, double fallback) {
        Object o = map.get(name);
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

    public int optInt(String name) {
        return optInt(name, 0);
    }

    public int optInt(String name, int fallback) {
        Object o = map.get(name);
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

    public long optLong(String name) {
        return optLong(name, 0L);
    }

    public long optLong(String name, long fallback) {
        Object o = map.get(name);
        if (o instanceof Number) {
            return ((Number) o).longValue();
        }
        if (o instanceof String) {
            try {
                return (long) Double.parseDouble((String) o);
            } catch (NumberFormatException e) {
                return fallback;
            }
        }
        return fallback;
    }

    public boolean optBoolean(String name) {
        return optBoolean(name, false);
    }

    public boolean optBoolean(String name, boolean fallback) {
        Object o = map.get(name);
        if (o instanceof Boolean) {
            return (Boolean) o;
        }
        if (o instanceof String) {
            String s = (String) o;
            if ("true".equalsIgnoreCase(s)) return true;
            if ("false".equalsIgnoreCase(s)) return false;
        }
        return fallback;
    }

    public JSONObject optJSONObject(String name) {
        Object o = map.get(name);
        return o instanceof JSONObject ? (JSONObject) o : null;
    }

    public JSONArray optJSONArray(String name) {
        Object o = map.get(name);
        return o instanceof JSONArray ? (JSONArray) o : null;
    }

    /* ---------------- 严格取值（产品未用，测试自证用） ---------------- */

    public Object get(String name) throws JSONException {
        Object o = map.get(name);
        if (o == null) {
            throw new JSONException("No value for " + name);
        }
        return o;
    }

    public int length() {
        return map.size();
    }

    public Collection<String> keySet() {
        return new ArrayList<>(map.keySet());
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        Writer.writeObject(this, sb);
        return sb.toString();
    }

    /* ================= 递归下降解析器 ================= */

    static final class Parser {
        private final String src;
        private int pos;

        Parser(String src) {
            this.src = src == null ? "" : src;
        }

        static LinkedHashMap<String, Object> parseObjectStrict(String json) throws JSONException {
            Parser p = new Parser(json);
            p.skipWs();
            Object o = p.readValue();
            if (!(o instanceof JSONObject)) {
                throw new JSONException("Value is not a JSON object");
            }
            p.skipWs();
            if (p.pos < p.src.length()) {
                throw new JSONException("Trailing characters at " + p.pos);
            }
            return new LinkedHashMap<>(((JSONObject) o).map);
        }

        void skipWs() {
            while (pos < src.length()) {
                char c = src.charAt(pos);
                if (c == ' ' || c == '\t' || c == '\n' || c == '\r') {
                    pos++;
                } else {
                    break;
                }
            }
        }

        private char peek() throws JSONException {
            if (pos >= src.length()) {
                throw new JSONException("Unexpected end of input");
            }
            return src.charAt(pos);
        }

        Object readValue() throws JSONException {
            skipWs();
            char c = peek();
            switch (c) {
                case '{':
                    return readObject();
                case '[':
                    return readArray();
                case '"':
                    return readString();
                case 't':
                    expect("true");
                    return Boolean.TRUE;
                case 'f':
                    expect("false");
                    return Boolean.FALSE;
                case 'n':
                    expect("null");
                    return NULL;
                default:
                    return readNumber();
            }
        }

        private void expect(String word) throws JSONException {
            if (!src.startsWith(word, pos)) {
                throw new JSONException("Expected " + word + " at " + pos);
            }
            pos += word.length();
        }

        private JSONObject readObject() throws JSONException {
            expectChar('{');
            LinkedHashMap<String, Object> m = new LinkedHashMap<>();
            skipWs();
            if (peek() == '}') {
                pos++;
                return new JSONObject(m);
            }
            while (true) {
                skipWs();
                String key = readString();
                skipWs();
                expectChar(':');
                Object value = readValue();
                m.put(key, value);
                skipWs();
                char c = peek();
                if (c == ',') {
                    pos++;
                } else if (c == '}') {
                    pos++;
                    return new JSONObject(m);
                } else {
                    throw new JSONException("Expected , or } at " + pos);
                }
            }
        }

        private JSONArray readArray() throws JSONException {
            expectChar('[');
            ArrayList<Object> list = new ArrayList<>();
            skipWs();
            if (peek() == ']') {
                pos++;
                return new JSONArray(list);
            }
            while (true) {
                list.add(readValue());
                skipWs();
                char c = peek();
                if (c == ',') {
                    pos++;
                } else if (c == ']') {
                    pos++;
                    return new JSONArray(list);
                } else {
                    throw new JSONException("Expected , or ] at " + pos);
                }
            }
        }

        private void expectChar(char want) throws JSONException {
            if (peek() != want) {
                throw new JSONException("Expected " + want + " at " + pos);
            }
            pos++;
        }

        private String readString() throws JSONException {
            expectChar('"');
            StringBuilder sb = new StringBuilder();
            while (true) {
                if (pos >= src.length()) {
                    throw new JSONException("Unterminated string");
                }
                char c = src.charAt(pos++);
                if (c == '"') {
                    return sb.toString();
                }
                if (c == '\\') {
                    if (pos >= src.length()) {
                        throw new JSONException("Unterminated escape");
                    }
                    char e = src.charAt(pos++);
                    switch (e) {
                        case '"': sb.append('"'); break;
                        case '\\': sb.append('\\'); break;
                        case '/': sb.append('/'); break;
                        case 'b': sb.append('\b'); break;
                        case 'f': sb.append('\f'); break;
                        case 'n': sb.append('\n'); break;
                        case 'r': sb.append('\r'); break;
                        case 't': sb.append('\t'); break;
                        case 'u':
                            if (pos + 4 > src.length()) {
                                throw new JSONException("Bad unicode escape");
                            }
                            sb.append((char) Integer.parseInt(src.substring(pos, pos + 4), 16));
                            pos += 4;
                            break;
                        default:
                            throw new JSONException("Bad escape \\" + e);
                    }
                } else {
                    sb.append(c);
                }
            }
        }

        private Object readNumber() throws JSONException {
            int start = pos;
            if (pos < src.length() && (src.charAt(pos) == '-' || src.charAt(pos) == '+')) {
                pos++;
            }
            boolean isDouble = false;
            while (pos < src.length()) {
                char c = src.charAt(pos);
                if (c >= '0' && c <= '9') {
                    pos++;
                } else if (c == '.' || c == 'e' || c == 'E' || c == '-' || c == '+') {
                    if (c == '.' || c == 'e' || c == 'E') isDouble = true;
                    pos++;
                } else {
                    break;
                }
            }
            String num = src.substring(start, pos);
            if (num.isEmpty()) {
                throw new JSONException("Not a number at " + start);
            }
            try {
                if (isDouble) {
                    return Double.parseDouble(num);
                }
                long l = Long.parseLong(num);
                if (l >= Integer.MIN_VALUE && l <= Integer.MAX_VALUE) {
                    return (int) l;
                }
                return l;
            } catch (NumberFormatException e) {
                throw new JSONException("Bad number " + num);
            }
        }
    }

    /* ================= 序列化 ================= */

    static final class Writer {
        static void writeObject(JSONObject o, StringBuilder sb) {
            sb.append('{');
            boolean first = true;
            for (Map.Entry<String, Object> e : o.map.entrySet()) {
                if (!first) sb.append(',');
                first = false;
                writeString(e.getKey(), sb);
                sb.append(':');
                writeValue(e.getValue(), sb);
            }
            sb.append('}');
        }

        static void writeArray(JSONArray a, StringBuilder sb) {
            sb.append('[');
            for (int i = 0; i < a.raw().size(); i++) {
                if (i > 0) sb.append(',');
                writeValue(a.raw().get(i), sb);
            }
            sb.append(']');
        }

        static void writeValue(Object v, StringBuilder sb) {
            if (v == null || v == NULL) {
                sb.append("null");
            } else if (v instanceof JSONObject) {
                writeObject((JSONObject) v, sb);
            } else if (v instanceof JSONArray) {
                writeArray((JSONArray) v, sb);
            } else if (v instanceof Boolean) {
                sb.append(v.toString());
            } else if (v instanceof Number) {
                double d = ((Number) v).doubleValue();
                if (Double.isNaN(d) || Double.isInfinite(d)) {
                    sb.append("null");
                } else if (v instanceof Integer || v instanceof Long) {
                    sb.append(v.toString());
                } else {
                    // 与 org.json 一致：整数值的 double 也按整数写，避免 3.0 vs 3 的往返差异
                    if (d == Math.rint(d) && Math.abs(d) < 1e15) {
                        sb.append((long) d);
                    } else {
                        sb.append(d);
                    }
                }
            } else {
                writeString(String.valueOf(v), sb);
            }
        }

        static void writeString(String s, StringBuilder sb) {
            sb.append('"');
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                switch (c) {
                    case '"': sb.append("\\\""); break;
                    case '\\': sb.append("\\\\"); break;
                    case '\n': sb.append("\\n"); break;
                    case '\r': sb.append("\\r"); break;
                    case '\t': sb.append("\\t"); break;
                    case '\b': sb.append("\\b"); break;
                    case '\f': sb.append("\\f"); break;
                    default:
                        if (c < 0x20) {
                            sb.append(String.format("\\u%04x", (int) c));
                        } else {
                            sb.append(c);
                        }
                }
            }
            sb.append('"');
        }
    }
}
