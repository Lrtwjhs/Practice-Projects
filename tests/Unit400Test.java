import com.lumina.weather.util.Tips;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/**
 * 第四批：定位提示文案的契约。
 *
 * 前几批都在测「算得对不对」，这一批测「文案与判断是不是同一个来源」。
 * 背景：定位文案原先散在四处——定位器写「定位中…」和「定位中… 精度 Nm」，
 * 主页与城市页各写 startsWith("定位中") 分支。文案只要有一处改动，判断就静默失效：
 * 界面照旧显示文字，逻辑却走进另一条分支（顶栏不还原、精度被吞、切城误判）。
 * 这类缺陷不会被编译器和布局校验发现，只能靠契约测试盯住。
 *
 * 两组手段：
 *  G1~G3 常量与方法的形态（文案、前缀、精度拼接）
 *  G4    源码扫描：产品代码里不许再有带引号的字面量，必须走 Tips
 *  G5    扫描器自检：先证明「剔除注释」这套逻辑本身没写错，否则 G4 恒真
 */
public class Unit400Test {

    static int seq = 0;
    static int fail = 0;
    static final List<String> FAILS = new ArrayList<>();

    public static void main(String[] args) throws Exception {
        long t0 = System.currentTimeMillis();
        System.out.println("Unit400Test");

        g1_forms();
        g2_isLocating();
        g3_accuracy();
        g4_sources();
        g5_scannerSelfCheck();

        long ms = System.currentTimeMillis() - t0;
        System.out.println();
        System.out.println("---------------- 汇总 ----------------");
        System.out.println("断言总数 " + seq + "，通过 " + (seq - fail) + "，失败 " + fail + "，耗时 " + ms + " ms");
        if (fail > 0) {
            System.out.println("缺陷清单：");
            for (String s : FAILS) System.out.println("  " + s);
            System.out.println("FAILED " + fail + "/" + seq);
            System.exit(1);
        } else {
            System.out.println("ALL PASS（" + seq + " 项）");
        }
    }

    /* ================= 断言工具 ================= */

    static void check(String desc, boolean ok) {
        seq++;
        if (!ok) {
            fail++;
            FAILS.add(String.format("T%03d %s", seq, desc));
            System.out.println(String.format("  [FAIL] T%03d %s", seq, desc));
        }
    }

    static void eq(String desc, Object want, Object got) {
        boolean ok = want == null ? got == null : want.equals(got);
        check(desc + (ok ? "" : "（期望 " + want + "，实际 " + got + "）"), ok);
    }

    /* ================= G1 文案形态 ================= */

    static void g1_forms() {
        System.out.println("[G1] 文案形态");
        check("LOCATING 非空", Tips.LOCATING != null && Tips.LOCATING.length() > 0);
        check("LOCATING 以省略号结尾", Tips.LOCATING.endsWith("…"));
        check("LOCATING 不以空白结尾", !Tips.LOCATING.endsWith(" ") && !Tips.LOCATING.endsWith("\u3000"));
        check("LOCATING 不含换行", Tips.LOCATING.indexOf('\n') < 0 && Tips.LOCATING.indexOf('\r') < 0);
        check("LOCATING_PREFIX 非空", Tips.LOCATING_PREFIX != null && Tips.LOCATING_PREFIX.length() > 0);
        check("LOCATING 以前缀开头（两者必须同源）", Tips.LOCATING.startsWith(Tips.LOCATING_PREFIX));
        check("前缀不能等于整句（否则带省略号的完整文案会被当成普通城名）",
                !Tips.LOCATING_PREFIX.equals(Tips.LOCATING));
        check("LOCATED 以空格结尾（拼地名才不会粘字）", Tips.LOCATED.endsWith(" "));
        eq("LOCATED 去掉空格是「已定位到」", "已定位到", Tips.LOCATED.trim());
        check("ACCURACY_MARK 前后都留空格", Tips.ACCURACY_MARK.startsWith(" ")
                && Tips.ACCURACY_MARK.endsWith(" "));
        check("ACCURACY_MARK 不含数字（数字由方法拼）", Tips.ACCURACY_MARK.indexOf('0') < 0
                && Tips.ACCURACY_MARK.indexOf('9') < 0);
        check("两条文案不同一句", !Tips.LOCATING.equals(Tips.LOCATED));
    }

    /* ================= G2 isLocating 判定 ================= */

    static void g2_isLocating() {
        System.out.println("[G2] isLocating 判定");
        eq("null -> false", false, Tips.isLocating(null));
        eq("空串 -> false", false, Tips.isLocating(""));
        eq("空格 -> false", false, Tips.isLocating("   "));
        eq("完整文案 -> true", true, Tips.isLocating(Tips.LOCATING));
        eq("前缀本身 -> true", true, Tips.isLocating(Tips.LOCATING_PREFIX));
        eq("带精度 -> true", true, Tips.isLocating(Tips.locatingWithAccuracy(25)));
        eq("换半角三点仍 -> true（只比前缀，不认省略号）", true, Tips.isLocating("定位中..."));
        eq("普通城名 -> false", false, Tips.isLocating("北京"));
        eq("成功文案 -> false（不能被当成定位中）", false, Tips.isLocating(Tips.LOCATED + "北京"));
        eq("只有「定位」-> false（前缀不完整）", false, Tips.isLocating("定位"));
        eq("前面多字 -> false", false, Tips.isLocating("正在定位中"));
        eq("尾部多字 -> true（前缀匹配即可）", true, Tips.isLocating("定位中… 精度 25m 已更新"));
        eq("纯英文 -> false", false, Tips.isLocating("locating"));
        eq("省略号单独 -> false", false, Tips.isLocating("…"));
    }

