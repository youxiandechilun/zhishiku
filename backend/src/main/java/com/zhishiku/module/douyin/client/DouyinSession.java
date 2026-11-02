package com.zhishiku.module.douyin.client;

// 接口参数、签名方式与请求头移植自 MediaCrawler media_platform/douyin/client.py
// Copyright (c) 2025 relakkes@gmail.com — NON-COMMERCIAL LEARNING LICENSE 1.1

import com.fasterxml.jackson.databind.JsonNode;
import com.microsoft.playwright.APIResponse;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.options.Cookie;
import com.microsoft.playwright.options.RequestOptions;
import com.microsoft.playwright.options.WaitUntilState;
import com.zhishiku.common.util.JsonUtils;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.stream.Collectors;

/**
 * 一次抖音浏览器会话：一个 Playwright 实例 + 一个账号的浏览器上下文。
 * Playwright 不是线程安全的，一个会话只能在创建它的线程里使用。
 */
@Slf4j
public class DouyinSession implements AutoCloseable {

    public static final String HOST = "https://www.douyin.com";
    private static final List<String> COOKIE_URLS = List.of("https://douyin.com", HOST,
            "https://creator.douyin.com", "https://live.douyin.com");
    private static final String SIGN_JS = readResource("douyin/douyin.js");
    private static final String STEALTH_JS = readResource("douyin/stealth.min.js");

    private final Playwright playwright;
    private final Browser browser;
    @Getter
    private final BrowserContext context;
    @Getter
    private final Page page;
    private Page signer;
    private String userAgent;

    private DouyinSession(Playwright playwright, Browser browser, BrowserContext context, Page page) {
        this.playwright = playwright;
        this.browser = browser;
        this.context = context;
        this.page = page;
    }

    /**
     * 打开浏览器并进入抖音首页
     *
     * @param stateFile 账号登录态文件，为 null 表示未登录的新会话（扫码登录用）
     */
    public static DouyinSession open(String channel, boolean headless, Path stateFile) {
        Playwright pw = Playwright.create(new Playwright.CreateOptions()
                .setEnv(Map.of("PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD", "1")));
        try {
            BrowserType.LaunchOptions lo = new BrowserType.LaunchOptions()
                    .setHeadless(headless)
                    .setArgs(List.of("--disable-blink-features=AutomationControlled"));
            String resolvedChannel = resolveChannel(channel);
            if (!resolvedChannel.isBlank()) {
                lo.setChannel(resolvedChannel);
            }
            Browser browser = pw.chromium().launch(lo);
            Browser.NewContextOptions co = new Browser.NewContextOptions()
                    .setViewportSize(1920, 1080)
                    .setLocale("zh-CN");
            if (stateFile != null && Files.exists(stateFile)) {
                co.setStorageStatePath(stateFile);
            }
            BrowserContext ctx = browser.newContext(co);
            ctx.addInitScript(STEALTH_JS);
            Page page = ctx.newPage();
            page.navigate(HOST + "/", new Page.NavigateOptions()
                    .setWaitUntil(WaitUntilState.DOMCONTENTLOADED).setTimeout(60_000));
            page.waitForTimeout(3000);
            return new DouyinSession(pw, browser, ctx, page);
        } catch (RuntimeException e) {
            pw.close();
            throw new DouyinException("打开浏览器失败：" + e.getMessage());
        }
    }

    static String resolveChannel(String channel) {
        if (channel == null || channel.isBlank()) return "";
        if ("auto".equalsIgnoreCase(channel)) {
            return System.getProperty("os.name", "").startsWith("Windows") ? "msedge" : "";
        }
        return channel;
    }

