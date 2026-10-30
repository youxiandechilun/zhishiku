package com.zhishiku.module.douyin.client;

// 媒体地址提取规则移植自 MediaCrawler media_platform/douyin/media.py 与 help.py
// Copyright (c) 2025 relakkes@gmail.com — NON-COMMERCIAL LEARNING LICENSE 1.1

import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import com.zhishiku.common.util.JsonUtils;

/**
 * 解析抖音接口返回的作品 / 用户数据
 */
public final class DouyinParser {

    private static final String[] VIDEO_ADDR_KEYS = {"play_addr_h264", "play_addr_256", "play_addr"};
    private static final String[] COVER_KEYS = {"origin_cover", "cover", "raw_cover", "dynamic_cover"};
    private static final Pattern USER_PATH = Pattern.compile("/user/([^/?#]+)");
    private static final Pattern URL = Pattern.compile("https?://[^\\s，。,\"']+");

    private DouyinParser() {
    }

    /** 从分享文案中抠出第一个链接 */
    public static String extractUrl(String text) {
        Matcher m = URL.matcher(text);
        return m.find() ? m.group() : text.trim();
    }

    /** 从主页链接解析 sec_user_id，解析不到返回 null */
    public static String parseSecUserId(String url) {
        String u = url.trim();
        if (u.startsWith("MS4wLjABAAAA")) {
            return u;
        }
        Matcher m = USER_PATH.matcher(u);
        if (m.find() && !"self".equals(m.group(1))) {
            return m.group(1);
        }
        return null;
    }

    public static boolean isImagePost(JsonNode aweme) {
        return aweme.path("images").isArray() && !aweme.path("images").isEmpty();
    }

    /** 作品链接、图文链接以及分享落地页中的作品 ID。 */
    public static String parseAwemeId(String input) {
        if (input.matches("\\d{10,25}")) return input;
        URI uri;
        try { uri = URI.create(input); } catch (IllegalArgumentException e) { return null; }
        if (!isDouyinUrl(uri)) return null;
        Matcher path = Pattern.compile("/(?:video|note|share/video|share/slides)/(\\d{10,25})(?:/|$)").matcher(uri.getPath());
        if (path.find()) return path.group(1);
        if (uri.getRawQuery() != null) {
            for (String pair : uri.getRawQuery().split("&")) {
                String[] p = pair.split("=", 2);
                if (p.length == 2 && List.of("modal_id", "aweme_id", "item_id").contains(p[0])) {
                    String id = URLDecoder.decode(p[1], StandardCharsets.UTF_8);
                    if (id.matches("\\d{10,25}")) return id;
                }
            }
        }
        return null;
    }

    public static boolean isDouyinUrl(URI uri) {
        String host = uri.getHost();
        return "https".equalsIgnoreCase(uri.getScheme()) && uri.getUserInfo() == null
                && (uri.getPort() == -1 || uri.getPort() == 443) && host != null
                && (host.equals("douyin.com") || host.endsWith(".douyin.com")
                || host.equals("iesdouyin.com") || host.endsWith(".iesdouyin.com"));
    }

    /** 原作品的音乐信息；音乐接口提供的是配乐素材，未必等同于完整混音。 */
    public static JsonNode musicInfo(JsonNode aweme) {
        JsonNode m = aweme.path("music");
        var result = JsonUtils.MAPPER.createObjectNode();
        result.put("id", m.path("id_str").asText(m.path("id").asText("")));
        result.put("title", m.path("title").asText(""));
        result.put("author", m.path("author").asText(""));
        result.put("duration", m.path("duration").asDouble(0));
        result.set("urls", JsonUtils.MAPPER.valueToTree(urlList(m.path("play_url"))));
        return result;
    }

    public static String coverUrl(JsonNode aweme) {
        JsonNode video = aweme.path("video");
        for (String key : COVER_KEYS) {
            List<String> list = urlList(video.path(key));
            if (!list.isEmpty()) {
                return list.get(list.size() - 1);
            }
        }
        if (isImagePost(aweme)) {
            List<String> list = urlList(aweme.path("images").path(0));
            if (!list.isEmpty()) {
                return list.get(list.size() - 1);
            }
        }
        return "";
    }

    /**
     * 视频作品：候选播放地址（url_list 最后一个通常无水印，排在最前）；
     * 图文作品：每张图的原图地址
     */
    public static List<String> mediaUrls(JsonNode aweme) {
        if (isImagePost(aweme)) {
            List<String> images = new ArrayList<>();
            for (JsonNode img : aweme.path("images")) {
                List<String> list = urlList(img);
                if (!list.isEmpty()) {
                    images.add(list.get(list.size() - 1));
                }
            }
            return images;
        }
        JsonNode video = aweme.path("video");
        for (String key : VIDEO_ADDR_KEYS) {
            List<String> list = urlList(video.path(key));
            if (!list.isEmpty()) {
                Collections.reverse(list);
                return list;
            }
        }
        JsonNode best = null;
        for (JsonNode br : video.path("bit_rate")) {
            if (best == null || br.path("bit_rate").asLong() > best.path("bit_rate").asLong()) {
                best = br;
            }
        }
        if (best != null) {
            List<String> list = urlList(best.path("play_addr"));
            Collections.reverse(list);
            return list;
        }
        return List.of();
    }

    /** 时长（秒），接口里是毫秒 */
    public static double durationSeconds(JsonNode aweme) {
        long ms = aweme.path("video").path("duration").asLong(0);
        if (ms == 0) {
            ms = aweme.path("duration").asLong(0);
        }
        return ms / 1000.0;
    }

    public static String avatarUrl(JsonNode user) {
        for (String key : new String[]{"avatar_larger", "avatar_medium", "avatar_thumb"}) {
            List<String> list = urlList(user.path(key));
            if (!list.isEmpty()) {
                return list.get(0);
            }
        }
        return "";
    }

    private static List<String> urlList(JsonNode container) {
        List<String> list = new ArrayList<>();
        for (JsonNode u : container.path("url_list")) {
            if (u.isTextual() && !u.asText().isBlank()) {
                list.add(u.asText());
            }
        }
        return list;
    }
}
