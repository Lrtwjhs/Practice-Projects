package android.graphics;

/**
 * JVM 测试替身：android.jar 里的 Color 全是 throw new RuntimeException("Stub!")，
 * 想在纯 JVM 上验证 aqiColor / bannerColor 这类纯算术方法，必须有一个能真算的实现。
 * 只实现产品代码用到的方法，签名与 android.jar 完全一致，保证字节码能解析。
 */
public class Color {

    public static final int BLACK = 0xFF000000;
    public static final int WHITE = 0xFFFFFFFF;
    public static final int TRANSPARENT = 0;

    public static int alpha(int color) {
        return color >>> 24;
    }

    public static int red(int color) {
        return (color >> 16) & 0xFF;
    }

    public static int green(int color) {
        return (color >> 8) & 0xFF;
    }

    public static int blue(int color) {
        return color & 0xFF;
    }

    public static int rgb(int red, int green, int blue) {
        return 0xFF000000 | (red << 16) | (green << 8) | blue;
    }

    public static int argb(int alpha, int red, int green, int blue) {
        return (alpha << 24) | (red << 16) | (green << 8) | blue;
    }

    public static int parseColor(String colorString) {
        if (colorString == null) {
            throw new IllegalArgumentException("Unknown color");
        }
        if (colorString.charAt(0) == '#') {
            long color = Long.parseLong(colorString.substring(1), 16);
            if (colorString.length() == 7) {
                color |= 0x00000000FF000000L;
            } else if (colorString.length() == 9) {
                // #ARGB
                long a = (color >> 12) & 0xF;
                long r = (color >> 8) & 0xF;
                long g = (color >> 4) & 0xF;
                long b = color & 0xF;
                color = 0x00000000L | (a << 28) | (a << 24) | (r << 20) | (r << 16) | (g << 12) | (g << 8) | (b << 4) | b;
            } else if (colorString.length() == 4) {
                long a = (color >> 8) & 0xF;
                long r = (color >> 4) & 0xF;
                long g = (color >> 8) & 0xF;
                long b = color & 0xF;
                color = 0x00000000L | (a << 28) | (a << 24) | (r << 20) | (r << 16) | (g << 12) | (g << 8) | (b << 4) | b;
            } else if (colorString.length() != 7) {
                throw new IllegalArgumentException("Unknown color");
            }
            return (int) color;
        }
        if ("black".equalsIgnoreCase(colorString)) return BLACK;
        if ("white".equalsIgnoreCase(colorString)) return WHITE;
        if ("transparent".equalsIgnoreCase(colorString)) return TRANSPARENT;
        throw new IllegalArgumentException("Unknown color");
    }

    public static void colorToHSV(int color, float[] hsv) {
        float r = red(color) / 255f;
        float g = green(color) / 255f;
        float b = blue(color) / 255f;
        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float d = max - min;
        float h;
        if (d == 0) {
            h = 0;
        } else if (max == r) {
            h = ((g - b) / d) % 6f;
        } else if (max == g) {
            h = (b - r) / d + 2f;
        } else {
            h = (r - g) / d + 4f;
        }
        h *= 60f;
        if (h < 0) h += 360f;
        hsv[0] = h;
        hsv[1] = max == 0 ? 0 : d / max;
        hsv[2] = max;
    }
}