    public boolean isLoggedIn() {
        try {
            Object flag = page.evaluate("() => window.localStorage.getItem('HasUserLogin')");
            if ("1".equals(flag)) {
                return true;
            }
        } catch (RuntimeException ignored) {
            // 页面跳转中，读 localStorage 可能失败，退回到看 cookie
        }
        Map<String, String> cookies = cookies();
        return "1".equals(cookies.get("LOGIN_STATUS"))
                || !cookies.getOrDefault("sessionid", "").isEmpty()
                || !cookies.getOrDefault("sessionid_ss", "").isEmpty();
    }

    /** 页面上是否出现了抖音的拼图 / 身份验证（只认可见元素，避免脚本文字误判） */
    public boolean captchaShown() {
        try {
            if (page.title().contains("验证码中间页")) {
                return true;
            }
            for (String sel : List.of("#captcha_container", "#captcha-verify-image",
                    "iframe[src*='captcha']", "text=身份验证", "text=请完成下列验证")) {
                Locator l = page.locator(sel).first();
                if (l.count() > 0 && l.isVisible()) {
                    return true;
                }
            }
        } catch (RuntimeException ignored) {
            // 页面跳转中
        }
        return false;
    }

    public Map<String, String> cookies() {
        Map<String, String> map = new HashMap<>();
        for (Cookie c : context.cookies(COOKIE_URLS)) {
            map.put(c.name, c.value);
        }
        return map;
    }

    public void saveState(Path file) {
        try {
            Files.createDirectories(file.getParent());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        context.storageState(new BrowserContext.StorageStateOptions().setPath(file));
    }

    public String userAgent() {
        if (userAgent == null) {
            userAgent = (String) page.evaluate("() => navigator.userAgent");
        }
        return userAgent;
    }

    // ---------------- 接口 ----------------

    /** 博主资料（user 节点） */
    public JsonNode userProfile(String secUserId) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("sec_user_id", secUserId);
        p.put("publish_video_strategy_type", 2);
        p.put("personal_center_strategy", 1);
        return get("/aweme/v1/web/user/profile/other/", p).path("user");
    }

