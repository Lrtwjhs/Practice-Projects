/*
 * Author: 一苇杭之 · Copyright ©2026 Lrtwjhs
 */

package com.lumina.weather.util;

import com.lumina.weather.model.Models;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Locale;

/**
 * 本地城市库检索：中文子串 / 全拼 / 首字母 三类模糊匹配，大小写不敏感。
 *
 * 覆盖范围只有 {@link CityData} 里的地级市/直辖市一级（区县、乡镇不在内），
 * 命中即返回、不再走网络；本地无结果时由调用方回退 Open-Meteo 在线搜索。
 * 匹配只在主线程调用（392 条纯内存遍历，微秒级），所以直接复用 {@link Entry#score}
 * 做排序键，不额外建临时对象。
 */
public final class CityDB {

    private CityDB() {
    }

    private static ArrayList<Entry> entries;

    private static final class Entry {
        String name;        // 短名：石家庄
        String extName;     // 全名：石家庄市 / 延边朝鲜族自治州
        String admin;       // 上级省全名：河北省
        String fullPinyin;  // 去空格全拼：shijiazhuang
        String initials;    // 首字母：sjz
        double lat;
        double lon;
        int score;
    }

    private static void ensureLoaded() {
        if (entries != null) {
            return;
        }
        ArrayList<Entry> list = new ArrayList<>(CityData.DATA.length);
        for (String line : CityData.DATA) {
            String[] f = line.split("\t", -1);
            if (f.length < 6) {
                continue;
            }
            Entry e = new Entry();
            e.name = f[0];
            e.extName = f[1];
            e.admin = f[2];
            StringBuilder full = new StringBuilder();
            StringBuilder ini = new StringBuilder();
            for (String word : f[3].split(" ")) {
                if (word.isEmpty()) {
                    continue;
                }
                full.append(word);
                ini.append(word.charAt(0));
            }
            e.fullPinyin = full.toString();
            e.initials = ini.toString();
            try {
                e.lat = Double.parseDouble(f[4]);
                e.lon = Double.parseDouble(f[5]);
            } catch (NumberFormatException ex) {
                continue;
            }
            list.add(e);
        }
        entries = list;
    }

    /** 预热：提前解析 392 条数据并缓存，城市页打开时调用，首次搜索零解析开销。幂等。 */
    public static void preload() {
        ensureLoaded();
    }

    /** 检索：命中返回（最多 8 条），无命中返回空列表。 */
    public static ArrayList<Models.City> search(String q) {
        ensureLoaded();
        ArrayList<Models.City> out = new ArrayList<>();
        String raw = q == null ? "" : q.trim();
        if (raw.isEmpty()) {
            return out;
        }
        boolean chinese = hasChinese(raw);
        String lower = raw.toLowerCase(Locale.US);

        ArrayList<Entry> hit = new ArrayList<>();
        for (Entry e : entries) {
            int score = chinese ? matchChinese(e, raw) : matchPinyin(e, lower);
            if (score > 0) {
                e.score = score;
                hit.add(e);
            }
        }
        Collections.sort(hit, new Comparator<Entry>() {
            @Override
            public int compare(Entry a, Entry b) {
                if (a.score != b.score) {
                    return a.score - b.score;
                }
                int ln = a.name.length() - b.name.length();
                if (ln != 0) {
                    return ln;
                }
                return a.name.compareTo(b.name);
            }
        });
        int n = Math.min(8, hit.size());
        for (int i = 0; i < n; i++) {
            out.add(toCity(hit.get(i)));
        }
        return out;
    }

    /** 中文：精确 > 前缀 > 短名子串 > 全名子串。单字「上」也能前缀命中「上海」。 */
    private static int matchChinese(Entry e, String q) {
        if (e.name.equals(q)) {
            return 1;
        }
        if (e.name.startsWith(q)) {
            return 2;
        }
        if (e.name.contains(q)) {
            return 3;
        }
        if (e.extName.contains(q)) {
            return 4;
        }
        return 0;
    }

    /** 拼音：首字母全等 > 首字母前缀 > 全拼全等 > 全拼前缀。sh / SH / shang / shanghai 都能命中。 */
    private static int matchPinyin(Entry e, String lower) {
        if (e.initials.equals(lower)) {
            return 10;
        }
        if (e.initials.startsWith(lower)) {
            return 11;
        }
        if (e.fullPinyin.equals(lower)) {
            return 12;
        }
        if (e.fullPinyin.startsWith(lower)) {
            return 13;
        }
        return 0;
    }

    private static Models.City toCity(Entry e) {
        Models.City c = new Models.City();
        c.name = e.name;
        c.admin = e.admin;
        c.country = "中国";
        c.lat = e.lat;
        c.lon = e.lon;
        return c;
    }

    private static boolean hasChinese(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= 19968 && c <= 40869) {
                return true;
            }
        }
        return false;
    }
}
