/*
 * Author: 一苇杭之 · Copyright ©2026 Lrtwjhs
 */

package com.lumina.weather.util;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.zip.GZIPInputStream;

/* JADX INFO: loaded from: C:\Users\Admin\AppData\Local\Temp\yunjia_apk\classes.dex */
public class Http {
    public static String get(String str) throws IOException {
        return get(str, 10000, 15000);
    }

    /** 反查地名这类轻量请求用短超时：网络不顺时 25 秒的默认超时会让人以为定位死了 */
    public static String get(String str, int connectTimeout, int readTimeout) throws IOException {
        HttpURLConnection httpURLConnection = (HttpURLConnection) new URL(str).openConnection();
        httpURLConnection.setConnectTimeout(connectTimeout);
        httpURLConnection.setReadTimeout(readTimeout);
        httpURLConnection.setRequestProperty("User-Agent", "LuminaWeather/1.0");
        httpURLConnection.setRequestProperty("Accept-Encoding", "gzip");
        // 天气数据要实时，不吃任何响应缓存
        httpURLConnection.setUseCaches(false);
        try {
            int responseCode = httpURLConnection.getResponseCode();
            if (responseCode != 200) {
                throw new IOException("HTTP " + responseCode);
            }
            InputStream inputStream = httpURLConnection.getInputStream();
            InputStream gZIPInputStream = "gzip".equalsIgnoreCase(httpURLConnection.getContentEncoding()) ? new GZIPInputStream(inputStream) : inputStream;
            try {
                ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
                byte[] bArr = new byte[8192];
                while (true) {
                    int i = gZIPInputStream.read(bArr);
                    if (i == -1) {
                        return new String(byteArrayOutputStream.toByteArray(), "UTF-8");
                    }
                    byteArrayOutputStream.write(bArr, 0, i);
                }
            } finally {
                gZIPInputStream.close();
            }
        } finally {
            // 超时或非 200 时也要断开，原来这两条路径会把连接留着
            httpURLConnection.disconnect();
        }
    }
}
