package com.bilidown.parser;

import com.bilidown.core.config.AppConfig;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import okhttp3.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import java.io.IOException;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.TimeUnit;

@Component
public class BilibiliApiClient {

    private static final Logger log = LoggerFactory.getLogger(BilibiliApiClient.class);

    private static final String UA = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) " +
            "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";
    private static final String REFERER = "https://www.bilibili.com";

    @Autowired
    private AppConfig appConfig;

    private OkHttpClient httpClient;
    private volatile String buvid3 = "";
    private volatile String buvid4 = "";

    @PostConstruct
    public void init() {
        httpClient = new OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .followRedirects(true)
                .build();
        refreshBuvid();
    }

    /**
     * 从 Bilibili finger/spi 接口获取 buvid3/buvid4，用于绕过 -352 风控
     */
    public void refreshBuvid() {
        try {
            Request req = new Request.Builder()
                    .url("https://api.bilibili.com/x/frontend/finger/spi")
                    .header("User-Agent", UA)
                    .header("Referer", REFERER)
                    .header("Accept", "application/json, text/plain, */*")
                    .header("Accept-Language", "zh-CN,zh;q=0.9")
                    .build();
            try (Response resp = httpClient.newCall(req).execute()) {
                if (resp.isSuccessful() && resp.body() != null) {
                    JsonObject json = JsonParser.parseString(resp.body().string()).getAsJsonObject();
                    if (json.get("code").getAsInt() == 0) {
                        JsonObject data = json.getAsJsonObject("data");
                        buvid3 = data.has("b_3") ? data.get("b_3").getAsString() : "";
                        buvid4 = data.has("b_4") ? data.get("b_4").getAsString() : "";
                        log.info("buvid3 refreshed: {}...", buvid3.length() > 8 ? buvid3.substring(0, 8) : buvid3);
                        return;
                    }
                }
            }
        } catch (Exception e) {
            log.warn("Failed to fetch buvid from finger/spi: {}", e.getMessage());
        }
        buvid3 = UUID.randomUUID().toString().toUpperCase() + "infoc";
        log.warn("Using fallback generated buvid3");
    }

    public OkHttpClient getHttpClient() { return httpClient; }

    public String get(String url) throws IOException {
        return get(url, REFERER);
    }

    public String get(String url, String referer) throws IOException {
        Request request = buildRequest(url, referer).build();
        try (Response response = httpClient.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                throw new IOException("HTTP " + response.code() + " for " + url);
            }
            return response.body() != null ? response.body().string() : "";
        }
    }

    public JsonObject getJson(String url) throws IOException {
        return getJson(url, REFERER);
    }

    public JsonObject getJson(String url, String referer) throws IOException {
        String body = get(url, referer);
        return JsonParser.parseString(body).getAsJsonObject();
    }

    public Request.Builder buildRequest(String url) {
        return buildRequest(url, REFERER);
    }

    public Request.Builder buildRequest(String url, String referer) {
        Request.Builder builder = new Request.Builder()
                .url(url)
                .header("User-Agent", UA)
                .header("Referer", referer)
                .header("Accept", "application/json, text/plain, */*")
                .header("Accept-Language", "zh-CN,zh;q=0.9")
                .header("Origin", "https://www.bilibili.com");
        String userCookie = appConfig.getCookie();
        String buvidCookie = buildBuvidCookie(userCookie);
        String finalCookie = (userCookie != null && !userCookie.trim().isEmpty())
                ? userCookie.trim() + "; " + buvidCookie
                : buvidCookie;
        builder.header("Cookie", finalCookie);
        return builder;
    }

    private String buildBuvidCookie(String userCookie) {
        StringBuilder sb = new StringBuilder();
        if (!buvid3.isEmpty() && (userCookie == null || !userCookie.contains("buvid3"))) {
            sb.append("buvid3=").append(buvid3);
        }
        if (!buvid4.isEmpty() && (userCookie == null || !userCookie.contains("buvid4"))) {
            if (sb.length() > 0) sb.append("; ");
            sb.append("buvid4=").append(buvid4);
        }
        return sb.toString();
    }

    /**
     * WBI签名：Bilibili新版API需要带 wts + w_rid 参数。
     * 官方规范：① 解析参数为 key-value 对 ② 追加 wts ③ 按 key 字母升序排序
     *          ④ 过滤 value 中的特殊字符 ⑤ 拼接签名串 ⑥ MD5 → w_rid
     */
    public String signWbi(String params) {
        try {
            JsonObject nav = getJson("https://api.bilibili.com/x/web-interface/nav");
            JsonObject data = nav.getAsJsonObject("data");
            JsonObject wbiImg = data.getAsJsonObject("wbi_img");
            String imgUrl = wbiImg.get("img_url").getAsString();
            String subUrl = wbiImg.get("sub_url").getAsString();
            String imgKey = extractKey(imgUrl);
            String subKey = extractKey(subUrl);
            String mixinKey = getMixinKey(imgKey + subKey);

            // 1. 解析参数为有序 map
            Map<String, String> paramMap = new TreeMap<>();
            for (String pair : params.split("&")) {
                int eq = pair.indexOf('=');
                if (eq > 0) {
                    paramMap.put(pair.substring(0, eq), pair.substring(eq + 1));
                }
            }
            // 2. 追加 wts（时间戳，秒）
            paramMap.put("wts", String.valueOf(System.currentTimeMillis() / 1000));

            // 3. 按 key 升序（TreeMap 已自动排序）拼接，过滤 value 中的 !'()* 字符
            StringBuilder sb = new StringBuilder();
            for (Map.Entry<String, String> entry : paramMap.entrySet()) {
                if (sb.length() > 0) sb.append('&');
                String filteredVal = entry.getValue().replaceAll("[!'()*]", "");
                sb.append(entry.getKey()).append('=').append(filteredVal);
            }
            String sortedQuery = sb.toString();

            // 4. 计算 w_rid
            String wRid = md5(sortedQuery + mixinKey);
            return sortedQuery + "&w_rid=" + wRid;
        } catch (Exception e) {
            log.warn("WBI sign failed, using unsigned params: {}", e.getMessage());
            return params;
        }
    }

    private String extractKey(String url) {
        String path = url.substring(url.lastIndexOf('/') + 1);
        int dot = path.lastIndexOf('.');
        return dot > 0 ? path.substring(0, dot) : path;
    }

    private static final int[] MIXIN_KEY_ENC_TAB = {
            46, 47, 18, 2, 53, 8, 23, 32, 15, 50, 10, 31, 58, 3, 45, 35, 27, 43, 5, 49,
            33, 9, 42, 19, 29, 28, 14, 39, 12, 38, 41, 13, 37, 48, 7, 16, 24, 55, 40, 61,
            26, 17, 0, 1, 60, 51, 30, 4, 22, 25, 54, 21, 56, 59, 6, 63, 57, 62, 11, 36,
            20, 34, 44, 52
    };

    private String getMixinKey(String raw) {
        StringBuilder sb = new StringBuilder();
        for (int i : MIXIN_KEY_ENC_TAB) {
            if (i < raw.length()) sb.append(raw.charAt(i));
        }
        return sb.substring(0, 32);
    }

    private String md5(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] bytes = md.digest(input.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte b : bytes) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            throw new RuntimeException("MD5 failed", e);
        }
    }
}