    /* ================= G3 精度拼接 ================= */

    static void g3_accuracy() {
        System.out.println("[G3] 精度拼接");
        eq("25m 精确等值", "定位中… 精度 25m", Tips.locatingWithAccuracy(25));
        eq("0m 精确等值", "定位中… 精度 0m", Tips.locatingWithAccuracy(0));
        eq("999m 精确等值", "定位中… 精度 999m", Tips.locatingWithAccuracy(999));

        int[] samples = new int[]{1, 5, 12, 25, 47, 100, 999, 5000};
        boolean allPrefix = true;
        boolean allMark = true;
        boolean allSuffix = true;
        for (int m : samples) {
            String s = Tips.locatingWithAccuracy(m);
            allPrefix &= s.startsWith(Tips.LOCATING);
            allMark &= s.contains(Tips.ACCURACY_MARK);
            allSuffix &= s.endsWith(m + "m");
            check("精度 " + m + "m 仍被判为定位中", Tips.isLocating(s));
        }
        check("全部以 LOCATING 开头（精度只是后缀，不另起一句）", allPrefix);
        check("全部含 ACCURACY_MARK", allMark);
        check("全部以「数字+m」收尾", allSuffix);

        // 边界：定位精度理论上不会是 0 或负数，但拼接口不能因此崩
        boolean noThrow = true;
        try {
            Tips.locatingWithAccuracy(-5);
            Tips.locatingWithAccuracy(Integer.MAX_VALUE);
            Tips.locatingWithAccuracy(Integer.MIN_VALUE);
        } catch (Throwable t) {
            noThrow = false;
        }
        check("负数与 Integer 边界不抛异常", noThrow);
        check("负数精度仍以文案开头", Tips.locatingWithAccuracy(-5).startsWith(Tips.LOCATING));
        eq("MAX_VALUE 不被截断", true, Tips.locatingWithAccuracy(Integer.MAX_VALUE).contains("2147483647"));
    }

    /* ================= G4 源码里不许再写字面量 ================= */

    static void g4_sources() {
        System.out.println("[G4] 源码归一");
        File root = projectRoot();
        if (root == null) {
            System.out.println("  [SKIP] 未定位到项目根，跳过源码扫描（不影响其余断言）");
            return;
        }
        String locator = readCode(root, "src/com/lumina/weather/util/Locator.java");
        String main = readCode(root, "src/com/lumina/weather/MainActivity.java");
        String city = readCode(root, "src/com/lumina/weather/CityActivity.java");
        if (locator == null || main == null || city == null) {
            check("三个源码文件都能读到", false);
            return;
        }
        check("三个源码文件都能读到", true);
        // 注释里会拿「定位中」当说明文字（本次改动就是这种注释），先剔除再扫描，
        // 否则扫到注释就红，测试会变成没人愿意维护的噪音
        locator = stripComments(locator);
        main = stripComments(main);
        city = stripComments(city);

        eq("Locator 不再硬编码「定位中…」", 0, count(locator, "\"定位中"));
        eq("主页不再硬编码「定位中」", 0, count(main, "\"定位中"));
        eq("城市页不再硬编码「定位中」", 0, count(city, "\"定位中"));

        check("Locator 走 Tips.LOCATING", count(locator, "Tips.LOCATING") >= 1);
        check("Locator 的精度文案走 Tips.locatingWithAccuracy",
                count(locator, "Tips.locatingWithAccuracy") >= 1);
        check("Locator 不再手拼「精度」后缀", count(locator, " 精度 ") == 0);
        check("主页的判断走 Tips.isLocating", count(main, "Tips.isLocating") >= 1);
        check("城市页的判断走 Tips.isLocating", count(city, "Tips.isLocating") >= 1);
        eq("主页不再手写 startsWith 定位中", 0, count(main, "startsWith(\"定位中\")"));
        eq("城市页不再手写 startsWith 定位中", 0, count(city, "startsWith(\"定位中\")"));

        // 「已定位到」也必须只有一个来源：否则提示条与判断各说各话
        eq("Locator 不碰成功文案", 0, count(locator, "\"已定位到"));
        eq("城市页不硬编码成功文案", 0, count(city, "\"已定位到"));
        check("主页的成功提示走 Tips.LOCATED", count(main, "Tips.LOCATED") >= 1);
    }

    /* ================= G5 扫描器自检 ================= */

