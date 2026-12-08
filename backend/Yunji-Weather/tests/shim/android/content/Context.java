package android.content;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * JVM 测试替身，签名对齐 android.jar 的 android.content.Context。
 * 只在测试里用于给 Prefs 供给内存版 SharedPreferences；不模拟任何真实的系统服务。
 */
public class Context {

    /** 全局「设备存储」，同一进程内 Prefs 单例共用，便于模拟卸载重装/多实例 */
    private static final ConcurrentHashMap<String, MemPrefs> STORE = new ConcurrentHashMap<>();

    public Context getApplicationContext() {
        return this;
    }

    public SharedPreferences getSharedPreferences(String name, int mode) {
        MemPrefs p = STORE.get(name);
        if (p == null) {
            MemPrefs created = new MemPrefs();
            p = STORE.putIfAbsent(name, created);
            if (p == null) {
                p = created;
            }
        }
        return p;
    }

    /** 测试辅助：清空全部已存数据（模拟全新安装） */
    public static void wipe() {
        STORE.clear();
    }

    /** 测试辅助：清掉某个 SP 文件 */
    public static void wipe(String name) {
        STORE.remove(name);
    }

    /** 内存版 SharedPreferences，apply/commit 都是同步写，便于断言 */
    static final class MemPrefs implements SharedPreferences {
        private final HashMap<String, Object> data = new HashMap<>();

        @Override
        public String getString(String key, String defValue) {
            Object o = data.get(key);
            return o instanceof String ? (String) o : defValue;
        }

        @Override
        @SuppressWarnings("unchecked")
        public Set<String> getStringSet(String key, Set<String> defValues) {
            Object o = data.get(key);
            return o instanceof Set ? (Set<String>) o : defValues;
        }

        @Override
        public int getInt(String key, int defValue) {
            Object o = data.get(key);
            return o instanceof Number ? ((Number) o).intValue() : defValue;
        }

        @Override
        public long getLong(String key, long defValue) {
            Object o = data.get(key);
            return o instanceof Number ? ((Number) o).longValue() : defValue;
        }

        @Override
        public float getFloat(String key, float defValue) {
            Object o = data.get(key);
            return o instanceof Number ? ((Number) o).floatValue() : defValue;
        }

        @Override
        public boolean getBoolean(String key, boolean defValue) {
            Object o = data.get(key);
            return o instanceof Boolean ? (Boolean) o : defValue;
        }

        @Override
        public boolean contains(String key) {
            return data.containsKey(key);
        }

        @Override
        public Editor edit() {
            return new MemEditor(this);
        }

        int size() {
            return data.size();
        }

        Set<String> keys() {
            return new HashSet<>(data.keySet());
        }
    }

    static final class MemEditor implements SharedPreferences.Editor {
        private final MemPrefs target;
        private final HashMap<String, Object> staged = new HashMap<>();
        private final Set<String> removed = new HashSet<>();
        private boolean clearAll;

        MemEditor(MemPrefs target) {
            this.target = target;
        }

        @Override
        public SharedPreferences.Editor putString(String key, String value) {
            staged.put(key, value);
            return this;
        }

        @Override
        public SharedPreferences.Editor putStringSet(String key, Set<String> values) {
            staged.put(key, new HashSet<>(values));
            return this;
        }

        @Override
        public SharedPreferences.Editor putInt(String key, int value) {
            staged.put(key, value);
            return this;
        }

        @Override
        public SharedPreferences.Editor putLong(String key, long value) {
            staged.put(key, value);
            return this;
        }

        @Override
        public SharedPreferences.Editor putFloat(String key, float value) {
            staged.put(key, value);
            return this;
        }

        @Override
        public SharedPreferences.Editor putBoolean(String key, boolean value) {
            staged.put(key, value);
            return this;
        }

        @Override
        public SharedPreferences.Editor remove(String key) {
            removed.add(key);
            return this;
        }

        @Override
        public SharedPreferences.Editor clear() {
            clearAll = true;
            return this;
        }

        @Override
        public boolean commit() {
            apply();
            return true;
        }

        @Override
        public void apply() {
            if (clearAll) {
                target.data.clear();
            }
            for (String k : removed) {
                target.data.remove(k);
            }
            target.data.putAll(staged);
        }
    }
}
