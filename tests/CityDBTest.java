/*
 * Author: 一苇杭之 · Copyright ©2026 Lrtwjhs
 */

import com.lumina.weather.model.Models;
import com.lumina.weather.util.CityDB;
import java.util.ArrayList;

/** 本地城市库检索：中文子串 / 全拼 / 首字母，大小写不敏感。跑在真实 CityDB/CityData 上。 */
public class CityDBTest {
    static int fail = 0;
    static void check(boolean ok, String msg) {
        if (!ok) { System.out.println("  FAIL " + msg); fail++; }
    }
    static String firstName(ArrayList<Models.City> r) {
        return r.isEmpty() ? "" : r.get(0).name;
    }
    static boolean contains(ArrayList<Models.City> r, String name) {
        for (Models.City c : r) if (c.name.equals(name)) return true;
        return false;
    }

    public static void main(String[] a) {
        // 预热幂等：preload 可重复调用，且不影响后续检索结果
        CityDB.preload();
        CityDB.preload();
        check("上海".equals(firstName(CityDB.search("上海"))), "preload 后检索仍正常");

        // 中文：单字「上」前缀命中上海
        check(contains(CityDB.search("上"), "上海"), "搜「上」应命中上海");
        check("上海".equals(firstName(CityDB.search("上海"))), "搜「上海」首条应是上海");
        check(contains(CityDB.search("上海市"), "上海"), "搜「上海市」应命中上海");

        // 地级市（原在线接口因过滤搜不到）
        check("石家庄".equals(firstName(CityDB.search("石家庄"))), "搜「石家庄」首条应是石家庄");
        check(contains(CityDB.search("延边"), "延边"), "搜「延边」应命中自治州");
        check(contains(CityDB.search("阿里"), "阿里"), "搜「阿里」应命中地区");

        // 首字母：sh / SH / s 大小写都行
        check(contains(CityDB.search("sh"), "上海"), "首字母 sh 应命中上海");
        check(contains(CityDB.search("SH"), "上海"), "首字母 SH 应命中上海");
        check(contains(CityDB.search("s"), "上海") || contains(CityDB.search("s"), "深圳"), "首字母 s 应命中上海/深圳");

        // 首字母多字：sjz → 石家庄
        check(contains(CityDB.search("sjz"), "石家庄"), "首字母 sjz 应命中石家庄");

        // 全拼：shanghai / shang 前缀
        check("上海".equals(firstName(CityDB.search("shanghai"))), "全拼 shanghai 首条应是上海");
        check(contains(CityDB.search("shang"), "上海"), "全拼前缀 shang 应命中上海");

        // 直辖市
        check("北京".equals(firstName(CityDB.search("北京"))), "搜「北京」首条应是北京");

        // 边界：无结果 / 空 / null
        check(CityDB.search("zzzz").isEmpty(), "搜 zzzz 应为空");
        check(CityDB.search("").isEmpty(), "空输入应为空");
        check(CityDB.search(null).isEmpty(), "null 应为空");

        System.out.println(fail == 0 ? "ALL PASS" : "FAILED " + fail);
    }
}