    static void g5_scannerSelfCheck() {
        System.out.println("[G5] 扫描器自检");
        // 没有这一组，G4 就是自说自话：注释里带引号的说明文字一旦被当代码扫描，
        // 或者字符串被误当注释剔掉，G4 会恒真/恒假而无人察觉。

        check("行注释被剔除", count(stripComments("// 这里写\"定位中\"\nint a = 1;"), "\"定位中\"") == 0);
        check("块注释被剔除", count(stripComments("/* \"定位中…\" */ int a = 1;"), "\"定位中\"") == 0);
        check("多行块注释被剔除", count(stripComments("/*\n\"定位中\"\n*/\nint a;"), "\"定位中\"") == 0);
        check("字符串里的内容保留（否则扫描失效）",
                count(stripComments("String s = \"定位中…\";"), "\"定位中") == 1);
        check("字符串里的 // 不被当注释",
                count(stripComments("String u = \"http://a\";"), "http://a") == 1);
        check("字符串后再跟注释，只剔注释",
                count(stripComments("String u = \"http://a\"; // \"定位中\""), "\"定位中\"") == 0
                        && count(stripComments("String u = \"http://a\"; // x"), "http://a") == 1);
        check("转义引号不提前结束字符串",
                count(stripComments("String e = \"a\\\"b\"; /* x */"), "a\\\"b") == 1);
        check("字符字面量里的引号不干扰",
                count(stripComments("char c = '\"'; /* \"定位中\" */"), "\"定位中\"") == 0);
        check("未闭合的块注释不越界",
                count(stripComments("int a; /* 未闭合 \"定位中\""), "int a;") == 1);

        // count 工具本身也要对：重叠、多次、零次
        eq("count 命中 0 次", 0, count("abcabc", "z"));
        eq("count 命中 2 次", 2, count("abcabc", "abc"));
        eq("count 空针视为 0", 0, count("abc", ""));

        // 真源码反证：注释里确实出现过「定位中」这种说明文字，扫描必须把它判为无害
        File root = projectRoot();
        if (root != null) {
            String main = readCode(root, "src/com/lumina/weather/MainActivity.java");
            if (main != null) {
                check("主页注释里出现「定位中」，但带引号的字面量已清零（证明剔除注释生效）",
                        main.contains("定位中") && count(stripComments(main), "\"定位中") == 0);
            }
        }
    }

    /* ================= 工具 ================= */

    static File projectRoot() {
        // 优先由 class 位置反推：.../build/classes_test/ -> build -> 项目根，不依赖调用目录
        try {
            File loc = new File(Tips.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            File build = loc.getParentFile();
            File root = build == null ? null : build.getParentFile();
            if (root != null && new File(root, "src/com/lumina/weather/util/Locator.java").isFile()) {
                return root;
            }
        } catch (Throwable ignored) {
            // 落到 cwd
        }
        File cwd = new File(System.getProperty("user.dir", "."));
        if (new File(cwd, "src/com/lumina/weather/util/Locator.java").isFile()) {
            return cwd;
        }
        return null;
    }

    static String readCode(File root, String rel) {
        try {
            byte[] b = Files.readAllBytes(new File(root, rel).toPath());
            return new String(b, StandardCharsets.UTF_8);
        } catch (Throwable t) {
            System.out.println("  [SKIP] 读不到 " + rel + "：" + t.getClass().getSimpleName());
            return null;
        }
    }

    static int count(String hay, String needle) {
        if (hay == null || needle == null || needle.isEmpty()) {
            return 0;
        }
        int c = 0;
        int i = 0;
        while ((i = hay.indexOf(needle, i)) >= 0) {
            c++;
            i += needle.length();
        }
        return c;
    }

    /**
     * 剔除行注释与块注释，保留字符串/字符字面量原样。
     * 必须认字符串，否则 "http://..." 会被截断；必须认转义，否则 \" 会提前收尾。
     */
    static String stripComments(String src) {
        if (src == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(src.length());
        int n = src.length();
        int i = 0;
        while (i < n) {
            char c = src.charAt(i);
            if (c == '"' || c == '\'') {
                char quote = c;
                sb.append(c);
                i++;
                while (i < n) {
                    char d = src.charAt(i);
                    if (d == '\\' && i + 1 < n) {
                        sb.append(d).append(src.charAt(i + 1));
                        i += 2;
                        continue;
                    }
                    sb.append(d);
                    i++;
                    if (d == quote) {
                        break;
                    }
                }
                continue;
            }
            if (c == '/' && i + 1 < n && src.charAt(i + 1) == '/') {
                while (i < n && src.charAt(i) != '\n') {
                    i++;
                }
                continue;
            }
            if (c == '/' && i + 1 < n && src.charAt(i + 1) == '*') {
                i += 2;
                while (i + 1 < n && !(src.charAt(i) == '*' && src.charAt(i + 1) == '/')) {
                    i++;
                }
                i = Math.min(n, i + 2);
                continue;
            }
            sb.append(c);
            i++;
        }
        return sb.toString();
    }
}