    /** 博主作品列表一页（含 aweme_list / has_more / max_cursor） */
    public JsonNode userPosts(String secUserId, String maxCursor) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("sec_user_id", secUserId);
        p.put("count", 18);
        p.put("max_cursor", maxCursor == null ? "" : maxCursor);
        p.put("locate_query", "false");
        p.put("publish_video_strategy_type", 2);
        return get("/aweme/v1/web/aweme/post/", p);
    }

    /** 作品详情（用于刷新过期的播放地址） */
    public JsonNode awemeDetail(String awemeId) {
        Map<String, String> c = cookies();
        String fp = c.getOrDefault("s_v_web_id", "");
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("aweme_id", awemeId);
        p.put("uifid", c.getOrDefault("UIFID", c.getOrDefault("UIFID_TEMP", "")));
        p.put("verifyFp", fp);
        p.put("fp", fp);
        return get("/aweme/v1/web/aweme/detail/", p).path("aweme_detail");
    }

    /** 当前登录账号资料，失败返回空节点 */
    public JsonNode selfProfile() {
        try {
            Map<String, Object> p = new LinkedHashMap<>();
            p.put("publish_video_strategy_type", 2);
            return get("/aweme/v1/web/user/profile/self/", p).path("user");
        } catch (RuntimeException e) {
            log.warn("获取当前账号资料失败：{}", e.getMessage());
            return JsonUtils.newObject();
        }
    }

    public JsonNode get(String uri, Map<String, Object> params) {
        Map<String, Object> all = new LinkedHashMap<>(params);
        all.putAll(commonParams());
        String query = all.entrySet().stream()
                .map(e -> enc(e.getKey()) + "=" + enc(String.valueOf(e.getValue())))
                .collect(Collectors.joining("&"));
        String aBogus = sign(query);
        String url = HOST + uri + "?" + query + "&a_bogus=" + enc(aBogus);

        Map<String, String> c = cookies();
        RequestOptions ro = RequestOptions.create()
                .setHeader("User-Agent", userAgent())
                .setHeader("Referer", HOST + "/")
                .setHeader("Accept", "application/json, text/plain, */*")
                // 抖音边缘网关 ArgusSecurityPlugin 要求的请求头，目前只校验存在
                .setHeader("x-tt-argus", "1")
                .setTimeout(30_000);
        String uifid = c.getOrDefault("UIFID", c.getOrDefault("UIFID_TEMP", ""));
        if (!uifid.isEmpty()) {
            ro.setHeader("uifid", uifid);
        }
        APIResponse resp = context.request().get(url, ro);
        String text = resp.text();
        if (resp.status() >= 400) {
            throw new DouyinException("抖音接口返回 " + resp.status() + "：" + abbreviate(text));
        }
        if (text == null || text.isBlank() || "blocked".equals(text.trim())) {
            throw new DouyinException("抖音接口返回空内容，可能触发了风控，请稍后再试或更换账号");
        }
        JsonNode body;
        try {
            body = JsonUtils.parse(text);
        } catch (RuntimeException e) {
            throw new DouyinException("抖音接口返回格式异常：" + abbreviate(text));
        }
        int code = body.path("status_code").asInt(0);
        if (code != 0) {
            String msg = body.path("status_msg").asText("");
            boolean login = code == 8 || msg.contains("登录");
            throw new DouyinException("抖音接口错误（" + code + "）" + msg, login);
        }
        return body;
    }

    private Map<String, Object> commonParams() {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("device_platform", "webapp");
        p.put("aid", "6383");
        p.put("channel", "channel_pc_web");
        p.put("version_code", "190600");
        p.put("version_name", "19.6.0");
        p.put("update_version_code", "170400");
        p.put("pc_client_type", "1");
        p.put("cookie_enabled", "true");
        p.put("browser_language", "zh-CN");
        p.put("browser_platform", "MacIntel");
        p.put("browser_name", "Chrome");
        p.put("browser_version", "125.0.0.0");
        p.put("browser_online", "true");
        p.put("engine_name", "Blink");
        p.put("os_name", "Mac OS");
        p.put("os_version", "10.15.7");
        p.put("cpu_core_num", "8");
        p.put("device_memory", "8");
        p.put("engine_version", "109.0");
        p.put("platform", "PC");
        p.put("screen_width", "2560");
        p.put("screen_height", "1440");
        p.put("effective_type", "4g");
        p.put("round_trip_time", "50");
        p.put("webid", webId());
        Object msToken = page.evaluate("() => window.localStorage.getItem('xmst')");
        p.put("msToken", msToken == null ? "" : msToken);
        return p;
    }

    /** 在空白页里执行 douyin.js 计算 a_bogus，避免受抖音页面 CSP 影响 */
    private String sign(String query) {
        if (signer == null) {
            signer = context.newPage();
            signer.setContent("<html><body></body></html>");
            signer.addScriptTag(new Page.AddScriptTagOptions().setContent(SIGN_JS));
        }
        return (String) signer.evaluate("([q, ua]) => sign_datail(q, ua)", List.of(query, userAgent()));
    }

    private static String webId() {
        // 与 MediaCrawler get_web_id 等价：19 位随机数字
        Random r = new Random();
        StringBuilder sb = new StringBuilder("7");
        while (sb.length() < 19) {
            sb.append(r.nextInt(10));
        }
        return sb.toString();
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    private static String abbreviate(String s) {
        if (s == null) {
            return "";
        }
        return s.length() > 200 ? s.substring(0, 200) + "…" : s;
    }

    private static String readResource(String path) {
        try (var in = new ClassPathResource(path).getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("﻿", "");
        } catch (IOException e) {
            throw new UncheckedIOException("缺少资源文件 " + path, e);
        }
    }

    @Override
    public void close() {
        try {
            context.close();
            browser.close();
        } catch (RuntimeException e) {
            log.debug("关闭浏览器出错：{}", e.getMessage());
        } finally {
            playwright.close();
        }
    }
}
